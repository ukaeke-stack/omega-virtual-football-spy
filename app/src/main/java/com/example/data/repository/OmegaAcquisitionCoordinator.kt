package com.example.data.repository

import androidx.room.withTransaction
import com.example.data.local.AcquisitionTaskHistoryEntity
import com.example.data.local.ConnectionTestHistoryEntity
import com.example.data.local.ImportJobEntity
import com.example.data.local.ObservationSessionEntity
import com.example.data.local.OmegaDatabase
import com.example.data.local.PlatformEntity
import com.example.data.local.SourceConfigEntity
import com.example.data.local.SourceDiagnosticEntity
import com.example.data.local.SystemActivityEntity
import com.example.data.local.SystemNotificationEntity
import com.example.data.model.AcquisitionTaskStatus
import com.example.data.model.ActivitySeverity
import com.example.data.model.AuthScheme
import com.example.data.model.ImportJobStatus
import com.example.data.model.IntegrationMethod
import com.example.data.model.ObservationSessionStatus
import com.example.data.model.PlatformConnectionStatus
import com.example.data.model.UserRole
import com.example.data.model.VirtualCategory
import com.example.data.phase3.EventProcessingPipeline
import com.example.data.remote.ImportPreviewResult
import com.example.data.remote.ManualImportValidator
import com.example.data.remote.PlatformConnectorTester
import com.example.data.security.CredentialVault
import com.example.data.security.SourceUrlValidator
import com.example.worker.AcquisitionScheduler
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

/**
 * Coordinates Phase 2 data acquisition operations:
 * - Multi-stage reachability & data verification checks
 * - Observation session lifecycle (Start, Pause, Resume, Stop + elapsed active duration)
 * - Background WorkManager scheduling
 * - Manual CSV/JSON import validation, duplicate detection, and job tracking
 */
