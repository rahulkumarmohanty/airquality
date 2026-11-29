package com.aeronest.app.domain.model

/** Activity classes tracked for inhaled-dose estimation, with typical adult breathing rates. */
enum class ActivityType(val label: String, val ventilationM3PerHr: Double, val indoorAttenuation: Double) {
    STILL_INDOOR("Still", 0.42, 0.55),
    IN_VEHICLE("Commuting", 0.54, 0.75),
    WALKING("Walking", 1.08, 1.0),
    ON_BICYCLE("Cycling", 2.10, 1.0),
    RUNNING("Running", 2.70, 1.0);

    companion object {
        fun fromName(name: String): ActivityType = entries.firstOrNull { it.name == name } ?: STILL_INDOOR
    }
}

enum class PlumeSource(val label: String) {
    BIOMASS_SMOKE("Biomass smoke"),
    CONSTRUCTION_DUST("Construction dust"),
    DIESEL_EXHAUST("Diesel exhaust"),
    GARBAGE_BURNING("Garbage burning");

    companion object {
        fun fromName(name: String): PlumeSource? = entries.firstOrNull { it.name.equals(name.trim(), ignoreCase = true) }
    }
}

/** One stretch of time spent in a single activity. [endMillis] is null while the segment is still open. */
data class ExposureSegment(
    val startMillis: Long,
    val endMillis: Long?,
    val activity: ActivityType,
    val doseMicrograms: Double,
)

data class BreathBudgetState(
    val consumedMicrograms: Double,
    val dailyLimitMicrograms: Double,
    /** 0..100 */
    val remainingPercent: Double,
    val cigaretteEquivalent: Double,
    val currentActivityType: ActivityType,
    val burnRatePerHour: Double,
)

data class MicroPlume(
    val id: Long,
    val latitude: Double,
    val longitude: Double,
    val source: PlumeSource,
    val severityMultiplier: Double,
    val reportedAtMillis: Long,
    val expiresAtMillis: Long,
    val summary: String,
)

data class CalendarEventInfo(
    val id: Long,
    val title: String,
    val location: String?,
    val startMillis: Long,
    val endMillis: Long,
    val isDemo: Boolean = false,
)

data class CalendarAdvice(
    val eventId: Long,
    val recommendedNewStartHour: Int,
    val savedMicrograms: Double,
    val rationale: String,
    val suggestedWhatsAppMessage: String,
    val isAiGenerated: Boolean,
)

data class CalendarShieldItem(
    val event: CalendarEventInfo,
    val activity: ActivityType,
    val projectedDoseMicrograms: Double,
    val budgetImpactPercent: Double,
    val flagged: Boolean,
    val advice: CalendarAdvice?,
)
