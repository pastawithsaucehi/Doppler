package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Air
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Replay
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Straighten
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.model.AcousticMedium
import com.example.model.VehicleProfile
import com.example.physics.DopplerPhysics
import com.example.ui.theme.DopplerAmber
import com.example.ui.theme.DopplerCoral
import com.example.ui.theme.DopplerCyan
import com.example.ui.theme.DopplerEmerald
import com.example.ui.theme.LabOutline
import com.example.ui.theme.LabSurface
import com.example.ui.theme.LabSurfaceElevated
import com.example.ui.theme.LabSurfaceHighest
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import kotlin.math.roundToInt

@Composable
fun ControlDeck(
    vehicle: VehicleProfile,
    selectedMedium: AcousticMedium,
    speedMs: Float,
    distanceM: Float,
    isBoosted: Boolean,
    onSelectMedium: (AcousticMedium) -> Unit,
    onSpeedChange: (Float) -> Unit,
    onDistanceChange: (Float) -> Unit,
    onSetBoosted: (Boolean) -> Unit,
    onResetDefaults: () -> Unit,
    onRestartPass: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val kmh = (speedMs * 3.6f).roundToInt()
    val mach = speedMs / selectedMedium.speedOfSoundMs
    val isSupersonic = speedMs >= selectedMedium.speedOfSoundMs
    val speedAccent = if (isSupersonic) DopplerCoral else DopplerCyan

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = LabSurface,
        border = BorderStroke(1.dp, LabOutline),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
        ) {
            // Speed Slider Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Rounded.Speed,
                        contentDescription = stringResource(R.string.label_speed),
                        tint = speedAccent,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = stringResource(R.string.label_speed),
                        style = MaterialTheme.typography.titleSmall,
                        color = TextSecondary,
                        maxLines = 1,
                        softWrap = false,
                    )
                }
                Text(
                    text = "${speedMs.roundToInt()} m/s • $kmh km/h • M${String.format("%.2f", mach)}",
                    style = MaterialTheme.typography.labelMedium,
                    color = if (isSupersonic) DopplerCoral else speedAccent,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.End,
                    modifier = Modifier
                        .weight(1f)
                        .padding(start = 8.dp),
                )
            }

            Slider(
                value = speedMs,
                onValueChange = onSpeedChange,
                valueRange = DopplerPhysics.MIN_SPEED_MS..DopplerPhysics.MAX_SPEED_MS,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(34.dp)
                    .testTag("speed_slider"),
                colors = SliderDefaults.colors(
                    thumbColor = speedAccent,
                    activeTrackColor = speedAccent,
                    inactiveTrackColor = LabSurfaceHighest,
                ),
            )

            Spacer(modifier = Modifier.height(4.dp))

            // Distance Slider Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Rounded.Straighten,
                        contentDescription = stringResource(R.string.label_distance),
                        tint = DopplerEmerald,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = stringResource(R.string.label_distance),
                        style = MaterialTheme.typography.titleSmall,
                        color = TextSecondary,
                        maxLines = 1,
                        softWrap = false,
                    )
                }
                Text(
                    text = "${distanceM.roundToInt()} m",
                    style = MaterialTheme.typography.labelLarge,
                    color = DopplerEmerald,
                    maxLines = 1,
                    softWrap = false,
                )
            }

            Slider(
                value = distanceM,
                onValueChange = onDistanceChange,
                valueRange = DopplerPhysics.MIN_DISTANCE_M..DopplerPhysics.MAX_DISTANCE_M,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(34.dp)
                    .testTag("distance_slider"),
                colors = SliderDefaults.colors(
                    thumbColor = DopplerEmerald,
                    activeTrackColor = DopplerEmerald,
                    inactiveTrackColor = LabSurfaceHighest,
                ),
            )

            Spacer(modifier = Modifier.height(6.dp))

            // Acoustic Medium Preset Strip
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Rounded.Air,
                        contentDescription = stringResource(R.string.label_medium),
                        tint = Color(selectedMedium.accentHex),
                        modifier = Modifier.size(15.dp),
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = stringResource(R.string.label_medium),
                        style = MaterialTheme.typography.labelSmall,
                        color = TextMuted,
                        maxLines = 1,
                        softWrap = false,
                    )
                }
                Text(
                    text = "c = ${selectedMedium.speedOfSoundMs.roundToInt()} m/s",
                    style = MaterialTheme.typography.labelSmall,
                    color = Color(selectedMedium.accentHex),
                    maxLines = 1,
                    softWrap = false,
                )
            }

            Spacer(modifier = Modifier.height(6.dp))

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                AcousticMedium.entries.forEach { medium ->
                    val selected = medium == selectedMedium
                    val accent = Color(medium.accentHex)
                    Surface(
                        onClick = { onSelectMedium(medium) },
                        shape = RoundedCornerShape(9.dp),
                        color = if (selected) accent.copy(alpha = 0.18f) else LabSurfaceElevated,
                        border = BorderStroke(1.dp, if (selected) accent else LabOutline),
                        modifier = Modifier.testTag("medium_chip_${medium.id}"),
                    ) {
                        Text(
                            text = medium.shortLabel,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                            color = if (selected) TextPrimary else TextSecondary,
                            maxLines = 1,
                            softWrap = false,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            // Quick Action Row: Defaults | Restart | Hold-to-Boost/Horn
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Surface(
                    onClick = onResetDefaults,
                    modifier = Modifier
                        .weight(1f)
                        .minimumInteractiveComponentSize()
                        .testTag("reset_defaults_button"),
                    shape = RoundedCornerShape(10.dp),
                    color = LabSurfaceElevated,
                    border = BorderStroke(1.dp, LabOutline),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Tune,
                            contentDescription = stringResource(R.string.action_reset_defaults),
                            tint = Color(vehicle.accentHex),
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(modifier = Modifier.width(5.dp))
                        Text(
                            text = stringResource(R.string.action_reset_defaults),
                            style = MaterialTheme.typography.labelMedium,
                            color = TextPrimary,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }

                Surface(
                    onClick = onRestartPass,
                    modifier = Modifier
                        .weight(1f)
                        .minimumInteractiveComponentSize()
                        .testTag("restart_pass_button"),
                    shape = RoundedCornerShape(10.dp),
                    color = LabSurfaceElevated,
                    border = BorderStroke(1.dp, LabOutline),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Replay,
                            contentDescription = stringResource(R.string.action_reset_pass),
                            tint = DopplerAmber,
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(modifier = Modifier.width(5.dp))
                        Text(
                            text = stringResource(R.string.action_reset_pass),
                            style = MaterialTheme.typography.labelMedium,
                            color = TextPrimary,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }

                Surface(
                    modifier = Modifier
                        .weight(1f)
                        .minimumInteractiveComponentSize()
                        .testTag("boost_horn_button")
                        .pointerInput(Unit) {
                            detectTapGestures(
                                onPress = {
                                    onSetBoosted(true)
                                    try {
                                        tryAwaitRelease()
                                    } finally {
                                        onSetBoosted(false)
                                    }
                                },
                            )
                        },
                    shape = RoundedCornerShape(10.dp),
                    color = if (isBoosted) DopplerCoral.copy(alpha = 0.28f) else LabSurfaceElevated,
                    border = BorderStroke(1.dp, if (isBoosted) DopplerCoral else DopplerCoral.copy(alpha = 0.55f)),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Bolt,
                            contentDescription = stringResource(R.string.action_boost),
                            tint = DopplerCoral,
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = stringResource(R.string.action_boost),
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = if (isBoosted) DopplerCoral else TextPrimary,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
    }
}
