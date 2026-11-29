package com.aeronest.app.domain.usecase

import com.aeronest.app.domain.model.DailySwap
import javax.inject.Inject

data class ExposureSavings(
    val outdoorPm25: Double,
    /** Personal PM2.5 exposure avoided, µg/m³. */
    val personalAvoidedUgm3: Double,
    val personalReductionPercent: Double,
    val co2SavedKg: Double,
    val noxSavedGrams: Double,
    val pm25PreventedGrams: Double,
)

class ComputeExposureSavingsUseCase @Inject constructor() {

    /**
     * Personal reductions compound multiplicatively (diminishing returns) and are
     * capped at [MAX_PERSONAL_REDUCTION]; community figures are additive.
     */
    operator fun invoke(outdoorPm25: Double, swaps: List<DailySwap>): ExposureSavings {
        val active = swaps.filter { it.enabled }
        val remaining = active.fold(1.0) { acc, s ->
            acc * (1.0 - s.personalReductionPercent.coerceIn(0.0, 100.0) / 100.0)
        }
        val percent = ((1.0 - remaining) * 100.0).coerceAtMost(MAX_PERSONAL_REDUCTION)
        val pm = outdoorPm25.coerceAtLeast(0.0)
        return ExposureSavings(
            outdoorPm25 = pm,
            personalAvoidedUgm3 = pm * percent / 100.0,
            personalReductionPercent = percent,
            co2SavedKg = active.sumOf { it.co2SavedKg },
            noxSavedGrams = active.sumOf { it.noxSavedGrams },
            pm25PreventedGrams = active.sumOf { it.pm25PreventedGrams },
        )
    }

    companion object { const val MAX_PERSONAL_REDUCTION = 80.0 }
}
