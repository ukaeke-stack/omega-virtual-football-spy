package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

@Dao
interface PlatformDao {
    @Query("SELECT * FROM platforms ORDER BY name ASC")
    fun observeAll(): Flow<List<PlatformEntity>>

    @Query("SELECT * FROM platforms ORDER BY name ASC")
    suspend fun getAll(): List<PlatformEntity>

    @Query("SELECT * FROM platforms WHERE platform_id = :platformId LIMIT 1")
    suspend fun getById(platformId: String): PlatformEntity?

    @Upsert
    suspend fun upsert(platform: PlatformEntity)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertAllIgnore(platforms: List<PlatformEntity>)
}

@Dao
interface VirtualCategoryDao {
    @Query("SELECT * FROM virtual_categories ORDER BY category_id ASC")
    fun observeAll(): Flow<List<VirtualCategoryEntity>>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertAllIgnore(categories: List<VirtualCategoryEntity>)
}

@Dao
interface ObservationRecordDao {
    @Query("SELECT * FROM observation_records ORDER BY observed_at_ms DESC LIMIT :limit")
    fun observeRecent(limit: Int = 50): Flow<List<ObservationRecordEntity>>

    @Query("SELECT * FROM observation_records WHERE category_id = :categoryId ORDER BY observed_at_ms DESC")
    fun observeByCategory(categoryId: String): Flow<List<ObservationRecordEntity>>

    @Query("SELECT COUNT(*) FROM observation_records")
    fun observeTotalCount(): Flow<Int>

    @Query("SELECT COUNT(*) FROM observation_records WHERE observed_at_ms >= :startOfDayMs")
    fun observeTodayCount(startOfDayMs: Long): Flow<Int>

    @Query("SELECT COUNT(*) FROM observation_records WHERE verification_status = :status")
    fun observeCountByVerification(status: String): Flow<Int>

    @Query("SELECT COUNT(*) FROM observation_records WHERE category_id = :categoryId")
    fun observeCountByCategory(categoryId: String): Flow<Int>

    @Query("SELECT COUNT(*) FROM observation_records")
    suspend fun getTotalCount(): Int

    @Query("SELECT COUNT(*) FROM observation_records WHERE observed_at_ms >= :startOfDayMs")
    suspend fun getTodayCount(startOfDayMs: Long): Int
}

@Dao
interface CommandLogDao {
    @Query("SELECT * FROM command_logs WHERE user_id = :userId ORDER BY executed_at_ms DESC")
    fun observeForUser(userId: String): Flow<List<CommandLogEntity>>

    @Query("SELECT * FROM command_logs WHERE user_id = :userId ORDER BY executed_at_ms DESC LIMIT :limit")
    suspend fun getRecentForUser(userId: String, limit: Int = 20): List<CommandLogEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(command: CommandLogEntity)

    @Query("DELETE FROM command_logs WHERE user_id = :userId")
    suspend fun clearForUser(userId: String)
}

@Dao
interface SystemActivityDao {
    @Query("SELECT * FROM system_activities ORDER BY created_at_ms DESC LIMIT :limit")
    fun observeRecent(limit: Int = 50): Flow<List<SystemActivityEntity>>

    @Query("SELECT * FROM system_activities WHERE severity = 'ERROR' ORDER BY created_at_ms DESC LIMIT :limit")
    fun observeRecentErrors(limit: Int = 25): Flow<List<SystemActivityEntity>>

    @Query("SELECT COUNT(*) FROM system_activities WHERE severity = 'ERROR'")
    fun observeErrorCount(): Flow<Int>

    @Query("SELECT COUNT(*) FROM system_activities WHERE severity = 'ERROR' AND created_at_ms >= :sinceMs")
    suspend fun countErrorsSince(sinceMs: Long): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(activity: SystemActivityEntity)
}

@Dao
interface SystemNotificationDao {
    @Query("SELECT * FROM system_notifications WHERE is_cleared = 0 ORDER BY created_at_ms DESC")
    fun observeActive(): Flow<List<SystemNotificationEntity>>

    @Query("SELECT COUNT(*) FROM system_notifications WHERE is_cleared = 0 AND is_read = 0")
    fun observeUnreadCount(): Flow<Int>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(notification: SystemNotificationEntity)

    @Query("UPDATE system_notifications SET is_read = 1 WHERE notification_id = :id")
    suspend fun markRead(id: String)

    @Query("UPDATE system_notifications SET is_read = 1 WHERE is_cleared = 0")
    suspend fun markAllRead()

    @Query("UPDATE system_notifications SET is_cleared = 1 WHERE notification_id = :id")
    suspend fun clearNotification(id: String)
}

@Dao
interface AppSettingDao {
    @Query("SELECT * FROM app_settings ORDER BY section ASC, setting_key ASC")
    fun observeAll(): Flow<List<AppSettingEntity>>

