package com.example.ui.components

import android.graphics.Paint
import android.graphics.Rect
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.model.SpecViewMode
import com.example.model.VehicleProfile
import com.example.simulation.DopplerSimulationState
import com.example.ui.theme.DopplerAmber
import com.example.ui.theme.DopplerCoral
import com.example.ui.theme.DopplerCyan
import com.example.ui.theme.DopplerEmerald
import com.example.ui.theme.LabOutline
import com.example.ui.theme.LabSurface
import com.example.ui.theme.LabSurfaceElevated
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextSecondary
import kotlin.math.PI
import kotlin.math.sin

@Composable
fun SpectrogramCard(
    simState: DopplerSimulationState,
    vehicle: VehicleProfile,
    specViewMode: SpecViewMode,
    showCurveGuide: Boolean,
    onCycleSpecViewMode: () -> Unit,
    onToggleCurveGuide: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val specPaint = remember { Paint(Paint.FILTER_BITMAP_FLAG) }
    val srcRect1 = remember { Rect() }
    val dstRect1 = remember { Rect() }
    val srcRect2 = remember { Rect() }
    val dstRect2 = remember { Rect() }
    val gridDash = remember { PathEffect.dashPathEffect(floatArrayOf(6f, 8f), 0f) }
    val curveDash = remember { PathEffect.dashPathEffect(floatArrayOf(10f, 6f), 0f) }
    val sCurvePath = remember { Path() }
    val wavePath = remember { Path() }

    val titleRes = when (specViewMode) {
        SpecViewMode.DUAL -> R.string.label_dual_scope
        SpecViewMode.SPECTROGRAM -> R.string.label_spectrogram
        SpecViewMode.WAVEFORM -> R.string.label_waveform
    }
    val modeLabelRes = when (specViewMode) {
        SpecViewMode.DUAL -> R.string.spec_mode_dual
        SpecViewMode.SPECTROGRAM -> R.string.spec_mode_spec
        SpecViewMode.WAVEFORM -> R.string.spec_mode_wave
    }

    Surface(
        modifier = modifier.testTag("spectrogram_card"),
        shape = RoundedCornerShape(16.dp),
        color = LabSurface,
        border = BorderStroke(1.dp, LabOutline),
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(titleRes),
                    style = MaterialTheme.typography.titleSmall,
                    fontSize = 11.sp,
                    color = TextSecondary,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )

                Surface(
                    onClick = onCycleSpecViewMode,
                    shape = RoundedCornerShape(8.dp),
                    color = DopplerEmerald.copy(alpha = 0.16f),
                    border = BorderStroke(1.dp, DopplerEmerald.copy(alpha = 0.7f)),
                    modifier = Modifier.testTag("cycle_spec_mode_button"),
                ) {
                    Text(
                        text = stringResource(modeLabelRes),
                        style = MaterialTheme.typography.labelSmall,
                        color = DopplerEmerald,
                        maxLines = 1,
                        softWrap = false,
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
                    )
                }

                if (specViewMode != SpecViewMode.WAVEFORM) {
                    Spacer(modifier = Modifier.width(2.dp))
                    Surface(
                        onClick = onToggleCurveGuide,
                        shape = RoundedCornerShape(8.dp),
                        color = if (showCurveGuide) DopplerCyan.copy(alpha = 0.18f) else LabSurfaceElevated,
                        border = BorderStroke(
                            1.dp,
                            if (showCurveGuide) DopplerCyan else LabOutline,
                        ),
                        modifier = Modifier.testTag("toggle_curve_guide_button"),
                    ) {
                        Text(
                            text = stringResource(R.string.action_toggle_curve),
                            style = MaterialTheme.typography.labelSmall,
                            color = if (showCurveGuide) DopplerCyan else TextSecondary,
                            maxLines = 1,
                            softWrap = false,
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
                        )
                    }
                }
            }

            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    // Wave mode updates at 60Hz map tick; Spec & Dual keep lightweight 32Hz waterfall tick
                    val tick = if (specViewMode == SpecViewMode.WAVEFORM) {
                        simState.renderTick
                    } else {
                        simState.specRenderTick
                    }
                    @Suppress("UNUSED_VARIABLE")
                    val unusedTick = tick

                    val showSpec = specViewMode != SpecViewMode.WAVEFORM
                    val showWave = specViewMode != SpecViewMode.SPECTROGRAM

                    val plotLeft = if (showSpec) 48.dp.toPx() else 12.dp.toPx()
                    val plotRight = (size.width - 14.dp.toPx()).coerceAtLeast(plotLeft + 20f)
                    val plotWidth = plotRight - plotLeft
                    val plotHeight = size.height

                    if (showSpec) {
                        val spec = simState.spectrogram
                        val specW = spec.width
                        val specH = spec.height
                        val writeCol = spec.writeCol

                        drawIntoCanvas { canvas ->
                            val native = canvas.nativeCanvas
                            val splitFraction = (specW - writeCol).toFloat() / specW.toFloat()
                            val dstSplitX = (plotLeft + plotWidth * splitFraction).toInt()

                            if (writeCol < specW) {
                                srcRect1.set(writeCol, 0, specW, specH)
                                dstRect1.set(plotLeft.toInt(), 0, dstSplitX, plotHeight.toInt())
                                native.drawBitmap(spec.bitmap, srcRect1, dstRect1, specPaint)
                            }
                            if (writeCol > 0) {
                                srcRect2.set(0, 0, writeCol, specH)
                                dstRect2.set(dstSplitX, 0, plotRight.toInt(), plotHeight.toInt())
                                native.drawBitmap(spec.bitmap, srcRect2, dstRect2, specPaint)
                            }
                        }

                        val maxF = vehicle.maxSpecFreqHz
                        val stepHz = if (maxF >= 2200f) 500f else 400f
                        var f = stepHz
                        while (f < maxF) {
                            val y = plotHeight * (1f - (f / maxF))
                            drawLine(
                                color = Color.White.copy(alpha = 0.14f),
                                start = Offset(plotLeft, y),
                                end = Offset(plotRight, y),
                                strokeWidth = 1.dp.toPx(),
                                pathEffect = gridDash,
                            )
                            f += stepHz
                        }

                        val f0Y = (plotHeight * (1f - (vehicle.baseFreqHz / maxF))).coerceIn(2f, plotHeight - 2f)
                        drawLine(
                            color = DopplerEmerald.copy(alpha = 0.42f),
                            start = Offset(plotLeft, f0Y),
                            end = Offset(plotRight, f0Y),
                            strokeWidth = 1.dp.toPx(),
                            pathEffect = gridDash,
                        )

                        if (showCurveGuide) {
                            val curve = simState.analyticCurve
                            val n = curve.size
                            if (n > 1) {
                                sCurvePath.reset()
                                for (i in 0 until n) {
                                    val u = i.toFloat() / (n - 1).toFloat()
                                    val cx = plotLeft + u * plotWidth
                                    val cy = (plotHeight * (1f - (curve[i] / maxF))).coerceIn(4f, plotHeight - 4f)
                                    if (i == 0) sCurvePath.moveTo(cx, cy) else sCurvePath.lineTo(cx, cy)
                                }
                                drawPath(
                                    path = sCurvePath,
                                    color = DopplerCyan.copy(alpha = 0.62f),
                                    style = Stroke(
                                        width = 1.8.dp.toPx(),
                                        pathEffect = curveDash,
                                        cap = StrokeCap.Round,
                                    ),
                                )

                                val normPass = ((simState.sourceX / simState.halfPassSpan.coerceAtLeast(1f)) + 1f) * 0.5f
                                val cursorX = plotLeft + normPass.coerceIn(0f, 1f) * plotWidth
                                val cursorY = (plotHeight * (1f - (simState.currentSample.observedFreqHz / maxF)))
                                    .coerceIn(4f, plotHeight - 4f)

                                drawCircle(
                                    color = DopplerCyan.copy(alpha = 0.35f),
                                    radius = 8.dp.toPx(),
                                    center = Offset(cursorX, cursorY),
                                )
                                drawCircle(
                                    color = Color.White,
                                    radius = 3.5.dp.toPx(),
                                    center = Offset(cursorX, cursorY),
                                )
                            }
                        }

                        val liveY = (plotHeight * (1f - (simState.currentSample.observedFreqHz / maxF)))
                            .coerceIn(3f, plotHeight - 3f)
                        drawCircle(
                            color = DopplerAmber,
                            radius = 4.dp.toPx(),
                            center = Offset(plotRight - 2.dp.toPx(), liveY),
                        )
                    }

                    if (showWave) {
                        val scopeTop = if (specViewMode == SpecViewMode.DUAL) plotHeight * 0.04f else plotHeight * 0.08f
                        val scopeHeight = if (specViewMode == SpecViewMode.DUAL) plotHeight * 0.38f else plotHeight * 0.84f
                        drawLiveOscilloscope(
                            wavePath = wavePath,
                            simState = simState,
                            vehicle = vehicle,
                            left = plotLeft,
                            top = scopeTop,
                            width = plotWidth,
                            height = scopeHeight,
                            gridDash = gridDash,
                            isOverlay = specViewMode == SpecViewMode.DUAL,
                        )
                    }

                    // Mini dB level bar on right edge
                    val dbNorm = ((simState.currentSample.relativeDb - 28f) / 74f).coerceIn(0.04f, 1f)
                    val barLeft = plotRight + 4.dp.toPx()
                    val barWidth = 6.dp.toPx()
                    val barTop = plotHeight * (1f - dbNorm)
                    drawRect(
                        color = LabSurfaceElevated,
                        topLeft = Offset(barLeft, 0f),
                        size = Size(barWidth, plotHeight),
                    )
                    drawRect(
                        color = if (dbNorm > 0.78f) DopplerAmber else DopplerEmerald,
                        topLeft = Offset(barLeft, barTop),
                        size = Size(barWidth, plotHeight - barTop),
                    )
                }

                if (specViewMode != SpecViewMode.WAVEFORM) {
                    val maxF = vehicle.maxSpecFreqHz
                    val topLabel = "${maxF / 1000f}k"
                    val midLabel = "${(maxF * 0.5f) / 1000f}k"
                    Column(
                        modifier = Modifier
                            .fillMaxHeight()
                            .width(46.dp)
                            .padding(vertical = 4.dp, horizontal = 4.dp),
                        verticalArrangement = Arrangement.SpaceBetween,
                        horizontalAlignment = Alignment.End,
                    ) {
                        Text(topLabel, style = MaterialTheme.typography.labelSmall, color = TextMuted, maxLines = 1, softWrap = false)
                        Text(midLabel, style = MaterialTheme.typography.labelSmall, color = TextMuted, maxLines = 1, softWrap = false)
                        Text("0Hz", style = MaterialTheme.typography.labelSmall, color = TextMuted, maxLines = 1, softWrap = false)
                    }
                }
            }
        }
    }
}

