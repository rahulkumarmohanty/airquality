package com.aeronest.app.domain.model

enum class SwapCategory(val label: String) {
    TRANSIT("Transit"), HOME("Home"), COOKING("Cooking")
}

data class DailySwap(
    val id: String,
    val title: String,
    val description: String,
    val category: SwapCategory,
    /** Reduction of the user's personal PM2.5 exposure, 0..100. */
    val personalReductionPercent: Double,
    val co2SavedKg: Double,
    val noxSavedGrams: Double,
    val pm25PreventedGrams: Double,
    val enabled: Boolean = false,
)

data class CommunityQuest(
    val title: String,
    val goalKgCo2: Double,
    /** Simulated neighbours' contribution this week. */
    val neighborhoodKgCo2: Double,
    /** What this household has logged this week. */
    val myLoggedKgCo2: Double,
) {
    val totalKgCo2: Double get() = neighborhoodKgCo2 + myLoggedKgCo2
    val progress: Float get() = (totalKgCo2 / goalKgCo2).coerceIn(0.0, 1.0).toFloat()
}
