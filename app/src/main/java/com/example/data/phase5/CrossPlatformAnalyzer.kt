package com.example.data.phase5

import com.example.data.local.HistoricalEventRecordEntity
import com.example.data.local.PatternDiscoveryEntity
import org.json.JSONObject
import java.util.Locale

object CrossPlatformAnalyzer {

    fun comparePlatforms(
        platformA: String,
        platformB: String,
        categoryId: String,
        eventsA: List<HistoricalEventRecordEntity>,
        eventsB: List<HistoricalEventRecordEntity>,
        executionId: String,
        nowMs: Long
    ): Pair<CrossPlatformComparisonResult, PatternDiscoveryEntity?> {
        val sizeA = eventsA.size
        val sizeB = eventsB.size
        val hasSufficientEvidence = sizeA >= 10 && sizeB >= 10

        val distA = ScoreDistributionAnalyzer.computeDistribution(eventsA, platformA, categoryId)
        val distB = ScoreDistributionAnalyzer.computeDistribution(eventsB, platformB, categoryId)

        val avgGoalsA = if (sizeA > 0) eventsA.sumOf { (it.homeScore ?: 0) + (it.awayScore ?: 0) }.toDouble() / sizeA else 0.0
        val avgGoalsB = if (sizeB > 0) eventsB.sumOf { (it.homeScore ?: 0) + (it.awayScore ?: 0) }.toDouble() / sizeB else 0.0

        val topScoreA = distA.exactScoreCounts.maxByOrNull { it.value }?.key ?: "N/A"
        val topScoreB = distB.exactScoreCounts.maxByOrNull { it.value }?.key ?: "N/A"

        val summary = if (hasSufficientEvidence) {
            String.format(
                Locale.US,
                "Comparison: %s (N=%d, avg %.2f goals, %.1f%% draws) vs %s (N=%d, avg %.2f goals, %.1f%% draws). Top scorelines: %s vs %s.",
                platformA.uppercase(), sizeA, avgGoalsA, distA.drawPercentage,
                platformB.uppercase(), sizeB, avgGoalsB, distB.drawPercentage,
                topScoreA, topScoreB
            )
        } else {
            String.format(
                Locale.US,
                "Insufficient comparative evidence: %s has %d events, %s has %d events (minimum 10 required each for valid comparative distribution).",
                platformA.uppercase(), sizeA, platformB.uppercase(), sizeB
            )
        }

        val result = CrossPlatformComparisonResult(
            platformA = platformA,
            platformB = platformB,
            categoryId = categoryId,
            sampleSizeA = sizeA,
            sampleSizeB = sizeB,
            avgGoalsA = avgGoalsA,
            avgGoalsB = avgGoalsB,
            drawRateA = distA.drawPercentage,
            drawRateB = distB.drawPercentage,
            topScorelineA = topScoreA,
            topScorelineB = topScoreB,
            hasSufficientEvidence = hasSufficientEvidence,
            comparisonSummary = summary
        )

        var pattern: PatternDiscoveryEntity? = null
        if (sizeA >= 5 && sizeB >= 5) {
            val combinedSample = sizeA + sizeB
            val confidence = if (hasSufficientEvidence) PatternConfidenceClassification.evaluate(combinedSample).name else PatternConfidenceClassification.INSUFFICIENT_DATA.name

            val evidenceJson = JSONObject()
                .put("platformA", platformA)
                .put("sampleA", sizeA)
                .put("avgGoalsA", avgGoalsA)
                .put("drawRateA", distA.drawPercentage)
                .put("platformB", platformB)
                .put("sampleB", sizeB)
                .put("avgGoalsB", avgGoalsB)
                .put("drawRateB", distB.drawPercentage)
                .put("goalDiffDelta", Math.abs(avgGoalsA - avgGoalsB))
                .toString()

            pattern = PatternDiscoveryEntity(
                patternId = "pat-compare-$platformA-$platformB-$categoryId-$executionId",
                patternName = "Cross-Platform Comparison: ${platformA.uppercase()} vs ${platformB.uppercase()}",
                patternCategory = "CROSS_PLATFORM",
                platformScope = "$platformA,$platformB",
                categoryId = categoryId,
                sampleSize = combinedSample,
                occurrencesCount = Math.min(sizeA, sizeB),
                frequencyPercentage = if (combinedSample > 0) (Math.min(sizeA, sizeB).toDouble() / combinedSample) * 100.0 else 0.0,
                dateRangeStartMs = null,
                dateRangeEndMs = null,
                discoveredAtMs = nowMs,
                sourceCoverage = "Comparative evaluation between $platformA and $platformB",
                verificationCoverage = if (hasSufficientEvidence) "Sufficient sample" else "Insufficient sample (<10 each)",
                confidenceClassification = confidence,
                supportingEvidenceJson = evidenceJson,
                knownLimitations = "Independent virtual football RNG providers may vary. Cross-platform team mapping is descriptive and not merged.",
                datasetVersion = "omega-v6-vault",
                executionId = executionId
            )
        }

        return Pair(result, pattern)
    }
}
