package com.aeronest.app.ui.screens.home

import android.graphics.Bitmap
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.aeronest.app.data.repository.AirQualityRepository
import com.aeronest.app.data.repository.BreathBudgetRepository
import com.aeronest.app.data.repository.CalendarShieldRepository
import com.aeronest.app.domain.model.ActivityType
import com.aeronest.app.domain.model.AirQualityForecast
import com.aeronest.app.domain.model.BreathBudgetState
import com.aeronest.app.domain.model.CalendarShieldItem
import com.aeronest.app.domain.model.MicroPlume
import com.aeronest.app.domain.model.PlumeSource
import com.aeronest.app.domain.usecase.CalculateInhaledDoseUseCase
import com.aeronest.app.domain.usecase.CalendarShieldPlanner
import com.aeronest.app.util.ActivityTrackerHelper
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class BreathBudgetUiState(
    val budget: BreathBudgetState? = null,
    val activePlume: MicroPlume? = null,
    val shield: List<CalendarShieldItem> = emptyList(),
    val shieldLoading: Boolean = false,
    val activityPermissionGranted: Boolean = true,
    val calendarPermissionGranted: Boolean = true,
    val reportingPlume: Boolean = false,
    val message: String? = null,
)

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class BreathBudgetViewModel @Inject constructor(
    private val repo: BreathBudgetRepository,
    private val calendarRepo: CalendarShieldRepository,
    private val airRepo: AirQualityRepository,
    private val doseUseCase: CalculateInhaledDoseUseCase,
    private val planner: CalendarShieldPlanner,
    private val tracker: ActivityTrackerHelper,
) : ViewModel() {

    private val forecast = MutableStateFlow<AirQualityForecast?>(null)
    private val _state = MutableStateFlow(BreathBudgetUiState())
    val state: StateFlow<BreathBudgetUiState> = _state

    init {
        refreshPermissions()
        val ticker = flow { while (true) { emit(System.currentTimeMillis()); delay(TICK_MS) } }
        val day = flow { while (true) { emit(BreathBudgetRepository.today()); delay(60_000) } }.distinctUntilChanged()
        viewModelScope.launch {
            combine(
                day.flatMapLatest { repo.observeDay(it) },
                airRepo.observePersonas(),
                forecast.filterNotNull(),
                repo.observePlumes(),
                ticker,
            ) { segments, personas, f, plumes, now ->
                val multiplier = BreathBudgetRepository.plumeMultiplierAt(plumes, f.latitude, f.longitude, now)
                val active = plumes.firstOrNull { it.expiresAtMillis > now }
                doseUseCase(segments, personas, now, f.hourly, multiplier) to (if (multiplier > 1.0) active else null)
            }.collect { (budget, plume) ->
                val plumeChanged = _state.value.activePlume?.id != plume?.id
                _state.update { it.copy(budget = budget, activePlume = plume) }
                if (plumeChanged && _state.value.shield.isNotEmpty()) refreshShield()
            }
        }
    }

    /** Called whenever Home has a (new) forecast. */
    fun load(f: AirQualityForecast) {
        forecast.value = f
        viewModelScope.launch {
            repo.ensureTracking(f.hourly)
            if (tracker.hasPermission()) tracker.start()
            refreshShield()
        }
    }

    fun refreshPermissions() {
        _state.update { it.copy(activityPermissionGranted = tracker.hasPermission(), calendarPermissionGranted = calendarRepo.hasReadPermission() && calendarRepo.hasWritePermission()) }
    }

    fun onPermissionsResult() {
        refreshPermissions()
        viewModelScope.launch {
            if (tracker.hasPermission()) tracker.start()
            refreshShield()
        }
    }

    fun simulate(activity: ActivityType) {
        val f = forecast.value ?: return
        viewModelScope.launch { repo.onActivityChange(activity, hourly = f.hourly) }
    }

    fun addSampleRun() {
        calendarRepo.addSampleRun()
        refreshShield()
    }

    fun refreshShield() {
        val f = forecast.value ?: return
        viewModelScope.launch {
            _state.update { it.copy(shieldLoading = true) }
            val budget = _state.value.budget
            val personas = airRepo.personas()
            val limit = doseUseCase.dailyLimit(personas)
            val remaining = budget?.let { limit - it.consumedMicrograms } ?: limit
            val multiplier = if (_state.value.activePlume != null) CalculateInhaledDoseUseCase.PLUME_MULTIPLIER else 1.0
            val items = runCatching { calendarRepo.buildShield(f.hourly, limit, remaining.coerceAtLeast(0.0), multiplier) }.getOrDefault(emptyList())
            _state.update { it.copy(shield = items, shieldLoading = false) }
        }
    }

    fun reschedule(item: CalendarShieldItem) {
        val advice = item.advice ?: return
        viewModelScope.launch {
            val (start, end) = planner.movedWindow(item.event, advice.recommendedNewStartHour)
            val ok = calendarRepo.rescheduleEvent(item.event.id, start, end)
            val msg = if (ok) "Moved “${item.event.title}” to ${CalendarShieldPlanner.formatMillis(start)}"
            else "Couldn't update the calendar. Check calendar permission."
            _state.update { it.copy(message = msg) }
            if (ok) refreshShield()
        }
    }

    fun reportPlume(photo: Bitmap?, tagged: PlumeSource) {
        viewModelScope.launch {
            _state.update { it.copy(reportingPlume = true) }
            val c = repo.classifyPlume(photo, tagged)
            val f = forecast.value
            if (f != null) repo.reportPlume(f.latitude, f.longitude, c)
            _state.update { it.copy(reportingPlume = false, message = "Reported: ${c.source.label}. Local exposure ×${CalculateInhaledDoseUseCase.PLUME_MULTIPLIER} for 2 h.") }
        }
    }

    fun consumeMessage() = _state.update { it.copy(message = null) }

    private companion object { const val TICK_MS = 30_000L }
}
