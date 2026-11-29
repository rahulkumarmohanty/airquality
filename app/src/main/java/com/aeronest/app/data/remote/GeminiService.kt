package com.aeronest.app.data.remote

import android.graphics.Bitmap
import android.util.Log
import com.aeronest.app.BuildConfig
import com.aeronest.app.domain.model.AirQualityForecast
import com.aeronest.app.domain.model.DailyBrief
import com.aeronest.app.domain.model.DailySwap
import com.aeronest.app.domain.model.HouseholdPersona
import com.aeronest.app.domain.model.PersonaCard
import com.aeronest.app.domain.model.RoomHackPin
import com.aeronest.app.domain.model.CalendarAdvice
import com.aeronest.app.domain.model.CalendarShieldItem
import com.aeronest.app.domain.model.HourlyPoint
import com.aeronest.app.domain.model.PlumeSource
import com.aeronest.app.domain.usecase.CalendarShieldPlanner
import com.aeronest.app.domain.usecase.VentilationResult
import com.google.ai.client.generativeai.GenerativeModel
import com.google.ai.client.generativeai.type.content
import com.google.ai.client.generativeai.type.generationConfig
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.json.Json
import javax.inject.Inject
import javax.inject.Singleton

data class PlumeClassification(val source: PlumeSource, val summary: String, val isAiGenerated: Boolean)

data class RoomScanResult(val roomType: String, val pins: List<RoomHackPin>, val explanation: String, val isAiGenerated: Boolean)

/**
 * Gemini wrapper. Every call enforces JSON output and falls back to [LocalHeuristics]
 * when the API key is blank, the device is offline, or the response cannot be parsed.
 */
@Singleton
class GeminiService @Inject constructor(private val shieldPlanner: CalendarShieldPlanner) {

    private val json = Json { ignoreUnknownKeys = true; isLenient = true; coerceInputValues = true }

    val isConfigured: Boolean get() = BuildConfig.GEMINI_API_KEY.isNotBlank()

