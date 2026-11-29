package com.aeronest.app.ui.screens.onboarding

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.aeronest.app.domain.model.AgeGroup
import com.aeronest.app.domain.model.CommuteMode
import com.aeronest.app.domain.model.HouseholdPersona
import com.aeronest.app.domain.model.Sensitivity
import com.aeronest.app.ui.components.AeroCard
import com.aeronest.app.ui.theme.MintGreen

private data class PermissionItem(val permission: String, val title: String, val rationale: String, val icon: ImageVector)

private fun permissionItems(): List<PermissionItem> = buildList {
    add(PermissionItem(Manifest.permission.ACCESS_FINE_LOCATION, "Location", "Used to show hyperlocal air quality for where you are. Coarse location is enough.", Icons.Default.LocationOn))
    add(PermissionItem(Manifest.permission.CAMERA, "Camera", "Lets AI Room Scan photograph a room and suggest ways to reduce indoor pollution. Photos stay on your device unless you scan.", Icons.Default.CameraAlt))
    if (Build.VERSION.SDK_INT >= 33) {
        add(PermissionItem(Manifest.permission.POST_NOTIFICATIONS, "Notifications", "Sends a gentle alert when a smog spike starts and when it's safe to open windows.", Icons.Default.Notifications))
    }
    add(PermissionItem(Manifest.permission.RECORD_AUDIO, "Microphone", "Enables hands-free questions like “Is it safe to jog at 6 PM?”", Icons.Default.Mic))
}

// Location is requested as a coarse+fine pair so the user can choose approximate or precise.
private fun requestSet(p: String): Array<String> =
    if (p == Manifest.permission.ACCESS_FINE_LOCATION) arrayOf(Manifest.permission.ACCESS_COARSE_LOCATION, p) else arrayOf(p)

private fun Context.isGranted(p: String) = ContextCompat.checkSelfPermission(this, p) == PackageManager.PERMISSION_GRANTED

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun OnboardingScreen(onFinished: () -> Unit, viewModel: OnboardingViewModel = hiltViewModel()) {
    val context = LocalContext.current
    val personas by viewModel.personas.collectAsStateWithLifecycle()
    val items = remember { permissionItems() }
    val granted = remember { mutableStateMapOf<String, Boolean>().apply { items.forEach { put(it.permission, requestSet(it.permission).any { p -> context.isGranted(p) }) } } }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        items.forEach { granted[it.permission] = requestSet(it.permission).any { p -> context.isGranted(p) } }
    }

    // Show the system permission prompts as soon as the app opens for the first time.
    LaunchedEffect(Unit) {
        val missing = items.filter { granted[it.permission] != true }.flatMap { requestSet(it.permission).toList() }
        if (missing.isNotEmpty()) launcher.launch(missing.toTypedArray())
    }

    var name by remember { mutableStateOf("") }
    var age by remember { mutableStateOf(AgeGroup.ADULT) }
    var sens by remember { mutableStateOf(Sensitivity.NONE) }
    var commute by remember { mutableStateOf(CommuteMode.METRO_BUS) }

    LazyColumn(
        Modifier.fillMaxSize().statusBarsPadding(),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        item {
            Text("Welcome to AeroNest", style = MaterialTheme.typography.headlineMedium)
            Text(
                "Calm, clear guidance for breathing easier during smog season.",
                style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        item { Text("Permissions", style = MaterialTheme.typography.titleLarge) }
        items(items, key = { it.permission }) { item ->
            AeroCard(Modifier.fillMaxWidth()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(item.icon, null, tint = MintGreen)
                    Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                        Text(item.title, style = MaterialTheme.typography.titleMedium)
                        Text(item.rationale, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    if (granted[item.permission] == true) Icon(Icons.Default.CheckCircle, "Granted", tint = MintGreen)
                    else OutlinedButton(onClick = { launcher.launch(requestSet(item.permission)) }) { Text("Allow") }
                }
            }
        }
        item { Text("Your household", style = MaterialTheme.typography.titleLarge) }
        item {
            AeroCard(Modifier.fillMaxWidth()) {
                OutlinedTextField(name, { name = it }, label = { Text("Name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                ChipGroup("Age group", AgeGroup.entries, age, { it.label }) { age = it }
                ChipGroup("Sensitivity", Sensitivity.entries, sens, { it.label }) { sens = it }
                ChipGroup("Primary commute", CommuteMode.entries, commute, { it.label }) { commute = it }
                Button(
                    onClick = {
                        viewModel.addPersona(HouseholdPersona(name = name.trim(), ageGroup = age, sensitivity = sens, commuteMode = commute))
                        name = ""
                    },
                    enabled = name.isNotBlank(),
                    modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
                ) { Text("Add household member") }
            }
        }
        items(personas, key = { it.id }) { p ->
            AeroCard(Modifier.fillMaxWidth()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(p.name, style = MaterialTheme.typography.titleMedium)
                        Text("${p.ageGroup.label} · ${p.sensitivity.label} · ${p.commuteMode.label}", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    IconButton(onClick = { viewModel.removePersona(p.id) }) { Icon(Icons.Default.Close, "Remove ${p.name}") }
                }
            }
        }
        item {
            Spacer(Modifier.height(4.dp))
            Button(onClick = { viewModel.finish(onFinished) }, modifier = Modifier.fillMaxWidth().height(52.dp)) {
                Text(if (personas.isEmpty()) "Skip for now" else "Start breathing easier")
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun <T> ChipGroup(label: String, options: List<T>, selected: T, text: (T) -> String, onSelect: (T) -> Unit) {
    Text(label, style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(top = 12.dp, bottom = 4.dp))
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        options.forEach { o -> FilterChip(selected = o == selected, onClick = { onSelect(o) }, label = { Text(text(o)) }) }
    }
}
