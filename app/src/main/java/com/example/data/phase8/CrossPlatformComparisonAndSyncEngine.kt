package com.example.data.phase8

import com.example.data.local.ConnectionTestHistoryEntity
import com.example.data.local.CrossPlatformMatchCandidateEntity
import com.example.data.local.DuplicateDetectionRecordEntity
import com.example.data.local.EventDiscrepancyRecordEntity
import com.example.data.local.HistoricalEventRecordEntity
import com.example.data.local.HistoricalObservationEntity
import com.example.data.local.ObservationSynchronizationEntity
import com.example.data.local.PlatformCoverageAssessmentEntity
import com.example.data.local.PlatformEntity
import com.example.data.local.SourceConfigEntity
import com.example.data.model.EventVerificationStatus
import com.example.data.model.PlatformConnectionStatus
import java.util.Locale
import java.util.UUID
import kotlin.math.abs
import org.json.JSONObject

/**
 * Pure, auditable analyzer for:
 * - Cross-platform event comparison & discrepancy detection (never picks a winning platform).
 * - Cross-platform observation synchronization (strictly separates all 5 timestamp types).
 * - Platform coverage & reliability assessment (separates HTTP reachability from DATA_VERIFIED,
 *   never invents reliability scores when no observations exist).
 */
object CrossPlatformComparisonAndSyncEngine {

    const val TIMESTAMP_DISCREPANCY_THRESHOLD_MS = 2L * 60_000L // 2 minutes
    const val DELAYED_OBSERVATION_THRESHOLD_MS = 5L * 60_000L // 5 minutes
    const val FRESH_WINDOW_MS = 24L * 3_600_000L // 24 hours
    const val STALE_WINDOW_MS = 7L * 24L * 3_600_000L // 7 days

    const val COVERAGE_METHODOLOGY =
        "Coverage tiers: NO_DATA (0 events), INSUFFICIENT_EVIDENCE (1–4 verified events or no verified data), " +
            "LIMITED_COVERAGE (5–19 verified events), MODERATE_COVERAGE (20–49 verified events & missing<=20%), " +
            "STRONG_COVERAGE (>=50 verified events, >=2 categories, missing<=10%, conflict<=10%). " +
            "HTTP 200 reachability does NOT grant DATA_VERIFIED or reliability credit. " +
            "Reliability score is NULL whenever totalEvents == 0."

