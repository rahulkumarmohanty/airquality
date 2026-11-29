package com.aeronest.app.ui.screens.home

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Report
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.aeronest.app.domain.model.ActivityType
import com.aeronest.app.domain.model.AirQualityForecast
import com.aeronest.app.domain.model.CalendarShieldItem
import com.aeronest.app.domain.model.PlumeSource
import com.aeronest.app.domain.usecase.CalculateInhaledDoseUseCase
import com.aeronest.app.domain.usecase.CalendarShieldPlanner
import com.aeronest.app.domain.usecase.VentilationResult
import com.aeronest.app.ui.components.AeroCard
import com.aeronest.app.ui.components.HourlyPm25BarChart
import com.aeronest.app.ui.components.LungBudgetRing
import com.aeronest.app.ui.components.MicroBadge
import com.aeronest.app.ui.components.SectionHeader
import com.aeronest.app.ui.theme.OnAccent
import com.aeronest.app.ui.theme.SectionHeaderStyle
import com.aeronest.app.ui.theme.TelemetryAmber
import com.aeronest.app.ui.theme.TelemetryGreen
import com.aeronest.app.ui.theme.TelemetryOrange
import com.aeronest.app.util.ShareHelper
import java.time.LocalDate
import java.time.ZoneId
import java.util.Locale
import kotlin.math.roundToInt

