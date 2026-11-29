package com.aeronest.app.ui.screens.onboarding

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.aeronest.app.domain.model.AgeGroup
import com.aeronest.app.domain.model.CommuteMode
import com.aeronest.app.domain.model.HouseholdPersona
import com.aeronest.app.domain.model.Sensitivity

/** Lets users add or remove household members after onboarding (e.g. when they chose "Skip for now"). */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HouseholdSheet(onDismiss: () -> Unit, viewModel: OnboardingViewModel = hiltViewModel()) {
    val personas by viewModel.personas.collectAsStateWithLifecycle()
    var name by remember { mutableStateOf("") }
    var age by remember { mutableStateOf(AgeGroup.ADULT) }
    var sens by remember { mutableStateOf(Sensitivity.NONE) }
    var commute by remember { mutableStateOf(CommuteMode.METRO_BUS) }

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(
            Modifier.verticalScroll(rememberScrollState()).imePadding().navigationBarsPadding().padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text("Your household", style = MaterialTheme.typography.titleLarge)
            if (personas.isEmpty()) {
                Text("No members yet. Add one to get personalised protection tips.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            personas.forEach { p ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(p.name, style = MaterialTheme.typography.titleMedium)
                        Text("${p.ageGroup.label} · ${p.sensitivity.label} · ${p.commuteMode.label}", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    IconButton(onClick = { viewModel.removePersona(p.id) }) { Icon(Icons.Default.Close, "Remove ${p.name}") }
                }
            }
            OutlinedTextField(name, { name = it }, label = { Text("Name") }, singleLine = true, modifier = Modifier.fillMaxWidth().padding(top = 8.dp))
            ChipGroup("Age group", AgeGroup.entries, age, { it.label }) { age = it }
            ChipGroup("Sensitivity", Sensitivity.entries, sens, { it.label }) { sens = it }
            ChipGroup("Primary commute", CommuteMode.entries, commute, { it.label }) { commute = it }
            Button(
                onClick = {
                    viewModel.addPersona(HouseholdPersona(name = name.trim(), ageGroup = age, sensitivity = sens, commuteMode = commute))
                    name = ""
                },
                enabled = name.isNotBlank(),
                modifier = Modifier.fillMaxWidth().padding(top = 12.dp, bottom = 16.dp),
            ) { Text("Add household member") }
        }
    }
}
