package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

@Dao
interface HistoricalEventRecordDao {
    @Query("SELECT * FROM historical_event_records ORDER BY latest_observed_at_ms DESC LIMIT :limit")
    fun observeRecent(limit: Int = 200): Flow<List<HistoricalEventRecordEntity>>

    @Query("SELECT * FROM historical_event_records WHERE category_id = :categoryId ORDER BY latest_observed_at_ms DESC")
    fun observeByCategory(categoryId: String): Flow<List<HistoricalEventRecordEntity>>

    @Query("SELECT * FROM historical_event_records WHERE platform_id = :platformId ORDER BY latest_observed_at_ms DESC")
    fun observeByPlatform(platformId: String): Flow<List<HistoricalEventRecordEntity>>

    @Query("SELECT * FROM historical_event_records WHERE historical_event_id = :eventId LIMIT 1")
    suspend fun getById(eventId: String): HistoricalEventRecordEntity?

    @Query("SELECT * FROM historical_event_records WHERE normalized_event_id = :normalizedId LIMIT 1")
    suspend fun getByNormalizedId(normalizedId: String): HistoricalEventRecordEntity?

    @Query("SELECT * FROM historical_event_records")
    suspend fun getAll(): List<HistoricalEventRecordEntity>

    @Query("SELECT COUNT(*) FROM historical_event_records")
    fun observeTotalCount(): Flow<Int>

    @Query("SELECT COUNT(*) FROM historical_event_records")
    suspend fun getTotalCount(): Int

    @Query("SELECT COUNT(*) FROM historical_event_records WHERE platform_id = :platformId")
    suspend fun getCountByPlatform(platformId: String): Int

    @Query("SELECT COUNT(*) FROM historical_event_records WHERE category_id = :categoryId")
    suspend fun getCountByCategory(categoryId: String): Int

    @Query("SELECT * FROM historical_event_records ORDER BY latest_observed_at_ms DESC LIMIT :limit OFFSET :offset")
    suspend fun getPage(limit: Int, offset: Int): List<HistoricalEventRecordEntity>

    @Query(
        """
        SELECT * FROM historical_event_records
        WHERE (:platformId IS NULL OR platform_id = :platformId)
          AND (:categoryId IS NULL OR category_id = :categoryId)
          AND (:startMs IS NULL OR latest_observed_at_ms >= :startMs)
          AND (:endMs IS NULL OR latest_observed_at_ms <= :endMs)
        ORDER BY latest_observed_at_ms DESC
        LIMIT :limit OFFSET :offset
        """
    )
    suspend fun queryFilteredPage(
        platformId: String?,
        categoryId: String?,
        startMs: Long?,
        endMs: Long?,
        limit: Int = 500,
        offset: Int = 0
    ): List<HistoricalEventRecordEntity>

    @Upsert
    suspend fun upsert(record: HistoricalEventRecordEntity)
}

data class EventObservationStat(
    @androidx.room.ColumnInfo(name = "historical_event_id") val historicalEventId: String,
    @androidx.room.ColumnInfo(name = "obs_count") val obsCount: Int
)

@Dao
interface HistoricalObservationDao {
    @Query("SELECT * FROM historical_observations WHERE historical_event_id = :historicalEventId ORDER BY observation_sequence ASC, observed_at_ms ASC")
    fun observeForEvent(historicalEventId: String): Flow<List<HistoricalObservationEntity>>

    @Query("SELECT * FROM historical_observations WHERE historical_event_id = :historicalEventId ORDER BY observation_sequence ASC, observed_at_ms ASC")
    suspend fun getForEvent(historicalEventId: String): List<HistoricalObservationEntity>

    @Query("SELECT historical_event_id, COUNT(*) AS obs_count FROM historical_observations GROUP BY historical_event_id")
    suspend fun getObservationCountsGrouped(): List<EventObservationStat>

    @Query("SELECT * FROM historical_observations ORDER BY historical_event_id ASC, observation_sequence ASC, recorded_at_ms ASC")
    suspend fun getAllChronological(): List<HistoricalObservationEntity>

    @Query("SELECT * FROM historical_observations ORDER BY observed_at_ms DESC LIMIT :limit")
    fun observeRecent(limit: Int = 200): Flow<List<HistoricalObservationEntity>>

    @Query("SELECT COUNT(*) FROM historical_observations")
    fun observeTotalCount(): Flow<Int>

    @Query("SELECT COUNT(*) FROM historical_observations")
    suspend fun getTotalCount(): Int

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(observation: HistoricalObservationEntity)
}

@Dao
interface HistoricalCorrectionRecordDao {
    @Query("SELECT * FROM historical_corrections WHERE historical_event_id = :historicalEventId ORDER BY corrected_at_ms DESC")
    fun observeForEvent(historicalEventId: String): Flow<List<HistoricalCorrectionRecordEntity>>

    @Query("SELECT * FROM historical_corrections ORDER BY corrected_at_ms DESC LIMIT :limit")
    fun observeRecent(limit: Int = 100): Flow<List<HistoricalCorrectionRecordEntity>>

    @Query("SELECT COUNT(*) FROM historical_corrections")
    suspend fun count(): Int

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(correction: HistoricalCorrectionRecordEntity)
}

@Dao
interface HistoricalSourceReferenceDao {
    @Query("SELECT * FROM historical_source_references WHERE historical_event_id = :historicalEventId")
    suspend fun getForEvent(historicalEventId: String): List<HistoricalSourceReferenceEntity>

    @Upsert
    suspend fun upsert(ref: HistoricalSourceReferenceEntity)
}

@Dao
interface HistoricalIntegrityReportDao {
    @Query("SELECT * FROM historical_integrity_reports ORDER BY generated_at_ms DESC LIMIT :limit")
    fun observeRecent(limit: Int = 50): Flow<List<HistoricalIntegrityReportEntity>>

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(report: HistoricalIntegrityReportEntity)
}

@Dao
interface HistoricalExportJobDao {
    @Query("SELECT * FROM historical_export_jobs ORDER BY created_at_ms DESC LIMIT :limit")
    fun observeRecent(limit: Int = 50): Flow<List<HistoricalExportJobEntity>>

    @Upsert
    suspend fun upsert(job: HistoricalExportJobEntity)
}
