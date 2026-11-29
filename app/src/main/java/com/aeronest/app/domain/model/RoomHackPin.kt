package com.aeronest.app.domain.model

import kotlinx.serialization.Serializable

@Serializable
enum class CostTier { FREE, LOW, MEDIUM;

    val label: String get() = name.lowercase().replaceFirstChar { it.uppercase() }

    companion object {
        fun parse(raw: String?): CostTier = when (raw?.trim()?.lowercase()) {
            "free" -> FREE
            "medium" -> MEDIUM
            else -> LOW
        }
    }
}

@Serializable
data class RoomHackPin(
    val label: String,
    val normalizedX: Float,
    val normalizedY: Float,
    val issue: String,
    val hackTitle: String,
    val estimatedPm25ReductionPercent: Int,
    val costTier: CostTier,
    val whyItWorks: String,
    val applied: Boolean = false,
)

data class RoomAudit(
    val id: Long = 0,
    val roomType: String,
    val imagePath: String,
    val outdoorPm25: Double,
    val pins: List<RoomHackPin>,
    val directImpactExplanation: String,
    val createdAtMillis: Long,
)