    fun compareEvents(
        executionId: String,
        candidateId: String?,
        identityId: String?,
        eventA: CrossPlatformEventSnapshot,
        eventB: CrossPlatformEventSnapshot,
        nowMs: Long = System.currentTimeMillis()
    ): List<EventDiscrepancyRecordEntity> {
        val discrepancies = mutableListOf<EventDiscrepancyRecordEntity>()

        // 1. Team name discrepancy (raw display difference beyond simple whitespace/case)
        val rawHomeDiff = !eventA.homeTeamRaw.trim().equals(eventB.homeTeamRaw.trim(), ignoreCase = true)
        val rawAwayDiff = !eventA.awayTeamRaw.trim().equals(eventB.awayTeamRaw.trim(), ignoreCase = true)
        if (rawHomeDiff || rawAwayDiff) {
            discrepancies.add(
                EventDiscrepancyRecordEntity(
                    discrepancyId = "disc-${UUID.randomUUID().toString().take(12)}",
                    executionId = executionId,
                    candidateId = candidateId,
                    identityId = identityId,
                    categoryId = eventA.categoryId,
                    discrepancyType = DiscrepancyType.TEAM_NAME_DISCREPANCY.name,
                    severity = DiscrepancySeverity.LOW.name,
                    platformAId = eventA.platformId,
                    platformBId = eventB.platformId,
                    eventAId = eventA.eventId,
                    eventBId = eventB.eventId,
                    fieldName = "teams",
                    valueA = eventA.displayLabel,
                    valueB = eventB.displayLabel,
                    observedAMs = eventA.latestObservedAtMs,
                    observedBMs = eventB.latestObservedAtMs,
                    deltaMs = abs(eventA.latestObservedAtMs - eventB.latestObservedAtMs),
                    evidenceSummary = "Raw team names differ: ${eventA.platformId}='${eventA.displayLabel}' vs ${eventB.platformId}='${eventB.displayLabel}'. No platform auto-selected as canonical.",
                    detectedAtMs = nowMs
                )
            )
        }

        // 2. Scheduled event timestamp discrepancy (strictly EVENT_TIME, never observation time)
        if (eventA.scheduledKickoffMs != null && eventB.scheduledKickoffMs != null) {
            val delta = eventB.scheduledKickoffMs - eventA.scheduledKickoffMs
            if (abs(delta) > TIMESTAMP_DISCREPANCY_THRESHOLD_MS) {
                discrepancies.add(
                    EventDiscrepancyRecordEntity(
                        discrepancyId = "disc-${UUID.randomUUID().toString().take(12)}",
                        executionId = executionId,
                        candidateId = candidateId,
                        identityId = identityId,
                        categoryId = eventA.categoryId,
                        discrepancyType = DiscrepancyType.TIMESTAMP_DISCREPANCY.name,
                        severity = if (abs(delta) > 15L * 60_000L) DiscrepancySeverity.HIGH.name else DiscrepancySeverity.MEDIUM.name,
                        platformAId = eventA.platformId,
                        platformBId = eventB.platformId,
                        eventAId = eventA.eventId,
                        eventBId = eventB.eventId,
                        fieldName = "scheduled_kickoff_ms (EVENT_TIME)",
                        valueA = Phase8Utils.formatUtcOrUnknown(eventA.scheduledKickoffMs),
                        valueB = Phase8Utils.formatUtcOrUnknown(eventB.scheduledKickoffMs),
                        observedAMs = eventA.latestObservedAtMs,
                        observedBMs = eventB.latestObservedAtMs,
                        deltaMs = delta,
                        evidenceSummary = "Scheduled EVENT_TIME differs by ${Phase8Utils.formatDeltaMs(delta)}. Original timestamps preserved without selecting a winner.",
                        detectedAtMs = nowMs
                    )
                )
            }
        }

        // 3. Score / Final score discrepancies
        val bothHaveScores = eventA.homeScore != null && eventA.awayScore != null &&
            eventB.homeScore != null && eventB.awayScore != null
        val oneMissingScore = (eventA.homeScore == null || eventA.awayScore == null) !=
            (eventB.homeScore == null || eventB.awayScore == null)

        val bothCompleted = eventA.eventStatusNormalized.equals("COMPLETED", true) &&
            eventB.eventStatusNormalized.equals("COMPLETED", true)

        if (bothHaveScores && (eventA.homeScore != eventB.homeScore || eventA.awayScore != eventB.awayScore)) {
            val type = if (bothCompleted) DiscrepancyType.FINAL_SCORE_DISCREPANCY else DiscrepancyType.SCORE_DISCREPANCY
            val severity = if (bothCompleted) DiscrepancySeverity.CRITICAL else DiscrepancySeverity.HIGH
            discrepancies.add(
                EventDiscrepancyRecordEntity(
                    discrepancyId = "disc-${UUID.randomUUID().toString().take(12)}",
                    executionId = executionId,
                    candidateId = candidateId,
                    identityId = identityId,
                    categoryId = eventA.categoryId,
                    discrepancyType = type.name,
                    severity = severity.name,
                    platformAId = eventA.platformId,
                    platformBId = eventB.platformId,
                    eventAId = eventA.eventId,
                    eventBId = eventB.eventId,
                    fieldName = if (bothCompleted) "final_score" else "score",
                    valueA = "${eventA.scoreText} (${eventA.eventStatusNormalized})",
                    valueB = "${eventB.scoreText} (${eventB.eventStatusNormalized})",
                    observedAMs = eventA.latestObservedAtMs,
                    observedBMs = eventB.latestObservedAtMs,
                    deltaMs = eventB.latestObservedAtMs - eventA.latestObservedAtMs,
                    evidenceSummary = "${type.label}: ${eventA.platformId}=${eventA.scoreText} vs ${eventB.platformId}=${eventB.scoreText}. OMEGA does NOT automatically choose which platform is correct.",
                    detectedAtMs = nowMs
                )
            )
        } else if (oneMissingScore && (eventA.eventStatusNormalized == "COMPLETED" || eventB.eventStatusNormalized == "COMPLETED")) {
            discrepancies.add(
                EventDiscrepancyRecordEntity(
                    discrepancyId = "disc-${UUID.randomUUID().toString().take(12)}",
                    executionId = executionId,
                    candidateId = candidateId,
                    identityId = identityId,
                    categoryId = eventA.categoryId,
                    discrepancyType = DiscrepancyType.MISSING_RECORD.name,
                    severity = DiscrepancySeverity.MEDIUM.name,
                    platformAId = eventA.platformId,
                    platformBId = eventB.platformId,
                    eventAId = eventA.eventId,
                    eventBId = eventB.eventId,
                    fieldName = "score_availability",
                    valueA = eventA.scoreText,
                    valueB = eventB.scoreText,
                    observedAMs = eventA.latestObservedAtMs,
                    observedBMs = eventB.latestObservedAtMs,
                    deltaMs = abs(eventA.latestObservedAtMs - eventB.latestObservedAtMs),
                    evidenceSummary = "Result/score recorded on one platform but missing on the other.",
                    detectedAtMs = nowMs
                )
            )
        }

        // 4. Lifecycle discrepancy
        if (!eventA.eventStatusNormalized.equals(eventB.eventStatusNormalized, ignoreCase = true) &&
            eventA.eventStatusNormalized != "UNKNOWN" && eventB.eventStatusNormalized != "UNKNOWN"
        ) {
            discrepancies.add(
                EventDiscrepancyRecordEntity(
                    discrepancyId = "disc-${UUID.randomUUID().toString().take(12)}",
                    executionId = executionId,
                    candidateId = candidateId,
                    identityId = identityId,
                    categoryId = eventA.categoryId,
                    discrepancyType = DiscrepancyType.LIFECYCLE_DISCREPANCY.name,
                    severity = DiscrepancySeverity.MEDIUM.name,
                    platformAId = eventA.platformId,
                    platformBId = eventB.platformId,
                    eventAId = eventA.eventId,
                    eventBId = eventB.eventId,
                    fieldName = "event_status",
                    valueA = eventA.eventStatusNormalized,
                    valueB = eventB.eventStatusNormalized,
                    observedAMs = eventA.latestObservedAtMs,
                    observedBMs = eventB.latestObservedAtMs,
                    deltaMs = eventB.latestObservedAtMs - eventA.latestObservedAtMs,
                    evidenceSummary = "Lifecycle states differ: ${eventA.platformId}=${eventA.eventStatusNormalized} vs ${eventB.platformId}=${eventB.eventStatusNormalized}.",
                    detectedAtMs = nowMs
                )
            )
        }

        // 5. Delayed observation detection
        val obsLag = eventB.firstObservedAtMs - eventA.firstObservedAtMs
        if (abs(obsLag) >= DELAYED_OBSERVATION_THRESHOLD_MS) {
            val laggingPlatform = if (obsLag > 0) eventB.platformId else eventA.platformId
            discrepancies.add(
                EventDiscrepancyRecordEntity(
                    discrepancyId = "disc-${UUID.randomUUID().toString().take(12)}",
                    executionId = executionId,
                    candidateId = candidateId,
                    identityId = identityId,
                    categoryId = eventA.categoryId,
                    discrepancyType = DiscrepancyType.DELAYED_OBSERVATION.name,
                    severity = if (abs(obsLag) > 30L * 60_000L) DiscrepancySeverity.MEDIUM.name else DiscrepancySeverity.LOW.name,
                    platformAId = eventA.platformId,
                    platformBId = eventB.platformId,
                    eventAId = eventA.eventId,
                    eventBId = eventB.eventId,
                    fieldName = "first_observed_at_ms",
                    valueA = Phase8Utils.formatUtcOrUnknown(eventA.firstObservedAtMs),
                    valueB = Phase8Utils.formatUtcOrUnknown(eventB.firstObservedAtMs),
                    observedAMs = eventA.firstObservedAtMs,
                    observedBMs = eventB.firstObservedAtMs,
                    deltaMs = obsLag,
                    evidenceSummary = "Delayed observation: $laggingPlatform first observed ${Phase8Utils.formatDeltaMs(abs(obsLag))} later.",
                    detectedAtMs = nowMs
                )
            )
        }

        // 6. Conflicting verification flags
        if (eventA.verificationStatus == "CONFLICTING" || eventB.verificationStatus == "CONFLICTING" ||
            (eventA.verificationStatus == EventVerificationStatus.REQUIRES_REVIEW.name &&
                eventB.verificationStatus == EventVerificationStatus.VERIFIED.name)
        ) {
            discrepancies.add(
                EventDiscrepancyRecordEntity(
                    discrepancyId = "disc-${UUID.randomUUID().toString().take(12)}",
                    executionId = executionId,
                    candidateId = candidateId,
                    identityId = identityId,
                    categoryId = eventA.categoryId,
                    discrepancyType = DiscrepancyType.CONFLICTING_OBSERVATION.name,
                    severity = DiscrepancySeverity.HIGH.name,
                    platformAId = eventA.platformId,
                    platformBId = eventB.platformId,
                    eventAId = eventA.eventId,
                    eventBId = eventB.eventId,
                    fieldName = "verification_status",
                    valueA = eventA.verificationStatus,
                    valueB = eventB.verificationStatus,
                    observedAMs = eventA.latestObservedAtMs,
                    observedBMs = eventB.latestObservedAtMs,
                    deltaMs = abs(eventA.latestObservedAtMs - eventB.latestObservedAtMs),
                    evidenceSummary = "Verification states conflict between ${eventA.platformId} (${eventA.verificationStatus}) and ${eventB.platformId} (${eventB.verificationStatus}).",
                    detectedAtMs = nowMs
                )
            )
        }

        return discrepancies
    }

