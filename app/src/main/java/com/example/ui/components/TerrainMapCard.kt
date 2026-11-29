package com.example.ui.components

import android.graphics.Bitmap
import android.graphics.Canvas as AndroidCanvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path as AndroidPath
import android.graphics.Shader
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Gamepad
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.Route
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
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
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.model.TerrainType
import com.example.model.VehicleProfile
import com.example.physics.DopplerPhysics
import com.example.simulation.DopplerSimulationState
import com.example.ui.theme.DopplerAmber
import com.example.ui.theme.DopplerCoral
import com.example.ui.theme.DopplerCyan
import com.example.ui.theme.DopplerEmerald
import com.example.ui.theme.LabOutline
import com.example.ui.theme.LabSurface
import com.example.ui.theme.LabSurfaceElevated
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.tan

private enum class MapDragTarget {
    NONE,
    OBSERVER,
    VEHICLE,
    MAP_SURFACE,
}

@Composable
fun TerrainMapCard(
    simState: DopplerSimulationState,
    vehicle: VehicleProfile,
    speedMs: Float,
    distanceM: Float,
    speedOfSoundMs: Float,
    isBoosted: Boolean,
    freeSteerMode: Boolean,
    mapZoom: Float,
    onToggleSteerMode: (Boolean) -> Unit,
    onAdjustZoom: (Float) -> Unit,
    onMoveObserver: (worldX: Float, worldY: Float) -> Unit,
    onMoveVehicle: (worldX: Float, worldY: Float) -> Unit,
    onEndVehicleDrag: () -> Unit,
    onScrubRoadPass: (worldX: Float, newDistanceM: Float?) -> Unit,
    onSetSteerTarget: (worldX: Float?, worldY: Float?) -> Unit,
    modifier: Modifier = Modifier,
) {
    var canvasSize by remember { mutableStateOf(IntSize.Zero) }
    val pxPerMeter = remember(canvasSize, mapZoom) {
        val w = canvasSize.width.toFloat().coerceAtLeast(1f)
        // Zoomed-in local scale: ~155m across width at 1.0x zoom (1:1 isotropic X/Y)
        (w / 155.0f) * mapZoom
    }

    val cachedTerrain = remember(canvasSize, vehicle.terrainType, mapZoom) {
        if (canvasSize.width > 0 && canvasSize.height > 0) {
            renderZoomedLocalMapBitmap(
                width = canvasSize.width,
                height = canvasSize.height,
                terrainType = vehicle.terrainType,
                pxPerMeter = pxPerMeter,
            )
        } else {
            null
        }
    }

    val bitmapPaint = remember { Paint(Paint.FILTER_BITMAP_FLAG) }
    val distTextPaint = remember {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFFE2E8F0.toInt()
            textSize = 28f
            textAlign = Paint.Align.CENTER
            isFakeBoldText = true
        }
    }
    val distBgPaint = remember {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xCC0F1623.toInt()
            style = Paint.Style.FILL
        }
    }
    val roadDashEffect = remember { PathEffect.dashPathEffect(floatArrayOf(18f, 14f), 0f) }
    val airDashEffect = remember { PathEffect.dashPathEffect(floatArrayOf(12f, 10f), 0f) }
    val fineDashEffect = remember { PathEffect.dashPathEffect(floatArrayOf(6f, 8f), 0f) }

    var activeDragTarget by remember { mutableStateOf(MapDragTarget.NONE) }

    Surface(
        modifier = modifier.testTag("terrain_map_card"),
        shape = RoundedCornerShape(16.dp),
        color = LabSurface,
        border = BorderStroke(1.dp, LabOutline),
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Dedicated non-overlapping Map Toolbar Strip
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                MapModePill(
                    label = stringResource(R.string.mode_road_pass),
                    icon = Icons.Rounded.Route,
                    selected = !freeSteerMode,
                    accent = DopplerCyan,
                    onClick = { onToggleSteerMode(false) },
                    tag = "mode_road_pass_button",
                )
                MapModePill(
                    label = stringResource(R.string.mode_free_steer),
                    icon = Icons.Rounded.Gamepad,
                    selected = freeSteerMode,
                    accent = DopplerAmber,
                    onClick = { onToggleSteerMode(true) },
                    tag = "mode_free_steer_button",
                )

                Text(
                    text = "${mapBiomeShort(vehicle.terrainType)} • ${String.format("%.1f", mapZoom)}x",
                    style = MaterialTheme.typography.labelSmall,
                    color = TextSecondary,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.End,
                    modifier = Modifier.weight(1f),
                )

                Row(
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Surface(
                        onClick = { onAdjustZoom(-0.25f) },
                        shape = RoundedCornerShape(8.dp),
                        color = LabSurfaceElevated,
                        border = BorderStroke(1.dp, LabOutline),
                        modifier = Modifier
                            .size(36.dp)
                            .testTag("map_zoom_out_button"),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Rounded.Remove,
                                contentDescription = stringResource(R.string.action_zoom_out),
                                tint = TextPrimary,
                                modifier = Modifier.size(16.dp),
                            )
                        }
                    }
                    Surface(
                        onClick = { onAdjustZoom(0.25f) },
                        shape = RoundedCornerShape(8.dp),
                        color = LabSurfaceElevated,
                        border = BorderStroke(1.dp, LabOutline),
                        modifier = Modifier
                            .size(36.dp)
                            .testTag("map_zoom_in_button"),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Rounded.Add,
                                contentDescription = stringResource(R.string.action_zoom_in),
                                tint = TextPrimary,
                                modifier = Modifier.size(16.dp),
                            )
                        }
                    }
                }
            }

            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
            ) {
                Canvas(
                    modifier = Modifier
                        .fillMaxSize()
                        .onSizeChanged { canvasSize = it }
                    .pointerInput(freeSteerMode, pxPerMeter, speedMs, distanceM) {
                        detectTapGestures { offset ->
                            val w = size.width.toFloat().coerceAtLeast(1f)
                            val h = size.height.toFloat().coerceAtLeast(1f)
                            val originX = w * 0.5f
                            val originY = h * 0.68f
                            val worldX = (offset.x - originX) / pxPerMeter
                            val worldY = (offset.y - originY) / pxPerMeter

                            if (freeSteerMode) {
                                onSetSteerTarget(worldX, worldY)
                            } else {
                                val dist = abs(simState.observerY - worldY)
                                    .coerceIn(DopplerPhysics.MIN_DISTANCE_M, DopplerPhysics.MAX_DISTANCE_M)
                                onScrubRoadPass(worldX, dist)
                            }
                        }
                    }
                    .pointerInput(freeSteerMode, pxPerMeter, speedMs, distanceM) {
                        detectDragGestures(
                            onDragStart = { start ->
                                val w = size.width.toFloat().coerceAtLeast(1f)
                                val h = size.height.toFloat().coerceAtLeast(1f)
                                val originX = w * 0.5f
                                val originY = h * 0.68f
                                val obsScreenX = originX + simState.observerX * pxPerMeter
                                val obsScreenY = originY + simState.observerY * pxPerMeter
                                val vehScreenX = originX + simState.sourceX * pxPerMeter
                                val vehScreenY = originY + simState.sourceY * pxPerMeter

                                val hitRadius = 40.dp.toPx()
                                val distToObs = hypot(
                                    (start.x - obsScreenX).toDouble(),
                                    (start.y - obsScreenY).toDouble(),
                                ).toFloat()
                                val distToVeh = hypot(
                                    (start.x - vehScreenX).toDouble(),
                                    (start.y - vehScreenY).toDouble(),
                                ).toFloat()

                                activeDragTarget = when {
                                    distToVeh <= hitRadius && distToVeh <= distToObs -> MapDragTarget.VEHICLE
                                    distToObs <= hitRadius -> MapDragTarget.OBSERVER
                                    else -> MapDragTarget.MAP_SURFACE
                                }
                            },
                            onDragEnd = {
                                if (activeDragTarget == MapDragTarget.VEHICLE) onEndVehicleDrag()
                                activeDragTarget = MapDragTarget.NONE
                                if (freeSteerMode) onSetSteerTarget(null, null)
                            },
                            onDragCancel = {
                                if (activeDragTarget == MapDragTarget.VEHICLE) onEndVehicleDrag()
                                activeDragTarget = MapDragTarget.NONE
                                if (freeSteerMode) onSetSteerTarget(null, null)
                            },
                        ) { change, _ ->
                            change.consume()
                            val w = size.width.toFloat().coerceAtLeast(1f)
                            val h = size.height.toFloat().coerceAtLeast(1f)
                            val originX = w * 0.5f
                            val originY = h * 0.68f
                            val worldX = (change.position.x - originX) / pxPerMeter
                            val worldY = (change.position.y - originY) / pxPerMeter

                            when (activeDragTarget) {
                                MapDragTarget.VEHICLE -> onMoveVehicle(worldX, worldY)
                                MapDragTarget.OBSERVER -> onMoveObserver(worldX, worldY)
                                MapDragTarget.MAP_SURFACE, MapDragTarget.NONE -> {
                                    if (freeSteerMode) {
                                        onSetSteerTarget(worldX, worldY)
                                    } else {
                                        val dist = abs(simState.observerY - worldY)
                                            .coerceIn(DopplerPhysics.MIN_DISTANCE_M, DopplerPhysics.MAX_DISTANCE_M)
                                        onScrubRoadPass(worldX, dist)
                                    }
                                }
                            }
                        }
                    },
            ) {
                val tick = simState.renderTick
                @Suppress("UNUSED_VARIABLE")
                val unusedTick = tick

                // 1. Blit pre-baked zoomed-in local cartographic terrain bitmap
                cachedTerrain?.let { bmp ->
                    drawIntoCanvas { canvas ->
                        canvas.nativeCanvas.drawBitmap(bmp, 0f, 0f, bitmapPaint)
                    }
                }

                val w = size.width
                val h = size.height
                val originX = w * 0.5f
                val originY = h * 0.68f

                val obsScreenX = originX + simState.observerX * pxPerMeter
                val obsScreenY = originY + simState.observerY * pxPerMeter
                val vehScreenX = originX + simState.sourceX * pxPerMeter
                val vehScreenY = originY + simState.sourceY * pxPerMeter

                // 2. Dynamic Road / Circuit / Flight Corridor (aligned with road pass lane)
                val roadY = originY + (simState.observerY - distanceM) * pxPerMeter
                drawDynamicCorridor(
                    vehicle = vehicle,
                    corridorY = roadY,
                    width = w,
                    centerX = obsScreenX,
                    pxPerMeter = pxPerMeter,
                    roadDashEffect = roadDashEffect,
                    airDashEffect = airDashEffect,
                    dimmed = freeSteerMode,
                )

                // 3. Sightline vector from vehicle to Observer Mic + live relative distance badge
                drawLine(
                    color = DopplerCyan.copy(alpha = 0.62f),
                    start = Offset(vehScreenX, vehScreenY),
                    end = Offset(obsScreenX, obsScreenY),
                    strokeWidth = 1.6.dp.toPx(),
                    pathEffect = fineDashEffect,
                )
                val midX = (vehScreenX + obsScreenX) * 0.5f
                val midY = (vehScreenY + obsScreenY) * 0.5f
                val distLabel = "r = ${simState.currentSample.radialDistance.roundToInt()}m"
                drawIntoCanvas { canvas ->
                    val pillW = 34.dp.toPx()
                    val pillH = 11.dp.toPx()
                    canvas.nativeCanvas.drawRoundRect(
                        midX - pillW,
                        midY - pillH,
                        midX + pillW,
                        midY + pillH,
                        8f,
                        8f,
                        distBgPaint,
                    )
                    distTextPaint.textSize = 11.sp.toPx()
                    canvas.nativeCanvas.drawText(
                        distLabel,
                        midX,
                        midY + 4.dp.toPx(),
                        distTextPaint,
                    )
                }

                // 4. Steer Target Reticle when touching in Free Steer mode
                val steerTx = simState.steerTargetX
                val steerTy = simState.steerTargetY
                if (freeSteerMode && steerTx != null && steerTy != null) {
                    val tx = originX + steerTx * pxPerMeter
                    val ty = originY + steerTy * pxPerMeter
                    drawCircle(
                        color = DopplerAmber.copy(alpha = 0.75f),
                        radius = 12.dp.toPx(),
                        center = Offset(tx, ty),
                        style = Stroke(width = 1.5.dp.toPx(), pathEffect = fineDashEffect),
                    )
                    drawCircle(
                        color = DopplerAmber,
                        radius = 3.dp.toPx(),
                        center = Offset(tx, ty),
                    )
                }

                // 4b. Glowing Vehicle Motion Trail (zero-allocation ring buffer)
                if (simState.trailCount >= 2) {
                    val cap = simState.trailCapacity
                    val count = simState.trailCount
                    val startIdx = (simState.trailHead - count + cap) % cap
                    val trailColor = if (isBoosted) DopplerCoral else Color(vehicle.accentHex)
                    var prevX = 0f
                    var prevY = 0f
                    for (i in 0 until count) {
                        val idx = (startIdx + i) % cap
                        val sx = originX + simState.trailX[idx] * pxPerMeter
                        val sy = originY + simState.trailY[idx] * pxPerMeter
                        if (i > 0) {
                            val t = i.toFloat() / count.toFloat()
                            val dx = sx - prevX
                            val dy = sy - prevY
                            if (dx * dx + dy * dy < (w * 0.45f) * (w * 0.45f)) {
                                drawLine(
                                    color = trailColor.copy(alpha = t * (if (isBoosted) 0.78f else 0.48f)),
                                    start = Offset(prevX, prevY),
                                    end = Offset(sx, sy),
                                    strokeWidth = (1.2f + t * 2.4f).dp.toPx(),
                                    cap = StrokeCap.Round,
                                )
                            }
                        }
                        prevX = sx
                        prevY = sy
                    }
                }

                // 5. Isotropic Acoustic Wavefront Rings
                val now = simState.simTimeSec
                var observerHitStrength = 0f
                val hitThresholdPx = 7.dp.toPx()
                val maxVisRadius = hypot(w.toDouble(), h.toDouble()).toFloat() * 0.75f

                for (ring in simState.wavefronts) {
                    if (!ring.active) continue
                    val age = now - ring.emitTimeSec
                    if (age < 0f) continue
                    val radiusPx = age * speedOfSoundMs * pxPerMeter
                    if (radiusPx > maxVisRadius) continue

                    val rx = originX + ring.originX * pxPerMeter
                    val ry = originY + ring.originY * pxPerMeter

                    val distToObsPx = hypot((obsScreenX - rx).toDouble(), (obsScreenY - ry).toDouble()).toFloat()
                    val deltaHit = abs(radiusPx - distToObsPx)
                    if (deltaHit < hitThresholdPx) {
                        val hit = 1f - (deltaHit / hitThresholdPx)
                        if (hit > observerHitStrength) observerHitStrength = hit
                    }

                    val alpha = (1f - (radiusPx / maxVisRadius)).coerceIn(0f, 1f) * 0.68f
                    val ringColor = if (ring.approaching) DopplerCyan else DopplerAmber
                    drawCircle(
                        color = ringColor.copy(alpha = alpha),
                        radius = radiusPx,
                        center = Offset(rx, ry),
                        style = Stroke(width = 1.6.dp.toPx()),
                    )
                }

                // 6. Supersonic Mach Cone & Speed Wake oriented along 2D heading
                val headingDeg = Math.toDegrees(simState.headingRad.toDouble()).toFloat()
                val effectiveSpeed = if (isBoosted) (speedMs * 1.18f).coerceAtMost(DopplerPhysics.MAX_SPEED_MS) else speedMs
                if (effectiveSpeed >= 70f || isBoosted) {
                    val wakeLen = ((effectiveSpeed / DopplerPhysics.MAX_SPEED_MS * 56f) + if (isBoosted) 18f else 0f).dp.toPx()
                    rotate(degrees = headingDeg, pivot = Offset(vehScreenX, vehScreenY)) {
                        drawLine(
                            brush = Brush.horizontalGradient(
                                colors = listOf(
                                    Color.Transparent,
                                    (if (isBoosted) DopplerCoral else Color(vehicle.accentHex)).copy(alpha = 0.65f),
                                ),
                                startX = vehScreenX - wakeLen,
                                endX = vehScreenX,
                            ),
                            start = Offset(vehScreenX - wakeLen, vehScreenY),
                            end = Offset(vehScreenX, vehScreenY),
                            strokeWidth = if (isBoosted) 4.5.dp.toPx() else 3.dp.toPx(),
                            cap = StrokeCap.Round,
                        )
                    }
                }

                if (effectiveSpeed >= speedOfSoundMs) {
                    val sinMu = (speedOfSoundMs / effectiveSpeed).coerceIn(0.1f, 0.999f)
                    val muRad = asin(sinMu.toDouble()).toFloat()
                    val coneSlope = tan(muRad)
                    val trailLenPx = w * 0.52f
                    val dy = trailLenPx * coneSlope
                    rotate(degrees = headingDeg, pivot = Offset(vehScreenX, vehScreenY)) {
                        drawLine(
                            color = DopplerCoral.copy(alpha = 0.90f),
                            start = Offset(vehScreenX, vehScreenY),
                            end = Offset(vehScreenX - trailLenPx, vehScreenY - dy),
                            strokeWidth = 2.2.dp.toPx(),
                        )
                        drawLine(
                            color = DopplerCoral.copy(alpha = 0.90f),
                            start = Offset(vehScreenX, vehScreenY),
                            end = Offset(vehScreenX - trailLenPx, vehScreenY + dy),
                            strokeWidth = 2.2.dp.toPx(),
                        )
                    }
                }

                // 7. Draggable Observer Microphone Station + Wavefront Arrival & Sonic Boom Flash
                val boomFlash = simState.sonicBoomFlash
                if (boomFlash > 0.02f) {
                    drawCircle(
                        color = DopplerCoral.copy(alpha = boomFlash * 0.78f),
                        radius = (16f + (1f - boomFlash) * 44f).dp.toPx(),
                        center = Offset(obsScreenX, obsScreenY),
                        style = Stroke(width = (2f + boomFlash * 2.5f).dp.toPx()),
                    )
                }
                val pulseRadius = (13f + observerHitStrength * 9f).dp.toPx()
                drawCircle(
                    color = DopplerEmerald.copy(alpha = 0.22f + observerHitStrength * 0.36f),
                    radius = pulseRadius,
                    center = Offset(obsScreenX, obsScreenY),
                )
                if (activeDragTarget == MapDragTarget.OBSERVER) {
                    drawCircle(
                        color = DopplerEmerald,
                        radius = 22.dp.toPx(),
                        center = Offset(obsScreenX, obsScreenY),
                        style = Stroke(width = 2.dp.toPx()),
                    )
                }
                if (observerHitStrength > 0.12f) {
                    drawCircle(
                        color = DopplerCyan.copy(alpha = observerHitStrength * 0.72f),
                        radius = (12f + (1f - observerHitStrength) * 14f).dp.toPx(),
                        center = Offset(obsScreenX, obsScreenY),
                        style = Stroke(width = 1.6.dp.toPx()),
                    )
                }
                drawCircle(
                    color = Color(0xFF0A121D),
                    radius = 8.dp.toPx(),
                    center = Offset(obsScreenX, obsScreenY),
                )
                drawCircle(
                    color = DopplerEmerald,
                    radius = 5.5.dp.toPx(),
                    center = Offset(obsScreenX, obsScreenY),
                )
                drawCircle(
                    color = Color.White,
                    radius = 2.dp.toPx(),
                    center = Offset(obsScreenX, obsScreenY),
                )

                // 8. Moving / Draggable 2D Vehicle Marker
                if (activeDragTarget == MapDragTarget.VEHICLE) {
                    drawCircle(
                        color = Color(vehicle.accentHex),
                        radius = 24.dp.toPx(),
                        center = Offset(vehScreenX, vehScreenY),
                        style = Stroke(width = 2.dp.toPx()),
                    )
                }
                drawVehicleMarker(
                    vehicle = vehicle,
                    center = Offset(vehScreenX, vehScreenY),
                    headingDeg = headingDeg,
                    simTimeSec = now,
                )

                // 9. Calibrated Cartographic Scale Bar (25m or 50m)
                val scaleMeters = if (mapZoom >= 1.4f) 25f else 50f
                val scalePx = (scaleMeters * pxPerMeter).coerceIn(28.dp.toPx(), 110.dp.toPx())
                val sbLeft = 14.dp.toPx()
                val sbBottom = h - 14.dp.toPx()
                drawLine(
                    color = Color.White.copy(alpha = 0.85f),
                    start = Offset(sbLeft, sbBottom),
                    end = Offset(sbLeft + scalePx, sbBottom),
                    strokeWidth = 2.dp.toPx(),
                )
                drawLine(
                    color = Color.White.copy(alpha = 0.85f),
                    start = Offset(sbLeft, sbBottom - 4.dp.toPx()),
                    end = Offset(sbLeft, sbBottom + 1.dp.toPx()),
                    strokeWidth = 1.6.dp.toPx(),
                )
                drawLine(
                    color = Color.White.copy(alpha = 0.85f),
                    start = Offset(sbLeft + scalePx, sbBottom - 4.dp.toPx()),
                    end = Offset(sbLeft + scalePx, sbBottom + 1.dp.toPx()),
                    strokeWidth = 1.6.dp.toPx(),
                )
            }

                // Sonic Boom Alert Badge when shockwave hits Observer Mic
                if (simState.sonicBoomFlash > 0.15f) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = DopplerCoral.copy(alpha = 0.92f),
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .padding(top = 8.dp),
                    ) {
                        Text(
                            text = stringResource(R.string.sonic_boom_alert),
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White,
                            maxLines = 1,
                            softWrap = false,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp),
                        )
                    }
                }

                // Scale Bar Label Bottom-Left
                val scaleMeters = if (mapZoom >= 1.4f) 25 else 50
                Text(
                    text = "${scaleMeters}m",
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White.copy(alpha = 0.88f),
                    maxLines = 1,
                    softWrap = false,
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(start = 14.dp, bottom = 18.dp),
                )

                // Subtle hint pill bottom-right (non-intrusive)
                Text(
                    text = stringResource(
                        if (freeSteerMode) R.string.hint_free_steer else R.string.hint_road_pass,
                    ),
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White.copy(alpha = 0.65f),
                    maxLines = 1,
                    softWrap = false,
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(end = 10.dp, bottom = 8.dp),
                )
            }
        }
    }
}

