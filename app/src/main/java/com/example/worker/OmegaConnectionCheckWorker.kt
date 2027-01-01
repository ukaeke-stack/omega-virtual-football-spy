package com.example.worker

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import androidx.work.WorkManager
import androidx.room.withTransaction
import com.example.data.local.AcquisitionTaskHistoryEntity
import com.example.data.local.ConnectionTestHistoryEntity
import com.example.data.local.OmegaDatabase
import com.example.data.local.SourceConfigEntity
import com.example.data.local.SourceDiagnosticEntity
import com.example.data.local.SystemActivityEntity
import com.example.data.model.AcquisitionTaskStatus
import com.example.data.model.ActivitySeverity
import com.example.data.model.AuthScheme
import com.example.data.model.IntegrationMethod
import com.example.data.model.ObservationSessionStatus
import com.example.data.model.PlatformConnectionStatus
import com.example.data.model.VirtualCategory
import com.example.data.phase3.EventProcessingPipeline
import com.example.data.phase3.InactiveObservationSessionException
import com.example.data.remote.AcquisitionCheckResult
import com.example.data.remote.PlatformConnectorTester
import com.example.data.security.OmegaCredentialVault
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class OmegaConnectionCheckWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val platformId = inputData.getString(KEY_PLATFORM_ID)?.takeIf { it.isNotBlank() }
            ?: return Result.failure()
        val sessionId = inputData.getString(KEY_SESSION_ID)?.takeIf { it.isNotBlank() }
        val triggerType = inputData.getString(KEY_TRIGGER_TYPE)?.takeIf { it.isNotBlank() } ?: "ONE_TIME"
        val verifyData = inputData.getBoolean(KEY_VERIFY_DATA, true)
        val uniqueWorkName = inputData.getString(KEY_UNIQUE_WORK_NAME)
            ?.takeIf { it.isNotBlank() }
            ?: if (triggerType == "PERIODIC") "omega_periodic_$platformId" else "omega_once_$platformId"

        val db = OmegaDatabase.getInstance(applicationContext)
        val platform = db.platformDao().getById(platformId) ?: return Result.failure()
        val now = System.currentTimeMillis()

        // Repair unfinished task rows using WorkManager's persisted state.
        reconcilePendingAcquisitionTasks(db, WorkManager.getInstance(applicationContext), now)

        // Reuse the pending task row across retries. A later periodic execution
        // receives a new row once its previous execution has a completion time.
        val pendingTask = db.acquisitionTaskHistoryDao().getPendingForWorkRequest(id.toString())
        val taskScheduledAtMs = pendingTask?.scheduledAtMs ?: now
        val taskId = pendingTask?.taskId ?: "task-${UUID.randomUUID().toString().take(10)}"
        db.acquisitionTaskHistoryDao().upsert(
            (pendingTask ?: AcquisitionTaskHistoryEntity(
                taskId = taskId,
                workRequestId = id.toString(),
                uniqueWorkName = uniqueWorkName,
                platformId = platformId,
                sessionId = sessionId,
                triggerType = triggerType,
                taskStatus = AcquisitionTaskStatus.RUNNING.name,
                attemptCount = runAttemptCount + 1,
                executionSummary = "Acquisition worker started.",
                scheduledAtMs = now
            )).copy(
                taskStatus = AcquisitionTaskStatus.RUNNING.name,
                attemptCount = runAttemptCount + 1,
                executionSummary = "Acquisition worker attempt ${runAttemptCount + 1} started.",
                errorMessage = null,
                completedAtMs = null
            )
        )

        if (!platform.isEnabled) {
            db.acquisitionTaskHistoryDao().upsert(
                AcquisitionTaskHistoryEntity(
                    taskId = taskId,
                    workRequestId = id.toString(),
                    uniqueWorkName = uniqueWorkName,
                    platformId = platformId,
                    sessionId = sessionId,
                    triggerType = triggerType,
                    taskStatus = AcquisitionTaskStatus.CANCELLED.name,
                    attemptCount = runAttemptCount + 1,
                    executionSummary = "Skipped ${platform.name}: source disabled by operator.",
                    scheduledAtMs = taskScheduledAtMs,
                    completedAtMs = now
                )
            )
            return Result.success()
        }

        val session = if (sessionId != null) db.observationSessionDao().getById(sessionId) else null
        if (sessionId != null && session == null) {
            // A queued worker whose session has been deleted is stale. Never let it
            // continue as an unscoped acquisition or create orphaned session history.
            db.acquisitionTaskHistoryDao().upsert(
                AcquisitionTaskHistoryEntity(
                    taskId = taskId,
                    workRequestId = id.toString(),
                    uniqueWorkName = uniqueWorkName,
                    platformId = platformId,
                    sessionId = sessionId,
                    triggerType = triggerType,
                    taskStatus = AcquisitionTaskStatus.CANCELLED.name,
                    attemptCount = runAttemptCount + 1,
                    executionSummary = "Skipped ${platform.name}: observation session no longer exists.",
                    scheduledAtMs = taskScheduledAtMs,
                    completedAtMs = now
                )
            )
            return Result.success()
        }
        if (session != null && session.sessionStatus == ObservationSessionStatus.PAUSED.name) {
            db.acquisitionTaskHistoryDao().upsert(
                AcquisitionTaskHistoryEntity(
                    taskId = taskId,
                    workRequestId = id.toString(),
                    uniqueWorkName = uniqueWorkName,
                    platformId = platformId,
                    sessionId = sessionId,
                    triggerType = triggerType,
                    taskStatus = AcquisitionTaskStatus.CANCELLED.name,
                    attemptCount = runAttemptCount + 1,
                    executionSummary = "Skipped ${platform.name} check because observation session ${session.sessionId} is PAUSED.",
                    scheduledAtMs = taskScheduledAtMs,
                    completedAtMs = now
                )
            )
            return Result.success()
        }
        if (session != null &&
            (session.sessionStatus == ObservationSessionStatus.COMPLETED.name ||
                session.sessionStatus == ObservationSessionStatus.CANCELLED.name)
        ) {
            db.acquisitionTaskHistoryDao().upsert(
                AcquisitionTaskHistoryEntity(
                    taskId = taskId,
                    workRequestId = id.toString(),
                    uniqueWorkName = uniqueWorkName,
                    platformId = platformId,
                    sessionId = sessionId,
                    triggerType = triggerType,
                    taskStatus = AcquisitionTaskStatus.CANCELLED.name,
                    attemptCount = runAttemptCount + 1,
                    executionSummary = "Skipped stale work for terminal session ${session.sessionId}.",
                    scheduledAtMs = taskScheduledAtMs,
                    completedAtMs = now
                )
            )
            return Result.success()
        }

        val config = db.sourceConfigDao().getByPlatformId(platformId) ?: SourceConfigEntity(
            platformId = platform.platformId,
            platformCategory = platform.platformCategory,
            integrationMethod = IntegrationMethod.fromRaw(platform.integrationType).id,
            apiEndpointUrl = platform.endpointUrl
        )
        val vault = OmegaCredentialVault(applicationContext)
        val authScheme = AuthScheme.fromRaw(config.authScheme)
        val alias = config.credentialAlias.ifBlank { "cred_${platform.platformId}" }
        val authHeader = vault.buildAuthHeader(alias, authScheme, config.authHeaderName)

        val previousHash = db.connectionTestHistoryDao().getLatestForPlatform(platformId)?.contentHash
        val tester = connectorTesterOverride ?: PlatformConnectorTester()
        val effectiveVerifyData = verifyData && shouldVerifyData(config, platform.endpointUrl)

        val outcome = try {
            tester.executeAcquisitionCheck(
                platform = platform,
                config = config,
                verifyData = effectiveVerifyData,
                authHeader = authHeader,
                previousContentHash = previousHash
            )
        } catch (ce: kotlinx.coroutines.CancellationException) {
            throw ce
        }

        if (isStopped) {
            db.acquisitionTaskHistoryDao().upsert(
                AcquisitionTaskHistoryEntity(
                    taskId = taskId,
                    workRequestId = id.toString(),
                    uniqueWorkName = uniqueWorkName,
                    platformId = platformId,
                    sessionId = sessionId,
                    triggerType = triggerType,
                    taskStatus = AcquisitionTaskStatus.CANCELLED.name,
                    attemptCount = runAttemptCount + 1,
                    executionSummary = "Acquisition worker was stopped before result persistence.",
                    scheduledAtMs = taskScheduledAtMs,
                    completedAtMs = System.currentTimeMillis()
                )
            )
            return Result.success()
        }

        // Re-read after the network request: a pause/stop may have happened while
        // the connector was in flight. Discard the response instead of persisting
        // events or incrementing the session's retrieval counters.
        if (sessionId != null) {
            val latestSession = db.observationSessionDao().getById(sessionId)
            if (latestSession == null || latestSession.sessionStatus != ObservationSessionStatus.ACTIVE.name) {
                db.acquisitionTaskHistoryDao().upsert(
                    AcquisitionTaskHistoryEntity(
                        taskId = taskId,
                        workRequestId = id.toString(),
                        uniqueWorkName = uniqueWorkName,
                        platformId = platformId,
                        sessionId = sessionId,
                        triggerType = triggerType,
                        taskStatus = AcquisitionTaskStatus.CANCELLED.name,
                        attemptCount = runAttemptCount + 1,
                        executionSummary = "Discarded ${platform.name} response because its observation session is no longer ACTIVE.",
                        scheduledAtMs = taskScheduledAtMs,
                        completedAtMs = now
                    )
                )
                return Result.success()
            }
        }

        try {
            persistCheckOutcome(
                db = db,
                platformId = platformId,
                config = config,
                outcome = outcome,
                verifyData = effectiveVerifyData,
                sessionId = sessionId,
                triggerType = triggerType,
                uniqueWorkName = uniqueWorkName,
                workId = id.toString(),
                taskId = taskId,
                taskScheduledAtMs = taskScheduledAtMs,
                attemptNumber = runAttemptCount + 1
            )
        } catch (inactive: InactiveObservationSessionException) {
            db.acquisitionTaskHistoryDao().upsert(
                AcquisitionTaskHistoryEntity(
                    taskId = taskId,
                    workRequestId = id.toString(),
                    uniqueWorkName = uniqueWorkName,
                    platformId = platformId,
                    sessionId = sessionId,
                    triggerType = triggerType,
                    taskStatus = AcquisitionTaskStatus.CANCELLED.name,
                    attemptCount = runAttemptCount + 1,
                    executionSummary = "Discarded ${platform.name} response: ${inactive.message}",
                    errorMessage = inactive.message,
                    scheduledAtMs = taskScheduledAtMs,
                    completedAtMs = System.currentTimeMillis()
                )
            )
            return Result.success()
        }

        val isTransient = outcome.resultingStatus == PlatformConnectionStatus.TEMPORARILY_UNAVAILABLE ||
            (outcome.resultingStatus == PlatformConnectionStatus.ERROR &&
                outcome.failureReason?.contains("IOException", ignoreCase = true) == true)

        val maxRetries = config.retryLimit.coerceIn(0, 5)
        return when {
            isTransient && runAttemptCount < maxRetries -> Result.retry()
            outcome.resultingStatus == PlatformConnectionStatus.ERROR ||
                outcome.resultingStatus == PlatformConnectionStatus.DISCONNECTED ||
                isTransient -> Result.failure()
            else -> Result.success()
        }
    }

    private suspend fun persistCheckOutcome(
        db: OmegaDatabase,
        platformId: String,
        config: SourceConfigEntity,
        outcome: AcquisitionCheckResult,
        verifyData: Boolean,
        sessionId: String?,
        triggerType: String,
        uniqueWorkName: String,
        workId: String,
        taskId: String,
        taskScheduledAtMs: Long,
        attemptNumber: Int
    ) {
        db.withTransaction {
            val now = System.currentTimeMillis()
            val platform = db.platformDao().getById(platformId)
                ?: throw IllegalStateException("Platform '$platformId' was removed before acquisition persistence.")
            val method = IntegrationMethod.fromRaw(config.integrationMethod.ifBlank { platform.integrationType })
            // A worker without an explicit session ID is unscoped. Do not attach
            // its in-flight response to a session created after the request began.
            val activeSession = sessionId?.let { db.observationSessionDao().getById(it) }

            // Validate and persist extracted events before publishing DATA_VERIFIED
            // to the platform row or connection history. A Phase 3 persistence failure
            // must escape before a successful source status is recorded.
            var persistedOutcome = outcome
            var phase3Note = ""
            if (verifyData && outcome.resultingStatus == PlatformConnectionStatus.DATA_VERIFIED) {
                if (outcome.rawPayload.isNullOrBlank()) {
                    persistedOutcome = outcome.copy(
                        resultingStatus = PlatformConnectionStatus.HTTP_REACHABLE,
                        relevantDataRetrieved = false,
                        validationPassed = false,
                        message = "${outcome.message} Extracted payload was empty; data was not accepted.",
                        failureReason = "Verified extraction returned an empty payload."
                    )
                } else {
                    val proc = EventProcessingPipeline(db).processAcquiredPayload(
                        platformId = platformId,
                        acquisitionMethod = method.id,
                        rawPayload = outcome.rawPayload,
                        sourceReference = outcome.sourceReference ?: config.apiEndpointUrl.ifBlank { config.websiteUrl },
                        defaultCategoryId = activeSession?.categoryId ?: VirtualCategory.SCHEDULED_VIRTUAL.id,
                        observedAtMs = now,
                        sessionId = sessionId
                    )
                    phase3Note = " | Phase 3 normalized ${proc.recordsNormalized}/${proc.recordsReceived} (${proc.recordsVerified} verified, ${proc.recordsDuplicated} dup)"
                    val acceptedEventCount = proc.recordsVerified +
                        proc.recordsPartiallyVerified + proc.recordsDuplicated
                    if (acceptedEventCount == 0) {
                        persistedOutcome = outcome.copy(
                            resultingStatus = PlatformConnectionStatus.HTTP_REACHABLE,
                            relevantDataRetrieved = false,
                            validationPassed = false,
                            message = "${outcome.message} No event passed Phase 3 verification; source data remains unverified.",
                            failureReason = proc.errorSummary ?: "No events passed Phase 3 verification."
                        )
                    }
                }
            }

            val isDataVerified = persistedOutcome.resultingStatus == PlatformConnectionStatus.DATA_VERIFIED
            val isReachable = persistedOutcome.websiteReachable || persistedOutcome.endpointReachable

            db.connectionTestHistoryDao().insert(
                ConnectionTestHistoryEntity(
                    testId = "test-${UUID.randomUUID().toString().take(10)}",
                    platformId = platformId,
                    testedMethod = method.id,
                    resultingStatus = persistedOutcome.resultingStatus.name,
                    websiteReachable = persistedOutcome.websiteReachable,
                    endpointReachable = persistedOutcome.endpointReachable,
                    authSucceeded = persistedOutcome.authSucceeded,
                    relevantDataRetrieved = persistedOutcome.relevantDataRetrieved,
                    validationPassed = persistedOutcome.validationPassed,
                    httpCode = persistedOutcome.httpCode,
                    latencyMs = persistedOutcome.latencyMs,
                    contentHash = persistedOutcome.contentHash,
                    extractedSampleCount = persistedOutcome.extractedItemCount,
                    summaryMessage = OmegaCredentialVault.redactForLogs(persistedOutcome.message),
                    failureReason = persistedOutcome.failureReason?.let { OmegaCredentialVault.redactForLogs(it) },
                    testedAtMs = now
                )
            )

            val recentTests = db.connectionTestHistoryDao().getRecentForPlatform(platformId, 10)
            val reliability = if (recentTests.isEmpty()) 0 else {
                val weighted = recentTests.sumOf { t ->
                    when (PlatformConnectionStatus.fromRaw(t.resultingStatus)) {
                        PlatformConnectionStatus.DATA_VERIFIED -> 100
                        PlatformConnectionStatus.HTTP_REACHABLE -> 45
                        PlatformConnectionStatus.TEMPORARILY_UNAVAILABLE -> 25
                        else -> 0
                    }
                }
                (weighted / recentTests.size).coerceIn(0, 100)
            }

            val updatedErrorHistory = if (!isDataVerified) {
                val ts = SimpleDateFormat("HH:mm:ss", Locale.US).format(Date(now))
                val entry = "[$ts] [${persistedOutcome.resultingStatus.name}] ${persistedOutcome.message}"
                if (platform.errorHistory.isBlank()) entry else "$entry\n${platform.errorHistory}".take(2000)
            } else {
                platform.errorHistory
            }

            val updatedAvailability = when {
                isDataVerified -> "VERIFIED_DATA_FEED"
                persistedOutcome.resultingStatus == PlatformConnectionStatus.HTTP_REACHABLE -> "HTTP_REACHABLE_DATA_UNVERIFIED"
                persistedOutcome.resultingStatus == PlatformConnectionStatus.AUTHENTICATION_REQUIRED -> "AUTH_REQUIRED"
                persistedOutcome.resultingStatus == PlatformConnectionStatus.ACCESS_RESTRICTED -> "ACCESS_RESTRICTED"
                method == IntegrationMethod.MANUAL_IMPORT && platform.lastSuccessfulObservationMs == null -> "MANUAL_IMPORT_READY"
                else -> "UNAVAILABLE_OR_ERROR"
            }

            db.platformDao().upsert(
                platform.copy(
                    connectionStatus = persistedOutcome.resultingStatus.name,
                    lastReachabilityCheckMs = if (isReachable) now else platform.lastReachabilityCheckMs,
                    lastAttemptedObservationMs = now,
                    lastSuccessfulObservationMs = if (isDataVerified) now else platform.lastSuccessfulObservationMs,
                    latestError = if (isDataVerified) null else persistedOutcome.failureReason ?: persistedOutcome.message.take(240),
                    errorHistory = updatedErrorHistory,
                    dataAvailability = updatedAvailability,
                    dataQualityScore = if (persistedOutcome.validationPassed) 100 else if (isReachable) 35 else 0,
                    reliabilityScore = reliability,
                    updatedAtMs = now
                )
            )

            db.sourceDiagnosticDao().insert(
                SourceDiagnosticEntity(
                    diagnosticId = "diag-${UUID.randomUUID().toString().take(10)}",
                    platformId = platformId,
                    diagnosticType = if (verifyData) "WORKER_DATA_CHECK" else "WORKER_REACHABILITY",
                    severity = when {
                        isDataVerified -> ActivitySeverity.SUCCESS.name
                        isReachable -> ActivitySeverity.INFO.name
                        else -> ActivitySeverity.WARNING.name
                    },
                    httpCode = persistedOutcome.httpCode,
                    latencyMs = persistedOutcome.latencyMs,
                    payloadFingerprint = persistedOutcome.contentHash,
                    message = persistedOutcome.message + phase3Note,
                    createdAtMs = now
                )
            )

            if (sessionId != null) {
                val session = db.observationSessionDao().getById(sessionId)
                if (session != null && session.sessionStatus == ObservationSessionStatus.ACTIVE.name) {
                    val ts = SimpleDateFormat("HH:mm:ss", Locale.US).format(Date(now))
                    val historyLine = "[$ts] ${persistedOutcome.resultingStatus.name}: ${persistedOutcome.message}"
                    val newHistory = if (session.executionHistory.isBlank()) historyLine
                    else "$historyLine\n${session.executionHistory}".take(2500)
                    db.observationSessionDao().upsert(
                        session.copy(
                            lastActivity = persistedOutcome.message.take(240),
                            lastSuccessfulCheckMs = if (isDataVerified || isReachable) now else session.lastSuccessfulCheckMs,
                            errorInfo = if (isDataVerified || persistedOutcome.resultingStatus == PlatformConnectionStatus.HTTP_REACHABLE) null else persistedOutcome.failureReason ?: persistedOutcome.message,
                            executionHistory = newHistory,
                            checksExecuted = session.checksExecuted + 1,
                            verifiedRetrievals = session.verifiedRetrievals + if (isDataVerified) 1 else 0
                        )
                    )
                }
            }

            val isTransient = persistedOutcome.resultingStatus == PlatformConnectionStatus.TEMPORARILY_UNAVAILABLE ||
                (persistedOutcome.resultingStatus == PlatformConnectionStatus.ERROR &&
                    persistedOutcome.failureReason?.contains("IOException", ignoreCase = true) == true)
            val taskStatus = when {
                isTransient && attemptNumber <= config.retryLimit.coerceIn(0, 5) -> AcquisitionTaskStatus.RETRY_SCHEDULED
                persistedOutcome.resultingStatus == PlatformConnectionStatus.ERROR ||
                    persistedOutcome.resultingStatus == PlatformConnectionStatus.DISCONNECTED ||
                    isTransient -> AcquisitionTaskStatus.FAILED
                else -> AcquisitionTaskStatus.SUCCEEDED
            }

            db.acquisitionTaskHistoryDao().upsert(
                AcquisitionTaskHistoryEntity(
                    taskId = taskId,
                    workRequestId = workId,
                    uniqueWorkName = uniqueWorkName,
                    platformId = platformId,
                    sessionId = sessionId,
                    triggerType = triggerType,
                    taskStatus = taskStatus.name,
                    attemptCount = attemptNumber,
                    executionSummary = OmegaCredentialVault.redactForLogs(persistedOutcome.message),
                    errorMessage = persistedOutcome.failureReason?.let { OmegaCredentialVault.redactForLogs(it) },
                    scheduledAtMs = taskScheduledAtMs,
                    completedAtMs = if (taskStatus == AcquisitionTaskStatus.RETRY_SCHEDULED) null else now
                )
            )

            db.systemActivityDao().insert(
                SystemActivityEntity(
                    activityId = "act-${UUID.randomUUID().toString().take(8)}",
                    activityType = "ACQUISITION_TASK_${taskStatus.name}",
                    platformId = platformId,
                    summary = "${platform.name} ($triggerType): ${persistedOutcome.message}",
                    severity = if (isDataVerified) ActivitySeverity.SUCCESS.name else if (isReachable) ActivitySeverity.INFO.name else ActivitySeverity.WARNING.name,
                    createdAtMs = now
                )
            )
        }
    }

    private fun shouldVerifyData(config: SourceConfigEntity, platformEndpointUrl: String): Boolean {
        return when (IntegrationMethod.fromRaw(config.integrationMethod)) {
            IntegrationMethod.AUTHORIZED_API,
            IntegrationMethod.CUSTOM_PERMITTED_SOURCE -> config.apiEndpointUrl.isNotBlank()
            IntegrationMethod.PERMITTED_WEB_OBSERVATION -> config.allowWebObservation &&
                config.websiteUrl.ifBlank { platformEndpointUrl }.isNotBlank()
            IntegrationMethod.MANUAL_IMPORT -> false
        }
    }

    companion object {
        const val KEY_PLATFORM_ID = "platform_id"
        const val KEY_SESSION_ID = "session_id"
        const val KEY_TRIGGER_TYPE = "trigger_type"
        const val KEY_VERIFY_DATA = "verify_data"
        const val KEY_UNIQUE_WORK_NAME = "unique_work_name"

        @Volatile
        internal var connectorTesterOverride: PlatformConnectorTester? = null
    }
}

