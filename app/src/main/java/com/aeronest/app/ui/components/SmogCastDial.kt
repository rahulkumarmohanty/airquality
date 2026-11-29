package com.aeronest.app.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aeronest.app.domain.usecase.SmogCast
import com.aeronest.app.domain.usecase.SmogCastStatus
import com.aeronest.app.domain.usecase.CalendarShieldPlanner
import com.aeronest.app.ui.theme.TelemetryAmber
import com.aeronest.app.ui.theme.TelemetryGreen
import com.aeronest.app.ui.theme.TelemetryOrange
import kotlin.math.cos
import kotlin.math.sin

/** Dispersion colour: green (clean) -> amber -> orange (heavy smog), by PM2.5 µg/m³. */
fun smogColor(pm25: Double): Color {
    val t = ((pm25 - 12.0) / (55.0 - 12.0)).coerceIn(0.0, 1.0).toFloat()
    return if (t < 0.5f) lerp(TelemetryGreen, TelemetryAmber, t * 2f) else lerp(TelemetryAmber, TelemetryOrange, (t - 0.5f) * 2f)
}

/** Circular MinuteCast-style dial: 60 ticks, sweep-gradient arc for the next 60 minutes, clearing countdown in the centre. */
@Composable
fun SmogCastDial(cast: SmogCast, modifier: Modifier = Modifier, diameter: Dp = 300.dp) {
    val tickColor = MaterialTheme.colorScheme.outline
    val strongTick = MaterialTheme.colorScheme.onSurfaceVariant
    val stops = (0..60).map { m -> (m / 60f) to smogColor(cast.pm25PerMinute[m]) }.toTypedArray()

    Box(modifier.size(diameter), contentAlignment = Alignment.Center) {
        Canvas(Modifier.size(diameter)) {
            val c = center
            val outer = size.minDimension / 2
            for (i in 0 until 60) {
                val major = i % 15 == 0
                val len = (if (major) 12.dp else 6.dp).toPx()
                val a = Math.toRadians(i * 6.0 - 90.0)
                val r1 = outer - 2.dp.toPx()
                val r0 = r1 - len
                drawLine(
                    if (major) strongTick else tickColor,
                    Offset(c.x + (r0 * cos(a)).toFloat(), c.y + (r0 * sin(a)).toFloat()),
                    Offset(c.x + (r1 * cos(a)).toFloat(), c.y + (r1 * sin(a)).toFloat()),
                    strokeWidth = if (major) 2.dp.toPx() else 1.dp.toPx(),
                    cap = StrokeCap.Round,
                )
            }
            val stroke = 14.dp.toPx()
            val arcR = outer - 32.dp.toPx()
            rotate(-90f, c) {
                drawArc(
                    brush = Brush.sweepGradient(*stops, center = c),
                    startAngle = 0f, sweepAngle = 359f, useCenter = false,
                    topLeft = Offset(c.x - arcR, c.y - arcR), size = Size(arcR * 2, arcR * 2),
                    style = Stroke(stroke, cap = StrokeCap.Round),
                )
            }
        }
        val labelRadius = diameter.value / 2 - 62
        listOf("Now" to 17.0, "15 min" to 90.0, "30 min" to 180.0, "45 min" to 270.0, "60 min" to -17.0).forEach { (text, deg) ->
            val a = Math.toRadians(deg)
            Text(
                text,
                Modifier.width(40.dp).offset((labelRadius * sin(a)).dp, (-labelRadius * cos(a)).dp),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                maxLines = 1,
            )
        }
        val (title, sub) = dialText(cast)
        Column(Modifier.width(112.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(Icons.Default.Timer, null, Modifier.size(18.dp), tint = TelemetryOrange)
            Text(title, color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.Bold, fontSize = 16.sp, lineHeight = 20.sp, textAlign = TextAlign.Center)
            Text(sub, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.labelSmall, textAlign = TextAlign.Center)
        }
    }
}

internal fun dialText(cast: SmogCast): Pair<String, String> = when (cast.status) {
    SmogCastStatus.CLEAN -> "Air Is Clean" to "Low PM2.5 for the next 2 h"
    SmogCastStatus.CLEARING -> {
        val m = cast.clearingInMinutes ?: 0
        val dur = if (m >= 60) "${m / 60} h ${m % 60} min".replace(" 0 min", "") else "$m min"
        "Clearing in $dur" to "Expected ${CalendarShieldPlanner.formatMillis(cast.clearingAtMillis ?: 0L)}"
    }
    SmogCastStatus.STEADY -> "Holding Steady" to "No change expected in 2 h"
    SmogCastStatus.PEAK_ACTIVE -> "Peak Smog Active" to "No relief in the next 2 h"
}
