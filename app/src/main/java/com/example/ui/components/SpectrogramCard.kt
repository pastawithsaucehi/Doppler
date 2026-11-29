package com.example.ui.components

import android.graphics.Paint
import android.graphics.Rect
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.model.VehicleProfile
import com.example.simulation.DopplerSimulationState
import com.example.ui.theme.DopplerAmber
import com.example.ui.theme.DopplerCyan
import com.example.ui.theme.DopplerEmerald
import com.example.ui.theme.LabOutline
import com.example.ui.theme.LabSurface
import com.example.ui.theme.LabSurfaceElevated
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextSecondary

@Composable
fun SpectrogramCard(
    simState: DopplerSimulationState,
    vehicle: VehicleProfile,
    showCurveGuide: Boolean,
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

    Surface(
        modifier = modifier.testTag("spectrogram_card"),
        shape = RoundedCornerShape(16.dp),
        color = LabSurface,
        border = BorderStroke(1.dp, LabOutline),
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Dedicated non-overlapping Spectrogram Header
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(R.string.label_spectrogram),
                    style = MaterialTheme.typography.titleSmall,
                    fontSize = 11.sp,
                    color = TextSecondary,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )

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
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                    )
                }
            }

            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val tick = simState.specRenderTick
                    @Suppress("UNUSED_VARIABLE")
                    val unusedTick = tick

                    val spec = simState.spectrogram
                    val specW = spec.width
                    val specH = spec.height
                    val writeCol = spec.writeCol

                    val plotLeft = 48.dp.toPx()
                    val plotRight = (size.width - 14.dp.toPx()).coerceAtLeast(plotLeft + 20f)
                    val plotWidth = plotRight - plotLeft
                    val plotHeight = size.height

                    // 1. Blit circular waterfall spectrogram in 2 zero-copy slices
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

                    // 2. Horizontal frequency reference gridlines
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

                    // 3. Optional analytical S-Curve overlay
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
                                color = DopplerCyan.copy(alpha = 0.55f),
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

                    // 4. Live right-edge frequency dot
                    val liveY = (plotHeight * (1f - (simState.currentSample.observedFreqHz / maxF)))
                        .coerceIn(3f, plotHeight - 3f)
                    drawCircle(
                        color = DopplerAmber,
                        radius = 4.dp.toPx(),
                        center = Offset(plotRight - 2.dp.toPx(), liveY),
                    )

                    // 5. Mini dB level bar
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

                // Y-axis frequency scale labels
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
