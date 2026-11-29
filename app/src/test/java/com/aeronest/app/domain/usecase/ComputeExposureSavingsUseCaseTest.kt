package com.aeronest.app.domain.usecase

import com.aeronest.app.domain.model.DailySwap
import com.aeronest.app.domain.model.SwapCategory
import org.junit.Assert.assertEquals
import org.junit.Test

class ComputeExposureSavingsUseCaseTest {
    private val useCase = ComputeExposureSavingsUseCase()

    private fun swap(id: String, pct: Double, co2: Double, on: Boolean) =
        DailySwap(id, id, "", SwapCategory.HOME, pct, co2, co2 * 2, co2 / 10, on)

    @Test fun noActiveSwapsSavesNothing() {
        val r = useCase(100.0, listOf(swap("a", 20.0, 1.0, false)))
        assertEquals(0.0, r.personalAvoidedUgm3, 1e-9)
        assertEquals(0.0, r.co2SavedKg, 1e-9)
    }

    @Test fun reductionsCompoundAndCommunityTotalsAdd() {
        val r = useCase(100.0, listOf(swap("a", 20.0, 1.5, true), swap("b", 10.0, 2.5, true), swap("c", 50.0, 9.0, false)))
        assertEquals(28.0, r.personalReductionPercent, 1e-9)
        assertEquals(28.0, r.personalAvoidedUgm3, 1e-9)
        assertEquals(4.0, r.co2SavedKg, 1e-9)
        assertEquals(8.0, r.noxSavedGrams, 1e-9)
    }

    @Test fun personalReductionIsCapped() {
        val r = useCase(200.0, listOf(swap("a", 70.0, 1.0, true), swap("b", 70.0, 1.0, true)))
        assertEquals(ComputeExposureSavingsUseCase.MAX_PERSONAL_REDUCTION, r.personalReductionPercent, 1e-9)
        assertEquals(160.0, r.personalAvoidedUgm3, 1e-9)
    }

    @Test fun negativePm25IsClamped() {
        assertEquals(0.0, useCase(-5.0, listOf(swap("a", 20.0, 1.0, true))).personalAvoidedUgm3, 1e-9)
    }
}
