package com.aeronest.app.ui.screens.impact

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.aeronest.app.domain.model.SwapCategory
import com.aeronest.app.ui.components.AeroCard
import com.aeronest.app.ui.components.ImpactMeterCard
import com.aeronest.app.ui.components.MicroBadge
import com.aeronest.app.ui.theme.MintGreen
import com.aeronest.app.ui.theme.WarmAmber
import java.util.Locale

@Composable
fun ImpactScreen(viewModel: ImpactViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val s = state.savings

    LazyColumn(
        Modifier.fillMaxSize().statusBarsPadding(),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item { Text("Your clean-air impact", style = MaterialTheme.typography.headlineMedium) }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                ImpactMeterCard(
                    "Personal PM2.5 avoided", fmt("-%.1f µg/m³", s.personalAvoidedUgm3),
                    fmt("%.0f%% lower exposure", s.personalReductionPercent),
                    (s.personalReductionPercent / 80.0).toFloat(), MintGreen, Modifier.weight(1f),
                )
                ImpactMeterCard(
                    "Community CO₂ & NOx saved", fmt("%.1f kg CO₂", s.co2SavedKg),
                    fmt("%.0f g NOx · %.1f g PM2.5 prevented", s.noxSavedGrams, s.pm25PreventedGrams),
                    (s.co2SavedKg / 8.0).toFloat(), WarmAmber, Modifier.weight(1f),
                )
            }
        }
        state.quest?.let { q ->
            item {
                AeroCard(Modifier.fillMaxWidth(), container = MaterialTheme.colorScheme.primaryContainer) {
                    Text("Neighborhood Clean-Air Quest", style = MaterialTheme.typography.titleLarge)
                    Text(q.title, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(vertical = 6.dp))
                    LinearProgressIndicator(
                        progress = { q.progress },
                        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp).clip(RoundedCornerShape(8.dp)),
                        color = MintGreen,
                    )
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(fmt("%.0f / %.0f kg CO₂", q.totalKgCo2, q.goalKgCo2), style = MaterialTheme.typography.labelLarge, modifier = Modifier.weight(1f))
                        MicroBadge(fmt("+%.1f kg CO₂ saved by you", q.myLoggedKgCo2), MintGreen)
                    }
                }
            }
        }
        state.explainer?.let { ex ->
            item {
                AeroCard(Modifier.fillMaxWidth()) {
                    Text("Cause & effect · ${ex.swapTitle}", style = MaterialTheme.typography.labelLarge, color = MintGreen)
                    if (ex.loading) CircularProgressIndicator(Modifier.padding(top = 8.dp), strokeWidth = 2.dp, color = MintGreen)
                    else Text(ex.text.orEmpty(), Modifier.padding(top = 6.dp), style = MaterialTheme.typography.bodyMedium)
                }
            }
        }
        item {
            Text("What-if daily swaps", style = MaterialTheme.typography.titleLarge)
            Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(state.filter == null, { viewModel.setFilter(null) }, { Text("All") })
                SwapCategory.entries.forEach { c -> FilterChip(state.filter == c, { viewModel.setFilter(c) }, { Text(c.label) }) }
            }
        }
        items(state.visibleSwaps, key = { it.id }) { swap ->
            AeroCard(Modifier.fillMaxWidth()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f).padding(end = 8.dp)) {
                        Text(swap.title, style = MaterialTheme.typography.titleMedium)
                        Text(swap.description, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Switch(checked = swap.enabled, onCheckedChange = { viewModel.toggle(swap) })
                }
                Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    MicroBadge(fmt("-%.0f%% PM2.5", swap.personalReductionPercent), MintGreen)
                    if (swap.co2SavedKg > 0) MicroBadge(fmt("+%.1f kg CO₂ saved", swap.co2SavedKg), WarmAmber)
                }
            }
        }
    }
}

private fun fmt(f: String, vararg a: Any) = String.format(Locale.US, f, *a)
