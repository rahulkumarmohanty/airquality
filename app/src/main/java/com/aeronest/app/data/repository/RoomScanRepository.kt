package com.aeronest.app.data.repository

import android.content.Context
import android.graphics.Bitmap
import com.aeronest.app.data.local.AppDatabase
import com.aeronest.app.data.local.RoomAuditEntity
import com.aeronest.app.data.remote.GeminiService
import com.aeronest.app.domain.model.RoomAudit
import com.aeronest.app.domain.model.RoomHackPin
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class RoomScanRepository @Inject constructor(
    @ApplicationContext private val context: Context,
    private val db: AppDatabase,
    private val gemini: GeminiService,
) {
    private val json = Json { ignoreUnknownKeys = true }

    /** Analyses a captured bitmap, persists the audit (image + pins) and returns it. */
    suspend fun analyzeAndSave(bitmap: Bitmap, outdoorPm25: Double, roomHint: String): RoomAudit =
        withContext(Dispatchers.IO) {
            val scaled = bitmap.downscale(MAX_EDGE)
            val result = gemini.analyzeRoom(scaled, outdoorPm25, roomHint)
            val dir = File(context.filesDir, "scans").apply { mkdirs() }
            val file = File(dir, "scan_${System.currentTimeMillis()}.jpg")
            file.outputStream().use { scaled.compress(Bitmap.CompressFormat.JPEG, 85, it) }
            val now = System.currentTimeMillis()
            val id = db.roomAuditDao().insert(
                RoomAuditEntity(
                    roomType = result.roomType, imagePath = file.absolutePath, outdoorPm25 = outdoorPm25,
                    pinsJson = json.encodeToString(result.pins), explanation = result.explanation, createdAt = now,
                ),
            )
            RoomAudit(id, result.roomType, file.absolutePath, outdoorPm25, result.pins, result.explanation, now)
        }

    fun observeAudits(): Flow<List<RoomAudit>> = db.roomAuditDao().observeAll().map { rows -> rows.mapNotNull { it.toDomain() } }

    suspend fun savePins(auditId: Long, pins: List<RoomHackPin>) =
        db.roomAuditDao().updatePins(auditId, json.encodeToString(pins))

    suspend fun delete(audit: RoomAudit) = withContext(Dispatchers.IO) {
        db.roomAuditDao().delete(audit.id)
        File(audit.imagePath).delete()
    }

    private fun RoomAuditEntity.toDomain(): RoomAudit? = runCatching {
        RoomAudit(id, roomType, imagePath, outdoorPm25, json.decodeFromString<List<RoomHackPin>>(pinsJson), explanation, createdAt)
    }.getOrNull()

    private fun Bitmap.downscale(maxEdge: Int): Bitmap {
        val m = maxOf(width, height)
        if (m <= maxEdge) return this
        val s = maxEdge.toFloat() / m
        return Bitmap.createScaledBitmap(this, (width * s).toInt(), (height * s).toInt(), true)
    }

    private companion object { const val MAX_EDGE = 1024 }
}