    @Query("SELECT * FROM app_settings")
    suspend fun getAll(): List<AppSettingEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(setting: AppSettingEntity)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertAllIgnore(settings: List<AppSettingEntity>)
}

@Dao
interface AuditTrailDao {
    @Query("SELECT * FROM audit_trail ORDER BY created_at_ms DESC LIMIT :limit")
    fun observeRecent(limit: Int = 100): Flow<List<AuditTrailEntity>>

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun append(entry: AuditTrailEntity)
}

@Dao
interface SchemaMigrationDao {
    @Query("SELECT * FROM schema_migrations ORDER BY migration_version ASC")
    fun observeAll(): Flow<List<SchemaMigrationEntity>>

    @Query("SELECT * FROM schema_migrations ORDER BY migration_version ASC")
    suspend fun getAll(): List<SchemaMigrationEntity>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertIgnore(migration: SchemaMigrationEntity)
}

// ==================== PHASE 2 DAOs ====================

@Dao
interface SourceConfigDao {
    @Query("SELECT * FROM source_configs ORDER BY platform_id ASC")
    fun observeAll(): Flow<List<SourceConfigEntity>>

    @Query("SELECT * FROM source_configs ORDER BY platform_id ASC")
    suspend fun getAll(): List<SourceConfigEntity>

    @Query("SELECT * FROM source_configs WHERE platform_id = :platformId LIMIT 1")
    suspend fun getByPlatformId(platformId: String): SourceConfigEntity?

    @Upsert
    suspend fun upsert(config: SourceConfigEntity)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertIgnore(config: SourceConfigEntity)
}

@Dao
interface ConnectionTestHistoryDao {
    @Query("SELECT * FROM connection_test_history ORDER BY tested_at_ms DESC LIMIT :limit")
    fun observeRecent(limit: Int = 100): Flow<List<ConnectionTestHistoryEntity>>

    @Query("SELECT * FROM connection_test_history WHERE platform_id = :platformId ORDER BY tested_at_ms DESC LIMIT :limit")
    fun observeForPlatform(platformId: String, limit: Int = 30): Flow<List<ConnectionTestHistoryEntity>>

    @Query("SELECT * FROM connection_test_history WHERE platform_id = :platformId ORDER BY tested_at_ms DESC LIMIT 1")
    suspend fun getLatestForPlatform(platformId: String): ConnectionTestHistoryEntity?

    @Query("SELECT * FROM connection_test_history WHERE platform_id = :platformId ORDER BY tested_at_ms DESC LIMIT :limit")
    suspend fun getRecentForPlatform(platformId: String, limit: Int = 20): List<ConnectionTestHistoryEntity>

    @Query("SELECT * FROM connection_test_history ORDER BY tested_at_ms DESC LIMIT :limit")
    suspend fun getRecent(limit: Int = 500): List<ConnectionTestHistoryEntity>

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(entry: ConnectionTestHistoryEntity)
}

@Dao
interface ObservationSessionDao {
    @Query("SELECT * FROM observation_sessions ORDER BY started_at_ms DESC LIMIT :limit")
    fun observeAll(limit: Int = 100): Flow<List<ObservationSessionEntity>>

    @Query("SELECT * FROM observation_sessions WHERE session_status = :status ORDER BY started_at_ms DESC")
    fun observeByStatus(status: String): Flow<List<ObservationSessionEntity>>

    @Query("SELECT * FROM observation_sessions WHERE session_id = :sessionId LIMIT 1")
    suspend fun getById(sessionId: String): ObservationSessionEntity?

    @Query("SELECT * FROM observation_sessions WHERE platform_id = :platformId AND session_status IN ('ACTIVE', 'PAUSED') ORDER BY started_at_ms DESC LIMIT 1")
    suspend fun getOpenSessionForPlatform(platformId: String): ObservationSessionEntity?

    @Query("SELECT * FROM observation_sessions WHERE session_status IN ('ACTIVE', 'PAUSED')")
    suspend fun getOpenSessions(): List<ObservationSessionEntity>

    @Upsert
    suspend fun upsert(session: ObservationSessionEntity)
}

@Dao
interface AcquisitionTaskHistoryDao {
    @Query("SELECT * FROM acquisition_task_history ORDER BY scheduled_at_ms DESC LIMIT :limit")
    fun observeRecent(limit: Int = 100): Flow<List<AcquisitionTaskHistoryEntity>>

    @Query("SELECT * FROM acquisition_task_history WHERE platform_id = :platformId ORDER BY scheduled_at_ms DESC LIMIT :limit")
    suspend fun getRecentForPlatform(platformId: String, limit: Int = 25): List<AcquisitionTaskHistoryEntity>

