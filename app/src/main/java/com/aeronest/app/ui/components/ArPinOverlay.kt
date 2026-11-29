package com.aeronest.app.ui.components

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.background
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import com.aeronest.app.domain.model.RoomHackPin
import com.aeronest.app.ui.theme.MintGreen

/**
 * Glowing AR-style pins positioned by normalized coordinates. Must be laid out in a box
 * that has exactly the aspect ratio of the underlying image.
 */
@Composable
fun ArPinOverlay(
    pins: List<RoomHackPin>,
    selectedIndex: Int?,
    onPinClick: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val pulse = rememberInfiniteTransition(label = "pulse")
    val scale by pulse.animateFloat(
        0.4f, 1f, infiniteRepeatable(tween(1400), RepeatMode.Restart), label = "scale",
    )
    val glowAlpha by pulse.animateFloat(
        0.55f, 0f, infiniteRepeatable(tween(1400), RepeatMode.Restart), label = "alpha",
    )
    val density = LocalDensity.current

    BoxWithConstraints(modifier.fillMaxSize()) {
        val w = with(density) { maxWidth.toPx() }
        val h = with(density) { maxHeight.toPx() }
        pins.forEachIndexed { i, pin ->
            val color = if (pin.applied) MintGreen else Color.White
            val selected = i == selectedIndex
            val xDp = with(density) { (pin.normalizedX * w).toDp() } - 20.dp
            val yDp = with(density) { (pin.normalizedY * h).toDp() } - 20.dp
            Box(Modifier.offset(xDp, yDp).size(40.dp).clickable { onPinClick(i) }, contentAlignment = Alignment.Center) {
                Canvas(Modifier.size(40.dp)) {
                    drawCircle(color.copy(alpha = glowAlpha), radius = size.minDimension / 2 * scale)
                }
                Box(
                    Modifier.size(if (selected) 24.dp else 18.dp).clip(CircleShape)
                        .background(color.copy(alpha = 0.9f)).padding(3.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text("${i + 1}", style = MaterialTheme.typography.labelSmall, color = Color(0xFF064E3B))
                }
            }
        }
    }
}
