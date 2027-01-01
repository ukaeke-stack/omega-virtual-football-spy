package com.example.ui.state

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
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
import com.example.data.local.PatternDiscoveryEntity
import com.example.data.local.PatternEvidenceEntity
import com.example.data.local.PatternObservationEntity
import com.example.data.local.TeamIntelligenceProfileEntity
import com.example.data.local.HeadToHeadSummaryEntity
import com.example.data.local.SequenceDiscoveryEntity
import com.example.data.local.AnomalyRecordEntity
import com.example.data.local.AnalysisExecutionHistoryEntity
import com.example.data.local.BayesianAnalysisResultEntity
import com.example.data.local.CommandConfirmationEntity
import com.example.data.local.CommandExecutionRecordEntity
import com.example.data.local.JobExecutionEntity
import com.example.data.local.JobStateTransitionEntity
import com.example.data.local.MonteCarloSimulationEntity
import com.example.data.local.OperationalNotificationEntity
import com.example.data.local.OperationalScheduleEntity
import com.example.data.local.StatisticalAnalysisConfigEntity
import com.example.data.local.StatisticalAnalysisExecutionEntity
import com.example.data.local.StatisticalAnomalyResultEntity
import com.example.data.local.StatisticalDistributionEntity
import com.example.data.local.StatisticalResultSummaryEntity
import com.example.data.local.TemporalAnalysisResultEntity
import com.example.data.local.TransitionAnalysisResultEntity
import com.example.data.phase5.ScoreDistributionAnalysis
import com.example.data.phase6.CrossPlatformStatComparison
import com.example.data.phase6.StatisticalConfig
import com.example.data.phase7.CommandExecutionOutcomeP7
import com.example.data.phase7.JobStatus
import com.example.data.phase7.OperationsMetricsSnapshot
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
import com.example.data.phase8.CrossPlatformOverviewMetrics
import com.example.data.phase8.CrossPlatformPatternFinding
import com.example.data.phase8.NetworkGraphSnapshot
import com.example.data.phase8.ReviewDecisionAction
import com.example.data.local.ObservationRecordEntity
import com.example.data.local.ObservationSessionEntity
import com.example.data.local.PlatformEntity
import com.example.data.local.SchemaMigrationEntity
import com.example.data.local.SourceConfigEntity
import com.example.data.local.SourceDiagnosticEntity
import com.example.data.local.SystemActivityEntity
import com.example.data.local.SystemNotificationEntity
import com.example.data.local.VirtualCategoryEntity
import com.example.data.model.EventVerificationStatus
import com.example.data.model.NavDestination
import com.example.data.model.ObservationSessionStatus
import com.example.data.model.PlatformConnectionStatus
import com.example.data.model.UserRole
import com.example.data.model.VirtualCategory
import com.example.data.remote.FirestoreAuditLog
import com.example.data.remote.FirestoreUserProfile
import com.example.data.remote.ImportPreviewResult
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
import com.example.data.phase10.PromotionGateItem
import com.example.data.phase10.SplitStrategy
import com.example.data.repository.OmegaRepository
import com.example.data.repository.StorageDiagnostics
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

data class DashboardMetrics(
    val totalPlatforms: Int = 0,
    val connectedPlatforms: Int = 0,
    val reachablePlatforms: Int = 0,
    val dataVerifiedPlatforms: Int = 0,
    val activeSessions: Int = 0,
    val pausedSessions: Int = 0,
    val backgroundTasksTotal: Int = 0,
    val importJobsTotal: Int = 0,
    val eventsObservedToday: Int = 0,
    val verifiedRecords: Int = 0,
    val pendingValidation: Int = 0,
    val collectionErrors: Int = 0,
    val historicalRecordsTotal: Int = 0,
    val scheduledCount: Int = 0,
    val instantCount: Int = 0,
    val efootballCount: Int = 0,
    val totalIdentifiedEvents: Int = 0,
    val verifiedEvents: Int = 0,
    val pendingVerificationEvents: Int = 0,
    val partiallyVerifiedEvents: Int = 0,
    val rejectedEvents: Int = 0,
    val duplicateEvents: Int = 0,
    val eventsRequiringReview: Int = 0,
    val uncertainIdentityMatches: Int = 0,
    val processingRunsTotal: Int = 0,
    val processingSuccessRatePct: Int = 0,
    val vaultEventsTotal: Int = 0,
    val vaultObservationsTotal: Int = 0,
    val patternsDiscovered: Int = 0,
    val teamsAnalysed: Int = 0,
    val sequencesFound: Int = 0,
    val anomaliesIdentified: Int = 0,
    val latestAnalysisTimestampMs: Long? = null,
    val statRunsTotal: Int = 0,
    val statAnomaliesTotal: Int = 0,
    val monteCarloRunsTotal: Int = 0,
    val latestStatReliability: String = "INSUFFICIENT_DATA"
)

data class BackendHealthSnapshot(
    val firestoreConnected: Boolean = false,
    val firestoreLatencyMs: Long? = null,
    val lastCheckedMs: Long? = null,
    val statusDetail: String = "Checking cloud backend...",
    val hardwareKeystoreBacked: Boolean = false,
    val storageDiagnostics: StorageDiagnostics = StorageDiagnostics(0L, 0L, "")
)

