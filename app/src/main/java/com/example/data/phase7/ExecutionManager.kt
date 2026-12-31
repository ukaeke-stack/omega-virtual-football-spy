package com.example.data.phase7

import androidx.room.withTransaction
import com.example.data.local.AuditTrailEntity
import com.example.data.local.CommandConfirmationEntity
import com.example.data.local.CommandExecutionRecordEntity
import com.example.data.local.JobExecutionEntity
import com.example.data.local.JobStateTransitionEntity
import com.example.data.local.OmegaDatabase
import com.example.data.local.SystemActivityEntity
import com.example.data.model.ActivitySeverity
import com.example.data.model.EventVerificationStatus
import com.example.data.model.PlatformConnectionStatus
import com.example.data.model.UserRole
import com.example.data.phase4.HistoricalVaultManager
import com.example.data.phase5.PatternIntelligenceEngine
import com.example.data.phase6.StatisticalIntelligenceEngine
import com.example.data.phase8.CrossPlatformIntelligenceCoordinator
import com.example.data.phase8.MatchReviewStatus
import com.example.data.phase8.Phase8Utils
import com.example.data.phase9.ReportCategory
import com.example.data.phase9.ReportConfiguration
import com.example.data.phase9.ReportLibraryCoordinator
import com.example.data.phase9.ReportOutputFormat
import com.example.data.phase10.ModelAlgorithmSpec
import com.example.data.phase10.ModelGovernanceCoordinator
import com.example.data.phase10.SplitStrategy
import com.example.data.repository.OmegaAcquisitionCoordinator
import java.io.File
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

