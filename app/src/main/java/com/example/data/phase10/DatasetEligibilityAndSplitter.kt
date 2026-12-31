package com.example.data.phase10

import com.example.data.local.HistoricalEventRecordEntity
import com.example.data.local.OmegaDatabase
import com.example.data.model.EventVerificationStatus
import com.example.data.model.StandardEventStatus
import java.util.Locale
import java.util.UUID
import kotlin.math.max
import org.json.JSONArray

/**
 * Assesses historical event eligibility from Phase 2–9 Room tables and produces strictly
 * chronological, leakage-checked Train / Validation / Holdout partitions plus optional
 * rolling-window and expanding-window backtest folds.
 */
class DatasetEligibilityAndSplitter(private val db: OmegaDatabase) {

    companion object {
        const val MIN_SAMPLES_ELIGIBLE = 30
        const val MIN_SAMPLES_RESEARCH = 12
        const val MIN_PER_PARTITION = 3
        private const val SYNTHETIC_MARKER = "SYNTHETIC_TEST"
    }

    suspend fun assessAndPrepare(
        categoryScope: String,
        platformScope: String = "ALL",
        splitStrategy: SplitStrategy = SplitStrategy.CHRONOLOGICAL_3WAY,
        minRealSamplesOverride: Int = MIN_SAMPLES_ELIGIBLE,
        snapshotName: String = "Snapshot ${categoryScope.uppercase(Locale.US)}",
        allowSyntheticForTestingOnly: Boolean = false
    ): PreparedDatasetResult {
        val allEvents = db.historicalEventRecordDao().getAll()
        val discrepancies = db.eventDiscrepancyRecordDao().getAll()
        val approvedCrossPlatform = db.approvedIdentityRelationshipDao().getAllActive()

        val conflictingEventIds = buildSet {
            discrepancies.forEach { d ->
                if (d.discrepancyType.contains("SCORE", ignoreCase = true) ||
                    d.severity.equals("HIGH", ignoreCase = true) ||
                    d.severity.equals("CRITICAL", ignoreCase = true)
                ) {
                    add(d.eventAId)
                    d.eventBId?.let { add(it) }
                }
            }
        }

        // Cross-platform canonical identity grouping prevents same real match from appearing across platforms
        val canonicalGroupMap = mutableMapOf<String, String>()
        approvedCrossPlatform.forEach { rel ->
            canonicalGroupMap[rel.originalEventId] = rel.identityId
            canonicalGroupMap[rel.normalizedEventId] = rel.identityId
        }

        var exRejected = 0
        var exDuplicate = 0
        var exUnverified = 0
        var exIncomplete = 0
        var exConflicting = 0
        var exMissingTimestamps = 0
        var exCategoryMismatch = 0
        var exPlatformMismatch = 0
        var exCrossPlatformDup = 0

        val seenKeys = mutableSetOf<String>()
        val seenCanonicalGroups = mutableSetOf<String>()
        val eligible = mutableListOf<EligibleMatchSample>()
        var syntheticDetected = false

        val normalizedCategoryFilter = categoryScope.trim().lowercase(Locale.US)
        val normalizedPlatformFilter = platformScope.trim().lowercase(Locale.US)

        // Sort deterministically by event time before deduplication so first verified source wins cleanly
        val sortedSource = allEvents.sortedWith(
            compareBy<HistoricalEventRecordEntity>(
                { it.scheduledKickoffMs ?: it.firstObservedAtMs },
                { it.latestObservedAtMs },
                { it.historicalEventId }
            )
        )

        for (ev in sortedSource) {
            // Preserve strict separation between scheduled_virtual, instant_virtual, and efootball
            if (normalizedCategoryFilter != "all" && !ev.categoryId.equals(normalizedCategoryFilter, ignoreCase = true)) {
                exCategoryMismatch++
                continue
            }
            if (normalizedPlatformFilter != "all" && !ev.platformId.equals(normalizedPlatformFilter, ignoreCase = true)) {
                exPlatformMismatch++
                continue
            }

            val isSynth = ev.sourceReference.contains(SYNTHETIC_MARKER, ignoreCase = true) ||
                ev.acquisitionMethod.equals("SYNTHETIC_TEST_FIXTURE", ignoreCase = true)
            if (isSynth) {
                if (!allowSyntheticForTestingOnly) {
                    exUnverified++
                    continue
                }
                syntheticDetected = true
            }

            val ver = EventVerificationStatus.fromRaw(ev.verificationStatus)
            val status = StandardEventStatus.fromRaw(ev.eventStatusNormalized)

            when (ver) {
                EventVerificationStatus.REJECTED -> {
                    exRejected++
                    continue
                }
                EventVerificationStatus.DUPLICATE -> {
                    exDuplicate++
                    continue
                }
                EventVerificationStatus.VERIFIED -> Unit
                else -> {
                    exUnverified++
                    continue
                }
            }

            // Use verified final event outcomes only for supervised targets
            if (status != StandardEventStatus.COMPLETED || ev.homeScore == null || ev.awayScore == null ||
                ev.homeScore < 0 || ev.awayScore < 0 ||
                ev.homeTeamNormalized.isBlank() || ev.awayTeamNormalized.isBlank()
            ) {
                exIncomplete++
                continue
            }

            if (ev.historicalEventId in conflictingEventIds || ev.normalizedEventId in conflictingEventIds) {
                exConflicting++
                continue
            }

            // Reliable event and result-availability timestamps required to prevent temporal leakage
            val eventTs = ev.scheduledKickoffMs ?: ev.firstObservedAtMs
            val resultAvailTs = ev.latestObservedAtMs
            if (eventTs <= 0L || resultAvailTs <= 0L || resultAvailTs < eventTs) {
                exMissingTimestamps++
                continue
            }

            // Cross-platform identity deduplication
            val canonicalId = canonicalGroupMap[ev.historicalEventId] ?: canonicalGroupMap[ev.normalizedEventId]
            if (canonicalId != null && !seenCanonicalGroups.add(canonicalId)) {
                exCrossPlatformDup++
                continue
            }

            val matchKey = "${ev.categoryId}|${ev.homeTeamNormalized}|${ev.awayTeamNormalized}|${eventTs / 300_000L}"
            if (!seenKeys.add(matchKey)) {
                exDuplicate++
                continue
            }

            eligible.add(
                EligibleMatchSample(
                    historicalEventId = ev.historicalEventId,
                    normalizedEventId = ev.normalizedEventId,
                    platformId = ev.platformId,
                    categoryId = ev.categoryId,
                    sourceEventId = ev.sourceEventId,
                    homeTeam = ev.homeTeamNormalized,
                    awayTeam = ev.awayTeamNormalized,
                    homeScore = ev.homeScore,
                    awayScore = ev.awayScore,
                    eventTimestampMs = eventTs,
                    resultAvailableAtMs = resultAvailTs,
                    payloadSha256 = ev.rawPayloadSha256,
                    sourceReference = ev.sourceReference,
                    isSynthetic = isSynth
                )
            )
        }

        val exclusions = ExclusionCounts(
            rejected = exRejected,
            duplicate = exDuplicate,
            unverified = exUnverified,
            incomplete = exIncomplete,
            conflicting = exConflicting,
            missingTimestamps = exMissingTimestamps,
            categoryMismatch = exCategoryMismatch,
            platformMismatch = exPlatformMismatch,
            crossPlatformDuplicate = exCrossPlatformDup
        )

        val scopedCount = allEvents.size - exCategoryMismatch - exPlatformMismatch
        val provenanceScorePct = if (scopedCount <= 0) {
            0
        } else {
            ((eligible.size.toDouble() / scopedCount.toDouble()) * 100.0).toInt().coerceIn(0, 100)
        }

        // Strict chronological ordering — never random split!
        val ordered = eligible.sortedWith(compareBy<EligibleMatchSample> { it.eventTimestampMs }.thenBy { it.historicalEventId })

        val totalEligible = ordered.size
        val trainEnd = (totalEligible * 0.60).toInt().coerceAtLeast(if (totalEligible >= 3) 1 else 0)
        val valEnd = (totalEligible * 0.80).toInt().coerceAtLeast(trainEnd + if (totalEligible - trainEnd >= 2) 1 else 0)

        val train = ordered.subList(0, trainEnd.coerceAtMost(totalEligible)).toList()
        val validation = if (trainEnd < valEnd && valEnd <= totalEligible) {
            ordered.subList(trainEnd, valEnd).toList()
        } else emptyList()
        val holdout = if (valEnd < totalEligible) {
            ordered.subList(valEnd, totalEligible).toList()
        } else emptyList()

        val backtestFolds = buildBacktestFolds(ordered, splitStrategy)
        val leakageFindings = detectLeakage(train, validation, holdout, backtestFolds)

        val blockingReasons = mutableListOf<String>()
        if (normalizedCategoryFilter == "all") {
            blockingReasons.add("Category isolation required: select a single category (scheduled_virtual, instant_virtual, or efootball) for production model training.")
        }
        if (totalEligible == 0) {
            blockingReasons.add("No verified completed events with valid timestamps found for category '$categoryScope' and platform '$platformScope'.")
        } else if (totalEligible < minRealSamplesOverride.coerceAtLeast(MIN_SAMPLES_ELIGIBLE)) {
            blockingReasons.add("Eligible sample count ($totalEligible) is below minimum required threshold (${minRealSamplesOverride.coerceAtLeast(MIN_SAMPLES_ELIGIBLE)}).")
        }
        if (train.size < MIN_PER_PARTITION || validation.size < MIN_PER_PARTITION || holdout.size < MIN_PER_PARTITION) {
            blockingReasons.add("Insufficient partition depth (train=${train.size}, val=${validation.size}, holdout=${holdout.size}; minimum $MIN_PER_PARTITION each).")
        }
        if (exMissingTimestamps > 0) {
            blockingReasons.add("$exMissingTimestamps record(s) excluded due to missing or reversed event/result timestamps.")
        }
        if (leakageFindings.isNotEmpty()) {
            blockingReasons.add("Temporal/event leakage detected: ${leakageFindings.first()}")
        }
        if (syntheticDetected) {
            blockingReasons.add("SYNTHETIC_TEST data detected: isolated for software testing only; strictly blocked from production approval.")
        }

        val eligibilityStatus = when {
            normalizedCategoryFilter == "all" && totalEligible >= MIN_SAMPLES_RESEARCH -> DatasetEligibilityStatus.RESEARCH_ONLY
            totalEligible == 0 -> DatasetEligibilityStatus.NOT_TRAINABLE
            leakageFindings.isNotEmpty() -> DatasetEligibilityStatus.NOT_TRAINABLE
            totalEligible < MIN_SAMPLES_RESEARCH -> DatasetEligibilityStatus.INSUFFICIENT_DATA
            totalEligible < minRealSamplesOverride.coerceAtLeast(MIN_SAMPLES_ELIGIBLE) -> DatasetEligibilityStatus.RESEARCH_ONLY
            train.size < MIN_PER_PARTITION || validation.size < MIN_PER_PARTITION || holdout.size < MIN_PER_PARTITION -> DatasetEligibilityStatus.INSUFFICIENT_DATA
            syntheticDetected -> DatasetEligibilityStatus.RESEARCH_ONLY
            else -> DatasetEligibilityStatus.ELIGIBLE
        }

        val fingerprint = computeFingerprint(categoryScope, platformScope, splitStrategy, ordered)
        val sourceRefs = ordered.map { "${it.platformId}:${it.historicalEventId}" }.take(200)

        return PreparedDatasetResult(
            snapshotId = "ds-${UUID.randomUUID().toString().take(12)}",
            snapshotName = snapshotName,
            categoryScope = categoryScope,
            platformScope = platformScope,
            splitStrategy = splitStrategy,
            eligibilityStatus = eligibilityStatus,
            isSyntheticOnly = syntheticDetected,
            totalScanned = allEvents.size,
            eligibleSamples = ordered,
            trainSamples = train,
            validationSamples = validation,
            holdoutSamples = holdout,
            backtestFolds = backtestFolds,
            exclusions = exclusions,
            leakageFindings = leakageFindings,
            blockingReasons = blockingReasons,
            provenanceScorePct = provenanceScorePct,
            datasetFingerprint = fingerprint,
            sourceRefs = sourceRefs,
            timeStartMs = ordered.firstOrNull()?.eventTimestampMs,
            timeEndMs = ordered.lastOrNull()?.eventTimestampMs,
            trainCutoffMs = train.lastOrNull()?.eventTimestampMs,
            valCutoffMs = validation.lastOrNull()?.eventTimestampMs
        )
    }

