package com.example.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.unit.dp

private val DopplerDarkColorScheme = darkColorScheme(
    primary = DopplerCyan,
    onPrimary = LabBackground,
    primaryContainer = LabSurfaceHighest,
    onPrimaryContainer = DopplerCyan,
    secondary = DopplerAmber,
    onSecondary = LabBackground,
    secondaryContainer = LabSurfaceElevated,
    onSecondaryContainer = DopplerAmber,
    tertiary = DopplerEmerald,
    onTertiary = LabBackground,
    error = DopplerCoral,
    onError = LabBackground,
    background = LabBackground,
    onBackground = TextPrimary,
    surface = LabSurface,
    onSurface = TextPrimary,
    surfaceVariant = LabSurfaceElevated,
    onSurfaceVariant = TextSecondary,
    outline = LabOutline,
    outlineVariant = LabSurfaceHighest,
)

private val DopplerShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(18.dp),
)

@Composable
fun DopplerLabTheme(
    content: @Composable () -> Unit,
) {
    MaterialTheme(
        colorScheme = DopplerDarkColorScheme,
        typography = DopplerTypography,
        shapes = DopplerShapes,
        content = content,
    )
}