    fun measureSynchronization(
        executionId: String,
        candidateId: String?,
        identityId: String?,
        eventA: CrossPlatformEventSnapshot,
        eventB: CrossPlatformEventSnapshot,
        obsA: List<HistoricalObservationEntity> = emptyList(),
        obsB: List<HistoricalObservationEntity> = emptyList(),
        nowMs: Long = System.currentTimeMillis()
    ): ObservationSynchronizationEntity {
        val firstObsA = obsA.minOfOrNull { it.observedAtMs } ?: eventA.firstObservedAtMs
        val lastObsA = obsA.maxOfOrNull { it.observedAtMs } ?: eventA.latestObservedAtMs
        val firstObsB = obsB.minOfOrNull { it.observedAtMs } ?: eventB.firstObservedAtMs
        val lastObsB = obsB.maxOfOrNull { it.observedAtMs } ?: eventB.latestObservedAtMs

        val retrievalA = obsA.maxOfOrNull { it.recordedAtMs } ?: eventA.dataRetrievalMs
        val retrievalB = obsB.maxOfOrNull { it.recordedAtMs } ?: eventB.dataRetrievalMs

        val eventTimeDelta = if (eventA.scheduledKickoffMs != null && eventB.scheduledKickoffMs != null) {
            eventB.scheduledKickoffMs - eventA.scheduledKickoffMs
        } else null

        val retrievalDelayA = if (eventA.scheduledKickoffMs != null && retrievalA != null) {
            retrievalA - eventA.scheduledKickoffMs
        } else null
        val retrievalDelayB = if (eventB.scheduledKickoffMs != null && retrievalB != null) {
            retrievalB - eventB.scheduledKickoffMs
        } else null

        val maxGapA = maxConsecutiveGap(obsA.map { it.observedAtMs }.sorted())
        val maxGapB = maxConsecutiveGap(obsB.map { it.observedAtMs }.sorted())
        val missingGap = maxOf(maxGapA, maxGapB)

        val stateSynced = eventA.eventStatusNormalized.equals(eventB.eventStatusNormalized, ignoreCase = true)
        val scoreSynced = (eventA.homeScore == eventB.homeScore) && (eventA.awayScore == eventB.awayScore)

        val notes = buildString {
            append("FIRST_OBSERVED delta=")
            append(Phase8Utils.formatDeltaMs(firstObsB - firstObsA))
            append("; EVENT_TIME delta=")
            append(if (eventTimeDelta != null) Phase8Utils.formatDeltaMs(eventTimeDelta) else "Unknown")
            append("; SOURCE_PUBLISHED_TIME=")
            if (eventA.sourcePublishedMs == null && eventB.sourcePublishedMs == null) append("Unknown (not substituted)")
            else append("available")
        }

        return ObservationSynchronizationEntity(
            syncId = "sync-${UUID.randomUUID().toString().take(12)}",
            executionId = executionId,
            candidateId = candidateId,
            identityId = identityId,
            categoryId = eventA.categoryId,
            platformAId = eventA.platformId,
            platformBId = eventB.platformId,
            eventLabel = eventA.displayLabel,
            eventTimeAMs = eventA.scheduledKickoffMs,
            eventTimeBMs = eventB.scheduledKickoffMs,
            sourcePublishedTimeAMs = eventA.sourcePublishedMs,
            sourcePublishedTimeBMs = eventB.sourcePublishedMs,
            firstObservedAMs = firstObsA,
            firstObservedBMs = firstObsB,
            lastObservedAMs = lastObsA,
            lastObservedBMs = lastObsB,
            dataRetrievalTimeAMs = retrievalA,
            dataRetrievalTimeBMs = retrievalB,
            observationCountA = maxOf(obsA.size, eventA.observationCount),
            observationCountB = maxOf(obsB.size, eventB.observationCount),
            firstObservedDeltaMs = firstObsB - firstObsA,
            lastObservedDeltaMs = lastObsB - lastObsA,
            eventTimeDeltaMs = eventTimeDelta,
            retrievalDelayAMs = retrievalDelayA,
            retrievalDelayBMs = retrievalDelayB,
            missingObservationGapMs = missingGap,
            stateSynchronized = stateSynced,
            scoreSynchronized = scoreSynced,
            syncNotes = notes,
            measuredAtMs = nowMs
        )
    }

