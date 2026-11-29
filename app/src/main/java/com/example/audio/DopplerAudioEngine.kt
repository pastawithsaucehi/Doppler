package com.example.audio

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.os.Process
import com.example.model.VehicleProfile
import kotlin.math.PI
import kotlin.math.pow
import kotlin.math.sin

/**
 * Low-latency Gain + Detune Node-Chain synthesizer optimized for Note 8 hardware.
 * Signal chain mirrors Web Audio API:
 *   [Wavetable Osc Bank + Noise] -> [Detune Pitch Multiplier (cents)] -> [Air-Absorption Lowpass] -> [Gain Ramp]
 * Uses a precomputed 2048-sample sine LUT and zero heap allocations on the audio thread.
 */
class DopplerAudioEngine {
    companion object {
        private const val SAMPLE_RATE = 22050
        private const val BUFFER_FRAMES = 512
        private const val LUT_SIZE = 2048
        private const val LUT_MASK = LUT_SIZE - 1
    }

    private val sinLut = FloatArray(LUT_SIZE) { i ->
        sin((2.0 * PI * i) / LUT_SIZE).toFloat()
    }

    private val lifecycleLock = Any()

    @Volatile
    private var targetBaseFreqHz = 360f

    @Volatile
    private var targetDetuneCents = 0f

    @Volatile
    private var targetGain = 0f

    @Volatile
    private var targetCutoffHz = 4500f

    @Volatile
    private var activeVehicle = VehicleProfile.F1_CAR

    @Volatile
    private var targetBoost = false

    @Volatile
    private var running = false

    private var audioThread: Thread? = null
    private var audioTrack: AudioTrack? = null

    fun updateNodeChain(
        vehicle: VehicleProfile,
        emittedBaseFreqHz: Float,
        detuneCents: Float,
        gain: Float,
        lowpassCutoffHz: Float,
        playing: Boolean,
        muted: Boolean,
        boosted: Boolean = false,
    ) {
        activeVehicle = vehicle
        targetBaseFreqHz = emittedBaseFreqHz.coerceIn(40f, 3000f)
        targetDetuneCents = detuneCents.coerceIn(-1800f, 2000f)
        targetGain = if (playing && !muted) gain.coerceIn(0f, 1f) else 0f
        targetCutoffHz = lowpassCutoffHz.coerceIn(600f, 9500f)
        targetBoost = boosted
    }

    fun start() {
        synchronized(lifecycleLock) {
            if (running) return
            running = true
            audioThread = Thread(::audioLoop, "DopplerAudioChain").apply {
                priority = Thread.MAX_PRIORITY
                start()
            }
        }
    }

    fun stop() {
        val threadToJoin: Thread?
        synchronized(lifecycleLock) {
            if (!running && audioThread == null) return
            running = false
            threadToJoin = audioThread
            audioThread = null
        }
        try {
            threadToJoin?.join(400)
        } catch (_: InterruptedException) {
        }
        releaseTrack()
    }

    private fun releaseTrack() {
        synchronized(lifecycleLock) {
            val track = audioTrack
            audioTrack = null
            if (track != null) {
                try {
                    if (track.playState == AudioTrack.PLAYSTATE_PLAYING) {
                        track.pause()
                        track.flush()
                    }
                    track.release()
                } catch (_: IllegalStateException) {
                }
            }
        }
    }

    private fun sampleLut(phaseNorm: Float): Float {
        val fIdx = phaseNorm * LUT_SIZE
        val i0 = fIdx.toInt() and LUT_MASK
        val i1 = (i0 + 1) and LUT_MASK
        val frac = fIdx - fIdx.toInt()
        val s0 = sinLut[i0]
        return s0 + (sinLut[i1] - s0) * frac
    }

