package com.aeronest.app.ui.screens.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.aeronest.app.data.local.DisplayMode
import com.aeronest.app.data.local.PreferencesManager
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class ThemeViewModel @Inject constructor(private val prefs: PreferencesManager) : ViewModel() {
    val displayMode: StateFlow<DisplayMode> = prefs.displayMode.stateIn(viewModelScope, SharingStarted.Eagerly, DisplayMode.TELEMETRY_DARK)

    fun toggle() {
        viewModelScope.launch {
            prefs.setDisplayMode(if (displayMode.value == DisplayMode.TELEMETRY_DARK) DisplayMode.CALM_LIGHT else DisplayMode.TELEMETRY_DARK)
        }
    }
}