    fun assessPlatformCoverage(
        platforms: List<PlatformEntity>,
        sourceConfigs: List<SourceConfigEntity>,
        connectionTests: List<ConnectionTestHistoryEntity>,
        historicalEvents: List<HistoricalEventRecordEntity>,
        duplicates: List<DuplicateDetectionRecordEntity>,
        candidates: List<CrossPlatformMatchCandidateEntity>,
        discrepancies: List<EventDiscrepancyRecordEntity>,
        nowMs: Long = System.currentTimeMillis()
    ): List<PlatformCoverageAssessmentEntity> {
        val cfgByPlatform = sourceConfigs.associateBy { it.platformId }
        val testsByPlatform = connectionTests.groupBy { it.platformId }
        val eventsByPlatform = historicalEvents.groupBy { it.platformId }
        val dupByPlatform = duplicates.groupBy { it.incomingPlatformId }

        return platforms.sortedBy { it.name }.map { plat ->
            val cfg = cfgByPlatform[plat.platformId]
            val isConfigured = !cfg?.apiEndpointUrl.isNullOrBlank() || !cfg?.websiteUrl.isNullOrBlank() ||
                PlatformConnectionStatus.fromRaw(plat.connectionStatus) != PlatformConnectionStatus.NOT_CONFIGURED

            val status = PlatformConnectionStatus.fromRaw(plat.connectionStatus)
            // Strictly distinguish technical HTTP reachability from verified data retrieval
            val isHttpReachable = status == PlatformConnectionStatus.HTTP_REACHABLE || status == PlatformConnectionStatus.DATA_VERIFIED
            val isDataVerified = status == PlatformConnectionStatus.DATA_VERIFIED

            val pEvents = eventsByPlatform[plat.platformId].orEmpty()
            val totalEvents = pEvents.size
            val verifiedEvents = pEvents.count { it.verificationStatus == EventVerificationStatus.VERIFIED.name }
            val distinctCategories = pEvents.map { it.categoryId }.distinct()

            val catJson = JSONObject().apply {
                pEvents.groupBy { it.categoryId }.forEach { (cat, list) ->
                    put(cat, list.size)
                }
            }.toString()

            val earliestEventMs = pEvents.mapNotNull { it.scheduledKickoffMs }.minOrNull()
            val latestObservedMs = pEvents.maxOfOrNull { it.latestObservedAtMs }

            val missingScoreCount = pEvents.count { it.homeScore == null || it.awayScore == null || it.scheduledKickoffMs == null }
            val missingRate = if (totalEvents == 0) null else missingScoreCount.toDouble() / totalEvents.toDouble()

            val dupCount = dupByPlatform[plat.platformId].orEmpty().size
            val dupRate = if (totalEvents == 0) null else (dupCount.toDouble() / (totalEvents + dupCount).toDouble()).coerceIn(0.0, 1.0)

            val platDiscrepancies = discrepancies.count { it.platformAId == plat.platformId || it.platformBId == plat.platformId }
            val conflictRate = if (totalEvents == 0) null else (platDiscrepancies.toDouble() / totalEvents.toDouble()).coerceIn(0.0, 1.0)

            val pTests = testsByPlatform[plat.platformId].orEmpty()
            val testCount = pTests.size
            val failCount = pTests.count {
                val st = PlatformConnectionStatus.fromRaw(it.resultingStatus)
                st == PlatformConnectionStatus.ERROR || st == PlatformConnectionStatus.TEMPORARILY_UNAVAILABLE ||
                    st == PlatformConnectionStatus.ACCESS_RESTRICTED || st == PlatformConnectionStatus.AUTHENTICATION_REQUIRED
            }

            val platCandidates = candidates.filter { it.platformAId == plat.platformId || it.platformBId == plat.platformId }
            val approvedCount = platCandidates.count { it.reviewStatus == MatchReviewStatus.APPROVED.name }
            val matchSuccessRate = if (platCandidates.isEmpty()) null else approvedCount.toDouble() / platCandidates.size.toDouble()

            val coverageTier = when {
                totalEvents == 0 -> PlatformCoverageTier.NO_DATA
                verifiedEvents < 5 -> PlatformCoverageTier.INSUFFICIENT_EVIDENCE
                verifiedEvents in 5..19 -> PlatformCoverageTier.LIMITED_COVERAGE
                verifiedEvents >= 50 && distinctCategories.size >= 2 && (missingRate ?: 1.0) <= 0.10 && (conflictRate ?: 1.0) <= 0.10 ->
                    PlatformCoverageTier.STRONG_COVERAGE
                verifiedEvents >= 20 && (missingRate ?: 1.0) <= 0.20 ->
                    PlatformCoverageTier.MODERATE_COVERAGE
                else -> PlatformCoverageTier.LIMITED_COVERAGE
            }

            // Never invent a reliability score when no data exists
            val reliabilityScore: Double? = if (totalEvents == 0 || missingRate == null || dupRate == null || conflictRate == null) {
                null
            } else {
                val completeness = (1.0 - missingRate).coerceIn(0.0, 1.0)
                val verificationRatio = (verifiedEvents.toDouble() / totalEvents.toDouble()).coerceIn(0.0, 1.0)
                val nonConflict = (1.0 - conflictRate).coerceIn(0.0, 1.0)
                val nonDup = (1.0 - dupRate).coerceIn(0.0, 1.0)
                val sampleFactor = (totalEvents.toDouble() / 50.0).coerceIn(0.15, 1.0)
                kotlin.math.round(((0.30 * verificationRatio + 0.30 * completeness + 0.25 * nonConflict + 0.15 * nonDup) * sampleFactor) * 1000.0) / 1000.0
            }

            val freshnessLabel = when {
                latestObservedMs == null -> "No observations"
                nowMs - latestObservedMs <= FRESH_WINDOW_MS -> "Fresh (<24h)"
                nowMs - latestObservedMs <= STALE_WINDOW_MS -> "Recent (1–7d)"
                else -> "Stale (>7d)"
            }

            PlatformCoverageAssessmentEntity(
                assessmentId = "cov-${plat.platformId}-$nowMs-${UUID.randomUUID().toString().take(4)}",
                platformId = plat.platformId,
                platformName = plat.name,
                isConfigured = isConfigured,
                isHttpReachable = isHttpReachable,
                isDataVerified = isDataVerified,
                connectionStatus = status.name,
                coverageTier = coverageTier.name,
                totalEvents = totalEvents,
                verifiedEvents = verifiedEvents,
                categoryBreakdownJson = catJson,
                earliestEventMs = earliestEventMs,
                latestObservedMs = latestObservedMs,
                missingDataRate = missingRate,
                duplicateRate = dupRate,
                conflictRate = conflictRate,
                connectionFailureCount = failCount,
                connectionTestCount = testCount,
                matchSuccessRate = matchSuccessRate,
                reliabilityScore = reliabilityScore,
                freshnessLabel = freshnessLabel,
                methodologyNotes = if (status == PlatformConnectionStatus.HTTP_REACHABLE) {
                    "HTTP reachable ONLY (not DATA_VERIFIED). $COVERAGE_METHODOLOGY"
                } else {
                    COVERAGE_METHODOLOGY
                },
                assessedAtMs = nowMs
            )
        }
    }

    private fun maxConsecutiveGap(sortedTimestamps: List<Long>): Long {
        if (sortedTimestamps.size < 2) return 0L
        var maxGap = 0L
        for (i in 1 until sortedTimestamps.size) {
            val gap = sortedTimestamps[i] - sortedTimestamps[i - 1]
            if (gap > maxGap) maxGap = gap
        }
        return maxGap
    }
}
