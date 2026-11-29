package com.aeronest.app.data.remote

import kotlinx.serialization.Serializable

@Serializable
data class PersonaCardDto(
    val personaName: String = "",
    val headline: String = "",
    val advice: String = "",
    val maskRecommended: Boolean = false,
)

@Serializable
data class BriefDto(
    val summary: String = "",
    val bestWindowLabel: String = "",
    val errandAdvice: String = "",
    val personaCards: List<PersonaCardDto> = emptyList(),
)

@Serializable
data class PinDto(
    val label: String = "",
    val normalizedX: Float = 0.5f,
    val normalizedY: Float = 0.5f,
    val issue: String = "",
    val hackTitle: String = "",
    val estimatedPm25ReductionPercent: Int = 0,
    val costTier: String = "Low",
    val whyItWorks: String = "",
)

@Serializable
data class RoomScanDto(
    val roomType: String = "Room",
    val pins: List<PinDto> = emptyList(),
    val directImpactExplanation: String = "",
)

@Serializable
data class AnswerDto(val answer: String = "")

@Serializable
data class SwapExplainerDto(val explainer: String = "")

@Serializable
data class CalendarAdviceDto(
    val eventId: Long = 0,
    val recommendedNewStartHour: Int = -1,
    val savedMicrograms: Double = 0.0,
    val rationale: String = "",
    val suggestedWhatsAppMessage: String = "",
)

@Serializable
data class CalendarShieldDto(val advice: List<CalendarAdviceDto> = emptyList())

@Serializable
data class PlumeDto(val sourceType: String = "", val summary: String = "")