    // Reuse an unfinished row for WorkManager retries; completed periodic runs
    // get a new row even when WorkManager reuses the periodic request ID.
    @Query("SELECT * FROM acquisition_task_history WHERE work_request_id = :workRequestId AND completed_at_ms IS NULL ORDER BY scheduled_at_ms DESC LIMIT 1")
    suspend fun getPendingForWorkRequest(workRequestId: String): AcquisitionTaskHistoryEntity?

    @Query("SELECT * FROM acquisition_task_history WHERE completed_at_ms IS NULL ORDER BY scheduled_at_ms ASC")
    suspend fun getAllPending(): List<AcquisitionTaskHistoryEntity>

    @Query("""
        UPDATE acquisition_task_history
        SET task_status = :status,
            execution_summary = :summary,
            error_message = :errorMessage,
            attempt_count = MAX(attempt_count, :attemptCount)
        WHERE task_id = :taskId
          AND completed_at_ms IS NULL
          AND (task_status != :status
               OR execution_summary != :summary
               OR COALESCE(error_message, '') != COALESCE(:errorMessage, '')
               OR attempt_count < :attemptCount)
    """)
    suspend fun updatePendingTaskState(
        taskId: String,
        status: String,
        summary: String,
        errorMessage: String?,
        attemptCount: Int
    ): Int

    @Query("""
        UPDATE acquisition_task_history
        SET task_status = :status,
            execution_summary = :summary,
            error_message = :errorMessage,
            completed_at_ms = :completedAtMs
        WHERE task_id = :taskId AND completed_at_ms IS NULL
    """)
    suspend fun completePendingTask(
        taskId: String,
        status: String,
        summary: String,
        errorMessage: String?,
        completedAtMs: Long
    ): Int

    @Query("SELECT * FROM acquisition_task_history WHERE work_request_id = :workRequestId ORDER BY scheduled_at_ms DESC")
    suspend fun getForWorkRequest(workRequestId: String): List<AcquisitionTaskHistoryEntity>

    @Upsert
    suspend fun upsert(task: AcquisitionTaskHistoryEntity)
}

@Dao
interface SourceDiagnosticDao {
    @Query("SELECT * FROM source_diagnostics ORDER BY created_at_ms DESC LIMIT :limit")
    fun observeRecent(limit: Int = 100): Flow<List<SourceDiagnosticEntity>>

    @Query("SELECT * FROM source_diagnostics WHERE platform_id = :platformId ORDER BY created_at_ms DESC LIMIT :limit")
    suspend fun getForPlatform(platformId: String, limit: Int = 30): List<SourceDiagnosticEntity>

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(diagnostic: SourceDiagnosticEntity)
}

@Dao
interface ImportJobDao {
    @Query("SELECT * FROM import_jobs ORDER BY created_at_ms DESC LIMIT :limit")
    fun observeAll(limit: Int = 100): Flow<List<ImportJobEntity>>

    @Query("SELECT * FROM import_jobs WHERE platform_id = :platformId AND content_sha256 = :sha256 AND job_status IN ('COMPLETED', 'PARTIAL') LIMIT 1")
    suspend fun findByContentHash(platformId: String, sha256: String): ImportJobEntity?

    @Query("SELECT COUNT(*) FROM import_jobs WHERE job_status IN ('COMPLETED', 'PARTIAL')")
    suspend fun countCommittedJobs(): Int

    @Upsert
    suspend fun upsert(job: ImportJobEntity)
}

// ==================== PHASE 3 DAOs ====================

@Dao
interface NormalizedEventDao {
    @Query("SELECT * FROM normalized_events ORDER BY updated_at_ms DESC LIMIT :limit")
    fun observeRecent(limit: Int = 200): Flow<List<NormalizedEventEntity>>

    @Query("SELECT * FROM normalized_events WHERE category_id = :categoryId ORDER BY observed_at_ms DESC")
    fun observeByCategory(categoryId: String): Flow<List<NormalizedEventEntity>>

    @Query("SELECT * FROM normalized_events WHERE verification_status = :status ORDER BY updated_at_ms DESC")
    fun observeByVerificationStatus(status: String): Flow<List<NormalizedEventEntity>>

    @Query("SELECT COUNT(*) FROM normalized_events")
    fun observeTotalCount(): Flow<Int>

    @Query("SELECT COUNT(*) FROM normalized_events WHERE verification_status = :status")
    fun observeCountByStatus(status: String): Flow<Int>

    @Query("SELECT COUNT(*) FROM normalized_events WHERE category_id = :categoryId")
    fun observeCountByCategory(categoryId: String): Flow<Int>

    @Query("SELECT * FROM normalized_events WHERE normalized_event_id = :eventId LIMIT 1")
    suspend fun getById(eventId: String): NormalizedEventEntity?

    @Query("SELECT * FROM normalized_events WHERE category_id = :categoryId")
    suspend fun getByCategory(categoryId: String): List<NormalizedEventEntity>