@Composable
private fun MapModePill(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    selected: Boolean,
    accent: Color,
    onClick: () -> Unit,
    tag: String,
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(10.dp),
        color = if (selected) accent.copy(alpha = 0.22f) else LabSurfaceElevated.copy(alpha = 0.88f),
        border = BorderStroke(1.dp, if (selected) accent else LabOutline),
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .testTag(tag),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = if (selected) accent else TextSecondary,
                modifier = Modifier.size(14.dp),
            )
            Spacer(modifier = Modifier.width(4.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = if (selected) TextPrimary else TextMuted,
                maxLines = 1,
                softWrap = false,
            )
        }
    }
}

private fun mapBiomeShort(terrainType: TerrainType): String {
    return when (terrainType) {
        TerrainType.CITY_AVENUE -> "STREET"
        TerrainType.HIGHWAY_VALLEY -> "RIVER"
        TerrainType.MOUNTAIN_PASS -> "AIRSTRIP"
        TerrainType.CANYON_CORRIDOR -> "CANYON"
        TerrainType.CIRCUIT_TRACK -> "CIRCUIT"
        TerrainType.RIDGE_SURVEY -> "RIDGE"
    }
}

private fun DrawScope.drawDynamicCorridor(
    vehicle: VehicleProfile,
    corridorY: Float,
    width: Float,
    centerX: Float,
    pxPerMeter: Float,
    roadDashEffect: PathEffect,
    airDashEffect: PathEffect,
    dimmed: Boolean,
) {
    val alphaMult = if (dimmed) 0.45f else 1.0f
    when (vehicle) {
        VehicleProfile.AMBULANCE, VehicleProfile.NORMAL_CAR -> {
            // Realistic ~8m wide 2-lane street scaled isotropically by pxPerMeter
            val roadH = (8.5f * pxPerMeter).coerceIn(14.dp.toPx(), 42.dp.toPx())
            drawRect(
                color = Color(0xFF334155).copy(alpha = 0.55f * alphaMult),
                topLeft = Offset(0f, corridorY - roadH * 0.64f),
                size = Size(width, roadH * 1.28f),
            )
            drawRect(
                color = Color(0xFF1A2230).copy(alpha = 0.94f * alphaMult),
                topLeft = Offset(0f, corridorY - roadH * 0.5f),
                size = Size(width, roadH),
            )
            drawLine(
                color = Color.White.copy(alpha = 0.40f * alphaMult),
                start = Offset(0f, corridorY - roadH * 0.46f),
                end = Offset(width, corridorY - roadH * 0.46f),
                strokeWidth = 1.dp.toPx(),
            )
            drawLine(
                color = Color.White.copy(alpha = 0.40f * alphaMult),
                start = Offset(0f, corridorY + roadH * 0.46f),
                end = Offset(width, corridorY + roadH * 0.46f),
                strokeWidth = 1.dp.toPx(),
            )
            drawLine(
                color = Color(0xFFFACC15).copy(alpha = 0.80f * alphaMult),
                start = Offset(0f, corridorY),
                end = Offset(width, corridorY),
                strokeWidth = 1.4.dp.toPx(),
                pathEffect = roadDashEffect,
            )
            if (vehicle == VehicleProfile.AMBULANCE) {
                for (stripe in -2..2) {
                    val sy = corridorY + stripe * (roadH * 0.17f)
                    drawLine(
                        color = Color.White.copy(alpha = 0.48f * alphaMult),
                        start = Offset(centerX - 10.dp.toPx(), sy),
                        end = Offset(centerX + 10.dp.toPx(), sy),
                        strokeWidth = 2.dp.toPx(),
                    )
                }
            }
        }

        VehicleProfile.F1_CAR -> {
            val trackH = (11.5f * pxPerMeter).coerceIn(18.dp.toPx(), 52.dp.toPx())
            val kerbSegment = 14.dp.toPx()
            var kx = 0f
            var red = true
            while (kx < width) {
                val kerbColor = (if (red) DopplerCoral else Color.White).copy(alpha = 0.88f * alphaMult)
                drawRect(
                    color = kerbColor,
                    topLeft = Offset(kx, corridorY - trackH * 0.60f),
                    size = Size(kerbSegment, 3.dp.toPx()),
                )
                drawRect(
                    color = kerbColor,
                    topLeft = Offset(kx, corridorY + trackH * 0.48f),
                    size = Size(kerbSegment, 3.dp.toPx()),
                )
                kx += kerbSegment
                red = !red
            }
            drawRect(
                color = Color(0xFF171C26).copy(alpha = 0.94f * alphaMult),
                topLeft = Offset(0f, corridorY - trackH * 0.5f),
                size = Size(width, trackH),
            )
            // Checkered start/finish line
            for (row in -3..3) {
                val offset = if (row % 2 == 0) 0f else 3.dp.toPx()
                drawRect(
                    color = Color.White.copy(alpha = 0.62f * alphaMult),
                    topLeft = Offset(centerX - 3.dp.toPx() + offset, corridorY + row * (trackH * 0.12f)),
                    size = Size(3.dp.toPx(), (trackH * 0.11f)),
                )
            }
        }

        VehicleProfile.TRAIN -> {
            val railH = (6.5f * pxPerMeter).coerceIn(12.dp.toPx(), 32.dp.toPx())
            drawRect(
                color = Color(0xFF1F242D).copy(alpha = 0.90f * alphaMult),
                topLeft = Offset(0f, corridorY - railH * 0.55f),
                size = Size(width, railH * 1.1f),
            )
            val tieStep = 10.dp.toPx()
            var tx = 0f
            while (tx < width) {
                drawLine(
                    color = Color(0xFF78716C).copy(alpha = 0.72f * alphaMult),
                    start = Offset(tx, corridorY - railH * 0.45f),
                    end = Offset(tx, corridorY + railH * 0.45f),
                    strokeWidth = 2.dp.toPx(),
                )
                tx += tieStep
            }
            drawLine(
                color = Color(0xFFE2E8F0).copy(alpha = 0.75f * alphaMult),
                start = Offset(0f, corridorY - railH * 0.28f),
                end = Offset(width, corridorY - railH * 0.28f),
                strokeWidth = 1.4.dp.toPx(),
            )
            drawLine(
                color = Color(0xFFE2E8F0).copy(alpha = 0.75f * alphaMult),
                start = Offset(0f, corridorY + railH * 0.28f),
                end = Offset(width, corridorY + railH * 0.28f),
                strokeWidth = 1.4.dp.toPx(),
            )
        }

        VehicleProfile.AIRPLANE, VehicleProfile.JET, VehicleProfile.DRONE, VehicleProfile.UFO -> {
            val accent = Color(vehicle.accentHex)
            drawLine(
                color = accent.copy(alpha = 0.45f * alphaMult),
                start = Offset(0f, corridorY),
                end = Offset(width, corridorY),
                strokeWidth = 1.5.dp.toPx(),
                pathEffect = airDashEffect,
            )
        }
    }
}