class OmegaAcquisitionCoordinator(
    private val localDb: OmegaDatabase,
    private val connectorTester: PlatformConnectorTester,
    private val credentialVault: CredentialVault,
    private val scheduler: AcquisitionScheduler,
    private val urlValidator: SourceUrlValidator
) {
    private val eventPipeline = EventProcessingPipeline(localDb)

    suspend fun executeConnectionCheck(
        platformId: String,
        verifyData: Boolean,
        actorUid: String,
        actorRole: UserRole,
        auditCallback: suspend (action: String, targetType: String, targetId: String, outcome: String, details: String) -> Unit
    ): Result<PlatformEntity> {
        val platform = localDb.platformDao().getById(platformId)
            ?: return Result.failure(IllegalArgumentException("Platform '$platformId' not found."))

        if (!platform.isEnabled) {
            return Result.failure(IllegalStateException("${platform.name} is currently disabled by operator."))
        }

        val config = localDb.sourceConfigDao().getByPlatformId(platformId) ?: SourceConfigEntity(
            platformId = platform.platformId,
            platformCategory = platform.platformCategory,
            integrationMethod = IntegrationMethod.fromRaw(platform.integrationType).id,
            apiEndpointUrl = platform.endpointUrl
        )

        // Bind this acquisition to the session that existed when the check began.
        // Looking up the session after the network request could incorrectly attach
        // an older response to a session started while the request was in flight.
        val activeSession = localDb.observationSessionDao().getOpenSessionForPlatform(platformId)
        if (verifyData && activeSession?.sessionStatus == ObservationSessionStatus.PAUSED.name) {
            return Result.failure(
                IllegalStateException("Observation is paused for ${platform.name}; resume the session before retrieving event data.")
            )
        }

        val attemptMs = System.currentTimeMillis()
        localDb.platformDao().upsert(
            platform.copy(
                connectionStatus = PlatformConnectionStatus.CONNECTING.name,
                lastAttemptedObservationMs = attemptMs,
                updatedAtMs = attemptMs
            )
        )

        val authScheme = AuthScheme.fromRaw(config.authScheme)
        val alias = config.credentialAlias.ifBlank { "cred_${platform.platformId}" }
        val authHeader = credentialVault.buildAuthHeader(alias, authScheme, config.authHeaderName)
        val previousHash = localDb.connectionTestHistoryDao().getLatestForPlatform(platformId)?.contentHash

        val outcome = connectorTester.executeAcquisitionCheck(
            platform = platform,
            config = config,
            verifyData = verifyData,
            authHeader = authHeader,
            previousContentHash = previousHash
        )

        val now = System.currentTimeMillis()
        val method = IntegrationMethod.fromRaw(config.integrationMethod.ifBlank { platform.integrationType })

        // The synchronous/manual path uses one local transaction for Phase 3,
        // connection history, platform status, diagnostics and activity records.
        // Remote audit callbacks run only after the local transaction commits.
        var persistedOutcome = outcome
        var pipelineSummary = ""
        var finalPlatform = platform
        try {
            localDb.withTransaction {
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
                    val proc = eventPipeline.processAcquiredPayload(
                        platformId = platformId,
                        acquisitionMethod = method.id,
                        rawPayload = outcome.rawPayload,
                        sourceReference = outcome.sourceReference ?: config.apiEndpointUrl.ifBlank { config.websiteUrl },
                        defaultCategoryId = activeSession?.categoryId ?: VirtualCategory.SCHEDULED_VIRTUAL.id,
                        observedAtMs = now,
                        sessionId = activeSession?.sessionId
                    )
                    pipelineSummary = " | Phase 3 normalized ${proc.recordsNormalized}/${proc.recordsReceived} (${proc.recordsVerified} verified, ${proc.recordsPartiallyVerified} partial, ${proc.recordsDuplicated} dup, ${proc.recordsRejected} rejected)"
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

            localDb.connectionTestHistoryDao().insert(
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
                    summaryMessage = persistedOutcome.message,
                    failureReason = persistedOutcome.failureReason,
                    testedAtMs = now
                )
            )

            val recentTests = localDb.connectionTestHistoryDao().getRecentForPlatform(platformId, 10)
            val reliability = if (recentTests.isEmpty()) 0 else {
                val sum = recentTests.sumOf { t ->
                    when (PlatformConnectionStatus.fromRaw(t.resultingStatus)) {
                        PlatformConnectionStatus.DATA_VERIFIED -> 100
                        PlatformConnectionStatus.HTTP_REACHABLE -> 45
                        PlatformConnectionStatus.TEMPORARILY_UNAVAILABLE -> 25
                        else -> 0
                    }
                }
                (sum / recentTests.size).coerceIn(0, 100)
            }

            val updatedErrorHistory = if (!isDataVerified) {
                val entry = "[${formatTime(now)}] ${persistedOutcome.resultingStatus.label}: ${persistedOutcome.message}"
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

            val updated = platform.copy(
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
            localDb.platformDao().upsert(updated)

            finalPlatform = localDb.platformDao().getById(platformId) ?: updated

            localDb.sourceDiagnosticDao().insert(
                SourceDiagnosticEntity(
                    diagnosticId = "diag-${UUID.randomUUID().toString().take(10)}",
                    platformId = platformId,
                    diagnosticType = if (verifyData) "DATA_INTEGRATION_TEST" else "REACHABILITY_PROBE",
                    severity = when {
                        isDataVerified -> ActivitySeverity.SUCCESS.name
                        isReachable -> ActivitySeverity.INFO.name
                        else -> ActivitySeverity.WARNING.name
                    },
                    httpCode = persistedOutcome.httpCode,
                    latencyMs = persistedOutcome.latencyMs,
                    payloadFingerprint = persistedOutcome.contentHash,
                    message = persistedOutcome.message + pipelineSummary,
                    createdAtMs = now
                )
            )

            localDb.systemActivityDao().insert(
                SystemActivityEntity(
                    activityId = "act-${UUID.randomUUID().toString().take(8)}",
                    activityType = if (verifyData) "DATA_INTEGRATION_TESTED" else "REACHABILITY_TESTED",
                    platformId = finalPlatform.platformId,
                    summary = "${finalPlatform.name}: ${persistedOutcome.message}$pipelineSummary",
                    severity = when {
                        isDataVerified -> ActivitySeverity.SUCCESS.name
                        isReachable -> ActivitySeverity.INFO.name
                        else -> ActivitySeverity.WARNING.name
                    },
                    createdAtMs = now
                )
            )

            if (!isDataVerified) {
                localDb.systemNotificationDao().insert(
                    SystemNotificationEntity(
                        notificationId = "notif-${UUID.randomUUID().toString().take(8)}",
                        title = if (isReachable) "${finalPlatform.name} HTTP Reachable (Data Unverified)" else "${finalPlatform.name} Connection Alert",
                        message = persistedOutcome.message,
                        severity = when {
                            persistedOutcome.resultingStatus == PlatformConnectionStatus.ERROR -> "ERROR"
                            isReachable -> "INFO"
                            else -> "WARNING"
                        },
                        category = "CONNECTION",
                        createdAtMs = now
                    )
                )
            }
            }
        } catch (inactive: com.example.data.phase3.InactiveObservationSessionException) {
            // The pipeline transaction rolled back. Restore the pre-request
            // platform status and do not publish a successful connection result.
            val discardedAt = System.currentTimeMillis()
            localDb.platformDao().upsert(
                platform.copy(
                    lastAttemptedObservationMs = discardedAt,
                    updatedAtMs = discardedAt
                )
            )
            return Result.failure(inactive)
        }

        auditCallback(
            if (verifyData) "DATA_INTEGRATION_TESTED" else "REACHABILITY_TESTED",
            "PLATFORM",
            finalPlatform.platformId,
            persistedOutcome.resultingStatus.name,
            persistedOutcome.message + pipelineSummary
        )

        return Result.success(finalPlatform)
    }

    suspend fun saveSourceConfiguration(
        platformId: String,
        platformCategory: String,
        integrationMethod: String,
        websiteUrl: String,
        apiEndpointUrl: String,
        authScheme: String,
        authHeaderName: String,
        newSecret: String?,
        clearStoredSecret: Boolean,
        rateLimitRpm: Int,
        connectTimeoutSec: Int,
        retryLimit: Int,
        checkIntervalMinutes: Int,
        experimentalEndpoint: Boolean,
        allowWebObservation: Boolean,
        monitoringEnabled: Boolean,
        actorRole: UserRole,
        auditCallback: suspend (action: String, targetType: String, targetId: String, outcome: String, details: String) -> Unit
    ): Result<PlatformEntity> {
        if (!actorRole.canManagePlatforms() && !actorRole.canOperateObservations()) {
            auditCallback("PLATFORM_CONFIG_DENIED", "PLATFORM", platformId, "PERMISSION_DENIED", "Role ${actorRole.label} cannot modify source configuration.")
            return Result.failure(SecurityException("Permission denied: Analyst or Administrator role required to modify source configuration."))
        }

        val existing = localDb.platformDao().getById(platformId)
            ?: return Result.failure(IllegalArgumentException("Unknown platform: $platformId"))

        val webValidation = urlValidator.validateOptional(websiteUrl)
        if (!webValidation.isValid) {
            return Result.failure(IllegalArgumentException("Website URL invalid: ${webValidation.errorReason}"))
        }
        val apiValidation = urlValidator.validateOptional(apiEndpointUrl)
        if (!apiValidation.isValid) {
            return Result.failure(IllegalArgumentException("API Endpoint invalid: ${apiValidation.errorReason}"))
        }

        val method = IntegrationMethod.fromRaw(integrationMethod)
        val scheme = AuthScheme.fromRaw(authScheme)
        val existingConfig = localDb.sourceConfigDao().getByPlatformId(platformId)
        val alias = existingConfig?.credentialAlias?.takeIf { it.isNotBlank() } ?: "cred_$platformId"

        if (clearStoredSecret) {
            credentialVault.clearSecret(alias)
        } else if (!newSecret.isNullOrBlank()) {
            credentialVault.storeSecret(alias, newSecret)
        }
        val hasSecret = credentialVault.hasSecret(alias)

        val now = System.currentTimeMillis()
        val primaryUrl = apiValidation.normalizedUrl.ifBlank { webValidation.normalizedUrl }
        val safeInterval = checkIntervalMinutes.coerceIn(15, 1440)
        val configEntity = SourceConfigEntity(
            platformId = platformId,
            platformCategory = platformCategory.ifBlank { existing.platformCategory },
            integrationMethod = method.id,
            websiteUrl = webValidation.normalizedUrl,
            apiEndpointUrl = apiValidation.normalizedUrl,
            authScheme = scheme.id,
            authHeaderName = authHeaderName.trim().ifBlank { scheme.defaultHeader },
            credentialAlias = alias,
            hasCredentials = hasSecret,
            rateLimitRpm = rateLimitRpm.coerceIn(1, 120),
            connectTimeoutSec = connectTimeoutSec.coerceIn(3, 30),
            retryLimit = retryLimit.coerceIn(0, 5),
            checkIntervalMinutes = safeInterval,
            experimentalEndpoint = experimentalEndpoint,
            allowWebObservation = allowWebObservation,
            updatedAtMs = now
        )
        localDb.sourceConfigDao().upsert(configEntity)

        val urlChanged = primaryUrl != existing.endpointUrl || method.id != existing.integrationType
        val nextStatus = when {
            !existing.isEnabled -> PlatformConnectionStatus.DISCONNECTED.name
            method == IntegrationMethod.MANUAL_IMPORT && primaryUrl.isBlank() -> PlatformConnectionStatus.NOT_CONFIGURED.name
            primaryUrl.isBlank() -> PlatformConnectionStatus.NOT_CONFIGURED.name
            urlChanged -> PlatformConnectionStatus.DISCONNECTED.name
            else -> existing.connectionStatus
        }

        val updatedPlatform = existing.copy(
            platformCategory = configEntity.platformCategory,
            integrationType = method.id,
            endpointUrl = primaryUrl,
            monitoringEnabled = monitoringEnabled && existing.isEnabled,
            monitoringStatus = if (monitoringEnabled && existing.isEnabled) "SCHEDULED_EVERY_${safeInterval}M" else "IDLE",
            connectionStatus = nextStatus,
            dataAvailability = when {
                method == IntegrationMethod.MANUAL_IMPORT && existing.lastSuccessfulObservationMs == null -> "MANUAL_IMPORT_READY"
                primaryUrl.isBlank() -> "PHASE_2_AWAITING_SOURCE_CONFIG"
                urlChanged -> "CONFIG_UPDATED_VERIFY_REQUIRED"
                else -> existing.dataAvailability
            },
            updatedAtMs = now
        )
        localDb.platformDao().upsert(updatedPlatform)

        if (updatedPlatform.monitoringEnabled) {
            val openSession = localDb.observationSessionDao().getOpenSessionForPlatform(platformId)
            scheduler.schedulePeriodicPlatformCheck(platformId, safeInterval, openSession?.sessionId, verifyData = true)
        } else {
            scheduler.cancelPlatformWork(platformId)
        }

        localDb.systemActivityDao().insert(
            SystemActivityEntity(
                activityId = "act-${UUID.randomUUID().toString().take(8)}",
                activityType = "SOURCE_CONFIG_UPDATED",
                platformId = platformId,
                summary = "Saved ${updatedPlatform.name} (${method.label}, auth=${scheme.label}, monitoring=${updatedPlatform.monitoringEnabled}).",
                severity = ActivitySeverity.INFO.name,
                createdAtMs = now
            )
        )
        auditCallback(
            "SOURCE_CONFIG_UPDATED",
            "PLATFORM",
            platformId,
            "SUCCESS",
            "Method=${method.id}; Auth=${scheme.id}; Monitoring=${updatedPlatform.monitoringEnabled}; Interval=${safeInterval}m"
        )
        return Result.success(updatedPlatform)
    }

    suspend fun togglePlatformEnabled(
        platformId: String,
        enabled: Boolean,
        actorRole: UserRole,
        auditCallback: suspend (action: String, targetType: String, targetId: String, outcome: String, details: String) -> Unit
    ): Result<PlatformEntity> {
        if (!actorRole.canOperateObservations()) {
            return Result.failure(SecurityException("Permission denied: Analyst or Administrator role required to enable/disable sources."))
        }
        val existing = localDb.platformDao().getById(platformId)
            ?: return Result.failure(IllegalArgumentException("Unknown platform: $platformId"))

        val now = System.currentTimeMillis()
        if (!enabled) {
            scheduler.cancelPlatformWork(platformId)
            val open = localDb.observationSessionDao().getOpenSessionForPlatform(platformId)
            if (open != null && open.sessionStatus == ObservationSessionStatus.ACTIVE.name) {
                val activeDelta = (now - (open.pausedAtMs ?: open.startedAtMs)).coerceAtLeast(0L)
                localDb.observationSessionDao().upsert(
                    open.copy(
                        sessionStatus = ObservationSessionStatus.PAUSED.name,
                        pausedAtMs = now,
                        accumulatedActiveMs = open.accumulatedActiveMs + activeDelta,
                        lastActivity = "Paused automatically because source was disabled."
                    )
                )
            }
        }

        val updated = existing.copy(
            isEnabled = enabled,
            monitoringEnabled = if (!enabled) false else existing.monitoringEnabled,
            monitoringStatus = if (!enabled) "DISABLED_BY_OPERATOR" else "IDLE",
            connectionStatus = if (!enabled) PlatformConnectionStatus.DISCONNECTED.name else {
                if (existing.endpointUrl.isBlank()) PlatformConnectionStatus.NOT_CONFIGURED.name else existing.connectionStatus
            },
            updatedAtMs = now
        )
        localDb.platformDao().upsert(updated)
        auditCallback(
            if (enabled) "SOURCE_ENABLED" else "SOURCE_DISABLED",
            "PLATFORM",
            platformId,
            "SUCCESS",
            "${updated.name} enabled=$enabled"
        )
        return Result.success(updated)
    }

    suspend fun startSession(
        platformId: String,
        categoryId: String,
        schedulePeriodic: Boolean,
        actorRole: UserRole,
        auditCallback: suspend (action: String, targetType: String, targetId: String, outcome: String, details: String) -> Unit
    ): Result<ObservationSessionEntity> {
        if (!actorRole.canOperateObservations()) {
            return Result.failure(SecurityException("Permission denied: Analyst or Administrator role required to start observation sessions."))
        }
        val platform = localDb.platformDao().getById(platformId)
            ?: return Result.failure(IllegalArgumentException("Unknown platform '$platformId'."))
        if (!platform.isEnabled) {
            return Result.failure(IllegalStateException("${platform.name} is disabled. Re-enable the source before starting observation."))
        }
        val category = VirtualCategory.fromId(categoryId)
            ?: return Result.failure(IllegalArgumentException("Invalid virtual category '$categoryId'."))

        val config = localDb.sourceConfigDao().getByPlatformId(platformId)
        val method = IntegrationMethod.fromRaw(config?.integrationMethod ?: platform.integrationType)
        val now = System.currentTimeMillis()
        val sessionId = "sess-${UUID.randomUUID().toString().take(10)}"
        val startLog = "[${formatTime(now)}] Session started for ${platform.name} (${category.shortName}) via ${method.label}."
        val session = ObservationSessionEntity(
            sessionId = sessionId,
            platformId = platformId,
            categoryId = category.id,
            observationMethod = method.id,
            startedAtMs = now,
            pausedAtMs = null,
            accumulatedActiveMs = 0L,
            endedAtMs = null,
            sessionStatus = ObservationSessionStatus.ACTIVE.name,
            lastActivity = startLog,
            executionHistory = startLog
        )
        try {
            // Serialize the open-session check and insert. Two concurrent start
            // requests must not create overlapping sessions for one platform.
            localDb.withTransaction {
                val existingOpen = localDb.observationSessionDao().getOpenSessionForPlatform(platformId)
                if (existingOpen != null) {
                    throw IllegalStateException(
                        "${platform.name} already has an open observation session (${existingOpen.sessionStatus})."
                    )
                }
                localDb.observationSessionDao().upsert(session)
            }
        } catch (conflict: IllegalStateException) {
            return Result.failure(conflict)
        }

        val workId = if (schedulePeriodic) {
            val interval = config?.checkIntervalMinutes?.coerceIn(15, 1440) ?: 30
            scheduler.schedulePeriodicPlatformCheck(platformId, interval, sessionId, verifyData = true)
        } else {
            scheduler.enqueueImmediatePlatformCheck(platformId, sessionId, verifyData = true)
        }

        localDb.acquisitionTaskHistoryDao().upsert(
            AcquisitionTaskHistoryEntity(
                taskId = "task-${UUID.randomUUID().toString().take(10)}",
                workRequestId = workId,
                uniqueWorkName = if (schedulePeriodic) "omega_periodic_$platformId" else "omega_once_$platformId",
                platformId = platformId,
                sessionId = sessionId,
                triggerType = if (schedulePeriodic) "PERIODIC" else "ONE_TIME",
                taskStatus = AcquisitionTaskStatus.ENQUEUED.name,
                executionSummary = "Enqueued WorkManager check for session $sessionId.",
                scheduledAtMs = now
            )
        )
        localDb.systemActivityDao().insert(
            SystemActivityEntity(
                activityId = "act-${UUID.randomUUID().toString().take(8)}",
                activityType = "OBSERVATION_SESSION_STARTED",
                platformId = platformId,
                categoryId = category.id,
                summary = startLog,
                severity = ActivitySeverity.INFO.name,
                createdAtMs = now
            )
        )
        auditCallback("OBSERVATION_SESSION_STARTED", "SESSION", sessionId, "ACTIVE", startLog)
        return Result.success(session)
    }

    suspend fun pauseSession(
        sessionId: String,
        actorRole: UserRole,
        auditCallback: suspend (action: String, targetType: String, targetId: String, outcome: String, details: String) -> Unit
    ): Result<ObservationSessionEntity> {
        if (!actorRole.canOperateObservations()) {
            return Result.failure(SecurityException("Permission denied: Analyst or Administrator role required."))
        }
        val updated = try {
            localDb.withTransaction {
                val session = localDb.observationSessionDao().getById(sessionId)
                    ?: throw IllegalArgumentException("Observation session not found.")
                if (session.sessionStatus != ObservationSessionStatus.ACTIVE.name) {
                    throw IllegalStateException("Only ACTIVE sessions can be paused.")
                }
                val now = System.currentTimeMillis()
                val segmentStart = session.pausedAtMs ?: session.startedAtMs
                val delta = (now - segmentStart).coerceAtLeast(0L)
                val line = "[${formatTime(now)}] Session paused (elapsed ${delta / 1000}s in segment)."
                session.copy(
                    sessionStatus = ObservationSessionStatus.PAUSED.name,
                    pausedAtMs = now,
                    accumulatedActiveMs = session.accumulatedActiveMs + delta,
                    lastActivity = line,
                    executionHistory = "$line\n${session.executionHistory}".take(2500)
                ).also { localDb.observationSessionDao().upsert(it) }
            }
        } catch (failure: IllegalArgumentException) {
            return Result.failure(failure)
        } catch (failure: IllegalStateException) {
            return Result.failure(failure)
        }
        auditCallback("OBSERVATION_SESSION_PAUSED", "SESSION", sessionId, "PAUSED", updated.lastActivity)
        return Result.success(updated)
    }

    suspend fun resumeSession(
        sessionId: String,
        actorRole: UserRole,
        auditCallback: suspend (action: String, targetType: String, targetId: String, outcome: String, details: String) -> Unit
    ): Result<ObservationSessionEntity> {
        if (!actorRole.canOperateObservations()) {
            return Result.failure(SecurityException("Permission denied: Analyst or Administrator role required."))
        }
        val updated = try {
            localDb.withTransaction {
                val session = localDb.observationSessionDao().getById(sessionId)
                    ?: throw IllegalArgumentException("Observation session not found.")
                if (session.sessionStatus != ObservationSessionStatus.PAUSED.name) {
                    throw IllegalStateException("Only PAUSED sessions can be resumed.")
                }
                val now = System.currentTimeMillis()
                val line = "[${formatTime(now)}] Session resumed by operator."
                session.copy(
                    sessionStatus = ObservationSessionStatus.ACTIVE.name,
                    pausedAtMs = now,
                    lastActivity = line,
                    executionHistory = "$line\n${session.executionHistory}".take(2500)
                ).also { localDb.observationSessionDao().upsert(it) }
            }
        } catch (failure: IllegalArgumentException) {
            return Result.failure(failure)
        } catch (failure: IllegalStateException) {
            return Result.failure(failure)
        }
        // Periodic work, if this session was started periodically, remains
        // registered while PAUSED and will resume naturally. Only request an
        // immediate check here; do not accidentally convert one-shot sessions
        // into periodic monitoring based on the platform's unrelated setting.
        scheduler.enqueueImmediatePlatformCheck(updated.platformId, sessionId, verifyData = true)
        auditCallback("OBSERVATION_SESSION_RESUMED", "SESSION", sessionId, "ACTIVE", updated.lastActivity)
        return Result.success(updated)
    }

    suspend fun stopSession(
        sessionId: String,
        actorRole: UserRole,
        auditCallback: suspend (action: String, targetType: String, targetId: String, outcome: String, details: String) -> Unit
    ): Result<ObservationSessionEntity> {
        if (!actorRole.canOperateObservations()) {
            return Result.failure(SecurityException("Permission denied: Analyst or Administrator role required."))
        }
        val transition = try {
            localDb.withTransaction {
                val session = localDb.observationSessionDao().getById(sessionId)
                    ?: throw IllegalArgumentException("Observation session not found.")
                if (session.sessionStatus == ObservationSessionStatus.COMPLETED.name ||
                    session.sessionStatus == ObservationSessionStatus.CANCELLED.name
                ) {
                    return@withTransaction session to false
                }
                val now = System.currentTimeMillis()
                val finalTotal = if (session.sessionStatus == ObservationSessionStatus.ACTIVE.name) {
                    val segStart = session.pausedAtMs ?: session.startedAtMs
                    session.accumulatedActiveMs + (now - segStart).coerceAtLeast(0L)
                } else {
                    session.accumulatedActiveMs
                }
                val line = "[${formatTime(now)}] Session stopped (total active ${finalTotal / 1000}s, ${session.checksExecuted} checks)."
                val updated = session.copy(
                    sessionStatus = ObservationSessionStatus.COMPLETED.name,
                    endedAtMs = now,
                    accumulatedActiveMs = finalTotal,
                    lastActivity = line,
                    executionHistory = "$line\n${session.executionHistory}".take(2500)
                )
                localDb.observationSessionDao().upsert(updated)
                updated to true
            }
        } catch (failure: IllegalArgumentException) {
            return Result.failure(failure)
        }
        val updated = transition.first
        if (transition.second) {
            scheduler.cancelPlatformWork(updated.platformId)
            val line = updated.lastActivity
            localDb.systemActivityDao().insert(
                SystemActivityEntity(
                    activityId = "act-${UUID.randomUUID().toString().take(8)}",
                    activityType = "OBSERVATION_SESSION_COMPLETED",
                    platformId = updated.platformId,
                    categoryId = updated.categoryId,
                    summary = line,
                    severity = ActivitySeverity.INFO.name,
                    createdAtMs = updated.endedAtMs ?: System.currentTimeMillis()
                )
            )
            auditCallback("OBSERVATION_SESSION_STOPPED", "SESSION", sessionId, "COMPLETED", line)
        }
        return Result.success(updated)
    }

    suspend fun previewManualImport(
        platformId: String,
        categoryId: String,
        format: String,
        sourceLabel: String,
        rawContent: String
    ): ImportPreviewResult {
        val prelim = ManualImportValidator.validateAndPreview(
            format = format,
            sourceLabel = sourceLabel,
            rawContent = rawContent,
            defaultCategoryId = categoryId,
            alreadyImportedSameHash = false
        )
        val duplicateFile = localDb.importJobDao().findByContentHash(platformId, prelim.contentSha256) != null
        return if (duplicateFile) {
            ManualImportValidator.validateAndPreview(
                format = format,
                sourceLabel = sourceLabel,
                rawContent = rawContent,
                defaultCategoryId = categoryId,
                alreadyImportedSameHash = true
            )
        } else {
            prelim
        }
    }

    suspend fun commitManualImport(
        platformId: String,
        categoryId: String,
        format: String,
        sourceLabel: String,
        rawContent: String,
        actorUid: String,
        actorRole: UserRole,
        auditCallback: suspend (action: String, targetType: String, targetId: String, outcome: String, details: String) -> Unit
    ): Result<ImportJobEntity> {
        if (!actorRole.canOperateObservations()) {
            return Result.failure(SecurityException("Permission denied: Analyst or Administrator role required to commit imports."))
        }
        val platform = localDb.platformDao().getById(platformId)
            ?: return Result.failure(IllegalArgumentException("Unknown platform '$platformId'."))

        val preview = previewManualImport(platformId, categoryId, format, sourceLabel, rawContent)
        val now = System.currentTimeMillis()
        val importId = "imp-${UUID.randomUUID().toString().take(10)}"

        if (preview.duplicateFileMatched || preview.validRows.isEmpty()) {
            val failedJob = ImportJobEntity(
                importId = importId,
                platformId = platformId,
                categoryId = categoryId,
                format = preview.format,
                sourceLabel = preview.sourceLabel,
                jobStatus = ImportJobStatus.FAILED.name,
                totalRows = preview.totalRows,
                validRows = 0,
                duplicateRows = preview.duplicateRowCount,
                invalidRows = preview.totalRows,
                contentSha256 = preview.contentSha256,
                errorReport = preview.errors.joinToString("\n").take(2000),
                previewJson = "[]",
                importedByUid = actorUid,
                createdAtMs = now,
                completedAtMs = now
            )
            localDb.withTransaction {
                localDb.importJobDao().upsert(failedJob)
            }
            auditCallback("MANUAL_IMPORT_REJECTED", "IMPORT_JOB", importId, "FAILED", failedJob.errorReport.take(240))
            return Result.failure(IllegalArgumentException(preview.errors.firstOrNull() ?: "Import validation failed."))
        }

        // The import job, Phase 3 event writes, platform status and audit-facing
        // local records form one unit. A failure at any point must leave none of
        // the import's success state committed.
        val committed = localDb.withTransaction {
            val pipelineRes = eventPipeline.processManualImportRows(
                platformId = platformId,
                categoryId = categoryId,
                format = preview.format,
                sourceLabel = preview.sourceLabel,
                rows = preview.validRows,
                observedAtMs = now
            )

            val acceptedEventCount = pipelineRes.recordsVerified +
                pipelineRes.recordsPartiallyVerified + pipelineRes.recordsDuplicated
            val requiresReview = pipelineRes.recordsRequiringReview > 0 || pipelineRes.recordsRejected > 0
            val finalStatus = if (preview.errors.isEmpty() && !requiresReview) {
                ImportJobStatus.COMPLETED
            } else {
                ImportJobStatus.PARTIAL
            }
            val invalidCount = (preview.totalRows - preview.validRows.size - preview.duplicateRowCount).coerceAtLeast(0)
            val job = ImportJobEntity(
                importId = importId,
                platformId = platformId,
                categoryId = categoryId,
                format = preview.format,
                sourceLabel = preview.sourceLabel,
                jobStatus = finalStatus.name,
                totalRows = preview.totalRows,
                validRows = preview.validRows.size,
                duplicateRows = preview.duplicateRowCount,
                invalidRows = invalidCount,
                contentSha256 = preview.contentSha256,
                errorReport = (preview.errors + listOfNotNull(pipelineRes.errorSummary)).joinToString("\n").take(2000),
                previewJson = preview.previewJson,
                importedByUid = actorUid,
                createdAtMs = now,
                completedAtMs = now
            )
            localDb.importJobDao().upsert(job)

            val verified = acceptedEventCount > 0
            val updatedPlatform = platform.copy(
                connectionStatus = if (verified) PlatformConnectionStatus.DATA_VERIFIED.name
                    else PlatformConnectionStatus.HTTP_REACHABLE.name,
                lastSuccessfulObservationMs = if (verified) now else platform.lastSuccessfulObservationMs,
                lastAttemptedObservationMs = now,
                dataAvailability = if (verified) "MANUAL_IMPORT_VERIFIED" else "MANUAL_IMPORT_REVIEW_REQUIRED",
                dataQualityScore = when {
                    !verified -> 0
                    finalStatus == ImportJobStatus.COMPLETED -> 100
                    else -> 80
                },
                reliabilityScore = if (verified) maxOf(platform.reliabilityScore, 85) else platform.reliabilityScore,
                latestError = if (verified && !requiresReview) null
                    else (pipelineRes.errorSummary ?: "Imported rows did not pass full Phase 3 verification.").take(240),
                updatedAtMs = now
            )
            localDb.platformDao().upsert(updatedPlatform)

            localDb.sourceDiagnosticDao().insert(
                SourceDiagnosticEntity(
                    diagnosticId = "diag-${UUID.randomUUID().toString().take(10)}",
                    platformId = platformId,
                    diagnosticType = "MANUAL_IMPORT_${preview.format}",
                    severity = if (verified && finalStatus == ImportJobStatus.COMPLETED) {
                        ActivitySeverity.SUCCESS.name
                    } else {
                        ActivitySeverity.WARNING.name
                    },
                    payloadFingerprint = preview.contentSha256,
                    message = "Validated ${preview.validRows.size}/${preview.totalRows} row(s) from ${preview.sourceLabel}; normalized ${pipelineRes.recordsNormalized} (${pipelineRes.recordsVerified} verified, ${pipelineRes.recordsPartiallyVerified} partial, ${pipelineRes.recordsDuplicated} duplicate, ${pipelineRes.recordsRequiringReview} review, ${pipelineRes.recordsRejected} rejected).",
                    createdAtMs = now
                )
            )

            localDb.systemActivityDao().insert(
                SystemActivityEntity(
                    activityId = "act-${UUID.randomUUID().toString().take(8)}",
                    activityType = "MANUAL_IMPORT_COMMITTED",
                    platformId = platformId,
                    categoryId = categoryId,
                    summary = "${platform.name}: ${preview.validRows.size}/${preview.totalRows} ${preview.format} row(s) imported -> ${pipelineRes.recordsNormalized} normalized (${pipelineRes.recordsVerified} verified, ${pipelineRes.recordsDuplicated} duplicate, ${pipelineRes.recordsRequiringReview} review, ${pipelineRes.recordsRejected} rejected).",
                    severity = if (verified && finalStatus == ImportJobStatus.COMPLETED) ActivitySeverity.SUCCESS.name else ActivitySeverity.WARNING.name,
                    createdAtMs = now
                )
            )
            Triple(job, updatedPlatform, pipelineRes)
        }

        val (job, _, pipelineRes) = committed
        auditCallback(
            "MANUAL_IMPORT_COMMITTED",
            "IMPORT_JOB",
            importId,
            job.jobStatus,
            "Platform=$platformId; Format=${preview.format}; Valid=${preview.validRows.size}/${preview.totalRows}; Normalized=${pipelineRes.recordsNormalized}; Verified=${pipelineRes.recordsVerified}"
        )
        return Result.success(job)
    }

    private fun formatTime(ms: Long): String {
        return SimpleDateFormat("HH:mm:ss", Locale.US).format(Date(ms))
    }
}
