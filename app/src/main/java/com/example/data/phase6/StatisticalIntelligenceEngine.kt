package com.example.data.phase6

import com.example.data.local.AuditTrailEntity
import com.example.data.local.BayesianAnalysisResultEntity
import com.example.data.local.HistoricalEventRecordEntity
import com.example.data.local.MonteCarloSimulationEntity
import com.example.data.local.OmegaDatabase
import com.example.data.local.StatisticalAnalysisConfigEntity
import com.example.data.local.StatisticalAnalysisExecutionEntity
import com.example.data.local.StatisticalAnomalyResultEntity
import com.example.data.local.StatisticalDistributionEntity
import com.example.data.local.StatisticalResultSummaryEntity
import com.example.data.local.TemporalAnalysisResultEntity
import com.example.data.local.TransitionAnalysisResultEntity
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.withContext
import org.json.JSONObject

data class FilteredDataset(
    val eligible: List<HistoricalEventRecordEntity>,
    val exclusions: StatisticalExclusionSummary,
    val sourceCompositionJson: String,
    val datasetFingerprint: String,
    val verifiedCoveragePct: Double,
    val timeCoverageStartMs: Long?,
    val timeCoverageEndMs: Long?
)

class StatisticalIntelligenceEngine(
    private val localDb: OmegaDatabase,
    private val defaultConfig: StatisticalConfig = StatisticalConfig()
) {
    private val mutex = Mutex()

    /**
     * Filters Historical Vault records to eligible verified final completed matches only.
     * Enforces deduplication by (platformId, categoryId, normalizedEventId) so repeated
     * observations of the same event are never counted as independent matches.
     */
    fun filterEligibleDataset(
        allEvents: List<HistoricalEventRecordEntity>,
        platformFilter: String? = null,
        categoryFilter: String? = null,
        startDateMs: Long? = null,
        endDateMs: Long? = null
    ): FilteredDataset {
        var unverified = 0
        var conflicting = 0
        var nonFinal = 0
        var missingScore = 0
        var invalidTimestamp = 0
        var duplicate = 0
        var outOfScope = 0
        val seenKeys = mutableSetOf<String>()
        val eligible = mutableListOf<HistoricalEventRecordEntity>()

        val nonFinalStatuses = setOf("SCHEDULED", "LIVE", "CANCELLED", "FIRST_HALF", "SECOND_HALF", "HALF_TIME")

        for (e in allEvents) {
            if (!platformFilter.isNullOrBlank() && platformFilter != "ALL" && e.platformId != platformFilter) {
                outOfScope++
                continue
            }
            if (!categoryFilter.isNullOrBlank() && categoryFilter != "ALL" && e.categoryId != categoryFilter) {
                outOfScope++
                continue
            }
            val effectiveTs = e.scheduledKickoffMs?.takeIf { it > 0L } ?: e.firstObservedAtMs
            if (startDateMs != null && effectiveTs < startDateMs) {
                outOfScope++
                continue
            }
            if (endDateMs != null && effectiveTs > endDateMs) {
                outOfScope++
                continue
            }

            // Verification / conflict checks
            val vStatus = e.verificationStatus.uppercase()
            if (vStatus == "CONFLICTING" || vStatus == "REQUIRES_REVIEW") {
                conflicting++
                continue
            }
            if (vStatus == "REJECTED" || vStatus == "UNVERIFIED" || vStatus == "PENDING_VERIFICATION") {
                unverified++
                continue
            }

            // Completed/final event check (explicitly exclude scheduled/live/cancelled)
            val eStatus = e.eventStatusNormalized.uppercase()
            if (eStatus in nonFinalStatuses) {
                nonFinal++
                continue
            }

            // Score completeness
            if (e.homeScore == null || e.awayScore == null || e.homeScore < 0 || e.awayScore < 0) {
                missingScore++
                continue
            }

            // Valid timestamp requirement
            if (effectiveTs <= 0L) {
                invalidTimestamp++
                continue
            }

            // Deduplicate: one verified final record per event within platform+category
            val dedupeKey = "${e.platformId}|${e.categoryId}|${e.normalizedEventId}"
            if (!seenKeys.add(dedupeKey)) {
                duplicate++
                continue
            }

            eligible += e
        }

        val excludedTotal = unverified + conflicting + nonFinal + missingScore + invalidTimestamp + duplicate + outOfScope
        val exclusions = StatisticalExclusionSummary(
            examinedTotal = allEvents.size,
            eligibleTotal = eligible.size,
            excludedTotal = excludedTotal,
            unverifiedCount = unverified,
            conflictingCount = conflicting,
            nonFinalStatusCount = nonFinal,
            missingScoreCount = missingScore,
            invalidTimestampCount = invalidTimestamp,
            duplicateEventCount = duplicate,
            outOfScopeCount = outOfScope
        )

        val compJson = JSONObject()
        eligible.groupingBy { it.platformId }.eachCount().toSortedMap().forEach { (k, v) ->
            compJson.put(k, v)
        }

        val verifiedCount = eligible.count {
            val v = it.verificationStatus.uppercase()
            v == "VERIFIED" || v == "AUTOMATICALLY_VERIFIED"
        }
        val verifiedPct = if (eligible.isEmpty()) 0.0 else verifiedCount * 100.0 / eligible.size

        val timestamps = eligible.map { it.scheduledKickoffMs?.takeIf { t -> t > 0L } ?: it.firstObservedAtMs }
        val sortedIds = eligible.map { "${it.platformId}|${it.categoryId}|${it.normalizedEventId}|${it.homeScore}-${it.awayScore}|${it.rawPayloadSha256}" }.sorted()
        val fingerprint = StatisticalMath.sha256(sortedIds.joinToString("\n")).take(24)

        return FilteredDataset(
            eligible = eligible,
            exclusions = exclusions,
            sourceCompositionJson = compJson.toString(),
            datasetFingerprint = fingerprint,
            verifiedCoveragePct = round4(verifiedPct),
            timeCoverageStartMs = timestamps.minOrNull(),
            timeCoverageEndMs = timestamps.maxOrNull()
        )
    }

    suspend fun runFullStatisticalAnalysis(
        platformFilter: String? = null,
        categoryFilter: String? = null,
        startDateMs: Long? = null,
        endDateMs: Long? = null,
        configOverride: StatisticalConfig? = null,
        actorUid: String = "system-stat-engine",
        actorRole: String = "ANALYST"
    ): Result<StatisticalAnalysisExecutionEntity> = withContext(Dispatchers.IO) {
        if (!mutex.tryLock()) {
            return@withContext Result.failure(
                IllegalStateException("A statistical analysis run is already in progress.")
            )
        }
        val startedAtMs = System.currentTimeMillis()
        val executionId = "stat-exec-${UUID.randomUUID().toString().take(12)}"
        val config = configOverride ?: defaultConfig
        val configId = "cfg-${StatisticalMath.sha256(config.toJson()).take(12)}"
        val platScope = if (platformFilter.isNullOrBlank()) "ALL" else platformFilter
        val catScope = if (categoryFilter.isNullOrBlank()) "ALL" else categoryFilter

        try {
            val allEvents = localDb.historicalEventRecordDao().getAll()
            val dataset = filterEligibleDataset(allEvents, platformFilter, categoryFilter, startDateMs, endDateMs)
            val eligible = dataset.eligible
            val configEntity = StatisticalAnalysisConfigEntity(
                configId = "${configId}-${dataset.datasetFingerprint.take(8)}",
                configVersion = config.configVersion,
                datasetFingerprint = dataset.datasetFingerprint,
                priorLabel = config.priorLabel,
                priorAlpha = config.priorAlpha,
                priorBeta = config.priorBeta,
                rollingWindowSize = config.rollingWindowSize,
                zScoreThreshold = config.zScoreThreshold,
                iqrMultiplier = config.iqrMultiplier,
                minLowReliabilitySample = config.minLowReliabilitySample,
                minModerateReliabilitySample = config.minModerateReliabilitySample,
                minHighReliabilitySample = config.minHighReliabilitySample,
                defaultMonteCarloRuns = config.defaultMonteCarloRuns,
                fullConfigJson = config.toJson(),
                createdAtMs = startedAtMs
            )
            localDb.statisticalAnalysisConfigDao().insert(configEntity)

            val (overallReliability, reliabilityRationale) = StatisticalReliability.evaluate(
                sampleSize = eligible.size,
                missingRatePct = dataset.exclusions.missingDataRatePct,
                verifiedCoveragePct = dataset.verifiedCoveragePct,
                config = config
            )

            val computedAtMs = System.currentTimeMillis()
            val distributions = mutableListOf<StatisticalDistributionEntity>()
            val bayesianResults = mutableListOf<BayesianAnalysisResultEntity>()
            val temporalResults = mutableListOf<TemporalAnalysisResultEntity>()
            val transitionResults = mutableListOf<TransitionAnalysisResultEntity>()
            val summaries = mutableListOf<StatisticalResultSummaryEntity>()

            // Analyze strictly grouped by (platform, category) — NEVER merge across platforms or categories!
            val grouped = eligible.groupBy { it.platformId to it.categoryId }
            grouped.forEach { (key, groupEvents) ->
                val (pId, cId) = key
                val gVerified = groupEvents.count {
                    val v = it.verificationStatus.uppercase()
                    v == "VERIFIED" || v == "AUTOMATICALLY_VERIFIED"
                } * 100.0 / groupEvents.size
                val (gRel, gRat) = StatisticalReliability.evaluate(
                    sampleSize = groupEvents.size,
                    missingRatePct = dataset.exclusions.missingDataRatePct,
                    verifiedCoveragePct = gVerified,
                    config = config
                )

                distributions += DistributionStatsAnalyzer.analyzeAllMetrics(
                    executionId, pId, cId, groupEvents,
                    dataset.exclusions.missingDataRatePct, gVerified, config, computedAtMs
                )
                bayesianResults += BayesianStatsAnalyzer.analyzeOutcomes(
                    executionId, pId, cId, groupEvents,
                    dataset.exclusions.missingDataRatePct, gVerified, config, computedAtMs
                )
                TemporalStatsAnalyzer.analyze(
                    executionId, pId, cId, groupEvents,
                    dataset.exclusions.missingDataRatePct, gVerified, config, computedAtMs
                )?.let { temporalResults += it }
                transitionResults += TransitionStatsAnalyzer.analyzeAllDomains(
                    executionId, pId, cId, groupEvents,
                    dataset.exclusions.missingDataRatePct, gVerified, config, computedAtMs
                )

                val gTimes = groupEvents.map { it.scheduledKickoffMs?.takeIf { t -> t > 0L } ?: it.firstObservedAtMs }
                summaries += StatisticalResultSummaryEntity(
                    summaryId = "sum-${UUID.randomUUID().toString().take(12)}",
                    executionId = executionId,
                    platformScope = pId,
                    categoryId = cId,
                    eligibleCount = groupEvents.size,
                    excludedCount = dataset.exclusions.excludedTotal,
                    missingDataRatePct = round4(dataset.exclusions.missingDataRatePct),
                    sourceCompositionJson = JSONObject().put(pId, groupEvents.size).toString(),
                    timeCoverageStartMs = gTimes.minOrNull(),
                    timeCoverageEndMs = gTimes.maxOrNull(),
                    duplicateExcludedCount = dataset.exclusions.duplicateEventCount,
                    conflictingExcludedCount = dataset.exclusions.conflictingCount,
                    reliabilityRating = gRel.name,
                    reliabilityRationale = gRat,
                    uncertaintySummary = "Prior=${config.priorLabel} Beta(${config.priorAlpha},${config.priorBeta}); sample n=${groupEvents.size}; 95% credible intervals computed via exact Beta quantiles.",
                    knownLimitations = "Descriptive historical analysis only; excludes unverified/rejected/conflicting/non-final records. Never predictive.",
                    computedAtMs = computedAtMs
                )
            }

            // Cross-platform comparisons strictly within identical category
            val allCrossComparisons = eligible.map { it.categoryId }.distinct().flatMap { cat ->
                CrossPlatformStatsAnalyzer.comparePlatformsWithinCategory(eligible, cat, config)
            }

            // Anomaly detection per isolated (platform, category) plus cross-platform divergence
            val anomalies = mutableListOf<StatisticalAnomalyResultEntity>()
            grouped.forEach { (key, groupEvents) ->
                anomalies += StatisticalAnomalyAnalyzer.detect(
                    executionId = executionId,
                    platformScope = key.first,
                    categoryId = key.second,
                    events = groupEvents,
                    config = config,
                    crossComparisons = emptyList(),
                    detectedAtMs = computedAtMs
                )
            }
            if (allCrossComparisons.isNotEmpty()) {
                anomalies += StatisticalAnomalyAnalyzer.detect(
                    executionId = executionId,
                    platformScope = platScope,
                    categoryId = catScope,
                    events = eligible,
                    config = config,
                    crossComparisons = allCrossComparisons,
                    detectedAtMs = computedAtMs
                ).filter { it.detectionMethod == "CROSS_PLATFORM_DEVIATION" }
            }

            // Overall summary row for the run
            if (summaries.isEmpty()) {
                summaries += StatisticalResultSummaryEntity(
                    summaryId = "sum-${UUID.randomUUID().toString().take(12)}",
                    executionId = executionId,
                    platformScope = platScope,
                    categoryId = catScope,
                    eligibleCount = 0,
                    excludedCount = dataset.exclusions.excludedTotal,
                    missingDataRatePct = round4(dataset.exclusions.missingDataRatePct),
                    sourceCompositionJson = "{}",
                    timeCoverageStartMs = null,
                    timeCoverageEndMs = null,
                    duplicateExcludedCount = dataset.exclusions.duplicateEventCount,
                    conflictingExcludedCount = dataset.exclusions.conflictingCount,
                    reliabilityRating = StatisticalReliability.INSUFFICIENT_DATA.name,
                    reliabilityRationale = reliabilityRationale,
                    uncertaintySummary = "No eligible verified final records matched scope.",
                    knownLimitations = "Record verified final matches in Historical Vault before computing statistical metrics.",
                    computedAtMs = computedAtMs
                )
            }

            val completedAtMs = System.currentTimeMillis()
            val execution = StatisticalAnalysisExecutionEntity(
                executionId = executionId,
                configId = configEntity.configId,
                scopeType = if (platScope == "ALL" && catScope == "ALL" && startDateMs == null && endDateMs == null) "FULL_VAULT" else "FILTERED",
                platformFilter = platformFilter,
                categoryFilter = categoryFilter,
                startDateMs = startDateMs,
                endDateMs = endDateMs,
                recordsExamined = dataset.exclusions.examinedTotal,
                recordsEligible = dataset.exclusions.eligibleTotal,
                recordsExcluded = dataset.exclusions.excludedTotal,
                exclusionBreakdownJson = dataset.exclusions.toJson(),
                reliabilityRating = overallReliability.name,
                distributionsComputed = distributions.size,
                bayesianResultsComputed = bayesianResults.size,
                temporalResultsComputed = temporalResults.size,
                transitionResultsComputed = transitionResults.size,
                anomaliesFlagged = anomalies.size,
                actorUid = actorUid,
                actorRole = actorRole,
                executionStatus = "COMPLETED",
                errorMessage = null,
                durationMs = (completedAtMs - startedAtMs).coerceAtLeast(1L),
                startedAtMs = startedAtMs,
                completedAtMs = completedAtMs
            )

            localDb.statisticalAnalysisExecutionDao().insert(execution)
            if (summaries.isNotEmpty()) localDb.statisticalResultSummaryDao().insertAll(summaries)
            if (distributions.isNotEmpty()) localDb.statisticalDistributionDao().insertAll(distributions)
            if (bayesianResults.isNotEmpty()) localDb.bayesianAnalysisResultDao().insertAll(bayesianResults)
            if (temporalResults.isNotEmpty()) localDb.temporalAnalysisResultDao().insertAll(temporalResults)
            if (transitionResults.isNotEmpty()) localDb.transitionAnalysisResultDao().insertAll(transitionResults)
            if (anomalies.isNotEmpty()) localDb.statisticalAnomalyResultDao().insertAll(anomalies)

            localDb.auditTrailDao().append(
                AuditTrailEntity(
                    auditId = "audit-p6-${UUID.randomUUID().toString().take(12)}",
                    actorUid = actorUid,
                    actorRole = actorRole,
                    action = "STATISTICAL_ANALYSIS_EXECUTED",
                    targetType = "STATISTICAL_JOB",
                    targetId = executionId,
                    outcome = "SUCCESS",
                    details = "[Phase 6] Eligible=${eligible.size}/${dataset.exclusions.examinedTotal}, reliability=${overallReliability.name}, dist=${distributions.size}, bayes=${bayesianResults.size}, temp=${temporalResults.size}, trans=${transitionResults.size}, anom=${anomalies.size}, fingerprint=${dataset.datasetFingerprint}.",
                    createdAtMs = completedAtMs
                )
            )

            Result.success(execution)
        } catch (e: Exception) {
            val failedAtMs = System.currentTimeMillis()
            val fallbackConfigId = "${configId}-err-${failedAtMs}"
            runCatching {
                localDb.statisticalAnalysisConfigDao().insert(
                    StatisticalAnalysisConfigEntity(
                        configId = fallbackConfigId,
                        configVersion = config.configVersion,
                        datasetFingerprint = "error",
                        priorLabel = config.priorLabel,
                        priorAlpha = config.priorAlpha,
                        priorBeta = config.priorBeta,
                        rollingWindowSize = config.rollingWindowSize,
                        zScoreThreshold = config.zScoreThreshold,
                        iqrMultiplier = config.iqrMultiplier,
                        minLowReliabilitySample = config.minLowReliabilitySample,
                        minModerateReliabilitySample = config.minModerateReliabilitySample,
                        minHighReliabilitySample = config.minHighReliabilitySample,
                        defaultMonteCarloRuns = config.defaultMonteCarloRuns,
                        fullConfigJson = config.toJson(),
                        createdAtMs = failedAtMs
                    )
                )
                localDb.statisticalAnalysisExecutionDao().insert(
                    StatisticalAnalysisExecutionEntity(
                        executionId = executionId,
                        configId = fallbackConfigId,
                        scopeType = "FAILED",
                        platformFilter = platformFilter,
                        categoryFilter = categoryFilter,
                        startDateMs = startDateMs,
                        endDateMs = endDateMs,
                        recordsExamined = 0,
                        recordsEligible = 0,
                        recordsExcluded = 0,
                        exclusionBreakdownJson = "{}",
                        reliabilityRating = StatisticalReliability.INSUFFICIENT_DATA.name,
                        distributionsComputed = 0,
                        bayesianResultsComputed = 0,
                        temporalResultsComputed = 0,
                        transitionResultsComputed = 0,
                        anomaliesFlagged = 0,
                        actorUid = actorUid,
                        actorRole = actorRole,
                        executionStatus = "FAILED",
                        errorMessage = e.message ?: e::class.java.simpleName,
                        durationMs = (failedAtMs - startedAtMs).coerceAtLeast(1L),
                        startedAtMs = startedAtMs,
                        completedAtMs = failedAtMs
                    )
                )
            }
            Result.failure(e)
        } finally {
            mutex.unlock()
        }
    }

    suspend fun runMonteCarloSimulation(
        platformFilter: String? = null,
        categoryFilter: String? = null,
        randomSeed: Long = 202606L,
        simulationCount: Int = 1000,
        actorUid: String = "system-stat-engine",
        actorRole: String = "ANALYST"
    ): Result<MonteCarloSimulationEntity> = withContext(Dispatchers.IO) {
        val allEvents = localDb.historicalEventRecordDao().getAll()
        val dataset = filterEligibleDataset(allEvents, platformFilter, categoryFilter)
        val platScope = if (platformFilter.isNullOrBlank()) "ALL" else platformFilter
        val catScope = if (categoryFilter.isNullOrBlank()) "ALL" else categoryFilter

        val simRes = MonteCarloStatsSimulator.simulate(
            events = dataset.eligible,
            platformScope = platScope,
            categoryId = catScope,
            randomSeed = randomSeed,
            simulationCount = simulationCount,
            missingRatePct = dataset.exclusions.missingDataRatePct,
            verifiedCoveragePct = dataset.verifiedCoveragePct,
            datasetFingerprint = dataset.datasetFingerprint,
            actorUid = actorUid,
            config = defaultConfig
        )
        simRes.onSuccess { sim ->
            localDb.monteCarloSimulationDao().insert(sim)
            localDb.auditTrailDao().append(
                AuditTrailEntity(
                    auditId = "audit-mc-${UUID.randomUUID().toString().take(12)}",
                    actorUid = actorUid,
                    actorRole = actorRole,
                    action = "MONTE_CARLO_SIMULATION_EXECUTED",
                    targetType = "MONTE_CARLO_SIM",
                    targetId = sim.simulationId,
                    outcome = "SUCCESS",
                    details = "[SIMULATED ONLY] seed=$randomSeed, runs=${sim.simulationCount}, n=${sim.observedSampleSize}, scope=$platScope/$catScope.",
                    createdAtMs = sim.executedAtMs
                )
            )
        }
        simRes
    }

    suspend fun computeCrossComparisons(
        platformFilter: String? = null,
        categoryFilter: String? = null
    ): List<CrossPlatformStatComparison> = withContext(Dispatchers.IO) {
        val allEvents = localDb.historicalEventRecordDao().getAll()
        val dataset = filterEligibleDataset(allEvents, null, null)
        val results = mutableListOf<CrossPlatformStatComparison>()
        val targetCats = if (!categoryFilter.isNullOrBlank() && categoryFilter != "ALL") {
            listOf(categoryFilter)
        } else {
            dataset.eligible.map { it.categoryId }.distinct().sorted()
        }
        targetCats.forEach { cat ->
            results += CrossPlatformStatsAnalyzer.comparePlatformsWithinCategory(dataset.eligible, cat, defaultConfig)
        }
        results += CrossPlatformStatsAnalyzer.compareCategories(dataset.eligible, platformFilter, defaultConfig)
        results
    }
}