private fun DrawScope.drawVehicleMarker(
    vehicle: VehicleProfile,
    center: Offset,
    headingDeg: Float,
    simTimeSec: Float,
) {
    val accent = Color(vehicle.accentHex)
    val s = 9.5.dp.toPx()

    if (vehicle == VehicleProfile.AIRPLANE || vehicle == VehicleProfile.JET || vehicle == VehicleProfile.DRONE) {
        val shadowOffset = if (vehicle == VehicleProfile.DRONE) Offset(7.dp.toPx(), 10.dp.toPx()) else Offset(11.dp.toPx(), 15.dp.toPx())
        drawCircle(
            color = Color.Black.copy(alpha = 0.42f),
            radius = s * 1.15f,
            center = center + shadowOffset,
        )
    }

    drawCircle(
        color = accent.copy(alpha = 0.28f),
        radius = 16.dp.toPx(),
        center = center,
    )

    rotate(degrees = headingDeg, pivot = center) {
        when (vehicle) {
            VehicleProfile.AMBULANCE -> {
                drawRoundRect(
                    color = Color(0xFFF8FAFC),
                    topLeft = Offset(center.x - s * 1.25f, center.y - s * 0.68f),
                    size = Size(s * 2.5f, s * 1.36f),
                    cornerRadius = CornerRadius(3.dp.toPx()),
                )
                drawLine(
                    color = DopplerCoral,
                    start = Offset(center.x - s * 0.85f, center.y),
                    end = Offset(center.x + s * 0.55f, center.y),
                    strokeWidth = 2.6.dp.toPx(),
                )
                val flashRed = ((simTimeSec * 5f).toInt() % 2) == 0
                drawCircle(
                    color = if (flashRed) DopplerCoral else DopplerCyan,
                    radius = 3.5.dp.toPx(),
                    center = Offset(center.x + s * 0.2f, center.y - s * 0.5f),
                )
            }

            VehicleProfile.NORMAL_CAR -> {
                drawRoundRect(
                    color = accent,
                    topLeft = Offset(center.x - s * 1.15f, center.y - s * 0.55f),
                    size = Size(s * 2.3f, s * 1.1f),
                    cornerRadius = CornerRadius(4.dp.toPx()),
                )
                drawCircle(
                    color = Color(0xFFFEF08A).copy(alpha = 0.85f),
                    radius = 2.5.dp.toPx(),
                    center = Offset(center.x + s * 1.15f, center.y - s * 0.28f),
                )
                drawCircle(
                    color = Color(0xFFFEF08A).copy(alpha = 0.85f),
                    radius = 2.5.dp.toPx(),
                    center = Offset(center.x + s * 1.15f, center.y + s * 0.28f),
                )
            }

            VehicleProfile.AIRPLANE -> {
                val planePath = Path().apply {
                    moveTo(center.x + s * 1.45f, center.y)
                    lineTo(center.x + s * 0.2f, center.y - s * 0.28f)
                    lineTo(center.x - s * 0.35f, center.y - s * 1.48f)
                    lineTo(center.x - s * 0.65f, center.y - s * 1.48f)
                    lineTo(center.x - s * 0.4f, center.y - s * 0.25f)
                    lineTo(center.x - s * 1.2f, center.y - s * 0.22f)
                    lineTo(center.x - s * 1.4f, center.y - s * 0.72f)
                    lineTo(center.x - s * 1.55f, center.y)
                    lineTo(center.x - s * 1.4f, center.y + s * 0.72f)
                    lineTo(center.x - s * 1.2f, center.y + s * 0.22f)
                    lineTo(center.x - s * 0.4f, center.y + s * 0.25f)
                    lineTo(center.x - s * 0.65f, center.y + s * 1.48f)
                    lineTo(center.x - s * 0.35f, center.y + s * 1.48f)
                    lineTo(center.x + s * 0.2f, center.y + s * 0.28f)
                    close()
                }
                drawPath(planePath, color = Color(0xFFF8FAFC))
                drawPath(planePath, color = accent, style = Stroke(width = 1.4.dp.toPx()))
            }

            VehicleProfile.JET -> {
                val flicker = 0.8f + 0.35f * sin(simTimeSec * 42f)
                drawCircle(
                    color = DopplerAmber.copy(alpha = 0.88f),
                    radius = 4.6.dp.toPx() * flicker,
                    center = Offset(center.x - s * 1.28f, center.y),
                )
                val jetPath = Path().apply {
                    moveTo(center.x + s * 1.65f, center.y)
                    lineTo(center.x - s * 0.9f, center.y - s * 1.15f)
                    lineTo(center.x - s * 0.65f, center.y - s * 0.25f)
                    lineTo(center.x - s * 1.15f, center.y - s * 0.42f)
                    lineTo(center.x - s * 1.15f, center.y + s * 0.42f)
                    lineTo(center.x - s * 0.65f, center.y + s * 0.25f)
                    lineTo(center.x - s * 0.9f, center.y + s * 1.15f)
                    close()
                }
                drawPath(jetPath, color = Color(0xFFF8FAFC))
                drawPath(jetPath, color = accent, style = Stroke(width = 1.6.dp.toPx()))
            }

            VehicleProfile.F1_CAR -> {
                val f1Path = Path().apply {
                    moveTo(center.x + s * 1.5f, center.y)
                    lineTo(center.x + s * 0.8f, center.y - s * 0.28f)
                    lineTo(center.x - s * 0.8f, center.y - s * 0.45f)
                    lineTo(center.x - s * 1.35f, center.y - s * 0.45f)
                    lineTo(center.x - s * 1.35f, center.y + s * 0.45f)
                    lineTo(center.x - s * 0.8f, center.y + s * 0.45f)
                    lineTo(center.x + s * 0.8f, center.y + s * 0.28f)
                    close()
                }
                drawPath(f1Path, color = accent)
                drawLine(
                    color = Color.White,
                    start = Offset(center.x + s * 1.3f, center.y - s * 0.72f),
                    end = Offset(center.x + s * 1.3f, center.y + s * 0.72f),
                    strokeWidth = 2.dp.toPx(),
                )
                drawLine(
                    color = Color.White,
                    start = Offset(center.x - s * 1.3f, center.y - s * 0.65f),
                    end = Offset(center.x - s * 1.3f, center.y + s * 0.65f),
                    strokeWidth = 2.2.dp.toPx(),
                )
            }

            VehicleProfile.DRONE -> {
                val arm = s * 0.85f
                drawLine(
                    color = accent,
                    start = Offset(center.x - arm, center.y - arm),
                    end = Offset(center.x + arm, center.y + arm),
                    strokeWidth = 2.dp.toPx(),
                )
                drawLine(
                    color = accent,
                    start = Offset(center.x - arm, center.y + arm),
                    end = Offset(center.x + arm, center.y - arm),
                    strokeWidth = 2.dp.toPx(),
                )
                val rotorOffsets = arrayOf(
                    Offset(center.x - arm, center.y - arm),
                    Offset(center.x + arm, center.y - arm),
                    Offset(center.x - arm, center.y + arm),
                    Offset(center.x + arm, center.y + arm),
                )
                val spinDeg = (simTimeSec * 720f) % 360f
                for (rCenter in rotorOffsets) {
                    drawCircle(
                        color = accent.copy(alpha = 0.55f),
                        radius = 4.2.dp.toPx(),
                        center = rCenter,
                        style = Stroke(width = 1.2.dp.toPx()),
                    )
                    rotate(degrees = spinDeg, pivot = rCenter) {
                        drawLine(
                            color = Color.White.copy(alpha = 0.90f),
                            start = Offset(rCenter.x - 3.5.dp.toPx(), rCenter.y),
                            end = Offset(rCenter.x + 3.5.dp.toPx(), rCenter.y),
                            strokeWidth = 1.dp.toPx(),
                        )
                    }
                }
                drawCircle(color = Color.White, radius = 3.dp.toPx(), center = center)
            }

            VehicleProfile.TRAIN -> {
                drawRoundRect(
                    color = Color(0xFFFBBF24),
                    topLeft = Offset(center.x - s * 1.55f, center.y - s * 0.56f),
                    size = Size(s * 3.1f, s * 1.12f),
                    cornerRadius = CornerRadius(3.dp.toPx()),
                )
                drawRoundRect(
                    color = Color(0xFF1E293B),
                    topLeft = Offset(center.x + s * 0.65f, center.y - s * 0.42f),
                    size = Size(s * 0.58f, s * 0.84f),
                    cornerRadius = CornerRadius(2.dp.toPx()),
                )
                drawCircle(
                    color = Color(0xFFFEF08A),
                    radius = 3.dp.toPx(),
                    center = Offset(center.x + s * 1.55f, center.y),
                )
            }

            VehicleProfile.UFO -> {
                val pulse = 0.88f + 0.16f * sin(simTimeSec * 12f)
                drawCircle(
                    color = accent.copy(alpha = 0.28f),
                    radius = s * 1.55f * pulse,
                    center = center,
                    style = Stroke(width = 1.6.dp.toPx()),
                )
                drawCircle(
                    color = Color(0xFF0F172A),
                    radius = s * 1.12f,
                    center = center,
                )
                drawCircle(
                    color = accent,
                    radius = s * 1.12f,
                    center = center,
                    style = Stroke(width = 2.dp.toPx()),
                )
                drawCircle(
                    color = Color(0xFFE0F2FE),
                    radius = s * 0.52f,
                    center = center,
                )
            }
        }
    }
}

