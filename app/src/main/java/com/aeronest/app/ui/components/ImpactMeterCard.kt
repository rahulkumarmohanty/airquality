package com.aeronest.app.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp

/** Animated semi-circular gauge with a headline value and a caption, e.g. "-12 µg/m³". */
@Composable
fun ImpactMeterCard(
    title: String,
    valueText: String,
    caption: String,
    progress: Float,
    color: Color,
    modifier: Modifier = Modifier,
) {
    val animated by animateFloatAsState(progress.coerceIn(0f, 1f), tween(700), label = "impact")
    val track = MaterialTheme.colorScheme.outlineVariant
    AeroCard(modifier) {
        Text(title, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Box(Modifier.fillMaxWidth().height(96.dp).padding(top = 8.dp), contentAlignment = Alignment.BottomCenter) {
            Canvas(Modifier.fillMaxWidth().height(96.dp)) {
                val stroke = 14.dp.toPx()
                val d = minOf(size.width, (size.height * 2)) - stroke
                val topLeft = Offset((size.width - d) / 2, stroke / 2)
                val arc = Size(d, d)
                drawArc(track, 180f, 180f, false, topLeft, arc, style = Stroke(stroke, cap = StrokeCap.Round))
                drawArc(color, 180f, 180f * animated, false, topLeft, arc, style = Stroke(stroke, cap = StrokeCap.Round))
            }
            Text(valueText, style = MaterialTheme.typography.titleLarge, color = color)
        }
        Text(
            caption, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
        )
    }
}
