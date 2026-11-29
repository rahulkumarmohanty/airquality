package com.aeronest.app.data.repository

import android.Manifest
import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.content.pm.PackageManager
import android.provider.CalendarContract
import androidx.core.content.ContextCompat
import com.aeronest.app.data.remote.GeminiService
import com.aeronest.app.domain.model.CalendarEventInfo
import com.aeronest.app.domain.model.CalendarShieldItem
import com.aeronest.app.domain.model.HourlyPoint
import com.aeronest.app.domain.usecase.CalendarShieldPlanner
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class CalendarShieldRepository @Inject constructor(
    @ApplicationContext private val context: Context,
    private val planner: CalendarShieldPlanner,
    private val gemini: GeminiService,
) {
    private val _demoEvents = MutableStateFlow<List<CalendarEventInfo>>(emptyList())
    val demoEvents: StateFlow<List<CalendarEventInfo>> = _demoEvents

    fun hasReadPermission() = granted(Manifest.permission.READ_CALENDAR)
    fun hasWritePermission() = granted(Manifest.permission.WRITE_CALENDAR)

    /** Upcoming likely-outdoor events for the rest of today: device calendar plus any demo events. */
    suspend fun upcomingOutdoorEvents(nowMillis: Long = System.currentTimeMillis()): List<CalendarEventInfo> {
        val zone = ZoneId.systemDefault()
        val endOfDay = LocalDate.now().plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()
        val real = if (hasReadPermission()) queryInstances(nowMillis, endOfDay) else emptyList()
        return (real + _demoEvents.value.filter { it.endMillis > nowMillis })
            .filter { planner.isLikelyOutdoor(it.title, it.location) }
    }

    /** Projects each event onto the hourly forecast and attaches AI (or offline) rescheduling advice. */
    suspend fun buildShield(
        hourly: List<HourlyPoint>,
        dailyLimit: Double,
        remainingBudget: Double,
        plumeMultiplier: Double,
    ): List<CalendarShieldItem> {
        val projected = planner.project(upcomingOutdoorEvents(), hourly, dailyLimit, plumeMultiplier)
        if (projected.isEmpty()) return emptyList()
        val advice = gemini.generateCalendarShieldAdvice(projected, hourly, remainingBudget, plumeMultiplier).associateBy { it.eventId }
        return projected.map { it.copy(advice = advice[it.event.id]) }
    }

    /** Adds a demo 7:30 AM run (next occurrence) so Calendar Shield can be tried without a calendar account. */
    fun addSampleRun(nowMillis: Long = System.currentTimeMillis()) {
        val zone = ZoneId.systemDefault()
        var start = LocalDate.now().atTime(LocalTime.of(7, 30)).atZone(zone)
        if (start.toInstant().toEpochMilli() <= nowMillis) start = start.plusDays(1)
        val startMillis = start.toInstant().toEpochMilli()
        val id = -(_demoEvents.value.size + 1).toLong()
        _demoEvents.update { it + CalendarEventInfo(id, "Morning Run", "Neighbourhood park", startMillis, startMillis + 3_600_000L, isDemo = true) }
    }

    fun clearDemoEvents() { _demoEvents.value = emptyList() }

    /** Updates the event in the Android calendar (or the in-memory demo list). Returns false on failure. */
    suspend fun rescheduleEvent(eventId: Long, newStartMillis: Long, newEndMillis: Long): Boolean {
        if (eventId < 0) {
            _demoEvents.update { list -> list.map { if (it.id == eventId) it.copy(startMillis = newStartMillis, endMillis = newEndMillis) else it } }
            return true
        }
        return withContext(Dispatchers.IO) {
            try {
                val values = ContentValues().apply {
                    put(CalendarContract.Events.DTSTART, newStartMillis)
                    put(CalendarContract.Events.DTEND, newEndMillis)
                }
                context.contentResolver.update(ContentUris.withAppendedId(CalendarContract.Events.CONTENT_URI, eventId), values, null, null) > 0
            } catch (_: SecurityException) {
                false
            } catch (_: IllegalArgumentException) {
                false
            }
        }
    }

    private suspend fun queryInstances(begin: Long, end: Long): List<CalendarEventInfo> = withContext(Dispatchers.IO) {
        val uri = CalendarContract.Instances.CONTENT_URI.buildUpon().also {
            ContentUris.appendId(it, begin)
            ContentUris.appendId(it, end)
        }.build()
        val projection = arrayOf(
            CalendarContract.Instances.EVENT_ID, CalendarContract.Instances.TITLE, CalendarContract.Instances.EVENT_LOCATION,
            CalendarContract.Instances.BEGIN, CalendarContract.Instances.END, CalendarContract.Instances.ALL_DAY,
        )
        val out = mutableListOf<CalendarEventInfo>()
        try {
            context.contentResolver.query(uri, projection, null, null, "${CalendarContract.Instances.BEGIN} ASC")?.use { c ->
                while (c.moveToNext()) {
                    if (c.getInt(5) == 1) continue
                    out += CalendarEventInfo(c.getLong(0), c.getString(1).orEmpty().ifBlank { "Event" }, c.getString(2), c.getLong(3), c.getLong(4))
                }
            }
        } catch (_: SecurityException) {
            // permission revoked while running
        }
        out
    }

    private fun granted(p: String) = ContextCompat.checkSelfPermission(context, p) == PackageManager.PERMISSION_GRANTED
}
