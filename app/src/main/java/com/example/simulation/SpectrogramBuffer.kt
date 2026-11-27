package com.example.simulation

import android.graphics.Bitmap
import android.graphics.Color
import com.example.model.VehicleProfile
import kotlin.math.exp
import kotlin.math.roundToInt

/**
 * High-performance circular waterfall spectrogram buffer.
 * Writes exactly 1 vertical column (height = 112px) per tick with zero heap allocations,
 * allowing 60fps rendering on Galaxy Note 8 via GPU bitmap slicing.
 */
class SpectrogramBuffer(
    val width: Int = 220,
    val height: Int = 112,
) {
    val bitmap: Bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
    var writeCol: Int = 0
        private set

    private val colPixels = IntArray(height)
    private val rowEnergy = FloatArray(height)
    private val infernoLut = IntArray(256)
    private var prng = 0x2468ACE1

    init {
        buildInfernoLut()
        clear()
    }

    fun clear() {
        val bg = infernoLut[0]
        bitmap.eraseColor(bg)
        writeCol = 0
    }

    fun pushColumn(
        vehicle: VehicleProfile,
        observedFundamentalHz: Float,
        gain: Float,
        isSupersonicApproach: Boolean,
    ) {
        val maxFreq = vehicle.maxSpecFreqHz
        val df = maxFreq / height.toFloat()

        // Clear energy accumulator
        val noiseBase = (0.04f + vehicle.noiseWeight * 0.24f) * gain
        for (y in 0 until height) {
            prng = prng * 1664525 + 1013904223
            val jitter = ((prng ushr 24) and 0xFF) / 255.0f
            val freqNorm = 1f - (y.toFloat() / height.toFloat())
            // Low-frequency rumble rolls off smoothly toward high frequencies
            val pinkTilt = 1.0f - freqNorm * 0.65f
            rowEnergy[y] = (noiseBase * pinkTilt * (0.55f + 0.45f * jitter)) + 0.02f * jitter
        }

        // Accumulate Gaussian spectral energy for each Doppler-shifted harmonic
        val mults = vehicle.harmonicMultipliers
        val weights = vehicle.harmonicWeights
        val sigmaBins = if (vehicle == VehicleProfile.JET) 3.4f else 2.2f
        val invTwoSigmaSq = 1.0f / (2.0f * sigmaBins * sigmaBins)
        val intensityScale = (0.28f + 0.92f * gain) * if (isSupersonicApproach) 1.25f else 1.0f

        val count = minOf(mults.size, weights.size)
        for (h in 0 until count) {
            val hFreq = observedFundamentalHz * mults[h]
            if (hFreq <= 0f || hFreq > maxFreq + 120f) continue

            // Y=0 is top (maxFreq), Y=height-1 is bottom (0 Hz)
            val centerY = (1.0f - (hFreq / maxFreq)) * (height - 1)
            val peakAmp = weights[h] * intensityScale
            val minY = (centerY - sigmaBins * 3.2f).roundToInt().coerceIn(0, height - 1)
            val maxY = (centerY + sigmaBins * 3.2f).roundToInt().coerceIn(0, height - 1)

            for (y in minY..maxY) {
                val dy = y - centerY
                val gauss = exp((-dy * dy * invTwoSigmaSq).toDouble()).toFloat()
                rowEnergy[y] += peakAmp * gauss
            }
        }

        // Map spectral energy to 256-entry thermal LUT
        for (y in 0 until height) {
            val e = rowEnergy[y].coerceIn(0f, 1.15f) / 1.15f
            val idx = (e * 255f).roundToInt().coerceIn(0, 255)
            colPixels[y] = infernoLut[idx]
        }

        bitmap.setPixels(colPixels, 0, 1, writeCol, 0, 1, height)
        writeCol = (writeCol + 1) % width
    }

    private fun buildInfernoLut() {
        // Stops: deep obsidian -> indigo -> magenta -> thermal orange -> pale gold
        val stops = arrayOf(
            floatArrayOf(0.00f, 8f, 12f, 20f),
            floatArrayOf(0.18f, 24f, 22f, 68f),
            floatArrayOf(0.40f, 118f, 28f, 116f),
            floatArrayOf(0.64f, 224f, 68f, 52f),
            floatArrayOf(0.84f, 251f, 158f, 36f),
            floatArrayOf(1.00f, 255f, 244f, 185f),
        )
        for (i in 0..255) {
            val t = i / 255f
            var s0 = stops[0]
            var s1 = stops.last()
            for (k in 0 until stops.size - 1) {
                if (t >= stops[k][0] && t <= stops[k + 1][0]) {
                    s0 = stops[k]
                    s1 = stops[k + 1]
                    break
                }
            }
            val span = (s1[0] - s0[0]).coerceAtLeast(0.0001f)
            val f = ((t - s0[0]) / span).coerceIn(0f, 1f)
            val r = (s0[1] + (s1[1] - s0[1]) * f).roundToInt().coerceIn(0, 255)
            val g = (s0[2] + (s1[2] - s0[2]) * f).roundToInt().coerceIn(0, 255)
            val b = (s0[3] + (s1[3] - s0[3]) * f).roundToInt().coerceIn(0, 255)
            infernoLut[i] = Color.argb(255, r, g, b)
        }
    }
}
