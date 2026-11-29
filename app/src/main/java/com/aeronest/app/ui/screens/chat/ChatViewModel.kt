package com.aeronest.app.ui.screens.chat

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.aeronest.app.data.repository.AirQualityRepository
import com.aeronest.app.domain.model.AirQualityForecast
import com.aeronest.app.domain.usecase.VentilationResult
import com.aeronest.app.util.VoiceHelper
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class ChatMessage(val fromUser: Boolean, val text: String)

data class ChatUiState(
    val messages: List<ChatMessage> = emptyList(),
    val thinking: Boolean = false,
    val listening: Boolean = false,
    val voiceError: String? = null,
)

@HiltViewModel
class ChatViewModel @Inject constructor(
    private val repo: AirQualityRepository,
    private val voice: VoiceHelper,
) : ViewModel() {

    private val _state = MutableStateFlow(ChatUiState())
    val state: StateFlow<ChatUiState> = _state

    fun ask(question: String, forecast: AirQualityForecast?, ventilation: VentilationResult?) {
        val q = question.trim()
        if (q.isEmpty() || forecast == null || ventilation == null) return
        _state.update { it.copy(messages = it.messages + ChatMessage(true, q), thinking = true, voiceError = null) }
        viewModelScope.launch {
            val answer = runCatching { repo.ask(q, forecast, ventilation, repo.personas()) }
                .getOrElse { "I couldn't reach the assistant just now. Try again in a moment." }
            _state.update { it.copy(messages = it.messages + ChatMessage(false, answer), thinking = false) }
        }
    }

    fun startVoice(forecast: AirQualityForecast?, ventilation: VentilationResult?) {
        voice.startListening(
            onResult = { text ->
                _state.update { it.copy(listening = false) }
                ask(text, forecast, ventilation)
            },
            onError = { msg -> _state.update { it.copy(listening = false, voiceError = msg) } },
            onListening = { _state.update { it.copy(listening = true, voiceError = null) } },
        )
        _state.update { it.copy(listening = true) }
    }

    fun stopVoice() {
        voice.stopListening()
        _state.update { it.copy(listening = false) }
    }

    fun speak(text: String) = voice.speak(text)

    override fun onCleared() {
        voice.stopListening()
    }
}
