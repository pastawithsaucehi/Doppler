package com.example.simulation

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import com.example.model.VehicleProfile
import com.example.physics.DopplerPhase
import com.example.physics.DopplerPhysics
import com.example.physics.MutableDopplerSample
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

class WavefrontRing {
    var originX: Float = 0f
    var originY: Float = 0f
    var emitTimeSec: Float = 0f
    var approaching: Boolean = true
    var active: Boolean = false
}

/**
 * Mutable high-frequency 2D simulation state read directly inside DrawScopes.
 * Supports both linear Road Pass mode and interactive 2D Free Steer mode + draggable Observer Mic.
 */
class DopplerSimulationState {
    val spectrogram = SpectrogramBuffer(width = 220, height = 112)
    val wavefronts = Array(14) { WavefrontRing() }
    val analyticCurve = FloatArray(72)

    var renderTick by mutableIntStateOf(0)
        private set
    var specRenderTick by mutableIntStateOf(0)
        private set

    var simTimeSec: Float = 0f
    var sourceX: Float = -110f
    var sourceY: Float = -14f
    var velX: Float = 90f
    var velY: Float = 0f
    var headingRad: Float = 0f

    var observerX: Float = 0f
    var observerY: Float = 0f

    var steerTargetX: Float? = null
    var steerTargetY: Float? = null
    var isDraggingVehicle: Boolean = false

    var halfPassSpan: Float = 130f
    var lastEmitTimeSec: Float = -1f
    var nextRingIndex: Int = 0
    var specAccumulatorSec: Float = 0f

    val currentSample = MutableDopplerSample()

    fun resetPass(
        vehicle: VehicleProfile,
        speedMs: Float,
        distanceM: Float,
        clearSpectrogram: Boolean = false,
    ) {
        halfPassSpan = DopplerPhysics.computeHalfPassSpan(speedMs, distanceM)
        observerX = 0f
        observerY = 0f
        sourceX = -halfPassSpan
        sourceY = -distanceM
        velX = speedMs
        velY = 0f
        headingRad = 0f
        steerTargetX = null
        steerTargetY = null
        isDraggingVehicle = false
        lastEmitTimeSec = simTimeSec - 0.14f
        clearWavefronts()
        if (clearSpectrogram) {
            spectrogram.clear()
        }
        refreshAnalyticCurve(vehicle, speedMs, distanceM)
        val emitted = vehicle.currentEmittedFreq(simTimeSec)
        DopplerPhysics.compute2DSampleInto(
            currentSample, sourceX, sourceY, velX, velY, observerX, observerY, emitted,
        )
        renderTick++
        specRenderTick++
    }

    fun clearWavefronts() {
        for (ring in wavefronts) {
            ring.active = false
        }
    }

    fun refreshAnalyticCurve(
        vehicle: VehicleProfile,
        speedMs: Float,
        distanceM: Float,
    ) {
        halfPassSpan = DopplerPhysics.computeHalfPassSpan(speedMs, distanceM)
        DopplerPhysics.fillAnalyticCurve(
            outFreqs = analyticCurve,
            halfSpan = halfPassSpan,
            distancePerp = distanceM,
            speedMs = speedMs,
            baseFreqHz = vehicle.baseFreqHz,
        )
        specRenderTick++
    }

    fun recomputeSampleAndRefresh(
        vehicle: VehicleProfile,
        speedMs: Float,
        distanceM: Float,
        freeSteerMode: Boolean,
    ) {
        refreshAnalyticCurve(vehicle, speedMs, distanceM)
        if (!freeSteerMode && !isDraggingVehicle) {
            sourceY = observerY - distanceM
            velX = speedMs
            velY = 0f
            headingRad = 0f
        } else {
            velX = cos(headingRad) * speedMs
            velY = sin(headingRad) * speedMs
        }
        val emitted = vehicle.currentEmittedFreq(simTimeSec)
        DopplerPhysics.compute2DSampleInto(
            currentSample, sourceX, sourceY, velX, velY, observerX, observerY, emitted,
        )
        renderTick++
        specRenderTick++
    }

