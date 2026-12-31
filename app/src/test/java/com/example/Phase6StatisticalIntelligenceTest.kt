package com.example

import android.content.Context
import androidx.room.Room
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import com.example.data.domain.OmegaCommandProcessor
import com.example.data.local.HistoricalEventRecordEntity
import com.example.data.local.OmegaDatabase
import com.example.data.local.PlatformEntity
import com.example.data.model.CommandExecutionStatus
import com.example.data.model.PlatformConnectionStatus
import com.example.data.model.UserRole
import com.example.data.model.VirtualCategory
import com.example.data.phase6.BayesianStatsAnalyzer
import com.example.data.phase6.CrossPlatformStatsAnalyzer
import com.example.data.phase6.DistributionStatsAnalyzer
import com.example.data.phase6.MonteCarloStatsSimulator
import com.example.data.phase6.StatisticalAnomalyAnalyzer
import com.example.data.phase6.StatisticalConfig
import com.example.data.phase6.StatisticalIntelligenceEngine
import com.example.data.phase6.StatisticalMath
import com.example.data.phase6.StatisticalReliability
import com.example.data.phase6.TemporalStatsAnalyzer
import com.example.data.phase6.TransitionStatsAnalyzer
import kotlinx.coroutines.test.runTest
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * All event records constructed in this test suite are EXPLICITLY SYNTHETIC unit-test fixtures.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class Phase6StatisticalIntelligenceTest {

    private fun syntheticMatch(
        id: String,
        platformId: String = "sportybet",
        categoryId: String = VirtualCategory.SCHEDULED_VIRTUAL.id,
        normalizedEventId: String = "norm-$id",
        homeScore: Int? = 1,
        awayScore: Int? = 1,
        status: String = "COMPLETED",
        verificationStatus: String = "VERIFIED",
        kickoffMs: Long? = 1_775_000_000_000L,
        observedAtMs: Long = 1_775_000_000_000L
    ) = HistoricalEventRecordEntity(
        historicalEventId = id,
        normalizedEventId = normalizedEventId,
        platformId = platformId,
        categoryId = categoryId,
        sourceEventId = "src-$id",
        homeTeamRaw = "Synthetic Home",
        awayTeamRaw = "Synthetic Away",
        homeTeamNormalized = "synthetic home",
        awayTeamNormalized = "synthetic away",
        competitionRaw = "Synthetic Cup",
        competitionNormalized = "synthetic cup",
        scheduledKickoffMs = kickoffMs,
        firstObservedAtMs = observedAtMs,
        latestObservedAtMs = observedAtMs,
        homeScore = homeScore,
        awayScore = awayScore,
        eventStatusRaw = status,
        eventStatusNormalized = status,
        verificationStatus = verificationStatus,
        acquisitionMethod = "MANUAL_IMPORT",
        sourceReference = "synthetic://phase6-test",
        rawPayload = """{"synthetic":true,"id":"$id"}""",
        rawPayloadSha256 = "hash-$id",
        observationCount = 1,
        archivedAtMs = observedAtMs.coerceAtLeast(1_000L)
    )

    @Test
    fun `statistical math and distribution analyzer compute exact descriptive statistics`() {
        val vals = listOf(1.0, 2.0, 2.0, 3.0, 4.0, 6.0)
        assertEquals(3.0, StatisticalMath.mean(vals), 1e-6)
        assertEquals(2.5, StatisticalMath.median(vals.sorted()), 1e-6)
        assertEquals(3.2, StatisticalMath.sampleVariance(vals), 1e-6)
        assertEquals(kotlin.math.sqrt(3.2), StatisticalMath.stdDev(vals), 1e-6)
        assertEquals(2.0, StatisticalMath.percentile(vals.sorted(), 25.0), 1e-6)
        assertEquals(3.75, StatisticalMath.percentile(vals.sorted(), 75.0), 1e-6)

        val events = listOf(
            syntheticMatch("m1", homeScore = 1, awayScore = 0), // tot 1
            syntheticMatch("m2", homeScore = 1, awayScore = 1), // tot 2
            syntheticMatch("m3", homeScore = 2, awayScore = 0), // tot 2
            syntheticMatch("m4", homeScore = 2, awayScore = 1), // tot 3
            syntheticMatch("m5", homeScore = 2, awayScore = 2), // tot 4
            syntheticMatch("m6", homeScore = 4, awayScore = 2)  // tot 6
        )
        val dists = DistributionStatsAnalyzer.analyzeAllMetrics(
            executionId = "e1",
            platformScope = "sportybet",
            categoryId = VirtualCategory.SCHEDULED_VIRTUAL.id,
            events = events,
            missingRatePct = 0.0,
            verifiedCoveragePct = 100.0,
            config = StatisticalConfig(),
            computedAtMs = 1000L
        )
        val totalDist = dists.first { it.metricName == "TOTAL_GOALS" }
        assertEquals(6, totalDist.sampleSize)
        assertEquals(3.0, totalDist.meanValue, 1e-4)
        assertEquals(2.5, totalDist.medianValue, 1e-4)
        assertEquals("2", totalDist.modeLabel)
        assertEquals(3.2, totalDist.varianceValue, 1e-4)
        assertEquals(1.75, totalDist.iqrValue, 1e-4)
        assertEquals("INSUFFICIENT_DATA", totalDist.reliabilityRating)
    }

    @Test
    fun `bayesian analyzer separates observed frequency from posterior and reports sensitivity`() {
        val events = (1..20).map { i ->
            syntheticMatch("b$i", homeScore = if (i <= 12) 2 else 0, awayScore = if (i <= 12) 1 else 1)
        }
        val cfg = StatisticalConfig(priorLabel = "UNIFORM_BETA_1_1", priorAlpha = 1.0, priorBeta = 1.0)
        val res = BayesianStatsAnalyzer.analyzeOutcomes(
            "exec-b", "sportybet", VirtualCategory.SCHEDULED_VIRTUAL.id,
            events, 0.0, 100.0, cfg, 2000L
        )
        val hw = res.first { it.eventOutcomeKey == "HOME_WIN" }
        assertEquals(12, hw.observedSuccesses)
        assertEquals(20, hw.sampleSize)
        assertEquals(0.6, hw.observedFrequency, 1e-4)
        // Beta(1+12, 1+8) -> mean = 13/22 ≈ 0.5909
        assertEquals(13.0 / 22.0, hw.posteriorMean, 1e-4)
        assertTrue(hw.ci95Low < hw.posteriorMean && hw.posteriorMean < hw.ci95High)
        assertTrue(hw.ci95Low > 0.35 && hw.ci95High < 0.80)
        val sens = JSONArray(hw.sensitivityJson)
        assertEquals(4, sens.length())
        assertTrue(hw.disclaimer.contains("NOT verified real-world future probabilities"))
    }

    @Test
    fun `temporal analyzer preserves chronological order and flags observation time substitution`() {
        val base = 1_775_000_000_000L
        val events = (0 until 12).map { i ->
            syntheticMatch(
                id = "t$i",
                homeScore = if (i < 6) 1 else 3,
                awayScore = if (i < 6) 0 else 2,
                kickoffMs = null, // Force observation-time substitution
                observedAtMs = base + i * 3_600_000L
            )
        }
        val temp = TemporalStatsAnalyzer.analyze(
            "exec-t", "sportybet", VirtualCategory.INSTANT_VIRTUAL.id,
            events.reversed(), 0.0, 100.0,
            StatisticalConfig(rollingWindowSize = 3), 3000L
        )!!
        assertEquals("OBSERVATION_TIME_SUBSTITUTE", temp.timestampBasis)
        assertEquals(0, temp.eventTimeCount)
        assertEquals(12, temp.observationSubstituteCount)
        assertTrue(temp.trendSlopePerEvent > 0.0)
        // Verify first rolling point only sees index 0 (no future leakage!)
        val rolling = JSONArray(temp.rollingAveragesJson)
        assertEquals(1.0, rolling.getJSONObject(0).getDouble("rollingMean"), 1e-4)
        assertEquals(1, rolling.getJSONObject(0).getInt("windowCount"))
        assertTrue(temp.leakageGuardNote.contains("No future event data"))
    }

    @Test
    fun `transition analyzer builds stochastic row-normalized matrices and stationary distribution`() {
        val base = 1_775_000_000_000L
        val pattern = listOf(2 to 1, 1 to 1, 0 to 2, 2 to 0, 1 to 1, 1 to 2)
        val events = (0 until 24).map { i ->
            val (h, a) = pattern[i % pattern.size]
            syntheticMatch("tr$i", homeScore = h, awayScore = a, kickoffMs = base + i * 60_000L)
        }
        val res = TransitionStatsAnalyzer.analyzeAllDomains(
            "exec-tr", "betking", VirtualCategory.SCHEDULED_VIRTUAL.id,
            events, 0.0, 100.0, StatisticalConfig(), 4000L
        )
        val outcome = res.first { it.transitionDomain == "OUTCOME_STATE" }
        assertEquals(23, outcome.transitionCount)
        val pObj = JSONObject(outcome.probabilityMatrixJson)
        listOf("H", "D", "A").forEach { row ->
            val r = pObj.getJSONObject(row)
            val sum = r.getDouble("H") + r.getDouble("D") + r.getDouble("A")
            assertEquals(1.0, sum, 1e-3)
        }
        assertNotNull(outcome.splitHalfStabilityTv)
        assertNotNull(outcome.markovStationaryJson)
    }

    @Test
    fun `anomaly detector flags z-score IQR and frequency spikes with non-fraud disclaimer`() {
        val base = 1_775_000_000_000L
        val events = (1..18).map { i ->
            syntheticMatch("a$i", homeScore = 1, awayScore = 1, kickoffMs = base + i * 60_000L)
        } + listOf(
            syntheticMatch("a19", homeScore = 1, awayScore = 2, kickoffMs = base + 19 * 60_000L),
            syntheticMatch("a20", homeScore = 6, awayScore = 4, kickoffMs = base + 20 * 60_000L) // extreme 10 goals
        )
        val anoms = StatisticalAnomalyAnalyzer.detect(
            "exec-a", "sportybet", VirtualCategory.SCHEDULED_VIRTUAL.id,
            events, StatisticalConfig(zScoreThreshold = 2.5, anomalyScorelineFreqPct = 35.0, anomalyScorelineMinSample = 15),
            emptyList(), 5000L
        )
        assertTrue(anoms.any { it.detectionMethod == "Z_SCORE" && it.eventId == "a20" })
        assertTrue(anoms.any { it.detectionMethod == "FREQUENCY_SPIKE" })
        assertTrue(anoms.all { it.limitationNote.contains("NOT constitute proof of manipulation") })
    }

    @Test
    fun `cross platform and category comparison enforces minimum sample and never merges`() {
        val base = 1_775_000_000_000L
        val events =
            (1..12).map { syntheticMatch("sp$it", "sportybet", VirtualCategory.SCHEDULED_VIRTUAL.id, homeScore = 1, awayScore = 1, observedAtMs = base + it * 1000L) } +
            (1..12).map { syntheticMatch("bk$it", "betking", VirtualCategory.SCHEDULED_VIRTUAL.id, homeScore = 3, awayScore = 0, observedAtMs = base + it * 1000L) } +
            (1..4).map { syntheticMatch("b9$it", "bet9ja", VirtualCategory.SCHEDULED_VIRTUAL.id, homeScore = 2, awayScore = 1, observedAtMs = base + it * 1000L) } +
            (1..12).map { syntheticMatch("iv$it", "sportybet", VirtualCategory.INSTANT_VIRTUAL.id, homeScore = 2, awayScore = 2, observedAtMs = base + it * 1000L) }

        val pCmps = CrossPlatformStatsAnalyzer.comparePlatformsWithinCategory(events, VirtualCategory.SCHEDULED_VIRTUAL.id)
        val spBk = pCmps.first { it.labelA == "betking" && it.labelB == "sportybet" }
        assertTrue(spBk.isComparable)
        assertTrue(spBk.outcomeJsd > 0.5)

        val bkB9 = pCmps.first { it.labelA == "bet9ja" && it.labelB == "betking" }
        assertFalse(bkB9.isComparable)
        assertTrue(bkB9.warningMessage!!.contains("Insufficient sample"))

        val cCmps = CrossPlatformStatsAnalyzer.compareCategories(events, "sportybet")
        val schedInst = cCmps.first { it.labelA == VirtualCategory.SCHEDULED_VIRTUAL.id && it.labelB == VirtualCategory.INSTANT_VIRTUAL.id }
        assertTrue(schedInst.isComparable)
        assertEquals(2.0, schedInst.meanGoalsDiff * -1, 1e-4)
    }

    @Test
    fun `monte carlo simulation is strictly reproducible by seed and labeled simulated`() {
        val events = (1..15).map { i ->
            syntheticMatch("mc$i", homeScore = i % 3, awayScore = (i + 1) % 3)
        }
        val r1 = MonteCarloStatsSimulator.simulate(
            events, "sportybet", VirtualCategory.SCHEDULED_VIRTUAL.id,
            randomSeed = 4242L, simulationCount = 500,
            missingRatePct = 0.0, verifiedCoveragePct = 100.0,
            datasetFingerprint = "fp1", actorUid = "u1", executedAtMs = 100L
        ).getOrThrow()
        val r2 = MonteCarloStatsSimulator.simulate(
            events, "sportybet", VirtualCategory.SCHEDULED_VIRTUAL.id,
            randomSeed = 4242L, simulationCount = 500,
            missingRatePct = 0.0, verifiedCoveragePct = 100.0,
            datasetFingerprint = "fp1", actorUid = "u1", executedAtMs = 100L
        ).getOrThrow()
        val r3 = MonteCarloStatsSimulator.simulate(
            events, "sportybet", VirtualCategory.SCHEDULED_VIRTUAL.id,
            randomSeed = 9999L, simulationCount = 500,
            missingRatePct = 0.0, verifiedCoveragePct = 100.0,
            datasetFingerprint = "fp1", actorUid = "u1", executedAtMs = 100L
        ).getOrThrow()

        assertEquals(MonteCarloStatsSimulator.SIMULATION_LABEL, r1.simulationLabel)
        assertEquals(r1.simulatedMeanTotalGoals, r2.simulatedMeanTotalGoals, 1e-9)
        assertEquals(r1.meanGoalsCi95Low, r2.meanGoalsCi95Low, 1e-9)
        assertEquals(r1.outcomeComparisonJson, r2.outcomeComparisonJson)
        assertTrue(r1.meanGoalsCi95Low <= r1.simulatedMeanTotalGoals && r1.simulatedMeanTotalGoals <= r1.meanGoalsCi95High)
        assertNotEquals(r1.outcomeComparisonJson, r3.outcomeComparisonJson)

        // Fewer than 5 records rejected honestly
        val tooSmall = MonteCarloStatsSimulator.simulate(
            events.take(3), "sportybet", VirtualCategory.SCHEDULED_VIRTUAL.id,
            randomSeed = 4242L, simulationCount = 500,
            missingRatePct = 0.0, verifiedCoveragePct = 100.0,
            datasetFingerprint = "fp1", actorUid = "u1"
        )
        assertTrue(tooSmall.isFailure)
    }

    @Test
    fun `engine excludes duplicates conflicting rejected non-final missing score and invalid timestamps`() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.inMemoryDatabaseBuilder(context, OmegaDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        try {
            OmegaDatabase.seedDayZero(db.openHelper.writableDatabase)
            val dao = db.historicalEventRecordDao()
            val base = 1_775_000_000_000L
            (1..10).forEach { i ->
                dao.upsert(syntheticMatch("ok$i", observedAtMs = base + i * 60_000L, kickoffMs = base + i * 60_000L))
            }
            dao.upsert(syntheticMatch("dup1", normalizedEventId = "norm-ok1", observedAtMs = base + 999L))
            dao.upsert(syntheticMatch("conf1", verificationStatus = "CONFLICTING"))
            dao.upsert(syntheticMatch("rej1", verificationStatus = "REJECTED"))
            dao.upsert(syntheticMatch("live1", status = "LIVE"))
            dao.upsert(syntheticMatch("miss1", homeScore = null, awayScore = null))
            dao.upsert(syntheticMatch("badts1", kickoffMs = -1L, observedAtMs = -1L))

            val engine = StatisticalIntelligenceEngine(db)
            val run = engine.runFullStatisticalAnalysis(actorUid = "analyst-1", actorRole = UserRole.ANALYST.wireValue).getOrThrow()
            assertEquals(16, run.recordsExamined)
            assertEquals(10, run.recordsEligible)
            assertEquals(6, run.recordsExcluded)
            assertEquals("LOW_RELIABILITY", run.reliabilityRating)
            assertTrue(db.statisticalDistributionDao().count() == 5)
            assertTrue(db.bayesianAnalysisResultDao().count() == 5)
            assertTrue(db.temporalAnalysisResultDao().count() == 1)
            assertTrue(db.transitionAnalysisResultDao().count() == 3)
            assertTrue(db.statisticalAnalysisConfigDao().count() == 1)
            assertTrue(run.exclusionBreakdownJson.contains("\"duplicate_event\":1"))
            assertTrue(run.exclusionBreakdownJson.contains("\"conflicting\":1"))
            assertTrue(run.exclusionBreakdownJson.contains("\"non_final_status\":1"))
            assertTrue(run.exclusionBreakdownJson.contains("\"missing_score\":1"))
            assertTrue(run.exclusionBreakdownJson.contains("\"invalid_timestamp\":1"))
        } finally {
            db.close()
        }
    }

    @Test
    fun `reliability framework downgrades high sample when missing or unverified rate is high`() {
        val (highRel, _) = StatisticalReliability.evaluate(sampleSize = 120, missingRatePct = 2.0, verifiedCoveragePct = 98.0)
        assertEquals(StatisticalReliability.HIGH_RELIABILITY, highRel)

        val (downRel, reason) = StatisticalReliability.evaluate(sampleSize = 120, missingRatePct = 30.0, verifiedCoveragePct = 98.0)
        assertEquals(StatisticalReliability.LOW_RELIABILITY, downRel)
        assertTrue(reason.contains("Downgraded"))

        val (insuff, _) = StatisticalReliability.evaluate(sampleSize = 5, missingRatePct = 0.0, verifiedCoveragePct = 100.0)
        assertEquals(StatisticalReliability.INSUFFICIENT_DATA, insuff)
    }

    @Test
    fun `migration v6 to v7 creates all 9 Phase 6 tables and preserves existing data`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val dbName = "test_omega_mig_6_7.db"
        context.deleteDatabase(dbName)

        val helper = FrameworkSQLiteOpenHelperFactory().create(
            SupportSQLiteOpenHelper.Configuration.builder(context)
                .name(dbName)
                .callback(object : SupportSQLiteOpenHelper.Callback(6) {
                    override fun onCreate(db: SupportSQLiteDatabase) {
                        db.execSQL("CREATE TABLE IF NOT EXISTS `schema_migrations` (`migration_version` INTEGER NOT NULL, `description` TEXT NOT NULL, `applied_at_ms` INTEGER NOT NULL, `checksum` TEXT NOT NULL, PRIMARY KEY(`migration_version`))")
                        db.execSQL("CREATE TABLE IF NOT EXISTS `pattern_discoveries` (`pattern_id` TEXT NOT NULL, PRIMARY KEY(`pattern_id`))")
                        db.execSQL("INSERT INTO `schema_migrations` VALUES (6, 'v6', 1000, 'omega-v6-phase5-pattern-intelligence')")
                        db.execSQL("INSERT INTO `pattern_discoveries` VALUES ('existing-p5-row')")
                    }
                    override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
                }).build()
        )
        val db = helper.writableDatabase
        OmegaDatabase.MIGRATION_6_7.migrate(db)

        // Existing Phase 5 data preserved
        val p5 = db.query("SELECT pattern_id FROM pattern_discoveries")
        assertTrue(p5.moveToFirst())
        assertEquals("existing-p5-row", p5.getString(0))
        p5.close()

        // Verify all 9 Phase 6 tables exist
        val expectedTables = listOf(
            "statistical_analysis_configs",
            "statistical_analysis_executions",
            "statistical_result_summaries",
            "statistical_distributions",
            "bayesian_analysis_results",
            "temporal_analysis_results",
            "transition_analysis_results",
            "statistical_anomaly_results",
            "monte_carlo_simulations"
        )
        expectedTables.forEach { table ->
            val cur = db.query("SELECT name FROM sqlite_master WHERE type='table' AND name='$table'")
            assertTrue("Missing table $table", cur.moveToFirst())
            cur.close()
        }

        val mig = db.query("SELECT checksum FROM schema_migrations WHERE migration_version = 7")
        assertTrue(mig.moveToFirst())
        assertEquals("omega-v7-phase6-statistical-intelligence", mig.getString(0))
        mig.close()

        db.close()
        context.deleteDatabase(dbName)
    }

    @Test
    fun `command processor routes all Phase 6 statistical commands and rejects betting predictions`() {
        val platforms = listOf(
            PlatformEntity("sportybet", "SportyBet", PlatformConnectionStatus.NOT_CONFIGURED.name, "MANUAL"),
            PlatformEntity("betking", "BetKing", PlatformConnectionStatus.NOT_CONFIGURED.name, "MANUAL")
        )
        val mc = OmegaCommandProcessor.evaluate("Run a historical Monte Carlo simulation", platforms, 0, 0, 0, emptyList(), 0, monteCarloRunsCount = 2)
        assertEquals("MONTE_CARLO_SIMULATION", mc.interpretedIntent)
        assertEquals(CommandExecutionStatus.EXECUTED, mc.executionStatus)

        val bayes = OmegaCommandProcessor.evaluate("Show Bayesian posterior credible intervals", platforms, 0, 0, 0, emptyList(), 0, bayesianResultsCount = 5)
        assertEquals("BAYESIAN_STATISTICAL_QUERY", bayes.interpretedIntent)

        val temp = OmegaCommandProcessor.evaluate("Show rolling goal averages", platforms, 0, 0, 0, emptyList(), 0, temporalResultsCount = 1)
        assertEquals("TEMPORAL_STATISTICS_QUERY", temp.interpretedIntent)

        val trans = OmegaCommandProcessor.evaluate("Analyse score-state transitions", platforms, 0, 0, 0, emptyList(), 0, transitionResultsCount = 3)
        assertEquals("TRANSITION_STATISTICS_QUERY", trans.interpretedIntent)

        val rel = OmegaCommandProcessor.evaluate("Show the reliability of the current statistical dataset", platforms, 0, 0, 0, emptyList(), 0, latestStatReliability = "MODERATE_RELIABILITY")
        assertEquals("STATISTICAL_RELIABILITY_QUERY", rel.interpretedIntent)
        assertTrue(rel.resultSummary.contains("MODERATE_RELIABILITY"))

        val catCmp = OmegaCommandProcessor.evaluate("Compare scheduled virtual and instant virtual statistical behaviour", platforms, 0, 0, 0, emptyList(), 0)
        assertEquals("CATEGORY_STATISTICAL_COMPARISON", catCmp.interpretedIntent)

        val platCmp = OmegaCommandProcessor.evaluate("Compare available platform datasets", platforms, 0, 0, 0, emptyList(), 0)
        assertEquals("CROSS_PLATFORM_STAT_COMPARISON", platCmp.interpretedIntent)

        val anom = OmegaCommandProcessor.evaluate("Identify statistically unusual score distributions", platforms, 0, 0, 0, emptyList(), 0, statAnomaliesCount = 4)
        assertEquals("STATISTICAL_ANOMALY_QUERY", anom.interpretedIntent)

        // Prohibited betting / prediction still rejected
        val bet = OmegaCommandProcessor.evaluate("Predict next Monte Carlo betting odds", platforms, 0, 0, 0, emptyList(), 0)
        assertEquals(CommandExecutionStatus.INVALID, bet.executionStatus)
        assertEquals("PROHIBITED_BETTING_OR_PREDICTION", bet.interpretedIntent)
    }
}