private fun ringColor(remaining: Double): Color = if (remaining > 40) TelemetryAmber else TelemetryOrange

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun BreathBudgetScreen(forecast: AirQualityForecast?, ventilation: VentilationResult?, vm: BreathBudgetViewModel) {
    val context = LocalContext.current
    val snackbar = remember { SnackbarHostState() }
    val ui by vm.state.collectAsStateWithLifecycle()
    var simulateOpen by remember { mutableStateOf(false) }
    var plumeSheet by remember { mutableStateOf(false) }

    LaunchedEffect(ui.message) {
        ui.message?.let { snackbar.showSnackbar(it); vm.consumeMessage() }
    }
    LaunchedEffect(Unit) { vm.refreshPermissions() }

    val activityPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { vm.onPermissionsResult() }
    val calendarPermissions = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { vm.onPermissionsResult() }

    Box(Modifier.fillMaxSize()) {
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).statusBarsPadding().padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("BreathBudget™", style = MaterialTheme.typography.headlineMedium, modifier = Modifier.weight(1f))
                if (ui.activePlume != null) MicroBadge("Local Plume Active (2h)", MaterialTheme.colorScheme.tertiary)
            }

            val budget = ui.budget
            AeroCard(Modifier.fillMaxWidth()) {
                SectionHeader("Today's Lung Budget")
                if (budget == null) {
                    Row(Modifier.padding(top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                        CircularProgressIndicator(Modifier.padding(end = 12.dp).size(20.dp), strokeWidth = 2.dp, color = TelemetryOrange)
                        Text("Calculating today's lung budget…")
                    }
                } else {
                    Column(Modifier.fillMaxWidth().padding(top = 12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        LungBudgetRing(budget.remainingPercent.toFloat(), ringColor(budget.remainingPercent))
                        Row(Modifier.padding(top = 16.dp), verticalAlignment = Alignment.Bottom) {
                            Text("${budget.consumedMicrograms.roundToInt()} µg", color = TelemetryOrange, fontWeight = FontWeight.Bold, fontSize = 26.sp)
                            Text(" PM2.5 Inhaled", Modifier.padding(bottom = 3.dp), style = MaterialTheme.typography.titleMedium)
                        }
                        Text(
                            "Budget: ${budget.dailyLimitMicrograms.roundToInt()} µg/day • Resets in ${resetCountdown()}",
                            Modifier.padding(top = 4.dp), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Row(Modifier.padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                            MicroBadge("≈ ${String.format(Locale.US, "%.1f", budget.cigaretteEquivalent)} cigarettes", TelemetryAmber)
                            MicroBadge(
                                "${budget.currentActivityType.label} • ${String.format(Locale.US, "%.2f", budget.currentActivityType.ventilationM3PerHr)} m³/hr",
                                TelemetryOrange,
                            )
                        }
                        Text(
                            "Burning ≈ ${String.format(Locale.US, "%.1f", budget.burnRatePerHour)} µg/hr right now",
                            Modifier.padding(top = 8.dp), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }

                    if (!ui.activityPermissionGranted) {
                        PermissionCard("Track activity automatically", "AeroNest uses motion detection to tell walking, running or commuting from sitting still, so your lung budget stays accurate. You can skip this and use Simulate Activity instead.") {
                            if (Build.VERSION.SDK_INT >= 29) activityPermission.launch(Manifest.permission.ACTIVITY_RECOGNITION)
                        }
                    }
                    if (!ui.calendarPermissionGranted) {
                        PermissionCard("Shield your calendar", "Allow calendar access so AeroNest can spot outdoor plans on smoggy hours and move them to cleaner air.") {
                            calendarPermissions.launch(arrayOf(Manifest.permission.READ_CALENDAR, Manifest.permission.WRITE_CALENDAR))
                        }
                    }

                    FlowRow(Modifier.padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        AssistChip(onClick = { plumeSheet = true }, label = { Text("Report Micro-Plume") }, leadingIcon = { Icon(Icons.Default.Report, null) })
                        AssistChip(
                            onClick = { simulateOpen = !simulateOpen },
                            label = { Text("Simulate Activity") },
                            leadingIcon = { Icon(if (simulateOpen) Icons.Default.ExpandLess else Icons.Default.ExpandMore, null) },
                        )
                    }
                    if (simulateOpen) {
                        FlowRow(Modifier.padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf("Still" to ActivityType.STILL_INDOOR, "Walk" to ActivityType.WALKING, "Run" to ActivityType.RUNNING, "Commute" to ActivityType.IN_VEHICLE).forEach { (label, type) ->
                                FilterChip(selected = budget.currentActivityType == type, onClick = { vm.simulate(type) }, label = { Text(label) })
                            }
                            OutlinedButton(onClick = vm::addSampleRun) { Text("Add Sample 7:30 AM Run") }
                        }
                    }
                }
            }

            if (forecast != null && ventilation != null) {
                AeroCard(Modifier.fillMaxWidth()) {
                    SectionHeader("Hourly PM2.5 Forecast & Exposure", Modifier.padding(bottom = 12.dp))
                    HourlyPm25BarChart(forecast.hourly, ventilation)
                }
            }

            SectionHeader("Calendar Shield", Modifier.padding(top = 4.dp))
            when {
                ui.shieldLoading && ui.shield.isEmpty() -> AeroCard(Modifier.fillMaxWidth()) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        CircularProgressIndicator(Modifier.padding(end = 12.dp).size(20.dp), strokeWidth = 2.dp, color = TelemetryOrange)
                        Text("Scanning today's events…")
                    }
                }
                ui.shield.isEmpty() -> AeroCard(Modifier.fillMaxWidth()) {
                    Text("No outdoor plans found for the rest of today.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                else -> ui.shield.forEach { item ->
                    ShieldAlertCard(
                        item = item,
                        forecast = forecast,
                        limit = ui.budget?.dailyLimitMicrograms,
                        onReschedule = { vm.reschedule(item) },
                        onNotify = { item.advice?.let { ShareHelper.share(context, it.suggestedWhatsAppMessage) } },
                    )
                }
            }
        }
        SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter).padding(bottom = 24.dp))
    }

    if (plumeSheet) {
        PlumeSheet(
            busy = ui.reportingPlume,
            onDismiss = { plumeSheet = false },
            onReport = { photo, source -> vm.reportPlume(photo, source); plumeSheet = false },
        )
    }
}

private fun resetCountdown(): String {
    val zone = ZoneId.systemDefault()
    val now = java.time.ZonedDateTime.now(zone)
    val mins = java.time.Duration.between(now, LocalDate.now(zone).plusDays(1).atStartOfDay(zone)).toMinutes()
    return "${mins / 60} h ${mins % 60} min"
}

@Composable
private fun PermissionCard(title: String, text: String, onAllow: () -> Unit) {
    AeroCard(Modifier.fillMaxWidth().padding(top = 12.dp), container = MaterialTheme.colorScheme.surfaceVariant) {
        Text(title, style = MaterialTheme.typography.titleMedium)
        Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        TextButton(onClick = onAllow) { Text("Allow") }
    }
}

