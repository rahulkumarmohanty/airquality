package com.aeronest.app.domain.usecase

import com.aeronest.app.domain.model.ActivityType
import com.aeronest.app.domain.model.AgeGroup
import com.aeronest.app.domain.model.CalendarEventInfo
import com.aeronest.app.domain.model.CommuteMode
import com.aeronest.app.domain.model.ExposureSegment
import com.aeronest.app.domain.model.HourlyPoint
import com.aeronest.app.domain.model.HouseholdPersona
import com.aeronest.app.domain.model.Sensitivity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId

class CalculateInhaledDoseUseCaseTest {
    private val useCase = CalculateInhaledDoseUseCase()
    private val planner = CalendarShieldPlanner(useCase)
    private val zone = ZoneId.systemDefault()
    private val midnight = LocalDate.now().atStartOfDay(zone)

    private fun hourly(pm: (Int) -> Double) = (0 until 24).map { h ->
        HourlyPoint(midnight.plusHours(h.toLong()).toInstant().toEpochMilli(), h, pm(h), 0.0, 0.0, 0.0, 0.0, 0.0, 100, 0)
    }

    private fun persona(age: AgeGroup = AgeGroup.ADULT, sens: Sensitivity = Sensitivity.NONE) =
        HouseholdPersona(1, "P", age, sens, CommuteMode.WFH)

    private fun at(hour: Int, minute: Int = 0) = midnight.plusHours(hour.toLong()).plusMinutes(minute.toLong()).toInstant().toEpochMilli()

    @Test fun doseFollowsFormula() {
        // 100 µg/m³ × 2.7 m³/hr × 0.5 h × 1.0 × 1.35
        assertEquals(182.25, useCase.dose(100.0, ActivityType.RUNNING, 0.5, CalculateInhaledDoseUseCase.PLUME_MULTIPLIER), 1e-9)
        assertEquals(100 * 0.42 * 2 * 0.55, useCase.dose(100.0, ActivityType.STILL_INDOOR, 2.0), 1e-9)
    }

    @Test fun runningOutdoorsBurnsBudgetFasterThanSittingIndoors() {
        val h = hourly { 120.0 }
        val now = at(9)
        val run = useCase(listOf(ExposureSegment(at(8), null, ActivityType.RUNNING, 0.0)), emptyList(), now, h)
        val still = useCase(listOf(ExposureSegment(at(8), null, ActivityType.STILL_INDOOR, 0.0)), emptyList(), now, h)
        assertTrue(run.consumedMicrograms > still.consumedMicrograms * 8)
        assertTrue(run.remainingPercent < still.remainingPercent)
        assertEquals(ActivityType.RUNNING, run.currentActivityType)
        assertEquals(120.0 * 2.7, run.burnRatePerHour, 1e-9)
    }

    @Test fun closedAndOpenSegmentsAreSummedAndCigarettesDerived() {
        val h = hourly { 50.0 }
        val s = useCase(
            listOf(ExposureSegment(at(6), at(7), ActivityType.WALKING, 40.0), ExposureSegment(at(7), null, ActivityType.WALKING, 0.0)),
            emptyList(), at(8), h,
        )
        assertEquals(40.0 + 50 * 1.08, s.consumedMicrograms, 1e-6)
        assertEquals(s.consumedMicrograms / 22.0, s.cigaretteEquivalent, 1e-9)
    }

    @Test fun remainingPercentStaysWithinBounds() {
        val s = useCase(listOf(ExposureSegment(at(0), at(1), ActivityType.RUNNING, 9999.0)), emptyList(), at(2), hourly { 10.0 })
        assertEquals(0.0, s.remainingPercent, 1e-9)
        assertEquals(100.0, useCase(emptyList(), emptyList(), at(2), hourly { 10.0 }).remainingPercent, 1e-9)
    }

    @Test fun sensitivePersonasGetStricterDailyCap() {
        assertEquals(180.0, useCase.dailyLimit(listOf(persona())), 1e-9)
        assertEquals(180.0, useCase.dailyLimit(emptyList()), 1e-9)
        assertEquals(120.0, useCase.dailyLimit(listOf(persona(age = AgeGroup.CHILD))), 1e-9)
        assertEquals(120.0, useCase.dailyLimit(listOf(persona(age = AgeGroup.SENIOR))), 1e-9)
        assertEquals(120.0, useCase.dailyLimit(listOf(persona(), persona(sens = Sensitivity.ASTHMA))), 1e-9)
    }

    @Test fun calendarShieldFallbackPicksLowestAfternoonSlot() {
        // Morning is dirty, 12–18h has its minimum at 15:00, and the cleanest hour overall (3 AM) is out of range.
        val h = hourly { hr -> when (hr) { 3 -> 5.0; 15 -> 20.0; in 12..17 -> 45.0; in 6..10 -> 140.0; else -> 60.0 } }
        assertEquals(15, planner.bestAfternoonHour(h))

        val event = CalendarEventInfo(1, "Morning Run", null, at(7, 30), at(8, 30))
        val item = planner.project(listOf(event), h, 180.0).single()
        assertTrue(item.flagged)
        val advice = planner.fallbackAdvice(item, h)
        assertEquals(15, advice.recommendedNewStartHour)
        assertTrue(advice.savedMicrograms > 0)
        assertTrue(advice.suggestedWhatsAppMessage.contains("Morning Run"))
        assertFalse(advice.isAiGenerated)
    }

    @Test fun calendarShieldFlagsOnlyEventsAboveQuarterOfBudget() {
        val h = hourly { 30.0 }
        val run = CalendarEventInfo(1, "Morning Run", null, at(7), at(8))
        val walk = CalendarEventInfo(2, "Short walk", null, at(9), at(9, 20))
        val items = planner.project(listOf(run, walk), h, 180.0)
        assertEquals(30 * 2.7 / 180 * 100, items[0].budgetImpactPercent, 1e-6)
        assertTrue(items[0].flagged)
        assertFalse(items[1].flagged)
    }

    @Test fun outdoorEventFilterUsesKeywordsAndLocation() {
        assertTrue(planner.isLikelyOutdoor("Evening Jog", null))
        assertTrue(planner.isLikelyOutdoor("Team sync", "Central Park"))
        assertFalse(planner.isLikelyOutdoor("Budget review", ""))
    }
}
