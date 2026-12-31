package com.example

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.unit.dp
import com.example.data.local.AppSettingEntity
import com.example.data.local.AuditTrailEntity
import com.example.data.local.ConnectionTestHistoryEntity
import com.example.data.local.DuplicateDetectionRecordEntity
import com.example.data.local.EventIdentityMatchEntity
import com.example.data.local.EventProcessingHistoryEntity
import com.example.data.local.NormalizedEventEntity
import com.example.data.local.ObservationSessionEntity
import com.example.data.local.PlatformEntity
import com.example.data.local.AnalysisExecutionHistoryEntity
import com.example.data.local.AnomalyRecordEntity
import com.example.data.local.BayesianAnalysisResultEntity
import com.example.data.local.HeadToHeadSummaryEntity
import com.example.data.local.MonteCarloSimulationEntity
import com.example.data.local.StatisticalAnalysisConfigEntity
import com.example.data.local.StatisticalAnalysisExecutionEntity
import com.example.data.local.StatisticalAnomalyResultEntity
import com.example.data.local.StatisticalDistributionEntity
import com.example.data.local.StatisticalResultSummaryEntity
import com.example.data.local.TemporalAnalysisResultEntity
import com.example.data.local.TransitionAnalysisResultEntity
import com.example.data.local.HistoricalCorrectionRecordEntity
import com.example.data.local.HistoricalEventRecordEntity
import com.example.data.local.HistoricalExportJobEntity
import com.example.data.local.HistoricalIntegrityReportEntity
import com.example.data.local.HistoricalObservationEntity
import com.example.data.local.PatternDiscoveryEntity
import com.example.data.local.PatternEvidenceEntity
import com.example.data.local.PatternObservationEntity
import com.example.data.local.SchemaMigrationEntity
import com.example.data.local.SequenceDiscoveryEntity
import com.example.data.local.SourceConfigEntity
import com.example.data.local.TeamIntelligenceProfileEntity
import com.example.data.model.DuplicateType
import com.example.data.model.EventVerificationStatus
import com.example.data.model.IdentityMatchStatus
import com.example.data.model.IntegrationMethod
import com.example.data.model.ObservationSessionStatus
import com.example.data.model.PlatformConnectionStatus
import com.example.data.model.StandardEventStatus
import com.example.data.model.UserRole
import com.example.data.model.VirtualCategory
import com.example.data.phase5.ScoreDistributionAnalysis
import com.example.data.remote.FirestoreUserProfile
import com.example.data.repository.StorageDiagnostics
import com.example.ui.screens.AdministrationScreen
import com.example.ui.screens.CommandCentreScreen
import com.example.ui.screens.EventVerificationScreen
import com.example.ui.screens.HistoricalVaultScreen
import com.example.ui.screens.LiveObservationScreen
import com.example.ui.screens.OverviewDashboardScreen
import com.example.ui.screens.PatternIntelligenceScreen
import com.example.ui.screens.PlatformConnectionsScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.StatisticalIntelligenceScreen
import com.example.ui.screens.SystemHealthScreen
import com.example.ui.state.BackendHealthSnapshot
import com.example.ui.state.DashboardMetrics
import com.example.ui.state.UiState
import com.example.ui.theme.OmegaSpyTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class OmegaUiRobolectricTest {

    @get:Rule
    val composeRule = createComposeRule()

    private fun samplePlatforms(): List<PlatformEntity> = listOf(
        PlatformEntity("sportybet", "SportyBet", PlatformConnectionStatus.NOT_CONFIGURED.name, IntegrationMethod.MANUAL_IMPORT.id, dataAvailability = "PHASE_2_AWAITING_SOURCE_CONFIG"),
        PlatformEntity("betking", "BetKing", PlatformConnectionStatus.HTTP_REACHABLE.name, IntegrationMethod.AUTHORIZED_API.id, endpointUrl = "https://api.example.com/betking", dataAvailability = "HTTP_REACHABLE_DATA_UNVERIFIED"),
        PlatformEntity("bet9ja", "Bet9ja", PlatformConnectionStatus.NOT_CONFIGURED.name, IntegrationMethod.MANUAL_IMPORT.id, dataAvailability = "PHASE_2_AWAITING_SOURCE_CONFIG"),
        PlatformEntity("msport", "MSport", PlatformConnectionStatus.NOT_CONFIGURED.name, IntegrationMethod.MANUAL_IMPORT.id, dataAvailability = "PHASE_2_AWAITING_SOURCE_CONFIG")
    )

    @Test
    fun `command centre displays required placeholder and action controls`() {
        composeRule.setContent {
            OmegaSpyTheme {
                CommandCentreScreen(
                    commandInput = "",
                    isProcessing = false,
                    lastResult = null,
                    history = emptyList(),
                    onInputChange = {},
                    onSend = {},
                    onClearInput = {},
                    onClearHistory = {},
                    onSelectExample = {}
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Enter an instruction for OMEGA...").assertIsDisplayed()
        composeRule.onNodeWithTag("command_send_button").assertIsDisplayed()
        composeRule.onNodeWithTag("command_clear_button").assertIsDisplayed()
    }

    @Test
    fun `overview dashboard displays Phase 2 metrics and Test Reachability for all four platforms`() {
        composeRule.setContent {
            OmegaSpyTheme {
                OverviewDashboardScreen(
                    metrics = DashboardMetrics(totalPlatforms = 4, reachablePlatforms = 1),
                    platforms = samplePlatforms(),
                    recentActivities = emptyList(),
                    recentObservations = emptyList(),
                    backendHealth = BackendHealthSnapshot(firestoreConnected = true, firestoreLatencyMs = 42L),
                    testingPlatformId = null,
                    isWideLayout = true,
                    onOpenPlatformDetails = {},
                    onTestPlatform = {},
                    onNavigate = {},
                    onRefreshHealth = {}
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("System Intelligence Overview").assertIsDisplayed()
        val list = composeRule.onNodeWithTag("overview_lazy_column")
        list.performScrollToNode(hasTestTag("test_connection_sportybet"))
        composeRule.onNodeWithTag("test_connection_sportybet").assertIsDisplayed()
        list.performScrollToNode(hasTestTag("test_connection_betking"))
        composeRule.onNodeWithTag("test_connection_betking").assertIsDisplayed()
        list.performScrollToNode(hasTestTag("test_connection_bet9ja"))
        composeRule.onNodeWithTag("test_connection_bet9ja").assertIsDisplayed()
        list.performScrollToNode(hasTestTag("test_connection_msport"))
        composeRule.onNodeWithTag("test_connection_msport").assertIsDisplayed()
    }

    @Test
    fun `platform connections screen distinguishes reachability from data integration on mobile width`() {
        composeRule.setContent {
            OmegaSpyTheme {
                Box(modifier = Modifier.width(390.dp)) {
                    PlatformConnectionsScreen(
                        platforms = samplePlatforms(),
                        selectedPlatformId = null,
                        testingPlatformId = null,
                        currentUserRole = UserRole.SUPER_ADMINISTRATOR,
                        onSelectPlatform = {},
                        onBackToList = {},
                        onTestConnection = {},
                        onSaveConfig = { _, _, _, _ -> },
                        onRegisterPlatform = { _, _, _ -> }
                    )
                }
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Platform Connections Registry").assertIsDisplayed()
        composeRule.onNodeWithTag("add_platform_button").assertIsDisplayed()
        composeRule.onNodeWithTag("platform_connections_lazy_column")
            .performScrollToNode(hasText("Data Integration: HTTP_REACHABLE_DATA_UNVERIFIED"))
        composeRule.onNodeWithText("Data Integration: HTTP_REACHABLE_DATA_UNVERIFIED").assertIsDisplayed()
    }

    @Test
    fun `platform detail screen renders 5 stage connection checkpoints and credential vault section`() {
        composeRule.setContent {
            OmegaSpyTheme {
                PlatformConnectionsScreen(
                    platforms = samplePlatforms(),
                    selectedPlatformId = "betking",
                    testingPlatformId = null,
                    currentUserRole = UserRole.ADMINISTRATOR,
                    sourceConfigs = listOf(
                        SourceConfigEntity(
                            platformId = "betking",
                            integrationMethod = IntegrationMethod.AUTHORIZED_API.id,
                            apiEndpointUrl = "https://api.example.com/betking"
                        )
                    ),
                    testHistory = listOf(
                        ConnectionTestHistoryEntity(
                            testId = "t1",
                            platformId = "betking",
                            testedMethod = IntegrationMethod.AUTHORIZED_API.id,
                            resultingStatus = PlatformConnectionStatus.HTTP_REACHABLE.name,
                            websiteReachable = true,
                            endpointReachable = true,
                            authSucceeded = false,
                            relevantDataRetrieved = false,
                            validationPassed = false,
                            httpCode = 200,
                            latencyMs = 45L,
                            contentHash = null,
                            extractedSampleCount = 0,
                            summaryMessage = "HTTP 200 reachable, data not verified",
                            failureReason = null,
                            testedAtMs = 1000L
                        )
                    ),
                    onSelectPlatform = {},
                    onBackToList = {},
                    onTestConnection = {},
                    onSaveConfig = { _, _, _, _ -> },
                    onRegisterPlatform = { _, _, _ -> }
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("BetKing").assertIsDisplayed()
        composeRule.onNodeWithText("5-Stage Verification Checkpoints").assertIsDisplayed()
        composeRule.onNodeWithText("Website Reachable: Yes").assertIsDisplayed()
        composeRule.onNodeWithText("Schema Validated: No").assertIsDisplayed()
    }

    @Test
    fun `observation management screen renders start pause stop controls and status filters`() {
        composeRule.setContent {
            OmegaSpyTheme {
                LiveObservationScreen(
                    platforms = samplePlatforms(),
                    activities = emptyList(),
                    onRefreshStatus = {},
                    sessions = listOf(
                        ObservationSessionEntity(
                            sessionId = "sess-ui-1",
                            platformId = "betking",
                            categoryId = VirtualCategory.SCHEDULED_VIRTUAL.id,
                            observationMethod = IntegrationMethod.AUTHORIZED_API.id,
                            startedAtMs = System.currentTimeMillis() - 5000L,
                            sessionStatus = ObservationSessionStatus.ACTIVE.name,
                            lastActivity = "Checking feed",
                            checksExecuted = 2,
                            verifiedRetrievals = 1
                        )
                    ),
                    currentUserRole = UserRole.ANALYST
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Observation Management").assertIsDisplayed()
        composeRule.onNodeWithTag("start_observation_button").assertIsDisplayed()
        composeRule.onNodeWithTag("observation_management_list").performScrollToNode(hasText("PAUSE"))
        composeRule.onNodeWithText("PAUSE").assertIsDisplayed()
        composeRule.onNodeWithText("STOP").assertIsDisplayed()
    }

    @Test
    fun `settings screen switches tabs cleanly and displays security and diagnostics sections`() {
        val settings = listOf(
            AppSettingEntity("general.timezone", "UTC", "GENERAL", 1000L),
            AppSettingEntity("observation.default_platform", "sportybet", "OBSERVATION", 1000L)
        )
        composeRule.setContent {
            OmegaSpyTheme {
                SettingsScreen(
                    settings = settings,
                    userProfile = FirestoreUserProfile(
                        userId = "uid-1",
                        email = "operator@example.com",
                        displayName = "Test Operator",
                        role = UserRole.ANALYST.wireValue
                    ),
                    userRole = UserRole.ANALYST,
                    backendHealth = BackendHealthSnapshot(
                        firestoreConnected = false,
                        statusDetail = "Cloud server unreachable (offline/degraded; Room & offline queue active)",
                        storageDiagnostics = StorageDiagnostics(4096L, 8192L, "/data/omega_vfs_intelligence.db")
                    ),
                    onSaveSetting = { _, _, _ -> },
                    onSignOut = {}
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("System & Operator Settings").assertIsDisplayed()
        composeRule.onNodeWithText("SECURITY").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Security & Session Profile").assertIsDisplayed()
        composeRule.onNodeWithText("Sign Out Session").assertIsDisplayed()
    }

    @Test
    fun `administration screen displays backend RBAC state and immutable local audit log`() {
        composeRule.setContent {
            OmegaSpyTheme {
                AdministrationScreen(
                    currentUserRole = UserRole.READ_ONLY,
                    adminUsersState = UiState.Error("Backend RBAC enforced: Administrator or Super Administrator role required to list directory."),
                    localAuditTrail = listOf(
                        AuditTrailEntity(
                            auditId = "a1",
                            actorUid = "uid-1",
                            actorRole = UserRole.READ_ONLY.wireValue,
                            action = "SESSION_BOOTSTRAP",
                            targetType = "USER_PROFILE",
                            targetId = "uid-1",
                            outcome = "SUCCESS",
                            details = "Initialized profile",
                            createdAtMs = 1000L
                        )
                    ),
                    cloudAuditState = UiState.Success(emptyList()),
                    metrics = DashboardMetrics(totalPlatforms = 4),
                    onUpdateUserRole = { _, _ -> }
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Administration Console").assertIsDisplayed()
        composeRule.onNodeWithText("Backend RBAC enforced: Administrator or Super Administrator role required to list directory.").assertIsDisplayed()
        composeRule.onNodeWithText("Immutable Audit Logs (1 local)").assertIsDisplayed()
    }

    @Test
    fun `system health screen displays Room v3 and data verified counts`() {
        composeRule.setContent {
            OmegaSpyTheme {
                SystemHealthScreen(
                    backendHealth = BackendHealthSnapshot(
                        firestoreConnected = false,
                        statusDetail = "Cloud server unreachable",
                        storageDiagnostics = StorageDiagnostics(16384L, 32768L, "/db/omega.db")
                    ),
                    migrations = listOf(
                        SchemaMigrationEntity(2, "Add append-only audit_trail", 1000L, "omega-v2-audit-registry"),
                        SchemaMigrationEntity(3, "Phase 2 acquisition tables", 2000L, "omega-v3-phase2-acquisition")
                    ),
                    platforms = samplePlatforms(),
                    recentErrors = emptyList(),
                    onRefresh = {}
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("System Health & Diagnostics").assertIsDisplayed()
        composeRule.onNodeWithText("0/4 data-verified (1 HTTP reachable)").assertIsDisplayed()
    }

    private fun createInMemoryTestDb(context: android.content.Context): com.example.data.local.OmegaDatabase {
        return androidx.room.Room.inMemoryDatabaseBuilder(
            context,
            com.example.data.local.OmegaDatabase::class.java
        )
            .allowMainThreadQueries()
            .addCallback(object : androidx.room.RoomDatabase.Callback() {
                override fun onCreate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
                    super.onCreate(db)
                    com.example.data.local.OmegaDatabase.seedDayZero(db)
                }
            })
            .build()
    }

    @Test
    @Config(sdk = [36], qualifiers = "w1024dp-h800dp")
    fun `navigation shell renders wide collapsible sidebar and narrow mobile drawer`() {
        val context = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>()
        val app = com.google.firebase.FirebaseApp.getApps(context).firstOrNull()
            ?: com.google.firebase.FirebaseApp.initializeApp(context)!!
        val auth = com.google.firebase.auth.FirebaseAuth.getInstance(app).apply { signOut() }
        val firestore = com.google.firebase.firestore.FirebaseFirestore.getInstance(
            app,
            context.getString(R.string.firestore_database_id)
        )
        val localDb = createInMemoryTestDb(context)
        try {
            val repository = com.example.data.repository.OmegaRepository(
                localDb = localDb,
                firestore = firestore,
                auth = auth
            )
            val vm = com.example.ui.state.OmegaViewModel(repository = repository, currentUserId = "test-uid-ui")

            composeRule.setContent {
                OmegaSpyTheme {
                    com.example.ui.screens.OmegaWorkstationRoot(viewModel = vm)
                }
            }
            composeRule.waitForIdle()
            composeRule.onNodeWithTag("omega_sidebar").assertIsDisplayed()
            composeRule.onNodeWithTag("sidebar_toggle_button").assertIsDisplayed()
            composeRule.onNodeWithTag("nav_command_centre").performClick()
            composeRule.waitForIdle()
            composeRule.onNodeWithText("OMEGA Command Centre").assertIsDisplayed()
        } finally {
            localDb.close()
        }
    }

    @Test
    @Config(sdk = [36], qualifiers = "w390dp-h844dp")
    fun `narrow phone viewport opens modal drawer and navigates to Settings`() {
        val context = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>()
        val app = com.google.firebase.FirebaseApp.getApps(context).firstOrNull()
            ?: com.google.firebase.FirebaseApp.initializeApp(context)!!
        val auth = com.google.firebase.auth.FirebaseAuth.getInstance(app).apply { signOut() }
        val firestore = com.google.firebase.firestore.FirebaseFirestore.getInstance(
            app,
            context.getString(R.string.firestore_database_id)
        )
        val localDb = createInMemoryTestDb(context)
        try {
            val repository = com.example.data.repository.OmegaRepository(
                localDb = localDb,
                firestore = firestore,
                auth = auth
            )
            val vm = com.example.ui.state.OmegaViewModel(repository = repository, currentUserId = "test-uid-mobile")

            composeRule.setContent {
                OmegaSpyTheme {
                    com.example.ui.screens.OmegaWorkstationRoot(viewModel = vm)
                }
            }
            composeRule.waitForIdle()
            composeRule.onNodeWithTag("sidebar_toggle_button").performClick()
            composeRule.waitForIdle()
            composeRule.onNodeWithTag("sidebar_nav_list").performScrollToNode(hasTestTag("nav_settings"))
            composeRule.onNodeWithTag("nav_settings").performClick()
            composeRule.waitForIdle()
            composeRule.onNodeWithText("System & Operator Settings").assertIsDisplayed()
        } finally {
            localDb.close()
        }
    }

    @Test
    fun `event verification screen renders verification tabs raw vs normalized and review controls`() {
        val sampleEvent = NormalizedEventEntity(
            normalizedEventId = "evt-ui-1",
            platformId = "betking",
            categoryId = VirtualCategory.SCHEDULED_VIRTUAL.id,
            sourceEventId = "src-ui-1",
            eventName = "Arsenal vs Chelsea",
            homeTeamRaw = "Arsenal FC",
            awayTeamRaw = "Chelsea",
            homeTeamNormalized = "arsenal",
            awayTeamNormalized = "chelsea",
            competitionRaw = "Virtual Cup",
            competitionNormalized = "virtual cup",
            scheduledKickoffMs = 1_775_053_800_000L,
            observedAtMs = 1_775_053_900_000L,
            homeScore = null,
            awayScore = null,
            eventStatusRaw = "Scheduled",
            eventStatusNormalized = StandardEventStatus.SCHEDULED.name,
            acquisitionMethod = IntegrationMethod.AUTHORIZED_API.id,
            sourceReference = "https://api.example.com",
            rawPayload = """{"id":"src-ui-1"}""",
            normalizedPayload = "{}",
            rawPayloadSha256 = "a".repeat(64),
            normalizedEventChecksum = "b".repeat(64),
            eventIdentityKey = "scheduled_virtual|arsenal|chelsea|1",
            verificationStatus = EventVerificationStatus.PENDING_VERIFICATION.name,
            duplicateStatus = DuplicateType.NONE.name,
            observationCount = 1,
            latestObservationAtMs = 1_775_053_900_000L,
            createdAtMs = 1_775_053_900_000L,
            updatedAtMs = 1_775_053_900_000L
        )
        composeRule.setContent {
            OmegaSpyTheme {
                EventVerificationScreen(
                    normalizedEvents = listOf(sampleEvent),
                    verificationRecords = emptyList(),
                    identityMatches = listOf(
                        EventIdentityMatchEntity(
                            matchId = "m-ui-1",
                            primaryEventId = "evt-ui-1",
                            candidateEventId = "evt-ui-1",
                            categoryId = VirtualCategory.SCHEDULED_VIRTUAL.id,
                            confidenceScore = 0.85,
                            matchStatus = IdentityMatchStatus.UNCERTAIN_PENDING_REVIEW.name,
                            evidenceJson = """{"homeSimilarity":"1.000"}""",
                            createdAtMs = 1_775_053_900_000L
                        )
                    ),
                    duplicateRecords = emptyList<DuplicateDetectionRecordEntity>(),
                    processingHistory = emptyList<EventProcessingHistoryEntity>(),
                    currentUserRole = UserRole.ANALYST,
                    onReviewEvent = { _, _, _ -> },
                    onReviewIdentityMatch = { _, _, _ -> }
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Event Verification & Normalization").assertIsDisplayed()
        composeRule.onNodeWithTag("event_verification_list")
            .performScrollToNode(hasTestTag("verify_event_evt-ui-1"))
        composeRule.onNodeWithText("Arsenal FC vs Chelsea").assertIsDisplayed()
        composeRule.onNodeWithTag("verify_event_evt-ui-1").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("verification_tab_matches").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("event_verification_list")
            .performScrollToNode(hasText("Confirm Equivalent"))
        composeRule.onNodeWithText("Confirm Equivalent").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun `historical vault screen renders event explorer and switches tabs to observation timeline and integrity diagnostics`() {
        val sampleVaultEvent = HistoricalEventRecordEntity(
            historicalEventId = "vault-evt-ui-1",
            normalizedEventId = "norm-evt-1",
            platformId = "betking",
            categoryId = VirtualCategory.SCHEDULED_VIRTUAL.id,
            sourceEventId = "src-vk-1",
            homeTeamRaw = "Arsenal FC",
            awayTeamRaw = "Chelsea",
            homeTeamNormalized = "arsenal",
            awayTeamNormalized = "chelsea",
            competitionRaw = "Premier League Virtual",
            competitionNormalized = "premier league virtual",
            scheduledKickoffMs = 1_775_053_800_000L,
            firstObservedAtMs = 1_775_053_810_000L,
            latestObservedAtMs = 1_775_053_920_000L,
            homeScore = 2,
            awayScore = 1,
            eventStatusRaw = "Finished",
            eventStatusNormalized = "FINISHED",
            verificationStatus = "AUTOMATICALLY_VERIFIED",
            acquisitionMethod = IntegrationMethod.AUTHORIZED_API.id,
            sourceReference = "https://api.example.com/betking",
            rawPayload = """{"id":"src-vk-1"}""",
            rawPayloadSha256 = "hash1",
            observationCount = 3,
            archivedAtMs = 1_775_053_920_000L
        )

        val sampleObservation = HistoricalObservationEntity(
            observationId = "obs-ui-1",
            historicalEventId = "vault-evt-ui-1",
            platformId = "betking",
            sessionId = "sess-1",
            observationSequence = 1,
            observedAtMs = 1_775_053_810_000L,
            homeScore = 0,
            awayScore = 0,
            eventStatusRaw = "1H",
            eventStatusNormalized = "FIRST_HALF",
            verificationStatus = "VERIFIED",
            sourceReference = "https://api.example.com/betking",
            rawPayload = """{"state":"1H"}""",
            payloadSha256 = "hash1",
            recordedAtMs = 1_775_053_810_000L
        )

        composeRule.setContent {
            OmegaSpyTheme {
                HistoricalVaultScreen(
                    historicalEvents = listOf(sampleVaultEvent),
                    historicalObservations = listOf(sampleObservation),
                    historicalCorrections = emptyList(),
                    historicalIntegrityReports = emptyList(),
                    historicalExportJobs = emptyList(),
                    currentUserRole = UserRole.ANALYST,
                    onFetchObservations = { listOf(sampleObservation) },
                    onPerformCorrection = { _, _, _, _, _ -> Result.success(HistoricalCorrectionRecordEntity("c1", "vault-evt-ui-1", "status", "FINISHED", "FINISHED", "test", "uid", "ANALYST", 1L)) },
                    onRunIntegrityCheck = { HistoricalIntegrityReportEntity("r1", "PASSED", 1, 0, 0, 0, "Vault integrity valid", 1000L) },
                    onExportData = { _, _, _, _, _ -> HistoricalExportJobEntity("j1", "JSON", "ALL", "ALL", null, null, "COMPLETED", 1, "/export.json", 1000L) },
                    onShowBanner = {}
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Historical Data Vault").assertIsDisplayed()
        composeRule.onNodeWithText("Archived Events: 1").assertIsDisplayed()
        composeRule.onNodeWithText("Observations: 1").assertIsDisplayed()

        composeRule.onNodeWithTag("historical_vault_list")
            .performScrollToNode(hasTestTag("vault_cat_scheduled_virtual"))
        composeRule.onNodeWithTag("vault_cat_scheduled_virtual").assertIsDisplayed()

        // Verify Event Explorer card
        composeRule.onNodeWithTag("historical_vault_list")
            .performScrollToNode(hasText("Arsenal FC vs Chelsea"))
        composeRule.onNodeWithText("Arsenal FC vs Chelsea").assertIsDisplayed()

        // Switch to Observation Timeline tab
        composeRule.onNodeWithTag("vault_tab_timeline").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("historical_vault_list")
            .performScrollToNode(hasText("Select 'Timeline' on any archived event to inspect its full chronological observation history."))
        composeRule.onNodeWithText("Select 'Timeline' on any archived event to inspect its full chronological observation history.").assertIsDisplayed()

        // Switch to Integrity & Exports tab
        composeRule.onNodeWithTag("vault_tab_integrity").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("export_format_csv").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("historical_vault_list")
            .performScrollToNode(hasText("Export (CSV)"))
        composeRule.onNodeWithText("Export (CSV)").assertIsDisplayed()

        // Switch to Audit Corrections tab
        composeRule.onNodeWithTag("vault_tab_corrections").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("historical_vault_list")
            .performScrollToNode(hasText("Append-Only Correction Audit Trail (0)"))
        composeRule.onNodeWithText("Append-Only Correction Audit Trail (0)").assertIsDisplayed()
    }

    @Test
    fun `pattern intelligence screen renders tabs evidence modal and controls`() {
        val samplePattern = PatternDiscoveryEntity(
            patternId = "pat-ui-1",
            patternName = "Frequent Exact Scoreline 1-1",
            patternCategory = "SCORE_DISTRIBUTION",
            platformScope = "betking",
            categoryId = VirtualCategory.SCHEDULED_VIRTUAL.id,
            sampleSize = 20,
            occurrencesCount = 6,
            frequencyPercentage = 30.0,
            dateRangeStartMs = 1_775_000_000_000L,
            dateRangeEndMs = 1_775_100_000_000L,
            discoveredAtMs = 1_775_100_000_000L,
            sourceCoverage = "betking",
            verificationCoverage = "100.0% verified",
            confidenceClassification = "LOW",
            supportingEvidenceJson = """{"scoreline":"1-1","count":6}""",
            knownLimitations = "Descriptive sample only; synthetic UI fixture.",
            datasetVersion = "omega-v6-vault",
            analysisConfigJson = """{"minLowSampleSize":10}""",
            executionId = "exec-ui-1"
        )
        val sampleEvidence = PatternEvidenceEntity(
            evidenceId = "ev-ui-1",
            patternId = "pat-ui-1",
            evidenceType = "COUNT_METRIC",
            evidenceKey = "exact_1_1_count",
            evidenceValue = "6 of 20 (30.0%)",
            sourceRef = "betking/scheduled_virtual",
            createdAtMs = 1_775_100_000_000L
        )
        val sampleObs = PatternObservationEntity(
            patternObsId = "pobs-ui-1",
            patternId = "pat-ui-1",
            historicalEventId = "hist-ui-1",
            platformId = "betking",
            categoryId = VirtualCategory.SCHEDULED_VIRTUAL.id,
            observationRole = "MATCHING_INSTANCE",
            observedScoreline = "1-1",
            observedAtMs = 1_775_050_000_000L,
            recordedAtMs = 1_775_100_000_000L
        )
        val sampleTeam = TeamIntelligenceProfileEntity(
            profileId = "team-ui-1",
            platformId = "betking",
            categoryId = VirtualCategory.SCHEDULED_VIRTUAL.id,
            teamNormalized = "arsenal",
            teamDisplayName = "Arsenal FC",
            totalEventsRecorded = 12,
            homeAppearances = 6,
            awayAppearances = 6,
            wins = 6,
            draws = 4,
            losses = 2,
            goalsScored = 18,
            goalsConceded = 11,
            averageGoalsScored = 1.5,
            averageGoalsConceded = 0.92,
            mostCommonScorelinesJson = """{"1-1":4}""",
            scoringFrequencyPercentage = 83.3,
            concedingFrequencyPercentage = 66.7,
            recentResultsJson = """["W","D","W"]""",
            dataCoverageSummary = "12 verified events",
            reliabilityRating = "LOW",
            lastCalculatedAtMs = 1_775_100_000_000L
        )
        val sampleH2h = HeadToHeadSummaryEntity(
            h2hId = "h2h-ui-1",
            platformId = "betking",
            categoryId = VirtualCategory.SCHEDULED_VIRTUAL.id,
            teamANormalized = "arsenal",
            teamBNormalized = "chelsea",
            totalMeetings = 4,
            teamAWins = 2,
            teamBWins = 1,
            draws = 1,
            teamAGoals = 6,
            teamBGoals = 4,
            commonScorelinesJson = """{"2-1":2}""",
            totalGoalsDistributionJson = """{"3":2}""",
            recentMeetingsJson = """[]""",
            observationCoverage = "4 verified meetings",
            lastCalculatedAtMs = 1_775_100_000_000L
        )
        val sampleSequence = SequenceDiscoveryEntity(
            sequenceId = "seq-ui-1",
            sequenceName = "Consecutive Home Wins (3)",
            sequenceType = "CONSECUTIVE_HOME_WINS",
            platformId = "betking",
            categoryId = VirtualCategory.SCHEDULED_VIRTUAL.id,
            teamNormalized = null,
            sequenceLength = 3,
            occurrencesCount = 1,
            sampleSize = 20,
            dateRangeStartMs = 1_775_010_000_000L,
            dateRangeEndMs = 1_775_030_000_000L,
            eventIdsJson = """["e1","e2","e3"]""",
            nonPredictiveDisclaimer = "Historical sequence observation only; does not predict future outcomes.",
            discoveredAtMs = 1_775_100_000_000L
        )
        val sampleAnomaly = AnomalyRecordEntity(
            anomalyId = "anom-ui-1",
            anomalyType = "EXTREME_GOAL_DIFFERENCE",
            platformId = "betking",
            categoryId = VirtualCategory.SCHEDULED_VIRTUAL.id,
            eventId = "e9",
            detectionRule = "goal_diff >= 5",
            severity = "MODERATE",
            observedValue = "6-0 (diff 6)",
            baselineExpectation = "Typical diff < 5",
            detailsJson = """{"score":"6-0"}""",
            detectedAtMs = 1_775_100_000_000L
        )
        val sampleRun = AnalysisExecutionHistoryEntity(
            executionId = "exec-ui-1",
            scopeType = "FULL_VAULT",
            platformFilter = null,
            categoryFilter = null,
            recordsExamined = 22,
            recordsEligible = 20,
            recordsExcluded = 2,
            exclusionBreakdownJson = """{"unverified":2}""",
            patternsGenerated = 1,
            teamsAnalysed = 1,
            sequencesFound = 1,
            anomaliesFlagged = 1,
            durationMs = 48L,
            executionStatus = "COMPLETED",
            errorMessage = null,
            analysisConfigJson = """{"minLowSampleSize":10}""",
            startedAtMs = 1_775_099_950_000L,
            completedAtMs = 1_775_100_000_000L
        )
        val sampleDist = ScoreDistributionAnalysis(
            platformScope = "ALL",
            categoryId = "ALL",
            totalMatches = 20,
            exactScoreCounts = mapOf("1-1" to 6, "2-1" to 4),
            exactScorePercentages = mapOf("1-1" to 30.0, "2-1" to 20.0),
            homeGoalsDistribution = mapOf(1 to 10, 2 to 6),
            awayGoalsDistribution = mapOf(1 to 12, 0 to 4),
            totalGoalsDistribution = mapOf(2 to 10, 3 to 6),
            goalDifferenceDistribution = mapOf(0 to 6, 1 to 8),
            homeWinsCount = 9,
            homeWinPercentage = 45.0,
            drawsCount = 6,
            drawPercentage = 30.0,
            awayWinsCount = 5,
            awayWinPercentage = 25.0,
            over25Count = 8,
            over25Percentage = 40.0,
            under25Count = 12,
            under25Percentage = 60.0
        )

        composeRule.setContent {
            OmegaSpyTheme {
                PatternIntelligenceScreen(
                    patterns = listOf(samplePattern),
                    teamProfiles = listOf(sampleTeam),
                    h2hSummaries = listOf(sampleH2h),
                    sequences = listOf(sampleSequence),
                    anomalies = listOf(sampleAnomaly),
                    executionHistory = listOf(sampleRun),
                    isAnalysisRunning = false,
                    onRunAnalysis = { _, _, _ -> Result.success(sampleRun) },
                    onComputeScoreDistribution = { _, _ -> sampleDist },
                    onFetchPatternEvidence = { listOf(sampleEvidence) },
                    onFetchPatternObservations = { listOf(sampleObs) },
                    onSchedulePeriodic = { _, _ -> },
                    onCancelSchedule = {},
                    onShowBanner = {}
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Pattern Intelligence Engine").assertIsDisplayed()
        composeRule.onNodeWithTag("run_full_analysis_button").assertIsDisplayed()
        composeRule.onNodeWithTag("pattern_intelligence_list")
            .performScrollToNode(hasText("Frequent Exact Scoreline 1-1"))
        composeRule.onNodeWithText("Frequent Exact Scoreline 1-1").assertIsDisplayed()

        // Switch to Score Distributions tab
        composeRule.onNodeWithTag("pattern_intelligence_list").performScrollToNode(hasTestTag("pattern_tab_distributions"))
        composeRule.onNodeWithTag("pattern_tab_distributions").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("pattern_intelligence_list").performScrollToNode(hasText("1-1", substring = true))

        // Switch to Teams tab
        composeRule.onNodeWithTag("pattern_intelligence_list").performScrollToNode(hasTestTag("pattern_tab_teams"))
        composeRule.onNodeWithTag("pattern_tab_teams").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("pattern_intelligence_list").performScrollToNode(hasText("Arsenal FC"))
        composeRule.onNodeWithText("Arsenal FC").assertIsDisplayed()

        // Switch to Anomalies tab
        composeRule.onNodeWithTag("pattern_intelligence_list").performScrollToNode(hasTestTag("pattern_tab_anomalies"))
        composeRule.onNodeWithTag("pattern_tab_anomalies").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("pattern_intelligence_list").performScrollToNode(hasText("EXTREME_GOAL_DIFFERENCE", substring = true))

        // Switch to Runs tab
        composeRule.onNodeWithTag("pattern_intelligence_list").performScrollToNode(hasTestTag("pattern_tab_history"))
        composeRule.onNodeWithTag("pattern_tab_history").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("pattern_intelligence_list").performScrollToNode(hasText("FULL_VAULT", substring = true))
    }

    @Test
    fun `statistical intelligence screen renders Phase 6 tabs and enforces read only badge`() {
        val cfg = StatisticalAnalysisConfigEntity(
            configId = "cfg-ui-1",
            configVersion = "omega-p6-v1",
            datasetFingerprint = "abcdef1234567890",
            priorLabel = "UNIFORM_BETA_1_1",
            priorAlpha = 1.0,
            priorBeta = 1.0,
            rollingWindowSize = 5,
            zScoreThreshold = 2.5,
            iqrMultiplier = 1.5,
            minLowReliabilitySample = 10,
            minModerateReliabilitySample = 30,
            minHighReliabilitySample = 100,
            defaultMonteCarloRuns = 1000,
            fullConfigJson = """{"prior":"uniform"}""",
            createdAtMs = 1_775_100_000_000L
        )
        val exec = StatisticalAnalysisExecutionEntity(
            executionId = "se-ui-1",
            configId = "cfg-ui-1",
            scopeType = "FULL_VAULT",
            platformFilter = null,
            categoryFilter = null,
            startDateMs = null,
            endDateMs = null,
            recordsExamined = 20,
            recordsEligible = 18,
            recordsExcluded = 2,
            exclusionBreakdownJson = """{"duplicate_event":2}""",
            reliabilityRating = "LOW_RELIABILITY",
            distributionsComputed = 1,
            bayesianResultsComputed = 1,
            temporalResultsComputed = 1,
            transitionResultsComputed = 1,
            anomaliesFlagged = 1,
            actorUid = "u1",
            actorRole = "ANALYST",
            executionStatus = "COMPLETED",
            errorMessage = null,
            durationMs = 25L,
            startedAtMs = 1_775_100_000_000L,
            completedAtMs = 1_775_100_000_025L
        )
        val summary = StatisticalResultSummaryEntity(
            summaryId = "sum-ui-1",
            executionId = "se-ui-1",
            platformScope = "sportybet",
            categoryId = VirtualCategory.SCHEDULED_VIRTUAL.id,
            eligibleCount = 18,
            excludedCount = 2,
            missingDataRatePct = 0.0,
            sourceCompositionJson = """{"sportybet":18}""",
            timeCoverageStartMs = 1_775_000_000_000L,
            timeCoverageEndMs = 1_775_100_000_000L,
            duplicateExcludedCount = 2,
            conflictingExcludedCount = 0,
            reliabilityRating = "LOW_RELIABILITY",
            reliabilityRationale = "Synthetic UI fixture n=18.",
            uncertaintySummary = "Uniform Beta(1,1).",
            knownLimitations = "Descriptive only.",
            computedAtMs = 1_775_100_000_025L
        )
        val dist = StatisticalDistributionEntity(
            distributionId = "d-ui-1",
            executionId = "se-ui-1",
            platformScope = "sportybet",
            categoryId = VirtualCategory.SCHEDULED_VIRTUAL.id,
            metricName = "TOTAL_GOALS",
            sampleSize = 18,
            meanValue = 2.5,
            medianValue = 2.0,
            modeLabel = "2",
            varianceValue = 1.2,
            stdDevValue = 1.1,
            q1Value = 2.0,
            q3Value = 3.0,
            iqrValue = 1.0,
            minValue = 0.0,
            maxValue = 5.0,
            percentilesJson = """{"p10":1,"p25":2,"p50":2,"p75":3,"p90":4,"p95":5}""",
            frequencyMapJson = """{"2":{"count":7,"pct":38.9},"3":{"count":5,"pct":27.8}}""",
            reliabilityRating = "LOW_RELIABILITY",
            assumptionsNote = "Synthetic UI fixture.",
            computedAtMs = 1_775_100_000_025L
        )
        val bayes = BayesianAnalysisResultEntity(
            bayesianId = "b-ui-1",
            executionId = "se-ui-1",
            platformScope = "sportybet",
            categoryId = VirtualCategory.SCHEDULED_VIRTUAL.id,
            eventOutcomeKey = "HOME_WIN",
            observedSuccesses = 9,
            sampleSize = 18,
            observedFrequency = 0.5,
            priorLabel = "UNIFORM_BETA_1_1",
            priorAlpha = 1.0,
            priorBeta = 1.0,
            posteriorAlpha = 10.0,
            posteriorBeta = 10.0,
            posteriorMean = 0.5,
            posteriorStdDev = 0.11,
            ci95Low = 0.29,
            ci95High = 0.71,
            sensitivityJson = """[{"priorLabel":"UNIFORM_BETA_1_1","posteriorMean":0.5,"ci95Low":0.29,"ci95High":0.71,"deltaFromObserved":0.0}]""",
            reliabilityRating = "LOW_RELIABILITY",
            disclaimer = "NOT verified real-world future probabilities.",
            computedAtMs = 1_775_100_000_025L
        )
        val mc = MonteCarloSimulationEntity(
            simulationId = "mc-ui-1",
            executionId = null,
            platformScope = "sportybet",
            categoryId = VirtualCategory.SCHEDULED_VIRTUAL.id,
            randomSeed = 202606L,
            simulationCount = 1000,
            observedSampleSize = 18,
            datasetFingerprint = "abcdef1234567890",
            assumptionsJson = """{"method":"bootstrap"}""",
            observedMeanTotalGoals = 2.5,
            simulatedMeanTotalGoals = 2.49,
            simulatedMedianTotalGoals = 2.5,
            simulatedStdDevGoals = 0.25,
            meanGoalsCi95Low = 2.0,
            meanGoalsCi95High = 3.0,
            outcomeComparisonJson = """{"HOME_WIN":{"observedPct":50.0,"simulatedMeanPct":49.9,"ci95LowPct":27.8,"ci95HighPct":72.2}}""",
            simulatedScorelineProbsJson = """{"1-1":25.0}""",
            simulationLabel = "SIMULATED_ONLY_NOT_OBSERVED",
            reliabilityRating = "LOW_RELIABILITY",
            disclaimer = "SIMULATED RESULTS ONLY.",
            executedByUid = "u1",
            executedAtMs = 1_775_100_000_025L
        )
        val anomaly = StatisticalAnomalyResultEntity(
            statAnomalyId = "sa-ui-1",
            executionId = "se-ui-1",
            platformScope = "sportybet",
            categoryId = VirtualCategory.SCHEDULED_VIRTUAL.id,
            eventId = "e1",
            detectionMethod = "Z_SCORE",
            metricName = "TOTAL_GOALS",
            baselineDescription = "mean=2.5, sd=1.1",
            observedValue = "5-2 (z=4.09)",
            thresholdDescription = "|z| >= 2.5",
            statisticValue = 4.09,
            sampleSize = 18,
            severity = "SIGNIFICANT",
            limitationNote = "NOT proof of fraud.",
            detectedAtMs = 1_775_100_000_025L
        )

        composeRule.setContent {
            OmegaSpyTheme {
                StatisticalIntelligenceScreen(
                    configs = listOf(cfg),
                    executions = listOf(exec),
                    summaries = listOf(summary),
                    distributions = listOf(dist),
                    bayesianResults = listOf(bayes),
                    temporalResults = emptyList<TemporalAnalysisResultEntity>(),
                    transitionResults = emptyList<TransitionAnalysisResultEntity>(),
                    anomalies = listOf(anomaly),
                    monteCarloRuns = listOf(mc),
                    isRunning = false,
                    currentUserRole = UserRole.READ_ONLY,
                    onRunAnalysis = { _, _, _, _, _ -> Result.success(exec) },
                    onRunMonteCarlo = { _, _, _, _ -> Result.success(mc) },
                    onComputeCrossComparisons = { _, _ -> emptyList() },
                    onShowBanner = {}
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Advanced Statistical Intelligence").assertIsDisplayed()
        composeRule.onNodeWithText("Read-Only: View Only").assertIsDisplayed()
        composeRule.onNodeWithTag("statistical_intelligence_list")
            .performScrollToNode(hasText("SPORTYBET · scheduled_virtual"))

        // Switch to Distribution tab
        composeRule.onNodeWithTag("statistical_intelligence_list").performScrollToNode(hasTestTag("stat_tab_distributions"))
        composeRule.onNodeWithTag("stat_tab_distributions").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("statistical_intelligence_list").performScrollToNode(hasText("TOTAL GOALS"))

        // Switch to Bayesian tab
        composeRule.onNodeWithTag("statistical_intelligence_list").performScrollToNode(hasTestTag("stat_tab_bayesian"))
        composeRule.onNodeWithTag("stat_tab_bayesian").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("statistical_intelligence_list").performScrollToNode(hasText("HOME WIN", substring = true))

        // Switch to Monte Carlo Lab tab
        composeRule.onNodeWithTag("statistical_intelligence_list").performScrollToNode(hasTestTag("stat_tab_monte_carlo"))
        composeRule.onNodeWithTag("stat_tab_monte_carlo").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("statistical_intelligence_list").performScrollToNode(hasText("SIMULATED_ONLY_NOT_OBSERVED"))
    }
}