    private fun buildBacktestFolds(
        ordered: List<EligibleMatchSample>,
        strategy: SplitStrategy
    ): List<BacktestFold> {
        if (ordered.size < 18) return emptyList()
        val n = ordered.size
        val valSize = max(3, n / 6)
        val folds = mutableListOf<BacktestFold>()
        var idx = 0
        var endTrain = max(6, n / 2)
        while (endTrain + valSize <= n && folds.size < 4) {
            val startTrain = if (strategy == SplitStrategy.ROLLING_WINDOW) {
                (endTrain - max(6, n / 2)).coerceAtLeast(0)
            } else {
                0
            }
            val trainFold = ordered.subList(startTrain, endTrain).toList()
            val valFold = ordered.subList(endTrain, endTrain + valSize).toList()
            folds.add(
                BacktestFold(
                    foldIndex = idx++,
                    strategy = if (strategy == SplitStrategy.ROLLING_WINDOW) SplitStrategy.ROLLING_WINDOW else SplitStrategy.EXPANDING_WINDOW,
                    trainSamples = trainFold,
                    validationSamples = valFold,
                    maxTrainTimestampMs = trainFold.maxOf { it.resultAvailableAtMs },
                    minValidationTimestampMs = valFold.minOf { it.eventTimestampMs }
                )
            )
            endTrain += valSize
        }
        return folds
    }

