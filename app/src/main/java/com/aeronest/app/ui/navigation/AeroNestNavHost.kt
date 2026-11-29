package com.aeronest.app.ui.navigation

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Eco
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.MonitorHeart
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.foundation.layout.Column
import androidx.activity.ComponentActivity
import androidx.compose.ui.platform.LocalContext
import com.aeronest.app.ui.screens.home.BreathBudgetScreen
import com.aeronest.app.ui.screens.home.BreathBudgetViewModel
import com.aeronest.app.ui.screens.home.HomeViewModel
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navDeepLink
import androidx.lifecycle.viewModelScope
import com.aeronest.app.data.local.PreferencesManager
import com.aeronest.app.ui.screens.home.HomeScreen
import com.aeronest.app.ui.screens.impact.ImpactScreen
import com.aeronest.app.ui.screens.onboarding.OnboardingScreen
import com.aeronest.app.ui.screens.roomscan.RoomScanScreen
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject

object Routes {
    const val ONBOARDING = "onboarding"
    const val HOME = "home"
    const val SCAN = "roomscan"
    const val IMPACT = "impact"
    const val BUDGET = "breathbudget"
}

private data class Tab(val route: String, val label: String, val icon: ImageVector)

private val tabs = listOf(
    Tab(Routes.HOME, "Home", Icons.Default.Home),
    Tab(Routes.SCAN, "Room Scan", Icons.Default.CameraAlt),
    Tab(Routes.BUDGET, "Budget", Icons.Default.MonitorHeart),
    Tab(Routes.IMPACT, "Impact", Icons.Default.Eco),
)

@HiltViewModel
class AppViewModel @Inject constructor(prefs: PreferencesManager) : ViewModel() {
    /** null while DataStore is loading. */
    val onboarded: StateFlow<Boolean?> = prefs.onboardingDone.stateIn(viewModelScope, SharingStarted.Eagerly, null)
}

@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
fun AeroNestNavHost(appViewModel: AppViewModel = hiltViewModel()) {
    val onboarded by appViewModel.onboarded.collectAsStateWithLifecycle()
    val done = onboarded ?: run {
        Box(Modifier.fillMaxSize())
        return
    }
    val nav = rememberNavController()
    val activity = LocalContext.current as ComponentActivity
    val route = nav.currentBackStackEntryAsState().value?.destination?.route

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        bottomBar = {
            if (route in tabs.map { it.route } && !WindowInsets.isImeVisible) {
                Column {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    NavigationBar(containerColor = MaterialTheme.colorScheme.background, tonalElevation = 0.dp) {
                        tabs.forEach { t ->
                            NavigationBarItem(
                                selected = route == t.route,
                                onClick = {
                                    nav.navigate(t.route) {
                                        popUpTo(nav.graph.findStartDestination().id) { saveState = true }
                                        launchSingleTop = true
                                        restoreState = true
                                    }
                                },
                                icon = { Icon(t.icon, t.label) },
                                label = { Text(t.label, maxLines = 1) },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = MaterialTheme.colorScheme.primary,
                                    selectedTextColor = MaterialTheme.colorScheme.primary,
                                    indicatorColor = Color.Transparent,
                                    unselectedIconColor = MaterialTheme.colorScheme.outline,
                                    unselectedTextColor = MaterialTheme.colorScheme.outline,
                                ),
                            )
                        }
                    }
                }
            }
        },
    ) { padding ->
        NavHost(nav, startDestination = if (done) Routes.HOME else Routes.ONBOARDING, modifier = Modifier.padding(padding).consumeWindowInsets(padding).imePadding()) {
            composable(Routes.ONBOARDING) {
                OnboardingScreen(onFinished = {
                    nav.navigate(Routes.HOME) { popUpTo(Routes.ONBOARDING) { inclusive = true } }
                })
            }
            composable(Routes.HOME, deepLinks = listOf(navDeepLink { uriPattern = "aeronest://home" })) {
                HomeScreen(
                    viewModel = hiltViewModel<HomeViewModel>(activity),
                    budgetViewModel = hiltViewModel<BreathBudgetViewModel>(activity),
                )
            }
            composable(Routes.BUDGET) {
                val home by hiltViewModel<HomeViewModel>(activity).state.collectAsStateWithLifecycle()
                BreathBudgetScreen(home.forecast, home.ventilation, hiltViewModel<BreathBudgetViewModel>(activity))
            }
            composable(Routes.SCAN) { RoomScanScreen() }
            composable(Routes.IMPACT) { ImpactScreen() }
        }
    }
}
