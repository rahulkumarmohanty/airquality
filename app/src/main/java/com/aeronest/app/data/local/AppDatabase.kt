package com.aeronest.app.data.local

import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.RoomDatabase
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "personas")
data class PersonaEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val ageGroup: String,
    val sensitivity: String,
    val commuteMode: String,
)

@Entity(tableName = "room_audits")
data class RoomAuditEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val roomType: String,
    val imagePath: String,
    val outdoorPm25: Double,
    val pinsJson: String,
    val explanation: String,
    val createdAt: Long,
)

/** Single-row cache (id = 0) of the last forecast for offline use and background workers. */
@Entity(tableName = "forecast_cache")
data class ForecastCacheEntity(
    @PrimaryKey val id: Int = 0,
    val json: String,
    val savedAt: Long,
)

@Entity(tableName = "swap_logs")
data class SwapLogEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val swapId: String,
    val co2Kg: Double,
    val loggedAt: Long,
)

@Entity(tableName = "exposure_logs")
data class ExposureLogEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val dateEpochDay: Long,
    val startTimeMillis: Long,
    /** Null while the segment is still open. */
    val endTimeMillis: Long? = null,
    val activityType: String,
    val ambientPm25: Double,
    val estimatedDoseMicrograms: Double = 0.0,
    val ventilationRateM3PerHr: Double,
    val indoorAttenuationFactor: Double,
)

@Entity(tableName = "micro_plumes")
data class MicroPlumeEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val latitude: Double,
    val longitude: Double,
    val sourceType: String,
    val severityMultiplier: Double,
    val reportedAtMillis: Long,
    val expiresAtMillis: Long,
    val summary: String,
)

@Dao
interface PersonaDao {
    @Query("SELECT * FROM personas ORDER BY id") fun observeAll(): Flow<List<PersonaEntity>>
    @Query("SELECT * FROM personas ORDER BY id") suspend fun getAll(): List<PersonaEntity>
    @Insert suspend fun insert(p: PersonaEntity): Long
    @Query("DELETE FROM personas WHERE id = :id") suspend fun delete(id: Long)
}

@Dao
interface RoomAuditDao {
    @Query("SELECT * FROM room_audits ORDER BY createdAt DESC") fun observeAll(): Flow<List<RoomAuditEntity>>
    @Insert suspend fun insert(a: RoomAuditEntity): Long
    @Query("UPDATE room_audits SET pinsJson = :pinsJson WHERE id = :id") suspend fun updatePins(id: Long, pinsJson: String)
    @Query("DELETE FROM room_audits WHERE id = :id") suspend fun delete(id: Long)
}

@Dao
interface ForecastCacheDao {
    @Query("SELECT * FROM forecast_cache WHERE id = 0") suspend fun get(): ForecastCacheEntity?
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun put(e: ForecastCacheEntity)
}

@Dao
interface SwapLogDao {
    @Insert suspend fun insert(l: SwapLogEntity)
    @Query("DELETE FROM swap_logs WHERE id = (SELECT MAX(id) FROM swap_logs WHERE swapId = :swapId)")
    suspend fun deleteLatest(swapId: String)
    @Query("SELECT COALESCE(SUM(co2Kg), 0.0) FROM swap_logs WHERE loggedAt >= :since")
    fun observeCo2Since(since: Long): Flow<Double>
}

@Dao
interface ExposureLogDao {
    @Insert suspend fun insert(e: ExposureLogEntity): Long
    @Query("SELECT * FROM exposure_logs WHERE endTimeMillis IS NULL ORDER BY startTimeMillis DESC LIMIT 1")
    suspend fun openSegment(): ExposureLogEntity?
    @Query("UPDATE exposure_logs SET endTimeMillis = :end, estimatedDoseMicrograms = :dose WHERE id = :id")
    suspend fun close(id: Long, end: Long, dose: Double)
    @Query("SELECT * FROM exposure_logs WHERE dateEpochDay = :day ORDER BY startTimeMillis")
    fun observeDay(day: Long): Flow<List<ExposureLogEntity>>
    @Query("DELETE FROM exposure_logs WHERE dateEpochDay < :day") suspend fun deleteBefore(day: Long)
}

@Dao
interface MicroPlumeDao {
    @Insert suspend fun insert(p: MicroPlumeEntity): Long
    @Query("SELECT * FROM micro_plumes WHERE expiresAtMillis > :now ORDER BY reportedAtMillis DESC")
    suspend fun active(now: Long): List<MicroPlumeEntity>
    @Query("SELECT * FROM micro_plumes ORDER BY reportedAtMillis DESC LIMIT 20")
    fun observeRecent(): Flow<List<MicroPlumeEntity>>
    @Query("DELETE FROM micro_plumes WHERE expiresAtMillis <= :now") suspend fun deleteExpired(now: Long)
}

val MIGRATION_1_2 = object : androidx.room.migration.Migration(1, 2) {
    override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `exposure_logs` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                "`dateEpochDay` INTEGER NOT NULL, `startTimeMillis` INTEGER NOT NULL, `endTimeMillis` INTEGER, " +
                "`activityType` TEXT NOT NULL, `ambientPm25` REAL NOT NULL, `estimatedDoseMicrograms` REAL NOT NULL, " +
                "`ventilationRateM3PerHr` REAL NOT NULL, `indoorAttenuationFactor` REAL NOT NULL)",
        )
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `micro_plumes` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                "`latitude` REAL NOT NULL, `longitude` REAL NOT NULL, `sourceType` TEXT NOT NULL, " +
                "`severityMultiplier` REAL NOT NULL, `reportedAtMillis` INTEGER NOT NULL, " +
                "`expiresAtMillis` INTEGER NOT NULL, `summary` TEXT NOT NULL)",
        )
    }
}

@Database(
    entities = [PersonaEntity::class, RoomAuditEntity::class, ForecastCacheEntity::class, SwapLogEntity::class,
        ExposureLogEntity::class, MicroPlumeEntity::class],
    version = 2,
    exportSchema = false,
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun personaDao(): PersonaDao
    abstract fun roomAuditDao(): RoomAuditDao
    abstract fun forecastCacheDao(): ForecastCacheDao
    abstract fun swapLogDao(): SwapLogDao
    abstract fun exposureLogDao(): ExposureLogDao
    abstract fun microPlumeDao(): MicroPlumeDao
}