/**
 * Renders a true-to-scale zoomed-in local cartographic map (street blocks, parks, river bridges,
 * circuit runoff, airstrip, or canyon escarpments) scaled by [pxPerMeter] into a cached Bitmap.
 */
private fun renderZoomedLocalMapBitmap(
    width: Int,
    height: Int,
    terrainType: TerrainType,
    pxPerMeter: Float,
): Bitmap {
    val bmp = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
    val canvas = AndroidCanvas(bmp)
    val w = width.toFloat()
    val h = height.toFloat()
    val cx = w * 0.5f
    val cy = h * 0.68f

    // 1. Rich biome ground base gradient
    val (topColor, botColor) = when (terrainType) {
        TerrainType.CITY_AVENUE -> 0xFF141C28.toInt() to 0xFF0E1520.toInt()
        TerrainType.HIGHWAY_VALLEY -> 0xFF12231E.toInt() to 0xFF0C1816.toInt()
        TerrainType.MOUNTAIN_PASS -> 0xFF132224.toInt() to 0xFF0D171A.toInt()
        TerrainType.CANYON_CORRIDOR -> 0xFF231815.toInt() to 0xFF16100E.toInt()
        TerrainType.CIRCUIT_TRACK -> 0xFF13201B.toInt() to 0xFF0E1714.toInt()
        TerrainType.RIDGE_SURVEY -> 0xFF12221B.toInt() to 0xFF0C1713.toInt()
    }
    canvas.drawRect(
        0f,
        0f,
        w,
        h,
        Paint().apply {
            shader = LinearGradient(0f, 0f, 0f, h, topColor, botColor, Shader.TileMode.CLAMP)
        },
    )

    // 2. Meter-accurate subtle cartographic grid (every 25m)
    val gridPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0x1294A3B8
        strokeWidth = 1f
    }
    val stepPx = (25f * pxPerMeter).coerceAtLeast(24f)
    var x = cx % stepPx
    while (x < w) {
        canvas.drawLine(x, 0f, x, h, gridPaint)
        x += stepPx
    }
    var y = cy % stepPx
    while (y < h) {
        canvas.drawLine(0f, y, w, y, gridPaint)
        y += stepPx
    }

    // 3. Detailed zoomed-in local cartographic landmarks
    when (terrainType) {
        TerrainType.CITY_AVENUE -> drawZoomedCityBlock(canvas, cx, cy, pxPerMeter, w, h)
        TerrainType.HIGHWAY_VALLEY -> drawZoomedRiverValley(canvas, cx, cy, pxPerMeter, w, h)
        TerrainType.CIRCUIT_TRACK -> drawZoomedCircuitPark(canvas, cx, cy, pxPerMeter, w, h)
        TerrainType.MOUNTAIN_PASS -> drawZoomedAlpineAirstrip(canvas, cx, cy, pxPerMeter, w, h)
        TerrainType.CANYON_CORRIDOR -> drawZoomedCanyonGorge(canvas, cx, cy, pxPerMeter, w, h)
        TerrainType.RIDGE_SURVEY -> drawZoomedForestPark(canvas, cx, cy, pxPerMeter, w, h)
    }

    return bmp
}

