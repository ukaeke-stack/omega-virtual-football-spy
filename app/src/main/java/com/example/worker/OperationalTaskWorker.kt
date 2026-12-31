package com.example.worker

import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.CoroutineWorker
import androidx.work.Data
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.Constraints
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.example.data.local.AuditTrailEntity
import com.example.data.local.JobExecutionEntity
import com.example.data.local.JobStateTransitionEntity
import com.example.data.local.OmegaDatabase
import com.example.data.model.ActivitySeverity
import com.example.data.model.PlatformConnectionStatus
import com.example.data.model.UserRole
import com.example.data.phase4.HistoricalVaultManager
import com.example.data.phase5.PatternIntelligenceEngine
import com.example.data.phase6.StatisticalIntelligenceEngine
import com.example.data.phase7.CommandOperationType
import com.example.data.phase7.JobStatus
import com.example.data.phase7.OperationalNotificationType
import com.example.data.phase7.OperationalSchedulerService
import com.example.data.phase7.OperationalWorkDispatcher
import com.example.data.phase9.ReportCategory
import com.example.data.phase9.ReportConfiguration
import com.example.data.phase9.ReportLibraryCoordinator
import com.example.data.phase9.ReportOutputFormat
import com.example.data.remote.PlatformConnectorTester
import com.example.data.repository.OmegaAcquisitionCoordinator
import com.example.data.security.OmegaCredentialVault
import com.example.data.security.SourceUrlValidator
import java.io.File
import java.util.UUID
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CancellationException

class WorkManagerOperationalDispatcher(
    private val context: Context
) : OperationalWorkDispatcher {

    override fun schedulePeriodic(
        scheduleId: String,
        uniqueWorkName: String,
        operationType: CommandOperationType,
        platformId: String,
        categoryId: String,
        frequencyMinutes: Int,
        retryLimit: Int,
        backoffSeconds: Int
    ): String {
        val safeMinutes = frequencyMinutes.coerceAtLeast(15).toLong()
        val safeBackoff = backoffSeconds.coerceIn(15, 3600).toLong()
        val input = Data.Builder()
            .putString(OperationalTaskWorker.KEY_SCHEDULE_ID, scheduleId)
            .putString(OperationalTaskWorker.KEY_OPERATION_TYPE, operationType.name)
            .putString(OperationalTaskWorker.KEY_PLATFORM_ID, platformId)
            .putString(OperationalTaskWorker.KEY_CATEGORY_ID, categoryId)
            .putInt(OperationalTaskWorker.KEY_RETRY_LIMIT, retryLimit.coerceIn(0, 5))
            .putString(OperationalTaskWorker.KEY_UNIQUE_WORK_NAME, uniqueWorkName)
            .build()

        val reqBuilder = PeriodicWorkRequestBuilder<OperationalTaskWorker>(safeMinutes, TimeUnit.MINUTES)
            .setInputData(input)
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, safeBackoff, TimeUnit.SECONDS)
            .addTag("omega_operations")
            .addTag("schedule_$scheduleId")

        if (operationType == CommandOperationType.PLATFORM_CONNECTION_DIAGNOSTICS ||
            operationType == CommandOperationType.TRIGGER_EVENT_RETRIEVAL
        ) {
            reqBuilder.setConstraints(
                Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()
            )
        }

        val request = reqBuilder.build()
        WorkManager.getInstance(context.applicationContext)
            .enqueueUniquePeriodicWork(uniqueWorkName, ExistingPeriodicWorkPolicy.UPDATE, request)
        return request.id.toString()
    }

    override fun enqueueOneTime(
        jobId: String,
        uniqueWorkName: String,
        operationType: CommandOperationType,
        platformId: String,
        categoryId: String,
        scheduleId: String?,
        retryLimit: Int,
        backoffSeconds: Int
    ): String {
        val safeBackoff = backoffSeconds.coerceIn(15, 3600).toLong()
        val input = Data.Builder()
            .putString(OperationalTaskWorker.KEY_JOB_ID, jobId)
            .putString(OperationalTaskWorker.KEY_SCHEDULE_ID, scheduleId ?: "")
            .putString(OperationalTaskWorker.KEY_OPERATION_TYPE, operationType.name)
            .putString(OperationalTaskWorker.KEY_PLATFORM_ID, platformId)
            .putString(OperationalTaskWorker.KEY_CATEGORY_ID, categoryId)
            .putInt(OperationalTaskWorker.KEY_RETRY_LIMIT, retryLimit.coerceIn(0, 5))
            .putString(OperationalTaskWorker.KEY_UNIQUE_WORK_NAME, uniqueWorkName)
            .build()

        val reqBuilder = OneTimeWorkRequestBuilder<OperationalTaskWorker>()
            .setInputData(input)
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, safeBackoff, TimeUnit.SECONDS)
            .addTag("omega_operations")
            .addTag("job_$jobId")

        if (operationType == CommandOperationType.PLATFORM_CONNECTION_DIAGNOSTICS ||
            operationType == CommandOperationType.TRIGGER_EVENT_RETRIEVAL
        ) {
            reqBuilder.setConstraints(
                Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()
            )
        }

        val request = reqBuilder.build()

        WorkManager.getInstance(context.applicationContext)
            .enqueueUniqueWork(uniqueWorkName, ExistingWorkPolicy.KEEP, request)
        return request.id.toString()
    }

    override fun cancelUniqueWork(uniqueWorkName: String) {
        WorkManager.getInstance(context.applicationContext).cancelUniqueWork(uniqueWorkName)
    }
}

class OperationalTaskWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val opRaw = inputData.getString(KEY_OPERATION_TYPE) ?: return Result.failure()
        val op = CommandOperationType.fromRaw(opRaw)
        if (!op.schedulable && op != CommandOperationType.MONTE_CARLO_SIMULATION) {
            return Result.failure()
        }

        val platformId = inputData.getString(KEY_PLATFORM_ID)?.takeIf { it.isNotBlank() } ?: "ALL"
        val categoryId = inputData.getString(KEY_CATEGORY_ID)?.takeIf { it.isNotBlank() } ?: "ALL"
        val scheduleId = inputData.getString(KEY_SCHEDULE_ID)?.takeIf { it.isNotBlank() }
        val retryLimit = inputData.getInt(KEY_RETRY_LIMIT, 2).coerceIn(0, 5)
        val uniqueWorkName = inputData.getString(KEY_UNIQUE_WORK_NAME) ?: "omega_op_$opRaw"

        val db = OmegaDatabase.getInstance(applicationContext)
        val schedulerService = OperationalSchedulerService(db, WorkManagerOperationalDispatcher(applicationContext))
        val now = System.currentTimeMillis()
        val existingJobId = inputData.getString(KEY_JOB_ID)?.takeIf { it.isNotBlank() }
        val jobId = existingJobId ?: "job-${UUID.randomUUID().toString().take(12)}"
        val auditRef = "aud-${UUID.randomUUID().toString().take(12)}"

        var job = db.jobExecutionDao().getById(jobId)
        if (job == null) {
            job = JobExecutionEntity(
                jobId = jobId,
                scheduleId = scheduleId,
                workRequestId = id.toString(),
                uniqueWorkName = uniqueWorkName,
                originalCommand = "SCHEDULED: ${op.label} ($platformId / $categoryId)",
                normalizedCommand = "scheduled ${op.name.lowercase()} $platformId $categoryId",
                responsibleUid = "workmanager-scheduler",
                responsibleRole = UserRole.ANALYST.wireValue,
                operationType = op.name,
                riskLevel = op.riskLevel.name,
                paramsJson = org.json.JSONObject().apply {
                    put("platformId", platformId)
                    put("categoryId", categoryId)
                }.toString(),
                targetPlatform = platformId,
                targetCategory = categoryId,
                dedupKey = "$uniqueWorkName:$jobId",
                currentStatus = JobStatus.QUEUED.name,
                progressPercent = 0,
                progressLabel = "Queued by WorkManager",
                retryCount = runAttemptCount,
                maxRetries = retryLimit,
                auditRef = auditRef,
                createdAtMs = now,
                updatedAtMs = now
            )
            db.jobExecutionDao().insert(job)
            appendTransition(db, jobId, null, JobStatus.QUEUED, "Created by WorkManager worker")
        }

        if (isStopped || job.currentStatus == JobStatus.CANCEL_REQUESTED.name || job.currentStatus == JobStatus.CANCELLED.name) {
            val cancelled = job.copy(
                currentStatus = JobStatus.CANCELLED.name,
                progressLabel = "Cancelled",
                completedAtMs = System.currentTimeMillis(),
                updatedAtMs = System.currentTimeMillis()
            )
            db.jobExecutionDao().update(cancelled)
            appendTransition(db, jobId, JobStatus.fromRaw(job.currentStatus), JobStatus.CANCELLED, "WorkManager worker stopped/cancelled")
            return Result.success()
        }

        val startedMs = System.currentTimeMillis()
        job = job.copy(
            workRequestId = id.toString(),
            currentStatus = JobStatus.RUNNING.name,
            progressPercent = 25,
            progressLabel = "Executing ${op.label}...",
            retryCount = runAttemptCount,
            startedAtMs = job.startedAtMs ?: startedMs,
            updatedAtMs = startedMs
        )
        db.jobExecutionDao().update(job)
        appendTransition(db, jobId, JobStatus.QUEUED, JobStatus.RUNNING, "Worker attempt #${runAttemptCount + 1} started")

        return try {
            val summary = executeOperation(db, op, platformId, categoryId)
            val completedMs = System.currentTimeMillis()
            if (isStopped) {
                db.jobExecutionDao().update(
                    job.copy(
                        currentStatus = JobStatus.CANCELLED.name,
                        progressLabel = "Cancelled before commit",
                        completedAtMs = completedMs,
                        updatedAtMs = completedMs
                    )
                )
                appendTransition(db, jobId, JobStatus.RUNNING, JobStatus.CANCELLED, "Cancelled during execution")
                return Result.success()
            }

            db.jobExecutionDao().update(
                job.copy(
                    currentStatus = JobStatus.COMPLETED.name,
                    progressPercent = 100,
                    progressLabel = "Completed",
                    resultSummary = summary,
                    errorDetails = null,
                    completedAtMs = completedMs,
                    updatedAtMs = completedMs
                )
            )
            appendTransition(db, jobId, JobStatus.RUNNING, JobStatus.COMPLETED, summary.take(180))
            db.auditTrailDao().append(
                AuditTrailEntity(
                    auditId = "aud-${UUID.randomUUID().toString().take(12)}",
                    actorUid = "workmanager-scheduler",
                    actorRole = UserRole.ANALYST.wireValue,
                    action = "SCHEDULED_JOB_COMPLETED",
                    targetType = "JOB_EXECUTION",
                    targetId = jobId,
                    outcome = "COMPLETED",
                    details = "${op.name}: ${summary.take(240)}",
                    createdAtMs = completedMs
                )
            )
            if (scheduleId != null) {
                schedulerService.recordScheduleRunOutcome(scheduleId, JobStatus.COMPLETED, null)
            }
            OperationalSchedulerService.emitDeduplicatedNotification(
                db = db,
                dedupKey = "JOB_DONE:${op.name}:$platformId",
                type = OperationalNotificationType.JOB_COMPLETED,
                severity = ActivitySeverity.SUCCESS,
                title = "${op.label} Completed",
                message = summary.take(220),
                relatedJobId = jobId,
                relatedScheduleId = scheduleId,
                platformId = platformId.takeIf { it != "ALL" && it != "UNSPECIFIED" }
            )
            Result.success()
        } catch (ce: CancellationException) {
            val endMs = System.currentTimeMillis()
            db.jobExecutionDao().update(
                job.copy(
                    currentStatus = JobStatus.CANCELLED.name,
                    progressLabel = "Cancelled",
                    completedAtMs = endMs,
                    updatedAtMs = endMs
                )
            )
            appendTransition(db, jobId, JobStatus.RUNNING, JobStatus.CANCELLED, "Coroutine cancelled")
            throw ce
        } catch (e: Exception) {
            val endMs = System.currentTimeMillis()
            val errMsg = OmegaCredentialVault.redactForLogs(e.localizedMessage ?: e.javaClass.simpleName)
            val shouldRetry = runAttemptCount < retryLimit
            db.jobExecutionDao().update(
                job.copy(
                    currentStatus = if (shouldRetry) JobStatus.QUEUED.name else JobStatus.FAILED.name,
                    progressLabel = if (shouldRetry) "Retry scheduled (${runAttemptCount + 1}/$retryLimit)" else "Failed",
                    errorDetails = errMsg,
                    completedAtMs = if (shouldRetry) null else endMs,
                    updatedAtMs = endMs
                )
            )
            appendTransition(
                db, jobId, JobStatus.RUNNING,
                if (shouldRetry) JobStatus.QUEUED else JobStatus.FAILED,
                errMsg.take(180)
            )
            if (!shouldRetry) {
                if (scheduleId != null) {
                    schedulerService.recordScheduleRunOutcome(scheduleId, JobStatus.FAILED, errMsg)
                }
                OperationalSchedulerService.emitDeduplicatedNotification(
                    db = db,
                    dedupKey = "JOB_FAIL:${op.name}:$platformId",
                    type = OperationalNotificationType.JOB_FAILED,
                    severity = ActivitySeverity.ERROR,
                    title = "${op.label} Failed",
                    message = errMsg.take(220),
                    relatedJobId = jobId,
                    relatedScheduleId = scheduleId,
                    platformId = platformId.takeIf { it != "ALL" && it != "UNSPECIFIED" }
                )
            }
            if (shouldRetry) Result.retry() else Result.failure()
        }
    }

    private suspend fun executeOperation(
        db: OmegaDatabase,
        op: CommandOperationType,
        platformId: String,
        categoryId: String
    ): String {
        val platFilter = platformId.takeIf { it != "ALL" && it != "UNSPECIFIED" }
        val catFilter = categoryId.takeIf { it != "ALL" && it != "UNSPECIFIED" }
        return when (op) {
            CommandOperationType.PLATFORM_CONNECTION_DIAGNOSTICS,
            CommandOperationType.TRIGGER_EVENT_RETRIEVAL -> {
                val verifyData = op == CommandOperationType.TRIGGER_EVENT_RETRIEVAL
                val targets = if (platFilter != null) listOfNotNull(db.platformDao().getById(platFilter))
                else db.platformDao().getAll()
                val coordinator = OmegaAcquisitionCoordinator(
                    localDb = db,
                    connectorTester = PlatformConnectorTester(),
                    credentialVault = OmegaCredentialVault(applicationContext),
                    scheduler = OmegaWorkScheduler(applicationContext),
                    urlValidator = SourceUrlValidator()
                )
                val notes = targets.map { p ->
                    val status = PlatformConnectionStatus.fromRaw(p.connectionStatus)
                    val cfg = db.sourceConfigDao().getByPlatformId(p.platformId)
                    if (status == PlatformConnectionStatus.NOT_CONFIGURED &&
                        cfg?.apiEndpointUrl.isNullOrBlank() && cfg?.websiteUrl.isNullOrBlank()
                    ) {
                        "${p.name}: NOT_CONFIGURED"
                    } else {
                        val res = coordinator.executeConnectionCheck(
                            platformId = p.platformId,
                            verifyData = verifyData,
                            actorUid = "workmanager-scheduler",
                            actorRole = UserRole.ANALYST
                        ) { _, _, _, _, _ -> }
                        res.fold(
                            onSuccess = { "${it.name}: ${PlatformConnectionStatus.fromRaw(it.connectionStatus).name}" },
                            onFailure = { "${p.name}: ERROR (${it.localizedMessage})" }
                        )
                    }
                }
                "Checked ${targets.size} platform(s): ${notes.joinToString(" | ")}"
            }

            CommandOperationType.HISTORICAL_INTEGRITY_CHECK -> {
                val report = HistoricalVaultManager.runIntegrityCheck(db)
                if (report.conflictingSourceCount > 0 || report.chronologicalAnomalyCount > 0) {
                    OperationalSchedulerService.emitDeduplicatedNotification(
                        db = db,
                        dedupKey = "DATA_INTEGRITY_ISSUE",
                        type = OperationalNotificationType.CRITICAL_DATA_INTEGRITY,
                        severity = ActivitySeverity.WARNING,
                        title = "Historical Integrity Warnings",
                        message = "Checked ${report.totalRecordsChecked} records: ${report.conflictingSourceCount} conflicting, ${report.chronologicalAnomalyCount} chronological anomalies."
                    )
                }
                "Integrity check [${report.status}]: ${report.totalRecordsChecked} records checked, ${report.missingObservationsCount} missing obs, ${report.conflictingSourceCount} conflicts."
            }

            CommandOperationType.RUN_PATTERN_ANALYSIS -> {
                val res = PatternIntelligenceEngine(db).runAnalysis(
                    scopeType = "SCHEDULED_RUN",
                    platformFilter = platFilter,
                    categoryFilter = catFilter,
                    actorUid = "workmanager-scheduler",
                    actorRole = UserRole.ANALYST.wireValue
                ).getOrThrow()
                "Pattern analysis [${res.executionStatus}]: ${res.patternsGenerated} patterns, ${res.anomaliesFlagged} anomalies from ${res.recordsEligible} records."
            }

            CommandOperationType.RUN_STATISTICAL_ANALYSIS -> {
                val res = StatisticalIntelligenceEngine(db).runFullStatisticalAnalysis(
                    platformFilter = platFilter,
                    categoryFilter = catFilter,
                    actorUid = "workmanager-scheduler",
                    actorRole = UserRole.ANALYST.wireValue
                ).getOrThrow()
                "Statistical analysis [${res.executionStatus}]: ${res.recordsEligible} records, reliability=${res.reliabilityRating}."
            }

            CommandOperationType.EXPORT_HISTORICAL_CSV,
            CommandOperationType.EXPORT_HISTORICAL_JSON -> {
                val fmt = if (op == CommandOperationType.EXPORT_HISTORICAL_JSON) "JSON" else "CSV"
                val exp = HistoricalVaultManager.exportHistoricalData(
                    db = db,
                    format = fmt,
                    filterPlatform = platFilter,
                    filterCategory = catFilter,
                    startDateMs = null,
                    endDateMs = null
                )
                "Export $fmt [${exp.jobStatus}]: ${exp.recordsExported} records -> ${exp.filePathOrSummary}"
            }

            CommandOperationType.REPORT_GENERATE_COMPREHENSIVE,
            CommandOperationType.REPORT_WEEKLY_SUMMARY,
            CommandOperationType.REPORT_GENERATE_COVERAGE,
            CommandOperationType.REPORT_GENERATE_STATISTICAL,
            CommandOperationType.REPORT_DATA_QUALITY_FINDINGS,
            CommandOperationType.REPORT_COMPARE_CROSS_PLATFORM_COVERAGE -> {
                val reportCoordinator = ReportLibraryCoordinator(
                    db = db,
                    exportDirectoryProvider = { File(applicationContext.filesDir, "omega_reports") }
                )
                val cat = when (op) {
                    CommandOperationType.REPORT_GENERATE_COVERAGE -> ReportCategory.PLATFORM_COVERAGE
                    CommandOperationType.REPORT_GENERATE_STATISTICAL -> ReportCategory.STATISTICAL_INTELLIGENCE
                    CommandOperationType.REPORT_DATA_QUALITY_FINDINGS -> ReportCategory.DATA_QUALITY_INTEGRITY
                    CommandOperationType.REPORT_COMPARE_CROSS_PLATFORM_COVERAGE -> ReportCategory.CROSS_PLATFORM_INTELLIGENCE
                    else -> ReportCategory.COMPREHENSIVE_INTELLIGENCE
                }
                val weekWindowStart = if (op == CommandOperationType.REPORT_WEEKLY_SUMMARY) {
                    System.currentTimeMillis() - 7L * 86_400_000L
                } else null
                val cfg = ReportConfiguration(
                    title = "Scheduled ${cat.label}",
                    reportCategory = cat,
                    platformFilter = platFilter,
                    categoryFilter = catFilter,
                    startDateMs = weekWindowStart,
                    outputFormat = ReportOutputFormat.PDF
                )
                val res = reportCoordinator.generateAndPersistReport(
                    config = cfg,
                    actorUid = "workmanager-scheduler",
                    actorRole = UserRole.ANALYST,
                    alsoExportFormat = ReportOutputFormat.JSON
                ).getOrThrow()
                val ver = res.first
                val exp = res.second
                "Scheduled report [${ver.status}] v${ver.versionNumber}: ${ver.title} (fp=${ver.datasetFingerprint.take(10)}, export=${exp?.exportStatus ?: "NONE"})"
            }

            else -> throw UnsupportedOperationException("Unsupported worker operation: ${op.name}")
        }
    }

    private suspend fun appendTransition(
        db: OmegaDatabase,
        jobId: String,
        from: JobStatus?,
        to: JobStatus,
        reason: String
    ) {
        db.jobStateTransitionDao().append(
            JobStateTransitionEntity(
                transitionId = "tr-${UUID.randomUUID().toString().take(12)}",
                jobId = jobId,
                fromState = from?.name,
                toState = to.name,
                reason = reason,
                actorUid = "workmanager-scheduler",
                actorRole = UserRole.ANALYST.wireValue,
                transitionedAtMs = System.currentTimeMillis()
            )
        )
    }

    companion object {
        const val KEY_JOB_ID = "job_id"
        const val KEY_SCHEDULE_ID = "schedule_id"
        const val KEY_OPERATION_TYPE = "operation_type"
        const val KEY_PLATFORM_ID = "platform_id"
        const val KEY_CATEGORY_ID = "category_id"
        const val KEY_RETRY_LIMIT = "retry_limit"
        const val KEY_UNIQUE_WORK_NAME = "unique_work_name"
    }
}
