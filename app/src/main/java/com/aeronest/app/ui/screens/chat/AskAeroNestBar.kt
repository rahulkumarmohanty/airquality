package com.aeronest.app.ui.screens.chat

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MicOff
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.aeronest.app.domain.model.AirQualityForecast
import com.aeronest.app.domain.usecase.VentilationResult
import com.aeronest.app.ui.components.AeroCard

/** "Ask AeroNest" prompt bar with mic (SpeechRecognizer) and the latest Q&A shown above it. */
@Composable
fun AskAeroNestBar(
    forecast: AirQualityForecast?,
    ventilation: VentilationResult?,
    modifier: Modifier = Modifier,
    viewModel: ChatViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var text by remember { mutableStateOf("") }

    val micPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        if (ok) viewModel.startVoice(forecast, ventilation)
    }

    fun submit() { viewModel.ask(text, forecast, ventilation); text = "" }

    Surface(modifier, tonalElevation = 3.dp, shadowElevation = 8.dp, shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp)) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            state.messages.takeLast(2).let { recent ->
                recent.forEach { m ->
                    AeroCard(
                        Modifier.fillMaxWidth(),
                        container = if (m.fromUser) MaterialTheme.colorScheme.surfaceVariant else MaterialTheme.colorScheme.primaryContainer,
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(m.text, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                            if (!m.fromUser) IconButton(onClick = { viewModel.speak(m.text) }) { Icon(Icons.Default.VolumeUp, "Read aloud", tint = MaterialTheme.colorScheme.primary) }
                        }
                    }
                }
            }
            if (state.thinking) Text("Thinking…", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            state.voiceError?.let { Text(it, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.tertiary) }
            Row(verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(
                    value = text, onValueChange = { text = it }, singleLine = true,
                    placeholder = { Text(if (state.listening) "Listening…" else "Ask AeroNest: Is it safe to jog at 6 PM?") },
                    shape = RoundedCornerShape(50), modifier = Modifier.weight(1f),
                )
                IconButton(onClick = {
                    if (state.listening) viewModel.stopVoice()
                    else if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED)
                        viewModel.startVoice(forecast, ventilation)
                    else micPermission.launch(Manifest.permission.RECORD_AUDIO)
                }) {
                    Icon(if (state.listening) Icons.Default.MicOff else Icons.Default.Mic, "Voice question", tint = if (state.listening) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.primary)
                }
                IconButton(onClick = ::submit, enabled = text.isNotBlank()) { Icon(Icons.AutoMirrored.Filled.Send, "Send") }
            }
        }
    }
}