private fun drawBuilding(
    canvas: AndroidCanvas,
    left: Float,
    top: Float,
    right: Float,
    bottom: Float,
    roofColor: Int,
) {
    val shadow = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x55000000 }
    canvas.drawRoundRect(left + 6f, top + 8f, right + 6f, bottom + 8f, 6f, 6f, shadow)
    val body = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = roofColor }
    canvas.drawRoundRect(left, top, right, bottom, 6f, 6f, body)
    val trim = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0x4438BDF8
        style = Paint.Style.STROKE
        strokeWidth = 1.5f
    }
    canvas.drawRoundRect(left, top, right, bottom, 6f, 6f, trim)
    // Rooftop detail rectangle
    val hvac = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x33FFFFFF }
    val rw = right - left
    val rh = bottom - top
    canvas.drawRect(left + rw * 0.25f, top + rh * 0.25f, left + rw * 0.55f, top + rh * 0.50f, hvac)
}

private fun drawTreeCluster(
    canvas: AndroidCanvas,
    cx: Float,
    cy: Float,
    radiusPx: Float,
) {
    val shadow = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x44000000 }
    val leafDark = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF154532.toInt() }
    val leafLight = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF1F6347.toInt() }
    canvas.drawCircle(cx + 3f, cy + 4f, radiusPx, shadow)
    canvas.drawCircle(cx, cy, radiusPx, leafDark)
    canvas.drawCircle(cx - radiusPx * 0.2f, cy - radiusPx * 0.2f, radiusPx * 0.65f, leafLight)
}

