package com.aeronest.app

import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.aeronest.app.data.local.DisplayMode
import com.aeronest.app.data.local.PreferencesManager
import com.aeronest.app.ui.navigation.AeroNestNavHost
import com.aeronest.app.ui.theme.AeroNestTheme
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    @Inject lateinit var prefs: PreferencesManager

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT), navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT))
        setContent {
            val mode by prefs.displayMode.collectAsStateWithLifecycle(DisplayMode.TELEMETRY_DARK)
            LaunchedEffect(mode) {
                val bars = if (mode == DisplayMode.TELEMETRY_DARK) SystemBarStyle.dark(Color.TRANSPARENT)
                else SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
                enableEdgeToEdge(statusBarStyle = bars, navigationBarStyle = bars)
            }
            AeroNestTheme(mode) { AeroNestNavHost() }
        }
    }
}
