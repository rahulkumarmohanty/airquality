package com.aeronest.app.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ChildCare
import androidx.compose.material.icons.filled.Commute
import androidx.compose.material.icons.filled.DirectionsRun
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Window
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.aeronest.app.domain.usecase.HealthTile
import com.aeronest.app.domain.usecase.HealthTileKind
import com.aeronest.app.domain.usecase.TileLevel
import com.aeronest.app.ui.theme.SectionHeaderStyle
import com.aeronest.app.ui.theme.TelemetryAmber
import com.aeronest.app.ui.theme.TelemetryGreen
import com.aeronest.app.ui.theme.TelemetryRed

/** Uppercase tracked section header with an optional trailing info icon. */
@Composable
fun SectionHeader(text: String, modifier: Modifier = Modifier, showInfo: Boolean = false) {
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        Text(text.uppercase(), style = SectionHeaderStyle, color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (showInfo) Icon(Icons.Default.Info, "Info", Modifier.padding(start = 6.dp).size(14.dp), tint = MaterialTheme.colorScheme.outline)
    }
}

/** 2x2 grid of Health & Activities guidance tiles. */
@Composable
fun HealthActivitiesGrid(tiles: List<HealthTile>, modifier: Modifier = Modifier) {
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        tiles.chunked(2).forEach { row ->
            Row(Modifier.fillMaxWidth().height(IntrinsicSize.Max), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                row.forEach { HealthTileCard(it, Modifier.weight(1f).fillMaxHeight()) }
            }
        }
    }
}

@Composable
private fun HealthTileCard(tile: HealthTile, modifier: Modifier = Modifier) {
    val dot = tile.level.color()
    Card(
        modifier,
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(32.dp).background(MaterialTheme.colorScheme.surfaceVariant, CircleShape), contentAlignment = Alignment.Center) {
                    Icon(tile.kind.icon(), null, Modifier.size(18.dp), tint = MaterialTheme.colorScheme.onSurface)
                }
                Text(tile.title, Modifier.padding(start = 10.dp), style = MaterialTheme.typography.titleMedium, maxLines = 1)
            }
            Row(verticalAlignment = Alignment.Top) {
                Box(Modifier.padding(top = 5.dp).size(10.dp).background(dot, CircleShape))
                Text(tile.status, Modifier.padding(start = 8.dp), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium, color = MaterialTheme.colorScheme.onSurface, maxLines = 2)
            }
        }
    }
}

private fun TileLevel.color(): Color = when (this) {
    TileLevel.GOOD -> TelemetryGreen
    TileLevel.CAUTION -> TelemetryAmber
    TileLevel.AVOID -> TelemetryRed
}

private fun HealthTileKind.icon() = when (this) {
    HealthTileKind.RUNNING -> Icons.Default.DirectionsRun
    HealthTileKind.COMMUTE -> Icons.Default.Commute
    HealthTileKind.VENTILATION -> Icons.Default.Window
    HealthTileKind.KIDS_SENIORS -> Icons.Default.ChildCare
}