private fun drawZoomedCityBlock(
    canvas: AndroidCanvas,
    cx: Float,
    cy: Float,
    ppm: Float,
    w: Float,
    h: Float,
) {
    // North-South cross street
    val crossStreetW = 10f * ppm
    val roadPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF1F2937.toInt() }
    val sidewalkPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF2D3A4E.toInt() }
    canvas.drawRect(cx - crossStreetW * 0.7f, 0f, cx + crossStreetW * 0.7f, h, sidewalkPaint)
    canvas.drawRect(cx - crossStreetW * 0.5f, 0f, cx + crossStreetW * 0.5f, h, roadPaint)

    // Neighborhood green park quadrant (bottom-left)
    val parkPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF133328.toInt() }
    canvas.drawRoundRect(
        cx - 65f * ppm,
        cy - 4f * ppm,
        cx - 12f * ppm,
        cy + 36f * ppm,
        10f,
        10f,
        parkPaint,
    )
    drawTreeCluster(canvas, cx - 48f * ppm, cy + 12f * ppm, 5.5f * ppm)
    drawTreeCluster(canvas, cx - 32f * ppm, cy + 20f * ppm, 4.8f * ppm)
    drawTreeCluster(canvas, cx - 22f * ppm, cy + 8f * ppm, 4.2f * ppm)

    // Zoomed-in neighborhood buildings (15m-25m wide, true to vehicle scale!)
    drawBuilding(canvas, cx - 58f * ppm, cy - 58f * ppm, cx - 26f * ppm, cy - 32f * ppm, 0xFF253247.toInt())
    drawBuilding(canvas, cx - 22f * ppm, cy - 54f * ppm, cx - 10f * ppm, cy - 30f * ppm, 0xFF2B3A52.toInt())
    drawBuilding(canvas, cx + 14f * ppm, cy - 60f * ppm, cx + 48f * ppm, cy - 32f * ppm, 0xFF243044.toInt())
    drawBuilding(canvas, cx + 52f * ppm, cy - 52f * ppm, cx + 74f * ppm, cy - 28f * ppm, 0xFF2B3A52.toInt())
    drawBuilding(canvas, cx + 16f * ppm, cy + 4f * ppm, cx + 52f * ppm, cy + 28f * ppm, 0xFF233043.toInt())
    drawTreeCluster(canvas, cx + 62f * ppm, cy + 14f * ppm, 5f * ppm)
}

