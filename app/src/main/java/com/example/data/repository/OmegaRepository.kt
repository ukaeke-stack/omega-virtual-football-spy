package com.example.data.repository

import android.content.Context
import androidx.work.WorkManager
import android.util.Log
import com.example.data.domain.OmegaCommandProcessor
import com.example.data.local.AcquisitionTaskHistoryEntity
import com.example.data.local.AppSettingEntity
import com.example.data.local.AuditTrailEntity
import com.example.data.local.CommandLogEntity
import com.example.data.local.ConnectionTestHistoryEntity
import com.example.data.local.DuplicateDetectionRecordEntity
import com.example.data.local.EventIdentityMatchEntity
import com.example.data.local.EventProcessingHistoryEntity
import com.example.data.local.EventVerificationRecordEntity
import com.example.data.local.ImportJobEntity
import com.example.data.local.HistoricalCorrectionRecordEntity
import com.example.data.local.HistoricalEventRecordEntity
import com.example.data.local.HistoricalExportJobEntity
import com.example.data.local.HistoricalIntegrityReportEntity
import com.example.data.local.HistoricalObservationEntity
import com.example.data.local.NormalizedEventEntity
import com.example.data.local.AnalysisExecutionHistoryEntity
import com.example.data.local.AnomalyRecordEntity
import com.example.data.local.HeadToHeadSummaryEntity
import com.example.data.local.PatternDiscoveryEntity
import com.example.data.local.PatternEvidenceEntity
import com.example.data.local.PatternObservationEntity
import com.example.data.local.SequenceDiscoveryEntity
import com.example.data.local.TeamIntelligenceProfileEntity
import com.example.data.phase4.HistoricalVaultManager
import com.example.data.phase5.PatternIntelligenceEngine
import com.example.data.phase5.ScoreDistributionAnalysis
import com.example.data.phase5.ScoreDistributionAnalyzer
import com.example.data.local.ObservationRecordEntity
import com.example.data.local.ObservationSessionEntity
import com.example.data.local.OmegaDatabase
import com.example.data.local.PlatformEntity
import com.example.data.local.SchemaMigrationEntity
import com.example.data.local.SourceConfigEntity
import com.example.data.local.SourceDiagnosticEntity
import com.example.data.local.SystemActivityEntity
import com.example.data.local.SystemNotificationEntity
import com.example.data.local.VirtualCategoryEntity
import com.example.data.model.ActivitySeverity
import com.example.data.model.AuthScheme
import com.example.data.model.EventVerificationStatus
import com.example.data.model.IntegrationMethod
import com.example.data.model.ObservationSessionStatus
import com.example.data.model.PlatformCategory
import com.example.data.model.PlatformConnectionStatus
import com.example.data.model.UserRole
import com.example.data.model.VerificationStatus
import com.example.data.local.StatisticalAnalysisConfigEntity
import com.example.data.local.StatisticalAnalysisExecutionEntity
import com.example.data.local.StatisticalAnomalyResultEntity
import com.example.data.local.StatisticalDistributionEntity
import com.example.data.local.StatisticalResultSummaryEntity
import com.example.data.local.TemporalAnalysisResultEntity
import com.example.data.local.TransitionAnalysisResultEntity
import com.example.data.local.BayesianAnalysisResultEntity
import com.example.data.local.CommandConfirmationEntity
import com.example.data.local.CommandExecutionRecordEntity
import com.example.data.local.JobExecutionEntity
import com.example.data.local.JobStateTransitionEntity
import com.example.data.local.MonteCarloSimulationEntity
import com.example.data.local.OperationalNotificationEntity
import com.example.data.local.OperationalScheduleEntity
import com.example.data.phase3.EventProcessingPipeline
import com.example.data.phase6.CrossPlatformStatComparison
import com.example.data.phase6.StatisticalConfig
import com.example.data.phase6.StatisticalIntelligenceEngine
import com.example.data.phase7.CommandExecutionOutcomeP7
import com.example.data.phase7.ExecutionManager
import com.example.data.phase7.NoOpOperationalWorkDispatcher
import com.example.data.phase7.OperationalSchedulerService
import com.example.data.phase7.OperationalWorkDispatcher
import com.example.data.phase7.ScheduleRequest
import com.example.data.local.ApprovedIdentityRelationshipEntity
import com.example.data.local.CrossPlatformComparisonExecutionEntity
import com.example.data.local.CrossPlatformEventIdentityEntity
import com.example.data.local.CrossPlatformIntelligenceReportEntity
import com.example.data.local.CrossPlatformMatchCandidateEntity
import com.example.data.local.CrossPlatformMatchEvidenceEntity
import com.example.data.local.CrossPlatformReviewDecisionEntity
import com.example.data.local.EventDiscrepancyRecordEntity
import com.example.data.local.ObservationSynchronizationEntity
import com.example.data.local.PlatformCoverageAssessmentEntity
import com.example.data.phase8.CrossPlatformIntelligenceCoordinator
import com.example.data.phase8.CrossPlatformPatternFinding
import com.example.data.phase8.NetworkGraphSnapshot
import com.example.data.phase8.ReviewDecisionAction
import com.example.data.local.ReportAuditRecordEntity
import com.example.data.local.ReportDefinitionEntity
import com.example.data.local.ReportEvidenceReferenceEntity
import com.example.data.local.ReportExecutionEntity
import com.example.data.local.ReportExportMetadataEntity
import com.example.data.local.ReportTemplateEntity
import com.example.data.local.ReportVersionEntity
import com.example.data.local.ScheduledReportConfigEntity
import com.example.data.phase9.AnalyticsDashboardSnapshot
import com.example.data.phase9.ReportCategory
import com.example.data.phase9.ReportConfiguration
import com.example.data.phase9.ReportLibraryCoordinator
import com.example.data.phase9.ReportOutputFormat
import com.example.data.phase9.StructuredReportDocument
import com.example.data.local.DatasetEligibilityAssessmentEntity
import com.example.data.local.DatasetSnapshotEntity
import com.example.data.local.DriftAssessmentEntity
import com.example.data.local.ExperimentConfigurationEntity
import com.example.data.local.ModelCompetitionResultEntity
import com.example.data.local.ModelEvaluationResultEntity
import com.example.data.local.ModelLifecycleHistoryEntity
import com.example.data.local.ModelRegistryEntity
import com.example.data.local.ModelVersionEntity
import com.example.data.local.PerformanceLedgerEntity
import com.example.data.local.PromotionDecisionEntity
import com.example.data.local.TrainingExecutionEntity
import com.example.data.phase10.ModelGovernanceCoordinator
import com.example.data.phase10.PreparedDatasetResult
import com.example.data.phase10.PromotionGateItem
import com.example.data.phase10.SplitStrategy
import com.example.data.remote.FirestoreAuditLog
import com.example.data.remote.FirestoreUserProfile
import com.example.data.remote.ImportPreviewResult
import com.example.data.remote.OperationType
import com.example.data.remote.PlatformConnectorTester
import com.example.data.remote.handleFirestoreError
import com.example.data.security.CredentialVault
import com.example.data.security.OmegaCredentialVault
import com.example.data.security.SourceUrlValidator
import com.example.worker.AcquisitionScheduler
import com.example.worker.OmegaWorkScheduler
import com.example.worker.PatternAnalysisWorker
import com.example.worker.WorkManagerOperationalDispatcher
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Source
import com.google.firebase.firestore.snapshots
import java.io.File
import java.util.Calendar
import java.util.UUID
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.withTimeoutOrNull

data class StorageDiagnostics(
    val databaseFileBytes: Long,
    val appFilesBytes: Long,
    val databasePath: String
)

private object UnavailableCredentialVault : CredentialVault {
    override fun storeSecret(alias: String, secret: String) {
        if (secret.isNotBlank()) {
            throw IllegalStateException("Credential Vault is not configured for this repository instance.")
        }
    }
    override fun hasSecret(alias: String): Boolean = false
    override fun buildAuthHeader(
        alias: String,
        scheme: AuthScheme,
        headerName: String
    ): Pair<String, String>? = null
    override fun clearSecret(alias: String) = Unit
    override fun isHardwareKeystoreBacked(): Boolean = false
}

private object NoOpAcquisitionScheduler : AcquisitionScheduler {
    override suspend fun schedulePeriodicPlatformCheck(
        platformId: String,
        intervalMinutes: Int,
        sessionId: String?,
        verifyData: Boolean
    ): String = "noop-periodic-$platformId"

    override suspend fun enqueueImmediatePlatformCheck(
        platformId: String,
        sessionId: String?,
        verifyData: Boolean
    ): String = "noop-once-$platformId"

    override fun cancelPlatformWork(platformId: String) = Unit
}