@OptIn(ExperimentalCoroutinesApi::class)
class OmegaViewModel(
    private val repository: OmegaRepository,
    val currentUserId: String
) : ViewModel() {

    init {
        // Run once for this authenticated workstation instance. WorkManager is
        // the source of truth for durable work; the repository preserves rows
        // when a WorkInfo lookup is unavailable or has been pruned.
        viewModelScope.launch {
            repository.reconcilePendingAcquisitionTasks()
        }
    }

    private val _selectedDestination = MutableStateFlow(NavDestination.OVERVIEW)
    val selectedDestination: StateFlow<NavDestination> = _selectedDestination.asStateFlow()

    private val _selectedPlatformId = MutableStateFlow<String?>(null)
    val selectedPlatformId: StateFlow<String?> = _selectedPlatformId.asStateFlow()

    private val _isSidebarExpanded = MutableStateFlow(true)
    val isSidebarExpanded: StateFlow<Boolean> = _isSidebarExpanded.asStateFlow()

    private val _commandInput = MutableStateFlow("")
    val commandInput: StateFlow<String> = _commandInput.asStateFlow()

    private val _isCommandProcessing = MutableStateFlow(false)
    val isCommandProcessing: StateFlow<Boolean> = _isCommandProcessing.asStateFlow()

    private val _lastCommandResult = MutableStateFlow<CommandLogEntity?>(null)
    val lastCommandResult: StateFlow<CommandLogEntity?> = _lastCommandResult.asStateFlow()

    private val _lastCommandOutcomeP7 = MutableStateFlow<CommandExecutionOutcomeP7?>(null)
    val lastCommandOutcomeP7: StateFlow<CommandExecutionOutcomeP7?> = _lastCommandOutcomeP7.asStateFlow()

    private val _actionBannerMessage = MutableStateFlow<String?>(null)
    val actionBannerMessage: StateFlow<String?> = _actionBannerMessage.asStateFlow()

    private val _testingPlatformId = MutableStateFlow<String?>(null)
    val testingPlatformId: StateFlow<String?> = _testingPlatformId.asStateFlow()

    private val _activeImportPreview = MutableStateFlow<ImportPreviewResult?>(null)
    val activeImportPreview: StateFlow<ImportPreviewResult?> = _activeImportPreview.asStateFlow()

    private val _backendHealth = MutableStateFlow(
        BackendHealthSnapshot(hardwareKeystoreBacked = repository.isHardwareKeystoreBacked())
    )
    val backendHealth: StateFlow<BackendHealthSnapshot> = _backendHealth.asStateFlow()

    val userProfileState: StateFlow<UiState<FirestoreUserProfile?>> =
        repository.observeCurrentUserProfile(currentUserId)
            .map<FirestoreUserProfile?, UiState<FirestoreUserProfile?>> { UiState.Success(it) }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                emit(UiState.Error((firestoreError ?: error).message ?: "Failed to load user profile"))
            }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Loading)

    val currentUserRole: StateFlow<UserRole> = userProfileState
        .map { state ->
            when (state) {
                is UiState.Success -> UserRole.fromWire(state.data?.role)
                else -> UserRole.READ_ONLY
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UserRole.READ_ONLY)

    val platforms: StateFlow<List<PlatformEntity>> = repository.observePlatforms()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val categories: StateFlow<List<VirtualCategoryEntity>> = repository.observeCategories()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val recentObservations: StateFlow<List<ObservationRecordEntity>> = repository.observeRecentObservations()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val commandHistory: StateFlow<List<CommandLogEntity>> = repository.observeCommandHistory(currentUserId)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val recentActivities: StateFlow<List<SystemActivityEntity>> = repository.observeRecentActivities()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val recentErrors: StateFlow<List<SystemActivityEntity>> = repository.observeRecentErrors()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val notifications: StateFlow<List<SystemNotificationEntity>> = repository.observeActiveNotifications()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val unreadNotificationCount: StateFlow<Int> = repository.observeUnreadNotificationCount()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), 0)

    val settings: StateFlow<List<AppSettingEntity>> = repository.observeSettings()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val localAuditTrail: StateFlow<List<AuditTrailEntity>> = repository.observeLocalAuditTrail()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val schemaMigrations: StateFlow<List<SchemaMigrationEntity>> = repository.observeSchemaMigrations()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    // Phase 2 Flows
    val sourceConfigs: StateFlow<List<SourceConfigEntity>> = repository.observeSourceConfigs()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val connectionTestHistory: StateFlow<List<ConnectionTestHistoryEntity>> = repository.observeConnectionTestHistory()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val observationSessions: StateFlow<List<ObservationSessionEntity>> = repository.observeObservationSessions()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val acquisitionTasks: StateFlow<List<AcquisitionTaskHistoryEntity>> = repository.observeAcquisitionTasks()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val sourceDiagnostics: StateFlow<List<SourceDiagnosticEntity>> = repository.observeSourceDiagnostics()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val importJobs: StateFlow<List<ImportJobEntity>> = repository.observeImportJobs()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    // Phase 3 Flows
    val normalizedEvents: StateFlow<List<NormalizedEventEntity>> = repository.observeNormalizedEvents()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val verificationRecords: StateFlow<List<EventVerificationRecordEntity>> = repository.observeVerificationRecords()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val identityMatches: StateFlow<List<EventIdentityMatchEntity>> = repository.observeIdentityMatches()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val duplicateRecords: StateFlow<List<DuplicateDetectionRecordEntity>> = repository.observeDuplicateRecords()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val processingHistory: StateFlow<List<EventProcessingHistoryEntity>> = repository.observeProcessingHistory()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val historicalEvents: StateFlow<List<HistoricalEventRecordEntity>> = repository.observeHistoricalEvents()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val historicalObservations: StateFlow<List<HistoricalObservationEntity>> = repository.observeHistoricalObservations()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val historicalCorrections: StateFlow<List<HistoricalCorrectionRecordEntity>> = repository.observeHistoricalCorrections()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val historicalIntegrityReports: StateFlow<List<HistoricalIntegrityReportEntity>> = repository.observeHistoricalIntegrityReports()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val historicalExportJobs: StateFlow<List<HistoricalExportJobEntity>> = repository.observeHistoricalExportJobs()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    suspend fun getHistoricalObservationsForEvent(eventId: String): List<HistoricalObservationEntity> =
        repository.getHistoricalObservationsForEvent(eventId)

    suspend fun performHistoricalCorrection(
        historicalEventId: String,
        fieldName: String,
        originalValue: String,
        correctedValue: String,
        reason: String
    ): Result<HistoricalCorrectionRecordEntity> {
        val role = currentUserRole.value
        return repository.performHistoricalCorrection(
            historicalEventId = historicalEventId,
            fieldName = fieldName,
            originalValue = originalValue,
            correctedValue = correctedValue,
            reason = reason,
            actorUid = currentUserId,
            actorRole = role
        )
    }

    suspend fun runHistoricalIntegrityCheck(): HistoricalIntegrityReportEntity {
        return repository.runHistoricalIntegrityCheck()
    }

    suspend fun exportHistoricalVaultData(
        format: String,
        filterPlatform: String?,
        filterCategory: String?,
        startDateMs: Long?,
        endDateMs: Long?
    ): HistoricalExportJobEntity {
        return repository.exportHistoricalVaultData(
            format = format,
            filterPlatform = filterPlatform,
            filterCategory = filterCategory,
            startDateMs = startDateMs,
            endDateMs = endDateMs
        )
    }

    // Phase 5 Pattern Intelligence StateFlows & Operations
    val patternDiscoveries: StateFlow<List<PatternDiscoveryEntity>> = repository.observePatternDiscoveries()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val patternObservations: StateFlow<List<PatternObservationEntity>> = repository.observePatternObservations()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val patternEvidence: StateFlow<List<PatternEvidenceEntity>> = repository.observePatternEvidence()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val teamProfiles: StateFlow<List<TeamIntelligenceProfileEntity>> = repository.observeTeamIntelligenceProfiles()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val headToHeadSummaries: StateFlow<List<HeadToHeadSummaryEntity>> = repository.observeHeadToHeadSummaries()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val sequenceDiscoveries: StateFlow<List<SequenceDiscoveryEntity>> = repository.observeSequenceDiscoveries()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val anomalyRecords: StateFlow<List<AnomalyRecordEntity>> = repository.observeAnomalyRecords()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val analysisHistory: StateFlow<List<AnalysisExecutionHistoryEntity>> = repository.observeAnalysisExecutionHistory()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    private val _isAnalysisRunning = MutableStateFlow(false)
    val isAnalysisRunning: StateFlow<Boolean> = _isAnalysisRunning.asStateFlow()

    suspend fun runPatternAnalysis(
        scopeType: String = "FULL_VAULT",
        platformFilter: String? = null,
        categoryFilter: String? = null,
        startDateMs: Long? = null,
        endDateMs: Long? = null
    ): Result<AnalysisExecutionHistoryEntity> {
        _isAnalysisRunning.value = true
        return try {
            repository.runPatternAnalysis(
                scopeType = scopeType,
                platformFilter = platformFilter,
                categoryFilter = categoryFilter,
                startDateMs = startDateMs,
                endDateMs = endDateMs,
                actorUid = currentUserId,
                actorRole = currentUserRole.value.wireValue
            )
        } finally {
            _isAnalysisRunning.value = false
        }
    }

    // ==================== PHASE 6 STATISTICAL INTELLIGENCE ====================
    val statisticalConfigs: StateFlow<List<StatisticalAnalysisConfigEntity>> =
        repository.observeStatisticalConfigs()
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val statisticalExecutions: StateFlow<List<StatisticalAnalysisExecutionEntity>> =
        repository.observeStatisticalExecutions()
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val statisticalSummaries: StateFlow<List<StatisticalResultSummaryEntity>> =
        repository.observeStatisticalSummaries()
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val statisticalDistributions: StateFlow<List<StatisticalDistributionEntity>> =
        repository.observeStatisticalDistributions()
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val bayesianResults: StateFlow<List<BayesianAnalysisResultEntity>> =
        repository.observeBayesianResults()
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val temporalResults: StateFlow<List<TemporalAnalysisResultEntity>> =
        repository.observeTemporalResults()
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val transitionResults: StateFlow<List<TransitionAnalysisResultEntity>> =
        repository.observeTransitionResults()
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val statisticalAnomalies: StateFlow<List<StatisticalAnomalyResultEntity>> =
        repository.observeStatisticalAnomalies()
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val monteCarloSimulations: StateFlow<List<MonteCarloSimulationEntity>> =
        repository.observeMonteCarloSimulations()
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    private val _isStatAnalysisRunning = MutableStateFlow(false)
    val isStatAnalysisRunning: StateFlow<Boolean> = _isStatAnalysisRunning.asStateFlow()

    suspend fun runStatisticalAnalysis(
        platformFilter: String? = null,
        categoryFilter: String? = null,
        startDateMs: Long? = null,
        endDateMs: Long? = null,
        configOverride: StatisticalConfig? = null
    ): Result<StatisticalAnalysisExecutionEntity> {
        _isStatAnalysisRunning.value = true
        return try {
            repository.runStatisticalAnalysis(
                platformFilter = platformFilter,
                categoryFilter = categoryFilter,
                startDateMs = startDateMs,
                endDateMs = endDateMs,
                configOverride = configOverride,
                actorUid = currentUserId,
                actorRole = currentUserRole.value
            )
        } finally {
            _isStatAnalysisRunning.value = false
        }
    }

    suspend fun runMonteCarloSimulation(
        platformFilter: String? = null,
        categoryFilter: String? = null,
        randomSeed: Long = 202606L,
        simulationCount: Int = 1000
    ): Result<MonteCarloSimulationEntity> {
        _isStatAnalysisRunning.value = true
        return try {
            repository.runMonteCarloSimulation(
                platformFilter = platformFilter,
                categoryFilter = categoryFilter,
                randomSeed = randomSeed,
                simulationCount = simulationCount,
                actorUid = currentUserId,
                actorRole = currentUserRole.value
            )
        } finally {
            _isStatAnalysisRunning.value = false
        }
    }

    suspend fun computeCrossStatisticalComparisons(
        platformFilter: String? = null,
        categoryFilter: String? = null
    ): List<CrossPlatformStatComparison> =
        repository.computeCrossStatisticalComparisons(platformFilter, categoryFilter)

    suspend fun computeScoreDistribution(
        platformScope: String,
        categoryId: String
    ): ScoreDistributionAnalysis = repository.computeScoreDistribution(platformScope, categoryId)

    suspend fun getEvidenceForPattern(patternId: String): List<PatternEvidenceEntity> =
        repository.getEvidenceForPattern(patternId)

    suspend fun getObservationsForPattern(patternId: String): List<PatternObservationEntity> =
        repository.getObservationsForPattern(patternId)

    fun schedulePeriodicPatternAnalysis(intervalHours: Long = 6L, scopeType: String = "INCREMENTAL") {
        val workId = repository.schedulePeriodicPatternAnalysis(intervalHours, scopeType)
        _actionBannerMessage.value = "Scheduled $scopeType pattern analysis every ${intervalHours}h (job ${workId.take(8)})."
    }

    fun cancelScheduledPatternAnalysis() {
        repository.cancelScheduledPatternAnalysis()
        _actionBannerMessage.value = "Cancelled periodic pattern analysis schedule."
    }

    val cloudAuditLogsState: StateFlow<UiState<List<FirestoreAuditLog>>> =
        repository.observeCloudAuditLogs(currentUserId)
            .map<List<FirestoreAuditLog>, UiState<List<FirestoreAuditLog>>> { UiState.Success(it) }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                emit(UiState.Error((firestoreError ?: error).message ?: "Failed to load audit logs"))
            }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Loading)

    val adminUsersState: StateFlow<UiState<List<FirestoreUserProfile>>> = currentUserRole
        .flatMapLatest { role ->
            if (!role.canManageRoles()) {
                flowOf(UiState.Error("Backend RBAC enforced: Administrator or Super Administrator role required to list directory."))
            } else {
                repository.observeAllUsersForAdmin(currentUserId)
                    .map<List<FirestoreUserProfile>, UiState<List<FirestoreUserProfile>>> { UiState.Success(it) }
                    .catch { error ->
                        val firestoreError = generateSequence(error) { it.cause }
                            .filterIsInstance<FirebaseFirestoreException>()
                            .firstOrNull()
                        if (firestoreError == null && error is CancellationException) throw error
                        emit(UiState.Error((firestoreError ?: error).message ?: "Backend denied user directory access"))
                    }
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Loading)

    private val coreObservationMetrics = combine(
        platforms,
        repository.observeTodayObservationCount(),
        repository.observeVerifiedObservationCount(),
        repository.observePendingValidationCount(),
        repository.observeErrorCount(),
        repository.observeTotalObservationCount(),
        repository.observeCategoryObservationCount(VirtualCategory.SCHEDULED_VIRTUAL.id),
        repository.observeCategoryObservationCount(VirtualCategory.INSTANT_VIRTUAL.id),
        repository.observeCategoryObservationCount(VirtualCategory.E_FOOTBALL.id)
    ) { values ->
        @Suppress("UNCHECKED_CAST")
        val platformList = values[0] as List<PlatformEntity>
        val verifiedCount = platformList.count { PlatformConnectionStatus.fromRaw(it.connectionStatus).isDataReady() }
        val reachableCount = platformList.count { PlatformConnectionStatus.fromRaw(it.connectionStatus) == PlatformConnectionStatus.HTTP_REACHABLE }
        DashboardMetrics(
            totalPlatforms = platformList.size,
            connectedPlatforms = verifiedCount,
            reachablePlatforms = reachableCount,
            dataVerifiedPlatforms = verifiedCount,
            eventsObservedToday = values[1] as Int,
            verifiedRecords = values[2] as Int,
            pendingValidation = values[3] as Int,
            collectionErrors = values[4] as Int,
            historicalRecordsTotal = values[5] as Int,
            scheduledCount = values[6] as Int,
            instantCount = values[7] as Int,
            efootballCount = values[8] as Int
        )
    }

    private val phase3VerificationMetrics = combine(
        repository.observeNormalizedEventCount(),
        repository.observeNormalizedCountByStatus(EventVerificationStatus.VERIFIED),
        repository.observeNormalizedCountByStatus(EventVerificationStatus.PENDING_VERIFICATION),
        repository.observeNormalizedCountByStatus(EventVerificationStatus.PARTIALLY_VERIFIED),
        repository.observeNormalizedCountByStatus(EventVerificationStatus.REJECTED),
        repository.observeNormalizedCountByStatus(EventVerificationStatus.REQUIRES_REVIEW),
        repository.observeDuplicateRecordCount(),
        repository.observeUncertainMatchCount(),
        repository.observeProcessingRunsCount(),
        repository.observeProcessingSuccessCount()
    ) { values ->
        val totalRuns = values[8]
        val successRuns = values[9]
        val rate = if (totalRuns == 0) 0 else ((successRuns * 100.0) / totalRuns).toInt().coerceIn(0, 100)
        DashboardMetrics(
            totalIdentifiedEvents = values[0],
            verifiedEvents = values[1],
            pendingVerificationEvents = values[2],
            partiallyVerifiedEvents = values[3],
            rejectedEvents = values[4],
            eventsRequiringReview = values[5],
            duplicateEvents = values[6],
            uncertainIdentityMatches = values[7],
            processingRunsTotal = totalRuns,
            processingSuccessRatePct = rate
        )
    }

    private val categoryNormalizedMetrics = combine(
        repository.observeNormalizedCountByCategory(VirtualCategory.SCHEDULED_VIRTUAL.id),
        repository.observeNormalizedCountByCategory(VirtualCategory.INSTANT_VIRTUAL.id),
        repository.observeNormalizedCountByCategory(VirtualCategory.E_FOOTBALL.id)
    ) { sched, inst, ef ->
        Triple(sched, inst, ef)
    }

    private val phase4And5Metrics = combine(
        historicalEvents,
        historicalObservations,
        patternDiscoveries,
        teamProfiles,
        sequenceDiscoveries,
        anomalyRecords,
        analysisHistory
    ) { values ->
        @Suppress("UNCHECKED_CAST")
        val hEvents = values[0] as List<HistoricalEventRecordEntity>
        @Suppress("UNCHECKED_CAST")
        val hObs = values[1] as List<HistoricalObservationEntity>
        @Suppress("UNCHECKED_CAST")
        val patterns = values[2] as List<PatternDiscoveryEntity>
        @Suppress("UNCHECKED_CAST")
        val teams = values[3] as List<TeamIntelligenceProfileEntity>
        @Suppress("UNCHECKED_CAST")
        val seqs = values[4] as List<SequenceDiscoveryEntity>
        @Suppress("UNCHECKED_CAST")
        val anoms = values[5] as List<AnomalyRecordEntity>
        @Suppress("UNCHECKED_CAST")
        val runs = values[6] as List<AnalysisExecutionHistoryEntity>
        DashboardMetrics(
            vaultEventsTotal = hEvents.size,
            vaultObservationsTotal = hObs.size,
            patternsDiscovered = patterns.size,
            teamsAnalysed = teams.size,
            sequencesFound = seqs.size,
            anomaliesIdentified = anoms.size,
            latestAnalysisTimestampMs = runs.firstOrNull { it.executionStatus == "COMPLETED" }?.completedAtMs
        )
    }

    private val coreDashboardMetrics: StateFlow<DashboardMetrics> = combine(
        coreObservationMetrics,
        observationSessions,
        acquisitionTasks,
        importJobs,
        phase3VerificationMetrics,
        categoryNormalizedMetrics
    ) { values ->
        val base = values[0] as DashboardMetrics
        @Suppress("UNCHECKED_CAST")
        val sessions = values[1] as List<ObservationSessionEntity>
        @Suppress("UNCHECKED_CAST")
        val tasks = values[2] as List<AcquisitionTaskHistoryEntity>
        @Suppress("UNCHECKED_CAST")
        val imports = values[3] as List<ImportJobEntity>
        val p3 = values[4] as DashboardMetrics
        @Suppress("UNCHECKED_CAST")
        val cats = values[5] as Triple<Int, Int, Int>
        base.copy(
            activeSessions = sessions.count { it.sessionStatus == ObservationSessionStatus.ACTIVE.name },
            pausedSessions = sessions.count { it.sessionStatus == ObservationSessionStatus.PAUSED.name },
            backgroundTasksTotal = tasks.size,
            importJobsTotal = imports.size,
            scheduledCount = base.scheduledCount + cats.first,
            instantCount = base.instantCount + cats.second,
            efootballCount = base.efootballCount + cats.third,
            totalIdentifiedEvents = p3.totalIdentifiedEvents,
            verifiedEvents = p3.verifiedEvents,
            pendingVerificationEvents = p3.pendingVerificationEvents,
            partiallyVerifiedEvents = p3.partiallyVerifiedEvents,
            rejectedEvents = p3.rejectedEvents,
            duplicateEvents = p3.duplicateEvents,
            eventsRequiringReview = p3.eventsRequiringReview,
            uncertainIdentityMatches = p3.uncertainIdentityMatches,
            processingRunsTotal = p3.processingRunsTotal,
            processingSuccessRatePct = p3.processingSuccessRatePct
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), DashboardMetrics())

    private val phase6StatMetrics = combine(
        statisticalExecutions,
        statisticalAnomalies,
        monteCarloSimulations
    ) { execs, anoms, mcs ->
        Triple(
            execs.size to anoms.size,
            mcs.size,
            execs.firstOrNull { it.executionStatus == "COMPLETED" }?.reliabilityRating ?: "INSUFFICIENT_DATA"
        )
    }

    val dashboardMetrics: StateFlow<DashboardMetrics> = combine(
        coreDashboardMetrics,
        phase4And5Metrics,
        phase6StatMetrics
    ) { core, p45, p6 ->
        core.copy(
            vaultEventsTotal = p45.vaultEventsTotal,
            vaultObservationsTotal = p45.vaultObservationsTotal,
            patternsDiscovered = p45.patternsDiscovered,
            teamsAnalysed = p45.teamsAnalysed,
            sequencesFound = p45.sequencesFound,
            anomaliesIdentified = p45.anomaliesIdentified,
            latestAnalysisTimestampMs = p45.latestAnalysisTimestampMs,
            statRunsTotal = p6.first.first,
            statAnomaliesTotal = p6.first.second,
            monteCarloRunsTotal = p6.second,
            latestStatReliability = p6.third
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), DashboardMetrics())

    // Phase 7 Command Execution & Autonomous Operations StateFlows
    val commandExecutionRecords: StateFlow<List<CommandExecutionRecordEntity>> =
        repository.observeCommandExecutionRecords()
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val jobExecutions: StateFlow<List<JobExecutionEntity>> =
        repository.observeJobExecutions()
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val operationalSchedules: StateFlow<List<OperationalScheduleEntity>> =
        repository.observeOperationalSchedules()
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val jobStateTransitions: StateFlow<List<JobStateTransitionEntity>> =
        repository.observeJobStateTransitions()
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val commandConfirmations: StateFlow<List<CommandConfirmationEntity>> =
        repository.observeCommandConfirmations()
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val operationalNotifications: StateFlow<List<OperationalNotificationEntity>> =
        repository.observeOperationalNotifications()
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val unreadOperationalAlertCount: StateFlow<Int> =
        repository.observeUnreadOperationalNotificationCount()
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), 0)

    val operationsMetrics: StateFlow<OperationsMetricsSnapshot> = combine(
        jobExecutions,
        operationalSchedules,
        commandConfirmations,
        commandExecutionRecords,
        unreadOperationalAlertCount
    ) { jobs, scheds, confs, cmds, unreadAlerts ->
        val completed = jobs.filter { it.currentStatus == JobStatus.COMPLETED.name }
        val failed = jobs.count { it.currentStatus == JobStatus.FAILED.name }
        val durations = completed.mapNotNull { j ->
            val end = j.completedAtMs
            val start = j.startedAtMs ?: j.createdAtMs
            if (end != null && end >= start) end - start else null
        }
        val avgDuration = if (durations.isEmpty()) 0L else durations.average().toLong()
        val finishedTotal = completed.size + failed
        val rate = if (finishedTotal == 0) 0 else ((completed.size * 100.0) / finishedTotal).toInt()
        OperationsMetricsSnapshot(
            activeJobs = jobs.count { JobStatus.fromRaw(it.currentStatus).isActive },
            queuedJobs = jobs.count { it.currentStatus == JobStatus.QUEUED.name },
            runningJobs = jobs.count { it.currentStatus == JobStatus.RUNNING.name },
            completedJobs = completed.size,
            failedJobs = failed,
            cancelledJobs = jobs.count { it.currentStatus == JobStatus.CANCELLED.name },
            enabledSchedules = scheds.count { it.isEnabled },
            totalSchedules = scheds.size,
            pendingConfirmations = confs.count { it.status == "PENDING" },
            unreadOperationalAlerts = unreadAlerts,
            totalCommandsExecuted = cmds.size,
            avgJobDurationMs = avgDuration,
            successRatePct = rate
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), OperationsMetricsSnapshot())

    // Phase 8 Cross-Platform Intelligence StateFlows
    val crossPlatformIdentities: StateFlow<List<CrossPlatformEventIdentityEntity>> =
        repository.observeCrossPlatformIdentities()
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val crossPlatformCandidates: StateFlow<List<CrossPlatformMatchCandidateEntity>> =
        repository.observeCrossPlatformCandidates()
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val approvedIdentityRelationships: StateFlow<List<ApprovedIdentityRelationshipEntity>> =
        repository.observeApprovedIdentityRelationships()
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val crossPlatformExecutions: StateFlow<List<CrossPlatformComparisonExecutionEntity>> =
        repository.observeCrossPlatformExecutions()
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val eventDiscrepancies: StateFlow<List<EventDiscrepancyRecordEntity>> =
        repository.observeEventDiscrepancies()
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val observationSynchronizations: StateFlow<List<ObservationSynchronizationEntity>> =
        repository.observeObservationSynchronizations()
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val platformCoverageAssessments: StateFlow<List<PlatformCoverageAssessmentEntity>> =
        repository.observePlatformCoverageAssessments()
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val crossPlatformReviewDecisions: StateFlow<List<CrossPlatformReviewDecisionEntity>> =
        repository.observeCrossPlatformReviewDecisions()
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val crossPlatformReports: StateFlow<List<CrossPlatformIntelligenceReportEntity>> =
        repository.observeCrossPlatformReports()
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    private val _crossPlatformPatterns = MutableStateFlow<List<CrossPlatformPatternFinding>>(emptyList())
    val crossPlatformPatterns: StateFlow<List<CrossPlatformPatternFinding>> = _crossPlatformPatterns.asStateFlow()

    private val _networkGraphSnapshot = MutableStateFlow(NetworkGraphSnapshot(emptyList(), emptyList(), 0, 0, 0))
    val networkGraphSnapshot: StateFlow<NetworkGraphSnapshot> = _networkGraphSnapshot.asStateFlow()

    private val _isCrossPlatformBusy = MutableStateFlow(false)
    val isCrossPlatformBusy: StateFlow<Boolean> = _isCrossPlatformBusy.asStateFlow()

    private val _crossPlatformStatusMessage = MutableStateFlow<String?>(null)
    val crossPlatformStatusMessage: StateFlow<String?> = _crossPlatformStatusMessage.asStateFlow()

    private data class CrossPlatformCoreFlows(
        val plats: List<PlatformEntity>,
        val hist: List<HistoricalEventRecordEntity>,
        val cands: List<CrossPlatformMatchCandidateEntity>,
        val idents: List<CrossPlatformEventIdentityEntity>
    )

    val crossPlatformMetrics: StateFlow<CrossPlatformOverviewMetrics> = combine(
        combine(platforms, historicalEvents, crossPlatformCandidates, crossPlatformIdentities) { plats, hist, cands, idents ->
            CrossPlatformCoreFlows(plats, hist, cands, idents)
        },
        combine(eventDiscrepancies, observationSynchronizations, crossPlatformReports) { discs, syncs, reps ->
            Triple(discs, syncs, reps)
        }
    ) { core, extras ->
        val (plats, hist, cands, idents) = core
        val (discs, syncs, reps) = extras
        val cfg = plats.count { PlatformConnectionStatus.fromRaw(it.connectionStatus) != PlatformConnectionStatus.NOT_CONFIGURED }
        val ver = plats.count { PlatformConnectionStatus.fromRaw(it.connectionStatus).isDataReady() }
        CrossPlatformOverviewMetrics(
            registeredPlatforms = plats.size,
            configuredPlatforms = cfg,
            dataVerifiedPlatforms = ver,
            totalHistoricalEvents = hist.size,
            totalCandidates = cands.size,
            unresolvedCandidates = cands.count { it.reviewStatus == "PENDING_REVIEW" || it.reviewStatus == "FURTHER_REVIEW_REQUESTED" },
            approvedIdentities = idents.count { it.identityStatus == "ACTIVE_APPROVED" },
            totalDiscrepancies = discs.size,
            scoreConflicts = discs.count { it.discrepancyType in setOf("SCORE_DISCREPANCY", "FINAL_SCORE_DISCREPANCY", "CONFLICTING_OBSERVATION") },
            syncMeasurements = syncs.size,
            reportsGenerated = reps.size
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), CrossPlatformOverviewMetrics())

    init {
        viewModelScope.launch {
            repository.recoverStaleOperationalState()
            Firebase.auth.currentUser?.let { user ->
                repository.bootstrapSession(user)
            }
            refreshSystemHealth()
        }
    }

    fun navigateTo(destination: NavDestination) {
        _selectedDestination.value = destination
        if (destination != NavDestination.PLATFORM_CONNECTIONS) {
            _selectedPlatformId.value = null
        }
    }

    fun openPlatformDetails(platformId: String) {
        _selectedPlatformId.value = platformId
        _selectedDestination.value = NavDestination.PLATFORM_CONNECTIONS
    }

    fun closePlatformDetails() {
        _selectedPlatformId.value = null
    }

    fun hasStoredCredential(alias: String): Boolean = repository.hasStoredCredential(alias)

    fun toggleSidebar() {
        _isSidebarExpanded.value = !_isSidebarExpanded.value
    }

    fun updateCommandInput(value: String) {
        _commandInput.value = value
    }

    fun clearCommandInput() {
        _commandInput.value = ""
    }

    fun showBannerMessage(message: String) {
        _actionBannerMessage.value = message
    }

    fun dismissBanner() {
        _actionBannerMessage.value = null
    }

    fun submitCommand(overrideText: String? = null) {
        if (_isCommandProcessing.value) {
            _actionBannerMessage.value = "A command is currently executing — duplicate submission prevented."
            return
        }
        val text = overrideText ?: _commandInput.value
        if (overrideText != null) _commandInput.value = overrideText
        viewModelScope.launch {
            _isCommandProcessing.value = true
            val result = repository.executeCommandV7(text, currentUserRole.value)
            _isCommandProcessing.value = false
            result.onSuccess { outcome ->
                _lastCommandOutcomeP7.value = outcome
                _lastCommandResult.value = CommandLogEntity(
                    commandId = outcome.executionId,
                    userId = currentUserId,
                    rawCommand = text.trim().ifBlank { "(empty)" },
                    interpretedIntent = outcome.operationType.name,
                    targetPlatform = outcome.riskLevel.label,
                    targetCategory = if (outcome.jobId != null) outcome.jobId else "DIRECT",
                    targetTimeframe = "${outcome.durationMs}ms",
                    executionStatus = when (outcome.executionStatus) {
                        "EXECUTED" -> "EXECUTED"
                        "UNSUPPORTED" -> "UNSUPPORTED_IN_PHASE_1"
                        "CONFIRMATION_REQUIRED" -> "PARTIAL_PHASE_1"
                        else -> "INVALID"
                    },
                    resultSummary = outcome.resultSummary,
                    limitations = outcome.limitations,
                    evidenceRefs = outcome.sourceReferences,
                    executedAtMs = System.currentTimeMillis()
                )
                if (outcome.executionStatus == "CONFIRMATION_REQUIRED") {
                    _actionBannerMessage.value = "Explicit confirmation required before running this operation."
                } else if (outcome.isDuplicateSkipped) {
                    _actionBannerMessage.value = "Duplicate active job prevented."
                }
            }.onFailure { err ->
                _actionBannerMessage.value = err.localizedMessage ?: "Command execution error"
            }
        }
    }

    fun decideConfirmation(confirmationId: String, approved: Boolean, notes: String) {
        viewModelScope.launch {
            repository.decideCommandConfirmation(confirmationId, approved, notes, currentUserRole.value)
                .onSuccess { outcome ->
                    _lastCommandOutcomeP7.value = outcome
                    _actionBannerMessage.value = if (approved) "Confirmed & executed: ${outcome.operationType.label}." else "Confirmation rejected."
                }
                .onFailure { err ->
                    _actionBannerMessage.value = err.localizedMessage ?: "Confirmation action failed."
                }
        }
    }

    fun cancelOperationalJob(jobId: String) {
        viewModelScope.launch {
            repository.cancelOperationalJob(jobId, currentUserRole.value)
                .onSuccess { _actionBannerMessage.value = "Job ${it.jobId}: ${it.currentStatus}" }
                .onFailure { _actionBannerMessage.value = it.localizedMessage ?: "Cannot cancel job." }
        }
    }

    fun retryOperationalJob(jobId: String) {
        viewModelScope.launch {
            repository.retryOperationalJob(jobId, currentUserRole.value)
                .onSuccess { _actionBannerMessage.value = "Retry completed: ${it.executionStatus}" }
                .onFailure { _actionBannerMessage.value = it.localizedMessage ?: "Cannot retry job." }
        }
    }

    suspend fun getTransitionsForJob(jobId: String): List<JobStateTransitionEntity> =
        repository.getTransitionsForJob(jobId)

    fun saveOperationalSchedule(request: ScheduleRequest) {
        viewModelScope.launch {
            repository.saveOperationalSchedule(request, currentUserRole.value)
                .onSuccess { _actionBannerMessage.value = "Schedule saved: ${it.name}" }
                .onFailure { _actionBannerMessage.value = it.localizedMessage ?: "Failed to save schedule." }
        }
    }

    fun setOperationalScheduleEnabled(scheduleId: String, enabled: Boolean) {
        viewModelScope.launch {
            repository.setOperationalScheduleEnabled(scheduleId, enabled, currentUserRole.value)
                .onSuccess { _actionBannerMessage.value = "Schedule ${it.name} ${if (enabled) "enabled" else "paused"}." }
                .onFailure { _actionBannerMessage.value = it.localizedMessage ?: "Failed to update schedule." }
        }
    }

    fun deleteOperationalSchedule(scheduleId: String) {
        viewModelScope.launch {
            repository.deleteOperationalSchedule(scheduleId, currentUserRole.value)
                .onSuccess { _actionBannerMessage.value = "Schedule deleted and cancelled." }
                .onFailure { _actionBannerMessage.value = it.localizedMessage ?: "Failed to delete schedule." }
        }
    }

    fun triggerScheduleNow(scheduleId: String) {
        viewModelScope.launch {
            repository.triggerScheduleNow(scheduleId, currentUserRole.value)
                .onSuccess { _actionBannerMessage.value = "Schedule executed: ${it.executionStatus}" }
                .onFailure { _actionBannerMessage.value = it.localizedMessage ?: "Schedule trigger failed." }
        }
    }

    fun markOperationalNotificationRead(notificationId: String) {
        viewModelScope.launch { repository.markOperationalNotificationRead(notificationId) }
    }

    fun markAllOperationalNotificationsRead() {
        viewModelScope.launch { repository.markAllOperationalNotificationsRead() }
    }

    fun dismissOperationalNotification(notificationId: String) {
        viewModelScope.launch { repository.dismissOperationalNotification(notificationId) }
    }

    // ==================== PHASE 8: CROSS-PLATFORM INTELLIGENCE ====================

    fun refreshCrossPlatformWorkspace(
        platformFilter: String? = null,
        categoryFilter: String? = null,
        classificationFilter: String? = null
    ) {
        viewModelScope.launch {
            repository.refreshCrossPlatformCoverage(currentUserRole.value)
            _crossPlatformPatterns.value = repository.computeCrossPlatformPatterns(platformFilter, categoryFilter)
            _networkGraphSnapshot.value = repository.getCrossPlatformNetworkGraph(platformFilter, categoryFilter, classificationFilter)
        }
    }

    fun runCrossPlatformAnalysis(platformFilter: String? = null, categoryFilter: String? = null) {
        if (_isCrossPlatformBusy.value) return
        viewModelScope.launch {
            _isCrossPlatformBusy.value = true
            _crossPlatformStatusMessage.value = null
            repository.runCrossPlatformAnalysis(platformFilter, categoryFilter, currentUserRole.value)
                .onSuccess { exec ->
                    _crossPlatformStatusMessage.value = "[${exec.executionStatus}] ${exec.summary}"
                    refreshCrossPlatformWorkspace(platformFilter, categoryFilter)
                }
                .onFailure { err ->
                    _crossPlatformStatusMessage.value = "Scan failed: ${err.localizedMessage ?: "Unknown error"}"
                }
            _isCrossPlatformBusy.value = false
        }
    }

    fun submitCrossPlatformReview(
        candidateId: String,
        action: ReviewDecisionAction,
        reason: String,
        onComplete: (Boolean, String) -> Unit = { _, _ -> }
    ) {
        viewModelScope.launch {
            repository.submitCrossPlatformReviewDecision(candidateId, action, reason, currentUserRole.value)
                .onSuccess { dec ->
                    val msg = "Decision recorded: ${dec.previousState} -> ${dec.newState} (audit ${dec.auditRef})"
                    _crossPlatformStatusMessage.value = msg
                    _networkGraphSnapshot.value = repository.getCrossPlatformNetworkGraph()
                    onComplete(true, msg)
                }
                .onFailure { err ->
                    val msg = "Review rejected: ${err.localizedMessage ?: "Unauthorized"}"
                    _crossPlatformStatusMessage.value = msg
                    onComplete(false, msg)
                }
        }
    }

    fun generateCrossPlatformReport(
        format: String,
        platformFilter: String? = null,
        categoryFilter: String? = null
    ) {
        if (_isCrossPlatformBusy.value) return
        viewModelScope.launch {
            _isCrossPlatformBusy.value = true
            repository.generateCrossPlatformReport(format, platformFilter, categoryFilter, currentUserRole.value)
                .onSuccess { r ->
                    _crossPlatformStatusMessage.value = "Generated ${r.format} report ${r.reportId} (${r.recordsIncluded} records, SHA-256 ${r.contentSha256.take(10)})."
                }
                .onFailure { err ->
                    _crossPlatformStatusMessage.value = "Report failed: ${err.localizedMessage ?: "Error"}"
                }
            _isCrossPlatformBusy.value = false
        }
    }

    suspend fun loadEvidenceForCandidate(candidateId: String): List<CrossPlatformMatchEvidenceEntity> =
        repository.getEvidenceForCandidate(candidateId)

    suspend fun loadReviewDecisionsForCandidate(candidateId: String): List<CrossPlatformReviewDecisionEntity> =
        repository.getReviewDecisionsForCandidate(candidateId)

    fun clearCrossPlatformMessage() {
        _crossPlatformStatusMessage.value = null
    }

    // ==================== PHASE 9: ANALYTICS, REPORTING & EXPORTS ====================

    val reportDefinitions: StateFlow<List<ReportDefinitionEntity>> =
        repository.observeReportDefinitions(200)
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val reportTemplates: StateFlow<List<ReportTemplateEntity>> =
        repository.observeReportTemplates()
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val reportExecutions: StateFlow<List<ReportExecutionEntity>> =
        repository.observeReportExecutions(200)
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val reportVersions: StateFlow<List<ReportVersionEntity>> =
        repository.observeReportVersions(200)
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val reportExports: StateFlow<List<ReportExportMetadataEntity>> =
        repository.observeReportExports(200)
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val scheduledReports: StateFlow<List<ScheduledReportConfigEntity>> =
        repository.observeScheduledReports()
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val reportEvidence: StateFlow<List<ReportEvidenceReferenceEntity>> =
        repository.observeReportEvidence(300)
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val reportAuditRecords: StateFlow<List<ReportAuditRecordEntity>> =
        repository.observeReportAuditRecords(250)
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    private val _analyticsDashboard = MutableStateFlow(AnalyticsDashboardSnapshot())
    val analyticsDashboard: StateFlow<AnalyticsDashboardSnapshot> = _analyticsDashboard.asStateFlow()

    private val _previewReportDoc = MutableStateFlow<StructuredReportDocument?>(null)
    val previewReportDoc: StateFlow<StructuredReportDocument?> = _previewReportDoc.asStateFlow()

    private val _isReportingBusy = MutableStateFlow(false)
    val isReportingBusy: StateFlow<Boolean> = _isReportingBusy.asStateFlow()

    private val _reportingStatusMessage = MutableStateFlow<String?>(null)
    val reportingStatusMessage: StateFlow<String?> = _reportingStatusMessage.asStateFlow()

    fun refreshAnalyticsDashboard(
        platformFilter: String? = null,
        categoryFilter: String? = null
    ) {
        viewModelScope.launch {
            _analyticsDashboard.value = repository.loadAnalyticsDashboardSnapshot(platformFilter, categoryFilter)
        }
    }

    fun previewReport(config: ReportConfiguration, onLoaded: () -> Unit = {}) {
        viewModelScope.launch {
            _isReportingBusy.value = true
            repository.previewPhase9Report(config, currentUserRole.value)
                .onSuccess { doc ->
                    _previewReportDoc.value = doc
                    _reportingStatusMessage.value = "Preview ready: ${doc.title} [${doc.status.name}] (fp ${doc.datasetFingerprint.take(10)})"
                    onLoaded()
                }
                .onFailure { err ->
                    _reportingStatusMessage.value = "Preview failed: ${err.localizedMessage ?: "Validation error"}"
                }
            _isReportingBusy.value = false
        }
    }

    fun generatePhase9Report(
        config: ReportConfiguration,
        existingReportId: String? = null,
        exportFormat: ReportOutputFormat? = config.outputFormat
    ) {
        if (_isReportingBusy.value) return
        viewModelScope.launch {
            _isReportingBusy.value = true
            repository.generatePhase9Report(config, currentUserRole.value, existingReportId, exportFormat)
                .onSuccess { (ver, exp) ->
                    _reportingStatusMessage.value = buildString {
                        append("Generated '${ver.title}' v${ver.versionNumber} [${ver.status}]")
                        if (exp != null) append(" · Exported ${exp.format} (${exp.fileSizeBytes} B)")
                    }
                    refreshAnalyticsDashboard(config.platformFilter, config.categoryFilter)
                }
                .onFailure { err ->
                    _reportingStatusMessage.value = "Generation failed: ${err.localizedMessage ?: "Error"}"
                }
            _isReportingBusy.value = false
        }
    }

    fun exportReportVersion(versionId: String, format: ReportOutputFormat) {
        if (_isReportingBusy.value) return
        viewModelScope.launch {
            _isReportingBusy.value = true
            repository.exportPhase9ReportVersion(versionId, format, currentUserRole.value)
                .onSuccess { exp ->
                    _reportingStatusMessage.value = "Exported ${exp.format}: ${exp.fileName} (${exp.fileSizeBytes} B, SHA-256 ${exp.sha256Checksum.take(10)})."
                }
                .onFailure { err ->
                    _reportingStatusMessage.value = "Export failed: ${err.localizedMessage ?: "Error"}"
                }
            _isReportingBusy.value = false
        }
    }

    fun saveReportTemplate(
        name: String,
        description: String,
        config: ReportConfiguration,
        setAsDefault: Boolean = false,
        existingTemplateId: String? = null
    ) {
        viewModelScope.launch {
            repository.saveReportTemplate(name, description, config, setAsDefault, currentUserRole.value, existingTemplateId)
                .onSuccess { tpl -> _reportingStatusMessage.value = "Saved template '${tpl.name}'." }
                .onFailure { err -> _reportingStatusMessage.value = "Template save failed: ${err.localizedMessage}" }
        }
    }

    fun duplicateReportTemplate(templateId: String) {
        viewModelScope.launch {
            repository.duplicateReportTemplate(templateId, currentUserRole.value)
                .onSuccess { tpl -> _reportingStatusMessage.value = "Duplicated template as '${tpl.name}'." }
                .onFailure { err -> _reportingStatusMessage.value = "Duplicate failed: ${err.localizedMessage}" }
        }
    }

    fun deleteReportTemplate(templateId: String) {
        viewModelScope.launch {
            repository.deleteReportTemplate(templateId, currentUserRole.value)
                .onSuccess { _reportingStatusMessage.value = "Template deleted." }
                .onFailure { err -> _reportingStatusMessage.value = "Delete failed: ${err.localizedMessage}" }
        }
    }

    fun setDefaultReportTemplate(templateId: String) {
        viewModelScope.launch {
            repository.setDefaultReportTemplate(templateId, currentUserRole.value)
                .onSuccess { tpl -> _reportingStatusMessage.value = "'${tpl.name}' set as default." }
                .onFailure { err -> _reportingStatusMessage.value = "Default update failed: ${err.localizedMessage}" }
        }
    }

    fun createScheduledReport(
        name: String,
        reportCategory: ReportCategory,
        outputFormat: ReportOutputFormat,
        frequencyLabel: String,
        frequencyMinutes: Int,
        timezoneId: String,
        platformFilter: String?,
        categoryFilter: String?,
        templateId: String? = null
    ) {
        viewModelScope.launch {
            repository.createScheduledReport(
                name, reportCategory, outputFormat, frequencyLabel, frequencyMinutes,
                timezoneId, platformFilter, categoryFilter, templateId, currentUserRole.value
            )
                .onSuccess { s -> _reportingStatusMessage.value = "Scheduled '${s.name}' (${s.frequencyLabel}, ${s.timezoneId})." }
                .onFailure { err -> _reportingStatusMessage.value = "Schedule failed: ${err.localizedMessage}" }
        }
    }

    fun toggleScheduledReport(scheduledReportId: String, enabled: Boolean) {
        viewModelScope.launch {
            repository.toggleScheduledReport(scheduledReportId, enabled, currentUserRole.value)
                .onSuccess { s -> _reportingStatusMessage.value = "${s.name} ${if (s.isEnabled) "enabled" else "paused"}." }
                .onFailure { err -> _reportingStatusMessage.value = "Toggle failed: ${err.localizedMessage}" }
        }
    }

    fun runScheduledReportNow(scheduledReportId: String) {
        if (_isReportingBusy.value) return
        viewModelScope.launch {
            _isReportingBusy.value = true
            repository.runScheduledReportNow(scheduledReportId, currentUserRole.value)
                .onSuccess { (ver, exp) ->
                    _reportingStatusMessage.value = "Scheduled run finished: v${ver.versionNumber} [${ver.status}]${exp?.let { ", export=${it.format}" } ?: ""}."
                }
                .onFailure { err ->
                    _reportingStatusMessage.value = "Scheduled run failed: ${err.localizedMessage}"
                }
            _isReportingBusy.value = false
        }
    }

    fun clearReportingMessage() {
        _reportingStatusMessage.value = null
    }

    // ==================== PHASE 10: MODEL INTELLIGENCE & EVOLUTION ====================

    val modelRegistry: StateFlow<List<ModelRegistryEntity>> =
        repository.observeModelRegistry().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val modelVersions: StateFlow<List<ModelVersionEntity>> =
        repository.observeModelVersions().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val datasetSnapshots: StateFlow<List<DatasetSnapshotEntity>> =
        repository.observeDatasetSnapshots().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val eligibilityAssessments: StateFlow<List<DatasetEligibilityAssessmentEntity>> =
        repository.observeEligibilityAssessments().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val experimentConfigs: StateFlow<List<ExperimentConfigurationEntity>> =
        repository.observeExperimentConfigs().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val trainingExecutions: StateFlow<List<TrainingExecutionEntity>> =
        repository.observeTrainingExecutions().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val modelEvaluations: StateFlow<List<ModelEvaluationResultEntity>> =
        repository.observeModelEvaluations().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val modelCompetitions: StateFlow<List<ModelCompetitionResultEntity>> =
        repository.observeModelCompetitions().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val performanceLedger: StateFlow<List<PerformanceLedgerEntity>> =
        repository.observePerformanceLedger().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val driftAssessments: StateFlow<List<DriftAssessmentEntity>> =
        repository.observeDriftAssessments().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val promotionDecisions: StateFlow<List<PromotionDecisionEntity>> =
        repository.observePromotionDecisions().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val modelLifecycleHistory: StateFlow<List<ModelLifecycleHistoryEntity>> =
        repository.observeModelLifecycleHistory().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    private val _selectedPromotionGates = MutableStateFlow<List<PromotionGateItem>>(emptyList())
    val selectedPromotionGates: StateFlow<List<PromotionGateItem>> = _selectedPromotionGates.asStateFlow()

    private val _isModelBusy = MutableStateFlow(false)
    val isModelBusy: StateFlow<Boolean> = _isModelBusy.asStateFlow()

    private val _modelStatusMessage = MutableStateFlow<String?>(null)
    val modelStatusMessage: StateFlow<String?> = _modelStatusMessage.asStateFlow()

    fun assessModelDataset(categoryScope: String, platformScope: String, splitStrategy: SplitStrategy, minSamples: Int = 30) {
        if (_isModelBusy.value) return
        viewModelScope.launch {
            _isModelBusy.value = true
            repository.assessModelDataset(categoryScope, platformScope, splitStrategy, minSamples, currentUserRole.value)
                .onSuccess { (_, snap) ->
                    _modelStatusMessage.value = "Dataset assessed [${snap.eligibilityStatus}]: eligible=${snap.eligibleRecordCount}, excluded=${snap.excludedCount}, fp=${snap.datasetFingerprint.take(10)}."
                }
                .onFailure { _modelStatusMessage.value = "Assessment failed: ${it.localizedMessage}" }
            _isModelBusy.value = false
        }
    }

    fun runModelExperiment(algorithmId: String, categoryScope: String, platformScope: String, splitStrategy: SplitStrategy) {
        if (_isModelBusy.value) return
        viewModelScope.launch {
            _isModelBusy.value = true
            repository.runModelExperiment(algorithmId, categoryScope, platformScope, splitStrategy, currentUserRole.value)
                .onSuccess { v ->
                    _modelStatusMessage.value = "Trained ${v.versionId} [${v.lifecycleStatus}] · Brier=${v.holdoutBrierScore}, ECE=${v.holdoutEce}."
                }
                .onFailure { _modelStatusMessage.value = "Experiment blocked: ${it.localizedMessage}" }
            _isModelBusy.value = false
        }
    }

    fun compareModelVersions(versionIds: List<String>) {
        viewModelScope.launch {
            repository.compareModelVersions(versionIds, currentUserRole.value)
                .onSuccess { _modelStatusMessage.value = it.conclusionNotes }
                .onFailure { _modelStatusMessage.value = "Competition failed: ${it.localizedMessage}" }
        }
    }

    fun inspectPromotionGates(versionId: String) {
        viewModelScope.launch {
            _selectedPromotionGates.value = repository.evaluateModelPromotionGates(versionId)
        }
    }

    fun moveModelToShadow(versionId: String, rationale: String) {
        viewModelScope.launch {
            repository.moveModelToShadow(versionId, rationale, currentUserRole.value)
                .onSuccess { _modelStatusMessage.value = "${it.versionId} moved to SHADOW." }
                .onFailure { _modelStatusMessage.value = "Shadow transition failed: ${it.localizedMessage}" }
        }
    }

    fun requestModelPromotion(versionId: String, rationale: String) {
        viewModelScope.launch {
            repository.requestModelPromotion(versionId, rationale, currentUserRole.value)
                .onSuccess { _modelStatusMessage.value = "Promotion request: ${it.decisionStatus}." }
                .onFailure { _modelStatusMessage.value = "Request failed: ${it.localizedMessage}" }
        }
    }

    fun approveModelPromotion(versionId: String, rationale: String) {
        viewModelScope.launch {
            repository.approveModelPromotion(versionId, rationale, currentUserRole.value)
                .onSuccess { _modelStatusMessage.value = "${it.versionId} APPROVED." }
                .onFailure { _modelStatusMessage.value = "Approval blocked: ${it.localizedMessage}" }
        }
    }

    fun rejectModelVersion(versionId: String, rationale: String) {
        viewModelScope.launch {
            repository.rejectModelVersion(versionId, rationale, currentUserRole.value)
                .onSuccess { _modelStatusMessage.value = "${it.versionId} REJECTED." }
                .onFailure { _modelStatusMessage.value = "Rejection failed: ${it.localizedMessage}" }
        }
    }

    fun rollbackApprovedModel(modelId: String, targetVersionId: String, rationale: String) {
        viewModelScope.launch {
            repository.rollbackApprovedModel(modelId, targetVersionId, rationale, currentUserRole.value)
                .onSuccess { _modelStatusMessage.value = "Rolled back $modelId to ${it.versionId}." }
                .onFailure { _modelStatusMessage.value = "Rollback failed: ${it.localizedMessage}" }
        }
    }

    fun assessModelDrift(versionId: String, threshold: Double = 0.20) {
        viewModelScope.launch {
            repository.assessModelDrift(versionId, threshold, currentUserRole.value)
                .onSuccess { _modelStatusMessage.value = "Drift [${it.driftSeverity}]: PSI=${it.outcomePsi}, retrain=${it.retrainingRecommended}." }
                .onFailure { _modelStatusMessage.value = "Drift check failed: ${it.localizedMessage}" }
        }
    }

    fun saveExperimentConfig(config: ExperimentConfigurationEntity) {
        viewModelScope.launch {
            repository.saveExperimentConfig(config, currentUserRole.value)
                .onSuccess { _modelStatusMessage.value = "Saved config '${it.name}'." }
                .onFailure { _modelStatusMessage.value = "Config save failed: ${it.localizedMessage}" }
        }
    }

    fun clearModelMessage() {
        _modelStatusMessage.value = null
    }

    fun clearCommandHistory() {
        viewModelScope.launch {
            repository.clearCommandHistory()
                .onSuccess {
                    _lastCommandResult.value = null
                    _actionBannerMessage.value = "Command history cleared."
                }
                .onFailure {
                    _actionBannerMessage.value = "Failed to clear command history: ${it.localizedMessage}"
                }
        }
    }

    fun testPlatformConnection(platformId: String) {
        testPlatformReachability(platformId)
    }

    fun testPlatformReachability(platformId: String) {
        viewModelScope.launch {
            _testingPlatformId.value = platformId
            val result = repository.testPlatformReachability(platformId, currentUserRole.value)
            _testingPlatformId.value = null
            result.onSuccess { updated ->
                val status = PlatformConnectionStatus.fromRaw(updated.connectionStatus)
                _actionBannerMessage.value = when {
                    status == PlatformConnectionStatus.DATA_VERIFIED ->
                        "${updated.name}: DATA VERIFIED."
                    !updated.latestError.isNullOrBlank() -> "${updated.name}: ${status.label} — ${updated.latestError}"
                    else -> "${updated.name}: ${status.label} (data integration unverified)."
                }
            }.onFailure { err ->
                _actionBannerMessage.value = "Reachability probe failed: ${err.localizedMessage}"
            }
        }
    }

    fun testDataIntegration(platformId: String) {
        viewModelScope.launch {
            _testingPlatformId.value = platformId
            val result = repository.testDataIntegration(platformId, currentUserRole.value)
            _testingPlatformId.value = null
            result.onSuccess { updated ->
                val status = PlatformConnectionStatus.fromRaw(updated.connectionStatus)
                _actionBannerMessage.value = when {
                    status == PlatformConnectionStatus.DATA_VERIFIED ->
                        "${updated.name}: DATA_VERIFIED (payload retrieved and schema validated)."
                    !updated.latestError.isNullOrBlank() ->
                        "${updated.name}: ${status.label} — ${updated.latestError}"
                    else -> "${updated.name}: ${status.label}"
                }
            }.onFailure { err ->
                _actionBannerMessage.value = "Data verification failed: ${err.localizedMessage}"
            }
        }
    }

    fun saveSourceConfiguration(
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
        monitoringEnabled: Boolean
    ) {
        viewModelScope.launch {
            repository.saveSourceConfiguration(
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
                actorRole = currentUserRole.value
            ).onSuccess {
                _actionBannerMessage.value = "Saved Phase 2 source configuration for ${it.name}."
            }.onFailure {
                _actionBannerMessage.value = it.localizedMessage ?: "Failed to save source configuration."
            }
        }
    }

    fun togglePlatformEnabled(platformId: String, enabled: Boolean) {
        viewModelScope.launch {
            repository.togglePlatformEnabled(platformId, enabled, currentUserRole.value)
                .onSuccess {
                    _actionBannerMessage.value = "${it.name} ${if (enabled) "enabled" else "disabled"}."
                }
                .onFailure {
                    _actionBannerMessage.value = it.localizedMessage ?: "Failed to toggle platform state."
                }
        }
    }

    fun registerPlatform(
        name: String,
        platformCategory: String,
        integrationMethod: String,
        endpointUrl: String,
        experimentalEndpoint: Boolean
    ) {
        viewModelScope.launch {
            repository.registerNewPlatform(
                name = name,
                platformCategory = platformCategory,
                integrationMethod = integrationMethod,
                endpointUrl = endpointUrl,
                experimentalEndpoint = experimentalEndpoint,
                actorRole = currentUserRole.value
            ).onSuccess {
                _actionBannerMessage.value = "Registered source '${it.name}'."
            }.onFailure {
                _actionBannerMessage.value = it.localizedMessage ?: "Could not register platform."
            }
        }
    }

    fun startObservationSession(platformId: String, categoryId: String, schedulePeriodic: Boolean) {
        viewModelScope.launch {
            repository.startObservationSession(platformId, categoryId, schedulePeriodic, currentUserRole.value)
                .onSuccess {
                    _actionBannerMessage.value = "Started observation session ${it.sessionId} ($platformId)."
                }
                .onFailure {
                    _actionBannerMessage.value = it.localizedMessage ?: "Could not start observation session."
                }
        }
    }

    fun pauseObservationSession(sessionId: String) {
        viewModelScope.launch {
            repository.pauseObservationSession(sessionId, currentUserRole.value)
                .onSuccess { _actionBannerMessage.value = "Paused session $sessionId." }
                .onFailure { _actionBannerMessage.value = it.localizedMessage }
        }
    }

    fun resumeObservationSession(sessionId: String) {
        viewModelScope.launch {
            repository.resumeObservationSession(sessionId, currentUserRole.value)
                .onSuccess { _actionBannerMessage.value = "Resumed session $sessionId." }
                .onFailure { _actionBannerMessage.value = it.localizedMessage }
        }
    }

    fun stopObservationSession(sessionId: String) {
        viewModelScope.launch {
            repository.stopObservationSession(sessionId, currentUserRole.value)
                .onSuccess { _actionBannerMessage.value = "Completed session $sessionId." }
                .onFailure { _actionBannerMessage.value = it.localizedMessage }
        }
    }

    fun enqueueImmediateCheck(platformId: String, sessionId: String? = null) {
        viewModelScope.launch {
            repository.enqueueImmediateCheck(platformId, sessionId, currentUserRole.value)
                .onSuccess { _actionBannerMessage.value = "Enqueued background check ($it)." }
                .onFailure { _actionBannerMessage.value = it.localizedMessage }
        }
    }

    fun cancelBackgroundWork(platformId: String) {
        viewModelScope.launch {
            repository.cancelBackgroundWork(platformId, currentUserRole.value)
                .onSuccess { _actionBannerMessage.value = "Cancelled WorkManager tasks for $platformId." }
                .onFailure { _actionBannerMessage.value = it.localizedMessage }
        }
    }

    fun previewManualImport(
        platformId: String,
        categoryId: String,
        format: String,
        sourceLabel: String,
        rawContent: String
    ) {
        viewModelScope.launch {
            _activeImportPreview.value = repository.previewManualImport(
                platformId, categoryId, format, sourceLabel, rawContent
            )
        }
    }

    fun clearImportPreview() {
        _activeImportPreview.value = null
    }

    fun commitManualImport(
        platformId: String,
        categoryId: String,
        format: String,
        sourceLabel: String,
        rawContent: String
    ) {
        viewModelScope.launch {
            repository.commitManualImport(platformId, categoryId, format, sourceLabel, rawContent, currentUserRole.value)
                .onSuccess { job ->
                    _activeImportPreview.value = null
                    _actionBannerMessage.value = "Import ${job.importId}: validated ${job.validRows}/${job.totalRows} ${job.format} rows (${job.jobStatus})."
                }
                .onFailure { err ->
                    _actionBannerMessage.value = "Import failed: ${err.localizedMessage}"
                }
        }
    }

    fun updateSetting(key: String, value: String, section: String) {
        viewModelScope.launch {
            repository.updateSetting(key, value, section, currentUserRole.value)
                .onSuccess { _actionBannerMessage.value = "Updated setting $key." }
                .onFailure { _actionBannerMessage.value = "Setting update failed: ${it.localizedMessage}" }
        }
    }

    fun markNotificationRead(id: String) {
        viewModelScope.launch { repository.markNotificationRead(id) }
    }

    fun markAllNotificationsRead() {
        viewModelScope.launch { repository.markAllNotificationsRead() }
    }

    fun clearNotification(notification: SystemNotificationEntity) {
        viewModelScope.launch {
            repository.clearNotificationPreservingAudit(notification, currentUserRole.value)
            _actionBannerMessage.value = "Notification cleared (audit record preserved)."
        }
    }

    fun updateUserRole(targetUser: FirestoreUserProfile, newRole: UserRole) {
        viewModelScope.launch {
            repository.updateUserRoleOnBackend(targetUser, newRole, currentUserRole.value)
                .onSuccess {
                    _actionBannerMessage.value = "Backend updated ${targetUser.displayName} to ${newRole.label}."
                }
                .onFailure { err ->
                    _actionBannerMessage.value = "Backend RBAC rejected update: ${err.localizedMessage}"
                }
        }
    }

    fun reviewNormalizedEvent(
        normalizedEventId: String,
        newStatus: EventVerificationStatus,
        notes: String
    ) {
        viewModelScope.launch {
            repository.reviewNormalizedEvent(normalizedEventId, newStatus, notes, currentUserRole.value)
                .onSuccess {
                    _actionBannerMessage.value = "${it.homeTeamRaw} vs ${it.awayTeamRaw} -> ${newStatus.label}."
                }
                .onFailure { err ->
                    _actionBannerMessage.value = err.localizedMessage ?: "Verification review rejected."
                }
        }
    }

    fun reviewIdentityMatch(
        matchId: String,
        confirmed: Boolean,
        notes: String
    ) {
        viewModelScope.launch {
            repository.reviewIdentityMatch(matchId, confirmed, notes, currentUserRole.value)
                .onSuccess {
                    _actionBannerMessage.value = "Identity match $matchId -> ${it.matchStatus}."
                }
                .onFailure { err ->
                    _actionBannerMessage.value = err.localizedMessage ?: "Match review rejected."
                }
        }
    }

    fun refreshSystemHealth() {
        viewModelScope.launch {
            val storage = repository.getStorageDiagnostics()
            val pingResult = repository.verifyBackendConnectivity()
            val now = System.currentTimeMillis()
            val hardwareVault = repository.isHardwareKeystoreBacked()
            _backendHealth.value = pingResult.fold(
                onSuccess = { latency ->
                    BackendHealthSnapshot(
                        firestoreConnected = true,
                        firestoreLatencyMs = latency,
                        lastCheckedMs = now,
                        statusDetail = "Cloud Firestore reachable (${latency}ms) & Room SQLite v${com.example.data.local.OmegaDatabase.CURRENT_SCHEMA_VERSION} active",
                        hardwareKeystoreBacked = hardwareVault,
                        storageDiagnostics = storage
                    )
                },
                onFailure = { err ->
                    BackendHealthSnapshot(
                        firestoreConnected = false,
                        firestoreLatencyMs = null,
                        lastCheckedMs = now,
                        statusDetail = "Cloud server unreachable (offline/degraded; Room v${com.example.data.local.OmegaDatabase.CURRENT_SCHEMA_VERSION} & offline queue active): ${err.localizedMessage ?: "server unreachable"}",
                        hardwareKeystoreBacked = hardwareVault,
                        storageDiagnostics = storage
                    )
                }
            )
        }
    }
}