private fun drawZoomedRiverValley(
    canvas: AndroidCanvas,
    cx: Float,
    cy: Float,
    ppm: Float,
    w: Float,
    h: Float,
) {
    // Winding river running diagonally under the highway
    val bankPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFF3A3528.toInt()
        style = Paint.Style.STROKE
        strokeWidth = 18f * ppm
        strokeCap = Paint.Cap.ROUND
    }
    val riverPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFF0E4A66.toInt()
        style = Paint.Style.STROKE
        strokeWidth = 13f * ppm
        strokeCap = Paint.Cap.ROUND
    }
    val river = AndroidPath().apply {
        moveTo(cx + 28f * ppm, -20f)
        cubicTo(cx + 8f * ppm, cy - 30f * ppm, cx + 38f * ppm, cy + 10f * ppm, cx + 18f * ppm, h + 20f)
    }
    canvas.drawPath(river, bankPaint)
    canvas.drawPath(river, riverPaint)

    // Smooth elevation contour hills
    val contourPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0x3334D399
        style = Paint.Style.STROKE
        strokeWidth = 1.6f
    }
    for (ring in 1..4) {
        val r = ring * 14f * ppm
        canvas.drawOval(cx - 52f * ppm - r, cy - 34f * ppm - r * 0.65f, cx - 52f * ppm + r, cy - 34f * ppm + r * 0.65f, contourPaint)
    }
    // Pine clusters
    drawTreeCluster(canvas, cx - 55f * ppm, cy + 14f * ppm, 5.2f * ppm)
    drawTreeCluster(canvas, cx - 42f * ppm, cy + 22f * ppm, 4.5f * ppm)
    drawTreeCluster(canvas, cx + 52f * ppm, cy - 40f * ppm, 5.8f * ppm)
    drawTreeCluster(canvas, cx + 62f * ppm, cy + 12f * ppm, 4.8f * ppm)
}

