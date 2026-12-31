package com.example.data.phase5

import org.json.JSONObject

data class PatternAnalysisConfig(
    val datasetVersion: String = "omega-v6-vault",
    val minLowSampleSize: Int = 10,
    val minModerateSampleSize: Int = 30,
    val minHighSampleSize: Int = 100,
    val minHighVerificationPct: Double = 90.0,
    val minCrossPlatformSampleEach: Int = 10,
    val anomalyGoalMarginThreshold: Int = 5,
    val anomalyTotalGoalsThreshold: Int = 7,
    val anomalyScorelineFreqThresholdPct: Double = 35.0,
    val anomalyScorelineMinSample: Int = 15
) {
    fun toJson(): String = JSONObject()
        .put("datasetVersion", datasetVersion)
        .put("minLowSampleSize", minLowSampleSize)
        .put("minModerateSampleSize", minModerateSampleSize)
        .put("minHighSampleSize", minHighSampleSize)
        .put("minHighVerificationPct", minHighVerificationPct)
        .put("minCrossPlatformSampleEach", minCrossPlatformSampleEach)
        .put("anomalyGoalMarginThreshold", anomalyGoalMarginThreshold)
        .put("anomalyTotalGoalsThreshold", anomalyTotalGoalsThreshold)
        .put("anomalyScorelineFreqThresholdPct", anomalyScorelineFreqThresholdPct)
        .put("anomalyScorelineMinSample", anomalyScorelineMinSample)
        .toString()
}

enum class PatternConfidenceClassification(val label: String, val minSampleSize: Int) {
    INSUFFICIENT_DATA("Insufficient Data (< 10 events)", 0),
    LOW("Low Confidence (10 - 29 events)", 10),
    MODERATE("Moderate Confidence (30 - 99 events)", 30),
    HIGH("High Confidence (100+ events)", 100);

    companion object {
        fun evaluate(
            sampleSize: Int,
            verificationCoveragePercent: Double = 100.0,
            config: PatternAnalysisConfig = PatternAnalysisConfig()
        ): PatternConfidenceClassification {
            return when {
                sampleSize < config.minLowSampleSize -> INSUFFICIENT_DATA
                sampleSize < config.minModerateSampleSize -> LOW
                sampleSize < config.minHighSampleSize -> MODERATE
                else -> if (verificationCoveragePercent >= config.minHighVerificationPct) HIGH else MODERATE
            }
        }
    }
}

data class ScoreDistributionAnalysis(
    val platformScope: String,
    val categoryId: String,
    val totalMatches: Int,
    val exactScoreCounts: Map<String, Int>, // "1-1" -> 15
    val exactScorePercentages: Map<String, Double>, // "1-1" -> 18.75
    val homeGoalsDistribution: Map<Int, Int>, // 0 -> 20, 1 -> 40
    val awayGoalsDistribution: Map<Int, Int>,
    val totalGoalsDistribution: Map<Int, Int>, // 2 -> 25
    val goalDifferenceDistribution: Map<Int, Int>, // 0 -> 22, 1 -> 30
    val homeWinsCount: Int,
    val homeWinPercentage: Double,
    val drawsCount: Int,
    val drawPercentage: Double,
    val awayWinsCount: Int,
    val awayWinPercentage: Double,
    val over25Count: Int,
    val over25Percentage: Double,
    val under25Count: Int,
    val under25Percentage: Double
) {
    fun toJson(): String {
        val root = JSONObject()
        root.put("platformScope", platformScope)
        root.put("categoryId", categoryId)
        root.put("totalMatches", totalMatches)
        root.put("homeWins", homeWinsCount)
        root.put("homeWinPct", homeWinPercentage)
        root.put("draws", drawsCount)
        root.put("drawPct", drawPercentage)
        root.put("awayWins", awayWinsCount)
        root.put("awayWinPct", awayWinPercentage)
        root.put("over25Pct", over25Percentage)
        root.put("under25Pct", under25Percentage)

        val scoresJson = JSONObject()
        exactScoreCounts.entries.sortedByDescending { it.value }.take(10).forEach { (score, count) ->
            val pct = exactScorePercentages[score] ?: 0.0
            scoresJson.put(score, "$count (${String.format(java.util.Locale.US, "%.1f", pct)}%)")
        }
        root.put("topScorelines", scoresJson)
        return root.toString()
    }
}

data class CrossPlatformComparisonResult(
    val platformA: String,
    val platformB: String,
    val categoryId: String,
    val sampleSizeA: Int,
    val sampleSizeB: Int,
    val avgGoalsA: Double,
    val avgGoalsB: Double,
    val drawRateA: Double,
    val drawRateB: Double,
    val topScorelineA: String,
    val topScorelineB: String,
    val hasSufficientEvidence: Boolean,
    val comparisonSummary: String
)

data class ExclusionSummary(
    val examinedTotal: Int,
    val eligibleTotal: Int,
    val excludedTotal: Int,
    val unverifiedCount: Int,
    val missingScoreCount: Int,
    val invalidTimestampCount: Int,
    val duplicateCount: Int = 0,
    val outOfScopeCount: Int = 0
) {
    fun toJson(): String {
        return JSONObject()
            .put("unverified", unverifiedCount)
            .put("missing_score", missingScoreCount)
            .put("invalid_timestamp", invalidTimestampCount)
            .put("duplicate_event", duplicateCount)
            .put("out_of_scope", outOfScopeCount)
            .toString()
    }
}