    fun step(
        dtSec: Float,
        vehicle: VehicleProfile,
        speedMs: Float,
        distanceM: Float,
        isPlaying: Boolean,
        freeSteerMode: Boolean,
    ): MutableDopplerSample {
        val clampedDt = dtSec.coerceIn(0f, 0.05f)
        halfPassSpan = DopplerPhysics.computeHalfPassSpan(speedMs, distanceM)

        if (isPlaying) {
            simTimeSec += clampedDt

            if (!isDraggingVehicle) {
                if (freeSteerMode) {
                    // 2D Interactive Steering toward user finger or smooth orbit around Observer
                    val tx = steerTargetX
                    val ty = steerTargetY
                    val desiredAngle = if (tx != null && ty != null) {
                        val dx = tx - sourceX
                        val dy = ty - sourceY
                        if (dx * dx + dy * dy > 4f) {
                            atan2(dy.toDouble(), dx.toDouble()).toFloat()
                        } else {
                            headingRad
                        }
                    } else {
                        // Gentle autonomous figure-8 / orbit around observer when untouched
                        val orbitR = distanceM.coerceIn(14f, 65f)
                        val targetOrbitX = observerX + cos(simTimeSec * 0.85f) * orbitR * 1.6f
                        val targetOrbitY = observerY - distanceM * 0.65f + sin(simTimeSec * 1.7f) * (orbitR * 0.55f)
                        atan2((targetOrbitY - sourceY).toDouble(), (targetOrbitX - sourceX).toDouble()).toFloat()
                    }

                    var angleDiff = desiredAngle - headingRad
                    while (angleDiff > Math.PI) angleDiff -= (2.0 * Math.PI).toFloat()
                    while (angleDiff < -Math.PI) angleDiff += (2.0 * Math.PI).toFloat()
                    val turnRate = (5.2f * clampedDt).coerceAtMost(1f)
                    headingRad += angleDiff * turnRate

                    velX = cos(headingRad) * speedMs
                    velY = sin(headingRad) * speedMs
                    sourceX += velX * clampedDt
                    sourceY += velY * clampedDt

                    val maxBoundX = halfPassSpan * 0.92f
                    val maxBoundY = 135f
                    if (sourceX < -maxBoundX || sourceX > maxBoundX) {
                        sourceX = sourceX.coerceIn(-maxBoundX, maxBoundX)
                        headingRad = Math.PI.toFloat() - headingRad
                    }
                    if (sourceY < -maxBoundY || sourceY > 45f) {
                        sourceY = sourceY.coerceIn(-maxBoundY, 45f)
                        headingRad = -headingRad
                    }
                } else {
                    // Road Pass Mode
                    sourceY = observerY - distanceM
                    headingRad = 0f
                    velX = speedMs
                    velY = 0f
                    sourceX += speedMs * clampedDt

                    if (sourceX > halfPassSpan) {
                        sourceX = -halfPassSpan
                        clearWavefronts()
                        lastEmitTimeSec = simTimeSec - 0.14f
                    }
                }
            }

            val emitInterval = (0.19f - (speedMs / DopplerPhysics.MAX_SPEED_MS) * 0.08f)
                .coerceIn(0.10f, 0.19f)
            if (simTimeSec - lastEmitTimeSec >= emitInterval) {
                val ring = wavefronts[nextRingIndex]
                ring.originX = sourceX
                ring.originY = sourceY
                ring.emitTimeSec = simTimeSec
                val dx = observerX - sourceX
                val dy = observerY - sourceY
                ring.approaching = (dx * velX + dy * velY) >= 0f
                ring.active = true
                nextRingIndex = (nextRingIndex + 1) % wavefronts.size
                lastEmitTimeSec = simTimeSec
            }
        } else if (!freeSteerMode && !isDraggingVehicle) {
            sourceY = observerY - distanceM
            velX = speedMs
            velY = 0f
            headingRad = 0f
        }

        val emitted = vehicle.currentEmittedFreq(simTimeSec)
        DopplerPhysics.compute2DSampleInto(
            out = currentSample,
            srcX = sourceX,
            srcY = sourceY,
            velX = velX,
            velY = velY,
            obsX = observerX,
            obsY = observerY,
            emittedFreqHz = emitted,
        )

        if (isPlaying) {
            specAccumulatorSec += clampedDt
            val colInterval = 1.0f / 32.0f
            if (specAccumulatorSec >= colInterval) {
                specAccumulatorSec -= colInterval
                if (specAccumulatorSec > colInterval) specAccumulatorSec = 0f
                val isSupersonicApproach =
                    currentSample.phase == DopplerPhase.SUPERSONIC && currentSample.radialVelocity > 0f
                spectrogram.pushColumn(
                    vehicle = vehicle,
                    observedFundamentalHz = currentSample.observedFreqHz,
                    gain = currentSample.gain,
                    isSupersonicApproach = isSupersonicApproach,
                )
                specRenderTick++
            }
            renderTick++
        }

        return currentSample
    }