    private val model: GenerativeModel? by lazy {
        if (!isConfigured) null else GenerativeModel(
            modelName = BuildConfig.GEMINI_MODEL,
            apiKey = BuildConfig.GEMINI_API_KEY,
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                temperature = 0.4f
            },
        )
    }

    private suspend inline fun <reified T> generate(crossinline block: () -> com.google.ai.client.generativeai.type.Content): T? {
        val m = model ?: return null
        return try {
            withTimeout(TIMEOUT_MS) {
                val text = m.generateContent(block()).text.orEmpty().trim()
                    .removePrefix("```json").removePrefix("```").removeSuffix("```").trim()
                json.decodeFromString<T>(text)
            }
        } catch (t: Throwable) {
            if (t is kotlinx.coroutines.CancellationException && t !is kotlinx.coroutines.TimeoutCancellationException) throw t
            Log.w(TAG, "Gemini call failed, using fallback: ${t.message}")
            null
        }
    }

    suspend fun dailyBrief(f: AirQualityForecast, v: VentilationResult, personas: List<HouseholdPersona>): DailyBrief {
        val prompt = """
            You are AeroNest, a calm clean-air assistant. Location: ${f.locationName}.
            Hourly forecast (next 24h, local hour: pm25/pm10 µg/m³, no2, usAQI):
            ${hourlyArray(f)}
            Household personas: ${personas.joinToString("; ") { "${it.name} (${it.ageGroup.label}, ${it.sensitivity.label}, commute ${it.commuteMode.label})" }.ifBlank { "none" }}
            Computed windows: inversion peak ${v.inversionLabel}; safest ventilation window ${v.safeLabel}.
            Return ONLY JSON: {"summary":string,"bestWindowLabel":string,"errandAdvice":string,
            "personaCards":[{"personaName":string,"headline":string,"advice":string,"maskRecommended":boolean}]}
            One personaCard per persona, concise and non-alarmist, with exact times.
        """.trimIndent()
        val dto = generate<BriefDto> { content { text(prompt) } }
        if (dto == null || dto.summary.isBlank()) return LocalHeuristics.brief(f, v, personas)
        return DailyBrief(
            summary = dto.summary,
            bestWindowLabel = dto.bestWindowLabel.ifBlank { v.safeLabel },
            errandAdvice = dto.errandAdvice,
            personaCards = dto.personaCards.map { PersonaCard(it.personaName, it.headline, it.advice, it.maskRecommended) },
            isAiGenerated = true,
        )
    }

    suspend fun answer(question: String, f: AirQualityForecast, v: VentilationResult, personas: List<HouseholdPersona>): String {
        val prompt = """
            You are AeroNest. Answer the user's air-quality question in at most 3 short sentences using exact times.
            Location: ${f.locationName}. Hourly forecast: ${hourlyArray(f)}
            Safe window: ${v.safeLabel}. Peak: ${v.inversionLabel}.
            Household: ${personas.joinToString("; ") { "${it.name} ${it.ageGroup.label} ${it.sensitivity.label}" }.ifBlank { "unknown" }}
            Question: $question
            Return ONLY JSON: {"answer":string}
        """.trimIndent()
        return generate<AnswerDto> { content { text(prompt) } }?.answer?.takeIf { it.isNotBlank() }
            ?: LocalHeuristics.answer(question, f, v)
    }

    suspend fun analyzeRoom(bitmap: Bitmap, outdoorPm25: Double, roomHint: String): RoomScanResult {
        val prompt = """
            You audit indoor air quality from a photo of a $roomHint. Outdoor PM2.5 is ${outdoorPm25.toInt()} µg/m³.
            Identify 3-5 concrete spots that affect indoor air (windows, gaps, vents, floors, cooking areas, plants, filters...).
            normalizedX/normalizedY are 0..1 positions of the spot in the image (origin top-left).
            Return ONLY JSON: {"roomType":string,"pins":[{"label":string,"normalizedX":number,"normalizedY":number,
            "issue":string,"hackTitle":string,"estimatedPm25ReductionPercent":integer 0-60,
            "costTier":"Free"|"Low"|"Medium","whyItWorks":string}],"directImpactExplanation":string}
            directImpactExplanation: plain-language summary of the combined health impact.
        """.trimIndent()
        val dto = generate<RoomScanDto> { content { image(bitmap); text(prompt) } }
        if (dto == null || dto.pins.isEmpty()) {
            val fb = LocalHeuristics.roomScan(roomHint, outdoorPm25)
            return RoomScanResult(fb.roomType, LocalHeuristics.toPins(fb), fb.directImpactExplanation, false)
        }
        return RoomScanResult(dto.roomType.ifBlank { roomHint }, LocalHeuristics.toPins(dto), dto.directImpactExplanation, true)
    }

    suspend fun explainSwap(swap: DailySwap, enabled: Boolean, outdoorPm25: Double): String {
        val prompt = """
            Explain in 2 short sentences, cause-and-effect, the exact health and local-air impact of this choice.
            Choice: "${swap.title}" (${swap.description}), currently ${if (enabled) "adopted" else "not adopted"}.
            Estimated: ${swap.co2SavedKg} kg CO2, ${swap.noxSavedGrams} g NOx saved; ${swap.personalReductionPercent}% lower personal PM2.5 exposure at outdoor PM2.5 ${outdoorPm25.toInt()} µg/m³.
            Return ONLY JSON: {"explainer":string}
        """.trimIndent()
        return generate<SwapExplainerDto> { content { text(prompt) } }?.explainer?.takeIf { it.isNotBlank() }
            ?: LocalHeuristics.swapExplainer(swap, enabled, outdoorPm25)
    }

    /**
     * One advice entry per event. Gemini picks a cleaner start hour; the saved dose is always recomputed
     * locally, and any missing or unusable answer is replaced by the deterministic 12-6 PM fallback.
     */
    suspend fun generateCalendarShieldAdvice(
        events: List<CalendarShieldItem>,
        hourlyPm25: List<HourlyPoint>,
        remainingBudget: Double,
        plumeMultiplier: Double = 1.0,
    ): List<CalendarAdvice> {
        if (events.isEmpty()) return emptyList()
        val prompt = """
            You are AeroNest's Calendar Shield. Move outdoor activities to cleaner air.
            Hourly PM2.5 forecast (local hour: µg/m³): ${hourlyPm25.joinToString(" | ") { "%02d:00=%.0f".format(it.hourOfDay, it.pm25) }}
            Remaining lung budget today: ${remainingBudget.toInt()} µg PM2.5.
            Events: ${events.joinToString("; ") { "id=${it.event.id} \"${it.event.title}\" at ${CalendarShieldPlanner.formatMillis(it.event.startMillis)} (${it.activity.label}, ${it.budgetImpactPercent.toInt()}% of daily budget)" }}
            For each event choose the best whole start hour (0-23), preferably 12-18, with the lowest PM2.5.
            Return ONLY JSON: {"advice":[{"eventId":integer,"recommendedNewStartHour":integer,"savedMicrograms":number,
            "rationale":string (1-2 short sentences with exact times),
            "suggestedWhatsAppMessage":string (natural, concise message asking a running buddy, carpool or family member to shift the plan)}]}
        """.trimIndent()
        val dto = generate<CalendarShieldDto> { content { text(prompt) } }
        return events.map { item ->
            val fallback = shieldPlanner.fallbackAdvice(item, hourlyPm25, plumeMultiplier)
            val ai = dto?.advice?.firstOrNull { it.eventId == item.event.id }
            if (ai == null || ai.recommendedNewStartHour !in 0..23 || ai.rationale.isBlank() || ai.suggestedWhatsAppMessage.isBlank()) return@map fallback
            val saved = shieldPlanner.savedIfMovedTo(item, ai.recommendedNewStartHour, hourlyPm25, plumeMultiplier)
            if (saved <= 0.0) fallback
            else CalendarAdvice(item.event.id, ai.recommendedNewStartHour, saved, ai.rationale, ai.suggestedWhatsAppMessage, isAiGenerated = true)
        }
    }

    /** Classifies a photographed local smoke/dust source; [tagged] is used when there is no photo or no AI. */
    suspend fun classifyPlume(bitmap: Bitmap?, tagged: PlumeSource): PlumeClassification {
        val fallback = PlumeClassification(tagged, "${tagged.label} reported nearby", false)
        if (bitmap == null) return fallback
        val prompt = """
            Classify the local air-pollution source visible in this photo.
            Return ONLY JSON: {"sourceType":"BIOMASS_SMOKE"|"CONSTRUCTION_DUST"|"DIESEL_EXHAUST"|"GARBAGE_BURNING","summary":string (max 12 words)}
        """.trimIndent()
        val dto = generate<PlumeDto> { content { image(bitmap); text(prompt) } } ?: return fallback
        val source = PlumeSource.fromName(dto.sourceType) ?: return fallback
        return PlumeClassification(source, dto.summary.ifBlank { fallback.summary }, true)
    }

    private fun hourlyArray(f: AirQualityForecast) = f.hourly.joinToString(" | ") {
        "%02d:00 pm25=%.0f pm10=%.0f no2=%.0f aqi=%d".format(it.hourOfDay, it.pm25, it.pm10, it.no2, it.usAqi)
    }

    private companion object {
        const val TAG = "GeminiService"
        const val TIMEOUT_MS = 30_000L
    }
}