private fun drawZoomedCircuitPark(
    canvas: AndroidCanvas,
    cx: Float,
    cy: Float,
    ppm: Float,
    w: Float,
    h: Float,
) {
    // Gravel runoff trap
    val gravel = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF3E3830.toInt() }
    canvas.drawRoundRect(cx - 58f * ppm, cy - 52f * ppm, cx + 58f * ppm, cy - 28f * ppm, 18f, 18f, gravel)

    // Grandstand bleachers south of track
    val stand = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF283244.toInt() }
    canvas.drawRoundRect(cx - 44f * ppm, cy + 8f * ppm, cx + 44f * ppm, cy + 25f * ppm, 8f, 8f, stand)
    val rowLine = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0x44F43F5E
        strokeWidth = 2f
    }
    for (i in 1..3) {
        val ly = cy + (8f + i * 4.2f) * ppm
        canvas.drawLine(cx - 40f * ppm, ly, cx + 40f * ppm, ly, rowLine)
    }
}

private fun drawZoomedAlpineAirstrip(
    canvas: AndroidCanvas,
    cx: Float,
    cy: Float,
    ppm: Float,
    w: Float,
    h: Float,
) {
    // Topographic valley contour rings
    val contour = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0x3534D399
        style = Paint.Style.STROKE
        strokeWidth = 1.6f
    }
    for (r in 1..4) {
        canvas.drawOval(cx - 60f * ppm - r * 14f * ppm, cy - 55f * ppm - r * 9f * ppm, cx - 60f * ppm + r * 14f * ppm, cy - 55f * ppm + r * 9f * ppm, contour)
        canvas.drawOval(cx + 55f * ppm - r * 12f * ppm, cy - 50f * ppm - r * 8f * ppm, cx + 55f * ppm + r * 12f * ppm, cy - 50f * ppm + r * 8f * ppm, contour)
    }
    // Hangar + apron
    drawBuilding(canvas, cx - 44f * ppm, cy + 8f * ppm, cx - 18f * ppm, cy + 24f * ppm, 0xFF283A44.toInt())
    drawTreeCluster(canvas, cx + 44f * ppm, cy + 16f * ppm, 5f * ppm)
    drawTreeCluster(canvas, cx + 56f * ppm, cy + 8f * ppm, 4.4f * ppm)
}

private fun drawZoomedCanyonGorge(
    canvas: AndroidCanvas,
    cx: Float,
    cy: Float,
    ppm: Float,
    w: Float,
    h: Float,
) {
    // Canyon cliff escarpments & contour terraces
    val rimLight = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0x44FB923C
        style = Paint.Style.STROKE
        strokeWidth = 2f
    }
    val mesaFill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x26D97706 }
    for (tier in 0..3) {
        val dy = tier * 10f * ppm
        val pTop = AndroidPath().apply {
            moveTo(0f, cy - 42f * ppm - dy)
            cubicTo(cx * 0.5f, cy - 56f * ppm - dy, cx * 1.4f, cy - 32f * ppm - dy, w, cy - 48f * ppm - dy)
        }
        canvas.drawPath(pTop, rimLight)
        val pBot = AndroidPath().apply {
            moveTo(0f, cy + 10f * ppm + dy)
            cubicTo(cx * 0.6f, cy + 24f * ppm + dy, cx * 1.3f, cy + 4f * ppm + dy, w, cy + 18f * ppm + dy)
        }
        canvas.drawPath(pBot, rimLight)
    }
    canvas.drawCircle(cx - 48f * ppm, cy - 50f * ppm, 18f * ppm, mesaFill)
    canvas.drawCircle(cx + 52f * ppm, cy + 18f * ppm, 15f * ppm, mesaFill)
}

private fun drawZoomedForestPark(
    canvas: AndroidCanvas,
    cx: Float,
    cy: Float,
    ppm: Float,
    w: Float,
    h: Float,
) {
    // Small survey pond + helipad clearing
    val pond = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF0E4A66.toInt() }
    canvas.drawOval(cx + 22f * ppm, cy - 28f * ppm, cx + 54f * ppm, cy - 6f * ppm, pond)

    val pad = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF283446.toInt() }
    canvas.drawCircle(cx, cy, 8f * ppm, pad)

    val contour = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0x2FA78BFA
        style = Paint.Style.STROKE
        strokeWidth = 1.5f
    }
    for (r in 1..3) {
        canvas.drawCircle(cx - 44f * ppm, cy - 36f * ppm, r * 14f * ppm, contour)
    }
    drawTreeCluster(canvas, cx - 52f * ppm, cy - 28f * ppm, 5.5f * ppm)
    drawTreeCluster(canvas, cx - 38f * ppm, cy - 42f * ppm, 5.0f * ppm)
    drawTreeCluster(canvas, cx - 44f * ppm, cy + 16f * ppm, 5.2f * ppm)
    drawTreeCluster(canvas, cx + 50f * ppm, cy + 18f * ppm, 5.6f * ppm)
}