/**
 * Reconciles unfinished Room rows against WorkManager's durable state.
 * Missing WorkInfo is deliberately left untouched: WorkManager may have pruned
 * it, and absence alone is not proof that the work failed or was cancelled.
 * Conditional DAO updates make this safe to run repeatedly and alongside workers.
 *
 * @return number of task-history rows whose persisted state changed.
 */
internal suspend fun reconcilePendingAcquisitionTasks(
    db: OmegaDatabase,
    workManager: WorkManager,
    nowMs: Long
): Int = withContext(Dispatchers.IO) {
    val dao = db.acquisitionTaskHistoryDao()
    var changedRows = 0

    // One WorkManager request can have only one current execution. Older builds
    // created multiple unfinished Room rows for retries; close those duplicates
    // and retain the newest row as the authoritative history record.
    val pendingByRequest = dao.getAllPending().groupBy { it.workRequestId }
    for ((workRequestId, pendingRows) in pendingByRequest) {
        val workUuid = try {
            UUID.fromString(workRequestId)
        } catch (_: IllegalArgumentException) {
            continue
        }
        val orderedRows = pendingRows.sortedWith(
            compareByDescending<AcquisitionTaskHistoryEntity> { it.scheduledAtMs }
                .thenByDescending { it.taskId }
        )
        val authoritativeTask = orderedRows.firstOrNull() ?: continue
        for (duplicate in orderedRows.drop(1)) {
            changedRows += dao.completePendingTask(
                taskId = duplicate.taskId,
                status = AcquisitionTaskStatus.CANCELLED.name,
                summary = "Recovered: superseded duplicate unfinished history row for the same WorkManager request.",
                errorMessage = null,
                completedAtMs = nowMs
            )
        }

        val info = try {
            workManager.getWorkInfoById(workUuid).get()
        } catch (cancelled: kotlinx.coroutines.CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            // A transient WorkManager query failure is not evidence of task failure.
            continue
        } ?: continue

        when (info.state) {
            androidx.work.WorkInfo.State.ENQUEUED -> {
                val status = if (info.runAttemptCount > 0) {
                    AcquisitionTaskStatus.RETRY_SCHEDULED
                } else {
                    AcquisitionTaskStatus.ENQUEUED
                }
                val summary = if (info.runAttemptCount > 0) {
                    "Recovered: WorkManager has the task enqueued for another attempt."
                } else {
                    "Recovered: WorkManager confirms the task is still enqueued."
                }
                changedRows += dao.updatePendingTaskState(
                    taskId = authoritativeTask.taskId,
                    status = status.name,
                    summary = summary,
                    errorMessage = null,
                    attemptCount = info.runAttemptCount
                )
            }
            androidx.work.WorkInfo.State.RUNNING -> {
                changedRows += dao.updatePendingTaskState(
                    taskId = authoritativeTask.taskId,
                    status = AcquisitionTaskStatus.RUNNING.name,
                    summary = "Recovered: WorkManager confirms the task is currently running.",
                    errorMessage = null,
                    attemptCount = info.runAttemptCount
                )
            }
            androidx.work.WorkInfo.State.BLOCKED -> {
                changedRows += dao.updatePendingTaskState(
                    taskId = authoritativeTask.taskId,
                    status = AcquisitionTaskStatus.ENQUEUED.name,
                    summary = "Recovered: WorkManager has the task blocked pending prerequisites.",
                    errorMessage = null,
                    attemptCount = info.runAttemptCount
                )
            }
            androidx.work.WorkInfo.State.SUCCEEDED -> {
                changedRows += dao.completePendingTask(
                    taskId = authoritativeTask.taskId,
                    status = AcquisitionTaskStatus.SUCCEEDED.name,
                    summary = "Recovered: WorkManager reports successful completion.",
                    errorMessage = null,
                    completedAtMs = nowMs
                )
            }
            androidx.work.WorkInfo.State.FAILED -> {
                changedRows += dao.completePendingTask(
                    taskId = authoritativeTask.taskId,
                    status = AcquisitionTaskStatus.FAILED.name,
                    summary = "Recovered: WorkManager reports failed execution.",
                    errorMessage = "Worker terminated before task history was finalized.",
                    completedAtMs = nowMs
                )
            }
            androidx.work.WorkInfo.State.CANCELLED -> {
                changedRows += dao.completePendingTask(
                    taskId = authoritativeTask.taskId,
                    status = AcquisitionTaskStatus.CANCELLED.name,
                    summary = "Recovered: WorkManager reports cancelled execution.",
                    errorMessage = null,
                    completedAtMs = nowMs
                )
            }
        }
    }
    changedRows
}
