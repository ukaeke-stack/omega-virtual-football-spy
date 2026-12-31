package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.HelpOutline
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.AccountCircle
import androidx.compose.material.icons.outlined.AdminPanelSettings
import androidx.compose.material.icons.outlined.Analytics
import androidx.compose.material.icons.outlined.Assessment
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.ChevronLeft
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Dashboard
import androidx.compose.material.icons.outlined.Dns
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.FactCheck
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Hub
import androidx.compose.material.icons.outlined.Menu
import androidx.compose.material.icons.outlined.ModelTraining
import androidx.compose.material.icons.outlined.MonitorHeart
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.Psychology
import androidx.compose.material.icons.outlined.Radar
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.SportsSoccer
import androidx.compose.material.icons.outlined.Terminal
import androidx.compose.material.icons.outlined.TravelExplore
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.PlainTooltip
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TooltipBox
import androidx.compose.material3.TooltipDefaults
import androidx.compose.material3.rememberDrawerState
import androidx.compose.material3.rememberTooltipState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.model.NavDestination
import com.example.data.model.VirtualCategory
import com.example.data.remote.signOut
import com.example.ui.components.OmegaLogo
import com.example.ui.components.StatusBadge
import com.example.ui.state.OmegaViewModel
import com.example.ui.state.UiState
import com.example.ui.theme.OmegaCyan
import com.example.ui.theme.OmegaError
import com.example.ui.theme.OmegaNavyBackground
import com.example.ui.theme.OmegaSuccess
import com.example.ui.theme.OmegaSurface
import com.example.ui.theme.OmegaSurfaceElevated
import com.example.ui.theme.OmegaSurfaceOutline
import com.example.ui.theme.OmegaTextMuted
import com.example.ui.theme.OmegaTextSecondary
import com.example.ui.theme.OmegaWarning
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun OmegaWorkstationRoot(viewModel: OmegaViewModel) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    val selectedDestination by viewModel.selectedDestination.collectAsStateWithLifecycle()
    val selectedPlatformId by viewModel.selectedPlatformId.collectAsStateWithLifecycle()
    val isSidebarExpanded by viewModel.isSidebarExpanded.collectAsStateWithLifecycle()
    val userProfileState by viewModel.userProfileState.collectAsStateWithLifecycle()
    val currentUserRole by viewModel.currentUserRole.collectAsStateWithLifecycle()
    val platforms by viewModel.platforms.collectAsStateWithLifecycle()
    val observations by viewModel.recentObservations.collectAsStateWithLifecycle()
    val metrics by viewModel.dashboardMetrics.collectAsStateWithLifecycle()
    val activities by viewModel.recentActivities.collectAsStateWithLifecycle()
    val recentErrors by viewModel.recentErrors.collectAsStateWithLifecycle()
    val notifications by viewModel.notifications.collectAsStateWithLifecycle()
    val unreadCount by viewModel.unreadNotificationCount.collectAsStateWithLifecycle()
    val commandInput by viewModel.commandInput.collectAsStateWithLifecycle()
    val isCommandProcessing by viewModel.isCommandProcessing.collectAsStateWithLifecycle()
    val lastCommandResult by viewModel.lastCommandResult.collectAsStateWithLifecycle()
    val commandHistory by viewModel.commandHistory.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val localAuditTrail by viewModel.localAuditTrail.collectAsStateWithLifecycle()
    val cloudAuditState by viewModel.cloudAuditLogsState.collectAsStateWithLifecycle()
    val adminUsersState by viewModel.adminUsersState.collectAsStateWithLifecycle()
    val schemaMigrations by viewModel.schemaMigrations.collectAsStateWithLifecycle()
    val backendHealth by viewModel.backendHealth.collectAsStateWithLifecycle()
    val testingPlatformId by viewModel.testingPlatformId.collectAsStateWithLifecycle()
    val bannerMessage by viewModel.actionBannerMessage.collectAsStateWithLifecycle()
    val sourceConfigs by viewModel.sourceConfigs.collectAsStateWithLifecycle()
    val connectionTestHistory by viewModel.connectionTestHistory.collectAsStateWithLifecycle()
    val observationSessions by viewModel.observationSessions.collectAsStateWithLifecycle()
    val acquisitionTasks by viewModel.acquisitionTasks.collectAsStateWithLifecycle()
    val sourceDiagnostics by viewModel.sourceDiagnostics.collectAsStateWithLifecycle()
    val importJobs by viewModel.importJobs.collectAsStateWithLifecycle()
    val activeImportPreview by viewModel.activeImportPreview.collectAsStateWithLifecycle()
    val normalizedEvents by viewModel.normalizedEvents.collectAsStateWithLifecycle()
    val verificationRecords by viewModel.verificationRecords.collectAsStateWithLifecycle()
    val identityMatches by viewModel.identityMatches.collectAsStateWithLifecycle()
    val duplicateRecords by viewModel.duplicateRecords.collectAsStateWithLifecycle()
    val processingHistory by viewModel.processingHistory.collectAsStateWithLifecycle()
    val lastOutcomeP7 by viewModel.lastCommandOutcomeP7.collectAsStateWithLifecycle()
    val commandExecRecords by viewModel.commandExecutionRecords.collectAsStateWithLifecycle()
    val jobExecutions by viewModel.jobExecutions.collectAsStateWithLifecycle()
    val operationalSchedules by viewModel.operationalSchedules.collectAsStateWithLifecycle()
    val jobTransitions by viewModel.jobStateTransitions.collectAsStateWithLifecycle()
    val commandConfirmations by viewModel.commandConfirmations.collectAsStateWithLifecycle()
    val operationalNotifications by viewModel.operationalNotifications.collectAsStateWithLifecycle()
    val operationsMetrics by viewModel.operationsMetrics.collectAsStateWithLifecycle()
    val crossPlatformIdentities by viewModel.crossPlatformIdentities.collectAsStateWithLifecycle()
    val crossPlatformCandidates by viewModel.crossPlatformCandidates.collectAsStateWithLifecycle()
    val eventDiscrepancies by viewModel.eventDiscrepancies.collectAsStateWithLifecycle()
    val observationSynchronizations by viewModel.observationSynchronizations.collectAsStateWithLifecycle()
    val platformCoverageAssessments by viewModel.platformCoverageAssessments.collectAsStateWithLifecycle()
    val crossPlatformReviewDecisions by viewModel.crossPlatformReviewDecisions.collectAsStateWithLifecycle()
    val crossPlatformPatterns by viewModel.crossPlatformPatterns.collectAsStateWithLifecycle()
    val crossPlatformReports by viewModel.crossPlatformReports.collectAsStateWithLifecycle()
    val networkGraphSnapshot by viewModel.networkGraphSnapshot.collectAsStateWithLifecycle()
    val crossPlatformMetrics by viewModel.crossPlatformMetrics.collectAsStateWithLifecycle()
    val isCrossPlatformBusy by viewModel.isCrossPlatformBusy.collectAsStateWithLifecycle()
    val crossPlatformStatusMessage by viewModel.crossPlatformStatusMessage.collectAsStateWithLifecycle()

    val userProfile = (userProfileState as? UiState.Success)?.data

    val drawerState = rememberDrawerState(initialValue = DrawerValue.Closed)

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(OmegaNavyBackground)
    ) {
        val isWideScreen = maxWidth >= 840.dp

        // Back handling closes open mobile drawer first, then platform detail, then returns to Overview
        BackHandler(
            enabled = (!isWideScreen && drawerState.isOpen) ||
                selectedPlatformId != null ||
                selectedDestination != NavDestination.OVERVIEW
        ) {
            when {
                !isWideScreen && drawerState.isOpen -> scope.launch { drawerState.close() }
                selectedPlatformId != null -> viewModel.closePlatformDetails()
                else -> viewModel.navigateTo(NavDestination.OVERVIEW)
            }
        }

        val mainContent: @Composable () -> Unit = {
            Scaffold(
                containerColor = OmegaNavyBackground,
                contentWindowInsets = WindowInsets.safeDrawing,
                topBar = {
                    OmegaTopHeader(
                        isWideScreen = isWideScreen,
                        isSidebarExpanded = isSidebarExpanded,
                        unreadNotificationCount = unreadCount,
                        backendConnected = backendHealth.firestoreConnected,
                        userDisplayName = userProfile?.displayName ?: "Operator",
                        userEmail = userProfile?.email ?: "",
                        userRoleLabel = currentUserRole.label,
                        onToggleSidebar = {
                            if (isWideScreen) {
                                viewModel.toggleSidebar()
                            } else {
                                scope.launch {
                                    if (drawerState.isOpen) drawerState.close() else drawerState.open()
                                }
                            }
                        },
                        onOpenNotifications = { viewModel.navigateTo(NavDestination.NOTIFICATIONS) },
                        onSignOut = {
                            signOut(credentialManager, scope)
                        }
                    )
                }
            ) { innerPadding ->
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                ) {
                    if (bannerMessage != null) {
                        Surface(
                            color = OmegaSurfaceElevated,
                            border = BorderStroke(1.dp, OmegaCyan.copy(alpha = 0.5f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 6.dp),
                            shape = MaterialTheme.shapes.small
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = bannerMessage!!,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = OmegaCyan,
                                    modifier = Modifier.weight(1f)
                                )
                                IconButton(onClick = { viewModel.dismissBanner() }) {
                                    Icon(
                                        Icons.Outlined.Close,
                                        contentDescription = "Dismiss notification banner",
                                        tint = OmegaTextSecondary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }
                    }

                    Box(modifier = Modifier.weight(1f)) {
                        when (selectedDestination) {
                            NavDestination.OVERVIEW -> OverviewDashboardScreen(
                                metrics = metrics,
                                platforms = platforms,
                                recentActivities = activities,
                                recentObservations = observations,
                                backendHealth = backendHealth,
                                testingPlatformId = testingPlatformId,
                                isWideLayout = isWideScreen,
                                onOpenPlatformDetails = { viewModel.openPlatformDetails(it) },
                                onTestPlatform = { viewModel.testPlatformReachability(it) },
                                onNavigate = { viewModel.navigateTo(it) },
                                onRefreshHealth = { viewModel.refreshSystemHealth() },
                                normalizedEvents = normalizedEvents
                            )

                            NavDestination.COMMAND_CENTRE -> CommandCentreScreen(
                                commandInput = commandInput,
                                isProcessing = isCommandProcessing,
                                lastResult = lastCommandResult,
                                history = commandHistory,
                                onInputChange = { viewModel.updateCommandInput(it) },
                                onSend = { viewModel.submitCommand() },
                                onClearInput = { viewModel.clearCommandInput() },
                                onClearHistory = { viewModel.clearCommandHistory() },
                                onSelectExample = { viewModel.updateCommandInput(it) },
                                currentUserRole = currentUserRole,
                                lastOutcomeP7 = lastOutcomeP7,
                                executionRecords = commandExecRecords,
                                pendingConfirmations = commandConfirmations.filter { it.status == "PENDING" },
                                activeJobsCount = operationsMetrics.activeJobs,
                                onRerunCommand = { cmd -> viewModel.submitCommand(cmd) },
                                onCancelJob = { id -> viewModel.cancelOperationalJob(id) },
                                onRetryJob = { id -> viewModel.retryOperationalJob(id) },
                                onDecideConfirmation = { id, ok, notes -> viewModel.decideConfirmation(id, ok, notes) },
                                onOpenOperationsMonitor = { viewModel.navigateTo(NavDestination.OPERATIONS_MONITOR) }
                            )

                            NavDestination.OPERATIONS_MONITOR -> OperationsDashboardScreen(
                                metrics = operationsMetrics,
                                platforms = platforms,
                                sessions = observationSessions,
                                jobs = jobExecutions,
                                schedules = operationalSchedules,
                                recentCommands = commandExecRecords,
                                transitions = jobTransitions,
                                notifications = operationalNotifications,
                                currentUserRole = currentUserRole,
                                onCancelJob = { id -> viewModel.cancelOperationalJob(id) },
                                onRetryJob = { id -> viewModel.retryOperationalJob(id) },
                                onFetchJobTransitions = { id -> viewModel.getTransitionsForJob(id) },
                                onSaveSchedule = { req -> viewModel.saveOperationalSchedule(req) },
                                onToggleSchedule = { id, en -> viewModel.setOperationalScheduleEnabled(id, en) },
                                onTriggerScheduleNow = { id -> viewModel.triggerScheduleNow(id) },
                                onDeleteSchedule = { id -> viewModel.deleteOperationalSchedule(id) },
                                onMarkNotificationRead = { id -> viewModel.markOperationalNotificationRead(id) },
                                onMarkAllNotificationsRead = { viewModel.markAllOperationalNotificationsRead() },
                                onDismissNotification = { id -> viewModel.dismissOperationalNotification(id) }
                            )

                            NavDestination.LIVE_OBSERVATION -> LiveObservationScreen(
                                platforms = platforms,
                                activities = activities,
                                onRefreshStatus = { viewModel.refreshSystemHealth() },
                                sessions = observationSessions,
                                acquisitionTasks = acquisitionTasks,
                                currentUserRole = currentUserRole,
                                onStartSession = { p, c, per -> viewModel.startObservationSession(p, c, per) },
                                onPauseSession = { viewModel.pauseObservationSession(it) },
                                onResumeSession = { viewModel.resumeObservationSession(it) },
                                onStopSession = { viewModel.stopObservationSession(it) },
                                onRunImmediateCheck = { p, s -> viewModel.enqueueImmediateCheck(p, s) }
                            )

                            NavDestination.PLATFORM_CONNECTIONS -> PlatformConnectionsScreen(
                                platforms = platforms,
                                selectedPlatformId = selectedPlatformId,
                                testingPlatformId = testingPlatformId,
                                currentUserRole = currentUserRole,
                                onSelectPlatform = { viewModel.openPlatformDetails(it) },
                                onBackToList = { viewModel.closePlatformDetails() },
                                onTestConnection = { viewModel.testPlatformReachability(it) },
                                onSaveConfig = { platformId, endpointUrl, monitoringEnabled, integrationType ->
                                    val existing = sourceConfigs.firstOrNull { it.platformId == platformId }
                                    viewModel.saveSourceConfiguration(
                                        platformId = platformId,
                                        platformCategory = existing?.platformCategory ?: "SPORTSBOOK_VIRTUAL_HUB",
                                        integrationMethod = integrationType,
                                        websiteUrl = existing?.websiteUrl ?: "",
                                        apiEndpointUrl = endpointUrl,
                                        authScheme = existing?.authScheme ?: "NONE",
                                        authHeaderName = existing?.authHeaderName ?: "Authorization",
                                        newSecret = null,
                                        clearStoredSecret = false,
                                        rateLimitRpm = existing?.rateLimitRpm ?: 15,
                                        connectTimeoutSec = existing?.connectTimeoutSec ?: 10,
                                        retryLimit = existing?.retryLimit ?: 1,
                                        checkIntervalMinutes = existing?.checkIntervalMinutes ?: 30,
                                        experimentalEndpoint = existing?.experimentalEndpoint ?: false,
                                        allowWebObservation = existing?.allowWebObservation ?: false,
                                        monitoringEnabled = monitoringEnabled
                                    )
                                },
                                onRegisterPlatform = { name, method, url ->
                                    viewModel.registerPlatform(name, "SPORTSBOOK_VIRTUAL_HUB", method, url, false)
                                },
                                sourceConfigs = sourceConfigs,
                                testHistory = connectionTestHistory,
                                diagnostics = sourceDiagnostics,
                                importJobs = importJobs,
                                activeImportPreview = activeImportPreview,
                                hasStoredCredential = { viewModel.hasStoredCredential(it) },
                                onTestDataIntegration = { viewModel.testDataIntegration(it) },
                                onToggleEnabled = { id, en -> viewModel.togglePlatformEnabled(id, en) },
                                onSaveFullSourceConfig = { id, cat, method, webUrl, apiUrl, scheme, header, secret, clearSec, rpm, timeout, retry, interval, exp, allowWeb, mon ->
                                    viewModel.saveSourceConfiguration(
                                        id, cat, method, webUrl, apiUrl, scheme, header,
                                        secret, clearSec, rpm, timeout, retry, interval, exp, allowWeb, mon
                                    )
                                },
                                onRegisterExtendedPlatform = { name, cat, method, url, exp ->
                                    viewModel.registerPlatform(name, cat, method, url, exp)
                                },
                                onEnqueueImmediateCheck = { viewModel.enqueueImmediateCheck(it) },
                                onCancelBackgroundWork = { viewModel.cancelBackgroundWork(it) },
                                onPreviewImport = { id, cat, fmt, lbl, raw -> viewModel.previewManualImport(id, cat, fmt, lbl, raw) },
                                onCommitImport = { id, cat, fmt, lbl, raw -> viewModel.commitManualImport(id, cat, fmt, lbl, raw) },
                                onClearImportPreview = { viewModel.clearImportPreview() }
                            )

                            NavDestination.VIRTUAL_SCHEDULED -> VirtualCategoryScreen(
                                category = VirtualCategory.SCHEDULED_VIRTUAL,
                                platforms = platforms,
                                observations = observations,
                                normalizedEvents = normalizedEvents
                            )

                            NavDestination.VIRTUAL_INSTANT -> VirtualCategoryScreen(
                                category = VirtualCategory.INSTANT_VIRTUAL,
                                platforms = platforms,
                                observations = observations,
                                normalizedEvents = normalizedEvents
                            )

                            NavDestination.VIRTUAL_EFOOTBALL -> VirtualCategoryScreen(
                                category = VirtualCategory.E_FOOTBALL,
                                platforms = platforms,
                                observations = observations,
                                normalizedEvents = normalizedEvents
                            )

                            NavDestination.EVENT_EXPLORER -> EventExplorerScreen(
                                platforms = platforms,
                                observations = observations,
                                normalizedEvents = normalizedEvents,
                                onActionFeedback = { msg -> viewModel.showBannerMessage(msg) }
                            )

                            NavDestination.EVENT_VERIFICATION -> EventVerificationScreen(
                                normalizedEvents = normalizedEvents,
                                verificationRecords = verificationRecords,
                                identityMatches = identityMatches,
                                duplicateRecords = duplicateRecords,
                                processingHistory = processingHistory,
                                currentUserRole = currentUserRole,
                                onReviewEvent = { id, status, notes -> viewModel.reviewNormalizedEvent(id, status, notes) },
                                onReviewIdentityMatch = { id, confirmed, notes -> viewModel.reviewIdentityMatch(id, confirmed, notes) }
                            )

                            NavDestination.HISTORICAL_VAULT -> {
                                val histEvents by viewModel.historicalEvents.collectAsStateWithLifecycle()
                                val histObs by viewModel.historicalObservations.collectAsStateWithLifecycle()
                                val histCorr by viewModel.historicalCorrections.collectAsStateWithLifecycle()
                                val histRep by viewModel.historicalIntegrityReports.collectAsStateWithLifecycle()
                                val histExp by viewModel.historicalExportJobs.collectAsStateWithLifecycle()

                                HistoricalVaultScreen(
                                    historicalEvents = histEvents,
                                    historicalObservations = histObs,
                                    historicalCorrections = histCorr,
                                    historicalIntegrityReports = histRep,
                                    historicalExportJobs = histExp,
                                    currentUserRole = currentUserRole,
                                    onFetchObservations = { eventId -> viewModel.getHistoricalObservationsForEvent(eventId) },
                                    onPerformCorrection = { eventId, field, orig, corr, rsn -> viewModel.performHistoricalCorrection(eventId, field, orig, corr, rsn) },
                                    onRunIntegrityCheck = { viewModel.runHistoricalIntegrityCheck() },
                                    onExportData = { fmt, plat, cat, start, end -> viewModel.exportHistoricalVaultData(fmt, plat, cat, start, end) },
                                    onShowBanner = { msg -> viewModel.showBannerMessage(msg) }
                                )
                            }

                            NavDestination.PATTERN_INTELLIGENCE -> {
                                val patterns by viewModel.patternDiscoveries.collectAsStateWithLifecycle()
                                val teamProfiles by viewModel.teamProfiles.collectAsStateWithLifecycle()
                                val h2hSummaries by viewModel.headToHeadSummaries.collectAsStateWithLifecycle()
                                val sequences by viewModel.sequenceDiscoveries.collectAsStateWithLifecycle()
                                val anomalies by viewModel.anomalyRecords.collectAsStateWithLifecycle()
                                val execHistory by viewModel.analysisHistory.collectAsStateWithLifecycle()
                                val isRunning by viewModel.isAnalysisRunning.collectAsStateWithLifecycle()

                                PatternIntelligenceScreen(
                                    patterns = patterns,
                                    teamProfiles = teamProfiles,
                                    h2hSummaries = h2hSummaries,
                                    sequences = sequences,
                                    anomalies = anomalies,
                                    executionHistory = execHistory,
                                    isAnalysisRunning = isRunning,
                                    onRunAnalysis = { scope, plat, cat ->
                                        viewModel.runPatternAnalysis(scopeType = scope, platformFilter = plat, categoryFilter = cat)
                                    },
                                    onComputeScoreDistribution = { plat, cat ->
                                        viewModel.computeScoreDistribution(plat, cat)
                                    },
                                    onFetchPatternEvidence = { id -> viewModel.getEvidenceForPattern(id) },
                                    onFetchPatternObservations = { id -> viewModel.getObservationsForPattern(id) },
                                    onSchedulePeriodic = { hrs, scope -> viewModel.schedulePeriodicPatternAnalysis(hrs, scope) },
                                    onCancelSchedule = { viewModel.cancelScheduledPatternAnalysis() },
                                    onShowBanner = { msg -> viewModel.showBannerMessage(msg) }
                                )
                            }

                            NavDestination.ANALYTICS -> {
                                val statConfigs by viewModel.statisticalConfigs.collectAsStateWithLifecycle()
                                val statExecs by viewModel.statisticalExecutions.collectAsStateWithLifecycle()
                                val statSummaries by viewModel.statisticalSummaries.collectAsStateWithLifecycle()
                                val statDists by viewModel.statisticalDistributions.collectAsStateWithLifecycle()
                                val statBayes by viewModel.bayesianResults.collectAsStateWithLifecycle()
                                val statTemp by viewModel.temporalResults.collectAsStateWithLifecycle()
                                val statTrans by viewModel.transitionResults.collectAsStateWithLifecycle()
                                val statAnoms by viewModel.statisticalAnomalies.collectAsStateWithLifecycle()
                                val mcRuns by viewModel.monteCarloSimulations.collectAsStateWithLifecycle()
                                val isStatRunning by viewModel.isStatAnalysisRunning.collectAsStateWithLifecycle()
                                StatisticalIntelligenceScreen(
                                    configs = statConfigs,
                                    executions = statExecs,
                                    summaries = statSummaries,
                                    distributions = statDists,
                                    bayesianResults = statBayes,
                                    temporalResults = statTemp,
                                    transitionResults = statTrans,
                                    anomalies = statAnoms,
                                    monteCarloRuns = mcRuns,
                                    isRunning = isStatRunning,
                                    currentUserRole = currentUserRole,
                                    onRunAnalysis = { plat, cat, startMs, endMs, cfg ->
                                        viewModel.runStatisticalAnalysis(plat, cat, startMs, endMs, cfg)
                                    },
                                    onRunMonteCarlo = { plat, cat, seed, trials ->
                                        viewModel.runMonteCarloSimulation(plat, cat, seed, trials)
                                    },
                                    onComputeCrossComparisons = { plat, cat ->
                                        viewModel.computeCrossStatisticalComparisons(plat, cat)
                                    },
                                    onShowBanner = { msg -> viewModel.showBannerMessage(msg) }
                                )
                            }

                            NavDestination.OBSERVATION_CALENDAR -> ObservationCalendarScreen(
                                activities = activities,
                                observations = observations
                            )

                            NavDestination.CROSS_PLATFORM_INTELLIGENCE -> {
                                val histEvents by viewModel.historicalEvents.collectAsStateWithLifecycle()
                                CrossPlatformIntelligenceScreen(
                                    metrics = crossPlatformMetrics,
                                    platforms = platforms,
                                    historicalEvents = histEvents,
                                    identities = crossPlatformIdentities,
                                    candidates = crossPlatformCandidates,
                                    discrepancies = eventDiscrepancies,
                                    syncMeasurements = observationSynchronizations,
                                    coverageAssessments = platformCoverageAssessments,
                                    reviewDecisions = crossPlatformReviewDecisions,
                                    patterns = crossPlatformPatterns,
                                    reports = crossPlatformReports,
                                    networkGraph = networkGraphSnapshot,
                                    currentUserRole = currentUserRole,
                                    isBusy = isCrossPlatformBusy,
                                    statusMessage = crossPlatformStatusMessage,
                                    initialTab = 0,
                                    onRefreshWorkspace = { p, c, cls -> viewModel.refreshCrossPlatformWorkspace(p, c, cls) },
                                    onRunScan = { p, c -> viewModel.runCrossPlatformAnalysis(p, c) },
                                    onSubmitReview = { id, act, reason -> viewModel.submitCrossPlatformReview(id, act, reason) },
                                    onGenerateReport = { fmt, p, c -> viewModel.generateCrossPlatformReport(fmt, p, c) },
                                    onLoadEvidence = { id -> viewModel.loadEvidenceForCandidate(id) },
                                    onDismissStatus = { viewModel.clearCrossPlatformMessage() }
                                )
                            }

                            NavDestination.REPORTS -> {
                                val rptSnap by viewModel.analyticsDashboard.collectAsStateWithLifecycle()
                                val rptDefs by viewModel.reportDefinitions.collectAsStateWithLifecycle()
                                val rptTemplates by viewModel.reportTemplates.collectAsStateWithLifecycle()
                                val rptExecs by viewModel.reportExecutions.collectAsStateWithLifecycle()
                                val rptVersions by viewModel.reportVersions.collectAsStateWithLifecycle()
                                val rptExports by viewModel.reportExports.collectAsStateWithLifecycle()
                                val rptSchedules by viewModel.scheduledReports.collectAsStateWithLifecycle()
                                val rptEvidence by viewModel.reportEvidence.collectAsStateWithLifecycle()
                                val rptAudit by viewModel.reportAuditRecords.collectAsStateWithLifecycle()
                                val rptPreview by viewModel.previewReportDoc.collectAsStateWithLifecycle()
                                val rptBusy by viewModel.isReportingBusy.collectAsStateWithLifecycle()
                                val rptMsg by viewModel.reportingStatusMessage.collectAsStateWithLifecycle()
                                AnalyticsReportingScreen(
                                    snapshot = rptSnap,
                                    platforms = platforms,
                                    definitions = rptDefs,
                                    templates = rptTemplates,
                                    executions = rptExecs,
                                    versions = rptVersions,
                                    exports = rptExports,
                                    scheduledReports = rptSchedules,
                                    evidence = rptEvidence,
                                    auditRecords = rptAudit,
                                    previewDoc = rptPreview,
                                    currentUserRole = currentUserRole,
                                    isBusy = rptBusy,
                                    statusMessage = rptMsg,
                                    onRefreshDashboard = { viewModel.refreshAnalyticsDashboard() },
                                    onPreviewReport = { cfg, cb -> viewModel.previewReport(cfg, cb) },
                                    onGenerateReport = { cfg, id, fmt -> viewModel.generatePhase9Report(cfg, id, fmt) },
                                    onExportVersion = { vid, fmt -> viewModel.exportReportVersion(vid, fmt) },
                                    onSaveTemplate = { name, desc, cfg -> viewModel.saveReportTemplate(name, desc, cfg) },
                                    onDuplicateTemplate = { id -> viewModel.duplicateReportTemplate(id) },
                                    onSetDefaultTemplate = { id -> viewModel.setDefaultReportTemplate(id) },
                                    onDeleteTemplate = { id -> viewModel.deleteReportTemplate(id) },
                                    onCreateSchedule = { n, cat, fmt, fl, fm, tz ->
                                        viewModel.createScheduledReport(n, cat, fmt, fl, fm, tz, null, null)
                                    },
                                    onToggleSchedule = { id, en -> viewModel.toggleScheduledReport(id, en) },
                                    onRunScheduleNow = { id -> viewModel.runScheduledReportNow(id) },
                                    onDismissStatus = { viewModel.clearReportingMessage() }
                                )
                            }

                            NavDestination.MODEL_INTELLIGENCE -> {
                                val mdlRegistry by viewModel.modelRegistry.collectAsStateWithLifecycle()
                                val mdlVersions by viewModel.modelVersions.collectAsStateWithLifecycle()
                                val mdlSnapshots by viewModel.datasetSnapshots.collectAsStateWithLifecycle()
                                val mdlAssessments by viewModel.eligibilityAssessments.collectAsStateWithLifecycle()
                                val mdlConfigs by viewModel.experimentConfigs.collectAsStateWithLifecycle()
                                val mdlExecutions by viewModel.trainingExecutions.collectAsStateWithLifecycle()
                                val mdlEvaluations by viewModel.modelEvaluations.collectAsStateWithLifecycle()
                                val mdlCompetitions by viewModel.modelCompetitions.collectAsStateWithLifecycle()
                                val mdlLedger by viewModel.performanceLedger.collectAsStateWithLifecycle()
                                val mdlDrifts by viewModel.driftAssessments.collectAsStateWithLifecycle()
                                val mdlDecisions by viewModel.promotionDecisions.collectAsStateWithLifecycle()
                                val mdlHistory by viewModel.modelLifecycleHistory.collectAsStateWithLifecycle()
                                val mdlGates by viewModel.selectedPromotionGates.collectAsStateWithLifecycle()
                                val mdlBusy by viewModel.isModelBusy.collectAsStateWithLifecycle()
                                val mdlMsg by viewModel.modelStatusMessage.collectAsStateWithLifecycle()
                                ModelIntelligenceScreen(
                                    platforms = platforms,
                                    registry = mdlRegistry,
                                    versions = mdlVersions,
                                    snapshots = mdlSnapshots,
                                    assessments = mdlAssessments,
                                    configs = mdlConfigs,
                                    executions = mdlExecutions,
                                    evaluations = mdlEvaluations,
                                    competitions = mdlCompetitions,
                                    ledger = mdlLedger,
                                    drifts = mdlDrifts,
                                    decisions = mdlDecisions,
                                    lifecycleHistory = mdlHistory,
                                    selectedGates = mdlGates,
                                    currentUserRole = currentUserRole,
                                    isBusy = mdlBusy,
                                    statusMessage = mdlMsg,
                                    onAssessDataset = { c, p, s -> viewModel.assessModelDataset(c, p, s) },
                                    onRunExperiment = { a, c, p, s -> viewModel.runModelExperiment(a, c, p, s) },
                                    onCompareVersions = { ids -> viewModel.compareModelVersions(ids) },
                                    onInspectGates = { id -> viewModel.inspectPromotionGates(id) },
                                    onShadow = { id, r -> viewModel.moveModelToShadow(id, r) },
                                    onRequestPromotion = { id, r -> viewModel.requestModelPromotion(id, r) },
                                    onApprove = { id, r -> viewModel.approveModelPromotion(id, r) },
                                    onReject = { id, r -> viewModel.rejectModelVersion(id, r) },
                                    onRollback = { m, v, r -> viewModel.rollbackApprovedModel(m, v, r) },
                                    onAssessDrift = { id -> viewModel.assessModelDrift(id) },
                                    onSaveConfig = { cfg -> viewModel.saveExperimentConfig(cfg) },
                                    onDismissStatus = { viewModel.clearModelMessage() }
                                )
                            }

                            NavDestination.NOTIFICATIONS -> NotificationsScreen(
                                notifications = notifications,
                                onMarkRead = { viewModel.markNotificationRead(it) },
                                onMarkAllRead = { viewModel.markAllNotificationsRead() },
                                onClearNotification = { viewModel.clearNotification(it) }
                            )

                            NavDestination.SYSTEM_HEALTH -> SystemHealthScreen(
                                backendHealth = backendHealth,
                                migrations = schemaMigrations,
                                platforms = platforms,
                                recentErrors = recentErrors,
                                onRefresh = { viewModel.refreshSystemHealth() },
                                sessions = observationSessions,
                                tasks = acquisitionTasks,
                                diagnostics = sourceDiagnostics
                            )

                            NavDestination.SETTINGS -> SettingsScreen(
                                settings = settings,
                                userProfile = userProfile,
                                userRole = currentUserRole,
                                backendHealth = backendHealth,
                                onSaveSetting = { k, v, s -> viewModel.updateSetting(k, v, s) },
                                onSignOut = { signOut(credentialManager, scope) }
                            )

                            NavDestination.ADMINISTRATION -> AdministrationScreen(
                                currentUserRole = currentUserRole,
                                adminUsersState = adminUsersState,
                                localAuditTrail = localAuditTrail,
                                cloudAuditState = cloudAuditState,
                                metrics = metrics,
                                onUpdateUserRole = { target, role -> viewModel.updateUserRole(target, role) }
                            )

                            NavDestination.HELP_DOCS -> HelpDocsScreen()
                        }
                    }
                }
            }
        }

        val verificationReviewCount = metrics.pendingVerificationEvents + metrics.eventsRequiringReview

        if (isWideScreen) {
            Row(modifier = Modifier.fillMaxSize()) {
                OmegaSidebarPanel(
                    expanded = isSidebarExpanded,
                    selectedDestination = selectedDestination,
                    unreadNotificationCount = unreadCount,
                    pendingVerificationCount = verificationReviewCount,
                    onSelectDestination = { viewModel.navigateTo(it) },
                    modifier = Modifier
                        .windowInsetsPadding(WindowInsets.safeDrawing)
                        .fillMaxHeight()
                )
                Box(modifier = Modifier.weight(1f)) {
                    mainContent()
                }
            }
        } else {
            ModalNavigationDrawer(
                drawerState = drawerState,
                drawerContent = {
                    ModalDrawerSheet(
                        drawerContainerColor = OmegaSurface,
                        drawerContentColor = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.width(292.dp)
                    ) {
                        OmegaSidebarPanel(
                            expanded = true,
                            selectedDestination = selectedDestination,
                            unreadNotificationCount = unreadCount,
                            pendingVerificationCount = verificationReviewCount,
                            onSelectDestination = { dest ->
                                viewModel.navigateTo(dest)
                                scope.launch { drawerState.close() }
                            },
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                },
                content = mainContent
            )
        }
    }
}

@Composable
private fun OmegaTopHeader(
    isWideScreen: Boolean,
    isSidebarExpanded: Boolean,
    unreadNotificationCount: Int,
    backendConnected: Boolean,
    userDisplayName: String,
    userEmail: String,
    userRoleLabel: String,
    onToggleSidebar: () -> Unit,
    onOpenNotifications: () -> Unit,
    onSignOut: () -> Unit
) {
    var nowMs by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(1000L)
            nowMs = System.currentTimeMillis()
        }
    }
    val clockText = remember(nowMs) {
        SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault()).format(Date(nowMs))
    }

    var profileMenuExpanded by remember { mutableStateOf(false) }

    Surface(
        color = OmegaSurface,
        border = BorderStroke(1.dp, OmegaSurfaceOutline),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .windowInsetsPadding(
                    WindowInsets.safeDrawing.only(
                        if (isWideScreen) WindowInsetsSides.Top + WindowInsetsSides.End
                        else WindowInsetsSides.Top + WindowInsetsSides.Horizontal
                    )
                )
                .padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = onToggleSidebar,
                modifier = Modifier.testTag("sidebar_toggle_button")
            ) {
                Icon(
                    imageVector = if (isWideScreen && isSidebarExpanded) Icons.Outlined.ChevronLeft else Icons.Outlined.Menu,
                    contentDescription = "Toggle navigation sidebar",
                    tint = OmegaCyan
                )
            }

            OmegaLogo(size = 28.dp)
            Spacer(modifier = Modifier.width(8.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = if (isWideScreen) "OMEGA VIRTUAL FOOTBALL SPY" else "OMEGA VFS",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = clockText,
                    style = MaterialTheme.typography.labelSmall,
                    color = OmegaTextMuted,
                    maxLines = 1
                )
            }

            if (isWideScreen) {
                StatusBadge(
                    text = if (backendConnected) "PHASE 12 · FINAL RELEASE" else "OFFLINE / DEGRADED",
                    color = if (backendConnected) OmegaSuccess else OmegaWarning
                )
                Spacer(modifier = Modifier.width(8.dp))
            }

            IconButton(
                onClick = onOpenNotifications,
                modifier = Modifier.testTag("header_notifications_button")
            ) {
                BadgedBox(
                    badge = {
                        if (unreadNotificationCount > 0) {
                            Badge(containerColor = OmegaCyan, contentColor = OmegaNavyBackground) {
                                Text("$unreadNotificationCount")
                            }
                        }
                    }
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Notifications,
                        contentDescription = "Notifications",
                        tint = MaterialTheme.colorScheme.onSurface
                    )
                }
            }

            Box {
                IconButton(
                    onClick = { profileMenuExpanded = true },
                    modifier = Modifier.testTag("header_profile_button")
                ) {
                    Icon(
                        imageVector = Icons.Outlined.AccountCircle,
                        contentDescription = "Operator profile",
                        tint = OmegaCyan
                    )
                }
                DropdownMenu(
                    expanded = profileMenuExpanded,
                    onDismissRequest = { profileMenuExpanded = false }
                ) {
                    DropdownMenuItem(
                        text = {
                            Column {
                                Text(userDisplayName, style = MaterialTheme.typography.titleSmall)
                                Text(userEmail, style = MaterialTheme.typography.bodySmall, color = OmegaTextSecondary)
                                Text("Role: $userRoleLabel", style = MaterialTheme.typography.labelSmall, color = OmegaCyan)
                            }
                        },
                        enabled = false,
                        onClick = {}
                    )
                    HorizontalDivider()
                    DropdownMenuItem(
                        text = { Text("Sign Out", color = OmegaError) },
                        onClick = {
                            profileMenuExpanded = false
                            onSignOut()
                        }
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun OmegaSidebarPanel(
    expanded: Boolean,
    selectedDestination: NavDestination,
    unreadNotificationCount: Int,
    pendingVerificationCount: Int,
    onSelectDestination: (NavDestination) -> Unit,
    modifier: Modifier = Modifier
) {
    var virtualGroupExpanded by remember { mutableStateOf(true) }

    val primaryItems = remember {
        listOf(
            NavDestination.OVERVIEW,
            NavDestination.COMMAND_CENTRE,
            NavDestination.OPERATIONS_MONITOR,
            NavDestination.LIVE_OBSERVATION,
            NavDestination.PLATFORM_CONNECTIONS
        )
    }
    val virtualItems = remember {
        listOf(
            NavDestination.VIRTUAL_SCHEDULED,
            NavDestination.VIRTUAL_INSTANT,
            NavDestination.VIRTUAL_EFOOTBALL
        )
    }
    val secondaryItems = remember {
        listOf(
            NavDestination.EVENT_EXPLORER,
            NavDestination.EVENT_VERIFICATION,
            NavDestination.HISTORICAL_VAULT,
            NavDestination.PATTERN_INTELLIGENCE,
            NavDestination.ANALYTICS,
            NavDestination.CROSS_PLATFORM_INTELLIGENCE,
            NavDestination.OBSERVATION_CALENDAR,
            NavDestination.REPORTS,
            NavDestination.MODEL_INTELLIGENCE,
            NavDestination.NOTIFICATIONS,
            NavDestination.SYSTEM_HEALTH,
            NavDestination.SETTINGS,
            NavDestination.ADMINISTRATION,
            NavDestination.HELP_DOCS
        )
    }

    Surface(
        color = OmegaSurface,
        border = BorderStroke(1.dp, OmegaSurfaceOutline),
        modifier = modifier
            .animateContentSize()
            .width(if (expanded) 268.dp else 76.dp)
            .testTag("omega_sidebar")
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Top OMEGA Logo & Identity in Sidebar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = if (expanded) Arrangement.Start else Arrangement.Center
            ) {
                OmegaLogo(size = 32.dp)
                if (expanded) {
                    Spacer(modifier = Modifier.width(10.dp))
                    Column {
                        Text(
                            text = "OMEGA",
                            style = MaterialTheme.typography.titleMedium,
                            color = OmegaCyan,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "VIRTUAL FOOTBALL SPY",
                            style = MaterialTheme.typography.labelSmall,
                            color = OmegaTextSecondary
                        )
                    }
                }
            }
            HorizontalDivider(color = OmegaSurfaceOutline)

            // Independently scrollable navigation list
            LazyColumn(
                modifier = Modifier
                    .weight(1f)
                    .testTag("sidebar_nav_list"),
                contentPadding = PaddingValues(vertical = 8.dp, horizontal = 8.dp),
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                items(primaryItems, key = { it.route }) { dest ->
                    SidebarNavRow(
                        destination = dest,
                        expanded = expanded,
                        selected = selectedDestination == dest,
                        badgeCount = 0,
                        onClick = { onSelectDestination(dest) }
                    )
                }

                // Virtual Football collapsible category group
                item {
                    if (expanded) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .clickable { virtualGroupExpanded = !virtualGroupExpanded }
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.SportsSoccer,
                                    contentDescription = "Virtual Football",
                                    tint = OmegaTextSecondary,
                                    modifier = Modifier.size(20.dp)
                                )
                                Text(
                                    text = "Virtual Football",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                            Icon(
                                imageVector = if (virtualGroupExpanded) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore,
                                contentDescription = "Expand Virtual Football",
                                tint = OmegaTextMuted,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                    if (!expanded || virtualGroupExpanded) {
                        virtualItems.forEach { dest ->
                            SidebarNavRow(
                                destination = dest,
                                expanded = expanded,
                                selected = selectedDestination == dest,
                                badgeCount = 0,
                                indented = expanded,
                                onClick = { onSelectDestination(dest) }
                            )
                        }
                    }
                }

                items(secondaryItems, key = { it.route }) { dest ->
                    SidebarNavRow(
                        destination = dest,
                        expanded = expanded,
                        selected = selectedDestination == dest,
                        badgeCount = when (dest) {
                            NavDestination.NOTIFICATIONS -> unreadNotificationCount
                            NavDestination.EVENT_VERIFICATION -> pendingVerificationCount
                            else -> 0
                        },
                        onClick = { onSelectDestination(dest) }
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SidebarNavRow(
    destination: NavDestination,
    expanded: Boolean,
    selected: Boolean,
    badgeCount: Int,
    indented: Boolean = false,
    onClick: () -> Unit
) {
    val icon = destinationIcon(destination)
    val rowContent: @Composable () -> Unit = {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(if (selected) OmegaCyan.copy(alpha = 0.14f) else Color.Transparent)
                .then(
                    if (selected) Modifier.border(1.dp, OmegaCyan.copy(alpha = 0.45f), RoundedCornerShape(8.dp))
                    else Modifier
                )
                .clickable(onClick = onClick)
                .padding(
                    start = if (indented) 26.dp else 12.dp,
                    end = 10.dp
                )
                .testTag("nav_${destination.route}"),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = if (expanded) Arrangement.Start else Arrangement.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = destination.title,
                tint = if (selected) OmegaCyan else OmegaTextSecondary,
                modifier = Modifier.size(20.dp)
            )
            if (expanded) {
                Spacer(modifier = Modifier.width(10.dp))
                Text(
                    text = destination.title,
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (selected) OmegaCyan else MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                if (badgeCount > 0) {
                    Surface(
                        color = OmegaCyan,
                        contentColor = OmegaNavyBackground,
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Text(
                            text = "$badgeCount",
                            style = MaterialTheme.typography.labelSmall,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                } else if (destination.phaseBadge != null) {
                    Text(
                        text = destination.phaseBadge,
                        style = MaterialTheme.typography.labelSmall,
                        color = OmegaTextMuted
                    )
                }
            }
        }
    }

    if (!expanded) {
        TooltipBox(
            positionProvider = TooltipDefaults.rememberTooltipPositionProvider(),
            tooltip = {
                PlainTooltip { Text(destination.title) }
            },
            state = rememberTooltipState()
        ) {
            rowContent()
        }
    } else {
        rowContent()
    }
}

private fun destinationIcon(destination: NavDestination): ImageVector = when (destination) {
    NavDestination.OVERVIEW -> Icons.Outlined.Dashboard
    NavDestination.COMMAND_CENTRE -> Icons.Outlined.Terminal
    NavDestination.OPERATIONS_MONITOR -> Icons.Outlined.MonitorHeart
    NavDestination.LIVE_OBSERVATION -> Icons.Outlined.Radar
    NavDestination.PLATFORM_CONNECTIONS -> Icons.Outlined.Dns
    NavDestination.VIRTUAL_SCHEDULED,
    NavDestination.VIRTUAL_INSTANT,
    NavDestination.VIRTUAL_EFOOTBALL -> Icons.AutoMirrored.Outlined.KeyboardArrowRight
    NavDestination.EVENT_EXPLORER -> Icons.Outlined.TravelExplore
    NavDestination.EVENT_VERIFICATION -> Icons.Outlined.FactCheck
    NavDestination.HISTORICAL_VAULT -> Icons.Outlined.History
    NavDestination.PATTERN_INTELLIGENCE -> Icons.Outlined.Psychology
    NavDestination.ANALYTICS -> Icons.Outlined.Analytics
    NavDestination.CROSS_PLATFORM_INTELLIGENCE -> Icons.Outlined.Hub
    NavDestination.OBSERVATION_CALENDAR -> Icons.Outlined.CalendarMonth
    NavDestination.REPORTS -> Icons.Outlined.Assessment
    NavDestination.MODEL_INTELLIGENCE -> Icons.Outlined.ModelTraining
    NavDestination.NOTIFICATIONS -> Icons.Outlined.Notifications
    NavDestination.SYSTEM_HEALTH -> Icons.Outlined.MonitorHeart
    NavDestination.SETTINGS -> Icons.Outlined.Settings
    NavDestination.ADMINISTRATION -> Icons.Outlined.AdminPanelSettings
    NavDestination.HELP_DOCS -> Icons.AutoMirrored.Outlined.HelpOutline
}