    @Query("SELECT * FROM normalized_events")
    suspend fun getAll(): List<NormalizedEventEntity>

    @Query("SELECT COUNT(*) FROM normalized_events WHERE platform_id = :platformId AND verification_status != 'REJECTED'")
    suspend fun countNonRejectedForPlatform(platformId: String): Int

    @Query("SELECT COUNT(*) FROM normalized_events")
    suspend fun getTotalCount(): Int

    @Query("SELECT COUNT(*) FROM normalized_events WHERE verification_status = :status")
    suspend fun getCountByStatus(status: String): Int

    @Upsert
    suspend fun upsert(event: NormalizedEventEntity)
}

@Dao
interface SourceEventMappingDao {
    @Query("SELECT * FROM source_event_mappings ORDER BY last_seen_at_ms DESC LIMIT :limit")
    fun observeRecent(limit: Int = 200): Flow<List<SourceEventMappingEntity>>

    @Query("SELECT * FROM source_event_mappings WHERE normalized_event_id = :eventId")
    suspend fun getForEvent(eventId: String): List<SourceEventMappingEntity>

    @Upsert
    suspend fun upsert(mapping: SourceEventMappingEntity)
}

@Dao
interface EventVerificationRecordDao {
    @Query("SELECT * FROM event_verification_records ORDER BY verified_at_ms DESC LIMIT :limit")
    fun observeRecent(limit: Int = 200): Flow<List<EventVerificationRecordEntity>>

    @Query("SELECT * FROM event_verification_records WHERE normalized_event_id = :eventId ORDER BY verified_at_ms DESC")
    suspend fun getForEvent(eventId: String): List<EventVerificationRecordEntity>

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(record: EventVerificationRecordEntity)
}

@Dao
interface EventIdentityMatchDao {
    @Query("SELECT * FROM event_identity_matches ORDER BY created_at_ms DESC LIMIT :limit")
    fun observeAll(limit: Int = 150): Flow<List<EventIdentityMatchEntity>>

    @Query("SELECT COUNT(*) FROM event_identity_matches WHERE match_status = 'UNCERTAIN_PENDING_REVIEW'")
    fun observeUncertainCount(): Flow<Int>

    @Query("SELECT COUNT(*) FROM event_identity_matches WHERE match_status = 'UNCERTAIN_PENDING_REVIEW'")
    suspend fun getUncertainCount(): Int

    @Query("SELECT * FROM event_identity_matches WHERE match_id = :matchId LIMIT 1")
    suspend fun getById(matchId: String): EventIdentityMatchEntity?

    @Query("SELECT * FROM event_identity_matches WHERE primary_event_id = :eventId OR candidate_event_id = :eventId")
    suspend fun getForEvent(eventId: String): List<EventIdentityMatchEntity>

    @Upsert
    suspend fun upsert(match: EventIdentityMatchEntity)
}

@Dao
interface DuplicateDetectionRecordDao {
    @Query("SELECT * FROM duplicate_detection_records ORDER BY detected_at_ms DESC LIMIT :limit")
    fun observeRecent(limit: Int = 150): Flow<List<DuplicateDetectionRecordEntity>>

    @Query("SELECT * FROM duplicate_detection_records ORDER BY detected_at_ms DESC LIMIT :limit")
    suspend fun getRecentList(limit: Int = 500): List<DuplicateDetectionRecordEntity>

    @Query("SELECT COUNT(*) FROM duplicate_detection_records")
    fun observeTotalCount(): Flow<Int>

    @Query("SELECT COUNT(*) FROM duplicate_detection_records")
    suspend fun getTotalCount(): Int

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(record: DuplicateDetectionRecordEntity)
}

@Dao
interface EventProcessingHistoryDao {
    @Query("SELECT * FROM event_processing_history ORDER BY started_at_ms DESC LIMIT :limit")
    fun observeRecent(limit: Int = 100): Flow<List<EventProcessingHistoryEntity>>

    @Query("SELECT * FROM event_processing_history ORDER BY started_at_ms DESC")
    suspend fun getAll(): List<EventProcessingHistoryEntity>

    @Query("SELECT COUNT(*) FROM event_processing_history")
    fun observeTotalCount(): Flow<Int>

    @Query("SELECT COUNT(*) FROM event_processing_history WHERE outcome IN ('SUCCEEDED', 'COMPLETED_WITH_FLAGS')")
    fun observeSuccessCount(): Flow<Int>

    @Query("SELECT COUNT(*) FROM event_processing_history")
    suspend fun getTotalCount(): Int

    @Query("SELECT COUNT(*) FROM event_processing_history WHERE outcome IN ('SUCCEEDED', 'COMPLETED_WITH_FLAGS')")
    suspend fun getSuccessCount(): Int

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(history: EventProcessingHistoryEntity)
}
