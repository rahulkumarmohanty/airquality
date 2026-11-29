package com.aeronest.app.domain.model

enum class AgeGroup(val label: String) { CHILD("Child"), ADULT("Adult"), SENIOR("Senior") }

enum class Sensitivity(val label: String) {
    NONE("None"),
    ASTHMA("Asthma/Respiratory"),
    HEART("Heart Condition"),
    OUTDOOR_COMMUTER("Outdoor Commuter"),
}

enum class CommuteMode(val label: String) {
    CAR("Car"),
    TWO_WHEELER("Two-Wheeler"),
    METRO_BUS("Metro/Bus"),
    WALK_CYCLE("Walk/Cycle"),
    WFH("WFH"),
}

data class HouseholdPersona(
    val id: Long = 0,
    val name: String,
    val ageGroup: AgeGroup,
    val sensitivity: Sensitivity,
    val commuteMode: CommuteMode,
)

data class PersonaCard(
    val personaName: String,
    val headline: String,
    val advice: String,
    val maskRecommended: Boolean = false,
)

data class DailyBrief(
    val summary: String,
    val bestWindowLabel: String,
    val errandAdvice: String,
    val personaCards: List<PersonaCard>,
    val isAiGenerated: Boolean,
)
