package com.example.data.phase7

import com.example.data.local.AuditTrailEntity
import com.example.data.local.OmegaDatabase
import com.example.data.local.OperationalNotificationEntity
import com.example.data.local.OperationalScheduleEntity
import com.example.data.local.SystemActivityEntity
import com.example.data.model.ActivitySeverity
import com.example.data.model.PlatformConnectionStatus
import com.example.data.model.UserRole
import java.util.UUID

interface OperationalWorkDispatcher {
    fun schedulePeriodic(
        scheduleId: String,
        uniqueWorkName: String,
        operationType: CommandOperationType,
        platformId: String,
        categoryId: String,
        frequencyMinutes: Int,
        retryLimit: Int,
        backoffSeconds: Int
    ): String

    fun enqueueOneTime(
        jobId: String,
        uniqueWorkName: String,
        operationType: CommandOperationType,
        platformId: String,
        categoryId: String,
        scheduleId: String? = null,
        retryLimit: Int = 2,
        backoffSeconds: Int = 60
    ): String

    fun cancelUniqueWork(uniqueWorkName: String)
}

object NoOpOperationalWorkDispatcher : OperationalWorkDispatcher {
    override fun schedulePeriodic(
        scheduleId: String,
        uniqueWorkName: String,
        operationType: CommandOperationType,
        platformId: String,
        categoryId: String,
        frequencyMinutes: Int,
        retryLimit: Int,
        backoffSeconds: Int
    ): String = "noop-periodic-$scheduleId"

    override fun enqueueOneTime(
        jobId: String,
        uniqueWorkName: String,
        operationType: CommandOperationType,
        platformId: String,
        categoryId: String,
        scheduleId: String?,
        retryLimit: Int,
        backoffSeconds: Int
    ): String = "noop-once-$jobId"

    override fun cancelUniqueWork(uniqueWorkName: String) = Unit
}