    fun detectLeakage(
        train: List<EligibleMatchSample>,
        validation: List<EligibleMatchSample>,
        holdout: List<EligibleMatchSample>,
        folds: List<BacktestFold>
    ): List<String> {
        val findings = mutableListOf<String>()

        val trainIds = train.map { it.historicalEventId }.toSet()
        val valIds = validation.map { it.historicalEventId }.toSet()
        val holdIds = holdout.map { it.historicalEventId }.toSet()

        if ((trainIds intersect valIds).isNotEmpty()) {
            findings.add("Duplicate event IDs overlap between train and validation partitions.")
        }
        if ((trainIds intersect holdIds).isNotEmpty()) {
            findings.add("Duplicate event IDs overlap between train and holdout partitions.")
        }
        if ((valIds intersect holdIds).isNotEmpty()) {
            findings.add("Duplicate event IDs overlap between validation and holdout partitions.")
        }

        val trainKeys = train.map { it.eventKey }.toSet()
        val valKeys = validation.map { it.eventKey }.toSet()
        val holdKeys = holdout.map { it.eventKey }.toSet()
        if ((trainKeys intersect valKeys).isNotEmpty() || (trainKeys intersect holdKeys).isNotEmpty() || (valKeys intersect holdKeys).isNotEmpty()) {
            findings.add("Same-fixture event key leaked across chronological partitions.")
        }

        // Strict future-information check on event timestamps
        if (train.isNotEmpty() && validation.isNotEmpty()) {
            val maxTrainEvent = train.maxOf { it.eventTimestampMs }
            val minValEvent = validation.minOf { it.eventTimestampMs }
            if (minValEvent < maxTrainEvent) {
                findings.add("Chronological inversion between train (max=$maxTrainEvent) and validation (min=$minValEvent).")
            }
        }
        if (validation.isNotEmpty() && holdout.isNotEmpty()) {
            val maxValEvent = validation.maxOf { it.eventTimestampMs }
            val minHoldEvent = holdout.minOf { it.eventTimestampMs }
            if (minHoldEvent < maxValEvent) {
                findings.add("Chronological inversion between validation (max=$maxValEvent) and holdout (min=$minHoldEvent).")
            }
        }

        // Future result-availability leakage across folds
        folds.forEach { f ->
            val trainEventMax = f.trainSamples.maxOfOrNull { it.eventTimestampMs } ?: 0L
            val valEventMin = f.validationSamples.minOfOrNull { it.eventTimestampMs } ?: Long.MAX_VALUE
            if (valEventMin < trainEventMax) {
                findings.add("Backtest fold ${f.foldIndex} contains chronological inversion.")
            }
        }
        return findings
    }

    private fun computeFingerprint(
        categoryScope: String,
        platformScope: String,
        splitStrategy: SplitStrategy,
        ordered: List<EligibleMatchSample>
    ): String {
        val sb = StringBuilder()
        sb.append("omega.ds.v10|").append(categoryScope).append('|').append(platformScope).append('|').append(splitStrategy.id).append('|')
        ordered.forEach { s ->
            sb.append(s.historicalEventId).append(':')
                .append(s.eventTimestampMs).append(':')
                .append(s.homeScore).append('-').append(s.awayScore).append(':')
                .append(s.payloadSha256.take(12)).append(';')
        }
        return Phase10Utils.sha256(sb.toString())
    }

    fun toJsonArray(items: List<String>): String = JSONArray().apply {
        items.forEach { put(it) }
    }.toString()
}
