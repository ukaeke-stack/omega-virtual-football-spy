package com.example

import android.content.Context
import androidx.room.Room
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import com.example.data.domain.OmegaCommandProcessor
import com.example.data.local.HistoricalEventRecordEntity
import com.example.data.local.OmegaDatabase
import com.example.data.local.PlatformEntity
import com.example.data.model.CommandExecutionStatus
import com.example.data.model.PlatformConnectionStatus
import com.example.data.model.VirtualCategory
import com.example.data.phase5.AnomalyDetector
import com.example.data.phase5.CrossPlatformAnalyzer
import com.example.data.phase5.PatternConfidenceClassification
import com.example.data.phase5.PatternIntelligenceEngine
import com.example.data.phase5.ScoreDistributionAnalyzer
import com.example.data.phase5.SequenceStreakAnalyzer
import com.example.data.phase5.TeamPatternAnalyzer
import com.example.data.phase5.TemporalPatternAnalyzer
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * NOTE: All fixture events in this test class are SYNTHETIC TEST DATA
 * created exclusively to verify Phase 5 Pattern Intelligence logic and
 * Room schema v5 -> v6 migration invariants.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class Phase5PatternIntelligenceTest {

    private fun syntheticEvent(
        id: String,
        platformId: String = "sportybet",
        categoryId: String = VirtualCategory.SCHEDULED_VIRTUAL.id,
        home: String = "arsenal",
        away: String = "chelsea",
        homeScore: Int? = 2,
        awayScore: Int? = 1,
        verificationStatus: String = "VERIFIED",
        observedAtMs: Long = 1_775_000_000_000L,
        kickoffMs: Long? = 1_775_000_000_000L,
        normalizedEventId: String = "norm-$id",
        archivedAtMs: Long = observedAtMs,
        eventStatusNormalized: String = "FINISHED"
    ) = HistoricalEventRecordEntity(
        historicalEventId = id,
        normalizedEventId = normalizedEventId,
        platformId = platformId,
        categoryId = categoryId,
        sourceEventId = "src-$id",
        homeTeamRaw = home.replaceFirstChar { it.uppercase() },
        awayTeamRaw = away.replaceFirstChar { it.uppercase() },
        homeTeamNormalized = home,
        awayTeamNormalized = away,
        competitionRaw = "Synthetic Virtual League",
        competitionNormalized = "synthetic virtual league",
        scheduledKickoffMs = kickoffMs,
        firstObservedAtMs = observedAtMs,
        latestObservedAtMs = observedAtMs + 60_000L,
        homeScore = homeScore,
        awayScore = awayScore,
        eventStatusRaw = "FT",
        eventStatusNormalized = eventStatusNormalized,
        verificationStatus = verificationStatus,
        acquisitionMethod = "MANUAL_IMPORT",
        sourceReference = "synthetic://test-fixture",
        rawPayload = """{"synthetic":true,"id":"$id"}""",
        rawPayloadSha256 = "0".repeat(64),
        observationCount = 1,
        archivedAtMs = archivedAtMs
    )

    @Test
    fun `score distribution calculates exact counts percentages outcomes and over under accurately`() {
        val events = listOf(
            syntheticEvent("1", homeScore = 2, awayScore = 1), // H, O2.5
            syntheticEvent("2", homeScore = 2, awayScore = 1), // H, O2.5
            syntheticEvent("3", homeScore = 1, awayScore = 1), // D, U2.5
            syntheticEvent("4", homeScore = 0, awayScore = 2)  // A, U2.5
        )
        val dist = ScoreDistributionAnalyzer.computeDistribution(events, "sportybet", VirtualCategory.SCHEDULED_VIRTUAL.id)
        assertEquals(4, dist.totalMatches)
        assertEquals(2, dist.exactScoreCounts["2-1"])
        assertEquals(50.0, dist.exactScorePercentages["2-1"] ?: 0.0, 0.01)
        assertEquals(2, dist.homeWinsCount)
        assertEquals(1, dist.drawsCount)
        assertEquals(1, dist.awayWinsCount)
        assertEquals(2, dist.over25Count)
        assertEquals(2, dist.under25Count)
    }

    @Test
    fun `team profiles and head to head isolate platforms and categories strictly`() {
        val events = listOf(
            syntheticEvent("1", platformId = "sportybet", categoryId = "scheduled_virtual", home = "arsenal", away = "chelsea", homeScore = 2, awayScore = 0),
            syntheticEvent("2", platformId = "sportybet", categoryId = "scheduled_virtual", home = "chelsea", away = "arsenal", homeScore = 1, awayScore = 1),
            syntheticEvent("3", platformId = "betking", categoryId = "scheduled_virtual", home = "arsenal", away = "chelsea", homeScore = 0, awayScore = 3),
            syntheticEvent("4", platformId = "sportybet", categoryId = "instant_virtual", home = "arsenal", away = "chelsea", homeScore = 4, awayScore = 4)
        )
        val profiles = TeamPatternAnalyzer.generateTeamProfiles(events, 1000L)
        val sportyArsenalSched = profiles.first { it.platformId == "sportybet" && it.categoryId == "scheduled_virtual" && it.teamNormalized == "arsenal" }
        assertEquals(2, sportyArsenalSched.totalEventsRecorded)
        assertEquals(1, sportyArsenalSched.wins)
        assertEquals(1, sportyArsenalSched.draws)
        assertEquals(0, sportyArsenalSched.losses)
        assertEquals(3, sportyArsenalSched.goalsScored)
        assertEquals(1, sportyArsenalSched.goalsConceded)

        val h2h = TeamPatternAnalyzer.generateHeadToHeadSummaries(events, 1000L)
        assertEquals(3, h2h.size) // sporty-sched, betking-sched, sporty-instant kept separate
    }

    @Test
    fun `sequence and streak analyzer detects consecutive wins draws over 2_5 and repeated scorelines`() {
        val base = 1_775_000_000_000L
        val events = listOf(
            syntheticEvent("1", homeScore = 2, awayScore = 1, observedAtMs = base + 1000, kickoffMs = base + 1000),
            syntheticEvent("2", homeScore = 2, awayScore = 1, observedAtMs = base + 2000, kickoffMs = base + 2000),
            syntheticEvent("3", homeScore = 3, awayScore = 0, observedAtMs = base + 3000, kickoffMs = base + 3000),
            syntheticEvent("4", homeScore = 1, awayScore = 1, observedAtMs = base + 4000, kickoffMs = base + 4000),
            syntheticEvent("5", homeScore = 0, awayScore = 0, observedAtMs = base + 5000, kickoffMs = base + 5000)
        )
        val (seqs, _) = SequenceStreakAnalyzer.discoverSequences(events, "sportybet", "scheduled_virtual", "exec-1", base)
        assertEquals(3, seqs.first { it.sequenceType == "CONSECUTIVE_HOME_WINS" }.sequenceLength)
        assertEquals(2, seqs.first { it.sequenceType == "CONSECUTIVE_DRAWS" }.sequenceLength)
        assertEquals(3, seqs.first { it.sequenceType == "HIGH_SCORING_RUN" }.sequenceLength)
        val repSeq = seqs.first { it.sequenceType == "REPEATED_SCORELINE" }
        assertEquals(2, repSeq.sequenceLength)
        assertEquals("[\"1\",\"2\"]", repSeq.eventIdsJson)
        assertTrue(seqs.all { it.nonPredictiveDisclaimer.contains("do not establish future outcomes") })
    }

    @Test
    fun `temporal analyzer labels observation timestamp substitution explicitly`() {
        val base = 1_775_000_000_000L
        val events = (1..5).map { i ->
            syntheticEvent("t$i", observedAtMs = base + i * 3600_000L, kickoffMs = if (i <= 2) base + i * 3600_000L else null)
        }
        val patterns = TemporalPatternAnalyzer.analyzeTemporalPatterns(events, "sportybet", "scheduled_virtual", "exec-t", base)
        assertEquals(1, patterns.size)
        assertTrue(patterns.first().verificationCoverage.contains("substituted for 3 events"))
    }

    @Test
    fun `cross platform analyzer flags insufficient evidence below threshold of 10 each`() {
        val a = (1..5).map { syntheticEvent("a$it", platformId = "sportybet") }
        val b = (1..5).map { syntheticEvent("b$it", platformId = "betking") }
        val (insufficient, patLow) = CrossPlatformAnalyzer.comparePlatforms("sportybet", "betking", "scheduled_virtual", a, b, "e1", 1000L)
        assertFalse(insufficient.hasSufficientEvidence)
        assertEquals("INSUFFICIENT_DATA", patLow?.confidenceClassification)

        val aFull = (1..12).map { syntheticEvent("af$it", platformId = "sportybet", homeScore = 2, awayScore = 0) }
        val bFull = (1..12).map { syntheticEvent("bf$it", platformId = "betking", homeScore = 1, awayScore = 1) }
        val (sufficient, _) = CrossPlatformAnalyzer.comparePlatforms("sportybet", "betking", "scheduled_virtual", aFull, bFull, "e2", 1000L)
        assertTrue(sufficient.hasSufficientEvidence)
        assertTrue(sufficient.comparisonSummary.contains("SPORTYBET"))
    }

    @Test
    fun `confidence classification reflects sample size and verification coverage`() {
        assertEquals(PatternConfidenceClassification.INSUFFICIENT_DATA, PatternConfidenceClassification.evaluate(9, 100.0))
        assertEquals(PatternConfidenceClassification.LOW, PatternConfidenceClassification.evaluate(10, 100.0))
        assertEquals(PatternConfidenceClassification.MODERATE, PatternConfidenceClassification.evaluate(35, 100.0))
        assertEquals(PatternConfidenceClassification.HIGH, PatternConfidenceClassification.evaluate(120, 95.0))
        assertEquals(PatternConfidenceClassification.MODERATE, PatternConfidenceClassification.evaluate(120, 75.0))
    }

    @Test
    fun `anomaly detector flags extreme margin high goals and scoreline frequency clusters with rules`() {
        val events = mutableListOf<HistoricalEventRecordEntity>()
        events.add(syntheticEvent("m1", homeScore = 6, awayScore = 0)) // diff=6, tot=6
        events.add(syntheticEvent("m2", homeScore = 4, awayScore = 4)) // tot=8
        repeat(15) { i ->
            events.add(syntheticEvent("c$i", platformId = "bet9ja", homeScore = 1, awayScore = 0))
        }
        val anomalies = AnomalyDetector.detectAnomalies(events, 1000L)
        assertTrue(anomalies.any { it.anomalyType == "EXTREME_GOAL_DIFFERENCE" && it.detectionRule.contains(">=") })
        assertTrue(anomalies.any { it.anomalyType == "HIGH_TOTAL_GOALS_OUTLIER" })
        assertTrue(anomalies.any { it.anomalyType == "UNUSUAL_SCORELINE_FREQUENCY" && it.platformId == "bet9ja" })
    }

    @Test
    fun `engine excludes rejected missing-score duplicates and handles incremental runs offline`() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.inMemoryDatabaseBuilder(context, OmegaDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        try {
            OmegaDatabase.seedDayZero(db.openHelper.writableDatabase)

            val now = System.currentTimeMillis()
            val dao = db.historicalEventRecordDao()
            dao.upsert(syntheticEvent("e1", homeScore = 2, awayScore = 1, observedAtMs = now - 5000, archivedAtMs = now - 5000))
            dao.upsert(syntheticEvent("e2", homeScore = 1, awayScore = 1, observedAtMs = now - 4000, archivedAtMs = now - 4000))
            dao.upsert(syntheticEvent("e3", homeScore = 0, awayScore = 1, observedAtMs = now - 3000, archivedAtMs = now - 3000))
            // Duplicate normalizedEventId of e1
            dao.upsert(syntheticEvent("e1-dup", normalizedEventId = "norm-e1", homeScore = 2, awayScore = 1, observedAtMs = now - 2500, archivedAtMs = now - 2500))
            // Rejected event
            dao.upsert(syntheticEvent("e-rej", verificationStatus = "REJECTED", observedAtMs = now - 2000, archivedAtMs = now - 2000))
            // Missing score event
            dao.upsert(syntheticEvent("e-miss", homeScore = null, awayScore = null, observedAtMs = now - 1000, archivedAtMs = now - 1000))

            val engine = PatternIntelligenceEngine(db)
            val fullRun = engine.runAnalysis(scopeType = "FULL_VAULT").getOrThrow()
            assertEquals(6, fullRun.recordsExamined)
            assertEquals(3, fullRun.recordsEligible)
            assertEquals(3, fullRun.recordsExcluded)
            assertTrue(fullRun.exclusionBreakdownJson.contains("\"duplicate_event\":1"))
            assertTrue(fullRun.exclusionBreakdownJson.contains("\"unverified\":1"))
            assertTrue(fullRun.exclusionBreakdownJson.contains("\"missing_score\":1"))
            assertTrue(db.patternDiscoveryDao().count() > 0)
            assertTrue(db.patternEvidenceDao().count() > 0)
            assertTrue(db.patternObservationDao().count() > 0)

            // Incremental run before adding new records examines 0 new eligible records
            val incEmpty = engine.runAnalysis(scopeType = "INCREMENTAL").getOrThrow()
            assertEquals(0, incEmpty.recordsEligible)

            // Add 1 fresh archived record after completion timestamp
            val futureMs = System.currentTimeMillis() + 5000L
            dao.upsert(syntheticEvent("e-new", homeScore = 3, awayScore = 2, observedAtMs = futureMs, archivedAtMs = futureMs))
            val incOne = engine.runAnalysis(scopeType = "INCREMENTAL").getOrThrow()
            assertEquals(1, incOne.recordsEligible)
        } finally {
            db.close()
        }
    }

    @Test
    fun `migration 5 to 6 creates all eight Phase 5 tables and preserves schema_migrations`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val dbName = "migration_test_v5_v6.db"
        context.deleteDatabase(dbName)
        val config = SupportSQLiteOpenHelper.Configuration.builder(context)
            .name(dbName)
            .callback(object : SupportSQLiteOpenHelper.Callback(5) {
                override fun onCreate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
                    db.execSQL("CREATE TABLE IF NOT EXISTS `schema_migrations` (`migration_version` INTEGER NOT NULL PRIMARY KEY, `description` TEXT NOT NULL, `applied_at_ms` INTEGER NOT NULL, `checksum` TEXT NOT NULL)")
                    db.execSQL("CREATE TABLE IF NOT EXISTS `historical_event_records` (`historical_event_id` TEXT NOT NULL PRIMARY KEY)")
                    db.execSQL("INSERT INTO `historical_event_records` VALUES ('preserved-evt-1')")
                }
                override fun onUpgrade(db: androidx.sqlite.db.SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
            }).build()
        val helper = FrameworkSQLiteOpenHelperFactory().create(config)
        val v5Db = helper.writableDatabase
        OmegaDatabase.MIGRATION_5_6.migrate(v5Db)

        val expectedTables = listOf(
            "pattern_discoveries",
            "pattern_observations",
            "pattern_evidence",
            "team_intelligence_profiles",
            "head_to_head_summaries",
            "sequence_discoveries",
            "anomaly_records",
            "analysis_execution_history"
        )
        expectedTables.forEach { table ->
            val c = v5Db.query("SELECT name FROM sqlite_master WHERE type='table' AND name='$table'")
            assertTrue("Expected $table to exist after MIGRATION_5_6", c.moveToFirst())
            c.close()
        }

        val preserved = v5Db.query("SELECT historical_event_id FROM historical_event_records WHERE historical_event_id = 'preserved-evt-1'")
        assertTrue(preserved.moveToFirst())
        preserved.close()

        val mig = v5Db.query("SELECT checksum FROM schema_migrations WHERE migration_version = 6")
        assertTrue(mig.moveToFirst())
        assertEquals("omega-v6-phase5-pattern-intelligence", mig.getString(0))
        mig.close()

        v5Db.close()
        context.deleteDatabase(dbName)
    }

    @Test
    fun `command processor routes Phase 5 natural language commands accurately`() {
        val platforms = listOf(
            PlatformEntity("sportybet", "SportyBet", PlatformConnectionStatus.NOT_CONFIGURED.name, "MANUAL"),
            PlatformEntity("betking", "BetKing", PlatformConnectionStatus.NOT_CONFIGURED.name, "MANUAL")
        )
        val dist = OmegaCommandProcessor.evaluate("Analyse the historical score distributions", platforms, 0, 0, 0, emptyList(), 0, vaultEventsTotal = 20, patternsCount = 5)
        assertEquals(CommandExecutionStatus.EXECUTED, dist.executionStatus)
        assertEquals("SCORE_DISTRIBUTION_QUERY", dist.interpretedIntent)

        val cmp = OmegaCommandProcessor.evaluate("Compare SportyBet and BetKing patterns", platforms, 0, 0, 0, emptyList(), 0)
        assertEquals(CommandExecutionStatus.EXECUTED, cmp.executionStatus)
        assertEquals("CROSS_PLATFORM_COMPARISON", cmp.interpretedIntent)

        val anom = OmegaCommandProcessor.evaluate("Identify unusual score distributions", platforms, 0, 0, 0, emptyList(), 0, anomaliesCount = 3)
        assertEquals(CommandExecutionStatus.EXECUTED, anom.executionStatus)
        assertEquals("ANOMALY_DETECTION_QUERY", anom.interpretedIntent)

        val seq = OmegaCommandProcessor.evaluate("Find repeated score sequences", platforms, 0, 0, 0, emptyList(), 0, sequencesCount = 4)
        assertEquals(CommandExecutionStatus.EXECUTED, seq.executionStatus)
        assertEquals("SEQUENCE_STREAK_QUERY", seq.interpretedIntent)

        val ef = OmegaCommandProcessor.evaluate("Analyse eFootball history", platforms, 0, 0, 0, emptyList(), 0, vaultEventsTotal = 8, patternsCount = 2)
        assertEquals(CommandExecutionStatus.EXECUTED, ef.executionStatus)
        assertEquals(VirtualCategory.E_FOOTBALL.displayName, ef.targetCategory)
    }

    @Test
    fun `engine excludes conflicting and non-final events and computes honest verification coverage`() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.inMemoryDatabaseBuilder(context, OmegaDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        try {
            OmegaDatabase.seedDayZero(db.openHelper.writableDatabase)
            val now = System.currentTimeMillis()
            val dao = db.historicalEventRecordDao()

            dao.upsert(syntheticEvent("v1", verificationStatus = "VERIFIED", observedAtMs = now - 6000))
            dao.upsert(syntheticEvent("v2", verificationStatus = "PARTIALLY_VERIFIED", observedAtMs = now - 5000))
            dao.upsert(syntheticEvent("v-conf", verificationStatus = "CONFLICTING", observedAtMs = now - 4000))
            dao.upsert(syntheticEvent("v-rev", verificationStatus = "REQUIRES_REVIEW", observedAtMs = now - 3000))
            dao.upsert(syntheticEvent("v-live", verificationStatus = "VERIFIED", eventStatusNormalized = "LIVE", observedAtMs = now - 2000))

            val run = PatternIntelligenceEngine(db).runAnalysis(scopeType = "FULL_VAULT").getOrThrow()
            assertEquals(5, run.recordsExamined)
            assertEquals(2, run.recordsEligible)
            assertEquals(3, run.recordsExcluded)

            val patterns = db.patternDiscoveryDao().getAll()
            val scorePat = patterns.first { it.patternCategory == "SCORE_DISTRIBUTION" }
            assertTrue("Expected non-100% label in '${scorePat.verificationCoverage}'", scorePat.verificationCoverage.contains("50.0% verified"))
        } finally {
            db.close()
        }
    }
}