private fun DrawScope.drawLiveOscilloscope(
    wavePath: Path,
    simState: DopplerSimulationState,
    vehicle: VehicleProfile,
    left: Float,
    top: Float,
    width: Float,
    height: Float,
    gridDash: PathEffect,
    isOverlay: Boolean,
) {
    val midY = top + height * 0.5f
    if (isOverlay) {
        drawRect(
            brush = Brush.verticalGradient(
                colors = listOf(Color(0xB80A101B), Color(0x680A101B), Color.Transparent),
                startY = top,
                endY = top + height + 8.dp.toPx(),
            ),
            topLeft = Offset(left, 0f),
            size = Size(width, top + height + 8.dp.toPx()),
        )
    } else {
        // Oscilloscope grid
        drawLine(
            color = Color.White.copy(alpha = 0.14f),
            start = Offset(left, midY),
            end = Offset(left + width, midY),
            strokeWidth = 1.dp.toPx(),
            pathEffect = gridDash,
        )
        drawLine(
            color = Color.White.copy(alpha = 0.09f),
            start = Offset(left, top + height * 0.25f),
            end = Offset(left + width, top + height * 0.25f),
            strokeWidth = 1.dp.toPx(),
            pathEffect = gridDash,
        )
        drawLine(
            color = Color.White.copy(alpha = 0.09f),
            start = Offset(left, top + height * 0.75f),
            end = Offset(left + width, top + height * 0.75f),
            strokeWidth = 1.dp.toPx(),
            pathEffect = gridDash,
        )
    }

    val sample = simState.currentSample
    val ratio = sample.dopplerRatio
    val waveColor = when {
        sample.machNumber >= 1.0f -> DopplerCoral
        ratio > 1.03f -> DopplerCyan
        ratio < 0.97f -> DopplerAmber
        else -> DopplerEmerald
    }

    val ampPx = (height * 0.42f) * (0.35f + 0.65f * sample.gain)
    val cycles = (3.5f * ratio).coerceIn(1.2f, 12.0f)
    val phaseOffset = simState.simTimeSec * 14f * ratio
    val mults = vehicle.harmonicMultipliers
    val weights = vehicle.harmonicWeights
    val hCount = minOf(mults.size, weights.size, 3)

    val vertices = 76
    wavePath.reset()
    val twoPi = (2.0 * PI).toFloat()
    for (i in 0 until vertices) {
        val u = i.toFloat() / (vertices - 1).toFloat()
        val x = left + u * width
        val theta = u * cycles * twoPi - phaseOffset
        var sum = 0f
        var norm = 0f
        for (h in 0 until hCount) {
            val w = weights[h]
            sum += sin((theta * mults[h]).toDouble()).toFloat() * w
            norm += w
        }
        val y = midY - (sum / norm.coerceAtLeast(1f)) * ampPx
        if (i == 0) wavePath.moveTo(x, y) else wavePath.lineTo(x, y)
    }

    // Glow pass + crisp core trace
    drawPath(
        path = wavePath,
        color = waveColor.copy(alpha = if (isOverlay) 0.28f else 0.34f),
        style = Stroke(width = 4.5.dp.toPx(), cap = StrokeCap.Round),
    )
    drawPath(
        path = wavePath,
        color = waveColor.copy(alpha = if (isOverlay) 0.92f else 0.98f),
        style = Stroke(width = 1.8.dp.toPx(), cap = StrokeCap.Round),
    )
}