class ExecutionManager(
    private val db: OmegaDatabase,
    private val acquisitionCoordinator: OmegaAcquisitionCoordinator,
    private val patternEngine: PatternIntelligenceEngine,
    private val statisticalEngine: StatisticalIntelligenceEngine,
    private val schedulerService: OperationalSchedulerService,
    private val workDispatcher: OperationalWorkDispatcher,
    private val crossPlatformCoordinator: CrossPlatformIntelligenceCoordinator = CrossPlatformIntelligenceCoordinator(db, statisticalEngine),
    private val reportCoordinator: ReportLibraryCoordinator = ReportLibraryCoordinator(
        db = db,
        exportDirectoryProvider = { File(System.getProperty("java.io.tmpdir") ?: ".", "omega_reports") }
    ),
    private val modelCoordinator: ModelGovernanceCoordinator = ModelGovernanceCoordinator(
        db = db,
        artifactDirProvider = { File(System.getProperty("java.io.tmpdir") ?: ".", "omega_models") }
    ),
    private val onClearLegacyHistory: suspend (String) -> Unit = { uid ->
        db.commandLogDao().clearForUser(uid)
    }
) {
    private val submitMutex = Mutex()
    private val cancellationFlags = ConcurrentHashMap<String, Boolean>()

    companion object {
        const val CONFIRMATION_TTL_MS = 15 * 60 * 1000L // 15 minutes
        const val STALE_JOB_TIMEOUT_MS = 30 * 60 * 1000L // 30 minutes
    }

    suspend fun recoverStaleState() {
        val now = System.currentTimeMillis()
        val staleJobs = db.jobExecutionDao().getStaleActiveJobs(now - STALE_JOB_TIMEOUT_MS)
        for (job in staleJobs) {
            val from = JobStatus.fromRaw(job.currentStatus)
            if (from.canTransitionTo(JobStatus.EXPIRED)) {
                db.withTransaction {
                    db.jobExecutionDao().update(
                        job.copy(
                            currentStatus = JobStatus.EXPIRED.name,
                            progressLabel = "Expired (stale >30m)",
                            errorDetails = job.errorDetails ?: "Job exceeded active timeout without heartbeat.",
                            completedAtMs = now,
                            updatedAtMs = now
                        )
                    )
                    db.jobStateTransitionDao().append(
                        JobStateTransitionEntity(
                            transitionId = "tr-${UUID.randomUUID().toString().take(12)}",
                            jobId = job.jobId,
                            fromState = from.name,
                            toState = JobStatus.EXPIRED.name,
                            reason = "Recovered stale job on startup/refresh",
                            actorUid = "system-recovery",
                            actorRole = UserRole.SUPER_ADMINISTRATOR.wireValue,
                            transitionedAtMs = now
                        )
                    )
                }
            }
        }

        val pendingConfirmations = db.commandConfirmationDao().getPending()
        for (c in pendingConfirmations) {
            if (c.expiresAtMs < now) {
                db.withTransaction {
                    db.commandConfirmationDao().update(
                        c.copy(
                            status = ConfirmationStatus.EXPIRED.name,
                            decidedAtMs = now,
                            decisionNotes = "Confirmation request expired before operator approval."
                        )
                    )
                    db.commandExecutionRecordDao().getById(c.executionId)?.let { existing ->
                        if (existing.executionStatus == "CONFIRMATION_REQUIRED") {
                            db.commandExecutionRecordDao().update(
                                existing.copy(
                                    executionStatus = "EXPIRED",
                                    resultSummary = "Confirmation request expired before operator approval.",
                                    completedAtMs = now
                                )
                            )
                        }
                    }
                }
            }
        }
    }

    suspend fun submitCommand(
        rawInput: String,
        actorUid: String,
        actorRole: UserRole
    ): CommandExecutionOutcomeP7 {
        val startMs = System.currentTimeMillis()
        val platforms = db.platformDao().getAll()
        val intent = CommandSafetyPipeline.parseAndClassify(rawInput, platforms)
        val executionId = "exec-${UUID.randomUUID().toString().take(12)}"
        val auditRef = "aud-${UUID.randomUUID().toString().take(12)}"

        // 1. Validation & safety rejections
        if (intent.operationType in setOf(
                CommandOperationType.EMPTY_INPUT,
                CommandOperationType.OVERSIZED_INPUT,
                CommandOperationType.INJECTION_BLOCKED,
                CommandOperationType.PRIVILEGE_ESCALATION_BLOCKED,
                CommandOperationType.PROHIBITED_BETTING_OR_PREDICTION
            )
        ) {
            val summary = intent.validationError ?: "Command rejected by safety policy."
            val endMs = System.currentTimeMillis()
            persistCommandRecord(
                executionId = executionId,
                intent = intent,
                actorUid = actorUid,
                actorRole = actorRole,
                status = if (intent.operationType == CommandOperationType.PRIVILEGE_ESCALATION_BLOCKED ||
                    intent.operationType == CommandOperationType.INJECTION_BLOCKED
                ) "DENIED" else "INVALID",
                resultSummary = summary,
                errorDetails = intent.validationError,
                limitations = intent.explanation.ifBlank { "OMEGA executes only approved, safe, non-predictive operations." },
                sourceRefs = "policy:${intent.operationType.name.lowercase()}",
                durationMs = endMs - startMs,
                auditRef = auditRef,
                createdAtMs = startMs,
                completedAtMs = endMs
            )
            return CommandExecutionOutcomeP7(
                executionId = executionId,
                operationType = intent.operationType,
                riskLevel = intent.operationType.riskLevel,
                executionStatus = if (intent.operationType == CommandOperationType.PRIVILEGE_ESCALATION_BLOCKED ||
                    intent.operationType == CommandOperationType.INJECTION_BLOCKED
                ) "DENIED" else "INVALID",
                resultSummary = summary,
                errorDetails = intent.validationError,
                limitations = intent.explanation,
                sourceReferences = "policy:${intent.operationType.name.lowercase()}",
                durationMs = endMs - startMs,
                auditRef = auditRef
            )
        }

        // 2. Unsupported command handling (never misroute!)
        if (intent.operationType == CommandOperationType.UNSUPPORTED) {
            val endMs = System.currentTimeMillis()
            persistCommandRecord(
                executionId = executionId,
                intent = intent,
                actorUid = actorUid,
                actorRole = actorRole,
                status = "UNSUPPORTED",
                resultSummary = intent.explanation,
                errorDetails = null,
                limitations = "No operation was executed. Rephrase using a supported OMEGA workflow or select a template chip.",
                sourceRefs = "classifier:unsupported",
                durationMs = endMs - startMs,
                auditRef = auditRef,
                createdAtMs = startMs,
                completedAtMs = endMs
            )
            return CommandExecutionOutcomeP7(
                executionId = executionId,
                operationType = CommandOperationType.UNSUPPORTED,
                riskLevel = CommandRiskLevel.READ_ONLY,
                executionStatus = "UNSUPPORTED",
                resultSummary = intent.explanation,
                limitations = "No operation was executed.",
                sourceReferences = "classifier:unsupported",
                durationMs = endMs - startMs,
                auditRef = auditRef
            )
        }

        // 3. Role-based permission enforcement (service layer, not just UI!)
        if (!CommandSafetyPipeline.isRoleAuthorized(actorRole, intent.operationType)) {
            val err = "Access Denied: Role '${actorRole.label}' cannot execute '${intent.operationType.label}'. Requires '${intent.operationType.requiredRole.label}' or higher."
            val endMs = System.currentTimeMillis()
            persistCommandRecord(
                executionId = executionId,
                intent = intent,
                actorUid = actorUid,
                actorRole = actorRole,
                status = "DENIED",
                resultSummary = err,
                errorDetails = err,
                limitations = "Permissions are enforced by the Execution Manager regardless of UI state.",
                sourceRefs = "rbac:denied:${intent.operationType.requiredRole.wireValue}",
                durationMs = endMs - startMs,
                auditRef = auditRef,
                createdAtMs = startMs,
                completedAtMs = endMs
            )
            return CommandExecutionOutcomeP7(
                executionId = executionId,
                operationType = intent.operationType,
                riskLevel = intent.operationType.riskLevel,
                executionStatus = "DENIED",
                resultSummary = err,
                errorDetails = err,
                sourceReferences = "rbac:denied",
                durationMs = endMs - startMs,
                auditRef = auditRef
            )
        }

        // 4. Parameter validation
        if (!intent.validationError.isNullOrBlank()) {
            val endMs = System.currentTimeMillis()
            persistCommandRecord(
                executionId = executionId,
                intent = intent,
                actorUid = actorUid,
                actorRole = actorRole,
                status = "INVALID",
                resultSummary = intent.validationError,
                errorDetails = intent.validationError,
                limitations = "Correct the command parameters and re-submit.",
                sourceRefs = "validation:failed",
                durationMs = endMs - startMs,
                auditRef = auditRef,
                createdAtMs = startMs,
                completedAtMs = endMs
            )
            return CommandExecutionOutcomeP7(
                executionId = executionId,
                operationType = intent.operationType,
                riskLevel = intent.operationType.riskLevel,
                executionStatus = "INVALID",
                resultSummary = intent.validationError,
                errorDetails = intent.validationError,
                sourceReferences = "validation:failed",
                durationMs = endMs - startMs,
                auditRef = auditRef
            )
        }

        // 5. Explicit confirmation gate for DESTRUCTIVE_OR_IRREVERSIBLE operations
        if (intent.operationType.requiresExplicitConfirmation) {
            val confirmId = "cfm-${UUID.randomUUID().toString().take(10)}"
            val now = System.currentTimeMillis()
            val summary = "Confirmation required (${intent.operationType.riskLevel.label}): ${intent.impactSummary.ifBlank { intent.operationType.label }}"
            db.withTransaction {
                db.commandConfirmationDao().insert(
                    CommandConfirmationEntity(
                        confirmationId = confirmId,
                        executionId = executionId,
                        operationType = intent.operationType.name,
                        riskLevel = intent.operationType.riskLevel.name,
                        originalCommand = intent.originalCommand,
                        normalizedCommand = intent.normalizedCommand,
                        paramsJson = intent.paramsJson,
                        targetPlatform = intent.targetPlatform,
                        targetCategory = intent.targetCategory,
                        impactSummary = intent.impactSummary.ifBlank { intent.operationType.label },
                        status = ConfirmationStatus.PENDING.name,
                        requestedByUid = actorUid,
                        requestedByRole = actorRole.wireValue,
                        requestedAtMs = now,
                        expiresAtMs = now + CONFIRMATION_TTL_MS
                    )
                )
                persistCommandRecordInternal(
                    executionId = executionId,
                    intent = intent,
                    actorUid = actorUid,
                    actorRole = actorRole,
                    status = "CONFIRMATION_REQUIRED",
                    confirmationId = confirmId,
                    resultSummary = summary,
                    limitations = "Explicit operator approval required within 15 minutes before execution.",
                    sourceRefs = "confirmation:$confirmId",
                    durationMs = now - startMs,
                    auditRef = auditRef,
                    createdAtMs = startMs,
                    completedAtMs = now
                )
            }
            return CommandExecutionOutcomeP7(
                executionId = executionId,
                operationType = intent.operationType,
                riskLevel = intent.operationType.riskLevel,
                executionStatus = "CONFIRMATION_REQUIRED",
                confirmationId = confirmId,
                resultSummary = summary,
                limitations = "Explicit operator approval required.",
                sourceReferences = "confirmation:$confirmId",
                durationMs = now - startMs,
                auditRef = auditRef
            )
        }

        // 6. Execute approved operation (with duplicate-submission prevention for jobs)
        return if (intent.operationType.createsJob) {
            executeTrackedJob(executionId, intent, actorUid, actorRole, auditRef, startMs)
        } else {
            executeReadOrImmediate(executionId, intent, actorUid, actorRole, auditRef, startMs, confirmationId = null)
        }
    }

    suspend fun decideConfirmation(
        confirmationId: String,
        approved: Boolean,
        decisionNotes: String,
        actorUid: String,
        actorRole: UserRole
    ): Result<CommandExecutionOutcomeP7> {
        val cfm = db.commandConfirmationDao().getById(confirmationId)
            ?: return Result.failure(IllegalArgumentException("Confirmation '$confirmationId' not found."))
        val now = System.currentTimeMillis()
        if (cfm.status != ConfirmationStatus.PENDING.name) {
            return Result.failure(IllegalStateException("Confirmation is already ${cfm.status}."))
        }
        if (cfm.expiresAtMs < now) {
            db.withTransaction {
                db.commandConfirmationDao().update(
                    cfm.copy(status = ConfirmationStatus.EXPIRED.name, decidedAtMs = now, decisionNotes = "Expired")
                )
                db.commandExecutionRecordDao().getById(cfm.executionId)?.let { existing ->
                    if (existing.executionStatus == "CONFIRMATION_REQUIRED") {
                        db.commandExecutionRecordDao().update(
                            existing.copy(
                                executionStatus = "EXPIRED",
                                resultSummary = "Confirmation request expired before operator approval.",
                                completedAtMs = now
                            )
                        )
                    }
                }
            }
            return Result.failure(IllegalStateException("Confirmation request has expired."))
        }

        val op = CommandOperationType.fromRaw(cfm.operationType)
        if (!CommandSafetyPipeline.isRoleAuthorized(actorRole, op)) {
            return Result.failure(
                SecurityException("Role '${actorRole.label}' cannot approve '${op.label}'. Requires '${op.requiredRole.label}'.")
            )
        }

        val auditRef = "aud-${UUID.randomUUID().toString().take(12)}"
        if (!approved) {
            db.withTransaction {
                db.commandConfirmationDao().update(
                    cfm.copy(
                        status = ConfirmationStatus.REJECTED.name,
                        decidedByUid = actorUid,
                        decidedByRole = actorRole.wireValue,
                        decisionNotes = decisionNotes.ifBlank { "Rejected by operator" },
                        decidedAtMs = now
                    )
                )
                db.commandExecutionRecordDao().getById(cfm.executionId)?.let { existing ->
                    db.commandExecutionRecordDao().update(
                        existing.copy(
                            executionStatus = "CANCELLED",
                            resultSummary = "Confirmation rejected by ${actorRole.label}: ${decisionNotes.ifBlank { "No notes" }}",
                            completedAtMs = now
                        )
                    )
                }
                db.auditTrailDao().append(
                    AuditTrailEntity(
                        auditId = auditRef,
                        actorUid = actorUid,
                        actorRole = actorRole.wireValue,
                        action = "COMMAND_CONFIRMATION_REJECTED",
                        targetType = "COMMAND_CONFIRMATION",
                        targetId = confirmationId,
                        outcome = "REJECTED",
                        details = "${op.name}: ${decisionNotes.ifBlank { "Rejected" }}",
                        createdAtMs = now
                    )
                )
            }
            return Result.success(
                CommandExecutionOutcomeP7(
                    executionId = cfm.executionId,
                    operationType = op,
                    riskLevel = CommandRiskLevel.fromRaw(cfm.riskLevel),
                    executionStatus = "CANCELLED",
                    confirmationId = confirmationId,
                    resultSummary = "Operation cancelled after confirmation rejection.",
                    auditRef = auditRef
                )
            )
        }

        // Approved — execute inside audited flow
        db.commandConfirmationDao().update(
            cfm.copy(
                status = ConfirmationStatus.APPROVED.name,
                decidedByUid = actorUid,
                decidedByRole = actorRole.wireValue,
                decisionNotes = decisionNotes.ifBlank { "Approved by operator" },
                decidedAtMs = now
            )
        )
        db.auditTrailDao().append(
            AuditTrailEntity(
                auditId = auditRef,
                actorUid = actorUid,
                actorRole = actorRole.wireValue,
                action = "COMMAND_CONFIRMATION_APPROVED",
                targetType = "COMMAND_CONFIRMATION",
                targetId = confirmationId,
                outcome = "APPROVED",
                details = "${op.name}: ${decisionNotes.ifBlank { "Approved" }}",
                createdAtMs = now
            )
        )
        val intent = CommandSafetyPipeline.parseAndClassify(cfm.originalCommand, db.platformDao().getAll())
        val execAuditRef = "aud-${UUID.randomUUID().toString().take(12)}"
        val execId = "exec-${UUID.randomUUID().toString().take(12)}"
        val outcome = if (op.createsJob) {
            executeTrackedJob(
                executionId = execId,
                intent = intent,
                actorUid = actorUid,
                actorRole = actorRole,
                auditRef = execAuditRef,
                startMs = now
            )
        } else {
            executeReadOrImmediate(
                executionId = execId,
                intent = intent,
                actorUid = actorUid,
                actorRole = actorRole,
                auditRef = execAuditRef,
                startMs = now,
                confirmationId = confirmationId
            )
        }
        val finishedAtMs = System.currentTimeMillis()
        db.commandExecutionRecordDao().getById(cfm.executionId)?.let { existing ->
            db.commandExecutionRecordDao().update(
                existing.copy(
                    executionStatus = outcome.executionStatus,
                    jobId = outcome.jobId ?: existing.jobId,
                    resultSummary = "Approved & ${outcome.executionStatus.lowercase()}: ${outcome.resultSummary}",
                    errorDetails = outcome.errorDetails,
                    completedAtMs = finishedAtMs
                )
            )
        }
        return Result.success(outcome)
    }

    suspend fun requestCancelJob(
        jobId: String,
        actorUid: String,
        actorRole: UserRole
    ): Result<JobExecutionEntity> {
        if (!actorRole.canOperateObservations()) {
            return Result.failure(SecurityException("Role '${actorRole.label}' cannot cancel operational jobs."))
        }
        val job = db.jobExecutionDao().getById(jobId)
            ?: return Result.failure(IllegalArgumentException("Job '$jobId' not found."))
        val current = JobStatus.fromRaw(job.currentStatus)
        if (!current.isCancellable()) {
            return Result.failure(IllegalStateException("Job '$jobId' is in terminal/non-cancellable state '${current.label}'."))
        }

        val now = System.currentTimeMillis()
        cancellationFlags[jobId] = true
        workDispatcher.cancelUniqueWork(job.uniqueWorkName)

        val targetStatus = if (current == JobStatus.RUNNING) JobStatus.CANCEL_REQUESTED else JobStatus.CANCELLED
        val updated = job.copy(
            currentStatus = targetStatus.name,
            progressLabel = targetStatus.label,
            completedAtMs = if (targetStatus == JobStatus.CANCELLED) now else null,
            updatedAtMs = now
        )
        db.withTransaction {
            db.jobExecutionDao().update(updated)
            db.jobStateTransitionDao().append(
                JobStateTransitionEntity(
                    transitionId = "tr-${UUID.randomUUID().toString().take(12)}",
                    jobId = jobId,
                    fromState = current.name,
                    toState = targetStatus.name,
                    reason = "Cancellation requested by ${actorRole.label}",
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
                    action = "JOB_CANCEL_${targetStatus.name}",
                    targetType = "JOB_EXECUTION",
                    targetId = jobId,
                    outcome = targetStatus.name,
                    details = "${job.operationType} cancelled by operator",
                    createdAtMs = now
                )
            )
        }
        return Result.success(updated)
    }

    suspend fun retryJob(
        jobId: String,
        actorUid: String,
        actorRole: UserRole
    ): Result<CommandExecutionOutcomeP7> {
        if (!actorRole.canOperateObservations()) {
            return Result.failure(SecurityException("Role '${actorRole.label}' cannot retry operational jobs."))
        }
        val job = db.jobExecutionDao().getById(jobId)
            ?: return Result.failure(IllegalArgumentException("Job '$jobId' not found."))
        val status = JobStatus.fromRaw(job.currentStatus)
        if (!status.isRetryable()) {
            return Result.failure(IllegalStateException("Only FAILED or EXPIRED jobs can be retried (current: ${status.label})."))
        }
        val now = System.currentTimeMillis()
        db.withTransaction {
            db.jobExecutionDao().update(
                job.copy(
                    currentStatus = JobStatus.QUEUED.name,
                    progressPercent = 0,
                    progressLabel = "Queued for retry #${job.retryCount + 1}",
                    retryCount = job.retryCount + 1,
                    errorDetails = null,
                    completedAtMs = null,
                    updatedAtMs = now
                )
            )
            db.jobStateTransitionDao().append(
                JobStateTransitionEntity(
                    transitionId = "tr-${UUID.randomUUID().toString().take(12)}",
                    jobId = jobId,
                    fromState = status.name,
                    toState = JobStatus.QUEUED.name,
                    reason = "Manual retry #${job.retryCount + 1} requested by ${actorRole.label}",
                    actorUid = actorUid,
                    actorRole = actorRole.wireValue,
                    transitionedAtMs = now
                )
            )
        }
        val intent = CommandSafetyPipeline.parseAndClassify(job.originalCommand, db.platformDao().getAll())
        val execId = "exec-${UUID.randomUUID().toString().take(12)}"
        val retryAuditRef = "aud-${UUID.randomUUID().toString().take(12)}"
        val outcome = runJobBody(
            jobId = jobId,
            executionId = execId,
            intent = intent,
            actorUid = actorUid,
            actorRole = actorRole,
            auditRef = retryAuditRef,
            startMs = now
        )
        return Result.success(outcome)
    }

    private suspend fun executeTrackedJob(
        executionId: String,
        intent: ParsedCommandIntent,
        actorUid: String,
        actorRole: UserRole,
        auditRef: String,
        startMs: Long
    ): CommandExecutionOutcomeP7 {
        // Atomic duplicate prevention: reject rapid duplicate submission if identical job is active
        val existingActive = submitMutex.withLock {
            val active = db.jobExecutionDao().findActiveByDedupKey(intent.dedupKey)
            if (active != null) {
                active
            } else {
                val jobId = "job-${UUID.randomUUID().toString().take(12)}"
                val job = JobExecutionEntity(
                    jobId = jobId,
                    executionId = executionId,
                    uniqueWorkName = "omega_cmd_$jobId",
                    originalCommand = intent.originalCommand,
                    normalizedCommand = intent.normalizedCommand,
                    responsibleUid = actorUid,
                    responsibleRole = actorRole.wireValue,
                    operationType = intent.operationType.name,
                    riskLevel = intent.operationType.riskLevel.name,
                    paramsJson = intent.paramsJson,
                    targetPlatform = intent.targetPlatform,
                    targetCategory = intent.targetCategory,
                    dedupKey = intent.dedupKey,
                    currentStatus = JobStatus.QUEUED.name,
                    progressPercent = 0,
                    progressLabel = "Queued",
                    auditRef = auditRef,
                    createdAtMs = startMs,
                    updatedAtMs = startMs
                )
                db.withTransaction {
                    db.jobExecutionDao().insert(job)
                    db.jobStateTransitionDao().append(
                        JobStateTransitionEntity(
                            transitionId = "tr-${UUID.randomUUID().toString().take(12)}",
                            jobId = jobId,
                            fromState = null,
                            toState = JobStatus.QUEUED.name,
                            reason = "Job created from Command Centre",
                            actorUid = actorUid,
                            actorRole = actorRole.wireValue,
                            transitionedAtMs = startMs
                        )
                    )
                }
                null
            }
        }

        if (existingActive != null) {
            val msg = "Duplicate prevented: '${intent.operationType.label}' is already ${existingActive.currentStatus} (Job ${existingActive.jobId})."
            persistCommandRecord(
                executionId = executionId,
                intent = intent,
                actorUid = actorUid,
                actorRole = actorRole,
                status = "DENIED",
                jobId = existingActive.jobId,
                resultSummary = msg,
                limitations = "Wait for the active job to complete or cancel it before re-submitting.",
                sourceRefs = "dedup:${existingActive.jobId}",
                durationMs = System.currentTimeMillis() - startMs,
                auditRef = auditRef,
                createdAtMs = startMs,
                completedAtMs = System.currentTimeMillis()
            )
            return CommandExecutionOutcomeP7(
                executionId = executionId,
                operationType = intent.operationType,
                riskLevel = intent.operationType.riskLevel,
                executionStatus = "DENIED",
                jobId = existingActive.jobId,
                resultSummary = msg,
                sourceReferences = "dedup:${existingActive.jobId}",
                durationMs = System.currentTimeMillis() - startMs,
                auditRef = auditRef,
                isDuplicateSkipped = true
            )
        }

        val createdJob = db.jobExecutionDao().findActiveByDedupKey(intent.dedupKey)
            ?: return CommandExecutionOutcomeP7(
                executionId = executionId,
                operationType = intent.operationType,
                riskLevel = intent.operationType.riskLevel,
                executionStatus = "FAILED",
                resultSummary = "Job registration unexpectedly missing.",
                errorDetails = "Internal state mismatch",
                auditRef = auditRef
            )

        return runJobBody(createdJob.jobId, executionId, intent, actorUid, actorRole, auditRef, startMs)
    }

    private suspend fun runJobBody(
        jobId: String,
        executionId: String,
        intent: ParsedCommandIntent,
        actorUid: String,
        actorRole: UserRole,
        auditRef: String,
        startMs: Long
    ): CommandExecutionOutcomeP7 {
        transitionJob(jobId, JobStatus.VALIDATING, 15, "Validating parameters & services", actorUid, actorRole)
        if (isCancelRequested(jobId)) {
            return finalizeCancelled(jobId, executionId, intent, actorUid, actorRole, auditRef, startMs)
        }

        transitionJob(jobId, JobStatus.RUNNING, 35, "Executing ${intent.operationType.label}", actorUid, actorRole)

        return try {
            val (summary, limitations, sourceRefs, fingerprint) = dispatchServiceOperation(intent, actorUid, actorRole)
            if (isCancelRequested(jobId)) {
                return finalizeCancelled(jobId, executionId, intent, actorUid, actorRole, auditRef, startMs)
            }
            val endMs = System.currentTimeMillis()
            val duration = (endMs - startMs).coerceAtLeast(0L)
            transitionJob(
                jobId, JobStatus.COMPLETED, 100, "Completed", actorUid, actorRole,
                resultSummary = summary, completedAtMs = endMs
            )
            persistCommandRecord(
                executionId = executionId,
                intent = intent,
                actorUid = actorUid,
                actorRole = actorRole,
                status = "EXECUTED",
                jobId = jobId,
                resultSummary = summary,
                limitations = limitations,
                sourceRefs = sourceRefs,
                fingerprint = fingerprint,
                durationMs = duration,
                auditRef = auditRef,
                createdAtMs = startMs,
                completedAtMs = endMs
            )
            OperationalSchedulerService.emitDeduplicatedNotification(
                db = db,
                dedupKey = "JOB_DONE:${intent.operationType.name}:${intent.targetPlatform}",
                type = OperationalNotificationType.JOB_COMPLETED,
                severity = ActivitySeverity.SUCCESS,
                title = "${intent.operationType.label} Completed",
                message = summary.take(220),
                relatedJobId = jobId,
                platformId = intent.params["platformId"]?.takeIf { it != "ALL" && it != "UNSPECIFIED" }
            )
            cancellationFlags.remove(jobId)
            CommandExecutionOutcomeP7(
                executionId = executionId,
                operationType = intent.operationType,
                riskLevel = intent.operationType.riskLevel,
                executionStatus = "EXECUTED",
                jobId = jobId,
                resultSummary = summary,
                limitations = limitations,
                sourceReferences = sourceRefs,
                datasetFingerprint = fingerprint,
                durationMs = duration,
                auditRef = auditRef
            )
        } catch (ce: CancellationException) {
            finalizeCancelled(jobId, executionId, intent, actorUid, actorRole, auditRef, startMs)
            throw ce
        } catch (e: Exception) {
            val endMs = System.currentTimeMillis()
            val duration = (endMs - startMs).coerceAtLeast(0L)
            val errMsg = e.localizedMessage ?: e.javaClass.simpleName
            transitionJob(
                jobId, JobStatus.FAILED, 100, "Failed", actorUid, actorRole,
                errorDetails = errMsg, completedAtMs = endMs
            )
            persistCommandRecord(
                executionId = executionId,
                intent = intent,
                actorUid = actorUid,
                actorRole = actorRole,
                status = "FAILED",
                jobId = jobId,
                resultSummary = "Operation failed: $errMsg",
                errorDetails = errMsg,
                limitations = "No fake completion recorded. Inspect error details and retry when resolved.",
                sourceRefs = "job:$jobId",
                durationMs = duration,
                auditRef = auditRef,
                createdAtMs = startMs,
                completedAtMs = endMs
            )
            OperationalSchedulerService.emitDeduplicatedNotification(
                db = db,
                dedupKey = "JOB_FAIL:${intent.operationType.name}:${intent.targetPlatform}",
                type = OperationalNotificationType.JOB_FAILED,
                severity = ActivitySeverity.ERROR,
                title = "${intent.operationType.label} Failed",
                message = errMsg.take(220),
                relatedJobId = jobId,
                platformId = intent.params["platformId"]?.takeIf { it != "ALL" && it != "UNSPECIFIED" }
            )
            cancellationFlags.remove(jobId)
            CommandExecutionOutcomeP7(
                executionId = executionId,
                operationType = intent.operationType,
                riskLevel = intent.operationType.riskLevel,
                executionStatus = "FAILED",
                jobId = jobId,
                resultSummary = "Operation failed: $errMsg",
                errorDetails = errMsg,
                sourceReferences = "job:$jobId",
                durationMs = duration,
                auditRef = auditRef
            )
        }
    }

    private suspend fun executeReadOrImmediate(
        executionId: String,
        intent: ParsedCommandIntent,
        actorUid: String,
        actorRole: UserRole,
        auditRef: String,
        startMs: Long,
        confirmationId: String?
    ): CommandExecutionOutcomeP7 {
        return try {
            val (summary, limitations, sourceRefs, fingerprint) = dispatchServiceOperation(intent, actorUid, actorRole)
            val endMs = System.currentTimeMillis()
            val duration = (endMs - startMs).coerceAtLeast(0L)
            persistCommandRecord(
                executionId = executionId,
                intent = intent,
                actorUid = actorUid,
                actorRole = actorRole,
                status = "EXECUTED",
                confirmationId = confirmationId,
                resultSummary = summary,
                limitations = limitations,
                sourceRefs = sourceRefs,
                fingerprint = fingerprint,
                durationMs = duration,
                auditRef = auditRef,
                createdAtMs = startMs,
                completedAtMs = endMs
            )
            CommandExecutionOutcomeP7(
                executionId = executionId,
                operationType = intent.operationType,
                riskLevel = intent.operationType.riskLevel,
                executionStatus = "EXECUTED",
                confirmationId = confirmationId,
                resultSummary = summary,
                limitations = limitations,
                sourceReferences = sourceRefs,
                datasetFingerprint = fingerprint,
                durationMs = duration,
                auditRef = auditRef
            )
        } catch (e: Exception) {
            val endMs = System.currentTimeMillis()
            val duration = (endMs - startMs).coerceAtLeast(0L)
            val errMsg = e.localizedMessage ?: e.javaClass.simpleName
            persistCommandRecord(
                executionId = executionId,
                intent = intent,
                actorUid = actorUid,
                actorRole = actorRole,
                status = "FAILED",
                confirmationId = confirmationId,
                resultSummary = "Operation failed: $errMsg",
                errorDetails = errMsg,
                limitations = "Check permissions, platform configuration, and available data.",
                sourceRefs = "error:${e.javaClass.simpleName}",
                durationMs = duration,
                auditRef = auditRef,
                createdAtMs = startMs,
                completedAtMs = endMs
            )
            CommandExecutionOutcomeP7(
                executionId = executionId,
                operationType = intent.operationType,
                riskLevel = intent.operationType.riskLevel,
                executionStatus = "FAILED",
                confirmationId = confirmationId,
                resultSummary = "Operation failed: $errMsg",
                errorDetails = errMsg,
                durationMs = duration,
                auditRef = auditRef
            )
        }
    }

    private data class DispatchResult(
        val summary: String,
        val limitations: String,
        val sourceRefs: String,
        val fingerprint: String? = null
    )

    private suspend fun dispatchServiceOperation(
        intent: ParsedCommandIntent,
        actorUid: String,
        actorRole: UserRole
    ): DispatchResult {
        val platId = intent.params["platformId"]?.takeIf { it != "ALL" && it != "UNSPECIFIED" }
        val catId = intent.params["categoryId"]?.takeIf { it != "ALL" && it != "UNSPECIFIED" }
        val auditCb: suspend (String, String, String, String, String) -> Unit = { action, targetType, targetId, outcome, details ->
            db.auditTrailDao().append(
                AuditTrailEntity(
                    auditId = "aud-${UUID.randomUUID().toString().take(12)}",
                    actorUid = actorUid,
                    actorRole = actorRole.wireValue,
                    action = action,
                    targetType = targetType,
                    targetId = targetId,
                    outcome = outcome,
                    details = details,
                    createdAtMs = System.currentTimeMillis()
                )
            )
        }

        return when (intent.operationType) {
            CommandOperationType.PLATFORM_REGISTRY_INSPECTION -> {
                val all = db.platformDao().getAll()
                val targets = if (platId != null) all.filter { it.platformId == platId } else all
                val lines = targets.joinToString(" | ") {
                    "${it.name}: ${PlatformConnectionStatus.fromRaw(it.connectionStatus).label} (reliability=${it.reliabilityScore}%, events=${it.eventsObservedCount})"
                }
                DispatchResult(
                    summary = "Registered platforms (${targets.size}): $lines",
                    limitations = "Reports actual persisted connection states. Unconfigured platforms remain NOT_CONFIGURED.",
                    sourceRefs = "platforms:${targets.joinToString(",") { it.platformId }}"
                )
            }

            CommandOperationType.PLATFORM_CONNECTION_DIAGNOSTICS,
            CommandOperationType.TRIGGER_EVENT_RETRIEVAL -> {
                val verifyData = intent.operationType == CommandOperationType.TRIGGER_EVENT_RETRIEVAL
                val all = db.platformDao().getAll()
                val targets = if (platId != null) all.filter { it.platformId == platId } else all
                val results = targets.map { p ->
                    val status = PlatformConnectionStatus.fromRaw(p.connectionStatus)
                    val cfg = db.sourceConfigDao().getByPlatformId(p.platformId)
                    if (status == PlatformConnectionStatus.NOT_CONFIGURED &&
                        cfg?.apiEndpointUrl.isNullOrBlank() && cfg?.websiteUrl.isNullOrBlank()
                    ) {
                        "${p.name}: NOT_CONFIGURED (no endpoint or website configured)"
                    } else {
                        val r = acquisitionCoordinator.executeConnectionCheck(p.platformId, verifyData, actorUid, actorRole, auditCb)
                        r.fold(
                            onSuccess = { "${it.name}: ${PlatformConnectionStatus.fromRaw(it.connectionStatus).label}" },
                            onFailure = { "${p.name}: FAILED (${it.localizedMessage})" }
                        )
                    }
                }
                DispatchResult(
                    summary = "${if (verifyData) "Event retrieval" else "Connection diagnostics"} completed across ${targets.size} platform(s): ${results.joinToString(" | ")}",
                    limitations = "No events are fabricated for NOT_CONFIGURED or unreachable sources.",
                    sourceRefs = "acquisition:${targets.joinToString(",") { it.platformId }}"
                )
            }

            CommandOperationType.OBSERVATION_STATUS -> {
                val open = db.observationSessionDao().getOpenSessions()
                val imports = db.importJobDao().countCommittedJobs()
                DispatchResult(
                    summary = "Observation status: ${open.size} open session(s) (${open.joinToString { "${it.platformId}:${it.sessionStatus}" }.ifBlank { "none" }}), $imports committed manual import job(s).",
                    limitations = "Reflects persisted Phase 2 observation_sessions and import_jobs.",
                    sourceRefs = "observation_sessions:${open.size};import_jobs:$imports"
                )
            }

            CommandOperationType.START_OBSERVATION -> {
                val target = platId ?: throw IllegalArgumentException("Platform ID required.")
                val cat = catId ?: "scheduled_virtual"
                val plat = db.platformDao().getById(target)
                    ?: throw IllegalArgumentException("Platform '$target' not found.")
                val session = acquisitionCoordinator.startSession(target, cat, true, actorRole, auditCb).getOrThrow()
                val pStatus = PlatformConnectionStatus.fromRaw(plat.connectionStatus)
                val note = if (pStatus == PlatformConnectionStatus.NOT_CONFIGURED) {
                    " Note: ${plat.name} is NOT_CONFIGURED — configure an authorized source to retrieve live events."
                } else ""
                DispatchResult(
                    summary = "Started observation session ${session.sessionId} for ${plat.name} [$cat] (status=${session.sessionStatus}).$note",
                    limitations = "External data retrieval only occurs for configured, permitted sources.",
                    sourceRefs = "session:${session.sessionId}"
                )
            }

            CommandOperationType.PAUSE_OBSERVATION,
            CommandOperationType.RESUME_OBSERVATION,
            CommandOperationType.STOP_OBSERVATION -> {
                val open = db.observationSessionDao().getOpenSessions()
                val session = (if (platId != null) open.firstOrNull { it.platformId == platId } else open.firstOrNull())
                    ?: throw IllegalStateException("No matching open observation session found.")
                val updated = when (intent.operationType) {
                    CommandOperationType.PAUSE_OBSERVATION -> acquisitionCoordinator.pauseSession(session.sessionId, actorRole, auditCb).getOrThrow()
                    CommandOperationType.RESUME_OBSERVATION -> acquisitionCoordinator.resumeSession(session.sessionId, actorRole, auditCb).getOrThrow()
                    else -> acquisitionCoordinator.stopSession(session.sessionId, actorRole, auditCb).getOrThrow()
                }
                DispatchResult(
                    summary = "Observation session ${updated.sessionId} (${updated.platformId}) transitioned to ${updated.sessionStatus}.",
                    limitations = "Controlled via Phase 2 OmegaAcquisitionCoordinator.",
                    sourceRefs = "session:${updated.sessionId}"
                )
            }

            CommandOperationType.EVENT_PROCESSING_STATS -> {
                val total = db.normalizedEventDao().getTotalCount()
                val verified = db.normalizedEventDao().getCountByStatus(EventVerificationStatus.VERIFIED.name)
                val partial = db.normalizedEventDao().getCountByStatus(EventVerificationStatus.PARTIALLY_VERIFIED.name)
                val pending = db.normalizedEventDao().getCountByStatus(EventVerificationStatus.PENDING_VERIFICATION.name)
                val review = db.normalizedEventDao().getCountByStatus(EventVerificationStatus.REQUIRES_REVIEW.name)
                val rejected = db.normalizedEventDao().getCountByStatus(EventVerificationStatus.REJECTED.name)
                val runs = db.eventProcessingHistoryDao().getTotalCount()
                val success = db.eventProcessingHistoryDao().getSuccessCount()
                val rate = if (runs == 0) 0 else ((success * 100.0) / runs).toInt()
                DispatchResult(
                    summary = "Phase 3 Processing: $runs run(s) ($rate% success) | Normalized: $total ($verified verified, $partial partial, $pending pending, $review review, $rejected rejected).",
                    limitations = "Computed strictly from persisted normalized_events and event_processing_history.",
                    sourceRefs = "normalized_events:$total;processing_runs:$runs"
                )
            }

            CommandOperationType.VERIFIED_EVENTS_QUERY -> {
                val v = db.normalizedEventDao().getCountByStatus(EventVerificationStatus.VERIFIED.name)
                val pv = db.normalizedEventDao().getCountByStatus(EventVerificationStatus.PARTIALLY_VERIFIED.name)
                val total = db.normalizedEventDao().getTotalCount()
                DispatchResult(
                    summary = "Verified events: $v VERIFIED, $pv PARTIALLY_VERIFIED out of $total normalized event(s).",
                    limitations = "Incomplete records remain PARTIALLY_VERIFIED.",
                    sourceRefs = "normalized_events:$total"
                )
            }

            CommandOperationType.PENDING_VERIFICATION_QUERY -> {
                val pend = db.normalizedEventDao().getCountByStatus(EventVerificationStatus.PENDING_VERIFICATION.name)
                val rev = db.normalizedEventDao().getCountByStatus(EventVerificationStatus.REQUIRES_REVIEW.name)
                DispatchResult(
                    summary = "Verification queue: ${pend + rev} item(s) ($pend pending verification, $rev requiring manual review).",
                    limitations = "Analyst/Administrator review required with mandatory audit notes.",
                    sourceRefs = "pending:$pend;review:$rev"
                )
            }

            CommandOperationType.DUPLICATE_DETECTION_QUERY -> {
                val dup = db.duplicateDetectionRecordDao().getTotalCount()
                DispatchResult(
                    summary = "Duplicate detection ledger contains $dup duplicate/repeated observation record(s).",
                    limitations = "Source provenance is always preserved.",
                    sourceRefs = "duplicates:$dup"
                )
            }

            CommandOperationType.UNCERTAIN_MATCH_QUERY -> {
                val unc = db.eventIdentityMatchDao().getUncertainCount()
                DispatchResult(
                    summary = "Cross-platform identity review queue: $unc uncertain candidate match(es).",
                    limitations = "Uncertain matches are never auto-merged.",
                    sourceRefs = "uncertain_matches:$unc"
                )
            }

            CommandOperationType.HISTORICAL_VAULT_SEARCH -> {
                val q = intent.params["searchQuery"]?.lowercase().orEmpty()
                val all = db.historicalEventRecordDao().getAll()
                val matched = all.filter { ev ->
                    val okP = platId == null || ev.platformId == platId
                    val okC = catId == null || ev.categoryId == catId
                    val okQ = q.isBlank() ||
                        ev.homeTeamNormalized.contains(q, true) ||
                        ev.awayTeamNormalized.contains(q, true) ||
                        ev.homeTeamRaw.contains(q, true) ||
                        ev.awayTeamRaw.contains(q, true) ||
                        (ev.competitionNormalized?.contains(q, true) == true)
                    okP && okC && okQ
                }
                val obs = db.historicalObservationDao().getTotalCount()
                val corr = db.historicalCorrectionRecordDao().count()
                val sample = matched.take(3).joinToString(" | ") {
                    "${it.homeTeamRaw} vs ${it.awayTeamRaw} (${it.homeScore ?: "?"}-${it.awayScore ?: "?"}) [${it.platformId}/${it.categoryId}]"
                }
                DispatchResult(
                    summary = "Historical Vault search matched ${matched.size}/${all.size} event(s) ($obs total observations, $corr corrections)." +
                        if (sample.isNotBlank()) " Top: $sample" else "",
                    limitations = "Strict platform and category isolation preserved; immutable append-only ledger.",
                    sourceRefs = "vault_events:${all.size};matched:${matched.size}"
                )
            }

            CommandOperationType.HISTORICAL_INTEGRITY_CHECK -> {
                val rep = HistoricalVaultManager.runIntegrityCheck(db)
                if (rep.conflictingSourceCount > 0 || rep.chronologicalAnomalyCount > 0) {
                    OperationalSchedulerService.emitDeduplicatedNotification(
                        db = db,
                        dedupKey = "DATA_INTEGRITY_ISSUE",
                        type = OperationalNotificationType.CRITICAL_DATA_INTEGRITY,
                        severity = ActivitySeverity.WARNING,
                        title = "Historical Integrity Warnings",
                        message = "${rep.conflictingSourceCount} conflicting source(s), ${rep.chronologicalAnomalyCount} chronological anomalies."
                    )
                }
                DispatchResult(
                    summary = "Integrity Report [${rep.status}]: checked ${rep.totalRecordsChecked} event(s), missing obs=${rep.missingObservationsCount}, chronological anomalies=${rep.chronologicalAnomalyCount}, conflicts=${rep.conflictingSourceCount}.",
                    limitations = rep.summaryNotes,
                    sourceRefs = "integrity_report:${rep.reportId}"
                )
            }

            CommandOperationType.EXPORT_HISTORICAL_CSV,
            CommandOperationType.EXPORT_HISTORICAL_JSON -> {
                val fmt = if (intent.operationType == CommandOperationType.EXPORT_HISTORICAL_JSON) "JSON" else "CSV"
                val job = HistoricalVaultManager.exportHistoricalData(db, fmt, platId, catId, null, null)
                DispatchResult(
                    summary = "Export $fmt [${job.jobStatus}]: ${job.recordsExported} records -> ${job.filePathOrSummary}",
                    limitations = "Exports include provenance metadata without credentials.",
                    sourceRefs = "export_job:${job.jobId}"
                )
            }

            CommandOperationType.RUN_PATTERN_ANALYSIS -> {
                val run = patternEngine.runAnalysis(
                    scopeType = "COMMAND_CENTRE",
                    platformFilter = platId,
                    categoryFilter = catId,
                    actorUid = actorUid,
                    actorRole = actorRole.wireValue
                ).getOrThrow()
                DispatchResult(
                    summary = "Pattern Analysis [${run.executionStatus}]: ${run.recordsEligible} eligible records -> ${run.patternsGenerated} patterns, ${run.teamsAnalysed} teams, ${run.sequencesFound} sequences, ${run.anomaliesFlagged} anomalies.",
                    limitations = "Non-predictive historical analysis only.",
                    sourceRefs = "pattern_run:${run.executionId}"
                )
            }

            CommandOperationType.PATTERN_DISCOVERY_QUERY -> {
                val count = db.patternDiscoveryDao().count()
                val teams = db.teamIntelligenceProfileDao().count()
                val seqs = db.sequenceDiscoveryDao().count()
                DispatchResult(
                    summary = "Pattern Intelligence: $count discovered pattern(s), $teams team profile(s), $seqs sequence(s).",
                    limitations = "Patterns include confidence tier based on actual sample size.",
                    sourceRefs = "patterns:$count;teams:$teams;sequences:$seqs"
                )
            }

            CommandOperationType.SCORE_DISTRIBUTION_QUERY -> {
                val dists = db.statisticalDistributionDao().count()
                val vault = db.historicalEventRecordDao().getTotalCount()
                val pats = db.patternDiscoveryDao().count()
                DispatchResult(
                    summary = "Score Distribution: $dists Phase 6 statistical distribution(s) and $pats Phase 5 pattern(s) across $vault vault event(s).",
                    limitations = "Descriptive distributions only; non-predictive.",
                    sourceRefs = "stat_distributions:$dists;vault:$vault"
                )
            }

            CommandOperationType.TEAM_INTELLIGENCE_QUERY -> {
                val teams = db.teamIntelligenceProfileDao().count()
                DispatchResult(
                    summary = "Team Intelligence: $teams team profile(s) segregated by platform and category.",
                    limitations = "Similar team names across platforms are never merged automatically.",
                    sourceRefs = "teams:$teams"
                )
            }

            CommandOperationType.SEQUENCE_STREAK_QUERY -> {
                val seqs = db.sequenceDiscoveryDao().count()
                DispatchResult(
                    summary = "Sequence & Streak Intelligence: $seqs historical sequence run(s) cataloged.",
                    limitations = "Historical streaks do not predict subsequent events.",
                    sourceRefs = "sequences:$seqs"
                )
            }

            CommandOperationType.RUN_STATISTICAL_ANALYSIS -> {
                val exec = statisticalEngine.runFullStatisticalAnalysis(
                    platformFilter = platId,
                    categoryFilter = catId,
                    actorUid = actorUid,
                    actorRole = actorRole.wireValue
                ).getOrThrow()
                val cfgFingerprint = db.statisticalAnalysisConfigDao().getById(exec.configId)?.datasetFingerprint
                DispatchResult(
                    summary = "Statistical Analysis [${exec.executionStatus}]: ${exec.recordsEligible} included, ${exec.recordsExcluded} excluded, reliability=${exec.reliabilityRating}.",
                    limitations = "Computed strictly from verified final Historical Vault records.",
                    sourceRefs = "stat_exec:${exec.executionId};config:${exec.configId}",
                    fingerprint = cfgFingerprint
                )
            }

            CommandOperationType.MONTE_CARLO_SIMULATION -> {
                val seed = intent.params["randomSeed"]?.toLongOrNull() ?: 202606L
                val trials = (intent.params["simulationCount"]?.toIntOrNull() ?: 1000).coerceIn(100, 25_000)
                val mc = statisticalEngine.runMonteCarloSimulation(
                    platformFilter = platId,
                    categoryFilter = catId,
                    randomSeed = seed,
                    simulationCount = trials,
                    actorUid = actorUid,
                    actorRole = actorRole.wireValue
                ).getOrThrow()
                DispatchResult(
                    summary = "Monte Carlo [$trials trials, seed=$seed, ${mc.simulationLabel}]: sim mean goals=${"%.2f".format(mc.simulatedMeanTotalGoals)} (95% CI ${"%.2f".format(mc.meanGoalsCi95Low)}–${"%.2f".format(mc.meanGoalsCi95High)}).",
                    limitations = mc.disclaimer,
                    sourceRefs = "mc_sim:${mc.simulationId}",
                    fingerprint = mc.datasetFingerprint
                )
            }

            CommandOperationType.BAYESIAN_STATS_QUERY -> {
                val n = db.bayesianAnalysisResultDao().count()
                val rel = db.statisticalAnalysisExecutionDao().getLatestCompleted()?.reliabilityRating ?: "INSUFFICIENT_DATA"
                DispatchResult(
                    summary = "Bayesian Posteriors: $n Beta-Binomial posterior result(s) with exact 95% credible intervals (reliability=$rel).",
                    limitations = "Historical uncertainty estimates only; not real-world future probabilities.",
                    sourceRefs = "bayesian:$n"
                )
            }

            CommandOperationType.TEMPORAL_STATS_QUERY -> {
                val n = db.temporalAnalysisResultDao().count()
                DispatchResult(
                    summary = "Temporal Analysis: $n backward-looking rolling series record(s) with OLS trend slope & change-point scans.",
                    limitations = "Zero future data leakage; timestamp substitutions labeled explicitly.",
                    sourceRefs = "temporal:$n"
                )
            }

            CommandOperationType.TRANSITION_STATS_QUERY -> {
                val n = db.transitionAnalysisResultDao().count()
                DispatchResult(
                    summary = "Transition Matrices: $n historical state transition matrix record(s).",
                    limitations = "Descriptive only; does not imply causal dependence or future outcomes.",
                    sourceRefs = "transitions:$n"
                )
            }

            CommandOperationType.STATISTICAL_RELIABILITY_QUERY -> {
                val latest = db.statisticalAnalysisExecutionDao().getLatestCompleted()
                val latestFingerprint = latest?.let { db.statisticalAnalysisConfigDao().getById(it.configId)?.datasetFingerprint }
                val total = db.statisticalAnalysisExecutionDao().count()
                DispatchResult(
                    summary = "Dataset Reliability: ${latest?.reliabilityRating ?: "INSUFFICIENT_DATA"} across $total statistical run(s).",
                    limitations = "HIGH_RELIABILITY requires n>=100, >=95% verified coverage, and <=5% missing data.",
                    sourceRefs = "stat_runs:$total",
                    fingerprint = latestFingerprint
                )
            }

            CommandOperationType.STATISTICAL_ANOMALY_QUERY -> {
                val sAnom = db.statisticalAnomalyResultDao().count()
                val pAnom = db.anomalyRecordDao().count()
                DispatchResult(
                    summary = "Anomaly Detection: $sAnom statistical anomaly record(s) (Phase 6) and $pAnom pattern anomaly record(s) (Phase 5).",
                    limitations = "Anomalies reflect statistical deviation, NOT proof of fraud or manipulation.",
                    sourceRefs = "stat_anomalies:$sAnom;p5_anomalies:$pAnom"
                )
            }

            CommandOperationType.CROSS_PLATFORM_COMPARISON,
            CommandOperationType.CATEGORY_STAT_COMPARISON -> {
                val comps = statisticalEngine.computeCrossComparisons(platId, catId)
                val compSummary = if (comps.isEmpty()) {
                    "No comparable platform/category pairs available yet (requires verified final records in the Historical Vault)."
                } else {
                    comps.take(4).joinToString(" | ") { "${it.labelA} vs ${it.labelB}: comparable=${it.isComparable}, outcomeJSD=${"%.3f".format(it.outcomeJsd)}, goalJSD=${"%.3f".format(it.goalDistJsd)}" }
                }
                DispatchResult(
                    summary = "Comparison (${comps.size} pair(s)): $compSummary",
                    limitations = "Datasets are never merged across platforms or categories. Minimum n>=10 per group.",
                    sourceRefs = "comparisons:${comps.size}"
                )
            }

            CommandOperationType.CROSS_PLATFORM_EVENT_COMPARE -> {
                val exec = crossPlatformCoordinator.runCrossPlatformAnalysis(
                    platformFilter = platId,
                    categoryFilter = catId,
                    scopeType = "COMMAND_CENTRE",
                    actorUid = actorUid,
                    actorRole = actorRole
                ).getOrThrow()
                DispatchResult(
                    summary = "Cross-Platform Correlation [${exec.executionStatus}]: ${exec.summary}",
                    limitations = "Uncertain matches are NEVER auto-merged. Original platform event IDs preserved.",
                    sourceRefs = "cp_exec:${exec.executionId}",
                    fingerprint = exec.datasetFingerprint
                )
            }

            CommandOperationType.CROSS_PLATFORM_MULTI_EVENTS -> {
                val approved = db.crossPlatformEventIdentityDao().getActiveApproved()
                val candidates = db.crossPlatformMatchCandidateDao().getAll()
                val line = if (approved.isEmpty()) {
                    "0 approved multi-platform event identities (${candidates.size} total candidate pair(s) awaiting review)."
                } else {
                    approved.take(5).joinToString(" | ") { "${it.canonicalLabel} [${it.platformsCsv}]" }
                }
                DispatchResult(
                    summary = "Multi-Platform Events (${approved.size} approved, ${candidates.size} candidates): $line",
                    limitations = "Only human-approved identities represent confirmed cross-platform links.",
                    sourceRefs = "cp_identities:${approved.size};candidates:${candidates.size}"
                )
            }

            CommandOperationType.CROSS_PLATFORM_UNRESOLVED_MATCHES -> {
                val unresolved = db.crossPlatformMatchCandidateDao().getUnresolved()
                val ambig = unresolved.count { it.isAmbiguous }
                val preview = unresolved.take(4).joinToString(" | ") { "${it.platformAId}↔${it.platformBId} ${it.eventALabel} (${it.matchClassification})" }
                DispatchResult(
                    summary = "Unresolved Cross-Platform Matches: ${unresolved.size} ($ambig ambiguous). ${preview.ifBlank { "No unresolved candidates." }}",
                    limitations = "Open Cross-Platform Intel -> Identity Review to inspect evidence and decide.",
                    sourceRefs = "unresolved:${unresolved.size}"
                )
            }

            CommandOperationType.CROSS_PLATFORM_SCORE_CONFLICTS -> {
                val conflicts = db.eventDiscrepancyRecordDao().getAll()
                    .filter { it.discrepancyType in setOf("SCORE_DISCREPANCY", "FINAL_SCORE_DISCREPANCY", "CONFLICTING_OBSERVATION") }
                val preview = conflicts.take(4).joinToString(" | ") { "${it.platformAId}=${it.valueA} vs ${it.platformBId}=${it.valueB}" }
                DispatchResult(
                    summary = "Cross-Platform Score Conflicts: ${conflicts.size}. ${preview.ifBlank { "No conflicting scores detected." }}",
                    limitations = "OMEGA never automatically decides which platform is correct when sources disagree.",
                    sourceRefs = "score_conflicts:${conflicts.size}"
                )
            }

            CommandOperationType.CROSS_PLATFORM_COVERAGE_REPORT -> {
                val cov = crossPlatformCoordinator.refreshCoverageAssessments(actorUid, actorRole).getOrThrow()
                val summaryLine = cov.joinToString(" | ") { "${it.platformName}: ${it.coverageTier} (events=${it.totalEvents}, verified=${it.verifiedEvents}, status=${it.connectionStatus})" }
                DispatchResult(
                    summary = "Platform Coverage (${cov.size} platforms): $summaryLine",
                    limitations = "HTTP 200 reachability is separated from DATA_VERIFIED. NO_DATA yields NULL reliability.",
                    sourceRefs = "coverage:${cov.size}"
                )
            }

            CommandOperationType.CROSS_PLATFORM_SYNC_ANALYSIS -> {
                val syncRows = db.observationSynchronizationDao().getAll()
                val preview = syncRows.take(3).joinToString(" | ") {
                    "${it.platformAId}↔${it.platformBId}: firstObsΔ=${Phase8Utils.formatDeltaMs(it.firstObservedDeltaMs)}, eventTimeΔ=${Phase8Utils.formatDeltaMs(it.eventTimeDeltaMs)}"
                }
                DispatchResult(
                    summary = "Observation Synchronization (${syncRows.size} measurement(s)): ${preview.ifBlank { "No synchronization measurements recorded yet." }}",
                    limitations = "EVENT_TIME, SOURCE_PUBLISHED_TIME, FIRST_OBSERVED_TIME, LAST_OBSERVED_TIME, and DATA_RETRIEVAL_TIME are strictly separated.",
                    sourceRefs = "sync_measurements:${syncRows.size}"
                )
            }

            CommandOperationType.CROSS_PLATFORM_DISCREPANCIES -> {
                val all = db.eventDiscrepancyRecordDao().getAll()
                val byType = all.groupBy { it.discrepancyType }.entries.joinToString(", ") { "${it.key}=${it.value.size}" }
                DispatchResult(
                    summary = "Event Discrepancies (${all.size}): ${byType.ifBlank { "None recorded yet." }}",
                    limitations = "All discrepancies preserve original platform values and timestamps.",
                    sourceRefs = "discrepancies:${all.size}"
                )
            }

            CommandOperationType.CROSS_PLATFORM_RELIABILITY_REPORT -> {
                val cov = crossPlatformCoordinator.refreshCoverageAssessments(actorUid, actorRole).getOrThrow()
                val summaryLine = cov.joinToString(" | ") {
                    val rel = it.reliabilityScore?.let { s -> "%.2f".format(s) } ?: "N/A (no data)"
                    "${it.platformName}: reliability=$rel, tier=${it.coverageTier}, fail=${it.connectionFailureCount}/${it.connectionTestCount}"
                }
                DispatchResult(
                    summary = "Cross-Platform Data Reliability: $summaryLine",
                    limitations = "Platforms with zero events never receive an invented reliability score.",
                    sourceRefs = "reliability:${cov.size}"
                )
            }

            CommandOperationType.CROSS_PLATFORM_GENERATE_REPORT -> {
                val fmt = if (intent.normalizedCommand.contains("json", true)) "JSON" else "CSV"
                val report = crossPlatformCoordinator.generateIntelligenceReport(
                    format = fmt,
                    platformFilter = platId,
                    categoryFilter = catId,
                    actorUid = actorUid,
                    actorRole = actorRole
                ).getOrThrow()
                DispatchResult(
                    summary = "Generated Cross-Platform Report [${report.reportId}, ${report.format}]: ${report.recordsIncluded} record(s), sha256=${report.contentSha256.take(12)}.",
                    limitations = report.limitations,
                    sourceRefs = "cp_report:${report.reportId}",
                    fingerprint = report.contentSha256.take(24)
                )
            }

            CommandOperationType.REPORT_GENERATE_COMPREHENSIVE,
            CommandOperationType.REPORT_WEEKLY_SUMMARY,
            CommandOperationType.REPORT_GENERATE_COVERAGE,
            CommandOperationType.REPORT_GENERATE_STATISTICAL,
            CommandOperationType.REPORT_EXPORT_VERIFIED_RECORDS -> {
                val cat = when (intent.operationType) {
                    CommandOperationType.REPORT_GENERATE_COVERAGE -> ReportCategory.PLATFORM_COVERAGE
                    CommandOperationType.REPORT_GENERATE_STATISTICAL -> ReportCategory.STATISTICAL_INTELLIGENCE
                    CommandOperationType.REPORT_EXPORT_VERIFIED_RECORDS -> ReportCategory.HISTORICAL_DATA
                    else -> ReportCategory.COMPREHENSIVE_INTELLIGENCE
                }
                val fmt = when {
                    intent.normalizedCommand.contains("pdf", true) -> ReportOutputFormat.PDF
                    intent.normalizedCommand.contains("html", true) -> ReportOutputFormat.HTML
                    intent.normalizedCommand.contains("json", true) -> ReportOutputFormat.JSON
                    intent.normalizedCommand.contains("csv", true) -> ReportOutputFormat.CSV
                    intent.operationType == CommandOperationType.REPORT_EXPORT_VERIFIED_RECORDS -> ReportOutputFormat.CSV
                    else -> ReportOutputFormat.JSON
                }
                val startMs = if (intent.operationType == CommandOperationType.REPORT_WEEKLY_SUMMARY) {
                    System.currentTimeMillis() - 7L * 86_400_000L
                } else null
                val title = when (intent.operationType) {
                    CommandOperationType.REPORT_WEEKLY_SUMMARY -> "Weekly Intelligence Summary"
                    CommandOperationType.REPORT_EXPORT_VERIFIED_RECORDS -> "Verified Historical Records Export"
                    else -> cat.label
                }
                val cfg = ReportConfiguration(
                    title = title,
                    reportCategory = cat,
                    platformFilter = platId,
                    categoryFilter = catId,
                    startDateMs = startMs,
                    verificationStatusFilter = if (intent.operationType == CommandOperationType.REPORT_EXPORT_VERIFIED_RECORDS) EventVerificationStatus.VERIFIED.name else null,
                    outputFormat = fmt
                )
                val (ver, exp) = reportCoordinator.generateAndPersistReport(
                    config = cfg,
                    actorUid = actorUid,
                    actorRole = actorRole,
                    alsoExportFormat = fmt
                ).getOrThrow()
                DispatchResult(
                    summary = "Generated ${ver.title} [v${ver.versionNumber}, ${ver.status}, ${fmt.id}]: fp=${ver.datasetFingerprint.take(12)}, export=${exp?.fileName ?: "NONE"} (${exp?.fileSizeBytes ?: 0} B).",
                    limitations = ver.limitations.lines().firstOrNull() ?: "Non-predictive descriptive report.",
                    sourceRefs = "report:${ver.reportId};version:${ver.versionId}",
                    fingerprint = ver.datasetFingerprint.take(24)
                )
            }

            CommandOperationType.REPORT_HISTORICAL_GROWTH -> {
                val snap = reportCoordinator.getDashboardSnapshot(platId, catId)
                val h = snap.historical
                DispatchResult(
                    summary = "Historical Data Growth: ${h.totalEvents} total events (${h.verifiedCompletedEvents} verified completed), ${h.totalObservations} observations, ${h.growthSeries.points.size} day bucket(s), coverage=${snap.timeCoverageLabel}.",
                    limitations = "Data quality: ${h.dataQualitySummary}",
                    sourceRefs = "dashboard:historical"
                )
            }

            CommandOperationType.REPORT_COMPARE_CROSS_PLATFORM_COVERAGE -> {
                val snap = reportCoordinator.getDashboardSnapshot(platId, catId)
                val cp = snap.crossPlatform
                val breakdown = cp.coverageChart.points.joinToString("; ") { "${it.label}: ${it.value.toInt()} events (${it.note})" }
                DispatchResult(
                    summary = "Cross-Platform Coverage (${cp.verifiedDataPlatforms}/${cp.registeredPlatforms} DATA_VERIFIED): $breakdown.",
                    limitations = "HTTP 200 reachability is never treated as verified data ingestion.",
                    sourceRefs = "dashboard:cross_platform"
                )
            }

            CommandOperationType.REPORT_LATEST_EXECUTIONS -> {
                val execs = db.reportExecutionDao().getRecent(5)
                val summary = if (execs.isEmpty()) {
                    "No Phase 9 report executions recorded yet."
                } else {
                    execs.joinToString(" | ") { "${it.reportTitle} v${it.versionNumber} [${it.executionStatus}, ${it.outputFormat}]" }
                }
                DispatchResult(
                    summary = "Latest Report Executions (${execs.size}): $summary",
                    limitations = "Showing up to 5 most recent persisted report executions.",
                    sourceRefs = "report_executions:${execs.size}"
                )
            }

            CommandOperationType.REPORT_DATA_QUALITY_FINDINGS -> {
                val snap = reportCoordinator.getDashboardSnapshot(platId, catId)
                val latestInt = db.historicalIntegrityReportDao().observeRecent(1).first().firstOrNull()
                val intNote = latestInt?.let { "Latest integrity run [${it.status}]: ${it.totalRecordsChecked} checked, ${it.conflictingSourceCount} conflicting." }
                    ?: "No integrity check executed yet."
                DispatchResult(
                    summary = "Data-Quality Findings: ${snap.historical.dataQualitySummary}. $intNote Warnings/errors logged: ${snap.operational.warningActivities}.",
                    limitations = "Derived strictly from stored Room v${OmegaDatabase.CURRENT_SCHEMA_VERSION} tables.",
                    sourceRefs = "dashboard:quality"
                )
            }

            CommandOperationType.REPORT_EXPORT_FORMAT -> {
                val fmt = when {
                    intent.normalizedCommand.contains("pdf", true) -> ReportOutputFormat.PDF
                    intent.normalizedCommand.contains("html", true) -> ReportOutputFormat.HTML
                    intent.normalizedCommand.contains("csv", true) -> ReportOutputFormat.CSV
                    else -> ReportOutputFormat.JSON
                }
                val latestVer = db.reportVersionDao().getForReport(
                    db.reportDefinitionDao().getAll().firstOrNull()?.reportId ?: ""
                ).firstOrNull()
                if (latestVer != null) {
                    val exp = reportCoordinator.exportExistingVersion(latestVer.versionId, fmt, actorUid, actorRole).getOrThrow()
                    DispatchResult(
                        summary = "Exported '${exp.reportTitle}' v${exp.versionNumber} as ${exp.format}: ${exp.fileName} (${exp.fileSizeBytes} B, sha256=${exp.sha256Checksum.take(10)}).",
                        limitations = "Export validated and secret-stripped.",
                        sourceRefs = "export:${exp.exportId};version:${exp.versionId}",
                        fingerprint = exp.datasetFingerprint.take(24)
                    )
                } else {
                    val (ver, exp) = reportCoordinator.generateAndPersistReport(
                        config = ReportConfiguration(outputFormat = fmt),
                        actorUid = actorUid,
                        actorRole = actorRole,
                        alsoExportFormat = fmt
                    ).getOrThrow()
                    DispatchResult(
                        summary = "Generated and exported '${ver.title}' v${ver.versionNumber} as ${fmt.id}: ${exp?.fileName ?: "NONE"} (${exp?.fileSizeBytes ?: 0} B).",
                        limitations = "Export validated and secret-stripped.",
                        sourceRefs = "report:${ver.reportId};export:${exp?.exportId}",
                        fingerprint = ver.datasetFingerprint.take(24)
                    )
                }
            }

            CommandOperationType.MODEL_LIST_REGISTRY -> {
                val regs = db.modelRegistryDao().getAll()
                val impl = regs.count { it.implementationStatus == "IMPLEMENTED" }
                val prep = regs.size - impl
                val versions = db.modelVersionDao().count()
                val summary = regs.take(6).joinToString(" | ") { "${it.algorithmId} [${it.implementationStatus}, v${it.latestVersionNumber}, ${it.currentStatus}]" }
                DispatchResult(
                    summary = "Model Registry (${regs.size} algorithms: $impl IMPLEMENTED, $prep PREPARED_BACKEND_ONLY; $versions trained version(s)): $summary",
                    limitations = "Backend-only Stage B ML algorithms (XGBoost/LightGBM/CatBoost) require an external Python worker.",
                    sourceRefs = "model_registry:${regs.size};model_versions:$versions"
                )
            }

            CommandOperationType.MODEL_ASSESS_ELIGIBILITY,
            CommandOperationType.MODEL_PREPARE_DATASET -> {
                val targetCat = if (catId.isNullOrBlank()) "scheduled_virtual" else catId
                val (prep, snap) = modelCoordinator.assessAndPersistDataset(
                    categoryScope = targetCat,
                    platformScope = platId ?: "ALL",
                    splitStrategy = SplitStrategy.CHRONOLOGICAL_3WAY,
                    snapshotName = "CLI Snapshot $targetCat",
                    actorUid = actorUid,
                    actorRole = actorRole
                ).getOrThrow()
                DispatchResult(
                    summary = "Dataset Snapshot ${snap.snapshotId} [$targetCat/${platId ?: "ALL"}]: status=${snap.eligibilityStatus}, eligible=${snap.eligibleRecordCount} (train=${snap.trainCount}, val=${snap.validationCount}, holdout=${snap.holdoutCount}), excluded=${snap.excludedCount}, leakage=${snap.leakageDefectsCount}, fp=${snap.datasetFingerprint.take(12)}.",
                    limitations = prep.blockingReasons.joinToString("; ").ifBlank { "No eligibility blockers detected." },
                    sourceRefs = "dataset_snapshot:${snap.snapshotId}",
                    fingerprint = snap.datasetFingerprint.take(24)
                )
            }

            CommandOperationType.MODEL_START_EXPERIMENT -> {
                val algId = intent.params["algorithmId"] ?: ModelAlgorithmSpec.POISSON_BASELINE.algorithmId
                val targetCat = if (catId.isNullOrBlank()) "scheduled_virtual" else catId
                val ver = modelCoordinator.runExperiment(
                    algorithmId = algId,
                    categoryScope = targetCat,
                    platformScope = platId ?: "ALL",
                    actorUid = actorUid,
                    actorRole = actorRole
                ).getOrThrow()
                DispatchResult(
                    summary = "Experiment completed: ${ver.versionId} [${ver.lifecycleStatus}], holdout Brier=${ver.holdoutBrierScore}, LogLoss=${ver.holdoutLogLoss}, ECE=${ver.holdoutEce}.",
                    limitations = "Completed training NEVER automatically approves a model for production.",
                    sourceRefs = "model_version:${ver.versionId}",
                    fingerprint = ver.datasetFingerprint.take(24)
                )
            }

            CommandOperationType.MODEL_COMPARE_VERSIONS -> {
                val all = db.modelVersionDao().getAll()
                val sameFp = all.groupBy { it.datasetFingerprint }.values.firstOrNull { it.size >= 2 }
                if (sameFp == null) {
                    DispatchResult(
                        summary = "Model Competition unavailable: fewer than 2 trained versions share the same chronological dataset fingerprint (${all.size} total version(s)).",
                        limitations = "Fair comparison requires identical datasets and partitions.",
                        sourceRefs = "model_versions:${all.size}"
                    )
                } else {
                    val comp = modelCoordinator.compareModels(sameFp.take(5).map { it.versionId }, actorUid, actorRole).getOrThrow()
                    DispatchResult(
                        summary = comp.conclusionNotes,
                        limitations = "Do not promote based on training accuracy alone; inspect holdout calibration and governance gates.",
                        sourceRefs = "competition:${comp.competitionId}",
                        fingerprint = comp.datasetFingerprint.take(24)
                    )
                }
            }

            CommandOperationType.MODEL_DISPLAY_EVALUATION -> {
                val latest = db.modelEvaluationResultDao().getRecent(6)
                val summary = if (latest.isEmpty()) {
                    "No model evaluations recorded yet. Genuine training requires eligible verified historical data."
                } else {
                    latest.joinToString(" | ") { "${it.versionId} [${it.partitionName} n=${it.sampleSize}: Brier=${it.brierScore}, LL=${it.logLoss}, ECE=${it.expectedCalibrationError}]" }
                }
                DispatchResult(
                    summary = "Evaluation Results (${latest.size}): $summary",
                    limitations = "Includes chronological validation and independent holdout partitions only.",
                    sourceRefs = "model_evaluation_results:${latest.size}"
                )
            }

            CommandOperationType.MODEL_INSPECT_DRIFT,
            CommandOperationType.MODEL_RECOMMEND_RETRAINING -> {
                val targetVer = intent.params["versionId"]?.let { db.modelVersionDao().getById(it) }
                    ?: db.modelVersionDao().getByStatus("APPROVED").firstOrNull()
                    ?: db.modelVersionDao().getAll().firstOrNull()
                if (targetVer == null) {
                    DispatchResult(
                        summary = "No trained model version exists yet to assess drift or recommend retraining.",
                        limitations = "Honest empty state — zero models trained.",
                        sourceRefs = "drift:none"
                    )
                } else {
                    val drift = modelCoordinator.assessDrift(targetVer.versionId, actorUid = actorUid, actorRole = actorRole).getOrThrow()
                    DispatchResult(
                        summary = "Drift [${drift.driftSeverity}] for ${targetVer.versionId}: PSI=${drift.outcomePsi}, goalShift=${drift.goalRateShift}, retrainRecommended=${drift.retrainingRecommended}.",
                        limitations = drift.explanation,
                        sourceRefs = "drift:${drift.driftId};version:${targetVer.versionId}",
                        fingerprint = drift.currentFingerprint.take(24)
                    )
                }
            }

            CommandOperationType.MODEL_PERFORMANCE_HISTORY -> {
                val rows = db.performanceLedgerDao().getRecent(8)
                val summary = if (rows.isEmpty()) {
                    "Performance ledger is empty — no genuine model evaluations or decisions recorded yet."
                } else {
                    rows.joinToString(" | ") { "${it.entryType}: ${it.versionId} [${it.retrainingRecommendation}]" }
                }
                DispatchResult(
                    summary = "Performance Ledger (${rows.size}): $summary",
                    limitations = "Append-only immutable governance ledger.",
                    sourceRefs = "performance_ledger:${rows.size}"
                )
            }

            CommandOperationType.MODEL_REQUEST_PROMOTION -> {
                val targetVerId = intent.params["versionId"]
                    ?: db.modelVersionDao().getAll().firstOrNull()?.versionId
                    ?: throw IllegalStateException("No trained model version exists to request promotion for.")
                val decision = modelCoordinator.requestPromotion(targetVerId, "Command Centre promotion request", actorUid, actorRole).getOrThrow()
                DispatchResult(
                    summary = "Promotion request ${decision.decisionId} for $targetVerId -> status=${decision.decisionStatus} (pre-approval gates passed=${decision.allGatesPassed}).",
                    limitations = "Final production approval requires explicit SUPER_ADMINISTRATOR action.",
                    sourceRefs = "promotion_decision:${decision.decisionId}"
                )
            }

            CommandOperationType.MODEL_APPROVE_OR_REJECT -> {
                val targetVerId = intent.params["versionId"]
                    ?: db.modelVersionDao().getAll().firstOrNull()?.versionId
                    ?: throw IllegalStateException("No trained model version found for approval/rejection.")
                val isReject = intent.normalizedCommand.contains("reject", ignoreCase = true)
                val updated = if (isReject) {
                    modelCoordinator.rejectVersion(targetVerId, "Rejected via Command Centre", actorUid, actorRole).getOrThrow()
                } else {
                    modelCoordinator.approvePromotion(targetVerId, "Approved via Command Centre", actorUid, actorRole).getOrThrow()
                }
                DispatchResult(
                    summary = "Model version ${updated.versionId} transitioned to ${updated.lifecycleStatus}.",
                    limitations = "Immutable promotion decision and audit trail recorded.",
                    sourceRefs = "model_version:${updated.versionId}"
                )
            }

            CommandOperationType.MODEL_ROLLBACK_APPROVED -> {
                val targetVerId = intent.params["versionId"]
                    ?: throw IllegalStateException("Include the target version ID to roll back an approved model.")
                val target = db.modelVersionDao().getById(targetVerId)
                    ?: throw IllegalStateException("Target version '$targetVerId' not found.")
                val restored = modelCoordinator.rollbackModel(target.modelId, targetVerId, "Rollback via Command Centre", actorUid, actorRole).getOrThrow()
                DispatchResult(
                    summary = "Rolled back model ${restored.modelId} to ${restored.versionId} [${restored.lifecycleStatus}].",
                    limitations = "Artifact integrity verified prior to rollback.",
                    sourceRefs = "model_version:${restored.versionId}"
                )
            }

            CommandOperationType.SYSTEM_HEALTH_REPORT -> {
                val health = com.example.data.security.OmegaSystemHealthChecker.inspect(db)
                val scheds = db.operationalScheduleDao().countEnabled()
                val jobs = db.jobExecutionDao().count()
                val errors24 = db.systemActivityDao().countErrorsSince(System.currentTimeMillis() - 86_400_000L)
                val cpApproved = db.crossPlatformEventIdentityDao().countActiveApproved()
                val reportCount = db.reportDefinitionDao().count()
                DispatchResult(
                    summary = "System Health [${health.overallStatus}] (Room v${health.schemaVersion}, ${health.journalMode}, quick_check=${health.databaseQuickCheck}, fk_violations=${health.foreignKeyViolations}): ${health.configuredPlatformsCount + health.notConfiguredPlatformsCount} platforms (${health.dataVerifiedPlatformsCount} DATA_VERIFIED, ${health.notConfiguredPlatformsCount} NOT_CONFIGURED), ${health.historicalEventsCount} vault events, $cpApproved approved cross-platform identities, $reportCount reports, ${health.modelVersionsCount} model version(s), $jobs job(s) (${health.staleRunningJobsCount} stale), $scheds enabled schedule(s), $errors24 error(s) in 24h.",
                    limitations = health.diagnosticsNotes.joinToString(" | ").ifBlank { "All counters and PRAGMA integrity checks sourced directly from Room SQLite v${health.schemaVersion}." },
                    sourceRefs = "health:${health.overallStatus};room_v${health.schemaVersion};quick_check:${health.databaseQuickCheck};fk:${health.foreignKeyViolations};stale:${health.staleRunningJobsCount}"
                )
            }

            CommandOperationType.ERROR_INCIDENT_INSPECTION -> {
                val errs = db.systemActivityDao().countErrorsSince(System.currentTimeMillis() - 86_400_000L)
                val failedJobs = db.jobExecutionDao().countByStatus(JobStatus.FAILED.name)
                val rejected = db.normalizedEventDao().getCountByStatus(EventVerificationStatus.REJECTED.name)
                DispatchResult(
                    summary = "Incidents: $errs error activity record(s) (24h), $failedJobs failed job(s), $rejected rejected event(s).",
                    limitations = "Inspect Operations Monitor -> Jobs / Alerts for exact failure messages.",
                    sourceRefs = "errors:$errs;failed_jobs:$failedJobs;rejected:$rejected"
                )
            }

            CommandOperationType.LIST_JOBS -> {
                val active = db.jobExecutionDao().getActiveJobs().size
                val total = db.jobExecutionDao().count()
                val failed = db.jobExecutionDao().countByStatus(JobStatus.FAILED.name)
                val completed = db.jobExecutionDao().countByStatus(JobStatus.COMPLETED.name)
                DispatchResult(
                    summary = "Job Queue: $total total ($active active, $completed completed, $failed failed). Open Operations Monitor for full timeline & controls.",
                    limitations = "Live database counts.",
                    sourceRefs = "job_executions:$total"
                )
            }

            CommandOperationType.LIST_SCHEDULES -> {
                val all = db.operationalScheduleDao().getAll()
                val lines = all.take(5).joinToString(" | ") { "${it.scheduleId}: ${it.name} [${if (it.isEnabled) "ON" else "OFF"}, every ${it.frequencyMinutes}m]" }
                DispatchResult(
                    summary = "Schedules (${all.size}): ${lines.ifBlank { "No recurring schedules configured yet." }}",
                    limitations = "Scheduled operations never fabricate data for NOT_CONFIGURED platforms.",
                    sourceRefs = "operational_schedules:${all.size}"
                )
            }

            CommandOperationType.CREATE_SCHEDULE -> {
                val freq = (intent.params["frequencyMinutes"]?.toIntOrNull() ?: 60).coerceAtLeast(15)
                val tz = intent.params["timezoneId"] ?: "UTC"
                val opToSchedule = when {
                    intent.normalizedCommand.contains("integrity", true) -> CommandOperationType.HISTORICAL_INTEGRITY_CHECK
                    intent.normalizedCommand.contains("pattern", true) -> CommandOperationType.RUN_PATTERN_ANALYSIS
                    intent.normalizedCommand.contains("stat", true) -> CommandOperationType.RUN_STATISTICAL_ANALYSIS
                    intent.normalizedCommand.contains("export json", true) -> CommandOperationType.EXPORT_HISTORICAL_JSON
                    intent.normalizedCommand.contains("export", true) -> CommandOperationType.EXPORT_HISTORICAL_CSV
                    else -> CommandOperationType.PLATFORM_CONNECTION_DIAGNOSTICS
                }
                val s = schedulerService.createOrUpdateSchedule(
                    ScheduleRequest(
                        name = "${opToSchedule.label} (${freq}m)",
                        operationType = opToSchedule,
                        targetPlatform = platId ?: "ALL",
                        targetCategory = catId ?: "ALL",
                        frequencyMinutes = freq,
                        timezoneId = tz
                    ),
                    actorUid = actorUid,
                    actorRole = actorRole
                ).getOrThrow()
                DispatchResult(
                    summary = "Created schedule ${s.scheduleId}: ${s.name}, tz=${s.timezoneId}, next=${ScheduleTimeCalculator.formatInTimezone(s.nextExecutionAtMs, s.timezoneId)}.",
                    limitations = "Enforced via WorkManager periodic work.",
                    sourceRefs = "schedule:${s.scheduleId}"
                )
            }

            CommandOperationType.PAUSE_SCHEDULE,
            CommandOperationType.ENABLE_SCHEDULE -> {
                val sid = intent.params["scheduleId"] ?: throw IllegalArgumentException("Schedule ID required.")
                val enable = intent.operationType == CommandOperationType.ENABLE_SCHEDULE
                val updated = schedulerService.setScheduleEnabled(sid, enable, actorUid, actorRole).getOrThrow()
                DispatchResult(
                    summary = "Schedule ${updated.scheduleId} (${updated.name}) is now ${if (enable) "ENABLED" else "PAUSED"}.",
                    limitations = "WorkManager updated.",
                    sourceRefs = "schedule:${updated.scheduleId}"
                )
            }

            CommandOperationType.DELETE_SCHEDULE -> {
                val sid = intent.params["scheduleId"] ?: throw IllegalArgumentException("Schedule ID required.")
                schedulerService.deleteSchedule(sid, actorUid, actorRole).getOrThrow()
                DispatchResult(
                    summary = "Schedule $sid deleted and periodic WorkManager task cancelled.",
                    limitations = "Confirmed destructive operation; audit record preserved.",
                    sourceRefs = "schedule_deleted:$sid"
                )
            }

            CommandOperationType.CLEAR_COMMAND_HISTORY -> {
                onClearLegacyHistory(actorUid)
                DispatchResult(
                    summary = "Legacy command log cleared for current operator session. Durable command_execution_records and audit_trail remain immutable.",
                    limitations = "Audit records are never deleted.",
                    sourceRefs = "command_logs:cleared"
                )
            }

            else -> throw UnsupportedOperationException("Operation '${intent.operationType.name}' has no registered handler.")
        }
    }

    private suspend fun isCancelRequested(jobId: String): Boolean {
        if (cancellationFlags[jobId] == true) return true
        val cur = db.jobExecutionDao().getById(jobId)?.currentStatus
        return cur == JobStatus.CANCEL_REQUESTED.name || cur == JobStatus.CANCELLED.name
    }

    private suspend fun finalizeCancelled(
        jobId: String,
        executionId: String,
        intent: ParsedCommandIntent,
        actorUid: String,
        actorRole: UserRole,
        auditRef: String,
        startMs: Long
    ): CommandExecutionOutcomeP7 {
        val endMs = System.currentTimeMillis()
        transitionJob(jobId, JobStatus.CANCELLED, 100, "Cancelled", actorUid, actorRole, completedAtMs = endMs)
        persistCommandRecord(
            executionId = executionId,
            intent = intent,
            actorUid = actorUid,
            actorRole = actorRole,
            status = "CANCELLED",
            jobId = jobId,
            resultSummary = "Job $jobId was cancelled and did not report completion.",
            limitations = "Cancelled jobs are never recorded as COMPLETED.",
            sourceRefs = "job:$jobId",
            durationMs = endMs - startMs,
            auditRef = auditRef,
            createdAtMs = startMs,
            completedAtMs = endMs
        )
        cancellationFlags.remove(jobId)
        return CommandExecutionOutcomeP7(
            executionId = executionId,
            operationType = intent.operationType,
            riskLevel = intent.operationType.riskLevel,
            executionStatus = "CANCELLED",
            jobId = jobId,
            resultSummary = "Job $jobId was cancelled.",
            sourceReferences = "job:$jobId",
            durationMs = endMs - startMs,
            auditRef = auditRef
        )
    }

    private suspend fun transitionJob(
        jobId: String,
        toState: JobStatus,
        progressPct: Int,
        progressLabel: String,
        actorUid: String,
        actorRole: UserRole,
        resultSummary: String? = null,
        errorDetails: String? = null,
        completedAtMs: Long? = null
    ) {
        val now = System.currentTimeMillis()
        db.withTransaction {
            val current = db.jobExecutionDao().getById(jobId) ?: return@withTransaction
            val from = JobStatus.fromRaw(current.currentStatus)
            if (!from.canTransitionTo(toState)) return@withTransaction
            db.jobExecutionDao().update(
                current.copy(
                    currentStatus = toState.name,
                    progressPercent = progressPct.coerceIn(0, 100),
                    progressLabel = progressLabel,
                    resultSummary = resultSummary ?: current.resultSummary,
                    errorDetails = errorDetails ?: current.errorDetails,
                    startedAtMs = if (toState == JobStatus.RUNNING) (current.startedAtMs ?: now) else current.startedAtMs,
                    completedAtMs = completedAtMs ?: current.completedAtMs,
                    updatedAtMs = now
                )
            )
            db.jobStateTransitionDao().append(
                JobStateTransitionEntity(
                    transitionId = "tr-${UUID.randomUUID().toString().take(12)}",
                    jobId = jobId,
                    fromState = from.name,
                    toState = toState.name,
                    reason = progressLabel,
                    actorUid = actorUid,
                    actorRole = actorRole.wireValue,
                    transitionedAtMs = now
                )
            )
        }
    }

    private suspend fun persistCommandRecord(
        executionId: String,
        intent: ParsedCommandIntent,
        actorUid: String,
        actorRole: UserRole,
        status: String,
        jobId: String? = null,
        confirmationId: String? = null,
        resultSummary: String,
        errorDetails: String? = null,
        limitations: String = "",
        sourceRefs: String = "none",
        fingerprint: String? = null,
        durationMs: Long,
        auditRef: String,
        createdAtMs: Long,
        completedAtMs: Long?
    ) {
        db.withTransaction {
            persistCommandRecordInternal(
                executionId, intent, actorUid, actorRole, status, jobId, confirmationId,
                resultSummary, errorDetails, limitations, sourceRefs, fingerprint, durationMs, auditRef, createdAtMs, completedAtMs
            )
        }
    }

    private suspend fun persistCommandRecordInternal(
        executionId: String,
        intent: ParsedCommandIntent,
        actorUid: String,
        actorRole: UserRole,
        status: String,
        jobId: String? = null,
        confirmationId: String? = null,
        resultSummary: String,
        errorDetails: String? = null,
        limitations: String = "",
        sourceRefs: String = "none",
        fingerprint: String? = null,
        durationMs: Long,
        auditRef: String,
        createdAtMs: Long,
        completedAtMs: Long?
    ) {
        db.commandExecutionRecordDao().insert(
            CommandExecutionRecordEntity(
                executionId = executionId,
                originalCommand = intent.originalCommand.ifBlank { "(empty)" },
                normalizedCommand = intent.normalizedCommand.ifBlank { "(empty)" },
                operationType = intent.operationType.name,
                riskLevel = intent.operationType.riskLevel.name,
                requiredRole = intent.operationType.requiredRole.wireValue,
                extractedParamsJson = intent.paramsJson,
                targetPlatform = intent.targetPlatform,
                targetCategory = intent.targetCategory,
                targetTimeframe = intent.targetTimeframe,
                responsibleUid = actorUid,
                responsibleRole = actorRole.wireValue,
                executionStatus = status,
                jobId = jobId,
                confirmationId = confirmationId,
                resultSummary = resultSummary,
                errorDetails = errorDetails,
                limitations = limitations,
                sourceReferences = sourceRefs,
                datasetFingerprint = fingerprint,
                durationMs = durationMs.coerceAtLeast(0L),
                auditRef = auditRef,
                createdAtMs = createdAtMs,
                completedAtMs = completedAtMs
            )
        )
        db.auditTrailDao().append(
            AuditTrailEntity(
                auditId = auditRef,
                actorUid = actorUid,
                actorRole = actorRole.wireValue,
                action = "COMMAND_${status}",
                targetType = "COMMAND_EXECUTION",
                targetId = executionId,
                outcome = status,
                details = "${intent.operationType.name} (${intent.operationType.riskLevel.name}): ${resultSummary.take(200)}",
                createdAtMs = completedAtMs ?: createdAtMs
            )
        )
        db.systemActivityDao().insert(
            SystemActivityEntity(
                activityId = "act-${UUID.randomUUID().toString().take(8)}",
                activityType = "COMMAND_$status",
                platformId = intent.params["platformId"]?.takeIf { it != "ALL" && it != "UNSPECIFIED" },
                summary = "Command [${intent.operationType.label}] -> $status (${durationMs}ms)",
                severity = when (status) {
                    "EXECUTED" -> ActivitySeverity.SUCCESS.name
                    "DENIED", "FAILED" -> ActivitySeverity.ERROR.name
                    "CONFIRMATION_REQUIRED", "UNSUPPORTED", "INVALID" -> ActivitySeverity.WARNING.name
                    else -> ActivitySeverity.INFO.name
                },
                createdAtMs = completedAtMs ?: createdAtMs
            )
        )
    }
}
