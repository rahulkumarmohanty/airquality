package com.aeronest.app.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.aeronest.app.data.local.DisplayMode

private val LightScheme = lightColorScheme(
    primary = MintGreen, onPrimary = Color.White,
    primaryContainer = MistTeal, onPrimaryContainer = Color(0xFF064E3B),
    secondary = WarmAmber, secondaryContainer = SoftSand, onSecondaryContainer = Color(0xFF78350F),
    tertiary = CoralSlate, tertiaryContainer = SoftCoral, onTertiaryContainer = Color(0xFF881337),
    background = MistGray, onBackground = DeepSlate,
    surface = Color.White, onSurface = DeepSlate,
    surfaceVariant = Frost, onSurfaceVariant = Color(0xFF475569),
    outlineVariant = Color(0xFFE2E8F0),
)

private val TelemetryScheme = darkColorScheme(
    primary = TelemetryOrange, onPrimary = OnAccent,
    primaryContainer = TelemetryPill, onPrimaryContainer = TextPrimary,
    secondary = TelemetryAmber, onSecondary = OnAccent,
    secondaryContainer = Color(0xFF3B2A08), onSecondaryContainer = Color(0xFFFCD34D),
    tertiary = TelemetryRed, onTertiary = OnAccent,
    tertiaryContainer = Color(0xFF3B1414), onTertiaryContainer = Color(0xFFFCA5A5),
    background = TelemetryBackground, onBackground = TextPrimary,
    surface = TelemetryCard, onSurface = TextPrimary,
    surfaceVariant = TelemetryPill, onSurfaceVariant = TextSecondary,
    surfaceTint = Color.Transparent,
    outline = TextMuted, outlineVariant = TelemetryBorder,
    surfaceContainerLowest = TelemetryBackground,
    surfaceContainerLow = TelemetryCard,
    surfaceContainer = TelemetryCard,
    surfaceContainerHigh = TelemetryPill,
    surfaceContainerHighest = TelemetryPill,
)

private val AeroShapes = Shapes(
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(20.dp),
    large = RoundedCornerShape(24.dp),
)

@Composable
fun AeroNestTheme(mode: DisplayMode = DisplayMode.TELEMETRY_DARK, content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = if (mode == DisplayMode.TELEMETRY_DARK) TelemetryScheme else LightScheme,
        typography = AeroTypography,
        shapes = AeroShapes,
        content = content,
    )
}
