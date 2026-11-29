package com.example.viewmodel

import androidx.lifecycle.ViewModel
import com.example.audio.DopplerAudioEngine
import com.example.model.AcousticMedium
import com.example.model.SpecViewMode
import com.example.model.VehicleProfile
import com.example.physics.DopplerPhase
import com.example.physics.DopplerPhysics
import com.example.simulation.DopplerSimulationState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlin.math.abs

data class HudTelemetry(
    val emittedFreqHz: Float = 360f,
    val observedFreqHz: Float = 360f,
    val deltaFreqHz: Float = 0f,
    val detuneCents: Float = 0f,
    val dopplerRatio: Float = 1.0f,
    val lowpassCutoffHz: Float = 4500f,
    val gain: Float = 0.5f,
    val radialDistanceM: Float = 110f,
    val relativeDb: Float = 60f,
    val phase: DopplerPhase = DopplerPhase.APPROACHING,
    val machNumber: Float = 0.26f,
)

data class DopplerUiState(
    val selectedVehicle: VehicleProfile = VehicleProfile.F1_CAR,
    val selectedMedium: AcousticMedium = AcousticMedium.AIR_20C,
    val speedMs: Float = VehicleProfile.F1_CAR.defaultSpeedMs,
    val distanceM: Float = VehicleProfile.F1_CAR.defaultDistanceM,
    val isPlaying: Boolean = true,
    val isMuted: Boolean = false,
    val isBoosted: Boolean = false,
    val showCurveGuide: Boolean = false,
    val specViewMode: SpecViewMode = SpecViewMode.DUAL,
    val freeSteerMode: Boolean = false,
    val mapZoom: Float = 1.15f,
    val showDspSheet: Boolean = false,
    val telemetry: HudTelemetry = HudTelemetry(),
)

class DopplerViewModel : ViewModel() {
    val simState = DopplerSimulationState()
    private val audioEngine = DopplerAudioEngine()

    private val _uiState = MutableStateFlow(DopplerUiState())
    val uiState: StateFlow<DopplerUiState> = _uiState.asStateFlow()

    private var hudFrameCounter = 0

    init {
        val initial = _uiState.value
        simState.resetPass(
            vehicle = initial.selectedVehicle,
            speedMs = initial.speedMs,
            distanceM = initial.distanceM,
            speedOfSoundMs = initial.selectedMedium.speedOfSoundMs,
            boosted = initial.isBoosted,
            clearSpectrogram = true,
        )
        syncAudio(initial)
    }

    fun onAppResumed() {
        audioEngine.start()
        syncAudio(_uiState.value)
    }

    fun onAppPaused() {
        audioEngine.stop()
    }

    fun selectVehicle(vehicle: VehicleProfile) {
        _uiState.update { state ->
            state.copy(
                selectedVehicle = vehicle,
                speedMs = vehicle.defaultSpeedMs,
                distanceM = vehicle.defaultDistanceM,
            )
        }
        val state = _uiState.value
        simState.resetPass(
            vehicle = vehicle,
            speedMs = vehicle.defaultSpeedMs,
            distanceM = vehicle.defaultDistanceM,
            speedOfSoundMs = state.selectedMedium.speedOfSoundMs,
            boosted = state.isBoosted,
            clearSpectrogram = true,
        )
        publishTelemetryNow()
        syncAudio(state)
    }

    fun selectMedium(medium: AcousticMedium) {
        _uiState.update { it.copy(selectedMedium = medium) }
        val state = _uiState.value
        simState.recomputeSampleAndRefresh(
            vehicle = state.selectedVehicle,
            speedMs = state.speedMs,
            distanceM = state.distanceM,
            freeSteerMode = state.freeSteerMode,
            speedOfSoundMs = medium.speedOfSoundMs,
            boosted = state.isBoosted,
        )
        publishTelemetryNow()
        syncAudio(state)
    }

    fun cycleSpecViewMode() {
        _uiState.update { state ->
            val next = when (state.specViewMode) {
                SpecViewMode.DUAL -> SpecViewMode.SPECTROGRAM
                SpecViewMode.SPECTROGRAM -> SpecViewMode.WAVEFORM
                SpecViewMode.WAVEFORM -> SpecViewMode.DUAL
            }
            state.copy(specViewMode = next)
        }
    }

    fun setBoosted(active: Boolean) {
        if (_uiState.value.isBoosted == active) return
        _uiState.update { it.copy(isBoosted = active) }
        val state = _uiState.value
        simState.recomputeSampleAndRefresh(
            vehicle = state.selectedVehicle,
            speedMs = state.speedMs,
            distanceM = state.distanceM,
            freeSteerMode = state.freeSteerMode,
            speedOfSoundMs = state.selectedMedium.speedOfSoundMs,
            boosted = active,
        )
        publishTelemetryNow()
        syncAudio(state)
    }

