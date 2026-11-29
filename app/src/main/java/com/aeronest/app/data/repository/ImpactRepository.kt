package com.aeronest.app.data.repository

import com.aeronest.app.data.local.AppDatabase
import com.aeronest.app.data.local.PreferencesManager
import com.aeronest.app.data.local.SwapLogEntity
import com.aeronest.app.data.remote.GeminiService
import com.aeronest.app.domain.model.CommunityQuest
import com.aeronest.app.domain.model.DailySwap
import com.aeronest.app.domain.model.SwapCategory
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class ImpactRepository @Inject constructor(
    private val prefs: PreferencesManager,
    private val db: AppDatabase,
    private val gemini: GeminiService,
) {
    /** Catalogue of swaps with the user's current on/off state applied. */
    fun observeSwaps(): Flow<List<DailySwap>> = prefs.activeSwapIds.map { active ->
        CATALOG.map { it.copy(enabled = it.id in active) }
    }

    fun observeQuest(): Flow<CommunityQuest> =
        db.swapLogDao().observeCo2Since(System.currentTimeMillis() - WEEK_MS).map { mine ->
            CommunityQuest("Clean-Air Quest: Save 500 kg CO₂ this week", 500.0, NEIGHBORHOOD_BASE_KG, mine)
        }

    suspend fun setSwap(swap: DailySwap, enabled: Boolean) {
        prefs.setSwapActive(swap.id, enabled)
        if (enabled) db.swapLogDao().insert(SwapLogEntity(swapId = swap.id, co2Kg = swap.co2SavedKg, loggedAt = System.currentTimeMillis()))
        else db.swapLogDao().deleteLatest(swap.id)
    }

    suspend fun explain(swap: DailySwap, enabled: Boolean, outdoorPm25: Double): String =
        gemini.explainSwap(swap, enabled, outdoorPm25)

    companion object {
        private const val WEEK_MS = 7 * 24 * 3_600_000L
        private const val NEIGHBORHOOD_BASE_KG = 312.0

        val CATALOG = listOf(
            DailySwap("metro", "Shift to Metro/Bus", "Leave the car at home for your commute.", SwapCategory.TRANSIT, 15.0, 2.6, 4.1, 0.35),
            DailySwap("no_idle", "No-Idling School Drop-off", "Switch the engine off while waiting at school gates.", SwapCategory.TRANSIT, 8.0, 0.4, 1.2, 0.10),
            DailySwap("delay_errand", "Delay Outdoor Errand to 2 PM", "Run errands in the afternoon dispersion window.", SwapCategory.TRANSIT, 22.0, 0.3, 0.5, 0.05),
            DailySwap("carpool", "Carpool with a Neighbour", "Share one ride instead of two.", SwapCategory.TRANSIT, 5.0, 1.8, 2.9, 0.22),
            DailySwap("wet_mop", "Wet-Mop Instead of Dry Sweep", "Stop re-suspending settled dust.", SwapCategory.HOME, 9.0, 0.0, 0.0, 0.0),
            DailySwap("seal_gaps", "Seal Window Gaps + Purifier", "Block infiltration and filter the air you breathe at night.", SwapCategory.HOME, 18.0, 0.2, 0.0, 0.0),
            DailySwap("induction", "Use Induction/Electric Kettle", "Replace gas/biomass burners for quick boils.", SwapCategory.COOKING, 12.0, 0.9, 0.8, 0.12),
            DailySwap("hood", "Run Exhaust Hood While Cooking", "Vent cooking fumes outdoors during the clean window.", SwapCategory.COOKING, 10.0, 0.0, 0.0, 0.0),
        )
    }
}
