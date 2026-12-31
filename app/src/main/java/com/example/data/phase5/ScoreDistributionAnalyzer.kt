package com.example.data.phase5

import com.example.data.local.HistoricalEventRecordEntity
import com.example.data.local.PatternDiscoveryEntity
import java.util.Locale
import java.util.UUID

object ScoreDistributionAnalyzer {

    fun computeDistribution(
        events: List<HistoricalEventRecordEntity>,
        platformScope: String,
        categoryId: String
    ): ScoreDistributionAnalysis {
        val total = events.size
        if (total == 0) {
            return ScoreDistributionAnalysis(
                platformScope = platformScope,
                categoryId = categoryId,
                totalMatches = 0,
                exactScoreCounts = emptyMap(),
                exactScorePercentages = emptyMap(),
                homeGoalsDistribution = emptyMap(),
                awayGoalsDistribution = emptyMap(),
                totalGoalsDistribution = emptyMap(),
                goalDifferenceDistribution = emptyMap(),
                homeWinsCount = 0,
                homeWinPercentage = 0.0,
                drawsCount = 0,
                drawPercentage = 0.0,
                awayWinsCount = 0,
                awayWinPercentage = 0.0,
                over25Count = 0,
                over25Percentage = 0.0,
                under25Count = 0,
                under25Percentage = 0.0
            )
        }

        val exactCounts = mutableMapOf<String, Int>()
        val homeGoals = mutableMapOf<Int, Int>()
        val awayGoals = mutableMapOf<Int, Int>()
        val totalGoals = mutableMapOf<Int, Int>()
        val goalDiffs = mutableMapOf<Int, Int>()

        var homeWins = 0
        var draws = 0
        var awayWins = 0
        var over25 = 0
        var under25 = 0

        for (e in events) {
            val h = e.homeScore ?: 0
            val a = e.awayScore ?: 0
            val scoreKey = "$h-$a"
            exactCounts[scoreKey] = (exactCounts[scoreKey] ?: 0) + 1
            homeGoals[h] = (homeGoals[h] ?: 0) + 1
            awayGoals[a] = (awayGoals[a] ?: 0) + 1

            val tot = h + a
            totalGoals[tot] = (totalGoals[tot] ?: 0) + 1

            val diff = h - a
            goalDiffs[diff] = (goalDiffs[diff] ?: 0) + 1

            when {
                h > a -> homeWins++
                h == a -> draws++
                else -> awayWins++
            }

            if (tot > 2) over25++ else under25++
        }

        val exactPercentages = exactCounts.mapValues { (it.value.toDouble() / total) * 100.0 }

        return ScoreDistributionAnalysis(
            platformScope = platformScope,
            categoryId = categoryId,
            totalMatches = total,
            exactScoreCounts = exactCounts,
            exactScorePercentages = exactPercentages,
            homeGoalsDistribution = homeGoals,
            awayGoalsDistribution = awayGoals,
            totalGoalsDistribution = totalGoals,
            goalDifferenceDistribution = goalDiffs,
            homeWinsCount = homeWins,
            homeWinPercentage = (homeWins.toDouble() / total) * 100.0,
            drawsCount = draws,
            drawPercentage = (draws.toDouble() / total) * 100.0,
            awayWinsCount = awayWins,
            awayWinPercentage = (awayWins.toDouble() / total) * 100.0,
            over25Count = over25,
            over25Percentage = (over25.toDouble() / total) * 100.0,
            under25Count = under25,
            under25Percentage = (under25.toDouble() / total) * 100.0
        )
    }

    fun extractScorelinePatterns(
        analysis: ScoreDistributionAnalysis,
        executionId: String,
        nowMs: Long,
        verifiedCoveragePct: Double = 100.0
    ): List<PatternDiscoveryEntity> {
        val list = mutableListOf<PatternDiscoveryEntity>()
        if (analysis.totalMatches == 0) return list

        val confidence = PatternConfidenceClassification.evaluate(analysis.totalMatches, verifiedCoveragePct)
        val verLabel = if (verifiedCoveragePct >= 99.99) {
            "100% verified completed event records"
        } else {
            "${String.format(Locale.US, "%.1f", verifiedCoveragePct)}% verified (${String.format(Locale.US, "%.1f", 100.0 - verifiedCoveragePct)}% partially verified)"
        }

        // Top 3 scorelines
        val topScorelines = analysis.exactScoreCounts.entries
            .sortedByDescending { it.value }
            .take(3)

        topScorelines.forEach { (score, count) ->
            val pct = analysis.exactScorePercentages[score] ?: 0.0
            val patternId = "pat-score-${analysis.platformScope}-${analysis.categoryId}-$score-$executionId"
            list.add(
                PatternDiscoveryEntity(
                    patternId = patternId,
                    patternName = "Frequent Scoreline ($score)",
                    patternCategory = "SCORE_DISTRIBUTION",
                    platformScope = analysis.platformScope,
                    categoryId = analysis.categoryId,
                    sampleSize = analysis.totalMatches,
                    occurrencesCount = count,
                    frequencyPercentage = pct,
                    dateRangeStartMs = null,
                    dateRangeEndMs = null,
                    discoveredAtMs = nowMs,
                    sourceCoverage = "Verified historical events in ${analysis.platformScope.uppercase()}",
                    verificationCoverage = verLabel,
                    confidenceClassification = confidence.name,
                    supportingEvidenceJson = """{"scoreline":"$score","count":$count,"total":${analysis.totalMatches},"pct":${String.format(Locale.US, "%.2f", pct)}}""",
                    knownLimitations = "Historical descriptive observation only; virtual engine seed resets or updates may alter future scoreline frequencies.",
                    datasetVersion = "omega-v6-vault",
                    executionId = executionId
                )
            )
        }

        // Draw tendency pattern
        if (analysis.totalMatches >= 5) {
            val drawPct = analysis.drawPercentage
            list.add(
                PatternDiscoveryEntity(
                    patternId = "pat-draw-${analysis.platformScope}-${analysis.categoryId}-$executionId",
                    patternName = "Draw Rate Tendency (${String.format(Locale.US, "%.1f", drawPct)}%)",
                    patternCategory = "SCORE_DISTRIBUTION",
                    platformScope = analysis.platformScope,
                    categoryId = analysis.categoryId,
                    sampleSize = analysis.totalMatches,
                    occurrencesCount = analysis.drawsCount,
                    frequencyPercentage = drawPct,
                    dateRangeStartMs = null,
                    dateRangeEndMs = null,
                    discoveredAtMs = nowMs,
                    sourceCoverage = "Category ${analysis.categoryId} on ${analysis.platformScope}",
                    verificationCoverage = verLabel,
                    confidenceClassification = confidence.name,
                    supportingEvidenceJson = """{"draws":${analysis.drawsCount},"total":${analysis.totalMatches},"drawPct":${String.format(Locale.US, "%.2f", drawPct)}}""",
                    knownLimitations = "Sample bounded to available historical window. Non-predictive.",
                    datasetVersion = "omega-v6-vault",
                    executionId = executionId
                )
            )
        }

        return list
    }
}
