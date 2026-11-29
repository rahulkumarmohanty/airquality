package com.aeronest.app.data.remote

import com.aeronest.app.domain.model.AgeGroup
import com.aeronest.app.domain.model.AirQualityForecast
import com.aeronest.app.domain.model.CommuteMode
import com.aeronest.app.domain.model.CostTier
import com.aeronest.app.domain.model.DailyBrief
import com.aeronest.app.domain.model.DailySwap
import com.aeronest.app.domain.model.HouseholdPersona
import com.aeronest.app.domain.model.PersonaCard
import com.aeronest.app.domain.model.RiskLevel
import com.aeronest.app.domain.model.RoomHackPin
import com.aeronest.app.domain.model.Sensitivity
import com.aeronest.app.domain.usecase.VentilationResult
import kotlin.math.roundToInt

/** Deterministic, offline answers used when Gemini is unavailable. */
object LocalHeuristics {

    fun brief(f: AirQualityForecast, v: VentilationResult, personas: List<HouseholdPersona>): DailyBrief {
        val risk = f.current.risk
        val cards = personas.map { personaCard(it, f, v) }
        val summary = when (risk) {
            RiskLevel.SAFE -> "Air in ${f.locationName} is clean right now (AQI ${f.current.usAqi}). Enjoy outdoor time."
            RiskLevel.MODERATE -> "Air is moderate (AQI ${f.current.usAqi}, PM2.5 ${f.current.pm25.roundToInt()} µg/m³). " +
                "Sensitive family members should limit long outdoor exposure."
            RiskLevel.SEVERE -> "A smog inversion is trapping pollution (AQI ${f.current.usAqi}). " +
                "Stay indoors where possible and keep windows shut until the air clears."
        }
        return DailyBrief(
            summary = summary,
            bestWindowLabel = v.safeLabel,
            errandAdvice = "Best time to open windows and run errands: ${v.safeLabel} " +
                "(PM2.5 about ${v.dropPercent}% below the ${v.inversionLabel} peak).",
            personaCards = cards,
            isAiGenerated = false,
        )
    }

    private fun personaCard(p: HouseholdPersona, f: AirQualityForecast, v: VentilationResult): PersonaCard {
        val pm = f.current.pm25
        val bad = f.current.risk != RiskLevel.SAFE
        val (headline, advice, mask) = when {
            p.ageGroup == AgeGroup.CHILD ->
                if (bad) Triple("Keep recess indoors", "Swap outdoor play for indoor games until ${v.safeLabel}.", false)
                else Triple("Outdoor play is fine", "Air is clean — a great time for the playground.", false)
            p.ageGroup == AgeGroup.SENIOR ->
                if (pm > 35) Triple("N95 recommended", "Wear a fitted N95 for any outdoor trip; walk during ${v.safeLabel}.", true)
                else Triple("Gentle walk is OK", "Short walks are comfortable; prefer ${v.safeLabel}.", false)
            p.sensitivity == Sensitivity.ASTHMA ->
                Triple("Protect your airways", "Keep your reliever inhaler handy and limit exertion outside${if (bad) " until ${v.safeLabel}" else ""}.", pm > 35)
            p.sensitivity == Sensitivity.HEART ->
                Triple("Go easy on exertion", "Avoid strenuous outdoor activity during ${v.inversionLabel}.", pm > 35)
            p.sensitivity == Sensitivity.OUTDOOR_COMMUTER || p.commuteMode in setOf(CommuteMode.TWO_WHEELER, CommuteMode.WALK_CYCLE) ->
                Triple("Avoid arterial roads ${v.inversionLabel}", "Shift your ride outside the peak window or take side streets with an N95.", pm > 35)
            p.commuteMode == CommuteMode.WFH ->
                Triple("Ventilate smartly", "Open windows only during ${v.safeLabel}; run a purifier otherwise.", false)
            else -> Triple("Plan around the peak", "Run errands in ${v.safeLabel} and avoid ${v.inversionLabel}.", pm > 55)
        }
        return PersonaCard(p.name, headline, advice, mask)
    }

    fun answer(question: String, f: AirQualityForecast, v: VentilationResult): String {
        val q = question.lowercase()
        val aqi = f.current.usAqi
        val base = "Right now AQI is $aqi (PM2.5 ${f.current.pm25.roundToInt()} µg/m³)."
        return when {
            listOf("jog", "run", "exercise", "workout", "cycle", "walk").any { it in q } ->
                "$base For exercise, the cleanest slot is ${v.safeLabel}. Avoid ${v.inversionLabel}, when pollution peaks."
            listOf("window", "ventilat", "open").any { it in q } ->
                "$base Open windows for about 20 minutes during ${v.safeLabel}, and keep them shut during ${v.inversionLabel}."
            listOf("mask", "n95").any { it in q } ->
                if (f.current.pm25 > 35) "$base Yes, a fitted N95 is advisable outdoors today."
                else "$base A mask isn't essential right now, but sensitive people may prefer one."
            else -> "$base Best window for outdoor errands: ${v.safeLabel}. Peak pollution: ${v.inversionLabel}."
        }
    }

    fun swapExplainer(s: DailySwap, enabled: Boolean, outdoorPm25: Double): String {
        val avoided = outdoorPm25 * s.personalReductionPercent / 100
        return if (enabled)
            "${s.title}: cuts about ${s.co2SavedKg} kg CO₂ and ${s.noxSavedGrams.roundToInt()} g NOx at the source, " +
                "lowering your own PM2.5 exposure by roughly ${"%.1f".format(avoided)} µg/m³ — fewer irritated airways and less local smog."
        else "${s.title} is switched off, so ${s.co2SavedKg} kg CO₂ and ${s.noxSavedGrams.roundToInt()} g NOx stay in the neighbourhood air."
    }

    fun roomScan(roomHint: String, pm25: Double): com.aeronest.app.data.remote.RoomScanDto {
        val pins = listOf(
            PinDto("Window", 0.22f, 0.30f, "Gaps let outdoor smog in", "Seal gaps with weather-strip", 18, "Low",
                "Door/window seals block infiltration of outdoor fine particles."),
            PinDto("Floor", 0.50f, 0.85f, "Dust re-suspends when dry-swept", "Wet-mop instead of sweeping", 12, "Free",
                "Damp mopping traps settled PM instead of lofting it back into the air."),
            PinDto("Corner", 0.80f, 0.70f, "No air filtration", "Run a HEPA purifier here", 45, "Medium",
                "HEPA filters capture 99.97% of particles, cutting indoor PM2.5 within minutes."),
            PinDto("Ceiling vent", 0.60f, 0.12f, "Passive vent draws in dirty air", "Cover vent with a filter mesh", 10, "Low",
                "A filter layer catches coarse and fine particles before they enter."),
        )
        return RoomScanDto(
            roomType = roomHint,
            pins = pins,
            directImpactExplanation = "With outdoor PM2.5 at ${pm25.roundToInt()} µg/m³, sealing leaks and filtering the air " +
                "can lower indoor PM2.5 substantially — so you breathe fewer particles through the night.",
        )
    }

    fun toPins(dto: RoomScanDto): List<RoomHackPin> = dto.pins.map {
        RoomHackPin(
            label = it.label, normalizedX = it.normalizedX.coerceIn(0f, 1f), normalizedY = it.normalizedY.coerceIn(0f, 1f),
            issue = it.issue, hackTitle = it.hackTitle,
            estimatedPm25ReductionPercent = it.estimatedPm25ReductionPercent.coerceIn(0, 95),
            costTier = CostTier.parse(it.costTier), whyItWorks = it.whyItWorks,
        )
    }
}