    private fun audioLoop() {
        try {
            Process.setThreadPriority(Process.THREAD_PRIORITY_AUDIO)
        } catch (_: SecurityException) {
        }

        val minBufBytes = AudioTrack.getMinBufferSize(
            SAMPLE_RATE,
            AudioFormat.CHANNEL_OUT_MONO,
            AudioFormat.ENCODING_PCM_16BIT,
        )
        if (minBufBytes <= 0) {
            running = false
            return
        }

        val trackBufBytes = maxOf(minBufBytes, BUFFER_FRAMES * 4)
        val track = try {
            AudioTrack.Builder()
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                        .build(),
                )
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setSampleRate(SAMPLE_RATE)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                        .build(),
                )
                .setTransferMode(AudioTrack.MODE_STREAM)
                .setBufferSizeInBytes(trackBufBytes)
                .build()
        } catch (_: Throwable) {
            running = false
            return
        }

        synchronized(lifecycleLock) {
            if (!running) {
                track.release()
                return
            }
            audioTrack = track
        }

        try {
            track.setVolume(AudioTrack.getMaxVolume())
            track.play()
        } catch (_: IllegalStateException) {
            releaseTrack()
            running = false
            return
        }

        val pcmBuffer = ShortArray(BUFFER_FRAMES)
        val phases = FloatArray(4)
        val invSampleRate = 1.0f / SAMPLE_RATE

        var smoothedBaseFreq = targetBaseFreqHz
        var smoothedDetune = targetDetuneCents
        var smoothedGain = 0f
        var smoothedCutoff = targetCutoffHz
        var lpState = 0f
        var noiseLpState = 0f
        var prngState = 0x13579BDF

        while (running) {
            val vehicle = activeVehicle
            val tBase = targetBaseFreqHz
            val tDetune = targetDetuneCents
            val tGain = targetGain
            val tCutoff = targetCutoffHz
            val boosted = targetBoost

            val multipliers = vehicle.harmonicMultipliers
            val weights = vehicle.harmonicWeights
            val harmonicCount = minOf(multipliers.size, weights.size, phases.size)
            val noiseMix = if (boosted) (vehicle.noiseWeight * 1.45f).coerceAtMost(0.75f) else vehicle.noiseWeight
            val driveAmount = if (boosted) 2.15f else 1.48f

            // Exponential ramp coefficients (mirrors Web Audio setTargetAtTime tau ~ 14ms)
            val paramAlpha = 0.0045f
            var pitchFactor = 2.0f.pow(smoothedDetune / 1200.0f)

            for (i in 0 until BUFFER_FRAMES) {
                smoothedBaseFreq += (tBase - smoothedBaseFreq) * paramAlpha
                smoothedDetune += (tDetune - smoothedDetune) * paramAlpha
                smoothedGain += (tGain - smoothedGain) * paramAlpha
                smoothedCutoff += (tCutoff - smoothedCutoff) * 0.003f

                if (smoothedGain < 0.0005f && tGain < 0.0005f) {
                    pcmBuffer[i] = 0
                    continue
                }

                // Detune Node: pitchMultiplier = 2^(detuneCents / 1200), updated every 16 samples
                if ((i and 15) == 0) {
                    pitchFactor = 2.0f.pow(smoothedDetune / 1200.0f)
                }
                val effectiveFreq = smoothedBaseFreq * pitchFactor

                var oscSum = 0f
                for (h in 0 until harmonicCount) {
                    val hFreq = effectiveFreq * multipliers[h]
                    if (hFreq < SAMPLE_RATE * 0.46f) {
                        var p = phases[h] + hFreq * invSampleRate
                        if (p >= 1.0f) p -= p.toInt().toFloat()
                        phases[h] = p
                        oscSum += sampleLut(p) * weights[h]
                    }
                }

                // Broadband noise node for wind/exhaust/tire wash
                if (noiseMix > 0.01f) {
                    prngState = prngState * 1664525 + 1013904223
                    val white = ((prngState shr 16).toShort().toFloat()) / 32768.0f
                    val nCoeff = if (vehicle == VehicleProfile.JET) 0.34f else 0.16f
                    noiseLpState += (white - noiseLpState) * nCoeff
                    oscSum += noiseLpState * noiseMix * 1.35f
                }

                // Air-Absorption Lowpass Filter Node
                val filterCoeff = (smoothedCutoff * 6.28318f * invSampleRate).coerceIn(0.05f, 0.92f)
                lpState += (oscSum - lpState) * filterCoeff

                // Gain Node + rich master drive with fast Padé tanh soft saturation limiter
                val drive = lpState * smoothedGain * driveAmount
                val out = when {
                    drive >= 3f -> 1f
                    drive <= -3f -> -1f
                    else -> {
                        val d2 = drive * drive
                        drive * (27f + d2) / (27f + 9f * d2)
                    }
                }
                pcmBuffer[i] = (out * 31500f).toInt().coerceIn(-32767, 32767).toShort()
            }

            val written = try {
                track.write(pcmBuffer, 0, BUFFER_FRAMES)
            } catch (_: IllegalStateException) {
                break
            }
            if (written < 0) break
        }

        releaseTrack()
    }
}
