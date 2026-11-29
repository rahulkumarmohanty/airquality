package com.aeronest.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import com.aeronest.app.domain.model.HourlyPoint
import com.aeronest.app.domain.usecase.CalculateVentilationWindowUseCase
import com.aeronest.app.domain.usecase.VentilationResult
import com.aeronest.app.ui.theme.CoralSlate
import com.aeronest.app.ui.theme.MintGreen
import com.aeronest.app.ui.theme.WarmAmber
import kotlin.math.roundToInt

/** Horizontal 24h PM2.5 bar chart; inversion hours glow amber/coral, the safe window glows mint. */
@Composable
fun DiurnalTimelineBar(
    hourly: List<HourlyPoint>,
    ventilation: VentilationResult,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    if (hourly.isEmpty()) return
    val maxPm = hourly.maxOf { it.pm25 }.coerceAtLeast(1.0)
    val sel = hourly[selectedIndex.coerceIn(hourly.indices)]
    val peakColor = if (ventilation.peakPm25 > 55) CoralSlate else WarmAmber

    Column(modifier.fillMaxWidth()) {
        Text(
            "${CalculateVentilationWindowUseCase.formatHour(sel.hourOfDay)} · PM2.5 ${sel.pm25.roundToInt()} µg/m³ · AQI ${sel.usAqi}",
            style = MaterialTheme.typography.titleMedium,
        )
        val scroll = rememberScrollState()
        val density = androidx.compose.ui.platform.LocalDensity.current
        androidx.compose.runtime.LaunchedEffect(hourly.size, scroll.maxValue > 0) {
            if (scroll.maxValue == 0) return@LaunchedEffect
            val nowIdx = hourly.indexOfFirst { it.hourOfDay == java.time.LocalTime.now().hour }.coerceAtLeast(0)
            scroll.scrollTo(with(density) { (nowIdx * 48).dp.roundToPx() })
        }
        Row(Modifier.padding(top = 12.dp).horizontalScroll(scroll), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            hourly.forEachIndexed { i, p ->
                val inInversion = ventilation.inversionRange?.contains(i) == true
                val inSafe = ventilation.safeRange?.contains(i) == true
                val band = when { inSafe -> MintGreen; inInversion -> peakColor; else -> null }
                Column(
                    Modifier.width(44.dp).clip(RoundedCornerShape(10.dp))
                        .background((band ?: MaterialTheme.colorScheme.surfaceVariant).copy(alpha = if (band != null) 0.18f else 0.5f))
                        .clickable { onSelect(i) }.padding(vertical = 6.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Box(Modifier.height(110.dp), contentAlignment = Alignment.BottomCenter) {
                        Box(
                            Modifier.width(14.dp).height((16 + 94 * (p.pm25 / maxPm)).dp)
                                .clip(RoundedCornerShape(7.dp))
                                .background(band ?: MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = if (i == selectedIndex) 0.9f else 0.45f)),
                        )
                    }
                    Text(
                        shortHour(p.hourOfDay),
                        style = MaterialTheme.typography.labelSmall,
                        maxLines = 1, softWrap = false,
                        color = if (i == selectedIndex) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
        Row(Modifier.padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            LegendDot(peakColor, "Morning inversion ${ventilation.inversionLabel}")
            LegendDot(MintGreen, "Safe window ${ventilation.safeLabel}")
        }
    }
}

@Composable
private fun LegendDot(color: androidx.compose.ui.graphics.Color, text: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.width(10.dp).height(10.dp).clip(RoundedCornerShape(50)).background(color))
        Text(" $text", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

private fun shortHour(h: Int): String = when {
    h == 0 -> "12am"
    h < 12 -> "${h}am"
    h == 12 -> "12pm"
    else -> "${h - 12}pm"
}
