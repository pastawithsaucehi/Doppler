package com.example.physics

import kotlin.math.abs
import kotlin.math.atan
import kotlin.math.log2
import kotlin.math.sqrt

enum class DopplerPhase {
    APPROACHING,
    CPA,
    RECEDING,
    SUPERSONIC,
}

data class DopplerSample(
    val sourceX: Float,
    val distancePerp: Float,
    val radialDistance: Float,
    val radialVelocity: Float,
    val dopplerRatio: Float,
    val detuneCents: Float,
    val emittedFreqHz: Float,
    val observedFreqHz: Float,
    val deltaFreqHz: Float,
    val machNumber: Float,
    val gain: Float,
    val lowpassCutoffHz: Float,
    val relativeDb: Float,
    val phase: DopplerPhase,
)

class MutableDopplerSample(
    var sourceX: Float = 0f,
    var distancePerp: Float = 14f,
    var radialDistance: Float = 110f,
    var radialVelocity: Float = 0f,
    var dopplerRatio: Float = 1f,
    var detuneCents: Float = 0f,
    var emittedFreqHz: Float = 360f,
    var observedFreqHz: Float = 360f,
    var deltaFreqHz: Float = 0f,
    var machNumber: Float = 0f,
    var gain: Float = 0.5f,
    var lowpassCutoffHz: Float = 4500f,
    var relativeDb: Float = 60f,
    var phase: DopplerPhase = DopplerPhase.APPROACHING,
)

object DopplerPhysics {
    const val SPEED_OF_SOUND_MS = 343.0f
    const val INV_SPEED_OF_SOUND = 1.0f / SPEED_OF_SOUND_MS
    const val MIN_SPEED_MS = 5.0f
    const val MAX_SPEED_MS = 420.0f
    const val MIN_DISTANCE_M = 4.0f
    const val MAX_DISTANCE_M = 160.0f
    private const val HALF_PI = (Math.PI * 0.5).toFloat()

    fun computeHalfPassSpan(speedMs: Float, distanceM: Float): Float {
        val speedSpan = speedMs * 2.2f
        val distSpan = distanceM * 2.1f
        return maxOf(95f, speedSpan, distSpan).coerceAtMost(560f)
    }

    /**
     * Zero-allocation 2D vector Doppler calculation writing directly into [out].
     */
    fun compute2DSampleInto(
        out: MutableDopplerSample,
        srcX: Float,
        srcY: Float,
        velX: Float,
        velY: Float,
        obsX: Float,
        obsY: Float,
        emittedFreqHz: Float,
        speedOfSoundMs: Float = SPEED_OF_SOUND_MS,
    ) {
        val dx = obsX - srcX
        val dy = obsY - srcY
        val distSq = dx * dx + dy * dy
        val radialDistance = sqrt(distSq).coerceAtLeast(0.5f)
        val invDist = 1.0f / radialDistance

        val radialVelocity = (dx * velX + dy * velY) * invDist
        val speedSq = velX * velX + velY * velY
        val speedMs = sqrt(speedSq)
        val c = speedOfSoundMs.coerceAtLeast(100f)
        val mach = speedMs / c

        val denom = (c - radialVelocity).coerceAtLeast(c * 0.14f)
        val ratio = (c / denom).coerceIn(0.35f, 3.2f)
        val detuneCents = (1200.0f * log2(ratio)).coerceIn(-1800f, 2000f)
        val observedFreq = emittedFreqHz * ratio
        val deltaFreq = observedFreq - emittedFreqHz

        val refDist = 52.0f
        val rawAmp = refDist / radialDistance.coerceAtLeast(4.0f)
        val machBoost = if (mach >= 1.0f && radialDistance < 65f) 1.30f else 1.0f
        val normCurve = atan((rawAmp * machBoost).toDouble()).toFloat() / HALF_PI
        val gain = (0.22f + 0.78f * normCurve).coerceIn(0.22f, 1.0f)

        val airFactor = (1.0f - (radialDistance / 280.0f).coerceIn(0f, 0.72f))
        val lowpassCutoffHz = (1800f + 7700f * airFactor * airFactor).coerceIn(1800f, 9500f)

        val relativeDb = (98f - 20f * kotlin.math.log10(radialDistance.coerceAtLeast(1f))).coerceIn(30f, 104f)

        val phase = when {
            mach >= 1.0f -> DopplerPhase.SUPERSONIC
            abs(radialVelocity) <= maxOf(1.5f, speedMs * 0.08f) -> DopplerPhase.CPA
            radialVelocity > 0f -> DopplerPhase.APPROACHING
            else -> DopplerPhase.RECEDING
        }

        out.sourceX = srcX
        out.distancePerp = abs(dy)
        out.radialDistance = radialDistance
        out.radialVelocity = radialVelocity
        out.dopplerRatio = ratio
        out.detuneCents = detuneCents
        out.emittedFreqHz = emittedFreqHz
        out.observedFreqHz = observedFreq
        out.deltaFreqHz = deltaFreq
        out.machNumber = mach
        out.gain = gain
        out.lowpassCutoffHz = lowpassCutoffHz
        out.relativeDb = relativeDb
        out.phase = phase
    }

