package com.aeronest.app.ui.screens.onboarding

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.aeronest.app.data.local.PreferencesManager
import com.aeronest.app.data.repository.AirQualityRepository
import com.aeronest.app.domain.model.HouseholdPersona
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class OnboardingViewModel @Inject constructor(
    private val repo: AirQualityRepository,
    private val prefs: PreferencesManager,
) : ViewModel() {

    val personas: StateFlow<List<HouseholdPersona>> =
        repo.observePersonas().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    fun addPersona(p: HouseholdPersona) { viewModelScope.launch { repo.addPersona(p) } }
    fun removePersona(id: Long) { viewModelScope.launch { repo.removePersona(id) } }

    fun finish(onDone: () -> Unit) {
        viewModelScope.launch {
            prefs.setOnboardingDone(true)
            onDone()
        }
    }
}