    fun moveVehicle(
        newSourceX: Float,
        newSourceY: Float,
        vehicle: VehicleProfile,
        speedMs: Float,
        freeSteerMode: Boolean,
    ): Float {
        isDraggingVehicle = true
        sourceX = newSourceX.coerceIn(-halfPassSpan, halfPassSpan)
        sourceY = newSourceY.coerceIn(-160f, 55f)
        if (!freeSteerMode) {
            headingRad = 0f
            velX = speedMs
            velY = 0f
        } else {
            velX = cos(headingRad) * speedMs
            velY = sin(headingRad) * speedMs
        }
        val emitted = vehicle.currentEmittedFreq(simTimeSec)
        DopplerPhysics.compute2DSampleInto(
            currentSample, sourceX, sourceY, velX, velY, observerX, observerY, emitted,
        )
        renderTick++
        specRenderTick++
        return kotlin.math.abs(observerY - sourceY)
            .coerceIn(DopplerPhysics.MIN_DISTANCE_M, DopplerPhysics.MAX_DISTANCE_M)
    }

    fun endVehicleDrag() {
        isDraggingVehicle = false
    }

    fun scrubRoadPass(
        newSourceX: Float,
        vehicle: VehicleProfile,
        speedMs: Float,
        distanceM: Float,
    ): MutableDopplerSample {
        halfPassSpan = DopplerPhysics.computeHalfPassSpan(speedMs, distanceM)
        sourceX = newSourceX.coerceIn(-halfPassSpan, halfPassSpan)
        sourceY = observerY - distanceM
        velX = speedMs
        velY = 0f
        headingRad = 0f
        val emitted = vehicle.currentEmittedFreq(simTimeSec)
        DopplerPhysics.compute2DSampleInto(
            currentSample, sourceX, sourceY, velX, velY, observerX, observerY, emitted,
        )
        spectrogram.pushColumn(
            vehicle = vehicle,
            observedFundamentalHz = currentSample.observedFreqHz,
            gain = currentSample.gain,
            isSupersonicApproach = currentSample.phase == DopplerPhase.SUPERSONIC && currentSample.radialVelocity > 0f,
        )
        renderTick++
        specRenderTick++
        return currentSample
    }

    fun moveObserver(
        newObsX: Float,
        newObsY: Float,
        vehicle: VehicleProfile,
        speedMs: Float,
    ): Float {
        observerX = newObsX.coerceIn(-90f, 90f)
        observerY = newObsY.coerceIn(-40f, 45f)
        val newDist = hypot((observerX - sourceX).toDouble(), (observerY - sourceY).toDouble())
            .toFloat()
            .coerceIn(DopplerPhysics.MIN_DISTANCE_M, DopplerPhysics.MAX_DISTANCE_M)
        val emitted = vehicle.currentEmittedFreq(simTimeSec)
        DopplerPhysics.compute2DSampleInto(
            currentSample, sourceX, sourceY, velX, velY, observerX, observerY, emitted,
        )
        renderTick++
        specRenderTick++
        return newDist
    }
}
