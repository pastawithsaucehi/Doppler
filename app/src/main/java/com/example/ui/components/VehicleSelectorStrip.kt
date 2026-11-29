package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.DirectionsCar
import androidx.compose.material.icons.rounded.Flight
import androidx.compose.material.icons.rounded.LocalHospital
import androidx.compose.material.icons.rounded.RocketLaunch
import androidx.compose.material.icons.rounded.SportsMotorsports
import androidx.compose.material.icons.rounded.Toys
import androidx.compose.material.icons.rounded.Train
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.model.VehicleProfile
import com.example.ui.theme.LabOutline
import com.example.ui.theme.LabSurfaceElevated
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

@Composable
fun VehicleSelectorStrip(
    selectedVehicle: VehicleProfile,
    onSelectVehicle: (VehicleProfile) -> Unit,
    modifier: Modifier = Modifier,
) {
    val scrollState = rememberScrollState()
    Row(
        modifier = modifier
            .fillMaxWidth()
            .horizontalScroll(scrollState)
            .padding(horizontal = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        VehicleProfile.entries.forEach { vehicle ->
            val selected = vehicle == selectedVehicle
            val accent = Color(vehicle.accentHex)
            Surface(
                onClick = { onSelectVehicle(vehicle) },
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("vehicle_chip_${vehicle.id}"),
                shape = RoundedCornerShape(12.dp),
                color = if (selected) accent.copy(alpha = 0.16f) else LabSurfaceElevated,
                border = BorderStroke(
                    width = if (selected) 1.5.dp else 1.dp,
                    color = if (selected) accent else LabOutline,
                ),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        imageVector = vehicleIcon(vehicle),
                        contentDescription = stringResource(vehicle.labelRes),
                        tint = if (selected) accent else TextSecondary,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Column {
                        Text(
                            text = stringResource(vehicle.labelRes),
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                            color = if (selected) TextPrimary else TextSecondary,
                            maxLines = 1,
                            softWrap = false,
                        )
                        Text(
                            text = "${vehicle.baseFreqHz.toInt()}Hz • ${vehicle.defaultSpeedMs.toInt()}m/s",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (selected) accent else TextMuted,
                            maxLines = 1,
                            softWrap = false,
                        )
                    }
                }
            }
        }
    }
}

private fun vehicleIcon(vehicle: VehicleProfile): ImageVector {
    return when (vehicle) {
        VehicleProfile.AMBULANCE -> Icons.Rounded.LocalHospital
        VehicleProfile.NORMAL_CAR -> Icons.Rounded.DirectionsCar
        VehicleProfile.TRAIN -> Icons.Rounded.Train
        VehicleProfile.AIRPLANE -> Icons.Rounded.Flight
        VehicleProfile.JET -> Icons.Rounded.RocketLaunch
        VehicleProfile.F1_CAR -> Icons.Rounded.SportsMotorsports
        VehicleProfile.DRONE -> Icons.Rounded.Toys
        VehicleProfile.UFO -> Icons.Rounded.AutoAwesome
    }
}
