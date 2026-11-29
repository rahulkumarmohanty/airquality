package com.aeronest.app.ui.screens.home

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.aeronest.app.domain.usecase.BuildSmogCastUseCase
import com.aeronest.app.domain.usecase.HealthActivities
import com.aeronest.app.ui.components.AeroCard
import com.aeronest.app.ui.components.DiurnalTimelineBar
import com.aeronest.app.ui.components.HealthActivitiesGrid
import com.aeronest.app.ui.components.MicroBadge
import com.aeronest.app.ui.components.SectionHeader
import com.aeronest.app.ui.components.SmogCastDial
import com.aeronest.app.ui.screens.chat.AskAeroNestBar
import com.aeronest.app.ui.theme.OnAccent
import com.aeronest.app.ui.theme.TelemetryAmber
import com.aeronest.app.ui.theme.TelemetryGreen
import com.aeronest.app.ui.theme.TelemetryOrange
import com.aeronest.app.ui.theme.TelemetryRed
import com.aeronest.app.ui.theme.accent
import com.aeronest.app.util.ShareHelper
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

@Composable
fun HomeScreen(
    themeViewModel: com.aeronest.app.ui.screens.settings.ThemeViewModel = hiltViewModel(),
    viewModel: HomeViewModel = hiltViewModel(),
    budgetViewModel: BreathBudgetViewModel = hiltViewModel(),
) {
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val state by viewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val forecast = state.forecast
    val v = state.ventilation
    val mode by themeViewModel.displayMode.collectAsStateWithLifecycle()
    var showHousehold by remember { mutableStateOf(false) }
    if (showHousehold) com.aeronest.app.ui.screens.onboarding.HouseholdSheet(onDismiss = { showHousehold = false })

    LaunchedEffect(forecast) { forecast?.let(budgetViewModel::load) }

    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize()) {
            Column(
                Modifier.weight(1f).verticalScroll(rememberScrollState()).statusBarsPadding().padding(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                TopBar(
                    location = forecast?.locationName ?: "Locating…",
                    offline = forecast?.isCached == true,
                    onRefresh = viewModel::refresh,
                    onSearch = { scope.launch { snackbar.showSnackbar("Place search is coming soon") } },
                    isDark = mode == com.aeronest.app.data.local.DisplayMode.TELEMETRY_DARK,
                    onToggleTheme = themeViewModel::toggle,
                    onHousehold = { showHousehold = true },
                )

                if (forecast == null || v == null) {
                    Box(Modifier.fillMaxWidth().padding(48.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = TelemetryOrange) }
                } else {
                    HeroAqiCard(forecast.current.usAqi, forecast.current.pm25)

                    val cast = remember(forecast) { BuildSmogCastUseCase()(forecast.hourly) }
                    AeroCard(Modifier.fillMaxWidth()) {
                        SectionHeader("SmogCast®")
                        Box(Modifier.fillMaxWidth().padding(top = 8.dp), contentAlignment = Alignment.Center) { SmogCastDial(cast) }
                        Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.Center) {
                            MicroBadge("-${v.dropPercent}% PM2.5 at ${v.safeLabel}", TelemetryGreen)
                        }
                    }

                    SectionHeader("Health & Activities", showInfo = true)
                    HealthActivitiesGrid(remember(forecast, state.personas, v) { HealthActivities.build(forecast.current.pm25, state.personas, v) })

                    AeroCard(Modifier.fillMaxWidth()) {
                        SectionHeader("24-hour smog timeline", Modifier.padding(bottom = 12.dp))
                        DiurnalTimelineBar(forecast.hourly, v, state.selectedHour, viewModel::selectHour)
                    }

                    AeroCard(Modifier.fillMaxWidth()) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            SectionHeader("Daily brief", Modifier.weight(1f))
                            if (state.brief?.isAiGenerated == true) MicroBadge("Gemini", TelemetryGreen)
                        }
                        val brief = state.brief
                        if (state.briefLoading || brief == null) {
                            Row(Modifier.padding(top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                                CircularProgressIndicator(Modifier.padding(end = 12.dp).size(20.dp), strokeWidth = 2.dp, color = TelemetryOrange)
                                Text("Preparing your briefing…")
                            }
                        } else {
                            Text(brief.summary, Modifier.padding(top = 8.dp), style = MaterialTheme.typography.bodyLarge)
                            Text("🌬 ${brief.errandAdvice}", Modifier.padding(top = 8.dp), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Row(Modifier.padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(onClick = viewModel::speakBrief) {
                                    Icon(if (state.speaking) Icons.Default.Stop else Icons.Default.VolumeUp, null)
                                    Text(if (state.speaking) " Stop" else " Voice brief")
                                }
                                OutlinedButton(onClick = { ShareHelper.share(context, ShareHelper.buildDigest(forecast, v, brief)) }) {
                                    Icon(Icons.Default.Share, "Share")
                                }
                            }
                        }
                    }

                    state.brief?.personaCards?.takeIf { it.isNotEmpty() }?.let { cards ->
                        SectionHeader("Family protection")
                        cards.forEach { c ->
                            AeroCard(Modifier.fillMaxWidth()) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(c.personaName, style = MaterialTheme.typography.labelLarge, color = forecast.current.risk.accent(), modifier = Modifier.weight(1f))
                                    if (c.maskRecommended) MicroBadge("😷 N95", MaterialTheme.colorScheme.tertiary)
                                }
                                Text(c.headline, style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 4.dp))
                                Text(c.advice, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                    if (state.personas.isEmpty() && !state.briefLoading) {
                        Text("Add household members in onboarding to get personalised protection cards.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
            AskAeroNestBar(forecast, v, Modifier.fillMaxWidth())
        }
        SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter).padding(bottom = 110.dp))
    }
}

@Composable
private fun TopBar(location: String, offline: Boolean, onRefresh: () -> Unit, onSearch: () -> Unit, isDark: Boolean, onToggleTheme: () -> Unit, onHousehold: () -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Icon(Icons.Default.LocationOn, null, tint = TelemetryOrange)
        Text(location, Modifier.weight(1f).padding(start = 4.dp), style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
        if (offline) MicroBadge("Offline", MaterialTheme.colorScheme.onSurfaceVariant)
        IconButton(onClick = onRefresh) { Icon(Icons.Default.Refresh, "Refresh") }
        IconButton(onClick = onSearch) { Icon(Icons.Default.Search, "Search") }
        IconButton(onClick = onToggleTheme) {
            Icon(if (isDark) Icons.Default.LightMode else Icons.Default.DarkMode, if (isDark) "Switch to light theme" else "Switch to dark theme")
        }
        IconButton(onClick = onHousehold) { Icon(Icons.Default.AccountCircle, "Household members") }
    }
}

@Composable
private fun HeroAqiCard(aqi: Int, pm25: Double) {
    val (label, pillColor) = aqiCategory(aqi)
    val glow = if (aqi > 100) TelemetryOrange else TelemetryAmber
    Card(
        Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(
            Modifier.fillMaxWidth().drawBehind {
                drawRect(Brush.radialGradient(listOf(glow.copy(alpha = 0.30f), Color.Transparent), center = Offset(size.width / 2, size.height * 0.30f), radius = size.width * 0.6f))
            }.padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            SectionHeader("Air Quality Index", Modifier.padding(bottom = 4.dp))
            Text("$aqi", style = MaterialTheme.typography.displayLarge, color = MaterialTheme.colorScheme.onSurface)
            Text("AQI", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Row(
                Modifier.padding(top = 12.dp).background(pillColor, RoundedCornerShape(50)).padding(horizontal = 16.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Default.Warning, null, Modifier.size(16.dp), tint = OnAccent)
                Text(" $label", color = OnAccent, style = MaterialTheme.typography.labelLarge, textAlign = TextAlign.Center)
            }
            Text(
                "Lung Load: ${lungLoad(pm25)} • PM2.5: ${pm25.roundToInt()} µg/m³",
                Modifier.padding(top = 12.dp, bottom = 4.dp),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

private fun aqiCategory(aqi: Int): Pair<String, Color> = when {
    aqi <= 50 -> "GOOD" to TelemetryGreen
    aqi <= 100 -> "MODERATE" to TelemetryAmber
    aqi <= 150 -> "UNHEALTHY FOR SENSITIVE" to TelemetryOrange
    aqi <= 200 -> "UNHEALTHY" to TelemetryOrange
    aqi <= 300 -> "VERY UNHEALTHY" to TelemetryOrange
    else -> "HAZARDOUS" to TelemetryRed
}

private fun lungLoad(pm25: Double): String = when {
    pm25 <= 12.0 -> "Light"
    pm25 <= 35.4 -> "Moderate"
    pm25 <= 55.4 -> "Elevated"
    pm25 <= 150.4 -> "Heavy"
    else -> "Severe"
}
