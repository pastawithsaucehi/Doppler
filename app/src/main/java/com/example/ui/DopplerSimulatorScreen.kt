package com.example.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.BuildConfig
import com.example.R
import com.example.physics.DopplerPhase
import com.example.ui.components.ControlDeck
import com.example.ui.components.DspInspectorSheet
import com.example.ui.components.SpectrogramCard
import com.example.ui.components.TerrainMapCard
import com.example.ui.components.VehicleSelectorStrip
import com.example.ui.theme.DopplerAmber
import com.example.ui.theme.DopplerCoral
import com.example.ui.theme.DopplerCyan
import com.example.ui.theme.DopplerEmerald
import com.example.ui.theme.LabBackground
import com.example.ui.theme.LabOutline
import com.example.ui.theme.LabSurface
import com.example.ui.theme.LabSurfaceElevated
import com.example.ui.theme.MonoReadoutStyle
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.viewmodel.DopplerViewModel
import com.example.viewmodel.HudTelemetry
import kotlin.math.roundToInt

@Composable
fun DopplerSimulatorScreen(
    viewModel: DopplerViewModel = viewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val lifecycleOwner = LocalLifecycleOwner.current
    val haptic = LocalHapticFeedback.current
    val boomCount = viewModel.simState.sonicBoomCount

    LaunchedEffect(boomCount) {
        if (boomCount > 0) {
            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        }
    }

    LaunchedEffect(uiState.isBoosted) {
        if (uiState.isBoosted) {
            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        }
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> viewModel.onAppResumed()
                Lifecycle.Event.ON_PAUSE -> viewModel.onAppPaused()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            viewModel.onAppPaused()
        }
    }

    LaunchedEffect(uiState.isPlaying) {
        if (!uiState.isPlaying) return@LaunchedEffect
        var lastNanos = 0L
        while (uiState.isPlaying) {
            withFrameNanos { frameNanos ->
                if (lastNanos != 0L) {
                    val dtSec = (frameNanos - lastNanos) / 1_000_000_000f
                    viewModel.onFrameTick(dtSec)
                }
                lastNanos = frameNanos
            }
        }
    }

    if (uiState.showDspSheet) {
        DspInspectorSheet(
            telemetry = uiState.telemetry,
            onDismiss = { viewModel.setDspSheetVisible(false) },
        )
    }

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = LabBackground,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
    ) { _ ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(LabBackground)
                .statusBarsPadding()
                .navigationBarsPadding(),
        ) {
            HeaderBar(
                telemetry = uiState.telemetry,
                isPlaying = uiState.isPlaying,
                isMuted = uiState.isMuted,
                onTogglePlay = viewModel::togglePlayPause,
                onToggleMute = viewModel::toggleMute,
                onOpenDsp = { viewModel.setDspSheetVisible(true) },
            )

            TelemetryStrip(telemetry = uiState.telemetry)

            Spacer(modifier = Modifier.height(6.dp))

            VehicleSelectorStrip(
                selectedVehicle = uiState.selectedVehicle,
                onSelectVehicle = viewModel::selectVehicle,
            )

            Spacer(modifier = Modifier.height(6.dp))

            BoxWithConstraints(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp)
                    .padding(bottom = 8.dp),
            ) {
                val isWideLayout = maxWidth >= 680.dp
                if (isWideLayout) {
                    Column(
                        modifier = Modifier.fillMaxSize(),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Row(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            TerrainMapCard(
                                simState = viewModel.simState,
                                vehicle = uiState.selectedVehicle,
                                speedMs = uiState.speedMs,
                                distanceM = uiState.distanceM,
                                speedOfSoundMs = uiState.selectedMedium.speedOfSoundMs,
                                isBoosted = uiState.isBoosted,
                                freeSteerMode = uiState.freeSteerMode,
                                mapZoom = uiState.mapZoom,
                                onToggleSteerMode = viewModel::setFreeSteerMode,
                                onAdjustZoom = viewModel::adjustZoom,
                                onMoveObserver = viewModel::moveObserverTo,
                                onMoveVehicle = viewModel::moveVehicleTo,
                                onEndVehicleDrag = viewModel::endVehicleDrag,
                                onScrubRoadPass = viewModel::scrubRoadPass,
                                onSetSteerTarget = viewModel::setSteerTarget,
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxHeight(),
                            )
                            SpectrogramCard(
                                simState = viewModel.simState,
                                vehicle = uiState.selectedVehicle,
                                specViewMode = uiState.specViewMode,
                                showCurveGuide = uiState.showCurveGuide,
                                onCycleSpecViewMode = viewModel::cycleSpecViewMode,
                                onToggleCurveGuide = viewModel::toggleCurveGuide,
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxHeight(),
                            )
                        }
                        ControlDeck(
                            vehicle = uiState.selectedVehicle,
                            selectedMedium = uiState.selectedMedium,
                            speedMs = uiState.speedMs,
                            distanceM = uiState.distanceM,
                            isBoosted = uiState.isBoosted,
                            onSelectMedium = viewModel::selectMedium,
                            onSpeedChange = viewModel::updateSpeed,
                            onDistanceChange = viewModel::updateDistance,
                            onSetBoosted = viewModel::setBoosted,
                            onResetDefaults = viewModel::resetVehicleDefaults,
                            onRestartPass = viewModel::restartPass,
                        )
                    }
                } else {
                    // Generous fixed-height cards in scrollable portrait layout so Note 8 font scaling never squishes Map/Spectrogram
                    val scrollState = rememberScrollState()
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .verticalScroll(scrollState),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        TerrainMapCard(
                            simState = viewModel.simState,
                            vehicle = uiState.selectedVehicle,
                            speedMs = uiState.speedMs,
                            distanceM = uiState.distanceM,
                            speedOfSoundMs = uiState.selectedMedium.speedOfSoundMs,
                            isBoosted = uiState.isBoosted,
                            freeSteerMode = uiState.freeSteerMode,
                            mapZoom = uiState.mapZoom,
                            onToggleSteerMode = viewModel::setFreeSteerMode,
                            onAdjustZoom = viewModel::adjustZoom,
                            onMoveObserver = viewModel::moveObserverTo,
                            onMoveVehicle = viewModel::moveVehicleTo,
                            onEndVehicleDrag = viewModel::endVehicleDrag,
                            onScrubRoadPass = viewModel::scrubRoadPass,
                            onSetSteerTarget = viewModel::setSteerTarget,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(236.dp),
                        )
                        SpectrogramCard(
                            simState = viewModel.simState,
                            vehicle = uiState.selectedVehicle,
                            specViewMode = uiState.specViewMode,
                            showCurveGuide = uiState.showCurveGuide,
                            onCycleSpecViewMode = viewModel::cycleSpecViewMode,
                            onToggleCurveGuide = viewModel::toggleCurveGuide,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(174.dp),
                        )
                        ControlDeck(
                            vehicle = uiState.selectedVehicle,
                            selectedMedium = uiState.selectedMedium,
                            speedMs = uiState.speedMs,
                            distanceM = uiState.distanceM,
                            isBoosted = uiState.isBoosted,
                            onSelectMedium = viewModel::selectMedium,
                            onSpeedChange = viewModel::updateSpeed,
                            onDistanceChange = viewModel::updateDistance,
                            onSetBoosted = viewModel::setBoosted,
                            onResetDefaults = viewModel::resetVehicleDefaults,
                            onRestartPass = viewModel::restartPass,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun HeaderBar(
    telemetry: HudTelemetry,
    isPlaying: Boolean,
    isMuted: Boolean,
    onTogglePlay: () -> Unit,
    onToggleMute: () -> Unit,
    onOpenDsp: () -> Unit,
) {
    val phaseText = when (telemetry.phase) {
        DopplerPhase.APPROACHING -> stringResource(R.string.phase_approaching)
        DopplerPhase.CPA -> stringResource(R.string.phase_cpa)
        DopplerPhase.RECEDING -> stringResource(R.string.phase_receding)
        DopplerPhase.SUPERSONIC -> stringResource(R.string.phase_supersonic)
    }
    val phaseColor = when (telemetry.phase) {
        DopplerPhase.APPROACHING -> DopplerCyan
        DopplerPhase.CPA -> DopplerEmerald
        DopplerPhase.RECEDING -> DopplerAmber
        DopplerPhase.SUPERSONIC -> DopplerCoral
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            modifier = Modifier.weight(1f),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = DopplerCyan.copy(alpha = 0.14f),
                border = BorderStroke(1.dp, DopplerCyan.copy(alpha = 0.45f)),
            ) {
                Icon(
                    imageVector = Icons.Rounded.GraphicEq,
                    contentDescription = stringResource(R.string.app_name),
                    tint = DopplerCyan,
                    modifier = Modifier
                        .padding(6.dp)
                        .size(18.dp),
                )
            }
            Spacer(modifier = Modifier.width(8.dp))
            Column {
                Text(
                    text = stringResource(R.string.app_name),
                    style = MaterialTheme.typography.titleLarge,
                    fontSize = 18.sp,
                    color = TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = phaseColor.copy(alpha = 0.15f),
                    ) {
                        Text(
                            text = phaseText,
                            style = MaterialTheme.typography.labelSmall,
                            color = phaseColor,
                            maxLines = 1,
                            softWrap = false,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp),
                        )
                    }
                    Text(
                        text = "v${BuildConfig.VERSION_NAME}",
                        style = MaterialTheme.typography.labelSmall,
                        color = TextMuted,
                        maxLines = 1,
                        softWrap = false,
                    )
                }
            }
        }

        Row(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(
                onClick = onOpenDsp,
                modifier = Modifier
                    .size(44.dp)
                    .testTag("open_dsp_button"),
                colors = IconButtonDefaults.iconButtonColors(
                    containerColor = LabSurfaceElevated,
                    contentColor = DopplerCyan,
                ),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Memory,
                    contentDescription = stringResource(R.string.action_dsp_info),
                )
            }

            IconButton(
                onClick = onToggleMute,
                modifier = Modifier
                    .size(44.dp)
                    .testTag("mute_button"),
                colors = IconButtonDefaults.iconButtonColors(
                    containerColor = LabSurfaceElevated,
                    contentColor = if (isMuted) TextMuted else DopplerEmerald,
                ),
            ) {
                Icon(
                    imageVector = if (isMuted) {
                        Icons.AutoMirrored.Rounded.VolumeOff
                    } else {
                        Icons.AutoMirrored.Rounded.VolumeUp
                    },
                    contentDescription = stringResource(
                        if (isMuted) R.string.action_unmute else R.string.action_mute,
                    ),
                )
            }

            IconButton(
                onClick = onTogglePlay,
                modifier = Modifier
                    .size(44.dp)
                    .testTag("play_pause_button"),
                colors = IconButtonDefaults.iconButtonColors(
                    containerColor = if (isPlaying) DopplerCyan else LabSurfaceElevated,
                    contentColor = if (isPlaying) LabBackground else TextPrimary,
                ),
            ) {
                Icon(
                    imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                    contentDescription = stringResource(
                        if (isPlaying) R.string.action_pause else R.string.action_play,
                    ),
                )
            }
        }
    }
}

