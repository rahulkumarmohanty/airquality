package com.aeronest.app.ui.screens.home

import android.content.Context
import androidx.glance.appwidget.updateAll
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.aeronest.app.data.repository.AirQualityRepository
import com.aeronest.app.domain.model.AirQualityForecast
import com.aeronest.app.domain.model.DailyBrief
import com.aeronest.app.domain.model.HouseholdPersona
import com.aeronest.app.domain.usecase.CalculateVentilationWindowUseCase
import com.aeronest.app.domain.usecase.VentilationResult
import com.aeronest.app.util.LocationHelper
import com.aeronest.app.util.VoiceHelper
import com.aeronest.app.widget.AeroNestWidget
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class HomeUiState(
    val loading: Boolean = true,
    val forecast: AirQualityForecast? = null,
    val ventilation: VentilationResult? = null,
    val personas: List<HouseholdPersona> = emptyList(),
    val brief: DailyBrief? = null,
    val briefLoading: Boolean = false,
    val selectedHour: Int = 0,
    val speaking: Boolean = false,
)

@HiltViewModel
class HomeViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val repo: AirQualityRepository,
    private val locationHelper: LocationHelper,
    private val ventilationUseCase: CalculateVentilationWindowUseCase,
    private val voice: VoiceHelper,
) : ViewModel() {

    private val _state = MutableStateFlow(HomeUiState())
    val state: StateFlow<HomeUiState> = _state

    init { refresh() }

    fun refresh() {
        viewModelScope.launch {
            _state.update { it.copy(loading = true) }
            val loc = locationHelper.resolveLocation()
            val forecast = repo.getForecast(loc.lat, loc.lon, loc.name)
            val v = ventilationUseCase(forecast.hourly)
            val personas = repo.personas()
            _state.update { it.copy(loading = false, forecast = forecast, ventilation = v, personas = personas, selectedHour = 0, briefLoading = true) }
            runCatching { AeroNestWidget().updateAll(context) }
            val brief = repo.dailyBrief(forecast, v, personas)
            _state.update { it.copy(brief = brief, briefLoading = false) }
        }
    }

    fun selectHour(i: Int) = _state.update { it.copy(selectedHour = i) }

    fun speakBrief() {
        val s = _state.value
        if (s.speaking) { voice.stopSpeaking(); _state.update { it.copy(speaking = false) }; return }
        val brief = s.brief ?: return
        val text = buildString {
            append("Good day. ${brief.summary} ${brief.errandAdvice} ")
            brief.personaCards.forEach { append("${it.personaName}: ${it.headline}. ${it.advice} ") }
        }
        _state.update { it.copy(speaking = true) }
        voice.speak(text) { _state.update { it.copy(speaking = false) } }
    }

    override fun onCleared() { voice.stopSpeaking() }
}
