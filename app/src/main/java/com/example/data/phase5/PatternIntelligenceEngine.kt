package com.example.data.phase5

import com.example.data.local.AnalysisExecutionHistoryEntity
import com.example.data.local.AnomalyRecordEntity
import com.example.data.local.AuditTrailEntity
import com.example.data.local.HeadToHeadSummaryEntity
import com.example.data.local.HistoricalEventRecordEntity
import com.example.data.local.OmegaDatabase
import com.example.data.local.PatternDiscoveryEntity
import com.example.data.local.PatternEvidenceEntity
import com.example.data.local.PatternObservationEntity
import com.example.data.local.SequenceDiscoveryEntity
import com.example.data.local.TeamIntelligenceProfileEntity
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.withContext

class PatternIntelligenceEngine(
    private val localDb: OmegaDatabase,
    private val config: PatternAnalysisConfig = PatternAnalysisConfig()
) {
    private val analysisMutex = Mutex()

    suspend fun runAnalysis(
        scopeType: String = "FULL_VAULT",
        platformFilter: String? = null,
        categoryFilter: String? = null,
        startDateMs: Long? = null,
        endDateMs: Long? = null,
        actorUid: String = "system-engine",
        actorRole: String = "ANALYST"
    ): Result<AnalysisExecutionHistoryEntity> = withContext(Dispatchers.IO) {
        if (!analysisMutex.tryLock()) {
            return@withContext Result.failure(
                IllegalStateException("An analysis job is already in progress. Concurrent execution is prevented.")
            )
        }

        val executionId = "exec-p5-${UUID.randomUUID().toString().take(12)}"
        val startedAtMs = System.currentTimeMillis()
        val configJson = config.toJson()

        try {
            val allEvents = localDb.historicalEventRecordDao().getAll()
            val examinedTotal = allEvents.size
            val incrementalCutoffMs = if (scopeType == "INCREMENTAL") {
                localDb.analysisExecutionHistoryDao().getLatestCompleted()?.completedAtMs
            } else null

            var unverifiedCount = 0
            var missingScoreCount = 0
            var invalidTimestampCount = 0
            var duplicateCount = 0
            var outOfScopeCount = 0
            val seenEventKeys = mutableSetOf<String>()
            val eligibleEvents = mutableListOf<HistoricalEventRecordEntity>()

            for (e in allEvents) {
                // Scope filters
                if (!platformFilter.isNullOrBlank() && platformFilter != "ALL" && e.platformId != platformFilter) {
                    outOfScopeCount++
                    continue
                }
                if (!categoryFilter.isNullOrBlank() && categoryFilter != "ALL" && e.categoryId != categoryFilter) {
                    outOfScopeCount++
                    continue
                }
                if (startDateMs != null && e.firstObservedAtMs < startDateMs) {
                    outOfScopeCount++
                    continue
                }
                if (endDateMs != null && e.firstObservedAtMs > endDateMs) {
                    outOfScopeCount++
                    continue
                }
                if (incrementalCutoffMs != null && e.archivedAtMs <= incrementalCutoffMs) {
                    outOfScopeCount++
                    continue
                }

                // Data Quality & Eligibility Checks
                val vUpper = e.verificationStatus.uppercase()
                if (vUpper in setOf("REJECTED", "UNVERIFIED", "CONFLICTING", "DUPLICATE", "REQUIRES_REVIEW", "PENDING_VERIFICATION")) {
                    unverifiedCount++
                    continue
                }
                val sUpper = e.eventStatusNormalized.uppercase()
                if (sUpper in setOf("SCHEDULED", "LIVE", "CANCELLED", "FIRST_HALF", "SECOND_HALF", "HALF_TIME")) {
                    outOfScopeCount++
                    continue
                }
                if (e.homeScore == null || e.awayScore == null) {
                    missingScoreCount++
                    continue
                }
                if (e.firstObservedAtMs <= 0) {
                    invalidTimestampCount++
                    continue
                }

                // Deduplicate by normalizedEventId (one verified final result per event)
                val dedupeKey = "${e.platformId}|${e.categoryId}|${e.normalizedEventId}"
                if (!seenEventKeys.add(dedupeKey)) {
                    duplicateCount++
                    continue
                }

                eligibleEvents.add(e)
            }

            val eligibleTotal = eligibleEvents.size
            val excludedTotal = examinedTotal - eligibleTotal
            val exclusionSummary = ExclusionSummary(
                examinedTotal = examinedTotal,
                eligibleTotal = eligibleTotal,
                excludedTotal = excludedTotal,
                unverifiedCount = unverifiedCount,
                missingScoreCount = missingScoreCount,
                invalidTimestampCount = invalidTimestampCount,
                duplicateCount = duplicateCount,
                outOfScopeCount = outOfScopeCount
            )

            val patternsToInsert = mutableListOf<PatternDiscoveryEntity>()
            val patternObservationsToInsert = mutableListOf<PatternObservationEntity>()
            val patternEvidenceToInsert = mutableListOf<PatternEvidenceEntity>()
            val teamProfilesToInsert = mutableListOf<TeamIntelligenceProfileEntity>()
            val h2hToInsert = mutableListOf<HeadToHeadSummaryEntity>()
            val sequencesToInsert = mutableListOf<SequenceDiscoveryEntity>()
            val anomaliesToInsert = mutableListOf<AnomalyRecordEntity>()

            if (eligibleTotal > 0) {
                val nowMs = System.currentTimeMillis()
                val effectivePlatform = platformFilter?.takeIf { it.isNotBlank() } ?: "ALL"

                // 1. Per-Category Score Distributions & Temporal Patterns (strictly isolated by category)
                val categories = eligibleEvents.map { it.categoryId }.distinct()
                for (cat in categories) {
                    val catEvents = eligibleEvents.filter { it.categoryId == cat }
                    val catVerifiedPct = (catEvents.count {
                        val v = it.verificationStatus.uppercase()
                        v == "VERIFIED" || v == "AUTOMATICALLY_VERIFIED"
                    }.toDouble() / catEvents.size) * 100.0
                    val dist = ScoreDistributionAnalyzer.computeDistribution(catEvents, effectivePlatform, cat)
                    val catPatterns = ScoreDistributionAnalyzer.extractScorelinePatterns(dist, executionId, nowMs, catVerifiedPct)
                        .map { p -> p.copy(analysisConfigJson = configJson, datasetVersion = config.datasetVersion) }
                    patternsToInsert.addAll(catPatterns)

                    // Link pattern observations & structured evidence rows
                    catPatterns.forEach { pat ->
                        patternEvidenceToInsert.add(
                            PatternEvidenceEntity(
                                evidenceId = "ev-${UUID.randomUUID().toString().take(12)}",
                                patternId = pat.patternId,
                                evidenceType = "COUNT_METRIC",
                                evidenceKey = "sample_and_occurrences",
                                evidenceValue = "${pat.occurrencesCount}/${pat.sampleSize} (${String.format(java.util.Locale.US, "%.2f", pat.frequencyPercentage)}%)",
                                sourceRef = "$effectivePlatform:$cat",
                                createdAtMs = nowMs
                            )
                        )
                        patternEvidenceToInsert.add(
                            PatternEvidenceEntity(
                                evidenceId = "ev-${UUID.randomUUID().toString().take(12)}",
                                patternId = pat.patternId,
                                evidenceType = "CONFIDENCE_BASIS",
                                evidenceKey = pat.confidenceClassification,
                                evidenceValue = "Thresholds: LOW>=${config.minLowSampleSize}, MOD>=${config.minModerateSampleSize}, HIGH>=${config.minHighSampleSize}",
                                sourceRef = config.datasetVersion,
                                createdAtMs = nowMs
                            )
                        )
                        catEvents.take(25).forEach { ev ->
                            patternObservationsToInsert.add(
                                PatternObservationEntity(
                                    patternObsId = "pobs-${UUID.randomUUID().toString().take(12)}",
                                    patternId = pat.patternId,
                                    historicalEventId = ev.historicalEventId,
                                    platformId = ev.platformId,
                                    categoryId = ev.categoryId,
                                    observationRole = if (pat.patternName.contains("(${ev.homeScore}-${ev.awayScore})")) "MATCHING_INSTANCE" else "BASELINE_CONTEXT",
                                    observedScoreline = "${ev.homeScore}-${ev.awayScore}",
                                    observedAtMs = ev.firstObservedAtMs,
                                    recordedAtMs = nowMs
                                )
                            )
                        }
                    }

                    // Temporal patterns per category
                    val temporalPatterns = TemporalPatternAnalyzer.analyzeTemporalPatterns(
                        events = catEvents,
                        platformId = effectivePlatform,
                        categoryId = cat,
                        executionId = executionId,
                        nowMs = nowMs
                    ).map { p -> p.copy(analysisConfigJson = configJson, datasetVersion = config.datasetVersion) }
                    patternsToInsert.addAll(temporalPatterns)
                }

                // 2. Per-Platform & Category Sequences and Streaks
                val platformCategories = eligibleEvents.groupBy { Pair(it.platformId, it.categoryId) }
                for ((key, groupEvents) in platformCategories) {
                    val (pId, cId) = key
                    val (seqList, streakPatterns) = SequenceStreakAnalyzer.discoverSequences(
                        events = groupEvents,
                        platformId = pId,
                        categoryId = cId,
                        executionId = executionId,
                        nowMs = nowMs
                    )
                    sequencesToInsert.addAll(seqList)
                    val stampedStreaks = streakPatterns.map { it.copy(analysisConfigJson = configJson, datasetVersion = config.datasetVersion) }
                    patternsToInsert.addAll(stampedStreaks)
                    stampedStreaks.forEach { pat ->
                        patternEvidenceToInsert.add(
                            PatternEvidenceEntity(
                                evidenceId = "ev-${UUID.randomUUID().toString().take(12)}",
                                patternId = pat.patternId,
                                evidenceType = "DATA_QUALITY_NOTE",
                                evidenceKey = "non_predictive_disclaimer",
                                evidenceValue = pat.knownLimitations,
                                sourceRef = "$pId:$cId",
                                createdAtMs = nowMs
                            )
                        )
                    }
                }

                // 3. Team Intelligence Profiles and Head-to-Head
                teamProfilesToInsert.addAll(TeamPatternAnalyzer.generateTeamProfiles(eligibleEvents, nowMs))
                h2hToInsert.addAll(TeamPatternAnalyzer.generateHeadToHeadSummaries(eligibleEvents, nowMs))

                // 4. Cross-Platform Comparisons (strictly segregated by category, never auto-merged)
                val platforms = eligibleEvents.map { it.platformId }.distinct()
                if (platforms.size >= 2) {
                    for (i in platforms.indices) {
                        for (j in i + 1 until platforms.size) {
                            val pA = platforms[i]
                            val pB = platforms[j]
                            for (cat in categories) {
                                val evA = eligibleEvents.filter { it.platformId == pA && it.categoryId == cat }
                                val evB = eligibleEvents.filter { it.platformId == pB && it.categoryId == cat }
                                val (_, crossPat) = CrossPlatformAnalyzer.comparePlatforms(
                                    platformA = pA,
                                    platformB = pB,
                                    categoryId = cat,
                                    eventsA = evA,
                                    eventsB = evB,
                                    executionId = executionId,
                                    nowMs = nowMs
                                )
                                crossPat?.let {
                                    patternsToInsert.add(it.copy(analysisConfigJson = configJson, datasetVersion = config.datasetVersion))
                                }
                            }
                        }
                    }
                }

                // 5. Anomaly Detection
                anomaliesToInsert.addAll(AnomalyDetector.detectAnomalies(eligibleEvents, nowMs))
            }

            // Safe persistence (no unsafe REPLACE overwrites on immutable history/evidence tables)
            if (patternsToInsert.isNotEmpty()) {
                localDb.patternDiscoveryDao().insertAll(patternsToInsert)
            }
            if (patternObservationsToInsert.isNotEmpty()) {
                localDb.patternObservationDao().insertAll(patternObservationsToInsert)
            }
            if (patternEvidenceToInsert.isNotEmpty()) {
                localDb.patternEvidenceDao().insertAll(patternEvidenceToInsert)
            }
            teamProfilesToInsert.forEach { profile ->
                localDb.teamIntelligenceProfileDao().upsertSafe(profile)
            }
            h2hToInsert.forEach { summary ->
                localDb.headToHeadSummaryDao().upsertSafe(summary)
            }
            if (sequencesToInsert.isNotEmpty()) {
                localDb.sequenceDiscoveryDao().insertAll(sequencesToInsert)
            }
            if (anomaliesToInsert.isNotEmpty()) {
                localDb.anomalyRecordDao().insertAll(anomaliesToInsert)
            }

            val completedAtMs = System.currentTimeMillis()
            val durationMs = completedAtMs - startedAtMs

            val executionHistory = AnalysisExecutionHistoryEntity(
                executionId = executionId,
                scopeType = scopeType,
                platformFilter = platformFilter,
                categoryFilter = categoryFilter,
                recordsExamined = examinedTotal,
                recordsEligible = eligibleTotal,
                recordsExcluded = excludedTotal,
                exclusionBreakdownJson = exclusionSummary.toJson(),
                patternsGenerated = patternsToInsert.size,
                teamsAnalysed = teamProfilesToInsert.size,
                sequencesFound = sequencesToInsert.size,
                anomaliesFlagged = anomaliesToInsert.size,
                durationMs = durationMs,
                executionStatus = "COMPLETED",
                errorMessage = null,
                analysisConfigJson = configJson,
                startedAtMs = startedAtMs,
                completedAtMs = completedAtMs
            )

            localDb.analysisExecutionHistoryDao().insert(executionHistory)

            localDb.auditTrailDao().append(
                AuditTrailEntity(
                    auditId = "audit-p5-${UUID.randomUUID().toString().take(12)}",
                    actorUid = actorUid,
                    actorRole = actorRole,
                    action = "PATTERN_ANALYSIS_EXECUTED",
                    targetType = "ANALYSIS_JOB",
                    targetId = executionId,
                    outcome = "SUCCESS",
                    details = "[$scopeType] Examined $examinedTotal, eligible $eligibleTotal (excl: $excludedTotal, dup: $duplicateCount). Found ${patternsToInsert.size} patterns, ${teamProfilesToInsert.size} teams, ${sequencesToInsert.size} sequences, ${anomaliesToInsert.size} anomalies in ${durationMs}ms.",
                    createdAtMs = completedAtMs
                )
            )

            Result.success(executionHistory)
        } catch (e: Exception) {
            val failedAtMs = System.currentTimeMillis()
            val failedHistory = AnalysisExecutionHistoryEntity(
                executionId = executionId,
                scopeType = scopeType,
                platformFilter = platformFilter,
                categoryFilter = categoryFilter,
                recordsExamined = 0,
                recordsEligible = 0,
                recordsExcluded = 0,
                exclusionBreakdownJson = "{}",
                patternsGenerated = 0,
                teamsAnalysed = 0,
                sequencesFound = 0,
                anomaliesFlagged = 0,
                durationMs = failedAtMs - startedAtMs,
                executionStatus = "FAILED",
                errorMessage = e.message ?: "Unknown error during pattern intelligence analysis",
                analysisConfigJson = configJson,
                startedAtMs = startedAtMs,
                completedAtMs = failedAtMs
            )
            localDb.analysisExecutionHistoryDao().insert(failedHistory)
            Result.failure(e)
        } finally {
            analysisMutex.unlock()
        }
    }
}
