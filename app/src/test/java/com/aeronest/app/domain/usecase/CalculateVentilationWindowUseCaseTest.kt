package com.aeronest.app.domain.usecase

import com.aeronest.app.domain.model.HourlyPoint
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CalculateVentilationWindowUseCaseTest {
    private val useCase = CalculateVentilationWindowUseCase()

    private fun series(vararg pm: Double, startHour: Int = 0) = pm.mapIndexed { i, v ->
        HourlyPoint(
            epochMillis = i * 3_600_000L, hourOfDay = (startHour + i) % 24,
            pm25 = v, pm10 = v * 1.5, no2 = 0.0, so2 = 0.0, co = 0.0, o3 = 0.0, usAqi = v.toInt(), euAqi = v.toInt(),
        )
    }

    @Test fun emptyInputHasNoWindows() {
        val r = useCase(emptyList())
        assertNull(r.safeRange); assertNull(r.inversionRange)
    }

    @Test fun findsPeakAndCleanestWindow() {
        val r = useCase(series(60.0, 150.0, 160.0, 140.0, 80.0, 40.0, 30.0, 32.0, 90.0, 100.0, 70.0), 2)
        assertEquals(1..3, r.inversionRange)
        assertEquals(6..7, r.safeRange)
        assertEquals(160.0, r.peakPm25, 0.001)
        assertTrue(r.dropPercent in 75..85)
        assertEquals("6 AM – 8 AM", r.safeLabel)
        assertEquals(false, r.isOpenNow)
    }

    @Test fun windowOpenNowWhenFirstHourIsCleanest() {
        val r = useCase(series(10.0, 11.0, 50.0, 120.0, 100.0))
        assertEquals(true, r.isOpenNow)
        assertNotNull(r.safeStartMillis)
    }

    @Test fun windowHonoursMaxLength() {
        val r = useCase(series(100.0, 10.0, 10.0, 10.0, 10.0, 10.0, 10.0), 2, 3)
        assertEquals(3, r.safeRange!!.count())
    }
}