@Composable
private fun TelemetryStrip(telemetry: HudTelemetry) {
    val centsSign = if (telemetry.detuneCents >= 0f) "+" else ""
    val centsColor = when {
        telemetry.detuneCents > 15f -> DopplerCyan
        telemetry.detuneCents < -15f -> DopplerAmber
        else -> DopplerEmerald
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        TelemetryMetricPill(
            label = stringResource(R.string.label_emitted),
            value = "${telemetry.emittedFreqHz.roundToInt()} Hz",
            valueColor = DopplerEmerald,
            modifier = Modifier.weight(1f),
        )
        TelemetryMetricPill(
            label = stringResource(R.string.label_observed),
            value = "${telemetry.observedFreqHz.roundToInt()} Hz",
            valueColor = TextPrimary,
            modifier = Modifier.weight(1f),
        )
        TelemetryMetricPill(
            label = stringResource(R.string.label_detune),
            value = "$centsSign${telemetry.detuneCents.roundToInt()} ¢",
            valueColor = centsColor,
            modifier = Modifier.weight(1f),
        )
    }
}

@Composable
private fun TelemetryMetricPill(
    label: String,
    value: String,
    valueColor: Color,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(10.dp),
        color = LabSurface,
        border = BorderStroke(1.dp, LabOutline),
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
            horizontalAlignment = Alignment.Start,
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = TextMuted,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = value,
                style = MonoReadoutStyle.copy(fontSize = 14.sp),
                color = valueColor,
                maxLines = 1,
                softWrap = false,
            )
        }
    }
}
