package com.example

import com.example.model.AcousticMedium
import com.example.model.VehicleProfile
import com.example.physics.DopplerPhase
import com.example.physics.DopplerPhysics
import com.example.physics.MutableDopplerSample
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DopplerPhysicsTest {

    @Test
    fun approachingSourceShiftsHigher_cpaMatchesBase_recedingShiftsLower() {
        val f0 = 360f
        val speed = 85f
        val dist = 15f

        val approaching = DopplerPhysics.computeSample(-120f, dist, speed, f0)
        val atCpa = DopplerPhysics.computeSample(0f, dist, speed, f0)
        val receding = DopplerPhysics.computeSample(120f, dist, speed, f0)

        assertTrue(approaching.observedFreqHz > f0)
        assertTrue(approaching.detuneCents > 0f)
        assertEquals(DopplerPhase.APPROACHING, approaching.phase)
        assertEquals(f0, atCpa.observedFreqHz, 0.05f)
        assertEquals(0f, atCpa.detuneCents, 0.5f)
        assertEquals(DopplerPhase.CPA, atCpa.phase)
        assertTrue(receding.observedFreqHz < f0)
        assertTrue(receding.detuneCents < 0f)
        assertEquals(DopplerPhase.RECEDING, receding.phase)
    }

    @Test
    fun twoDimensionalVectorDopplerTracksHeadingAndObserverPosition() {
        val f0 = 400f
        // Vehicle at (0, -20) moving straight DOWN toward observer at (0, 0)
        val directApproach = DopplerPhysics.compute2DSample(
            srcX = 0f,
            srcY = -20f,
            velX = 0f,
            velY = 60f,
            obsX = 0f,
            obsY = 0f,
            emittedFreqHz = f0,
        )
        assertTrue(directApproach.observedFreqHz > 450f)
        assertTrue(directApproach.detuneCents > 200f)

        // Vehicle moving tangentially (perpendicular to sightline) -> zero Doppler shift
        val tangential = DopplerPhysics.compute2DSample(
            srcX = 0f,
            srcY = -20f,
            velX = 60f,
            velY = 0f,
            obsX = 0f,
            obsY = 0f,
            emittedFreqHz = f0,
        )
        assertEquals(f0, tangential.observedFreqHz, 0.05f)
    }

    @Test
    fun analyticSCurveIsMonotonicallyDecreasingAcrossPass() {
        val curve = FloatArray(64)
        DopplerPhysics.fillAnalyticCurve(
            outFreqs = curve,
            halfSpan = 220f,
            distancePerp = 20f,
            speedMs = 90f,
            baseFreqHz = 360f,
        )
        for (i in 0 until curve.size - 1) {
            assertTrue("Expected S-curve to decrease from approach to recede", curve[i] >= curve[i + 1])
        }
    }

    @Test
    fun supersonicSpeedProducesSafeFiniteFrequency() {
        val sample = DopplerPhysics.computeSample(-80f, 30f, 410f, 410f)
        assertEquals(DopplerPhase.SUPERSONIC, sample.phase)
        assertTrue(sample.observedFreqHz.isFinite() && sample.observedFreqHz > 410f)
    }

    @Test
    fun allVehiclesHaveValidDefaults() {
        VehicleProfile.entries.forEach { vehicle ->
            assertTrue(vehicle.defaultSpeedMs >= DopplerPhysics.MIN_SPEED_MS)
            assertTrue(vehicle.defaultDistanceM >= DopplerPhysics.MIN_DISTANCE_M)
            assertTrue(vehicle.harmonicMultipliers.size == vehicle.harmonicWeights.size)
        }
    }

    @Test
    fun zeroAllocationCompute2DSampleIntoMatchesImmutableOutput() {
        val mutable = MutableDopplerSample()
        DopplerPhysics.compute2DSampleInto(
            out = mutable,
            srcX = -45f,
            srcY = -18f,
            velX = 72f,
            velY = 12f,
            obsX = 10f,
            obsY = 5f,
            emittedFreqHz = 520f,
        )
        val immutable = DopplerPhysics.compute2DSample(
            srcX = -45f,
            srcY = -18f,
            velX = 72f,
            velY = 12f,
            obsX = 10f,
            obsY = 5f,
            emittedFreqHz = 520f,
        )
        assertEquals(immutable.observedFreqHz, mutable.observedFreqHz, 0.001f)
        assertEquals(immutable.detuneCents, mutable.detuneCents, 0.001f)
        assertEquals(immutable.gain, mutable.gain, 0.001f)
        assertEquals(immutable.phase, mutable.phase)
    }

    @Test
    fun acousticMediumChangesMachAndDopplerShift() {
        val speed = 330f
        val coldAir = DopplerPhysics.computeSample(
            sourceX = -80f,
            distancePerp = 20f,
            speedMs = speed,
            emittedFreqHz = 400f,
            speedOfSoundMs = AcousticMedium.COLD_AIR.speedOfSoundMs,
        )
        val water = DopplerPhysics.computeSample(
            sourceX = -80f,
            distancePerp = 20f,
            speedMs = speed,
            emittedFreqHz = 400f,
            speedOfSoundMs = AcousticMedium.WATER.speedOfSoundMs,
        )
        assertEquals(DopplerPhase.SUPERSONIC, coldAir.phase)
        assertEquals(DopplerPhase.APPROACHING, water.phase)
        assertTrue(coldAir.observedFreqHz > water.observedFreqHz)
        assertTrue(VehicleProfile.UFO.currentEmittedFreq(0.25f, boosted = true) >= 520f)
        assertTrue(VehicleProfile.TRAIN.currentEmittedFreq(0f, boosted = true) > VehicleProfile.TRAIN.baseFreqHz)
    }
}
