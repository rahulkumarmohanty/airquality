package com.aeronest.app.ui.theme

import androidx.compose.ui.graphics.Color
import com.aeronest.app.domain.model.RiskLevel

val MintGreen = Color(0xFF10B981)
val MistTeal = Color(0xFFCCFBF1)
val WarmAmber = Color(0xFFF59E0B)
val SoftSand = Color(0xFFFEF3C7)
val CoralSlate = Color(0xFFE11D48)
val Frost = Color(0xFFF8FAFC)
val DeepSlate = Color(0xFF1E293B)
val MistGray = Color(0xFFF4F7F6)
val NightBg = Color(0xFF0F172A)
val SoftCoral = Color(0xFFFFE4E9)

// Telemetry Dark tokens
val TelemetryBackground = Color(0xFF0E1114)
val TelemetryCard = Color(0xFF171B20)
val TelemetryBorder = Color(0xFF262C34)
val TelemetryPill = Color(0xFF20262E)
val TelemetryOrange = Color(0xFFF05514)
val TelemetryAmber = Color(0xFFF59E0B)
val TelemetryGreen = Color(0xFF10B981)
val TelemetryRed = Color(0xFFEF4444)
val TextPrimary = Color(0xFFFFFFFF)
val TextSecondary = Color(0xFF9CA3AF)
val TextMuted = Color(0xFF6B7280)

/** Text/icon colour with >= 4.5:1 contrast on top of an orange, amber or green fill. */
val OnAccent = Color(0xFF0E1114)

fun RiskLevel.accent(): Color = when (this) {
    RiskLevel.SAFE -> MintGreen
    RiskLevel.MODERATE -> WarmAmber
    RiskLevel.SEVERE -> CoralSlate
}

fun RiskLevel.tint(): Color = when (this) {
    RiskLevel.SAFE -> MistTeal
    RiskLevel.MODERATE -> SoftSand
    RiskLevel.SEVERE -> SoftCoral
}
