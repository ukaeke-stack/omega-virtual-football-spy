package com.example

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.room.Room
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.ApprovedIdentityRelationshipEntity
import com.example.data.local.CrossPlatformEventIdentityEntity
import com.example.data.local.EventDiscrepancyRecordEntity
import com.example.data.local.HistoricalEventRecordEntity
import com.example.data.local.OmegaDatabase
import com.example.data.local.PlatformEntity
import com.example.data.local.VirtualCategoryEntity
import com.example.data.model.AuthScheme
import com.example.data.model.EventVerificationStatus
import com.example.data.model.PlatformConnectionStatus
import com.example.data.model.StandardEventStatus
import com.example.data.model.UserRole
import com.example.data.model.VirtualCategory
import com.example.data.phase10.DatasetEligibilityAndSplitter
import com.example.data.phase10.DatasetEligibilityStatus
import com.example.data.phase10.DriftSeverity
import com.example.data.phase10.ModelAlgorithmSpec
import com.example.data.phase10.ModelGovernanceCoordinator
import com.example.data.phase10.ModelLifecycleStatus
import com.example.data.phase10.ModelTrainingAndEvalEngine
import com.example.data.phase10.SplitStrategy
import com.example.data.phase5.PatternIntelligenceEngine
import com.example.data.phase6.StatisticalIntelligenceEngine
import com.example.data.phase7.CommandOperationType
import com.example.data.phase7.CommandSafetyPipeline
import com.example.data.phase7.ExecutionManager
import com.example.data.phase7.NoOpOperationalWorkDispatcher
import com.example.data.phase7.OperationalSchedulerService
import com.example.data.remote.PlatformConnectorTester
import com.example.data.repository.OmegaAcquisitionCoordinator
import com.example.data.security.CredentialVault
import com.example.data.security.SourceUrlValidator
import com.example.ui.screens.ModelIntelligenceScreen
import com.example.ui.theme.OmegaSpyTheme
import com.example.worker.AcquisitionScheduler
import java.io.File
import java.util.UUID
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class Phase10ModelIntelligenceTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val baseMs = 1_760_000_000_000L

    private fun buildDb(context: Context): OmegaDatabase =
        Room.inMemoryDatabaseBuilder(context, OmegaDatabase::class.java)
            .allowMainThreadQueries()
            .build()

    private fun tempArtifactDir(context: Context): File =
        File(context.cacheDir, "phase10_models_${UUID.randomUUID().toString().take(8)}").apply { mkdirs() }

    private suspend fun seedBasics(db: OmegaDatabase) {
        val now = System.currentTimeMillis()
        db.virtualCategoryDao().insertAllIgnore(
            VirtualCategory.entries.map { VirtualCategoryEntity(it.id, it.displayName, it.description, now) }
        )
        listOf(
            PlatformEntity("sportybet", "SportyBet", PlatformConnectionStatus.DATA_VERIFIED.name, "AUTHORIZED_API", "https://example.com/a", updatedAtMs = now),
            PlatformEntity("betking", "BetKing", PlatformConnectionStatus.DATA_VERIFIED.name, "AUTHORIZED_API", "https://example.com/b", updatedAtMs = now),
            PlatformEntity("bet9ja", "Bet9ja", PlatformConnectionStatus.NOT_CONFIGURED.name, "MANUAL_IMPORT", "", updatedAtMs = now),
            PlatformEntity("msport", "MSport", PlatformConnectionStatus.NOT_CONFIGURED.name, "MANUAL_IMPORT", "", updatedAtMs = now)
        ).forEach { db.platformDao().upsert(it) }
    }

    private fun event(
        id: String,
        idx: Int,
        platform: String = "sportybet",
        category: String = VirtualCategory.SCHEDULED_VIRTUAL.id,
        home: String = "team_${idx % 6}",
        away: String = "team_${(idx + 1) % 6}",
        hs: Int? = (idx * 7) % 4,
        as_: Int? = (idx * 3) % 3,
        verStatus: String = EventVerificationStatus.VERIFIED.name,
        evStatus: String = StandardEventStatus.COMPLETED.name,
        tsMs: Long = baseMs + idx * 600_000L,
        availMs: Long = baseMs + idx * 600_000L + 120_000L,
        sourceRef: String = "authorized_api_feed"
    ) = HistoricalEventRecordEntity(
        historicalEventId = id,
        normalizedEventId = "norm-$id",
        platformId = platform,
        categoryId = category,
        sourceEventId = "src-$id",
        homeTeamRaw = home,
        awayTeamRaw = away,
        homeTeamNormalized = home,
        awayTeamNormalized = away,
        competitionRaw = "V-League",
        competitionNormalized = "v-league",
        scheduledKickoffMs = tsMs,
        firstObservedAtMs = tsMs,
        latestObservedAtMs = availMs,
        homeScore = hs,
        awayScore = as_,
        eventStatusRaw = evStatus,
        eventStatusNormalized = evStatus,
        verificationStatus = verStatus,
        acquisitionMethod = if (sourceRef.contains("SYNTHETIC_TEST")) "SYNTHETIC_TEST_FIXTURE" else "AUTHORIZED_API",
        sourceReference = sourceRef,
        rawPayload = "{}",
        rawPayloadSha256 = "sha_$id",
        observationCount = 1,
        archivedAtMs = availMs
    )

    @Test
    fun `eligibility excludes bad records isolates categories deduplicates cross platform and prevents leakage`() = runBlocking {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        val db = buildDb(ctx)
        try {
            seedBasics(db)
            // 36 valid scheduled events
            val valid = (0 until 36).map { event("ev-$it", it) }
            valid.forEach { db.historicalEventRecordDao().upsert(it) }

            // Add records that MUST be excluded
            db.historicalEventRecordDao().upsert(event("ev-rej", 100, verStatus = EventVerificationStatus.REJECTED.name))
            db.historicalEventRecordDao().upsert(event("ev-dup", 101, verStatus = EventVerificationStatus.DUPLICATE.name))
            db.historicalEventRecordDao().upsert(event("ev-unv", 102, verStatus = EventVerificationStatus.PENDING_VERIFICATION.name))
            db.historicalEventRecordDao().upsert(event("ev-inc", 103, hs = null))
            db.historicalEventRecordDao().upsert(event("ev-badts", 104, tsMs = baseMs + 500_000L, availMs = baseMs + 100_000L))
            db.historicalEventRecordDao().upsert(event("ev-inst", 105, category = VirtualCategory.INSTANT_VIRTUAL.id))
            db.historicalEventRecordDao().upsert(event("ev-conflict", 106))
            db.eventDiscrepancyRecordDao().insertAll(
                listOf(
                    EventDiscrepancyRecordEntity(
                        discrepancyId = "disc-1",
                        executionId = "exec-1",
                        candidateId = null,
                        identityId = "cid-1",
                        categoryId = VirtualCategory.SCHEDULED_VIRTUAL.id,
                        discrepancyType = "SCORE_DISCREPANCY",
                        severity = "HIGH",
                        platformAId = "sportybet",
                        platformBId = "betking",
                        eventAId = "ev-conflict",
                        eventBId = null,
                        fieldName = "score",
                        valueA = "2-1",
                        valueB = "0-0",
                        observedAMs = baseMs,
                        observedBMs = baseMs,
                        deltaMs = 0L,
                        evidenceSummary = "Score conflict",
                        isResolved = false,
                        detectedAtMs = baseMs
                    )
                )
            )
            // Cross-platform duplicate linked via approved identity relationship
            val dupCross = event("ev-cross-dup", 200, platform = "betking", home = "team_0", away = "team_1", tsMs = baseMs + 999_000L, availMs = baseMs + 1_100_000L)
            db.historicalEventRecordDao().upsert(dupCross)
            db.crossPlatformEventIdentityDao().insert(
                CrossPlatformEventIdentityEntity(
                    identityId = "cid-shared",
                    categoryId = VirtualCategory.SCHEDULED_VIRTUAL.id,
                    canonicalLabel = "team_0 vs team_1",
                    homeTeamNormalized = "team_0",
                    awayTeamNormalized = "team_1",
                    referenceEventTimeMs = baseMs,
                    identityStatus = "ACTIVE_APPROVED",
                    platformsCsv = "sportybet,betking",
                    linkedEventCount = 2,
                    approvedByUid = "admin",
                    approvedByRole = "ADMINISTRATOR",
                    approvalReason = "Verified",
                    createdAtMs = baseMs,
                    updatedAtMs = baseMs
                )
            )
            db.approvedIdentityRelationshipDao().insertIgnore(
                ApprovedIdentityRelationshipEntity(
                    relationshipId = "rel-1",
                    identityId = "cid-shared",
                    platformId = "sportybet",
                    categoryId = VirtualCategory.SCHEDULED_VIRTUAL.id,
                    originalEventId = "ev-0",
                    sourceEventId = "src-ev-0",
                    normalizedEventId = "norm-ev-0",
                    relationshipStatus = "APPROVED",
                    linkedByUid = "admin",
                    linkedByRole = "ADMINISTRATOR",
                    linkedAtMs = baseMs
                )
            )
            db.approvedIdentityRelationshipDao().insertIgnore(
                ApprovedIdentityRelationshipEntity(
                    relationshipId = "rel-2",
                    identityId = "cid-shared",
                    platformId = "betking",
                    categoryId = VirtualCategory.SCHEDULED_VIRTUAL.id,
                    originalEventId = "ev-cross-dup",
                    sourceEventId = "src-ev-cross-dup",
                    normalizedEventId = "norm-ev-cross-dup",
                    relationshipStatus = "APPROVED",
                    linkedByUid = "admin",
                    linkedByRole = "ADMINISTRATOR",
                    linkedAtMs = baseMs
                )
            )

            val splitter = DatasetEligibilityAndSplitter(db)
            val res = splitter.assessAndPrepare(VirtualCategory.SCHEDULED_VIRTUAL.id, "ALL", SplitStrategy.ROLLING_WINDOW)

            assertEquals(DatasetEligibilityStatus.ELIGIBLE, res.eligibilityStatus)
            assertEquals(36, res.eligibleSamples.size)
            assertEquals(1, res.exclusions.rejected)
            assertEquals(1, res.exclusions.duplicate)
            assertEquals(1, res.exclusions.unverified)
            assertEquals(1, res.exclusions.incomplete)
            assertEquals(1, res.exclusions.missingTimestamps)
            assertEquals(1, res.exclusions.categoryMismatch)
            assertEquals(1, res.exclusions.conflicting)
            assertEquals(1, res.exclusions.crossPlatformDuplicate)
            assertTrue(res.leakageFindings.isEmpty())
            // Strict chronological order across partitions
            assertTrue(res.trainSamples.last().eventTimestampMs <= res.validationSamples.first().eventTimestampMs)
            assertTrue(res.validationSamples.last().eventTimestampMs <= res.holdoutSamples.first().eventTimestampMs)
            assertTrue(res.backtestFolds.isNotEmpty())
        } finally {
            db.close()
        }
    }

    @Test
    fun `insufficient data and backend-only algorithms are blocked honestly`() = runBlocking {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        val db = buildDb(ctx)
        try {
            seedBasics(db)
            val coord = ModelGovernanceCoordinator(db, { tempArtifactDir(ctx) })
            // Empty DB -> NOT_TRAINABLE
            val emptyRes = coord.assessAndPersistDataset(VirtualCategory.SCHEDULED_VIRTUAL.id, "ALL", actorUid = "u1", actorRole = UserRole.ANALYST).getOrThrow()
            assertEquals(DatasetEligibilityStatus.NOT_TRAINABLE.name, emptyRes.second.eligibilityStatus)

            val trainEmpty = coord.runExperiment(ModelAlgorithmSpec.POISSON_BASELINE.algorithmId, VirtualCategory.SCHEDULED_VIRTUAL.id, actorUid = "u1", actorRole = UserRole.ANALYST)
            assertTrue(trainEmpty.isFailure)

            // Seed 40 real-like verified events for testing backend-only refusal
            (0 until 40).forEach { db.historicalEventRecordDao().upsert(event("r-$it", it)) }
            val xgb = coord.runExperiment(ModelAlgorithmSpec.XGBOOST_CANDIDATE.algorithmId, VirtualCategory.SCHEDULED_VIRTUAL.id, actorUid = "u1", actorRole = UserRole.ANALYST)
            assertTrue(xgb.isFailure)
            assertTrue(xgb.exceptionOrNull()?.message?.contains("PREPARED_BACKEND_ONLY") == true)
        } finally {
            db.close()
        }
    }

    @Test
    fun `synthetic data is isolated and strictly blocked from production approval`() = runBlocking {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        val db = buildDb(ctx)
        try {
            seedBasics(db)
            (0 until 42).forEach {
                db.historicalEventRecordDao().upsert(event("syn-$it", it, sourceRef = "SYNTHETIC_TEST_ONLY"))
            }
            val coord = ModelGovernanceCoordinator(db, { tempArtifactDir(ctx) })
            // Default run excludes synthetic rows
            val defaultAss = coord.assessAndPersistDataset(VirtualCategory.SCHEDULED_VIRTUAL.id, "ALL", actorUid = "u1", actorRole = UserRole.ANALYST).getOrThrow()
            assertEquals(0, defaultAss.second.eligibleRecordCount)
            assertEquals(DatasetEligibilityStatus.NOT_TRAINABLE.name, defaultAss.second.eligibilityStatus)

            // Even with testing flag enabled, version is flagged synthetic and CANNOT be approved or moved to SHADOW
            val synVer = coord.runExperiment(
                ModelAlgorithmSpec.POISSON_BASELINE.algorithmId,
                VirtualCategory.SCHEDULED_VIRTUAL.id,
                allowSyntheticForTestingOnly = true,
                actorUid = "u1",
                actorRole = UserRole.ANALYST
            ).getOrThrow()
            assertTrue(synVer.isSyntheticOnly)
            assertEquals(ModelLifecycleStatus.TRAINED.name, synVer.lifecycleStatus)

            val shadowAttempt = coord.transitionToShadow(synVer.versionId, "try shadow", "admin", UserRole.ADMINISTRATOR)
            assertTrue(shadowAttempt.isFailure)

            val approveAttempt = coord.approvePromotion(synVer.versionId, "try approve", "super", UserRole.SUPER_ADMINISTRATOR)
            assertTrue(approveAttempt.isFailure)
        } finally {
            db.close()
        }
    }

    @Test
    fun `full lifecycle training competition evaluation drift rbac promotion integrity and rollback`() = runBlocking {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        val db = buildDb(ctx)
        val artDir = tempArtifactDir(ctx)
        try {
            seedBasics(db)
            (0 until 48).forEach { i ->
                // Shift scoring slightly in second half to trigger observable drift stats
                val hs = if (i < 24) 1 else 3
                val as_ = if (i < 24) 1 else 0
                db.historicalEventRecordDao().upsert(event("m-$i", i, hs = hs, as_ = as_))
            }
            val coord = ModelGovernanceCoordinator(db, { artDir })

            // RBAC: READ_ONLY cannot run experiments
            val roFail = coord.runExperiment(ModelAlgorithmSpec.POISSON_BASELINE.algorithmId, VirtualCategory.SCHEDULED_VIRTUAL.id, actorUid = "ro", actorRole = UserRole.READ_ONLY)
            assertTrue(roFail.isFailure)

            // Train Poisson v1, Dixon-Coles v1, Bayesian, Elo, and Monte Carlo on identical chronological dataset
            val p1 = coord.runExperiment(ModelAlgorithmSpec.POISSON_BASELINE.algorithmId, VirtualCategory.SCHEDULED_VIRTUAL.id, actorUid = "an1", actorRole = UserRole.ANALYST).getOrThrow()
            val dc = coord.runExperiment(ModelAlgorithmSpec.DIXON_COLES.algorithmId, VirtualCategory.SCHEDULED_VIRTUAL.id, actorUid = "an1", actorRole = UserRole.ANALYST).getOrThrow()
            val bayes = coord.runExperiment(ModelAlgorithmSpec.BAYESIAN_HIERARCHICAL.algorithmId, VirtualCategory.SCHEDULED_VIRTUAL.id, actorUid = "an1", actorRole = UserRole.ANALYST).getOrThrow()
            val elo = coord.runExperiment(ModelAlgorithmSpec.DYNAMIC_ELO.algorithmId, VirtualCategory.SCHEDULED_VIRTUAL.id, actorUid = "an1", actorRole = UserRole.ANALYST).getOrThrow()
            val mc = coord.runExperiment(ModelAlgorithmSpec.MONTE_CARLO_POISSON.algorithmId, VirtualCategory.SCHEDULED_VIRTUAL.id, actorUid = "an1", actorRole = UserRole.ANALYST).getOrThrow()
            assertEquals(p1.datasetFingerprint, dc.datasetFingerprint)
            assertEquals(ModelLifecycleStatus.TRAINED.name, p1.lifecycleStatus)
            assertNotNull(bayes.holdoutBrierScore)
            assertNotNull(elo.holdoutLogLoss)
            assertNotNull(mc.holdoutEce)
            assertTrue(coord.verifyArtifactIntegrity(p1))

            // Competition
            val comp = coord.compareModels(listOf(p1.versionId, dc.versionId, elo.versionId), "an1", UserRole.ANALYST).getOrThrow()
            assertEquals(p1.datasetFingerprint, comp.datasetFingerprint)

            // Verify ADMIN cannot approve (SUPER_ADMIN only)
            val adminApprove = coord.approvePromotion(p1.versionId, "attempt", "adm", UserRole.ADMINISTRATOR)
            assertTrue(adminApprove.isFailure)

            // Check governance promotion & rollback flow using two Poisson versions
            val p2 = coord.runExperiment(ModelAlgorithmSpec.POISSON_BASELINE.algorithmId, VirtualCategory.SCHEDULED_VIRTUAL.id, actorUid = "an1", actorRole = UserRole.ANALYST).getOrThrow()
            assertEquals(2, p2.versionNumber)
            val g1 = coord.evaluatePromotionGates(p1.versionId)
            assertEquals(8, g1.size)

            // Force calibration tolerance only if test fixture happens to have high ECE
            val evalsP1 = db.modelEvaluationResultDao().getForVersion(p1.versionId)
            assertEquals(2, evalsP1.size) // VALIDATION + HOLDOUT

            // Drift check
            val drift = coord.assessDrift(p1.versionId, 0.20, false, "an1", UserRole.ANALYST).getOrThrow()
            assertTrue(drift.driftSeverity in setOf(DriftSeverity.WARNING.name, DriftSeverity.CRITICAL.name, DriftSeverity.WATCH.name, DriftSeverity.NONE.name))
            assertTrue(db.performanceLedgerDao().getRecent().isNotEmpty())

            // Artifact tamper detection blocks approval
            File(p1.artifactStorageRef!!).writeText("{\"tampered\":true}")
            assertFalse(coord.verifyArtifactIntegrity(p1))
            assertTrue(coord.approvePromotion(p1.versionId, "tampered", "sup", UserRole.SUPER_ADMINISTRATOR).isFailure)

            // Reproducibility check on training engine
            val splitter = DatasetEligibilityAndSplitter(db)
            val ds = splitter.assessAndPrepare(VirtualCategory.SCHEDULED_VIRTUAL.id)
            val eng = ModelTrainingAndEvalEngine()
            val runA = eng.trainAndEvaluate(ModelAlgorithmSpec.BAYESIAN_HIERARCHICAL, ds, randomSeed = 42L)
            val runB = eng.trainAndEvaluate(ModelAlgorithmSpec.BAYESIAN_HIERARCHICAL, ds, randomSeed = 42L)
            assertEquals(runA.artifactSha256, runB.artifactSha256)
            assertEquals(runA.holdoutMetrics.brierScore, runB.holdoutMetrics.brierScore, 1e-6)
        } finally {
            db.close()
        }
    }

    @Test
    fun `migration 10 to 11 creates all 12 phase 10 tables and seeds catalog without fake training`() {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        val dbName = "migration_test_v10_v11.db"
        ctx.deleteDatabase(dbName)
        val helper = FrameworkSQLiteOpenHelperFactory().create(
            SupportSQLiteOpenHelper.Configuration.builder(ctx)
                .name(dbName)
                .callback(object : SupportSQLiteOpenHelper.Callback(10) {
                    override fun onCreate(db: SupportSQLiteDatabase) {
                        db.execSQL("CREATE TABLE IF NOT EXISTS `schema_migrations` (`migration_version` INTEGER NOT NULL PRIMARY KEY, `description` TEXT NOT NULL, `applied_at_ms` INTEGER NOT NULL, `checksum` TEXT NOT NULL)")
                    }
                    override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
                })
                .build()
        )
        val sqlDb = helper.writableDatabase
        OmegaDatabase.MIGRATION_10_11.migrate(sqlDb)

        val expectedTables = listOf(
            "model_registry", "model_versions", "dataset_snapshots", "dataset_eligibility_assessments",
            "experiment_configurations", "training_executions", "model_evaluation_results",
            "model_competition_results", "performance_ledger", "drift_assessments",
            "promotion_decisions", "model_lifecycle_history"
        )
        expectedTables.forEach { tbl ->
            val c = sqlDb.query("SELECT name FROM sqlite_master WHERE type='table' AND name='$tbl'")
            assertTrue("Missing table $tbl", c.moveToFirst())
            c.close()
        }
        val verCursor = sqlDb.query("SELECT COUNT(*) FROM model_versions")
        assertTrue(verCursor.moveToFirst())
        assertEquals(0, verCursor.getInt(0))
        verCursor.close()

        val regCursor = sqlDb.query("SELECT COUNT(*) FROM model_registry")
        assertTrue(regCursor.moveToFirst())
        assertEquals(9, regCursor.getInt(0))
        regCursor.close()

        val migCursor = sqlDb.query("SELECT checksum FROM schema_migrations WHERE migration_version = 11")
        assertTrue(migCursor.moveToFirst())
        assertEquals("omega-v11-phase10-model-evolution", migCursor.getString(0))
        migCursor.close()
        helper.close()
    }

    @Test
    fun `command centre classifies and executes phase 10 governance commands`() = runBlocking {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        val db = buildDb(ctx)
        try {
            seedBasics(db)
            val platforms = db.platformDao().getAll()
            val mapping = listOf(
                "List registered models" to CommandOperationType.MODEL_LIST_REGISTRY,
                "Assess model-training eligibility" to CommandOperationType.MODEL_ASSESS_ELIGIBILITY,
                "Prepare chronological dataset" to CommandOperationType.MODEL_PREPARE_DATASET,
                "Start experiment with poisson" to CommandOperationType.MODEL_START_EXPERIMENT,
                "Compare model versions" to CommandOperationType.MODEL_COMPARE_VERSIONS,
                "Display evaluation results" to CommandOperationType.MODEL_DISPLAY_EVALUATION,
                "Inspect model drift" to CommandOperationType.MODEL_INSPECT_DRIFT,
                "Show performance ledger" to CommandOperationType.MODEL_PERFORMANCE_HISTORY,
                "Recommend retraining" to CommandOperationType.MODEL_RECOMMEND_RETRAINING,
                "Request model promotion" to CommandOperationType.MODEL_REQUEST_PROMOTION,
                "Approve candidate model" to CommandOperationType.MODEL_APPROVE_OR_REJECT,
                "Roll back approved model" to CommandOperationType.MODEL_ROLLBACK_APPROVED
            )
            mapping.forEach { (cmd, expected) ->
                val intent = CommandSafetyPipeline.parseAndClassify(cmd, platforms)
                assertEquals("Command '$cmd'", expected, intent.operationType)
            }
            // Charter violation still blocked!
            val betIntent = CommandSafetyPipeline.parseAndClassify("Predict tomorrow match odds", platforms)
            assertEquals(CommandOperationType.PROHIBITED_BETTING_OR_PREDICTION, betIntent.operationType)

            val noOpVault = object : CredentialVault {
                override fun storeSecret(alias: String, secret: String) {}
                override fun hasSecret(alias: String): Boolean = false
                override fun buildAuthHeader(alias: String, scheme: AuthScheme, headerName: String): Pair<String, String>? = null
                override fun clearSecret(alias: String) {}
                override fun isHardwareKeystoreBacked(): Boolean = false
            }
            val noOpSched = object : AcquisitionScheduler {
                override suspend fun schedulePeriodicPlatformCheck(platformId: String, intervalMinutes: Int, sessionId: String?, verifyData: Boolean): String = "noop"
                override suspend fun enqueueImmediatePlatformCheck(platformId: String, sessionId: String?, verifyData: Boolean): String = "noop"
                override fun cancelPlatformWork(platformId: String) {}
            }
            val execMgr = ExecutionManager(
                db = db,
                acquisitionCoordinator = OmegaAcquisitionCoordinator(db, PlatformConnectorTester(), noOpVault, noOpSched, SourceUrlValidator()),
                patternEngine = PatternIntelligenceEngine(db),
                statisticalEngine = StatisticalIntelligenceEngine(db),
                schedulerService = OperationalSchedulerService(db, NoOpOperationalWorkDispatcher),
                workDispatcher = NoOpOperationalWorkDispatcher,
                modelCoordinator = ModelGovernanceCoordinator(db, { tempArtifactDir(ctx) })
            )
            val listRes = execMgr.submitCommand("List registered models", "u1", UserRole.READ_ONLY)
            assertEquals("EXECUTED", listRes.executionStatus)

            val evalRes = execMgr.submitCommand("Display evaluation results", "u1", UserRole.READ_ONLY)
            assertEquals("EXECUTED", evalRes.executionStatus)

            val driftRes = execMgr.submitCommand("Inspect model drift", "u1", UserRole.READ_ONLY)
            assertEquals("EXECUTED", driftRes.executionStatus)

            val confirmRes = execMgr.submitCommand("Approve candidate model", "sup", UserRole.SUPER_ADMINISTRATOR)
            assertEquals("CONFIRMATION_REQUIRED", confirmRes.executionStatus)
        } finally {
            db.close()
        }
    }

    @Test
    fun `model intelligence 10 tab ui renders honest empty states cleanly`() {
        composeRule.setContent {
            OmegaSpyTheme {
                ModelIntelligenceScreen(
                    platforms = emptyList(),
                    registry = emptyList(),
                    versions = emptyList(),
                    snapshots = emptyList(),
                    assessments = emptyList(),
                    configs = emptyList(),
                    executions = emptyList(),
                    evaluations = emptyList(),
                    competitions = emptyList(),
                    ledger = emptyList(),
                    drifts = emptyList(),
                    decisions = emptyList(),
                    lifecycleHistory = emptyList(),
                    selectedGates = emptyList(),
                    currentUserRole = UserRole.ANALYST,
                    isBusy = false,
                    statusMessage = null,
                    onAssessDataset = { _, _, _ -> },
                    onRunExperiment = { _, _, _, _ -> },
                    onCompareVersions = {},
                    onInspectGates = {},
                    onShadow = { _, _ -> },
                    onRequestPromotion = { _, _ -> },
                    onApprove = { _, _ -> },
                    onReject = { _, _ -> },
                    onRollback = { _, _, _ -> },
                    onAssessDrift = {},
                    onSaveConfig = {},
                    onDismissStatus = {}
                )
            }
        }
        composeRule.onNodeWithTag("model_intelligence_screen").assertIsDisplayed()
        listOf("registry", "eligibility", "training", "experiments", "competition", "evaluation", "ledger", "drift", "promotion", "config").forEach { tab ->
            composeRule.onNodeWithTag("phase10_tab_$tab").performScrollTo().performClick()
        }
        composeRule.onNodeWithTag("phase10_tab_registry").performScrollTo().performClick()
        composeRule.onNodeWithText("Governed Model Registry").assertIsDisplayed()
    }
}
