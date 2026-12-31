package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

@Dao
interface CommandExecutionRecordDao {
    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(record: CommandExecutionRecordEntity)

    @Update
    suspend fun update(record: CommandExecutionRecordEntity)

    @Query("SELECT * FROM command_execution_records WHERE execution_id = :executionId LIMIT 1")
    suspend fun getById(executionId: String): CommandExecutionRecordEntity?

    @Query("SELECT * FROM command_execution_records ORDER BY created_at_ms DESC LIMIT :limit")
    fun observeRecent(limit: Int = 200): Flow<List<CommandExecutionRecordEntity>>

    @Query("SELECT * FROM command_execution_records ORDER BY created_at_ms DESC LIMIT :limit")
    suspend fun getRecent(limit: Int = 50): List<CommandExecutionRecordEntity>

    @Query("SELECT COUNT(*) FROM command_execution_records")
    suspend fun count(): Int

    @Query("SELECT COUNT(*) FROM command_execution_records WHERE execution_status = :status")
    suspend fun countByStatus(status: String): Int
}

@Dao
interface JobExecutionDao {
    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(job: JobExecutionEntity)

    @Update
    suspend fun update(job: JobExecutionEntity)

    @Query("SELECT * FROM job_executions WHERE job_id = :jobId LIMIT 1")
    suspend fun getById(jobId: String): JobExecutionEntity?

    @Query("SELECT * FROM job_executions ORDER BY created_at_ms DESC LIMIT :limit")
    fun observeAll(limit: Int = 200): Flow<List<JobExecutionEntity>>

    @Query("SELECT * FROM job_executions WHERE current_status IN ('QUEUED', 'VALIDATING', 'RUNNING', 'CANCEL_REQUESTED') ORDER BY created_at_ms DESC")
    suspend fun getActiveJobs(): List<JobExecutionEntity>

    @Query("SELECT * FROM job_executions WHERE dedup_key = :dedupKey AND current_status IN ('QUEUED', 'VALIDATING', 'RUNNING', 'CANCEL_REQUESTED') LIMIT 1")
    suspend fun findActiveByDedupKey(dedupKey: String): JobExecutionEntity?

    @Query("SELECT * FROM job_executions WHERE current_status IN ('QUEUED', 'VALIDATING', 'RUNNING') AND updated_at_ms < :staleBeforeMs")
    suspend fun getStaleActiveJobs(staleBeforeMs: Long): List<JobExecutionEntity>

    @Query("SELECT * FROM job_executions WHERE schedule_id = :scheduleId ORDER BY created_at_ms DESC LIMIT :limit")
    suspend fun getForSchedule(scheduleId: String, limit: Int = 20): List<JobExecutionEntity>

    @Query("SELECT COUNT(*) FROM job_executions")
    suspend fun count(): Int

    @Query("SELECT COUNT(*) FROM job_executions WHERE current_status = :status")
    suspend fun countByStatus(status: String): Int
}

@Dao
interface OperationalScheduleDao {
    @Upsert
    suspend fun upsert(schedule: OperationalScheduleEntity)

    @Query("SELECT * FROM operational_schedules WHERE schedule_id = :scheduleId LIMIT 1")
    suspend fun getById(scheduleId: String): OperationalScheduleEntity?

    @Query("SELECT * FROM operational_schedules ORDER BY is_enabled DESC, next_execution_at_ms ASC")
    fun observeAll(): Flow<List<OperationalScheduleEntity>>

    @Query("SELECT * FROM operational_schedules ORDER BY is_enabled DESC, next_execution_at_ms ASC")
    suspend fun getAll(): List<OperationalScheduleEntity>

    @Query("SELECT * FROM operational_schedules WHERE unique_work_name = :uniqueWorkName LIMIT 1")
    suspend fun getByUniqueWorkName(uniqueWorkName: String): OperationalScheduleEntity?

    @Query("DELETE FROM operational_schedules WHERE schedule_id = :scheduleId")
    suspend fun deleteById(scheduleId: String)

    @Query("SELECT COUNT(*) FROM operational_schedules WHERE is_enabled = 1")
    suspend fun countEnabled(): Int

    @Query("SELECT COUNT(*) FROM operational_schedules")
    suspend fun count(): Int
}

@Dao
interface JobStateTransitionDao {
    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun append(transition: JobStateTransitionEntity)

    @Query("SELECT * FROM job_state_transitions WHERE job_id = :jobId ORDER BY transitioned_at_ms ASC")
    suspend fun getForJob(jobId: String): List<JobStateTransitionEntity>

    @Query("SELECT * FROM job_state_transitions ORDER BY transitioned_at_ms DESC LIMIT :limit")
    fun observeRecent(limit: Int = 200): Flow<List<JobStateTransitionEntity>>

    @Query("SELECT COUNT(*) FROM job_state_transitions")
    suspend fun count(): Int
}

@Dao
interface CommandConfirmationDao {
    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(confirmation: CommandConfirmationEntity)

    @Update
    suspend fun update(confirmation: CommandConfirmationEntity)

    @Query("SELECT * FROM command_confirmations WHERE confirmation_id = :confirmationId LIMIT 1")
    suspend fun getById(confirmationId: String): CommandConfirmationEntity?

    @Query("SELECT * FROM command_confirmations ORDER BY requested_at_ms DESC LIMIT :limit")
    fun observeAll(limit: Int = 100): Flow<List<CommandConfirmationEntity>>

    @Query("SELECT * FROM command_confirmations WHERE status = 'PENDING' ORDER BY requested_at_ms DESC")
    suspend fun getPending(): List<CommandConfirmationEntity>

    @Query("SELECT COUNT(*) FROM command_confirmations WHERE status = 'PENDING'")
    suspend fun countPending(): Int
}

@Dao
interface OperationalNotificationDao {
    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(notification: OperationalNotificationEntity)

    @Update
    suspend fun update(notification: OperationalNotificationEntity)

    @Query("SELECT * FROM operational_notifications WHERE dedup_key = :dedupKey AND is_dismissed = 0 AND last_occurred_at_ms >= :sinceMs ORDER BY last_occurred_at_ms DESC LIMIT 1")
    suspend fun findRecentByDedupKey(dedupKey: String, sinceMs: Long): OperationalNotificationEntity?

    @Query("SELECT * FROM operational_notifications WHERE is_dismissed = 0 ORDER BY last_occurred_at_ms DESC LIMIT :limit")
    fun observeActive(limit: Int = 150): Flow<List<OperationalNotificationEntity>>

    @Query("SELECT COUNT(*) FROM operational_notifications WHERE is_dismissed = 0 AND is_read = 0")
    fun observeUnreadCount(): Flow<Int>

    @Query("UPDATE operational_notifications SET is_read = 1 WHERE notification_id = :notificationId")
    suspend fun markRead(notificationId: String)

    @Query("UPDATE operational_notifications SET is_read = 1 WHERE is_dismissed = 0")
    suspend fun markAllRead()

    @Query("UPDATE operational_notifications SET is_dismissed = 1 WHERE notification_id = :notificationId")
    suspend fun dismiss(notificationId: String)

    @Query("SELECT COUNT(*) FROM operational_notifications")
    suspend fun count(): Int
}