    fun updateSpeed(newSpeedMs: Float) {
        val clamped = newSpeedMs.coerceIn(DopplerPhysics.MIN_SPEED_MS, DopplerPhysics.MAX_SPEED_MS)
        _uiState.update { it.copy(speedMs = clamped) }
        val state = _uiState.value
        simState.recomputeSampleAndRefresh(
            vehicle = state.selectedVehicle,
            speedMs = clamped,
            distanceM = state.distanceM,
            freeSteerMode = state.freeSteerMode,
            speedOfSoundMs = state.selectedMedium.speedOfSoundMs,
            boosted = state.isBoosted,
        )
        if (!state.isPlaying) publishTelemetryNow()
        syncAudio(state)
    }

    fun updateDistance(newDistanceM: Float) {
        val clamped = newDistanceM.coerceIn(DopplerPhysics.MIN_DISTANCE_M, DopplerPhysics.MAX_DISTANCE_M)
        _uiState.update { it.copy(distanceM = clamped) }
        val state = _uiState.value
        simState.recomputeSampleAndRefresh(
            vehicle = state.selectedVehicle,
            speedMs = state.speedMs,
            distanceM = clamped,
            freeSteerMode = state.freeSteerMode,
            speedOfSoundMs = state.selectedMedium.speedOfSoundMs,
            boosted = state.isBoosted,
        )
        if (!state.isPlaying) publishTelemetryNow()
        syncAudio(state)
    }

    fun togglePlayPause() {
        _uiState.update { it.copy(isPlaying = !it.isPlaying) }
        syncAudio(_uiState.value)
    }

    fun toggleMute() {
        _uiState.update { it.copy(isMuted = !it.isMuted) }
        syncAudio(_uiState.value)
    }

    fun toggleCurveGuide() {
        _uiState.update { it.copy(showCurveGuide = !it.showCurveGuide) }
    }

    fun setFreeSteerMode(enabled: Boolean) {
        _uiState.update { it.copy(freeSteerMode = enabled) }
        val state = _uiState.value
        if (!enabled) {
            simState.steerTargetX = null
            simState.steerTargetY = null
            simState.recomputeSampleAndRefresh(
                vehicle = state.selectedVehicle,
                speedMs = state.speedMs,
                distanceM = state.distanceM,
                freeSteerMode = false,
                speedOfSoundMs = state.selectedMedium.speedOfSoundMs,
                boosted = state.isBoosted,
            )
            if (!state.isPlaying) publishTelemetryNow()
        }
    }

    fun adjustZoom(delta: Float) {
        _uiState.update { it.copy(mapZoom = (it.mapZoom + delta).coerceIn(0.65f, 2.4f)) }
    }

    fun setZoom(zoom: Float) {
        _uiState.update { it.copy(mapZoom = zoom.coerceIn(0.65f, 2.4f)) }
    }

    fun setDspSheetVisible(visible: Boolean) {
        _uiState.update { it.copy(showDspSheet = visible) }
    }

    fun restartPass() {
        val state = _uiState.value
        simState.resetPass(
            vehicle = state.selectedVehicle,
            speedMs = state.speedMs,
            distanceM = state.distanceM,
            speedOfSoundMs = state.selectedMedium.speedOfSoundMs,
            boosted = state.isBoosted,
            clearSpectrogram = false,
        )
        publishTelemetryNow()
        syncAudio(state)
    }

    fun resetVehicleDefaults() {
        val vehicle = _uiState.value.selectedVehicle
        _uiState.update {
            it.copy(
                speedMs = vehicle.defaultSpeedMs,
                distanceM = vehicle.defaultDistanceM,
                mapZoom = 1.15f,
            )
        }
        simState.observerX = 0f
        simState.observerY = 0f
        val state = _uiState.value
        simState.recomputeSampleAndRefresh(
            vehicle = vehicle,
            speedMs = vehicle.defaultSpeedMs,
            distanceM = vehicle.defaultDistanceM,
            freeSteerMode = state.freeSteerMode,
            speedOfSoundMs = state.selectedMedium.speedOfSoundMs,
            boosted = state.isBoosted,
        )
        publishTelemetryNow()
        syncAudio(state)
    }

    fun setSteerTarget(worldX: Float?, worldY: Float?) {
        simState.steerTargetX = worldX
        simState.steerTargetY = worldY
    }

