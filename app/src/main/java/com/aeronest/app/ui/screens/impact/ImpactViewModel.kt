package com.aeronest.app.ui.screens.impact

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.aeronest.app.data.repository.AirQualityRepository
import com.aeronest.app.data.repository.ImpactRepository
import com.aeronest.app.domain.model.CommunityQuest
import com.aeronest.app.domain.model.DailySwap
import com.aeronest.app.domain.model.SwapCategory
import com.aeronest.app.domain.usecase.ComputeExposureSavingsUseCase
import com.aeronest.app.domain.usecase.ExposureSavings
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class SwapExplainer(val swapTitle: String, val text: String?, val loading: Boolean)

data class ImpactUiState(
    val outdoorPm25: Double = 60.0,
    val filter: SwapCategory? = null,
    val swaps: List<DailySwap> = emptyList(),
    val savings: ExposureSavings = ExposureSavings(60.0, 0.0, 0.0, 0.0, 0.0, 0.0),
    val quest: CommunityQuest? = null,
    val explainer: SwapExplainer? = null,
) {
    val visibleSwaps get() = if (filter == null) swaps else swaps.filter { it.category == filter }
}

@HiltViewModel
class ImpactViewModel @Inject constructor(
    private val impact: ImpactRepository,
    private val air: AirQualityRepository,
    private val compute: ComputeExposureSavingsUseCase,
) : ViewModel() {

    private val pm25 = MutableStateFlow(60.0)
    private val filter = MutableStateFlow<SwapCategory?>(null)
    private val explainer = MutableStateFlow<SwapExplainer?>(null)

    val state: StateFlow<ImpactUiState> = MutableStateFlow(ImpactUiState()).also { out ->
        viewModelScope.launch {
            pm25.value = air.cachedForecast()?.current?.pm25 ?: 60.0
            combine(impact.observeSwaps(), impact.observeQuest(), pm25, filter, explainer) { swaps, quest, pm, f, ex ->
                ImpactUiState(pm, f, swaps, compute(pm, swaps), quest, ex)
            }.collect { s -> out.value = s }
        }
    }

    fun setFilter(c: SwapCategory?) { filter.value = c }

    fun toggle(swap: DailySwap) {
        val enable = !swap.enabled
        viewModelScope.launch {
            impact.setSwap(swap, enable)
            explainer.value = SwapExplainer(swap.title, null, true)
            val text = runCatching { impact.explain(swap, enable, pm25.value) }.getOrNull()
            explainer.update { SwapExplainer(swap.title, text ?: "Couldn't generate an explanation right now.", false) }
        }
    }
}
