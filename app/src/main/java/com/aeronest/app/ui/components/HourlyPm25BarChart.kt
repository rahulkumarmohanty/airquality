package com.aeronest.app.ui.components

import androidx.compose.foundation.background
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
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.aeronest.app.domain.model.HourlyPoint
import com.aeronest.app.domain.usecase.CalculateVentilationWindowUseCase
import com.aeronest.app.domain.usecase.VentilationResult
import com.aeronest.app.ui.theme.TelemetryAmber
import com.aeronest.app.ui.theme.TelemetryGreen
import com.aeronest.app.ui.theme.TelemetryOrange
import kotlin.math.roundToInt

private val BAR_AREA = 128.dp
private val LABEL_AREA = 18.dp
private val COLUMN_WIDTH = 46.dp
const val SMOG_PEAK_THRESHOLD = 35.4

/** Scrollable hourly PM2.5 bar chart with severity colours, µg labels, a dashed "Smog Peak" line and a peak callout. */
@Composable
fun HourlyPm25BarChart(hourly: List<HourlyPoint>, ventilation: VentilationResult, modifier: Modifier = Modifier) {
    if (hourly.isEmpty()) return
    val scaleMax = maxOf(hourly.maxOf { it.pm25 }, SMOG_PEAK_THRESHOLD) * 1.1
    val lineColor = TelemetryOrange
    val chartHeight: Dp = BAR_AREA + LABEL_AREA

    Column(modifier.fillMaxWidth()) {
        Row(
            Modifier.horizontalScroll(rememberScrollState())
                .drawBehind {
                    val y = chartHeight.toPx() - (SMOG_PEAK_THRESHOLD / scaleMax * BAR_AREA.toPx()).toFloat()
                    drawLine(lineColor, Offset(0f, y), Offset(size.width, y), strokeWidth = 1.5.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(14f, 10f)))
                },
        ) {
            hourly.forEachIndexed { i, p ->
                val color = barColor(i, p, ventilation)
                Column(Modifier.width(COLUMN_WIDTH), horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(Modifier.height(chartHeight), contentAlignment = Alignment.BottomCenter) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text("${p.pm25.roundToInt()}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurface, maxLines = 1)
                            Box(
                                Modifier.width(22.dp).height((BAR_AREA.value * (p.pm25 / scaleMax)).coerceAtLeast(6.0).dp)
                                    .background(color, RoundedCornerShape(topStart = 8.dp, topEnd = 8.dp)),
                            )
                        }
                    }
                    Text(
                        CalculateVentilationWindowUseCase.formatHour(p.hourOfDay).replace(" ", "\u00A0"),
                        Modifier.padding(top = 6.dp),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        maxLines = 1,
                    )
                }
            }
        }
        Row(Modifier.padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
            Legend(TelemetryGreen, "Safe")
            Legend(TelemetryAmber, "Moderate")
            Legend(TelemetryOrange, "Inversion")
            Text("┄ Smog Peak ${SMOG_PEAK_THRESHOLD.roundToInt()} µg/m³", style = MaterialTheme.typography.labelSmall, color = lineColor)
        }
        ventilation.inversionRange?.let { r ->
            val h = hourly[r.first].hourOfDay
            val part = when (h) { in 5..11 -> "Morning"; in 12..16 -> "Afternoon"; in 17..21 -> "Evening"; else -> "Overnight" }
            Text(
                "${ventilation.inversionLabel}: $part Inversion Smog Spike",
                Modifier.padding(top = 12.dp).background(TelemetryOrange.copy(alpha = 0.16f), RoundedCornerShape(50)).padding(horizontal = 14.dp, vertical = 8.dp),
                style = MaterialTheme.typography.labelLarge,
                color = TelemetryOrange,
            )
        }
    }
}

private fun barColor(i: Int, p: HourlyPoint, v: VentilationResult): Color = when {
    v.safeRange?.contains(i) == true -> TelemetryGreen
    v.inversionRange?.contains(i) == true || p.pm25 >= SMOG_PEAK_THRESHOLD -> TelemetryOrange
    else -> TelemetryAmber
}

@Composable
private fun Legend(color: Color, label: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.width(9.dp).height(9.dp).background(color, RoundedCornerShape(50)))
        Text(" $label", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