    fun moveObserverTo(worldX: Float, worldY: Float) {
        val state = _uiState.value
        simState.moveObserver(
            newObsX = worldX,
            newObsY = worldY,
            vehicle = state.selectedVehicle,
            speedMs = state.speedMs,
            speedOfSoundMs = state.selectedMedium.speedOfSoundMs,
            boosted = state.isBoosted,
        )
        if (!state.freeSteerMode) {
            val perpDist = abs(simState.observerY - simState.sourceY)
                .coerceIn(DopplerPhysics.MIN_DISTANCE_M, DopplerPhysics.MAX_DISTANCE_M)
            _uiState.update { it.copy(distanceM = perpDist) }
            simState.refreshAnalyticCurve(
                vehicle = state.selectedVehicle,
                speedMs = state.speedMs,
                distanceM = perpDist,
                speedOfSoundMs = state.selectedMedium.speedOfSoundMs,
            )
        }
        publishTelemetryNow()
        syncAudio(_uiState.value)
    }

    fun moveVehicleTo(worldX: Float, worldY: Float) {
        val state = _uiState.value
        val perpDist = simState.moveVehicle(
            newSourceX = worldX,
            newSourceY = worldY,
            vehicle = state.selectedVehicle,
            speedMs = state.speedMs,
            freeSteerMode = state.freeSteerMode,
            speedOfSoundMs = state.selectedMedium.speedOfSoundMs,
            boosted = state.isBoosted,
        )
        if (!state.freeSteerMode) {
            _uiState.update { it.copy(distanceM = perpDist) }
            simState.refreshAnalyticCurve(
                vehicle = state.selectedVehicle,
                speedMs = state.speedMs,
                distanceM = perpDist,
                speedOfSoundMs = state.selectedMedium.speedOfSoundMs,
            )
        }
        publishTelemetryNow()
        syncAudio(_uiState.value)
    }

    fun endVehicleDrag() {
        simState.endVehicleDrag()
    }

    fun scrubRoadPass(worldX: Float, suggestedDistanceM: Float?) {
        val state = _uiState.value
        val dist = suggestedDistanceM?.coerceIn(
            DopplerPhysics.MIN_DISTANCE_M,
            DopplerPhysics.MAX_DISTANCE_M,
        ) ?: state.distanceM
        if (suggestedDistanceM != null && dist != state.distanceM) {
            _uiState.update { it.copy(distanceM = dist) }
            simState.refreshAnalyticCurve(
                vehicle = state.selectedVehicle,
                speedMs = state.speedMs,
                distanceM = dist,
                speedOfSoundMs = state.selectedMedium.speedOfSoundMs,
            )
        }
        simState.scrubRoadPass(
            newSourceX = worldX,
            vehicle = state.selectedVehicle,
            speedMs = state.speedMs,
            distanceM = dist,
            speedOfSoundMs = state.selectedMedium.speedOfSoundMs,
            boosted = state.isBoosted,
        )
        publishTelemetryNow()
        syncAudio(_uiState.value)
    }

    fun onFrameTick(dtSec: Float) {
        val state = _uiState.value
        simState.step(
            dtSec = dtSec,
            vehicle = state.selectedVehicle,
            speedMs = state.speedMs,
            distanceM = state.distanceM,
            isPlaying = state.isPlaying,
            freeSteerMode = state.freeSteerMode,
            speedOfSoundMs = state.selectedMedium.speedOfSoundMs,
            boosted = state.isBoosted,
        )

        syncAudio(state)

        hudFrameCounter++
        if (hudFrameCounter >= 6) {
            hudFrameCounter = 0
            publishTelemetryNow()
        }
    }

    private fun publishTelemetryNow() {
        val sample = simState.currentSample
        _uiState.update { current ->
            current.copy(
                telemetry = HudTelemetry(
                    emittedFreqHz = sample.emittedFreqHz,
                    observedFreqHz = sample.observedFreqHz,
                    deltaFreqHz = sample.deltaFreqHz,
                    detuneCents = sample.detuneCents,
                    dopplerRatio = sample.dopplerRatio,
                    lowpassCutoffHz = sample.lowpassCutoffHz,
                    gain = sample.gain,
                    radialDistanceM = sample.radialDistance,
                    relativeDb = sample.relativeDb,
                    phase = sample.phase,
                    machNumber = sample.machNumber,
                ),
            )
        }
    }

    private fun syncAudio(state: DopplerUiState) {
        val sample = simState.currentSample
        audioEngine.updateNodeChain(
            vehicle = state.selectedVehicle,
            emittedBaseFreqHz = sample.emittedFreqHz,
            detuneCents = sample.detuneCents,
            gain = sample.gain,
            lowpassCutoffHz = sample.lowpassCutoffHz,
            playing = state.isPlaying,
            muted = state.isMuted,
            boosted = state.isBoosted,
        )
    }

    override fun onCleared() {
        audioEngine.stop()
        super.onCleared()
    }
}