    /**
     * Full 2D vector Doppler calculation:
     * v_r = dot(vel, unitVecToObserver)
     * f_obs = f_0 * c / (c - v_r)
     * detuneCents = 1200 * log2(f_obs / f_0)
     */
    fun compute2DSample(
        srcX: Float,
        srcY: Float,
        velX: Float,
        velY: Float,
        obsX: Float,
        obsY: Float,
        emittedFreqHz: Float,
        speedOfSoundMs: Float = SPEED_OF_SOUND_MS,
    ): DopplerSample {
        val m = MutableDopplerSample()
        compute2DSampleInto(m, srcX, srcY, velX, velY, obsX, obsY, emittedFreqHz, speedOfSoundMs)
        return DopplerSample(
            sourceX = m.sourceX,
            distancePerp = m.distancePerp,
            radialDistance = m.radialDistance,
            radialVelocity = m.radialVelocity,
            dopplerRatio = m.dopplerRatio,
            detuneCents = m.detuneCents,
            emittedFreqHz = m.emittedFreqHz,
            observedFreqHz = m.observedFreqHz,
            deltaFreqHz = m.deltaFreqHz,
            machNumber = m.machNumber,
            gain = m.gain,
            lowpassCutoffHz = m.lowpassCutoffHz,
            relativeDb = m.relativeDb,
            phase = m.phase,
        )
    }

    fun computeSample(
        sourceX: Float,
        distancePerp: Float,
        speedMs: Float,
        emittedFreqHz: Float,
        speedOfSoundMs: Float = SPEED_OF_SOUND_MS,
    ): DopplerSample {
        return compute2DSample(
            srcX = sourceX,
            srcY = -distancePerp.coerceAtLeast(1.0f),
            velX = speedMs.coerceIn(0f, MAX_SPEED_MS),
            velY = 0f,
            obsX = 0f,
            obsY = 0f,
            emittedFreqHz = emittedFreqHz,
            speedOfSoundMs = speedOfSoundMs,
        )
    }

    fun fillAnalyticCurve(
        outFreqs: FloatArray,
        halfSpan: Float,
        distancePerp: Float,
        speedMs: Float,
        baseFreqHz: Float,
        speedOfSoundMs: Float = SPEED_OF_SOUND_MS,
    ) {
        val n = outFreqs.size
        if (n <= 1) return
        val safeDist = distancePerp.coerceAtLeast(1.0f)
        val c = speedOfSoundMs.coerceAtLeast(100f)
        for (i in 0 until n) {
            val u = i.toFloat() / (n - 1).toFloat()
            val x = -halfSpan + u * (2f * halfSpan)
            val r = sqrt(x * x + safeDist * safeDist)
            val vr = (-x * speedMs) / r
            val denom = (c - vr).coerceAtLeast(c * 0.14f)
            val ratio = (c / denom).coerceIn(0.35f, 3.2f)
            outFreqs[i] = baseFreqHz * ratio
        }
    }
}
