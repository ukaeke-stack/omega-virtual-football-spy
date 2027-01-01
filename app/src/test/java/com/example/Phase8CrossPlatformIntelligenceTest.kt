package com.example

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.room.Room
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.ConnectionTestHistoryEntity
import com.example.data.local.HistoricalEventRecordEntity
import com.example.data.local.OmegaDatabase
import com.example.data.local.PlatformEntity
import com.example.data.local.VirtualCategoryEntity
import com.example.data.model.EventVerificationStatus
import com.example.data.model.PlatformConnectionStatus
import com.example.data.model.UserRole
import com.example.data.model.VirtualCategory
import com.example.data.phase5.PatternIntelligenceEngine
import com.example.data.phase6.StatisticalIntelligenceEngine
import com.example.data.phase7.CommandOperationType
import com.example.data.phase7.CommandSafetyPipeline
import com.example.data.phase7.ExecutionManager
import com.example.data.phase7.NoOpOperationalWorkDispatcher
import com.example.data.phase7.OperationalSchedulerService
import com.example.data.phase8.CrossPlatformComparisonAndSyncEngine
import com.example.data.phase8.CrossPlatformEventSnapshot
import com.example.data.phase8.CrossPlatformIntelligenceCoordinator
import com.example.data.phase8.CrossPlatformMatchClassification
import com.example.data.phase8.CrossPlatformMatchingEngine
import com.example.data.phase8.CrossPlatformOverviewMetrics
import com.example.data.phase8.DiscrepancyType
import com.example.data.phase8.MatchReviewStatus
import com.example.data.phase8.NetworkGraphSnapshot
import com.example.data.phase8.PlatformCoverageTier
import com.example.data.phase8.ReviewDecisionAction
import com.example.data.remote.PlatformConnectorTester
import com.example.data.repository.OmegaAcquisitionCoordinator
import com.example.data.security.CredentialVault
import com.example.data.security.SourceUrlValidator
import com.example.ui.screens.CrossPlatformIntelligenceScreen
import com.example.ui.theme.OmegaSpyTheme
import com.example.worker.AcquisitionScheduler
import java.io.File
import java.util.UUID
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class Phase8CrossPlatformIntelligenceTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val baseTime = 1_760_000_000_000L

    private fun buildInMemoryDb(context: Context): OmegaDatabase =
        Room.inMemoryDatabaseBuilder(context, OmegaDatabase::class.java)
            .allowMainThreadQueries()
            .build()

    private suspend fun seedPlatformsAndCategories(db: OmegaDatabase) {
        val now = System.currentTimeMillis()
        db.virtualCategoryDao().insertAllIgnore(
            VirtualCategory.entries.map { cat ->
                VirtualCategoryEntity(cat.id, cat.displayName, cat.description, now)
            }
        )
        listOf(
            PlatformEntity("sportybet", "SportyBet", PlatformConnectionStatus.DATA_VERIFIED.name, "AUTHORIZED_API", "https://example.com/a", updatedAtMs = now),
            PlatformEntity("betking", "BetKing", PlatformConnectionStatus.HTTP_REACHABLE.name, "PERMITTED_WEB_OBSERVATION", "https://example.com/b", updatedAtMs = now),
            PlatformEntity("bet9ja", "Bet9ja", PlatformConnectionStatus.NOT_CONFIGURED.name, "MANUAL_IMPORT", "", updatedAtMs = now),
            PlatformEntity("msport", "MSport", PlatformConnectionStatus.NOT_CONFIGURED.name, "MANUAL_IMPORT", "", updatedAtMs = now)
        ).forEach { db.platformDao().upsert(it) }
    }

    private fun snap(
        id: String,
        platform: String,
        category: String = VirtualCategory.SCHEDULED_VIRTUAL.id,
        sourceId: String? = null,
        home: String = "Arsenal V",
        away: String = "Chelsea V",
        homeNorm: String = home.lowercase(),
        awayNorm: String = away.lowercase(),
        kickoffMs: Long? = baseTime,
        firstObsMs: Long = baseTime - 60_000L,
        lastObsMs: Long = baseTime + 120_000L,
        homeScore: Int? = 2,
        awayScore: Int? = 1,
        status: String = "COMPLETED",
        comp: String? = "Virtual Premier",
        ver: String = EventVerificationStatus.VERIFIED.name
    ) = CrossPlatformEventSnapshot(
        eventId = id,
        normalizedEventId = "norm-$id",
        platformId = platform,
        categoryId = category,
        sourceEventId = sourceId,
        homeTeamRaw = home,
        awayTeamRaw = away,
        homeTeamNormalized = homeNorm,
        awayTeamNormalized = awayNorm,
        competitionRaw = comp,
        competitionNormalized = comp?.lowercase(),
        scheduledKickoffMs = kickoffMs,
        sourcePublishedMs = null,
        firstObservedAtMs = firstObsMs,
        latestObservedAtMs = lastObsMs,
        dataRetrievalMs = lastObsMs + 5_000L,
        homeScore = homeScore,
        awayScore = awayScore,
        eventStatusRaw = status,
        eventStatusNormalized = status,
        verificationStatus = ver,
        observationCount = 2,
        acquisitionMethod = "MANUAL_IMPORT",
        sourceReference = "src-$id",
        rawPayload = "{}"
    )

    private fun historicalEvent(
        id: String,
        platform: String,
        category: String = VirtualCategory.SCHEDULED_VIRTUAL.id,
        sourceId: String? = null,
        home: String = "Arsenal V",
        away: String = "Chelsea V",
        kickoffMs: Long? = baseTime,
        firstObsMs: Long = baseTime - 60_000L,
        lastObsMs: Long = baseTime + 120_000L,
        homeScore: Int? = 2,
        awayScore: Int? = 1,
        status: String = "COMPLETED",
        ver: String = EventVerificationStatus.VERIFIED.name
    ) = HistoricalEventRecordEntity(
        historicalEventId = id,
        normalizedEventId = "norm-$id",
        platformId = platform,
        categoryId = category,
        sourceEventId = sourceId,
        homeTeamRaw = home,
        awayTeamRaw = away,
        homeTeamNormalized = home.lowercase(),
        awayTeamNormalized = away.lowercase(),
        competitionRaw = "Virtual Premier",
        competitionNormalized = "virtual premier",
        scheduledKickoffMs = kickoffMs,
        firstObservedAtMs = firstObsMs,
        latestObservedAtMs = lastObsMs,
        homeScore = homeScore,
        awayScore = awayScore,
        eventStatusRaw = status,
        eventStatusNormalized = status,
        verificationStatus = ver,
        acquisitionMethod = "MANUAL_IMPORT",
        sourceReference = "ref-$id",
        rawPayload = "{\"sourceId\":\"$sourceId\"}",
        rawPayloadSha256 = "sha-$id",
        observationCount = 2,
        archivedAtMs = lastObsMs + 1_000L
    )

    @Test
    fun `exact matching weighted candidate matching and false positive prevention work strictly`() {
        val aExact = snap("ev-a1", "sportybet", sourceId = "VFL-2026-88412", kickoffMs = baseTime)
        val bExact = snap("ev-b1", "betking", sourceId = "VFL-2026-88412", kickoffMs = baseTime + 30_000L)
        val exactRes = CrossPlatformMatchingEngine.evaluatePair(aExact, bExact)
        assertNotNull(exactRes)
        assertEquals(CrossPlatformMatchClassification.EXACT_MATCH, exactRes?.classification)

        // Weighted candidate without shared source ID
        val aWeighted = snap("ev-a2", "sportybet", sourceId = "SP-1001", kickoffMs = baseTime)
        val bWeighted = snap("ev-b2", "betking", sourceId = "BK-9902", kickoffMs = baseTime + 120_000L)
        val weightedRes = CrossPlatformMatchingEngine.evaluatePair(aWeighted, bWeighted)
        assertNotNull(weightedRes)
        assertTrue(
            weightedRes?.classification in setOf(
                CrossPlatformMatchClassification.HIGH_CONFIDENCE_CANDIDATE,
                CrossPlatformMatchClassification.MODERATE_CONFIDENCE_CANDIDATE
            )
        )

        // False positive 1: matching score alone with unrelated teams MUST NOT match
        val fpScoreA = snap("fp-1a", "sportybet", home = "Lions", away = "Tigers", homeScore = 2, awayScore = 1)
        val fpScoreB = snap("fp-1b", "betking", home = "Rockets", away = "Comets", homeScore = 2, awayScore = 1)
        assertNull(CrossPlatformMatchingEngine.evaluatePair(fpScoreA, fpScoreB))

        // False positive 2: matching team names alone with no EVENT_TIME and no ID MUST be capped below HIGH_CONFIDENCE
        val fpTeamsA = snap("fp-2a", "sportybet", sourceId = "SP-11", kickoffMs = null, comp = null, homeScore = null, awayScore = null)
        val fpTeamsB = snap("fp-2b", "betking", sourceId = "BK-22", kickoffMs = null, comp = null, homeScore = null, awayScore = null)
        val fpTeamsRes = CrossPlatformMatchingEngine.evaluatePair(fpTeamsA, fpTeamsB)
        if (fpTeamsRes != null) {
            assertTrue(fpTeamsRes.confidenceScore <= 0.58)
            assertTrue(fpTeamsRes.classification != CrossPlatformMatchClassification.EXACT_MATCH)
            assertTrue(fpTeamsRes.classification != CrossPlatformMatchClassification.HIGH_CONFIDENCE_CANDIDATE)
        }

        // False positive 3: identical ID with completely divergent teams forces manual review
        val fpIdConflictA = snap("fp-3a", "sportybet", sourceId = "VFL-COLLISION-1", home = "Madrid", away = "Sevilla")
        val fpIdConflictB = snap("fp-3b", "betking", sourceId = "VFL-COLLISION-1", home = "Napoli", away = "Roma")
        val conflictRes = CrossPlatformMatchingEngine.evaluatePair(fpIdConflictA, fpIdConflictB)
        assertNotNull(conflictRes)
        assertEquals(CrossPlatformMatchClassification.REQUIRES_MANUAL_REVIEW, conflictRes?.classification)
    }

    @Test
    fun `category isolation platform isolation and ambiguous match detection are enforced`() {
        // Cross-category MUST return null
        val sched = snap("cat-a", "sportybet", category = VirtualCategory.SCHEDULED_VIRTUAL.id, sourceId = "SAME-ID-999")
        val instant = snap("cat-b", "betking", category = VirtualCategory.INSTANT_VIRTUAL.id, sourceId = "SAME-ID-999")
        assertNull(CrossPlatformMatchingEngine.evaluatePair(sched, instant))

        // Same platform MUST return null
        val samePlatA = snap("plat-a", "sportybet", sourceId = "SAME-ID-888")
        val samePlatB = snap("plat-b", "sportybet", sourceId = "SAME-ID-888")
        assertNull(CrossPlatformMatchingEngine.evaluatePair(samePlatA, samePlatB))

        // Ambiguous: 1 SportyBet event matches 2 near-identical BetKing events within 0.12 margin
        val s1 = snap("amb-s1", "sportybet", kickoffMs = baseTime)
        val b1 = snap("amb-b1", "betking", sourceId = "BK-A1", kickoffMs = baseTime + 30_000L)
        val b2 = snap("amb-b2", "betking", sourceId = "BK-A2", kickoffMs = baseTime + 45_000L)
        val results = CrossPlatformMatchingEngine.evaluateAllPairs(listOf(s1, b1, b2))
        assertEquals(2, results.size)
        assertTrue(results.all { it.isAmbiguous })
        assertTrue(results.all { it.classification == CrossPlatformMatchClassification.REQUIRES_MANUAL_REVIEW })
    }

    @Test
    fun `discrepancy detection preserves both values without auto winner and sync separates timestamps`() {
        val evA = snap(
            id = "d-a",
            platform = "sportybet",
            home = "Arsenal V",
            away = "Chelsea V",
            kickoffMs = baseTime,
            firstObsMs = baseTime - 60_000L,
            lastObsMs = baseTime + 60_000L,
            homeScore = 2,
            awayScore = 1,
            status = "COMPLETED"
        )
        val evB = snap(
            id = "d-b",
            platform = "betking",
            home = "Arsenal Virtual",
            away = "Chelsea V",
            kickoffMs = baseTime + 6 * 60_000L,
            firstObsMs = baseTime + 7 * 60_000L,
            lastObsMs = baseTime + 9 * 60_000L,
            homeScore = 3,
            awayScore = 1,
            status = "COMPLETED"
        )

        val discs = CrossPlatformComparisonAndSyncEngine.compareEvents("exec-1", "cand-1", null, evA, evB, baseTime)
        val types = discs.map { it.discrepancyType }.toSet()
        assertTrue(types.contains(DiscrepancyType.FINAL_SCORE_DISCREPANCY.name))
        assertTrue(types.contains(DiscrepancyType.TEAM_NAME_DISCREPANCY.name))
        assertTrue(types.contains(DiscrepancyType.TIMESTAMP_DISCREPANCY.name))
        assertTrue(types.contains(DiscrepancyType.DELAYED_OBSERVATION.name))
        assertTrue(discs.first { it.discrepancyType == DiscrepancyType.FINAL_SCORE_DISCREPANCY.name }.evidenceSummary.contains("NOT automatically choose"))

        val sync = CrossPlatformComparisonAndSyncEngine.measureSynchronization("exec-1", "cand-1", null, evA, evB)
        assertEquals(baseTime, sync.eventTimeAMs)
        assertEquals(baseTime + 6 * 60_000L, sync.eventTimeBMs)
        assertNull(sync.sourcePublishedTimeAMs) // Never invented!
        assertNull(sync.sourcePublishedTimeBMs)
        assertEquals(8 * 60_000L, sync.firstObservedDeltaMs)
        assertFalse(sync.scoreSynchronized)
    }

    @Test
    fun `platform coverage distinguishes HTTP reachability from DATA_VERIFIED and avoids invented scores`() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = buildInMemoryDb(context)
        try {
            seedPlatformsAndCategories(db)
            val now = System.currentTimeMillis()
            db.connectionTestHistoryDao().insert(
                ConnectionTestHistoryEntity(
                    testId = "ct-1",
                    platformId = "betking",
                    testedMethod = "PERMITTED_WEB_OBSERVATION",
                    resultingStatus = PlatformConnectionStatus.HTTP_REACHABLE.name,
                    websiteReachable = true,
                    endpointReachable = true,
                    authSucceeded = false,
                    relevantDataRetrieved = false,
                    validationPassed = false,
                    httpCode = 200,
                    latencyMs = 110L,
                    contentHash = null,
                    extractedSampleCount = 0,
                    summaryMessage = "HTTP 200 OK only",
                    failureReason = null,
                    testedAtMs = now
                )
            )
            val assessments = CrossPlatformComparisonAndSyncEngine.assessPlatformCoverage(
                platforms = db.platformDao().getAll(),
                sourceConfigs = db.sourceConfigDao().getAll(),
                connectionTests = db.connectionTestHistoryDao().getRecent(50),
                historicalEvents = emptyList(),
                duplicates = emptyList(),
                candidates = emptyList(),
                discrepancies = emptyList(),
                nowMs = now
            )
            val betKing = assessments.first { it.platformId == "betking" }
            assertTrue(betKing.isHttpReachable)
            assertFalse(betKing.isDataVerified)
            assertEquals(PlatformCoverageTier.NO_DATA.name, betKing.coverageTier)
            assertNull(betKing.reliabilityScore) // Never invent reliability score with 0 events!

            val bet9ja = assessments.first { it.platformId == "bet9ja" }
            assertFalse(bet9ja.isConfigured)
            assertEquals(PlatformCoverageTier.NO_DATA.name, bet9ja.coverageTier)
            assertNull(bet9ja.reliabilityScore)
        } finally {
            db.close()
        }
    }

    @Test
    fun `coordinator scan RBAC manual review approval revocation audit preservation and CSV JSON reports work`() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = buildInMemoryDb(context)
        try {
            seedPlatformsAndCategories(db)
            db.historicalEventRecordDao().upsert(historicalEvent("h-sp-1", "sportybet", sourceId = "VFL-77881", homeScore = 2, awayScore = 1))
            db.historicalEventRecordDao().upsert(historicalEvent("h-bk-1", "betking", sourceId = "VFL-77881", homeScore = 3, awayScore = 1))

            val coord = CrossPlatformIntelligenceCoordinator(db)

            // READ_ONLY denied scan
            val roScan = coord.runCrossPlatformAnalysis(actorUid = "uid-ro", actorRole = UserRole.READ_ONLY)
            assertTrue(roScan.isFailure)
            assertTrue(roScan.exceptionOrNull() is SecurityException)

            // ANALYST executes scan -> finds exact match candidate + score discrepancy
            val exec = coord.runCrossPlatformAnalysis(actorUid = "uid-an", actorRole = UserRole.ANALYST).getOrThrow()
            assertEquals("COMPLETED", exec.executionStatus)
            assertEquals(1, exec.candidatesFound)
            assertTrue(exec.discrepanciesDetected >= 1)

            val candidate = db.crossPlatformMatchCandidateDao().getAll().first()
            assertEquals(MatchReviewStatus.PENDING_REVIEW.name, candidate.reviewStatus)

            // READ_ONLY cannot approve
            val roApprove = coord.submitReviewDecision(candidate.candidateId, ReviewDecisionAction.APPROVE, "Attempt", "uid-ro", UserRole.READ_ONLY)
            assertTrue(roApprove.isFailure)

            // ANALYST approves -> creates identity & preserves original Phase 4 source IDs untouched
            val approved = coord.submitReviewDecision(candidate.candidateId, ReviewDecisionAction.APPROVE, "Verified event ID & teams", "uid-an", UserRole.ANALYST).getOrThrow()
            assertEquals(MatchReviewStatus.APPROVED.name, approved.newState)
            assertNotNull(approved.identityId)
            val links = db.approvedIdentityRelationshipDao().getForIdentity(approved.identityId!!)
            assertEquals(2, links.size)
            assertTrue(links.all { it.sourceEventId == "VFL-77881" })
            assertEquals("VFL-77881", db.historicalEventRecordDao().getById("h-sp-1")?.sourceEventId)

            // ANALYST cannot revoke approved identity (Admin only)
            val analystRevoke = coord.submitReviewDecision(candidate.candidateId, ReviewDecisionAction.CORRECT_REVOKE, "Oops", "uid-an", UserRole.ANALYST)
            assertTrue(analystRevoke.isFailure)

            // ADMIN revokes -> prior decision preserved in append-only table!
            val revoked = coord.submitReviewDecision(candidate.candidateId, ReviewDecisionAction.CORRECT_REVOKE, "Mistaken pairing", "uid-admin", UserRole.ADMINISTRATOR).getOrThrow()
            assertEquals(MatchReviewStatus.REVOKED_CORRECTED.name, revoked.newState)
            val history = db.crossPlatformReviewDecisionDao().getForCandidate(candidate.candidateId)
            assertEquals(2, history.size) // Both approve & revoke preserved!

            // Cross-platform patterns report INSUFFICIENT_DATA on tiny dataset (n=2)
            val patterns = coord.computeCrossPlatformPatterns()
            assertTrue(patterns.any { it.status == "INSUFFICIENT_DATA" })

            // CSV & JSON reports with metadata, exclusions, limitations, and SHA-256 checksum
            val csvRep = coord.generateIntelligenceReport("CSV", actorUid = "uid-an", actorRole = UserRole.ANALYST).getOrThrow()
            assertEquals("CSV", csvRep.format)
            assertTrue(csvRep.contentPayload.contains("Limitations:"))
            assertTrue(csvRep.contentPayload.contains("COVERAGE"))
            assertEquals(64, csvRep.contentSha256.length)

            val jsonRep = coord.generateIntelligenceReport("JSON", actorUid = "uid-an", actorRole = UserRole.ANALYST).getOrThrow()
            assertEquals("JSON", jsonRep.format)
            assertTrue(jsonRep.contentPayload.contains("\"methodology\""))
            assertTrue(jsonRep.contentPayload.contains("\"limitations\""))
        } finally {
            db.close()
        }
    }

    @Test
    fun `command centre classifies and executes all phase 8 commands accurately`() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = buildInMemoryDb(context)
        try {
            seedPlatformsAndCategories(db)
            val platforms = db.platformDao().getAll()

            val expectedRoutes = mapOf(
                "Compare corresponding events across platforms" to CommandOperationType.CROSS_PLATFORM_EVENT_COMPARE,
                "Find events appearing on multiple platforms" to CommandOperationType.CROSS_PLATFORM_MULTI_EVENTS,
                "Show unresolved cross-platform event matches" to CommandOperationType.CROSS_PLATFORM_UNRESOLVED_MATCHES,
                "Identify conflicting scores across platforms" to CommandOperationType.CROSS_PLATFORM_SCORE_CONFLICTS,
                "Compare SportyBet and BetKing event coverage" to CommandOperationType.CROSS_PLATFORM_COVERAGE_REPORT,
                "Show platform observation synchronization" to CommandOperationType.CROSS_PLATFORM_SYNC_ANALYSIS,
                "Analyse cross-platform event discrepancies" to CommandOperationType.CROSS_PLATFORM_DISCREPANCIES,
                "Show cross-platform data reliability" to CommandOperationType.CROSS_PLATFORM_RELIABILITY_REPORT,
                "Generate a cross-platform intelligence report" to CommandOperationType.CROSS_PLATFORM_GENERATE_REPORT
            )
            for ((cmd, expectedOp) in expectedRoutes) {
                val parsed = CommandSafetyPipeline.parseAndClassify(cmd, platforms)
                assertEquals("Wrong route for '$cmd'", expectedOp, parsed.operationType)
            }

            val noOpVault = object : CredentialVault {
                override fun storeSecret(alias: String, secret: String) {}
                override fun hasSecret(alias: String): Boolean = false
                override fun buildAuthHeader(alias: String, scheme: com.example.data.model.AuthScheme, headerName: String): Pair<String, String>? = null
                override fun clearSecret(alias: String) {}
                override fun isHardwareKeystoreBacked(): Boolean = false
            }
            val noOpSched = object : AcquisitionScheduler {
                override suspend fun schedulePeriodicPlatformCheck(platformId: String, intervalMinutes: Int, sessionId: String?, verifyData: Boolean): String = "noop"
                override suspend fun enqueueImmediatePlatformCheck(platformId: String, sessionId: String?, verifyData: Boolean): String = "noop"
                override fun cancelPlatformWork(platformId: String) {}
            }
            val coord = CrossPlatformIntelligenceCoordinator(db)
            val mgr = ExecutionManager(
                db = db,
                acquisitionCoordinator = OmegaAcquisitionCoordinator(db, PlatformConnectorTester(), noOpVault, noOpSched, SourceUrlValidator()),
                patternEngine = PatternIntelligenceEngine(db),
                statisticalEngine = StatisticalIntelligenceEngine(db),
                schedulerService = OperationalSchedulerService(db, NoOpOperationalWorkDispatcher),
                workDispatcher = NoOpOperationalWorkDispatcher,
                crossPlatformCoordinator = coord
            )

            val runOutcome = mgr.submitCommand("Compare corresponding events across platforms", "uid-an", UserRole.ANALYST)
            assertEquals("EXECUTED", runOutcome.executionStatus)
            assertTrue(runOutcome.resultSummary.contains("INSUFFICIENT_DATA"))

            val covOutcome = mgr.submitCommand("Compare SportyBet and BetKing event coverage", "uid-ro", UserRole.READ_ONLY)
            assertEquals("EXECUTED", covOutcome.executionStatus)
            assertTrue(covOutcome.resultSummary.contains("NO_DATA"))

            val repOutcome = mgr.submitCommand("Generate a cross-platform intelligence report", "uid-an", UserRole.ANALYST)
            assertEquals("EXECUTED", repOutcome.executionStatus)
            assertTrue(repOutcome.resultSummary.contains("Generated Cross-Platform Report"))
        } finally {
            db.close()
        }
    }

    @Test
    fun `migration 8 to 9 creates all 10 phase 8 tables non destructively`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val dbName = "test_mig_8_9_${UUID.randomUUID().toString().take(6)}.db"
        val dbFile = context.getDatabasePath(dbName)
        dbFile.parentFile?.mkdirs()

        try {
            val helper = FrameworkSQLiteOpenHelperFactory().create(
                androidx.sqlite.db.SupportSQLiteOpenHelper.Configuration.builder(context)
                    .name(dbName)
                    .callback(object : androidx.sqlite.db.SupportSQLiteOpenHelper.Callback(8) {
                        override fun onCreate(db: SupportSQLiteDatabase) {
                            db.execSQL("CREATE TABLE IF NOT EXISTS `schema_migrations` (`migration_version` INTEGER NOT NULL, `description` TEXT NOT NULL, `applied_at_ms` INTEGER NOT NULL, `checksum` TEXT NOT NULL, PRIMARY KEY(`migration_version`))")
                            db.execSQL("CREATE TABLE IF NOT EXISTS `virtual_categories` (`category_id` TEXT NOT NULL, `display_name` TEXT NOT NULL, `description` TEXT NOT NULL, `created_at_ms` INTEGER NOT NULL, PRIMARY KEY(`category_id`))")
                            db.execSQL("CREATE TABLE IF NOT EXISTS `platforms` (`platform_id` TEXT NOT NULL, `name` TEXT NOT NULL, `connection_status` TEXT NOT NULL, `integration_type` TEXT NOT NULL, `endpoint_url` TEXT NOT NULL, `monitoring_enabled` INTEGER NOT NULL, `monitoring_status` TEXT NOT NULL, `data_availability` TEXT NOT NULL, `data_quality_score` INTEGER NOT NULL, `events_observed_count` INTEGER NOT NULL, `category_coverage` TEXT NOT NULL, `last_successful_observation_ms` INTEGER, `last_attempted_observation_ms` INTEGER, `latest_error` TEXT, `error_history` TEXT NOT NULL, `updated_at_ms` INTEGER NOT NULL, `platform_category` TEXT NOT NULL, `is_enabled` INTEGER NOT NULL, `last_reachability_check_ms` INTEGER, `reliability_score` INTEGER NOT NULL, PRIMARY KEY(`platform_id`))")
                            db.execSQL("INSERT INTO `schema_migrations` VALUES (8, 'Phase 7', 1000, 'omega-v8-phase7-command-operations')")
                            db.execSQL("INSERT INTO `platforms` (`platform_id`, `name`, `connection_status`, `integration_type`, `endpoint_url`, `monitoring_enabled`, `monitoring_status`, `data_availability`, `data_quality_score`, `events_observed_count`, `category_coverage`, `error_history`, `updated_at_ms`, `platform_category`, `is_enabled`, `reliability_score`) VALUES ('sportybet', 'SportyBet', 'NOT_CONFIGURED', 'MANUAL_IMPORT', '', 0, 'IDLE', 'NONE', 0, 0, 'All', '', 1000, 'SPORTSBOOK_VIRTUAL_HUB', 1, 0)")
                        }
                        override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) {}
                    }).build()
            )
            val sdb = helper.writableDatabase
            OmegaDatabase.MIGRATION_8_9.migrate(sdb)

            val expectedTables = listOf(
                "cross_platform_event_identities",
                "cross_platform_match_candidates",
                "approved_identity_relationships",
                "cross_platform_match_evidence",
                "cross_platform_comparison_executions",
                "event_discrepancy_records",
                "observation_synchronization_measurements",
                "platform_coverage_assessments",
                "cross_platform_review_decisions",
                "cross_platform_intelligence_reports"
            )
            for (table in expectedTables) {
                val c = sdb.query("SELECT name FROM sqlite_master WHERE type='table' AND name='$table'")
                assertTrue("Missing table $table after MIGRATION_8_9", c.moveToFirst())
                c.close()
            }
            val preserved = sdb.query("SELECT COUNT(*) FROM `platforms` WHERE `platform_id`='sportybet'")
            assertTrue(preserved.moveToFirst())
            assertEquals(1, preserved.getInt(0))
            preserved.close()
            val reg = sdb.query("SELECT COUNT(*) FROM `schema_migrations` WHERE `migration_version`=9")
            assertTrue(reg.moveToFirst())
            assertEquals(1, reg.getInt(0))
            reg.close()
            helper.close()
        } finally {
            File(dbFile.path).delete()
        }
    }

    @Test
    fun `cross platform intelligence screen renders all 9 tabs and honest empty states`() {
        composeRule.setContent {
            OmegaSpyTheme {
                CrossPlatformIntelligenceScreen(
                    metrics = CrossPlatformOverviewMetrics(registeredPlatforms = 4),
                    platforms = listOf(
                        PlatformEntity("sportybet", "SportyBet", PlatformConnectionStatus.NOT_CONFIGURED.name, "MANUAL_IMPORT", dataAvailability = "NO_DATA")
                    ),
                    historicalEvents = emptyList(),
                    identities = emptyList(),
                    candidates = emptyList(),
                    discrepancies = emptyList(),
                    syncMeasurements = emptyList(),
                    coverageAssessments = emptyList(),
                    reviewDecisions = emptyList(),
                    patterns = emptyList(),
                    reports = emptyList(),
                    networkGraph = NetworkGraphSnapshot(emptyList(), emptyList(), 0, 0, 0),
                    currentUserRole = UserRole.ANALYST
                )
            }
        }

        composeRule.onNodeWithTag("cross_platform_intelligence_screen").assertIsDisplayed()
        composeRule.onNodeWithText("Cross-Platform Intelligence").assertIsDisplayed()
        composeRule.onNodeWithText("SOURCES UNCONFIGURED / NO VERIFIED LIVE DATA").assertIsDisplayed()
        composeRule.onNodeWithTag("cp_network_graph_card").performScrollTo().assertIsDisplayed()

        composeRule.onNodeWithTag("cp_tab_coverage").performScrollTo().performClick()
        composeRule.onNodeWithText("Coverage & Reliability Methodology").assertIsDisplayed()

        listOf("matching", "review", "comparison", "sync", "discrepancies", "patterns").forEach { tab ->
            composeRule.onNodeWithTag("cp_tab_$tab").performScrollTo().performClick()
            composeRule.waitForIdle()
        }

        composeRule.onNodeWithTag("cp_tab_reports").performScrollTo().performClick()
        composeRule.onNodeWithTag("cp_generate_csv_btn").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("cp_generate_json_btn").performScrollTo().assertIsDisplayed()
    }
}