class OperationalSchedulerService(
    private val db: OmegaDatabase,
    private val dispatcher: OperationalWorkDispatcher
) {
    suspend fun createOrUpdateSchedule(
        request: ScheduleRequest,
        actorUid: String,
        actorRole: UserRole
    ): Result<OperationalScheduleEntity> {
        if (!actorRole.canManagePlatforms()) {
            return Result.failure(
                SecurityException("Role ${actorRole.label} is not authorized to create or modify recurring operational schedules.")
            )
        }
        if (!request.operationType.schedulable) {
            return Result.failure(
                IllegalArgumentException("Operation ${request.operationType.label} is not approved for autonomous recurring scheduling.")
            )
        }
        if (request.name.isBlank()) {
            return Result.failure(IllegalArgumentException("Schedule name cannot be empty."))
        }
        if (request.frequencyMinutes < 15) {
            return Result.failure(IllegalArgumentException("Minimum recurring schedule interval is 15 minutes."))
        }
        if (!ScheduleTimeCalculator.isValidTimezone(request.timezoneId)) {
            return Result.failure(IllegalArgumentException("Invalid timezone '${request.timezoneId}'."))
        }

        val normalizedTz = ScheduleTimeCalculator.normalizeTimezone(request.timezoneId)
        val safeRetries = request.retryLimit.coerceIn(0, 5)
        val safeBackoff = request.backoffSeconds.coerceIn(15, 3600)
        val now = System.currentTimeMillis()
        val existing = request.scheduleId?.let { db.operationalScheduleDao().getById(it) }
        val scheduleId = existing?.scheduleId ?: "sched-${UUID.randomUUID().toString().take(10)}"
        val uniqueWorkName = existing?.uniqueWorkName ?: "omega_op_sched_$scheduleId"

        val normalizedPlatform = request.targetPlatform.ifBlank { "ALL" }
        val normalizedCategory = request.targetCategory.ifBlank { "ALL" }

        val workRequestId = if (request.isEnabled) {
            dispatcher.schedulePeriodic(
                scheduleId = scheduleId,
                uniqueWorkName = uniqueWorkName,
                operationType = request.operationType,
                platformId = normalizedPlatform,
                categoryId = normalizedCategory,
                frequencyMinutes = request.frequencyMinutes,
                retryLimit = safeRetries,
                backoffSeconds = safeBackoff
            )
        } else {
            dispatcher.cancelUniqueWork(uniqueWorkName)
            null
        }

        val nextRun = if (request.isEnabled) {
            ScheduleTimeCalculator.computeNextExecutionMs(now, request.frequencyMinutes, normalizedTz)
        } else {
            null
        }

        val entity = OperationalScheduleEntity(
            scheduleId = scheduleId,
            name = request.name.trim(),
            operationType = request.operationType.name,
            targetPlatform = normalizedPlatform,
            targetCategory = normalizedCategory,
            paramsJson = existing?.paramsJson ?: "{}",
            frequencyMinutes = request.frequencyMinutes,
            timezoneId = normalizedTz,
            isEnabled = request.isEnabled,
            retryLimit = safeRetries,
            backoffSeconds = safeBackoff,
            workRequestId = workRequestId,
            uniqueWorkName = uniqueWorkName,
            lastExecutionAtMs = existing?.lastExecutionAtMs,
            lastExecutionStatus = existing?.lastExecutionStatus,
            lastError = existing?.lastError,
            nextExecutionAtMs = nextRun,
            failureCount = existing?.failureCount ?: 0,
            consecutiveFailures = existing?.consecutiveFailures ?: 0,
            createdByUid = existing?.createdByUid ?: actorUid,
            createdByRole = existing?.createdByRole ?: actorRole.wireValue,
            createdAtMs = existing?.createdAtMs ?: now,
            updatedAtMs = now
        )

        db.operationalScheduleDao().upsert(entity)
        val platformNote = checkPlatformWarning(normalizedPlatform)
        db.auditTrailDao().append(
            AuditTrailEntity(
                auditId = "aud-${UUID.randomUUID().toString().take(12)}",
                actorUid = actorUid,
                actorRole = actorRole.wireValue,
                action = if (existing == null) "SCHEDULE_CREATED" else "SCHEDULE_UPDATED",
                targetType = "OPERATIONAL_SCHEDULE",
                targetId = scheduleId,
                outcome = if (entity.isEnabled) "ENABLED" else "DISABLED",
                details = "${entity.name} (${entity.operationType}, every ${entity.frequencyMinutes}m, tz=$normalizedTz)$platformNote",
                createdAtMs = now
            )
        )
        db.systemActivityDao().insert(
            SystemActivityEntity(
                activityId = "act-${UUID.randomUUID().toString().take(8)}",
                activityType = if (existing == null) "SCHEDULE_CREATED" else "SCHEDULE_UPDATED",
                platformId = normalizedPlatform.takeIf { it != "ALL" && it != "UNSPECIFIED" },
                summary = "Schedule '${entity.name}' (${entity.operationType}) ${if (entity.isEnabled) "enabled" else "paused"} — next: ${ScheduleTimeCalculator.formatInTimezone(entity.nextExecutionAtMs, normalizedTz)}",
                severity = ActivitySeverity.INFO.name,
                createdAtMs = now
            )
        )
        return Result.success(entity)
    }

    suspend fun setScheduleEnabled(
        scheduleId: String,
        enabled: Boolean,
        actorUid: String,
        actorRole: UserRole
    ): Result<OperationalScheduleEntity> {
        if (!actorRole.canManagePlatforms()) {
            return Result.failure(
                SecurityException("Role ${actorRole.label} is not authorized to change recurring schedules.")
            )
        }
        val existing = db.operationalScheduleDao().getById(scheduleId)
            ?: return Result.failure(IllegalArgumentException("Schedule '$scheduleId' not found."))

        val op = CommandOperationType.fromRaw(existing.operationType)
        if (!op.schedulable) {
            return Result.failure(IllegalStateException("Operation '${existing.operationType}' is not schedulable."))
        }

        val now = System.currentTimeMillis()
        val workRequestId = if (enabled) {
            dispatcher.schedulePeriodic(
                scheduleId = existing.scheduleId,
                uniqueWorkName = existing.uniqueWorkName,
                operationType = op,
                platformId = existing.targetPlatform,
                categoryId = existing.targetCategory,
                frequencyMinutes = existing.frequencyMinutes,
                retryLimit = existing.retryLimit,
                backoffSeconds = existing.backoffSeconds
            )
        } else {
            dispatcher.cancelUniqueWork(existing.uniqueWorkName)
            null
        }

        val updated = existing.copy(
            isEnabled = enabled,
            workRequestId = workRequestId,
            nextExecutionAtMs = if (enabled) {
                ScheduleTimeCalculator.computeNextExecutionMs(now, existing.frequencyMinutes, existing.timezoneId)
            } else null,
            updatedAtMs = now
        )
        db.operationalScheduleDao().upsert(updated)
        db.auditTrailDao().append(
            AuditTrailEntity(
                auditId = "aud-${UUID.randomUUID().toString().take(12)}",
                actorUid = actorUid,
                actorRole = actorRole.wireValue,
                action = if (enabled) "SCHEDULE_ENABLED" else "SCHEDULE_PAUSED",
                targetType = "OPERATIONAL_SCHEDULE",
                targetId = scheduleId,
                outcome = "SUCCESS",
                details = "${updated.name} set enabled=$enabled",
                createdAtMs = now
            )
        )
        return Result.success(updated)
    }

    suspend fun deleteSchedule(
        scheduleId: String,
        actorUid: String,
        actorRole: UserRole
    ): Result<Unit> {
        if (!actorRole.canManagePlatforms()) {
            return Result.failure(
                SecurityException("Role ${actorRole.label} is not authorized to delete recurring schedules.")
            )
        }
        val existing = db.operationalScheduleDao().getById(scheduleId)
            ?: return Result.failure(IllegalArgumentException("Schedule '$scheduleId' not found."))

        dispatcher.cancelUniqueWork(existing.uniqueWorkName)
        db.operationalScheduleDao().deleteById(scheduleId)
        val now = System.currentTimeMillis()
        db.auditTrailDao().append(
            AuditTrailEntity(
                auditId = "aud-${UUID.randomUUID().toString().take(12)}",
                actorUid = actorUid,
                actorRole = actorRole.wireValue,
                action = "SCHEDULE_DELETED",
                targetType = "OPERATIONAL_SCHEDULE",
                targetId = scheduleId,
                outcome = "DELETED",
                details = "Deleted schedule '${existing.name}' (${existing.operationType})",
                createdAtMs = now
            )
        )
        return Result.success(Unit)
    }

    suspend fun recordScheduleRunOutcome(
        scheduleId: String,
        status: JobStatus,
        errorMessage: String?
    ) {
        val schedule = db.operationalScheduleDao().getById(scheduleId) ?: return
        val now = System.currentTimeMillis()
        val failed = status == JobStatus.FAILED || status == JobStatus.EXPIRED
        val nextRun = if (schedule.isEnabled) {
            ScheduleTimeCalculator.computeNextExecutionMs(now, schedule.frequencyMinutes, schedule.timezoneId)
        } else null
        val updated = schedule.copy(
            lastExecutionAtMs = now,
            lastExecutionStatus = status.name,
            lastError = if (failed) errorMessage else null,
            nextExecutionAtMs = nextRun,
            failureCount = schedule.failureCount + if (failed) 1 else 0,
            consecutiveFailures = if (failed) schedule.consecutiveFailures + 1 else 0,
            updatedAtMs = now
        )
        db.operationalScheduleDao().upsert(updated)
        if (failed) {
            emitDeduplicatedNotification(
                db = db,
                dedupKey = "SCHED_FAIL:$scheduleId",
                type = OperationalNotificationType.SCHEDULE_FAILED,
                severity = ActivitySeverity.ERROR,
                title = "Scheduled Task Failed: ${schedule.name}",
                message = errorMessage ?: "Scheduled execution ended in ${status.label}.",
                relatedScheduleId = scheduleId,
                platformId = schedule.targetPlatform.takeIf { it != "ALL" && it != "UNSPECIFIED" }
            )
        }
    }

    suspend fun recoverStaleRunningJobs(
        maxAgeMs: Long = 30 * 60_000L,
        actorUid: String = "system-recovery",
        actorRole: UserRole = UserRole.ADMINISTRATOR
    ): Int {
        val now = System.currentTimeMillis()
        val staleJobs = db.jobExecutionDao().getStaleActiveJobs(now - maxAgeMs)
            .filter { it.currentStatus == JobStatus.RUNNING.name }
        staleJobs.forEach { job ->
            val updated = job.copy(
                currentStatus = JobStatus.FAILED.name,
                progressLabel = "Recovered (stale/interrupted)",
                errorDetails = "Job remained in RUNNING state past ${maxAgeMs / 60_000L}m threshold; marked FAILED by startup/recovery sweep.",
                completedAtMs = now,
                updatedAtMs = now
            )
            db.jobExecutionDao().update(updated)
            db.jobStateTransitionDao().append(
                com.example.data.local.JobStateTransitionEntity(
                    transitionId = "tr-${UUID.randomUUID().toString().take(12)}",
                    jobId = job.jobId,
                    fromState = JobStatus.RUNNING.name,
                    toState = JobStatus.FAILED.name,
                    reason = "Stale job recovery sweep after process interruption",
                    actorUid = actorUid,
                    actorRole = actorRole.wireValue,
                    transitionedAtMs = now
                )
            )
            db.auditTrailDao().append(
                AuditTrailEntity(
                    auditId = "aud-${UUID.randomUUID().toString().take(12)}",
                    actorUid = actorUid,
                    actorRole = actorRole.wireValue,
                    action = "STALE_JOB_RECOVERED",
                    targetType = "JOB_EXECUTION",
                    targetId = job.jobId,
                    outcome = "FAILED_RECOVERED",
                    details = "Recovered stale RUNNING job (${job.operationType}).",
                    createdAtMs = now
                )
            )
            emitDeduplicatedNotification(
                db = db,
                dedupKey = "STALE_JOB:${job.operationType}",
                type = OperationalNotificationType.JOB_FAILED,
                severity = ActivitySeverity.WARNING,
                title = "Interrupted Job Recovered",
                message = "Background task ${job.operationType} was interrupted and marked FAILED for safe inspection.",
                relatedJobId = job.jobId,
                platformId = job.targetPlatform.takeIf { it != "ALL" && it != "UNSPECIFIED" }
            )
        }
        return staleJobs.size
    }

    private suspend fun checkPlatformWarning(platformId: String): String {
        if (platformId == "ALL" || platformId == "UNSPECIFIED") return ""
        val plat = db.platformDao().getById(platformId) ?: return " [Warning: unknown platform $platformId]"
        val status = PlatformConnectionStatus.fromRaw(plat.connectionStatus)
        return if (status == PlatformConnectionStatus.NOT_CONFIGURED) {
            " [Honest state: ${plat.name} is NOT_CONFIGURED; scheduled checks will report NOT_CONFIGURED until configured]"
        } else ""
    }

    companion object {
        private const val NOTIFICATION_DEDUP_WINDOW_MS = 10 * 60 * 1000L // 10 minutes

        suspend fun emitDeduplicatedNotification(
            db: OmegaDatabase,
            dedupKey: String,
            type: OperationalNotificationType,
            severity: ActivitySeverity,
            title: String,
            message: String,
            relatedJobId: String? = null,
            relatedScheduleId: String? = null,
            platformId: String? = null,
            dedupWindowMs: Long = NOTIFICATION_DEDUP_WINDOW_MS
        ) {
            val now = System.currentTimeMillis()
            val existing = db.operationalNotificationDao().findRecentByDedupKey(dedupKey, now - dedupWindowMs)
            if (existing != null) {
                db.operationalNotificationDao().update(
                    existing.copy(
                        message = message,
                        severity = severity.name,
                        relatedJobId = relatedJobId ?: existing.relatedJobId,
                        occurrenceCount = existing.occurrenceCount + 1,
                        isRead = false,
                        lastOccurredAtMs = now
                    )
                )
            } else {
                db.operationalNotificationDao().insert(
                    OperationalNotificationEntity(
                        notificationId = "onotif-${UUID.randomUUID().toString().take(10)}",
                        dedupKey = dedupKey,
                        eventType = type.name,
                        severity = severity.name,
                        title = title,
                        message = message,
                        relatedJobId = relatedJobId,
                        relatedScheduleId = relatedScheduleId,
                        platformId = platformId,
                        isRead = false,
                        isDismissed = false,
                        occurrenceCount = 1,
                        createdAtMs = now,
                        lastOccurredAtMs = now
                    )
                )
            }
        }
    }
}
