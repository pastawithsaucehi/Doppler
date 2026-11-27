package com.example.viewmodel

import androidx.lifecycle.ViewModel
import com.example.audio.DopplerAudioEngine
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
    val speedMs: Float = VehicleProfile.F1_CAR.defaultSpeedMs,
    val distanceM: Float = VehicleProfile.F1_CAR.defaultDistanceM,
    val isPlaying: Boolean = true,
    val isMuted: Boolean = false,
    val showCurveGuide: Boolean = false,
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
        simState.resetPass(
            vehicle = vehicle,
            speedMs = vehicle.defaultSpeedMs,
            distanceM = vehicle.defaultDistanceM,
            clearSpectrogram = true,
        )
        publishTelemetryNow()
        syncAudio(_uiState.value)
    }

    fun updateSpeed(newSpeedMs: Float) {
        val clamped = newSpeedMs.coerceIn(DopplerPhysics.MIN_SPEED_MS, DopplerPhysics.MAX_SPEED_MS)
        _uiState.update { it.copy(speedMs = clamped) }
        val state = _uiState.value
        simState.refreshAnalyticCurve(state.selectedVehicle, clamped, state.distanceM)
        syncAudio(state)
    }

    fun updateDistance(newDistanceM: Float) {
        val clamped = newDistanceM.coerceIn(DopplerPhysics.MIN_DISTANCE_M, DopplerPhysics.MAX_DISTANCE_M)
        _uiState.update { it.copy(distanceM = clamped) }
        val state = _uiState.value
        simState.refreshAnalyticCurve(state.selectedVehicle, state.speedMs, clamped)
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
        if (!enabled) {
            val state = _uiState.value
            simState.steerTargetX = null
            simState.steerTargetY = null
            simState.headingRad = 0f
            simState.sourceY = simState.observerY - state.distanceM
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
        simState.refreshAnalyticCurve(vehicle, vehicle.defaultSpeedMs, vehicle.defaultDistanceM)
        publishTelemetryNow()
        syncAudio(_uiState.value)
    }

    fun setSteerTarget(worldX: Float?, worldY: Float?) {
        simState.steerTargetX = worldX
        simState.steerTargetY = worldY
    }

    fun moveObserverTo(worldX: Float, worldY: Float) {
        val state = _uiState.value
        simState.moveObserver(worldX, worldY, state.selectedVehicle, state.speedMs)
        if (!state.freeSteerMode) {
            val perpDist = abs(simState.observerY - simState.sourceY)
                .coerceIn(DopplerPhysics.MIN_DISTANCE_M, DopplerPhysics.MAX_DISTANCE_M)
            _uiState.update { it.copy(distanceM = perpDist) }
            simState.refreshAnalyticCurve(state.selectedVehicle, state.speedMs, perpDist)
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
        )
        if (!state.freeSteerMode) {
            _uiState.update { it.copy(distanceM = perpDist) }
            simState.refreshAnalyticCurve(state.selectedVehicle, state.speedMs, perpDist)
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
            simState.refreshAnalyticCurve(state.selectedVehicle, state.speedMs, dist)
        }
        simState.scrubRoadPass(worldX, state.selectedVehicle, state.speedMs, dist)
        publishTelemetryNow()
        syncAudio(_uiState.value)
    }

    fun onFrameTick(dtSec: Float) {
        val state = _uiState.value
        val sample = simState.step(
            dtSec = dtSec,
            vehicle = state.selectedVehicle,
            speedMs = state.speedMs,
            distanceM = state.distanceM,
            isPlaying = state.isPlaying,
            freeSteerMode = state.freeSteerMode,
        )

        syncAudio(state)

        hudFrameCounter++
        if (hudFrameCounter >= 4) {
            hudFrameCounter = 0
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
        )
    }

    override fun onCleared() {
        audioEngine.stop()
        super.onCleared()
    }
}