class OmegaRepository(
    private val localDb: OmegaDatabase,
    private val firestore: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth,
    private val connectorTester: PlatformConnectorTester = PlatformConnectorTester(),
    private val dbFileProvider: () -> File? = { null },
    private val filesDirProvider: () -> File? = { null },
    private val credentialVault: CredentialVault = UnavailableCredentialVault,
    private val scheduler: AcquisitionScheduler = NoOpAcquisitionScheduler,
    private val urlValidator: SourceUrlValidator = SourceUrlValidator(),
    private val schedulePatternWork: (Long, String) -> String = { hours, scope -> "noop-pattern-${hours}h-$scope" },
    private val cancelPatternWork: () -> Unit = {},
    private val operationalDispatcher: OperationalWorkDispatcher = NoOpOperationalWorkDispatcher,
    private val acquisitionWorkManager: WorkManager? = null
) {
    constructor(context: Context) : this(
        localDb = OmegaDatabase.getInstance(context.applicationContext),
        firestore = FirebaseFirestore.getInstance(
            context.applicationContext.resources.getIdentifier(
                "firestore_database_id", "string", context.applicationContext.packageName
            ).let { resourceId ->
                if (resourceId != 0) context.applicationContext.getString(resourceId)
                else "(default)"
            }
        ),
        dbFileProvider = {
            context.applicationContext.getDatabasePath(OmegaDatabase.DATABASE_NAME)
        },
        filesDirProvider = {
            context.applicationContext.filesDir
        },
        credentialVault = OmegaCredentialVault(context.applicationContext),
        scheduler = OmegaWorkScheduler(context.applicationContext),
        urlValidator = SourceUrlValidator(),
        schedulePatternWork = { hours, scope ->
            PatternAnalysisWorker.schedulePeriodic(context.applicationContext, hours, scope)
        },
        cancelPatternWork = {
            PatternAnalysisWorker.cancelPeriodic(context.applicationContext)
        },
        operationalDispatcher = WorkManagerOperationalDispatcher(context.applicationContext),
        acquisitionWorkManager = WorkManager.getInstance(context.applicationContext)
    )

    private val acquisitionCoordinator = OmegaAcquisitionCoordinator(
        localDb = localDb,
        connectorTester = connectorTester,
        credentialVault = credentialVault,
        scheduler = scheduler,
        urlValidator = urlValidator
    )

    private val eventPipeline = EventProcessingPipeline(localDb)
    private val patternEngine = PatternIntelligenceEngine(localDb)
    private val statisticalEngine = StatisticalIntelligenceEngine(localDb)
    private val crossPlatformCoordinator = CrossPlatformIntelligenceCoordinator(localDb, statisticalEngine)
    private val reportCoordinator = ReportLibraryCoordinator(
        db = localDb,
        exportDirectoryProvider = {
            val base = filesDirProvider() ?: File(System.getProperty("java.io.tmpdir") ?: ".", "omega_files")
            File(base, "omega_reports")
        }
    )
    private val modelCoordinator = ModelGovernanceCoordinator(
        db = localDb,
        artifactDirProvider = {
            val base = filesDirProvider() ?: File(System.getProperty("java.io.tmpdir") ?: ".", "omega_files")
            File(base, "omega_models")
        }
    )
    private val operationalSchedulerService = OperationalSchedulerService(localDb, operationalDispatcher)
    private val executionManager = ExecutionManager(
        db = localDb,
        acquisitionCoordinator = acquisitionCoordinator,
        patternEngine = patternEngine,
        statisticalEngine = statisticalEngine,
        schedulerService = operationalSchedulerService,
        workDispatcher = operationalDispatcher,
        crossPlatformCoordinator = crossPlatformCoordinator,
        reportCoordinator = reportCoordinator,
        modelCoordinator = modelCoordinator,
        onClearLegacyHistory = { uid -> localDb.commandLogDao().clearForUser(uid) }
    )

    private fun requireUserId(): String {
        return auth.currentUser?.uid?.takeIf { it.isNotBlank() }
            ?: throw IllegalStateException("Authenticated Google session is required.")
    }

    fun observePlatforms(): Flow<List<PlatformEntity>> = localDb.platformDao().observeAll()
    fun observeCategories(): Flow<List<VirtualCategoryEntity>> = localDb.virtualCategoryDao().observeAll()
    fun observeRecentObservations(limit: Int = 50): Flow<List<ObservationRecordEntity>> =
        localDb.observationRecordDao().observeRecent(limit)
    fun observeTotalObservationCount(): Flow<Int> = localDb.observationRecordDao().observeTotalCount()
    fun observeTodayObservationCount(): Flow<Int> =
        localDb.observationRecordDao().observeTodayCount(startOfTodayMillis())
    fun observeVerifiedObservationCount(): Flow<Int> =
        localDb.observationRecordDao().observeCountByVerification(VerificationStatus.VERIFIED.name)
    fun observePendingValidationCount(): Flow<Int> =
        localDb.observationRecordDao().observeCountByVerification(VerificationStatus.PENDING_VALIDATION.name)
    fun observeCategoryObservationCount(categoryId: String): Flow<Int> =
        localDb.observationRecordDao().observeCountByCategory(categoryId)
    fun observeCommandHistory(userId: String): Flow<List<CommandLogEntity>> =
        localDb.commandLogDao().observeForUser(userId)
    fun observeRecentActivities(limit: Int = 40): Flow<List<SystemActivityEntity>> =
        localDb.systemActivityDao().observeRecent(limit)
    fun observeRecentErrors(limit: Int = 25): Flow<List<SystemActivityEntity>> =
        localDb.systemActivityDao().observeRecentErrors(limit)
    fun observeErrorCount(): Flow<Int> = localDb.systemActivityDao().observeErrorCount()
    fun observeActiveNotifications(): Flow<List<SystemNotificationEntity>> =
        localDb.systemNotificationDao().observeActive()
    fun observeUnreadNotificationCount(): Flow<Int> =
        localDb.systemNotificationDao().observeUnreadCount()
    fun observeSettings(): Flow<List<AppSettingEntity>> = localDb.appSettingDao().observeAll()
    fun observeLocalAuditTrail(limit: Int = 100): Flow<List<AuditTrailEntity>> =
        localDb.auditTrailDao().observeRecent(limit)
    fun observeSchemaMigrations(): Flow<List<SchemaMigrationEntity>> =
        localDb.schemaMigrationDao().observeAll()

    // Phase 2 Flows & Vault Diagnostics
    fun observeSourceConfigs(): Flow<List<SourceConfigEntity>> = localDb.sourceConfigDao().observeAll()
    fun observeConnectionTestHistory(limit: Int = 100): Flow<List<ConnectionTestHistoryEntity>> =
        localDb.connectionTestHistoryDao().observeRecent(limit)
    fun observeObservationSessions(limit: Int = 100): Flow<List<ObservationSessionEntity>> =
        localDb.observationSessionDao().observeAll(limit)
    fun observeAcquisitionTasks(limit: Int = 100): Flow<List<AcquisitionTaskHistoryEntity>> =
        localDb.acquisitionTaskHistoryDao().observeRecent(limit)
    fun observeSourceDiagnostics(limit: Int = 100): Flow<List<SourceDiagnosticEntity>> =
        localDb.sourceDiagnosticDao().observeRecent(limit)
    fun observeImportJobs(limit: Int = 100): Flow<List<ImportJobEntity>> =
        localDb.importJobDao().observeAll(limit)

    // Phase 3 Flows
    fun observeNormalizedEvents(limit: Int = 200): Flow<List<NormalizedEventEntity>> =
        localDb.normalizedEventDao().observeRecent(limit)
    fun observeNormalizedEventCount(): Flow<Int> =
        localDb.normalizedEventDao().observeTotalCount()
    fun observeNormalizedCountByStatus(status: EventVerificationStatus): Flow<Int> =
        localDb.normalizedEventDao().observeCountByStatus(status.name)
    fun observeNormalizedCountByCategory(categoryId: String): Flow<Int> =
        localDb.normalizedEventDao().observeCountByCategory(categoryId)
    fun observeVerificationRecords(limit: Int = 150): Flow<List<EventVerificationRecordEntity>> =
        localDb.eventVerificationRecordDao().observeRecent(limit)
    fun observeIdentityMatches(limit: Int = 100): Flow<List<EventIdentityMatchEntity>> =
        localDb.eventIdentityMatchDao().observeAll(limit)
    fun observeUncertainMatchCount(): Flow<Int> =
        localDb.eventIdentityMatchDao().observeUncertainCount()
    fun observeDuplicateRecords(limit: Int = 100): Flow<List<DuplicateDetectionRecordEntity>> =
        localDb.duplicateDetectionRecordDao().observeRecent(limit)
    fun observeProcessingHistory(limit: Int = 100): Flow<List<EventProcessingHistoryEntity>> =
        localDb.eventProcessingHistoryDao().observeRecent(limit)
    fun observeDuplicateRecordCount(): Flow<Int> =
        localDb.duplicateDetectionRecordDao().observeTotalCount()
    fun observeProcessingRunsCount(): Flow<Int> =
        localDb.eventProcessingHistoryDao().observeTotalCount()
    fun observeProcessingSuccessCount(): Flow<Int> =
        localDb.eventProcessingHistoryDao().observeSuccessCount()

    // Phase 4 Flows (Historical Vault)
    fun observeHistoricalEvents(limit: Int = 200): Flow<List<HistoricalEventRecordEntity>> =
        localDb.historicalEventRecordDao().observeRecent(limit)
    fun observeHistoricalEventCount(): Flow<Int> =
        localDb.historicalEventRecordDao().observeTotalCount()
    fun observeHistoricalObservations(limit: Int = 200): Flow<List<HistoricalObservationEntity>> =
        localDb.historicalObservationDao().observeRecent(limit)
    fun observeHistoricalObservationCount(): Flow<Int> =
        localDb.historicalObservationDao().observeTotalCount()
    fun observeHistoricalCorrections(limit: Int = 100): Flow<List<HistoricalCorrectionRecordEntity>> =
        localDb.historicalCorrectionRecordDao().observeRecent(limit)
    fun observeHistoricalIntegrityReports(limit: Int = 50): Flow<List<HistoricalIntegrityReportEntity>> =
        localDb.historicalIntegrityReportDao().observeRecent(limit)
    fun observeHistoricalExportJobs(limit: Int = 50): Flow<List<HistoricalExportJobEntity>> =
        localDb.historicalExportJobDao().observeRecent(limit)

    suspend fun getHistoricalObservationsForEvent(eventId: String): List<HistoricalObservationEntity> =
        localDb.historicalObservationDao().getForEvent(eventId)

    suspend fun performHistoricalCorrection(
        historicalEventId: String,
        fieldName: String,
        originalValue: String,
        correctedValue: String,
        reason: String,
        actorUid: String,
        actorRole: UserRole
    ): Result<HistoricalCorrectionRecordEntity> {
        return HistoricalVaultManager.performCorrection(
            db = localDb,
            historicalEventId = historicalEventId,
            fieldName = fieldName,
            originalValue = originalValue,
            correctedValue = correctedValue,
            reason = reason,
            actorUid = actorUid,
            actorRole = actorRole
        )
    }

    suspend fun runHistoricalIntegrityCheck(): HistoricalIntegrityReportEntity {
        return HistoricalVaultManager.runIntegrityCheck(localDb)
    }

    suspend fun exportHistoricalVaultData(
        format: String,
        filterPlatform: String?,
        filterCategory: String?,
        startDateMs: Long?,
        endDateMs: Long?
    ): HistoricalExportJobEntity {
        return HistoricalVaultManager.exportHistoricalData(
            db = localDb,
            format = format,
            filterPlatform = filterPlatform,
            filterCategory = filterCategory,
            startDateMs = startDateMs,
            endDateMs = endDateMs
        )
    }

    // Phase 5 Pattern Intelligence Observers & Operations
    fun observePatternDiscoveries(): Flow<List<PatternDiscoveryEntity>> =
        localDb.patternDiscoveryDao().observeAll()

    fun observePatternObservations(limit: Int = 200): Flow<List<PatternObservationEntity>> =
        localDb.patternObservationDao().observeRecent(limit)

    fun observePatternEvidence(limit: Int = 300): Flow<List<PatternEvidenceEntity>> =
        localDb.patternEvidenceDao().observeRecent(limit)

    suspend fun getEvidenceForPattern(patternId: String): List<PatternEvidenceEntity> =
        localDb.patternEvidenceDao().getForPattern(patternId)

    suspend fun getObservationsForPattern(patternId: String): List<PatternObservationEntity> =
        localDb.patternObservationDao().getForPattern(patternId)

    fun schedulePeriodicPatternAnalysis(intervalHours: Long = 6L, scopeType: String = "INCREMENTAL"): String =
        schedulePatternWork(intervalHours, scopeType)

    fun cancelScheduledPatternAnalysis() = cancelPatternWork()

    fun observeTeamIntelligenceProfiles(): Flow<List<TeamIntelligenceProfileEntity>> =
        localDb.teamIntelligenceProfileDao().observeAll()

    fun observeHeadToHeadSummaries(): Flow<List<HeadToHeadSummaryEntity>> =
        localDb.headToHeadSummaryDao().observeAll()

    fun observeSequenceDiscoveries(): Flow<List<SequenceDiscoveryEntity>> =
        localDb.sequenceDiscoveryDao().observeAll()

    fun observeAnomalyRecords(): Flow<List<AnomalyRecordEntity>> =
        localDb.anomalyRecordDao().observeAll()

    fun observeAnalysisExecutionHistory(): Flow<List<AnalysisExecutionHistoryEntity>> =
        localDb.analysisExecutionHistoryDao().observeAll()

    suspend fun runPatternAnalysis(
        scopeType: String = "FULL_VAULT",
        platformFilter: String? = null,
        categoryFilter: String? = null,
        startDateMs: Long? = null,
        endDateMs: Long? = null,
        actorUid: String = "operator",
        actorRole: String = "ANALYST"
    ): Result<AnalysisExecutionHistoryEntity> {
        return patternEngine.runAnalysis(
            scopeType = scopeType,
            platformFilter = platformFilter,
            categoryFilter = categoryFilter,
            startDateMs = startDateMs,
            endDateMs = endDateMs,
            actorUid = actorUid,
            actorRole = actorRole
        )
    }

    suspend fun computeScoreDistribution(
        platformScope: String,
        categoryId: String
    ): ScoreDistributionAnalysis = withContext(Dispatchers.IO) {
        val allEvents = localDb.historicalEventRecordDao().getAll()
        val excludedVerification = setOf("REJECTED", "UNVERIFIED", "CONFLICTING", "DUPLICATE", "REQUIRES_REVIEW", "PENDING_VERIFICATION")
        val nonFinalStatuses = setOf("SCHEDULED", "LIVE", "CANCELLED", "FIRST_HALF", "SECOND_HALF", "HALF_TIME")
        val seenKeys = mutableSetOf<String>()
        val filtered = allEvents.filter { e ->
            val matchP = platformScope == "ALL" || e.platformId == platformScope
            val matchC = categoryId == "ALL" || e.categoryId == categoryId
            val vUpper = e.verificationStatus.uppercase()
            val sUpper = e.eventStatusNormalized.uppercase()
            val valid = vUpper !in excludedVerification &&
                sUpper !in nonFinalStatuses &&
                e.homeScore != null &&
                e.awayScore != null &&
                seenKeys.add("${e.platformId}|${e.categoryId}|${e.normalizedEventId}")
            matchP && matchC && valid
        }
        ScoreDistributionAnalyzer.computeDistribution(filtered, platformScope, categoryId)
    }

    // ==================== PHASE 6 STATISTICAL INTELLIGENCE ====================
    fun observeStatisticalConfigs(): Flow<List<StatisticalAnalysisConfigEntity>> =
        localDb.statisticalAnalysisConfigDao().observeRecent()

    fun observeStatisticalExecutions(): Flow<List<StatisticalAnalysisExecutionEntity>> =
        localDb.statisticalAnalysisExecutionDao().observeRecent()

    fun observeStatisticalSummaries(): Flow<List<StatisticalResultSummaryEntity>> =
        localDb.statisticalResultSummaryDao().observeRecent()

    fun observeStatisticalDistributions(): Flow<List<StatisticalDistributionEntity>> =
        localDb.statisticalDistributionDao().observeRecent()

    fun observeBayesianResults(): Flow<List<BayesianAnalysisResultEntity>> =
        localDb.bayesianAnalysisResultDao().observeRecent()

    fun observeTemporalResults(): Flow<List<TemporalAnalysisResultEntity>> =
        localDb.temporalAnalysisResultDao().observeRecent()

    fun observeTransitionResults(): Flow<List<TransitionAnalysisResultEntity>> =
        localDb.transitionAnalysisResultDao().observeRecent()

    fun observeStatisticalAnomalies(): Flow<List<StatisticalAnomalyResultEntity>> =
        localDb.statisticalAnomalyResultDao().observeRecent()

    fun observeMonteCarloSimulations(): Flow<List<MonteCarloSimulationEntity>> =
        localDb.monteCarloSimulationDao().observeRecent()

    suspend fun runStatisticalAnalysis(
        platformFilter: String? = null,
        categoryFilter: String? = null,
        startDateMs: Long? = null,
        endDateMs: Long? = null,
        configOverride: StatisticalConfig? = null,
        actorUid: String = "operator",
        actorRole: UserRole = UserRole.ANALYST
    ): Result<StatisticalAnalysisExecutionEntity> {
        if (!actorRole.canOperateObservations()) {
            return Result.failure(SecurityException("Role ${actorRole.label} cannot execute statistical analyses."))
        }
        return statisticalEngine.runFullStatisticalAnalysis(
            platformFilter = platformFilter,
            categoryFilter = categoryFilter,
            startDateMs = startDateMs,
            endDateMs = endDateMs,
            configOverride = configOverride,
            actorUid = actorUid,
            actorRole = actorRole.wireValue
        )
    }

    suspend fun runMonteCarloSimulation(
        platformFilter: String? = null,
        categoryFilter: String? = null,
        randomSeed: Long = 202606L,
        simulationCount: Int = 1000,
        actorUid: String = "operator",
        actorRole: UserRole = UserRole.ANALYST
    ): Result<MonteCarloSimulationEntity> {
        if (!actorRole.canOperateObservations()) {
            return Result.failure(SecurityException("Role ${actorRole.label} cannot execute Monte Carlo simulations."))
        }
        return statisticalEngine.runMonteCarloSimulation(
            platformFilter = platformFilter,
            categoryFilter = categoryFilter,
            randomSeed = randomSeed,
            simulationCount = simulationCount,
            actorUid = actorUid,
            actorRole = actorRole.wireValue
        )
    }

    suspend fun computeCrossStatisticalComparisons(
        platformFilter: String? = null,
        categoryFilter: String? = null
    ): List<CrossPlatformStatComparison> =
        statisticalEngine.computeCrossComparisons(platformFilter, categoryFilter)

    // ==================== PHASE 7 COMMAND EXECUTION & AUTONOMOUS OPERATIONS ====================
    fun observeCommandExecutionRecords(): Flow<List<CommandExecutionRecordEntity>> =
        localDb.commandExecutionRecordDao().observeRecent()

    fun observeJobExecutions(): Flow<List<JobExecutionEntity>> =
        localDb.jobExecutionDao().observeAll()

    fun observeOperationalSchedules(): Flow<List<OperationalScheduleEntity>> =
        localDb.operationalScheduleDao().observeAll()

    fun observeJobStateTransitions(): Flow<List<JobStateTransitionEntity>> =
        localDb.jobStateTransitionDao().observeRecent()

    fun observeCommandConfirmations(): Flow<List<CommandConfirmationEntity>> =
        localDb.commandConfirmationDao().observeAll()

    fun observeOperationalNotifications(): Flow<List<OperationalNotificationEntity>> =
        localDb.operationalNotificationDao().observeActive()

    fun observeUnreadOperationalNotificationCount(): Flow<Int> =
        localDb.operationalNotificationDao().observeUnreadCount()

    suspend fun getTransitionsForJob(jobId: String): List<JobStateTransitionEntity> =
        localDb.jobStateTransitionDao().getForJob(jobId)

    suspend fun recoverStaleOperationalState() {
        executionManager.recoverStaleState()
    }

    suspend fun executeCommandV7(
        rawInput: String,
        actorRole: UserRole
    ): Result<CommandExecutionOutcomeP7> {
        return try {
            val uid = requireUserId()
            val outcome = executionManager.submitCommand(rawInput, uid, actorRole)
            // Mirror into legacy command_logs table so existing history consumers stay consistent
            val now = System.currentTimeMillis()
            val legacyStatus = when (outcome.executionStatus) {
                "EXECUTED" -> "EXECUTED"
                "UNSUPPORTED" -> "UNSUPPORTED_IN_PHASE_1"
                "CONFIRMATION_REQUIRED" -> "PARTIAL_PHASE_1"
                else -> "INVALID"
            }
            localDb.commandLogDao().insert(
                CommandLogEntity(
                    commandId = outcome.executionId,
                    userId = uid,
                    rawCommand = rawInput.trim().take(1000).ifBlank { "(empty)" },
                    interpretedIntent = outcome.operationType.name,
                    targetPlatform = "PHASE_7",
                    targetCategory = outcome.riskLevel.name,
                    targetTimeframe = if (outcome.jobId != null) "JOB:${outcome.jobId}" else "DIRECT",
                    executionStatus = legacyStatus,
                    resultSummary = outcome.resultSummary,
                    limitations = outcome.limitations,
                    evidenceRefs = outcome.sourceReferences,
                    executedAtMs = now
                )
            )
            Result.success(outcome)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun decideCommandConfirmation(
        confirmationId: String,
        approved: Boolean,
        decisionNotes: String,
        actorRole: UserRole
    ): Result<CommandExecutionOutcomeP7> {
        return try {
            val uid = requireUserId()
            executionManager.decideConfirmation(confirmationId, approved, decisionNotes, uid, actorRole)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun cancelOperationalJob(
        jobId: String,
        actorRole: UserRole
    ): Result<JobExecutionEntity> {
        return try {
            val uid = requireUserId()
            executionManager.requestCancelJob(jobId, uid, actorRole)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun retryOperationalJob(
        jobId: String,
        actorRole: UserRole
    ): Result<CommandExecutionOutcomeP7> {
        return try {
            val uid = requireUserId()
            executionManager.retryJob(jobId, uid, actorRole)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun saveOperationalSchedule(
        request: ScheduleRequest,
        actorRole: UserRole
    ): Result<OperationalScheduleEntity> {
        return try {
            val uid = requireUserId()
            operationalSchedulerService.createOrUpdateSchedule(request, uid, actorRole)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun setOperationalScheduleEnabled(
        scheduleId: String,
        enabled: Boolean,
        actorRole: UserRole
    ): Result<OperationalScheduleEntity> {
        return try {
            val uid = requireUserId()
            operationalSchedulerService.setScheduleEnabled(scheduleId, enabled, uid, actorRole)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun deleteOperationalSchedule(
        scheduleId: String,
        actorRole: UserRole
    ): Result<Unit> {
        return try {
            val uid = requireUserId()
            operationalSchedulerService.deleteSchedule(scheduleId, uid, actorRole)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun triggerScheduleNow(
        scheduleId: String,
        actorRole: UserRole
    ): Result<CommandExecutionOutcomeP7> {
        return try {
            if (!actorRole.canOperateObservations()) {
                return Result.failure(SecurityException("Role '${actorRole.label}' cannot trigger scheduled jobs."))
            }
            val uid = requireUserId()
            val sched = localDb.operationalScheduleDao().getById(scheduleId)
                ?: return Result.failure(IllegalArgumentException("Schedule '$scheduleId' not found."))
            val cmdText = when (sched.operationType) {
                "PLATFORM_CONNECTION_DIAGNOSTICS" -> "Run diagnostic on ${sched.targetPlatform}"
                "TRIGGER_EVENT_RETRIEVAL" -> "Retrieve events for ${sched.targetPlatform}"
                "HISTORICAL_INTEGRITY_CHECK" -> "Run historical integrity check"
                "RUN_PATTERN_ANALYSIS" -> "Run pattern analysis"
                "RUN_STATISTICAL_ANALYSIS" -> "Run statistical analysis"
                "EXPORT_HISTORICAL_CSV" -> "Export historical CSV"
                "EXPORT_HISTORICAL_JSON" -> "Export historical JSON"
                else -> return Result.failure(IllegalStateException("Unsupported scheduled operation: ${sched.operationType}"))
            }
            val res = executionManager.submitCommand(cmdText, uid, actorRole)
            operationalSchedulerService.recordScheduleRunOutcome(
                scheduleId,
                if (res.executionStatus == "EXECUTED") com.example.data.phase7.JobStatus.COMPLETED else com.example.data.phase7.JobStatus.FAILED,
                res.errorDetails
            )
            Result.success(res)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun markOperationalNotificationRead(notificationId: String) {
        localDb.operationalNotificationDao().markRead(notificationId)
    }

    suspend fun markAllOperationalNotificationsRead() {
        localDb.operationalNotificationDao().markAllRead()
    }

    suspend fun dismissOperationalNotification(notificationId: String) {
        localDb.operationalNotificationDao().dismiss(notificationId)
    }

    // ==================== PHASE 8: CROSS-PLATFORM INTELLIGENCE ====================

    fun observeCrossPlatformIdentities(): Flow<List<CrossPlatformEventIdentityEntity>> =
        localDb.crossPlatformEventIdentityDao().observeAll(200)

    fun observeCrossPlatformCandidates(): Flow<List<CrossPlatformMatchCandidateEntity>> =
        localDb.crossPlatformMatchCandidateDao().observeAll(300)

    fun observeApprovedIdentityRelationships(): Flow<List<ApprovedIdentityRelationshipEntity>> =
        localDb.approvedIdentityRelationshipDao().observeActive(300)

    fun observeCrossPlatformExecutions(): Flow<List<CrossPlatformComparisonExecutionEntity>> =
        localDb.crossPlatformComparisonExecutionDao().observeRecent(50)

    fun observeEventDiscrepancies(): Flow<List<EventDiscrepancyRecordEntity>> =
        localDb.eventDiscrepancyRecordDao().observeRecent(300)

    fun observeObservationSynchronizations(): Flow<List<ObservationSynchronizationEntity>> =
        localDb.observationSynchronizationDao().observeRecent(250)

    fun observePlatformCoverageAssessments(): Flow<List<PlatformCoverageAssessmentEntity>> =
        localDb.platformCoverageAssessmentDao().observeRecent(100)

    fun observeCrossPlatformReviewDecisions(): Flow<List<CrossPlatformReviewDecisionEntity>> =
        localDb.crossPlatformReviewDecisionDao().observeRecent(200)

    fun observeCrossPlatformReports(): Flow<List<CrossPlatformIntelligenceReportEntity>> =
        localDb.crossPlatformIntelligenceReportDao().observeRecent(50)

    suspend fun getEvidenceForCandidate(candidateId: String): List<CrossPlatformMatchEvidenceEntity> =
        localDb.crossPlatformMatchEvidenceDao().getForCandidate(candidateId)

    suspend fun getReviewDecisionsForCandidate(candidateId: String): List<CrossPlatformReviewDecisionEntity> =
        localDb.crossPlatformReviewDecisionDao().getForCandidate(candidateId)

    suspend fun runCrossPlatformAnalysis(
        platformFilter: String? = null,
        categoryFilter: String? = null,
        actorRole: UserRole
    ): Result<CrossPlatformComparisonExecutionEntity> = withContext(Dispatchers.IO) {
        try {
            val uid = requireUserId()
            crossPlatformCoordinator.runCrossPlatformAnalysis(
                platformFilter = platformFilter,
                categoryFilter = categoryFilter,
                scopeType = "FULL_SCAN",
                actorUid = uid,
                actorRole = actorRole
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun refreshCrossPlatformCoverage(
        actorRole: UserRole
    ): Result<List<PlatformCoverageAssessmentEntity>> = withContext(Dispatchers.IO) {
        try {
            val uid = auth.currentUser?.uid ?: "local-observer"
            crossPlatformCoordinator.refreshCoverageAssessments(uid, actorRole)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun submitCrossPlatformReviewDecision(
        candidateId: String,
        action: ReviewDecisionAction,
        reason: String,
        actorRole: UserRole
    ): Result<CrossPlatformReviewDecisionEntity> = withContext(Dispatchers.IO) {
        try {
            val uid = requireUserId()
            crossPlatformCoordinator.submitReviewDecision(candidateId, action, reason, uid, actorRole)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun computeCrossPlatformPatterns(
        platformFilter: String? = null,
        categoryFilter: String? = null
    ): List<CrossPlatformPatternFinding> = withContext(Dispatchers.IO) {
        crossPlatformCoordinator.computeCrossPlatformPatterns(platformFilter, categoryFilter)
    }

    suspend fun getCrossPlatformNetworkGraph(
        platformFilter: String? = null,
        categoryFilter: String? = null,
        classificationFilter: String? = null
    ): NetworkGraphSnapshot = withContext(Dispatchers.IO) {
        crossPlatformCoordinator.buildNetworkGraphSnapshot(platformFilter, categoryFilter, classificationFilter)
    }

    suspend fun generateCrossPlatformReport(
        format: String,
        platformFilter: String? = null,
        categoryFilter: String? = null,
        actorRole: UserRole
    ): Result<CrossPlatformIntelligenceReportEntity> = withContext(Dispatchers.IO) {
        try {
            val uid = requireUserId()
            crossPlatformCoordinator.generateIntelligenceReport(
                format = format,
                platformFilter = platformFilter,
                categoryFilter = categoryFilter,
                actorUid = uid,
                actorRole = actorRole
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    // ==================== PHASE 9: ANALYTICS, REPORTING & EXPORTS ====================

    fun observeReportDefinitions(limit: Int = 200): Flow<List<ReportDefinitionEntity>> =
        localDb.reportDefinitionDao().observeAll(limit)

    fun observeReportTemplates(): Flow<List<ReportTemplateEntity>> =
        localDb.reportTemplateDao().observeAll()

    fun observeReportExecutions(limit: Int = 200): Flow<List<ReportExecutionEntity>> =
        localDb.reportExecutionDao().observeRecent(limit)

    fun observeReportVersions(limit: Int = 200): Flow<List<ReportVersionEntity>> =
        localDb.reportVersionDao().observeRecent(limit)

    fun observeReportExports(limit: Int = 200): Flow<List<ReportExportMetadataEntity>> =
        localDb.reportExportMetadataDao().observeRecent(limit)

    fun observeScheduledReports(): Flow<List<ScheduledReportConfigEntity>> =
        localDb.scheduledReportConfigDao().observeAll()

    fun observeReportEvidence(limit: Int = 300): Flow<List<ReportEvidenceReferenceEntity>> =
        localDb.reportEvidenceReferenceDao().observeRecent(limit)

    fun observeReportAuditRecords(limit: Int = 250): Flow<List<ReportAuditRecordEntity>> =
        localDb.reportAuditRecordDao().observeRecent(limit)

    suspend fun loadAnalyticsDashboardSnapshot(
        platformFilter: String? = null,
        categoryFilter: String? = null,
        startDateMs: Long? = null,
        endDateMs: Long? = null
    ): AnalyticsDashboardSnapshot = withContext(Dispatchers.IO) {
        reportCoordinator.getDashboardSnapshot(platformFilter, categoryFilter, startDateMs, endDateMs)
    }

    suspend fun previewPhase9Report(
        config: ReportConfiguration,
        actorRole: UserRole
    ): Result<StructuredReportDocument> = withContext(Dispatchers.IO) {
        val uid = auth.currentUser?.uid ?: "guest-viewer"
        reportCoordinator.previewReport(config, uid, actorRole)
    }

    suspend fun generatePhase9Report(
        config: ReportConfiguration,
        actorRole: UserRole,
        existingReportId: String? = null,
        exportFormat: ReportOutputFormat? = null
    ): Result<Pair<ReportVersionEntity, ReportExportMetadataEntity?>> = withContext(Dispatchers.IO) {
        try {
            val uid = requireUserId()
            reportCoordinator.generateAndPersistReport(
                config = config,
                actorUid = uid,
                actorRole = actorRole,
                existingReportId = existingReportId,
                alsoExportFormat = exportFormat
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun exportPhase9ReportVersion(
        versionId: String,
        format: ReportOutputFormat,
        actorRole: UserRole
    ): Result<ReportExportMetadataEntity> = withContext(Dispatchers.IO) {
        try {
            val uid = requireUserId()
            reportCoordinator.exportExistingVersion(versionId, format, uid, actorRole)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun saveReportTemplate(
        name: String,
        description: String,
        config: ReportConfiguration,
        setAsDefault: Boolean,
        actorRole: UserRole,
        existingTemplateId: String? = null
    ): Result<ReportTemplateEntity> = withContext(Dispatchers.IO) {
        try {
            val uid = requireUserId()
            reportCoordinator.saveTemplate(name, description, config, setAsDefault, uid, actorRole, existingTemplateId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun duplicateReportTemplate(templateId: String, actorRole: UserRole): Result<ReportTemplateEntity> =
        withContext(Dispatchers.IO) {
            try {
                reportCoordinator.duplicateTemplate(templateId, requireUserId(), actorRole)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Result.failure(e)
            }
        }

    suspend fun deleteReportTemplate(templateId: String, actorRole: UserRole): Result<Unit> =
        withContext(Dispatchers.IO) {
            try {
                reportCoordinator.deleteTemplate(templateId, requireUserId(), actorRole)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Result.failure(e)
            }
        }

    suspend fun setDefaultReportTemplate(templateId: String, actorRole: UserRole): Result<ReportTemplateEntity> =
        withContext(Dispatchers.IO) {
            try {
                reportCoordinator.setDefaultTemplate(templateId, requireUserId(), actorRole)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Result.failure(e)
            }
        }

    suspend fun createScheduledReport(
        name: String,
        reportCategory: ReportCategory,
        outputFormat: ReportOutputFormat,
        frequencyLabel: String,
        frequencyMinutes: Int,
        timezoneId: String,
        platformFilter: String?,
        categoryFilter: String?,
        templateId: String?,
        actorRole: UserRole
    ): Result<ScheduledReportConfigEntity> = withContext(Dispatchers.IO) {
        try {
            reportCoordinator.createScheduledReport(
                name, reportCategory, outputFormat, frequencyLabel, frequencyMinutes,
                timezoneId, platformFilter, categoryFilter, templateId,
                operationalSchedulerService, requireUserId(), actorRole
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun toggleScheduledReport(
        scheduledReportId: String,
        enabled: Boolean,
        actorRole: UserRole
    ): Result<ScheduledReportConfigEntity> = withContext(Dispatchers.IO) {
        try {
            reportCoordinator.toggleScheduledReport(scheduledReportId, enabled, operationalSchedulerService, requireUserId(), actorRole)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun runScheduledReportNow(
        scheduledReportId: String,
        actorRole: UserRole
    ): Result<Pair<ReportVersionEntity, ReportExportMetadataEntity?>> = withContext(Dispatchers.IO) {
        try {
            reportCoordinator.runScheduledReportNow(scheduledReportId, requireUserId(), actorRole)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun getReportProvenanceForVersion(versionId: String): List<ReportEvidenceReferenceEntity> =
        withContext(Dispatchers.IO) { reportCoordinator.getProvenanceForVersion(versionId) }

    // ==================== PHASE 10: MODEL INTELLIGENCE & EVOLUTION ====================

    fun observeModelRegistry(): Flow<List<ModelRegistryEntity>> = localDb.modelRegistryDao().observeAll()
    fun observeModelVersions(): Flow<List<ModelVersionEntity>> = localDb.modelVersionDao().observeAll()
    fun observeDatasetSnapshots(): Flow<List<DatasetSnapshotEntity>> = localDb.datasetSnapshotDao().observeAll()
    fun observeEligibilityAssessments(): Flow<List<DatasetEligibilityAssessmentEntity>> = localDb.datasetEligibilityAssessmentDao().observeAll()
    fun observeExperimentConfigs(): Flow<List<ExperimentConfigurationEntity>> = localDb.experimentConfigurationDao().observeAll()
    fun observeTrainingExecutions(): Flow<List<TrainingExecutionEntity>> = localDb.trainingExecutionDao().observeAll()
    fun observeModelEvaluations(): Flow<List<ModelEvaluationResultEntity>> = localDb.modelEvaluationResultDao().observeAll()
    fun observeModelCompetitions(): Flow<List<ModelCompetitionResultEntity>> = localDb.modelCompetitionResultDao().observeAll()
    fun observePerformanceLedger(): Flow<List<PerformanceLedgerEntity>> = localDb.performanceLedgerDao().observeAll()
    fun observeDriftAssessments(): Flow<List<DriftAssessmentEntity>> = localDb.driftAssessmentDao().observeAll()
    fun observePromotionDecisions(): Flow<List<PromotionDecisionEntity>> = localDb.promotionDecisionDao().observeAll()
    fun observeModelLifecycleHistory(): Flow<List<ModelLifecycleHistoryEntity>> = localDb.modelLifecycleHistoryDao().observeAll()

    suspend fun assessModelDataset(
        categoryScope: String,
        platformScope: String,
        splitStrategy: SplitStrategy,
        minRealSamples: Int,
        actorRole: UserRole
    ): Result<Pair<PreparedDatasetResult, DatasetSnapshotEntity>> = withContext(Dispatchers.IO) {
        modelCoordinator.assessAndPersistDataset(
            categoryScope = categoryScope,
            platformScope = platformScope,
            splitStrategy = splitStrategy,
            minRealSamples = minRealSamples,
            actorUid = requireUserId(),
            actorRole = actorRole
        )
    }

    suspend fun runModelExperiment(
        algorithmId: String,
        categoryScope: String,
        platformScope: String,
        splitStrategy: SplitStrategy,
        actorRole: UserRole
    ): Result<ModelVersionEntity> = withContext(Dispatchers.IO) {
        modelCoordinator.runExperiment(
            algorithmId = algorithmId,
            categoryScope = categoryScope,
            platformScope = platformScope,
            splitStrategy = splitStrategy,
            actorUid = requireUserId(),
            actorRole = actorRole
        )
    }

    suspend fun compareModelVersions(versionIds: List<String>, actorRole: UserRole): Result<ModelCompetitionResultEntity> =
        withContext(Dispatchers.IO) { modelCoordinator.compareModels(versionIds, requireUserId(), actorRole) }

    suspend fun evaluateModelPromotionGates(versionId: String): List<PromotionGateItem> =
        withContext(Dispatchers.IO) { modelCoordinator.evaluatePromotionGates(versionId) }

    suspend fun moveModelToShadow(versionId: String, rationale: String, actorRole: UserRole): Result<ModelVersionEntity> =
        withContext(Dispatchers.IO) { modelCoordinator.transitionToShadow(versionId, rationale, requireUserId(), actorRole) }

    suspend fun requestModelPromotion(versionId: String, rationale: String, actorRole: UserRole): Result<PromotionDecisionEntity> =
        withContext(Dispatchers.IO) { modelCoordinator.requestPromotion(versionId, rationale, requireUserId(), actorRole) }

    suspend fun approveModelPromotion(versionId: String, rationale: String, actorRole: UserRole): Result<ModelVersionEntity> =
        withContext(Dispatchers.IO) { modelCoordinator.approvePromotion(versionId, rationale, requireUserId(), actorRole) }

    suspend fun rejectModelVersion(versionId: String, rationale: String, actorRole: UserRole): Result<ModelVersionEntity> =
        withContext(Dispatchers.IO) { modelCoordinator.rejectVersion(versionId, rationale, requireUserId(), actorRole) }

    suspend fun rollbackApprovedModel(modelId: String, targetVersionId: String, rationale: String, actorRole: UserRole): Result<ModelVersionEntity> =
        withContext(Dispatchers.IO) { modelCoordinator.rollbackModel(modelId, targetVersionId, rationale, requireUserId(), actorRole) }

    suspend fun assessModelDrift(versionId: String, threshold: Double, actorRole: UserRole): Result<DriftAssessmentEntity> =
        withContext(Dispatchers.IO) { modelCoordinator.assessDrift(versionId, threshold, false, requireUserId(), actorRole) }

    suspend fun saveExperimentConfig(config: ExperimentConfigurationEntity, actorRole: UserRole): Result<ExperimentConfigurationEntity> =
        withContext(Dispatchers.IO) { modelCoordinator.saveExperimentConfig(config, requireUserId(), actorRole) }

    fun hasStoredCredential(alias: String): Boolean = credentialVault.hasSecret(alias)
    fun isHardwareKeystoreBacked(): Boolean = credentialVault.isHardwareKeystoreBacked()

    fun observeCurrentUserProfile(userId: String): Flow<FirestoreUserProfile?> {
        val docRef = firestore.collection("users").document(userId)
        return docRef.snapshots()
            .map { snapshot ->
                snapshot.toObject(
                    FirestoreUserProfile::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                )
            }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                if (auth.currentUser?.uid == userId) {
                    handleFirestoreError(firestoreError ?: error, OperationType.GET, docRef.path)
                }
                throw error
            }
    }

    fun observeAllUsersForAdmin(userId: String): Flow<List<FirestoreUserProfile>> = flow {
        val uid = requireUserId()
        check(uid == userId) { "Session changed during admin query." }
        firestore.collection("users")
            .snapshots()
            .map { snap ->
                snap.toObjects(
                    FirestoreUserProfile::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                )
            }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                if (auth.currentUser?.uid == uid) {
                    handleFirestoreError(firestoreError ?: error, OperationType.LIST, "users")
                }
                throw error
            }
            .collect { emit(it) }
    }

    fun observeCloudAuditLogs(userId: String): Flow<List<FirestoreAuditLog>> = flow {
        val uid = requireUserId()
        check(uid == userId)
        val path = "users/$uid/audit_logs"
        firestore.collection("users").document(uid).collection("audit_logs")
            .snapshots()
            .map { snap ->
                snap.toObjects(
                    FirestoreAuditLog::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                ).sortedByDescending { it.createdAt?.toDate()?.time ?: 0L }
            }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                if (auth.currentUser?.uid == uid) {
                    handleFirestoreError(firestoreError ?: error, OperationType.LIST, path)
                }
                throw error
            }
            .collect { emit(it) }
    }

    suspend fun bootstrapSession(firebaseUser: FirebaseUser): Result<FirestoreUserProfile> {
        val uid = firebaseUser.uid
        val docPath = "users/$uid"
        return try {
            ensureLocalDatabaseReady()
            val docRef = firestore.collection("users").document(uid)
            val existingSnap = withTimeoutOrNull(CLOUD_READ_TIMEOUT_MS) {
                docRef.get(Source.DEFAULT).await()
            }
            val isBootstrappedAdmin = firebaseUser.isEmailVerified &&
                firebaseUser.email.equals("ukaeke@gmail.com", ignoreCase = true)

            val profile = if (existingSnap == null || !existingSnap.exists()) {
                val initialRole = if (isBootstrappedAdmin) UserRole.SUPER_ADMINISTRATOR else UserRole.READ_ONLY
                val payload = mapOf(
                    "userId" to uid,
                    "email" to (firebaseUser.email ?: ""),
                    "displayName" to (firebaseUser.displayName?.takeIf { it.isNotBlank() } ?: "OMEGA Operator"),
                    "role" to initialRole.wireValue,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                awaitCloudWriteOrQueue(docPath, OperationType.CREATE) {
                    docRef.set(payload)
                }

                if (isBootstrappedAdmin) {
                    val adminPath = "admins/$uid"
                    val adminPayload = mapOf(
                        "userId" to uid,
                        "email" to (firebaseUser.email ?: ""),
                        "role" to UserRole.SUPER_ADMINISTRATOR.wireValue,
                        "grantedBy" to "SYSTEM_BOOTSTRAP",
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                    awaitCloudWriteOrQueue(adminPath, OperationType.CREATE) {
                        firestore.document(adminPath).set(adminPayload)
                    }
                }

                syncPlatformsWithCloud(uid)
                appendAuditRecord(
                    actorUid = uid,
                    actorRole = initialRole.wireValue,
                    action = "SESSION_BOOTSTRAP",
                    targetType = "USER_PROFILE",
                    targetId = uid,
                    outcome = if (existingSnap == null) "QUEUED_OFFLINE" else "SUCCESS",
                    details = "Profile initialized with backend-verified role ${initialRole.label}."
                )

                FirestoreUserProfile(
                    id = uid,
                    userId = uid,
                    email = firebaseUser.email ?: "",
                    displayName = firebaseUser.displayName ?: "OMEGA Operator",
                    role = initialRole.wireValue
                )
            } else {
                val parsed = existingSnap.toObject(
                    FirestoreUserProfile::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                ) ?: FirestoreUserProfile(id = uid, userId = uid)

                if (isBootstrappedAdmin) {
                    val adminRef = firestore.collection("admins").document(uid)
                    val adminSnap = withTimeoutOrNull(CLOUD_READ_TIMEOUT_MS) {
                        adminRef.get(Source.DEFAULT).await()
                    }
                    if (adminSnap != null && !adminSnap.exists()) {
                        val adminPayload = mapOf(
                            "userId" to uid,
                            "email" to (firebaseUser.email ?: ""),
                            "role" to UserRole.SUPER_ADMINISTRATOR.wireValue,
                            "grantedBy" to "SYSTEM_BOOTSTRAP",
                            "createdAt" to FieldValue.serverTimestamp()
                        )
                        awaitCloudWriteOrQueue(adminRef.path, OperationType.CREATE) {
                            adminRef.set(adminPayload)
                        }
                    }
                }

                syncPlatformsWithCloud(uid)
                appendAuditRecord(
                    actorUid = uid,
                    actorRole = parsed.role,
                    action = "SESSION_LOGIN",
                    targetType = "AUTH",
                    targetId = uid,
                    outcome = "SUCCESS",
                    details = "Authenticated Google session verified."
                )
                parsed
            }

            Result.success(profile)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    suspend fun ensureLocalDatabaseReady() {
        withContext(Dispatchers.IO) {
            localDb.schemaMigrationDao().insertIgnore(
                SchemaMigrationEntity(
                    migrationVersion = 3,
                    description = "Phase 2: Add source_configs, connection_test_history, observation_sessions, acquisition_task_history, source_diagnostics, import_jobs",
                    appliedAtMs = System.currentTimeMillis(),
                    checksum = "omega-v3-phase2-acquisition"
                )
            )
            localDb.schemaMigrationDao().insertIgnore(
                SchemaMigrationEntity(
                    migrationVersion = 4,
                    description = "Phase 3: Add normalized_events, source_event_mappings, event_verification_records, event_identity_matches, duplicate_detection_records, event_processing_history",
                    appliedAtMs = System.currentTimeMillis(),
                    checksum = "omega-v4-phase3-normalization"
                )
            )
        }
    }

    private suspend fun syncPlatformsWithCloud(uid: String) {
        val localPlatforms = localDb.platformDao().getAll()
        for (platform in localPlatforms) {
            val safeId = sanitizeId(platform.platformId)
            val docRef = firestore.collection("users").document(uid)
                .collection("platforms").document(safeId)
            try {
                val existing = withTimeoutOrNull(CLOUD_READ_TIMEOUT_MS) {
                    docRef.get(Source.DEFAULT).await()
                }
                if (existing != null && !existing.exists()) {
                    val payload = mapOf(
                        "platformId" to safeId,
                        "name" to platform.name,
                        "connectionStatus" to platform.connectionStatus,
                        "integrationType" to platform.integrationType,
                        "endpointUrl" to platform.endpointUrl,
                        "monitoringEnabled" to platform.monitoringEnabled,
                        "monitoringStatus" to platform.monitoringStatus,
                        "dataAvailability" to platform.dataAvailability,
                        "dataQualityScore" to platform.dataQualityScore.toLong(),
                        "eventsObservedCount" to platform.eventsObservedCount.toLong(),
                        "latestError" to platform.latestError,
                        "platformCategory" to platform.platformCategory,
                        "isEnabled" to platform.isEnabled,
                        "reliabilityScore" to platform.reliabilityScore.toLong(),
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    ).filterValues { it != null }
                    awaitCloudWriteOrQueue(docRef.path, OperationType.CREATE) {
                        docRef.set(payload)
                    }
                } else if (existing != null && existing.exists()) {
                    val cloudUpdatedMs = existing.getTimestamp("updatedAt")?.toDate()?.time ?: 0L
                    if (cloudUpdatedMs > platform.updatedAtMs) {
                        val normalizedStatus = PlatformConnectionStatus.fromRaw(
                            existing.getString("connectionStatus")
                        ).name
                        localDb.platformDao().upsert(
                            platform.copy(
                                endpointUrl = existing.getString("endpointUrl") ?: platform.endpointUrl,
                                monitoringEnabled = existing.getBoolean("monitoringEnabled") ?: platform.monitoringEnabled,
                                monitoringStatus = existing.getString("monitoringStatus") ?: platform.monitoringStatus,
                                integrationType = existing.getString("integrationType") ?: platform.integrationType,
                                connectionStatus = normalizedStatus,
                                dataAvailability = existing.getString("dataAvailability") ?: platform.dataAvailability,
                                latestError = existing.getString("latestError"),
                                platformCategory = existing.getString("platformCategory") ?: platform.platformCategory,
                                isEnabled = existing.getBoolean("isEnabled") ?: platform.isEnabled,
                                reliabilityScore = existing.getLong("reliabilityScore")?.toInt() ?: platform.reliabilityScore,
                                updatedAtMs = cloudUpdatedMs
                            )
                        )
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                handleFirestoreError(e, OperationType.WRITE, docRef.path)
            }
        }
    }

    suspend fun testPlatformReachability(
        platformId: String,
        actorRole: UserRole
    ): Result<PlatformEntity> = testAcquisitionInternal(platformId, verifyData = false, actorRole = actorRole)

    suspend fun testDataIntegration(
        platformId: String,
        actorRole: UserRole
    ): Result<PlatformEntity> = testAcquisitionInternal(platformId, verifyData = true, actorRole = actorRole)

    suspend fun testPlatformConnection(
        platformId: String,
        actorRole: UserRole
    ): Result<PlatformEntity> = testPlatformReachability(platformId, actorRole)

    private suspend fun testAcquisitionInternal(
        platformId: String,
        verifyData: Boolean,
        actorRole: UserRole
    ): Result<PlatformEntity> {
        return try {
            val uid = requireUserId()
            val res = acquisitionCoordinator.executeConnectionCheck(
                platformId = platformId,
                verifyData = verifyData,
                actorUid = uid,
                actorRole = actorRole
            ) { action, targetType, targetId, outcome, details ->
                appendAuditRecord(uid, actorRole.wireValue, action, targetType, targetId, outcome, details)
            }
            res.onSuccess { updated ->
                syncPlatformUpdateToCloud(uid, updated)
            }
            res
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "testAcquisitionInternal failed", e)
            Result.failure(e)
        }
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
        actorRole: UserRole
    ): Result<PlatformEntity> {
        return try {
            val uid = requireUserId()
            val res = acquisitionCoordinator.saveSourceConfiguration(
                platformId = platformId,
                platformCategory = platformCategory,
                integrationMethod = integrationMethod,
                websiteUrl = websiteUrl,
                apiEndpointUrl = apiEndpointUrl,
                authScheme = authScheme,
                authHeaderName = authHeaderName,
                newSecret = newSecret,
                clearStoredSecret = clearStoredSecret,
                rateLimitRpm = rateLimitRpm,
                connectTimeoutSec = connectTimeoutSec,
                retryLimit = retryLimit,
                checkIntervalMinutes = checkIntervalMinutes,
                experimentalEndpoint = experimentalEndpoint,
                allowWebObservation = allowWebObservation,
                monitoringEnabled = monitoringEnabled,
                actorRole = actorRole
            ) { action, targetType, targetId, outcome, details ->
                appendAuditRecord(uid, actorRole.wireValue, action, targetType, targetId, outcome, details)
            }
            res.onSuccess { updated ->
                syncPlatformUpdateToCloud(uid, updated)
            }
            res
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun updatePlatformConfiguration(
        platformId: String,
        endpointUrl: String,
        monitoringEnabled: Boolean,
        integrationType: String,
        actorRole: UserRole
    ): Result<PlatformEntity> {
        val existing = localDb.platformDao().getById(platformId)
            ?: return Result.failure(IllegalArgumentException("Unknown platform: $platformId"))
        val existingCfg = localDb.sourceConfigDao().getByPlatformId(platformId)
        val resolvedMethod = IntegrationMethod.fromRaw(integrationType.ifBlank { existing.integrationType })
        return saveSourceConfiguration(
            platformId = platformId,
            platformCategory = existing.platformCategory,
            integrationMethod = resolvedMethod.id,
            websiteUrl = if (resolvedMethod == IntegrationMethod.PERMITTED_WEB_OBSERVATION) endpointUrl else existingCfg?.websiteUrl.orEmpty(),
            apiEndpointUrl = if (resolvedMethod != IntegrationMethod.PERMITTED_WEB_OBSERVATION) endpointUrl else existingCfg?.apiEndpointUrl.orEmpty(),
            authScheme = existingCfg?.authScheme ?: AuthScheme.NONE.id,
            authHeaderName = existingCfg?.authHeaderName.orEmpty(),
            newSecret = null,
            clearStoredSecret = false,
            rateLimitRpm = existingCfg?.rateLimitRpm ?: 12,
            connectTimeoutSec = existingCfg?.connectTimeoutSec ?: 8,
            retryLimit = existingCfg?.retryLimit ?: 3,
            checkIntervalMinutes = existingCfg?.checkIntervalMinutes ?: 30,
            experimentalEndpoint = existingCfg?.experimentalEndpoint ?: false,
            allowWebObservation = existingCfg?.allowWebObservation ?: (resolvedMethod == IntegrationMethod.PERMITTED_WEB_OBSERVATION),
            monitoringEnabled = monitoringEnabled,
            actorRole = actorRole
        )
    }

    suspend fun togglePlatformEnabled(
        platformId: String,
        enabled: Boolean,
        actorRole: UserRole
    ): Result<PlatformEntity> {
        return try {
            val uid = requireUserId()
            val res = acquisitionCoordinator.togglePlatformEnabled(platformId, enabled, actorRole) { action, targetType, targetId, outcome, details ->
                appendAuditRecord(uid, actorRole.wireValue, action, targetType, targetId, outcome, details)
            }
            res.onSuccess { syncPlatformUpdateToCloud(uid, it) }
            res
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun registerNewPlatform(
        name: String,
        integrationType: String,
        endpointUrl: String,
        actorRole: UserRole
    ): Result<PlatformEntity> = registerNewPlatform(
        name = name,
        platformCategory = PlatformCategory.SPORTSBOOK_VIRTUAL_HUB.id,
        integrationMethod = integrationType,
        endpointUrl = endpointUrl,
        experimentalEndpoint = false,
        actorRole = actorRole
    )

    suspend fun registerNewPlatform(
        name: String,
        platformCategory: String,
        integrationMethod: String,
        endpointUrl: String,
        experimentalEndpoint: Boolean,
        actorRole: UserRole
    ): Result<PlatformEntity> {
        return try {
            val uid = requireUserId()
            if (!actorRole.canManagePlatforms()) {
                appendAuditRecord(
                    actorUid = uid,
                    actorRole = actorRole.wireValue,
                    action = "PLATFORM_REGISTER_DENIED",
                    targetType = "PLATFORM",
                    targetId = name,
                    outcome = "PERMISSION_DENIED",
                    details = "Role ${actorRole.label} cannot register new platforms."
                )
                return Result.failure(SecurityException("Permission denied: Administrator role required to register new platforms."))
            }

            val cleanName = name.trim()
            require(cleanName.length in 2..60) { "Platform name must be 2–60 characters." }
            val cleanId = sanitizeId(cleanName.lowercase().replace(" ", "_"))
            if (localDb.platformDao().getById(cleanId) != null) {
                return Result.failure(IllegalArgumentException("Platform '$cleanName' already exists in registry."))
            }

            val urlCheck = urlValidator.validateOptional(endpointUrl)
            if (!urlCheck.isValid) {
                return Result.failure(IllegalArgumentException(urlCheck.errorReason ?: "Invalid endpoint URL."))
            }

            val resolvedCategory = PlatformCategory.fromRaw(platformCategory)
            val resolvedMethod = IntegrationMethod.fromRaw(integrationMethod)
            val cleanUrl = urlCheck.normalizedUrl
            val now = System.currentTimeMillis()
            val entity = PlatformEntity(
                platformId = cleanId,
                name = cleanName,
                connectionStatus = if (cleanUrl.isBlank()) PlatformConnectionStatus.NOT_CONFIGURED.name else PlatformConnectionStatus.DISCONNECTED.name,
                integrationType = resolvedMethod.id,
                endpointUrl = cleanUrl,
                monitoringEnabled = false,
                monitoringStatus = "IDLE",
                dataAvailability = if (resolvedMethod == IntegrationMethod.MANUAL_IMPORT) "MANUAL_IMPORT_READY" else "PHASE_2_AWAITING_VERIFY",
                dataQualityScore = 0,
                eventsObservedCount = 0,
                updatedAtMs = now,
                platformCategory = resolvedCategory.id,
                isEnabled = true,
                reliabilityScore = 0
            )
            localDb.platformDao().upsert(entity)
            localDb.sourceConfigDao().upsert(
                SourceConfigEntity(
                    platformId = cleanId,
                    platformCategory = resolvedCategory.id,
                    integrationMethod = resolvedMethod.id,
                    websiteUrl = if (resolvedMethod == IntegrationMethod.PERMITTED_WEB_OBSERVATION) cleanUrl else "",
                    apiEndpointUrl = if (resolvedMethod != IntegrationMethod.PERMITTED_WEB_OBSERVATION) cleanUrl else "",
                    credentialAlias = "cred_$cleanId",
                    experimentalEndpoint = experimentalEndpoint,
                    allowWebObservation = resolvedMethod == IntegrationMethod.PERMITTED_WEB_OBSERVATION,
                    updatedAtMs = now
                )
            )
            syncPlatformCreateToCloud(uid, entity)

            localDb.systemActivityDao().insert(
                SystemActivityEntity(
                    activityId = "act-${UUID.randomUUID().toString().take(8)}",
                    activityType = "SOURCE_REGISTERED",
                    platformId = entity.platformId,
                    summary = "Registered source '${entity.name}' (${resolvedMethod.label}, status: ${PlatformConnectionStatus.fromRaw(entity.connectionStatus).label}).",
                    severity = ActivitySeverity.SUCCESS.name,
                    createdAtMs = now
                )
            )
            appendAuditRecord(
                actorUid = uid,
                actorRole = actorRole.wireValue,
                action = "SOURCE_REGISTERED",
                targetType = "PLATFORM",
                targetId = entity.platformId,
                outcome = "SUCCESS",
                details = "Registered ${entity.name} (${resolvedMethod.id})"
            )
            Result.success(entity)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun startObservationSession(
        platformId: String,
        categoryId: String,
        schedulePeriodic: Boolean,
        actorRole: UserRole
    ): Result<ObservationSessionEntity> {
        return try {
            val uid = requireUserId()
            acquisitionCoordinator.startSession(platformId, categoryId, schedulePeriodic, actorRole) { action, type, id, outcome, details ->
                appendAuditRecord(uid, actorRole.wireValue, action, type, id, outcome, details)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun pauseObservationSession(
        sessionId: String,
        actorRole: UserRole
    ): Result<ObservationSessionEntity> {
        return try {
            val uid = requireUserId()
            acquisitionCoordinator.pauseSession(sessionId, actorRole) { action, type, id, outcome, details ->
                appendAuditRecord(uid, actorRole.wireValue, action, type, id, outcome, details)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun resumeObservationSession(
        sessionId: String,
        actorRole: UserRole
    ): Result<ObservationSessionEntity> {
        return try {
            val uid = requireUserId()
            acquisitionCoordinator.resumeSession(sessionId, actorRole) { action, type, id, outcome, details ->
                appendAuditRecord(uid, actorRole.wireValue, action, type, id, outcome, details)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun stopObservationSession(
        sessionId: String,
        actorRole: UserRole
    ): Result<ObservationSessionEntity> {
        return try {
            val uid = requireUserId()
            acquisitionCoordinator.stopSession(sessionId, actorRole) { action, type, id, outcome, details ->
                appendAuditRecord(uid, actorRole.wireValue, action, type, id, outcome, details)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun enqueueImmediateCheck(
        platformId: String,
        sessionId: String? = null,
        actorRole: UserRole
    ): Result<String> {
        return try {
            val uid = requireUserId()
            if (!actorRole.canOperateObservations()) {
                return Result.failure(SecurityException("Permission denied: Analyst or Administrator role required."))
            }
            val workId = scheduler.enqueueImmediatePlatformCheck(platformId, sessionId, verifyData = true)
            val now = System.currentTimeMillis()
            localDb.acquisitionTaskHistoryDao().upsert(
                AcquisitionTaskHistoryEntity(
                    taskId = "task-${UUID.randomUUID().toString().take(10)}",
                    workRequestId = workId,
                    uniqueWorkName = OmegaWorkScheduler.oneTimeWorkName(platformId),
                    platformId = platformId,
                    sessionId = sessionId,
                    triggerType = "ONE_TIME",
                    taskStatus = "ENQUEUED",
                    executionSummary = "Enqueued immediate background verification task.",
                    scheduledAtMs = now
                )
            )
            appendAuditRecord(uid, actorRole.wireValue, "BACKGROUND_CHECK_ENQUEUED", "PLATFORM", platformId, "ENQUEUED", "WorkId=$workId")
            Result.success(workId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun cancelBackgroundWork(platformId: String, actorRole: UserRole): Result<Unit> {
        return try {
            val uid = requireUserId()
            if (!actorRole.canOperateObservations()) {
                return Result.failure(SecurityException("Permission denied: Analyst or Administrator role required."))
            }
            scheduler.cancelPlatformWork(platformId)
            val existing = localDb.platformDao().getById(platformId)
            if (existing != null && existing.monitoringEnabled) {
                val updated = existing.copy(
                    monitoringEnabled = false,
                    monitoringStatus = "CANCELLED_BY_OPERATOR",
                    updatedAtMs = System.currentTimeMillis()
                )
                localDb.platformDao().upsert(updated)
                syncPlatformUpdateToCloud(uid, updated)
            }
            appendAuditRecord(uid, actorRole.wireValue, "BACKGROUND_WORK_CANCELLED", "PLATFORM", platformId, "CANCELLED", "Cancelled scheduled acquisition work.")
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun previewManualImport(
        platformId: String,
        categoryId: String,
        format: String,
        sourceLabel: String,
        rawContent: String
    ): ImportPreviewResult = acquisitionCoordinator.previewManualImport(
        platformId, categoryId, format, sourceLabel, rawContent
    )

    suspend fun commitManualImport(
        platformId: String,
        categoryId: String,
        format: String,
        sourceLabel: String,
        rawContent: String,
        actorRole: UserRole
    ): Result<ImportJobEntity> {
        return try {
            val uid = requireUserId()
            val res = acquisitionCoordinator.commitManualImport(
                platformId = platformId,
                categoryId = categoryId,
                format = format,
                sourceLabel = sourceLabel,
                rawContent = rawContent,
                actorUid = uid,
                actorRole = actorRole
            ) { action, type, id, outcome, details ->
                appendAuditRecord(uid, actorRole.wireValue, action, type, id, outcome, details)
            }
            res.onSuccess {
                localDb.platformDao().getById(platformId)?.let { syncPlatformUpdateToCloud(uid, it) }
            }
            res
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun reviewNormalizedEvent(
        normalizedEventId: String,
        newStatus: EventVerificationStatus,
        notes: String,
        actorRole: UserRole
    ): Result<NormalizedEventEntity> {
        return try {
            val uid = requireUserId()
            val result = eventPipeline.reviewNormalizedEvent(
                normalizedEventId = normalizedEventId,
                newStatus = newStatus,
                notes = notes,
                actorUid = uid,
                actorRole = actorRole
            )
            result.onSuccess { updated ->
                appendAuditRecord(
                    actorUid = uid,
                    actorRole = actorRole.wireValue,
                    action = "EVENT_VERIFICATION_REVIEWED",
                    targetType = "NORMALIZED_EVENT",
                    targetId = normalizedEventId,
                    outcome = newStatus.name,
                    details = "${updated.homeTeamRaw} vs ${updated.awayTeamRaw}: $notes"
                )
                localDb.systemActivityDao().insert(
                    SystemActivityEntity(
                        activityId = "act-${UUID.randomUUID().toString().take(8)}",
                        activityType = "EVENT_VERIFICATION_REVIEW",
                        platformId = updated.platformId,
                        categoryId = updated.categoryId,
                        summary = "${updated.homeTeamRaw} vs ${updated.awayTeamRaw} marked ${newStatus.label} by ${actorRole.label}.",
                        severity = ActivitySeverity.INFO.name,
                        createdAtMs = System.currentTimeMillis()
                    )
                )
                localDb.platformDao().getById(updated.platformId)?.let { syncPlatformUpdateToCloud(uid, it) }
            }.onFailure { err ->
                if (err is SecurityException) {
                    appendAuditRecord(
                        actorUid = uid,
                        actorRole = actorRole.wireValue,
                        action = "EVENT_VERIFICATION_REVIEW_DENIED",
                        targetType = "NORMALIZED_EVENT",
                        targetId = normalizedEventId,
                        outcome = "PERMISSION_DENIED",
                        details = err.message ?: "Insufficient role"
                    )
                }
            }
            result
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun reviewIdentityMatch(
        matchId: String,
        confirmed: Boolean,
        notes: String,
        actorRole: UserRole
    ): Result<EventIdentityMatchEntity> {
        return try {
            val uid = requireUserId()
            val result = eventPipeline.reviewIdentityMatch(
                matchId = matchId,
                confirmed = confirmed,
                notes = notes,
                actorUid = uid,
                actorRole = actorRole
            )
            result.onSuccess { updated ->
                appendAuditRecord(
                    actorUid = uid,
                    actorRole = actorRole.wireValue,
                    action = "IDENTITY_MATCH_REVIEWED",
                    targetType = "EVENT_IDENTITY_MATCH",
                    targetId = matchId,
                    outcome = updated.matchStatus,
                    details = updated.reviewNotes ?: notes
                )
                localDb.systemActivityDao().insert(
                    SystemActivityEntity(
                        activityId = "act-${UUID.randomUUID().toString().take(8)}",
                        activityType = "IDENTITY_MATCH_REVIEW",
                        categoryId = updated.categoryId,
                        summary = "Cross-platform match $matchId -> ${updated.matchStatus}.",
                        severity = ActivitySeverity.INFO.name,
                        createdAtMs = System.currentTimeMillis()
                    )
                )
            }.onFailure { err ->
                if (err is SecurityException) {
                    appendAuditRecord(
                        actorUid = uid,
                        actorRole = actorRole.wireValue,
                        action = "IDENTITY_MATCH_REVIEW_DENIED",
                        targetType = "EVENT_IDENTITY_MATCH",
                        targetId = matchId,
                        outcome = "PERMISSION_DENIED",
                        details = err.message ?: "Insufficient role"
                    )
                }
            }
            result
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun executeCommand(
        rawInput: String,
        actorRole: UserRole
    ): Result<CommandLogEntity> {
        return try {
            val uid = requireUserId()
            val platforms = localDb.platformDao().getAll()
            val totalObs = localDb.observationRecordDao().getTotalCount()
            val todayObs = localDb.observationRecordDao().getTodayCount(startOfTodayMillis())
            val errors24h = localDb.systemActivityDao().countErrorsSince(System.currentTimeMillis() - 86_400_000L)
            val prevCommands = localDb.commandLogDao().getRecentForUser(uid, 50)
            val openSessionsCount = localDb.observationSessionDao().getOpenSessions().size
            val committedImportsCount = localDb.importJobDao().countCommittedJobs()
            val normTotal = localDb.normalizedEventDao().getTotalCount()
            val verifiedEv = localDb.normalizedEventDao().getCountByStatus(EventVerificationStatus.VERIFIED.name)
            val partialEv = localDb.normalizedEventDao().getCountByStatus(EventVerificationStatus.PARTIALLY_VERIFIED.name)
            val pendingEv = localDb.normalizedEventDao().getCountByStatus(EventVerificationStatus.PENDING_VERIFICATION.name)
            val rejectedEv = localDb.normalizedEventDao().getCountByStatus(EventVerificationStatus.REJECTED.name)
            val reviewEv = localDb.normalizedEventDao().getCountByStatus(EventVerificationStatus.REQUIRES_REVIEW.name)
            val dupCount = localDb.duplicateDetectionRecordDao().getTotalCount()
            val uncertainMatches = localDb.eventIdentityMatchDao().getUncertainCount()
            val procRuns = localDb.eventProcessingHistoryDao().getTotalCount()
            val procSuccess = localDb.eventProcessingHistoryDao().getSuccessCount()
            val procRate = if (procRuns == 0) 0 else ((procSuccess * 100.0) / procRuns).toInt().coerceIn(0, 100)
            val lowerCmd = rawInput.lowercase()
            if (lowerCmd.contains("run a complete") || lowerCmd.contains("run pattern analysis") ||
                lowerCmd.contains("execute full analysis") || lowerCmd.contains("run complete")) {
                if (actorRole.canOperateObservations()) {
                    patternEngine.runAnalysis(
                        scopeType = "FULL_VAULT",
                        actorUid = uid,
                        actorRole = actorRole.wireValue
                    )
                }
            }
            if (lowerCmd.contains("run statistical analysis") || lowerCmd.contains("execute statistical analysis") ||
                lowerCmd.contains("run full statistics")) {
                if (actorRole.canOperateObservations()) {
                    statisticalEngine.runFullStatisticalAnalysis(actorUid = uid, actorRole = actorRole.wireValue)
                }
            }
            if (lowerCmd.contains("monte carlo") || lowerCmd.contains("historical simulation")) {
                if (actorRole.canOperateObservations()) {
                    statisticalEngine.runMonteCarloSimulation(
                        randomSeed = 202606L,
                        simulationCount = 1000,
                        actorUid = uid,
                        actorRole = actorRole.wireValue
                    )
                }
            }

            val vaultEv = localDb.historicalEventRecordDao().getTotalCount()
            val vaultObs = localDb.historicalObservationDao().getTotalCount()
            val vaultCorr = localDb.historicalCorrectionRecordDao().count()
            val patternsCount = localDb.patternDiscoveryDao().count()
            val teamsCount = localDb.teamIntelligenceProfileDao().count()
            val sequencesCount = localDb.sequenceDiscoveryDao().count()
            val anomaliesCount = localDb.anomalyRecordDao().count()
            val analysisRuns = localDb.analysisExecutionHistoryDao().count()

            val statExecs = localDb.statisticalAnalysisExecutionDao().count()
            val statDists = localDb.statisticalDistributionDao().count()
            val bayesCount = localDb.bayesianAnalysisResultDao().count()
            val tempCount = localDb.temporalAnalysisResultDao().count()
            val transCount = localDb.transitionAnalysisResultDao().count()
            val statAnoms = localDb.statisticalAnomalyResultDao().count()
            val mcRuns = localDb.monteCarloSimulationDao().count()
            val latestRel = localDb.statisticalAnalysisExecutionDao().getLatestCompleted()?.reliabilityRating
                ?: "INSUFFICIENT_DATA"

            val outcome = OmegaCommandProcessor.evaluate(
                rawInput = rawInput,
                platforms = platforms,
                totalObservations = totalObs,
                todayObservations = todayObs,
                recentErrorsCount = errors24h,
                recentActivities = emptyList(),
                previousCommandsCount = prevCommands.size,
                activeSessionsCount = openSessionsCount,
                importJobsCount = committedImportsCount,
                normalizedEventsTotal = normTotal,
                verifiedEventsCount = verifiedEv,
                partiallyVerifiedEventsCount = partialEv,
                pendingVerificationEventsCount = pendingEv,
                rejectedEventsCount = rejectedEv,
                requiresReviewEventsCount = reviewEv,
                duplicateRecordsCount = dupCount,
                uncertainMatchesCount = uncertainMatches,
                processingRunsCount = procRuns,
                processingSuccessRatePct = procRate,
                vaultEventsTotal = vaultEv,
                vaultObservationsTotal = vaultObs,
                vaultCorrectionsTotal = vaultCorr,
                patternsCount = patternsCount,
                teamsCount = teamsCount,
                sequencesCount = sequencesCount,
                anomaliesCount = anomaliesCount,
                analysisRunsCount = analysisRuns,
                statExecutionsCount = statExecs,
                statDistributionsCount = statDists,
                bayesianResultsCount = bayesCount,
                temporalResultsCount = tempCount,
                transitionResultsCount = transCount,
                statAnomaliesCount = statAnoms,
                monteCarloRunsCount = mcRuns,
                latestStatReliability = latestRel
            )

            val now = System.currentTimeMillis()
            val commandId = "cmd-${UUID.randomUUID().toString().take(12)}"
            val entity = CommandLogEntity(
                commandId = commandId,
                userId = uid,
                rawCommand = outcome.rawCommand.ifBlank { "(empty)" },
                interpretedIntent = outcome.interpretedIntent,
                targetPlatform = outcome.targetPlatform,
                targetCategory = outcome.targetCategory,
                targetTimeframe = outcome.targetTimeframe,
                executionStatus = outcome.executionStatus.name,
                resultSummary = outcome.resultSummary,
                limitations = outcome.limitations,
                evidenceRefs = outcome.evidenceRefs,
                executedAtMs = now
            )

            localDb.commandLogDao().insert(entity)

            val docPath = "users/$uid/commands/$commandId"
            val payload = mapOf(
                "userId" to uid,
                "rawCommand" to entity.rawCommand.take(1000),
                "interpretedIntent" to entity.interpretedIntent.take(300),
                "targetPlatform" to entity.targetPlatform.take(80),
                "targetCategory" to entity.targetCategory.take(80),
                "targetTimeframe" to entity.targetTimeframe.take(80),
                "executionStatus" to entity.executionStatus,
                "resultSummary" to entity.resultSummary.take(2000),
                "limitations" to entity.limitations.take(1000),
                "evidenceRefs" to entity.evidenceRefs.take(1000),
                "createdAt" to FieldValue.serverTimestamp()
            )
            awaitCloudWriteOrQueue(docPath, OperationType.CREATE) {
                firestore.document(docPath).set(payload)
            }

            localDb.systemActivityDao().insert(
                SystemActivityEntity(
                    activityId = "act-${UUID.randomUUID().toString().take(8)}",
                    activityType = "COMMAND_EXECUTED",
                    summary = "Command [${entity.interpretedIntent}] -> ${outcome.executionStatus.label}",
                    severity = ActivitySeverity.INFO.name,
                    createdAtMs = now
                )
            )
            appendAuditRecord(
                actorUid = uid,
                actorRole = actorRole.wireValue,
                action = "COMMAND_EXECUTED",
                targetType = "COMMAND",
                targetId = commandId,
                outcome = entity.executionStatus,
                details = entity.interpretedIntent
            )

            Result.success(entity)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun clearCommandHistory(): Result<Unit> {
        return try {
            val uid = requireUserId()
            localDb.commandLogDao().clearForUser(uid)
            val snap = withTimeoutOrNull(CLOUD_READ_TIMEOUT_MS) {
                firestore.collection("users").document(uid).collection("commands").get(Source.DEFAULT).await()
            }
            if (snap != null) {
                val batch = firestore.batch()
                for (doc in snap.documents) {
                    batch.delete(doc.reference)
                }
                awaitCloudWriteOrQueue("users/$uid/commands", OperationType.DELETE) {
                    batch.commit()
                }
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, "users/${auth.currentUser?.uid}/commands")
            Result.failure(e)
        }
    }

    suspend fun updateSetting(key: String, value: String, section: String, actorRole: UserRole): Result<Unit> {
        return try {
            val uid = requireUserId()
            val now = System.currentTimeMillis()
            localDb.appSettingDao().upsert(
                AppSettingEntity(
                    settingKey = key,
                    settingValue = value,
                    section = section,
                    updatedAtMs = now
                )
            )
            val safeDocId = sanitizeId(key.replace(".", "_"))
            val docRef = firestore.collection("users").document(uid).collection("settings").document(safeDocId)
            val existing = withTimeoutOrNull(CLOUD_READ_TIMEOUT_MS) {
                docRef.get(Source.DEFAULT).await()
            }
            if (existing != null && existing.exists()) {
                awaitCloudWriteOrQueue(docRef.path, OperationType.UPDATE) {
                    docRef.update(
                        mapOf(
                            "settingValue" to value.take(300),
                            "section" to section,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                }
            } else {
                awaitCloudWriteOrQueue(docRef.path, OperationType.CREATE) {
                    docRef.set(
                        mapOf(
                            "settingKey" to key.take(100),
                            "settingValue" to value.take(300),
                            "section" to section,
                            "createdAt" to FieldValue.serverTimestamp(),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                }
            }

            appendAuditRecord(
                actorUid = uid,
                actorRole = actorRole.wireValue,
                action = "SETTING_UPDATED",
                targetType = "SETTING",
                targetId = safeDocId,
                outcome = "SUCCESS",
                details = "$key = $value"
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "users/${auth.currentUser?.uid}/settings")
            Result.failure(e)
        }
    }

    suspend fun markNotificationRead(id: String) {
        localDb.systemNotificationDao().markRead(id)
    }

    suspend fun markAllNotificationsRead() {
        localDb.systemNotificationDao().markAllRead()
    }

    suspend fun clearNotificationPreservingAudit(
        notification: SystemNotificationEntity,
        actorRole: UserRole
    ) {
        val uid = auth.currentUser?.uid
        localDb.systemNotificationDao().clearNotification(notification.notificationId)
        if (!uid.isNullOrBlank()) {
            appendAuditRecord(
                actorUid = uid,
                actorRole = actorRole.wireValue,
                action = "NOTIFICATION_CLEARED",
                targetType = "NOTIFICATION",
                targetId = notification.notificationId,
                outcome = "AUDIT_PRESERVED",
                details = "Cleared UI notification '${notification.title}'; system audit record preserved."
            )
        }
    }

    suspend fun updateUserRoleOnBackend(
        targetUser: FirestoreUserProfile,
        newRole: UserRole,
        actorRole: UserRole
    ): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        val authFailure = validateRoleChangeAuthorization(
            actorUid = uid,
            actorRole = actorRole,
            targetUid = targetUser.userId,
            targetEmail = targetUser.email,
            targetCurrentRole = UserRole.fromWire(targetUser.role),
            newRole = newRole
        )
        if (authFailure != null) {
            appendAuditRecord(
                actorUid = uid,
                actorRole = actorRole.wireValue,
                action = "ROLE_ESCALATION_BLOCKED",
                targetType = "USER",
                targetId = targetUser.userId,
                outcome = "DENIED",
                details = authFailure
            )
            return Result.failure(SecurityException(authFailure))
        }
        val targetPath = "users/${targetUser.userId}"
        return try {
            val targetUserRef = firestore.document(targetPath)
            val adminRef = firestore.collection("admins").document(targetUser.userId)
            val adminExists = withTimeout(RBAC_SERVER_TIMEOUT_MS) {
                adminRef.get(Source.SERVER).await().exists()
            }

            val batch = firestore.batch()
            batch.update(
                targetUserRef,
                mapOf(
                    "role" to newRole.wireValue,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            if (newRole == UserRole.ADMINISTRATOR || newRole == UserRole.SUPER_ADMINISTRATOR) {
                batch.set(
                    adminRef,
                    mapOf(
                        "userId" to targetUser.userId,
                        "email" to targetUser.email,
                        "role" to newRole.wireValue,
                        "grantedBy" to uid,
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                )
            } else if (adminExists && targetUser.userId != uid) {
                batch.delete(adminRef)
            }

            withTimeout(RBAC_SERVER_TIMEOUT_MS) {
                batch.commit().await()
            }

            appendAuditRecord(
                actorUid = uid,
                actorRole = actorRole.wireValue,
                action = "USER_ROLE_UPDATED",
                targetType = "USER",
                targetId = targetUser.userId,
                outcome = "SUCCESS",
                details = "Updated ${targetUser.email} role to ${newRole.label}."
            )
            Result.success(Unit)
        } catch (_: TimeoutCancellationException) {
            appendAuditRecord(
                actorUid = uid,
                actorRole = actorRole.wireValue,
                action = "USER_ROLE_UPDATE_REJECTED",
                targetType = "USER",
                targetId = targetUser.userId,
                outcome = "OFFLINE_TIMEOUT",
                details = "Server confirmation required for RBAC changes; device appears offline."
            )
            Result.failure(IllegalStateException("Cannot modify permissions while offline. Server confirmation required."))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, targetPath)
            appendAuditRecord(
                actorUid = uid,
                actorRole = actorRole.wireValue,
                action = "USER_ROLE_UPDATE_REJECTED",
                targetType = "USER",
                targetId = targetUser.userId,
                outcome = "BACKEND_DENIED",
                details = e.localizedMessage ?: "Permission denied by backend rules"
            )
            Result.failure(e)
        }
    }

    suspend fun verifyBackendConnectivity(): Result<Long> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not authenticated"))
        return try {
            val startNs = System.nanoTime()
            withTimeout(CLOUD_SERVER_PING_TIMEOUT_MS) {
                firestore.collection("users").document(uid).get(Source.SERVER).await()
            }
            val latencyMs = (System.nanoTime() - startNs) / 1_000_000L
            Result.success(latencyMs)
        } catch (_: TimeoutCancellationException) {
            Result.failure(IllegalStateException("Server ping timed out (offline; Room & local Firestore cache active)"))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.GET, "users/$uid")
            Result.failure(e)
        }
    }

    suspend fun getStorageDiagnostics(): StorageDiagnostics = withContext(Dispatchers.IO) {
        val dbFile = dbFileProvider()
        val dbBytes = if (dbFile != null && dbFile.exists()) dbFile.length() else 0L
        val dir = filesDirProvider()
        val appBytes = if (dir != null && dir.exists()) calculateFolderBytes(dir) else 0L
        StorageDiagnostics(
            databaseFileBytes = dbBytes,
            appFilesBytes = appBytes,
            databasePath = dbFile?.name ?: OmegaDatabase.DATABASE_NAME
        )
    }

    private suspend fun syncPlatformCreateToCloud(uid: String, entity: PlatformEntity) {
        val safeId = sanitizeId(entity.platformId)
        val docRef = firestore.collection("users").document(uid).collection("platforms").document(safeId)
        val payload = mapOf(
            "platformId" to safeId,
            "name" to entity.name,
            "connectionStatus" to entity.connectionStatus,
            "integrationType" to entity.integrationType,
            "endpointUrl" to entity.endpointUrl,
            "monitoringEnabled" to entity.monitoringEnabled,
            "monitoringStatus" to entity.monitoringStatus,
            "dataAvailability" to entity.dataAvailability,
            "dataQualityScore" to entity.dataQualityScore.toLong(),
            "eventsObservedCount" to entity.eventsObservedCount.toLong(),
            "latestError" to entity.latestError,
            "platformCategory" to entity.platformCategory,
            "isEnabled" to entity.isEnabled,
            "reliabilityScore" to entity.reliabilityScore.toLong(),
            "createdAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp()
        ).filterValues { it != null }
        awaitCloudWriteOrQueue(docRef.path, OperationType.CREATE) {
            docRef.set(payload)
        }
    }

    private suspend fun syncPlatformUpdateToCloud(uid: String, entity: PlatformEntity) {
        val safeId = sanitizeId(entity.platformId)
        val docRef = firestore.collection("users").document(uid).collection("platforms").document(safeId)
        try {
            val existing = withTimeoutOrNull(CLOUD_READ_TIMEOUT_MS) {
                docRef.get(Source.DEFAULT).await()
            }
            if (existing == null || !existing.exists()) {
                syncPlatformCreateToCloud(uid, entity)
            } else {
                val updates = mutableMapOf<String, Any>(
                    "name" to entity.name,
                    "connectionStatus" to entity.connectionStatus,
                    "integrationType" to entity.integrationType,
                    "endpointUrl" to entity.endpointUrl,
                    "monitoringEnabled" to entity.monitoringEnabled,
                    "monitoringStatus" to entity.monitoringStatus,
                    "dataAvailability" to entity.dataAvailability,
                    "dataQualityScore" to entity.dataQualityScore.toLong(),
                    "eventsObservedCount" to entity.eventsObservedCount.toLong(),
                    "platformCategory" to entity.platformCategory,
                    "isEnabled" to entity.isEnabled,
                    "reliabilityScore" to entity.reliabilityScore.toLong(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                if (entity.latestError != null) {
                    updates["latestError"] = entity.latestError
                }
                awaitCloudWriteOrQueue(docRef.path, OperationType.UPDATE) {
                    docRef.update(updates)
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docRef.path)
        }
    }

    private suspend fun appendAuditRecord(
        actorUid: String,
        actorRole: String,
        action: String,
        targetType: String,
        targetId: String,
        outcome: String,
        details: String
    ) {
        val now = System.currentTimeMillis()
        val auditId = "aud-${UUID.randomUUID().toString().take(12)}"
        localDb.auditTrailDao().append(
            AuditTrailEntity(
                auditId = auditId,
                actorUid = actorUid,
                actorRole = actorRole,
                action = action,
                targetType = targetType,
                targetId = targetId,
                outcome = outcome,
                details = details,
                createdAtMs = now
            )
        )
        val docRef = firestore.collection("users").document(actorUid)
            .collection("audit_logs").document(auditId)
        awaitCloudWriteOrQueue(docRef.path, OperationType.CREATE) {
            docRef.set(
                mapOf(
                    "actorUid" to actorUid,
                    "actorRole" to actorRole.take(40),
                    "action" to action.take(80),
                    "targetType" to targetType.take(60),
                    "targetId" to targetId.take(128),
                    "outcome" to outcome.take(40),
                    "details" to details.take(1000),
                    "createdAt" to FieldValue.serverTimestamp()
                )
            )
        }
    }

    private suspend fun <T> awaitCloudWriteOrQueue(
        path: String,
        op: OperationType,
        taskBlock: () -> com.google.android.gms.tasks.Task<T>
    ): Boolean {
        return try {
            withTimeout(CLOUD_WRITE_ACK_TIMEOUT_MS) {
                taskBlock().await()
            }
            true
        } catch (_: TimeoutCancellationException) {
            Log.i(TAG, "Cloud ACK delayed/offline ($path); write queued in Firestore local cache.")
            false
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, op, path)
            false
        }
    }

    private fun calculateFolderBytes(file: File): Long {
        if (file.isFile) return file.length()
        return file.listFiles()?.sumOf { calculateFolderBytes(it) } ?: 0L
    }

    private fun sanitizeId(raw: String): String {
        val cleaned = raw.replace(Regex("[^a-zA-Z0-9_\\-]"), "_")
        return cleaned.ifBlank { "id_${UUID.randomUUID().toString().take(6)}" }.take(120)
    }

    private fun startOfTodayMillis(): Long {
        return Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
    }

    /**
     * Reconciles unfinished acquisition history against WorkManager after the
     * authenticated workstation is opened. Missing/pruned work records remain
     * pending for manual inspection rather than being falsely marked failed.
     */
    suspend fun reconcilePendingAcquisitionTasks(): Int {
        val manager = acquisitionWorkManager ?: return 0
        return try {
            com.example.worker.reconcilePendingAcquisitionTasks(
                db = localDb,
                workManager = manager,
                nowMs = System.currentTimeMillis()
            )
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            Log.w(TAG, "Acquisition task recovery could not complete; pending rows were preserved.", error)
            0
        }
    }

    suspend fun runSystemHealthCheck(): com.example.data.security.SystemHealthSnapshot =
        com.example.data.security.OmegaSystemHealthChecker.inspect(localDb, credentialVault)

    suspend fun recoverStaleJobs(
        maxAgeMs: Long = 30 * 60_000L,
        actorUid: String = auth.currentUser?.uid ?: "system-recovery",
        actorRole: UserRole = UserRole.ADMINISTRATOR
    ): Int = OperationalSchedulerService(localDb, operationalDispatcher)
        .recoverStaleRunningJobs(maxAgeMs, actorUid, actorRole)

    companion object {
        private const val TAG = "OmegaRepository"
        private const val CLOUD_READ_TIMEOUT_MS = 4_000L
        private const val CLOUD_WRITE_ACK_TIMEOUT_MS = 3_500L
        private const val CLOUD_SERVER_PING_TIMEOUT_MS = 5_000L
        private const val RBAC_SERVER_TIMEOUT_MS = 8_000L
        const val BOOTSTRAP_SUPER_ADMIN_EMAIL = "ukaeke@gmail.com"

        /**
         * Service-boundary RBAC policy check. Returns null when authorized, or a safe rejection reason.
         * Server-side firestore.rules remain the final authoritative enforcement layer.
         */
        fun validateRoleChangeAuthorization(
            actorUid: String,
            actorRole: UserRole,
            targetUid: String,
            targetEmail: String,
            targetCurrentRole: UserRole,
            newRole: UserRole
        ): String? {
            if (!actorRole.canManageRoles()) {
                return "Role ${actorRole.label} is not authorized to modify user roles."
            }
            if (actorUid == targetUid) {
                return "Self-modification of your own role is prohibited."
            }
            if (targetEmail.equals(BOOTSTRAP_SUPER_ADMIN_EMAIL, ignoreCase = true) &&
                newRole != UserRole.SUPER_ADMINISTRATOR
            ) {
                return "The bootstrap Super Administrator account cannot be demoted."
            }
            if (actorRole != UserRole.SUPER_ADMINISTRATOR) {
                if (targetCurrentRole.level >= UserRole.ADMINISTRATOR.level) {
                    return "Only a Super Administrator can modify an Administrator or Super Administrator account."
                }
                if (newRole.level >= UserRole.ADMINISTRATOR.level) {
                    return "Only a Super Administrator can grant Administrator or Super Administrator privileges."
                }
            }
            return null
        }
    }
}