@Composable
private fun ShieldAlertCard(
    item: CalendarShieldItem,
    forecast: AirQualityForecast?,
    limit: Double?,
    onReschedule: () -> Unit,
    onNotify: () -> Unit,
) {
    val flagged = item.flagged
    val accent = if (flagged) TelemetryOrange else TelemetryGreen
    val advice = item.advice
    val shape = RoundedCornerShape(20.dp)
    val avgPm25 = remember(item, forecast) {
        forecast?.let { f ->
            val u = CalculateInhaledDoseUseCase()
            val e = item.event
            listOf(e.startMillis, (e.startMillis + e.endMillis) / 2, e.endMillis).map { u.pm25At(f.hourly, it) }.average().roundToInt()
        }
    }

    Column(
        Modifier.fillMaxWidth()
            .then(if (flagged) Modifier.shadow(14.dp, shape, ambientColor = accent, spotColor = accent) else Modifier)
            .background(MaterialTheme.colorScheme.surface, shape)
            .border(1.dp, accent.copy(alpha = if (flagged) 1f else 0.5f), shape)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        run {
            Text(
                if (flagged) "CALENDAR SHIELD ALERT • HIGH RISK DETECTED" else "CALENDAR SHIELD • LOW IMPACT",
                style = SectionHeaderStyle, color = accent,
            )
            Text("${CalendarShieldPlanner.formatMillis(item.event.startMillis)} — ${item.event.title}", fontWeight = FontWeight.Bold, fontSize = 20.sp, lineHeight = 26.sp)
            Text(
                listOfNotNull(item.event.location?.takeIf { it.isNotBlank() } ?: "Outdoor route", avgPm25?.let { "Projected PM2.5 $it µg/m³" }).joinToString(" • "),
                style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Row(
                Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.secondaryContainer, RoundedCornerShape(12.dp)).padding(12.dp),
                verticalAlignment = Alignment.Top,
            ) {
                Icon(Icons.Default.Warning, null, Modifier.size(18.dp), tint = TelemetryAmber)
                Text(
                    buildString {
                        append(" This ${item.activity.label.lowercase()} session burns ${item.budgetImpactPercent.roundToInt()}% of today's BreathBudget")
                        append(" (${item.projectedDoseMicrograms.roundToInt()} µg")
                        if (limit != null) append(" of ${limit.roundToInt()} µg")
                        append(").")
                    },
                    style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSecondaryContainer,
                )
            }
            if (advice != null) {
                Text(advice.rationale, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (advice.savedMicrograms > 0.5) {
                    val newAqi = forecast?.hourly?.firstOrNull { CalculateInhaledDoseUseCase.localHour(it.epochMillis) == advice.recommendedNewStartHour }?.usAqi
                    val safer = if (item.projectedDoseMicrograms > 0) (advice.savedMicrograms / item.projectedDoseMicrograms * 100).roundToInt() else 0
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                        Button(
                            onClick = onReschedule,
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = TelemetryOrange, contentColor = OnAccent),
                        ) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text("Reschedule to ${CalendarShieldPlanner.formatHour(advice.recommendedNewStartHour)}", fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
                                Text(listOfNotNull(newAqi?.let { "AQI $it" }, "$safer% safer").joinToString(" • "), style = MaterialTheme.typography.labelSmall)
                            }
                        }
                        OutlinedButton(onClick = onNotify, shape = RoundedCornerShape(14.dp), border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)) {
                            Icon(Icons.Default.Share, "Notify Group")
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
private fun PlumeSheet(busy: Boolean, onDismiss: () -> Unit, onReport: (Bitmap?, PlumeSource) -> Unit) {
    val context = LocalContext.current
    var source by remember { mutableStateOf(PlumeSource.BIOMASS_SMOKE) }
    val camera = rememberLauncherForActivityResult(ActivityResultContracts.TakePicturePreview()) { bmp -> if (bmp != null) onReport(bmp, source) }
    val cameraPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok -> if (ok) camera.launch(null) }

    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(Modifier.padding(horizontal = 20.dp).padding(bottom = 24.dp).navigationBarsPadding(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("Report Micro-Plume", style = MaterialTheme.typography.titleLarge)
            Text(
                "Spotted smoke or dust nearby? Tag it or snap a photo. AeroNest raises your local exposure estimate by 35% for 2 hours.",
                style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                PlumeSource.entries.forEach { s -> FilterChip(selected = source == s, onClick = { source = s }, label = { Text(s.label) }) }
            }
            if (busy) CircularProgressIndicator(color = TelemetryOrange)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(enabled = !busy, onClick = { onReport(null, source) }) { Text("Report with tag") }
                OutlinedButton(enabled = !busy, onClick = {
                    if (ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) camera.launch(null)
                    else cameraPermission.launch(Manifest.permission.CAMERA)
                }) {
                    Icon(Icons.Default.CameraAlt, null)
                    Text(" Snap photo")
                }
            }
        }
    }
}
