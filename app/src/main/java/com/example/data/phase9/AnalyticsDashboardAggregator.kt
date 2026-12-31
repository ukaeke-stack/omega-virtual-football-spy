package com.example.data.phase9

import com.example.data.local.OmegaDatabase
import com.example.data.model.EventVerificationStatus
import com.example.data.model.PlatformConnectionStatus
import com.example.data.model.StandardEventStatus
import com.example.data.model.VirtualCategory
import com.example.data.phase7.JobStatus
import kotlinx.coroutines.flow.first
import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.abs

/**
 * Computes the database-backed Central Analytics Dashboard (Sections A–E) directly
 * from existing Phase 2–8 Room tables without inventing missing information.
 */
class AnalyticsDashboardAggregator(
    private val db: OmegaDatabase
) {
    suspend fun buildSnapshot(
        platformFilter: String? = null,
        categoryFilter: String? = null,
        startDateMs: Long? = null,
        endDateMs: Long? = null
    ): AnalyticsDashboardSnapshot {
        val now = System.currentTimeMillis()

        // --- A. Historical Data Intelligence ---
        val allPlatforms = db.platformDao().getAll()
        val allHistorical = db.historicalEventRecordDao().getAll()
        val filteredHistorical = allHistorical.filter { ev ->
            (platformFilter == null || ev.platformId.equals(platformFilter, ignoreCase = true)) &&
                (categoryFilter == null || ev.categoryId.equals(categoryFilter, ignoreCase = true)) &&
                (startDateMs == null || (ev.scheduledKickoffMs ?: ev.firstObservedAtMs) >= startDateMs) &&
                (endDateMs == null || (ev.scheduledKickoffMs ?: ev.firstObservedAtMs) <= endDateMs)
        }
        val totalObsCount = db.historicalObservationDao().getTotalCount()

        val verifiedCompleted = filteredHistorical.count {
            it.verificationStatus == EventVerificationStatus.VERIFIED.name &&
                it.eventStatusNormalized == StandardEventStatus.COMPLETED.name &&
                it.homeScore != null && it.awayScore != null
        }

        val byPlatform = filteredHistorical.groupingBy { it.platformId }.eachCount()
        val byCategory = filteredHistorical.groupingBy { it.categoryId }.eachCount()
        val timeValues = filteredHistorical.map { it.scheduledKickoffMs ?: it.firstObservedAtMs }
        val earliestMs = timeValues.minOrNull()
        val latestMs = timeValues.maxOrNull()

        val verifiedRate = if (filteredHistorical.isEmpty()) 0.0 else (verifiedCompleted * 100.0) / filteredHistorical.size
        val missingScoresCount = filteredHistorical.count { it.homeScore == null || it.awayScore == null }
        val dataQualitySummary = when {
            filteredHistorical.isEmpty() -> "NO_DATA — Awaiting verified imports or authorized feeds"
            verifiedRate >= 80.0 && missingScoresCount == 0 -> "HIGH (${"%.1f".format(verifiedRate)}% verified completed)"
            verifiedRate >= 40.0 -> "MODERATE (${"%.1f".format(verifiedRate)}% verified, $missingScoresCount missing scores)"
            else -> "LIMITED (${"%.1f".format(verifiedRate)}% verified, $missingScoresCount missing scores)"
        }

        val growthPoints = filteredHistorical
            .groupBy { Phase9Utils.formatDateShort(it.firstObservedAtMs) }
            .toSortedMap()
            .entries.take(16)
            .map { (day, list) ->
                ChartDataPoint(label = day.takeLast(5), value = list.size.toDouble(), sampleSize = list.size, note = day)
            }

        val catPoints = VirtualCategory.entries.map { cat ->
            val cnt = byCategory[cat.id] ?: 0
            ChartDataPoint(label = cat.shortName, value = cnt.toDouble(), sampleSize = cnt)
        }

        val scoreFreqPoints = filteredHistorical
            .filter { it.homeScore != null && it.awayScore != null }
            .groupingBy { "${it.homeScore}-${it.awayScore}" }
            .eachCount()
            .entries.sortedByDescending { it.value }
            .take(8)
            .map { (score, cnt) -> ChartDataPoint(label = score, value = cnt.toDouble(), sampleSize = cnt) }

        val goalDistPoints = filteredHistorical
            .filter { it.homeScore != null && it.awayScore != null }
            .groupingBy { (it.homeScore!! + it.awayScore!!).coerceAtMost(7) }
            .eachCount()
            .toSortedMap()
            .map { (g, cnt) ->
                ChartDataPoint(label = if (g >= 7) "7+" else g.toString(), value = cnt.toDouble(), sampleSize = cnt)
            }

        val historicalMetrics = HistoricalDashboardMetrics(
            totalEvents = filteredHistorical.size,
            verifiedCompletedEvents = verifiedCompleted,
            totalObservations = totalObsCount,
            eventsByPlatform = byPlatform,
            eventsByCategory = byCategory,
            earliestEventMs = earliestMs,
            latestEventMs = latestMs,
            dataQualitySummary = dataQualitySummary,
            growthSeries = ChartSeriesData(
                id = "hist-growth",
                title = "Historical Record Growth",
                chartType = "BAR",
                unitLabel = "events",
                sampleSize = filteredHistorical.size,
                legend = "Events archived by observation date (UTC)",
                points = growthPoints
            ),
            categoryChart = ChartSeriesData(
                id = "cat-dist",
                title = "Category Distribution",
                chartType = "BAR",
                unitLabel = "events",
                sampleSize = filteredHistorical.size,
                legend = "Strictly isolated virtual football categories",
                points = catPoints
            ),
            scorelineChart = ChartSeriesData(
                id = "score-freq",
                title = "Scoreline Frequency",
                chartType = "BAR",
                unitLabel = "matches",
                sampleSize = filteredHistorical.count { it.homeScore != null && it.awayScore != null },
                legend = "Top observed final scorelines",
                points = scoreFreqPoints
            ),
            goalDistChart = ChartSeriesData(
                id = "goal-dist",
                title = "Total Goals Distribution",
                chartType = "BAR",
                unitLabel = "matches",
                sampleSize = filteredHistorical.count { it.homeScore != null && it.awayScore != null },
                legend = "Observed total goals per match (7+ bucketed)",
                points = goalDistPoints
            )
        )

        // --- B. Pattern Intelligence ---
        val allPatterns = db.patternDiscoveryDao().getAll()
        val patternExecs = db.analysisExecutionHistoryDao().getAll()
        val patternMetrics = PatternDashboardMetrics(
            totalPatterns = allPatterns.size,
            teamProfilesCount = db.teamIntelligenceProfileDao().count(),
            headToHeadCount = db.headToHeadSummaryDao().count(),
            sequencesCount = db.sequenceDiscoveryDao().count(),
            anomaliesCount = db.anomalyRecordDao().count(),
            latestExecutionStatus = patternExecs.firstOrNull()?.executionStatus ?: "NONE",
            reliabilityBreakdown = allPatterns.groupingBy { it.confidenceClassification }.eachCount(),
            discoveryHistoryChart = ChartSeriesData(
                id = "pat-hist",
                title = "Pattern Discovery History",
                chartType = "BAR",
                unitLabel = "patterns",
                sampleSize = patternExecs.size,
                legend = "Patterns generated per Phase 5 analysis execution",
                points = patternExecs.take(10).reversed().mapIndexed { idx, exec ->
                    ChartDataPoint(
                        label = "Run ${idx + 1}",
                        value = exec.patternsGenerated.toDouble(),
                        sampleSize = exec.recordsEligible,
                        note = exec.executionStatus
                    )
                }
            )
        )

        // --- C. Advanced Statistical Intelligence ---
        val statExecs = db.statisticalAnalysisExecutionDao().getAll()
        val bayesRows = db.bayesianAnalysisResultDao().observeRecent(20).first()
        val tempRows = db.temporalAnalysisResultDao().observeRecent(5).first()
        val transRows = db.transitionAnalysisResultDao().observeRecent(5).first()

        val bayesianPoints = bayesRows
            .groupBy { it.eventOutcomeKey }
            .mapNotNull { (_, list) -> list.maxByOrNull { it.computedAtMs } }
            .take(6)
            .map { b ->
                ChartDataPoint(
                    label = b.eventOutcomeKey.replace("_", " ").take(10),
                    value = b.posteriorMean,
                    lowBound = b.ci95Low,
                    highBound = b.ci95High,
                    sampleSize = b.sampleSize,
                    note = "95% CI [${"%.2f".format(b.ci95Low)}, ${"%.2f".format(b.ci95High)}]"
                )
            }

        val rollingPoints = tempRows.firstOrNull()?.let { t ->
            runCatching {
                val arr = JSONArray(t.rollingAveragesJson)
                (0 until arr.length()).take(16).map { i ->
                    val o = arr.getJSONObject(i)
                    ChartDataPoint(
                        label = "#${o.optInt("index", i + 1)}",
                        value = o.optDouble("meanTotalGoals", o.optDouble("value", 0.0)),
                        sampleSize = t.windowSize
                    )
                }
            }.getOrDefault(emptyList())
        } ?: emptyList()

        val latestTrans = transRows.firstOrNull()
        val transLabels = latestTrans?.let {
            runCatching {
                val a = JSONArray(it.stateLabelsJson)
                (0 until a.length()).map { idx -> a.getString(idx) }
            }.getOrDefault(emptyList())
        } ?: emptyList()
        val transMatrix = latestTrans?.let {
            runCatching {
                val outer = JSONArray(it.probabilityMatrixJson)
                (0 until outer.length()).map { r ->
                    val row = outer.getJSONArray(r)
                    (0 until row.length()).map { c -> row.optDouble(c, 0.0) }
                }
            }.getOrDefault(emptyList())
        } ?: emptyList()

        val statMetrics = StatisticalDashboardMetrics(
            executionCount = statExecs.size,
            distributionsCount = db.statisticalDistributionDao().count(),
            bayesianCount = db.bayesianAnalysisResultDao().count(),
            temporalCount = db.temporalAnalysisResultDao().count(),
            transitionCount = db.transitionAnalysisResultDao().count(),
            anomaliesCount = db.statisticalAnomalyResultDao().count(),
            monteCarloCount = db.monteCarloSimulationDao().count(),
            latestReliabilityRating = statExecs.firstOrNull()?.reliabilityRating ?: "INSUFFICIENT_DATA",
            bayesianChart = ChartSeriesData(
                id = "bayes-ci",
                title = "Bayesian Credible Intervals (95%)",
                chartType = "CREDIBLE_INTERVAL",
                unitLabel = "probability",
                sampleSize = bayesRows.firstOrNull()?.sampleSize ?: 0,
                legend = "Posterior mean & 95% credible interval (beta-binomial)",
                points = bayesianPoints
            ),
            rollingAvgChart = ChartSeriesData(
                id = "temp-roll",
                title = "Temporal Rolling Goal Average",
                chartType = "LINE",
                unitLabel = "goals",
                sampleSize = tempRows.firstOrNull()?.sampleSize ?: 0,
                legend = "Rolling mean total goals across chronological window",
                points = rollingPoints
            ),
            transitionChart = ChartSeriesData(
                id = "trans-mat",
                title = "Empirical State Transition Matrix",
                chartType = "MATRIX",
                unitLabel = "prob",
                sampleSize = latestTrans?.transitionCount ?: 0,
                legend = "Observed row-to-column transition probabilities",
                matrixLabels = transLabels,
                matrixValues = transMatrix
            )
        )

        // --- D. Cross-Platform Intelligence ---
        val verifiedPlatforms = allPlatforms.count {
            PlatformConnectionStatus.fromRaw(it.connectionStatus) == PlatformConnectionStatus.DATA_VERIFIED
        }
        val approvedIds = db.crossPlatformEventIdentityDao().getActiveApproved().size
        val unresolvedCands = db.crossPlatformMatchCandidateDao().getUnresolved().size
        val discrepancies = db.eventDiscrepancyRecordDao().getAll()
        val syncRows = db.observationSynchronizationDao().getAll()
        val cpExecs = db.crossPlatformComparisonExecutionDao().observeRecent(50).first()

        val coveragePoints = allPlatforms.map { p ->
            val cnt = allHistorical.count { it.platformId == p.platformId }
            ChartDataPoint(
                label = p.name,
                value = cnt.toDouble(),
                sampleSize = cnt,
                note = p.connectionStatus
            )
        }
        val discPoints = discrepancies.groupingBy { it.discrepancyType }.eachCount().entries.map { (type, cnt) ->
            ChartDataPoint(
                label = type.replace("_DISCREPANCY", "").replace("_", " ").take(12),
                value = cnt.toDouble(),
                sampleSize = cnt
            )
        }
        val syncPoints = syncRows.groupBy { "${it.platformAId}↔${it.platformBId}" }.entries.take(6).map { (pair, rows) ->
            val meanLagSec = rows.map { abs(it.firstObservedDeltaMs) / 1000.0 }.average()
            ChartDataPoint(
                label = pair.take(14),
                value = meanLagSec,
                sampleSize = rows.size,
                note = "${rows.size} paired obs"
            )
        }

        val crossMetrics = CrossPlatformDashboardMetrics(
            registeredPlatforms = allPlatforms.size,
            verifiedDataPlatforms = verifiedPlatforms,
            approvedIdentities = approvedIds,
            unresolvedCandidates = unresolvedCands,
            totalDiscrepancies = discrepancies.size,
            syncMeasurements = syncRows.size,
            comparisonExecutions = cpExecs.size,
            coverageChart = ChartSeriesData(
                id = "plat-cov",
                title = "Platform Data Coverage",
                chartType = "BAR",
                unitLabel = "events",
                sampleSize = allHistorical.size,
                legend = "Historical Vault records stored per platform",
                points = coveragePoints
            ),
            discrepancyChart = ChartSeriesData(
                id = "cp-disc",
                title = "Cross-Platform Discrepancies",
                chartType = "BAR",
                unitLabel = "records",
                sampleSize = discrepancies.size,
                legend = "Side-by-side differences without auto-choosing winners",
                points = discPoints
            ),
            syncChart = ChartSeriesData(
                id = "cp-sync",
                title = "Observation Synchronization Lag",
                chartType = "BAR",
                unitLabel = "sec",
                sampleSize = syncRows.size,
                legend = "Mean |first-observed delta| in seconds",
                points = syncPoints
            )
        )

        // --- E. Operational Intelligence ---
        val commands = db.commandExecutionRecordDao().getRecent(500)
        val jobs = db.jobExecutionDao().observeAll(500).first()
        val schedules = db.operationalScheduleDao().getAll()
        val sessions = db.observationSessionDao().observeAll(500).first()
        val connTests = db.connectionTestHistoryDao().getRecent(500)
        val warnings = db.systemActivityDao().observeRecent(200).first().count {
            it.severity == "WARNING" || it.severity == "ERROR"
        }

        val succeededJobs = jobs.count { it.currentStatus == JobStatus.COMPLETED.name }
        val failedJobs = jobs.count { it.currentStatus == JobStatus.FAILED.name }
        val opPoints = jobs.groupingBy { it.currentStatus }.eachCount().entries.map { (st, cnt) ->
            ChartDataPoint(label = st.take(10), value = cnt.toDouble(), sampleSize = cnt)
        }

        val opMetrics = OperationalDashboardMetrics(
            totalCommands = commands.size,
            succeededJobs = succeededJobs,
            failedJobs = failedJobs,
            activeSchedules = schedules.count { it.isEnabled },
            observationSessions = sessions.size,
            connectionTests = connTests.size,
            warningActivities = warnings,
            executionActivityChart = ChartSeriesData(
                id = "op-act",
                title = "Operational Execution Activity",
                chartType = "BAR",
                unitLabel = "jobs",
                sampleSize = jobs.size,
                legend = "Command Centre background & immediate jobs by status",
                points = opPoints
            )
        )

        val timeCoverageLabel = if (earliestMs != null && latestMs != null) {
            "${Phase9Utils.formatDateShort(earliestMs)} to ${Phase9Utils.formatDateShort(latestMs)} UTC"
        } else {
            "No historical observations recorded yet"
        }

        return AnalyticsDashboardSnapshot(
            historical = historicalMetrics,
            patterns = patternMetrics,
            statistical = statMetrics,
            crossPlatform = crossMetrics,
            operational = opMetrics,
            totalReportsGenerated = db.reportDefinitionDao().count(),
            totalExportsSaved = db.reportExportMetadataDao().getAll().size,
            computedAtMs = now,
            timeCoverageLabel = timeCoverageLabel
        )
    }

    /** Utility to read an optional double list from JSON safely. */
    @Suppress("unused")
    private fun extractDoubleField(json: String, field: String): Double? =
        runCatching { JSONObject(json).optDouble(field) }.getOrNull()
}
