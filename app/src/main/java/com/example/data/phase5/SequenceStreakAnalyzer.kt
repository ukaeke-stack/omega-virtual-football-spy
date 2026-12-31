package com.example.data.phase5

import com.example.data.local.HistoricalEventRecordEntity
import com.example.data.local.PatternDiscoveryEntity
import com.example.data.local.SequenceDiscoveryEntity
import org.json.JSONArray
import java.util.Locale
import java.util.UUID

object SequenceStreakAnalyzer {

    const val DISCLAIMER = "Historical streak descriptive observation only. Past sequences do not establish future outcomes or betting probabilities."

    fun discoverSequences(
        events: List<HistoricalEventRecordEntity>,
        platformId: String,
        categoryId: String,
        executionId: String,
        nowMs: Long
    ): Pair<List<SequenceDiscoveryEntity>, List<PatternDiscoveryEntity>> {
        val sequences = mutableListOf<SequenceDiscoveryEntity>()
        val discoveries = mutableListOf<PatternDiscoveryEntity>()
        val total = events.size
        if (total < 3) return Pair(sequences, discoveries)

        // Sort events chronologically ascending
        val chronological = events.sortedBy { it.scheduledKickoffMs ?: it.firstObservedAtMs }

        // 1. Consecutive Home Wins
        var currentHwStreak = 0
        var maxHwStreak = 0
        var hwStreakEvents = mutableListOf<String>()
        var bestHwEvents = listOf<String>()

        // 2. Consecutive Away Wins
        var currentAwStreak = 0
        var maxAwStreak = 0
        var awStreakEvents = mutableListOf<String>()
        var bestAwEvents = listOf<String>()

        // 3. Consecutive Draws
        var currentDrawStreak = 0
        var maxDrawStreak = 0
        var drawStreakEvents = mutableListOf<String>()
        var bestDrawEvents = listOf<String>()

        // 4. Consecutive High Scoring (>2.5)
        var currentOverStreak = 0
        var maxOverStreak = 0
        var overStreakEvents = mutableListOf<String>()
        var bestOverEvents = listOf<String>()

        // 5. Repeated exact scorelines
        var lastScore: String? = null
        var currentScoreStreak = 0
        var maxScoreStreak = 0
        var mostRepeatedScore = ""
        var scoreStreakEvents = mutableListOf<String>()
        var bestScoreEvents = listOf<String>()

        for (e in chronological) {
            val h = e.homeScore ?: 0
            val a = e.awayScore ?: 0
            val id = e.historicalEventId
            val tot = h + a
            val scoreKey = "$h-$a"

            // Home win streak
            if (h > a) {
                currentHwStreak++
                hwStreakEvents.add(id)
                if (currentHwStreak > maxHwStreak) {
                    maxHwStreak = currentHwStreak
                    bestHwEvents = hwStreakEvents.toList()
                }
            } else {
                currentHwStreak = 0
                hwStreakEvents = mutableListOf()
            }

            // Away win streak
            if (a > h) {
                currentAwStreak++
                awStreakEvents.add(id)
                if (currentAwStreak > maxAwStreak) {
                    maxAwStreak = currentAwStreak
                    bestAwEvents = awStreakEvents.toList()
                }
            } else {
                currentAwStreak = 0
                awStreakEvents = mutableListOf()
            }

            // Draw streak
            if (h == a) {
                currentDrawStreak++
                drawStreakEvents.add(id)
                if (currentDrawStreak > maxDrawStreak) {
                    maxDrawStreak = currentDrawStreak
                    bestDrawEvents = drawStreakEvents.toList()
                }
            } else {
                currentDrawStreak = 0
                drawStreakEvents = mutableListOf()
            }

            // Over 2.5 streak
            if (tot > 2) {
                currentOverStreak++
                overStreakEvents.add(id)
                if (currentOverStreak > maxOverStreak) {
                    maxOverStreak = currentOverStreak
                    bestOverEvents = overStreakEvents.toList()
                }
            } else {
                currentOverStreak = 0
                overStreakEvents = mutableListOf()
            }

            // Repeated scoreline
            if (scoreKey == lastScore) {
                currentScoreStreak++
                scoreStreakEvents.add(id)
                if (currentScoreStreak > maxScoreStreak) {
                    maxScoreStreak = currentScoreStreak
                    mostRepeatedScore = scoreKey
                    bestScoreEvents = scoreStreakEvents.toList()
                }
            } else {
                currentScoreStreak = 1
                lastScore = scoreKey
                scoreStreakEvents = mutableListOf(id)
            }
        }

        val startDate = chronological.firstOrNull()?.firstObservedAtMs
        val endDate = chronological.lastOrNull()?.firstObservedAtMs
        val verifiedPct = (events.count {
            val v = it.verificationStatus.uppercase()
            v == "VERIFIED" || v == "AUTOMATICALLY_VERIFIED"
        }.toDouble() / total) * 100.0
        val verLabel = if (verifiedPct >= 99.99) {
            "100% verified records"
        } else {
            "${String.format(Locale.US, "%.1f", verifiedPct)}% verified records"
        }
        val confidence = PatternConfidenceClassification.evaluate(total, verifiedPct)

        // Helper to record streak
        fun addStreak(
            type: String,
            name: String,
            length: Int,
            eventIds: List<String>
        ) {
            if (length >= 2) {
                val seqId = "seq-${type.lowercase()}-$platformId-$categoryId-$executionId"
                sequences.add(
                    SequenceDiscoveryEntity(
                        sequenceId = seqId,
                        sequenceName = name,
                        sequenceType = type,
                        platformId = platformId,
                        categoryId = categoryId,
                        teamNormalized = null,
                        sequenceLength = length,
                        occurrencesCount = 1,
                        sampleSize = total,
                        dateRangeStartMs = startDate,
                        dateRangeEndMs = endDate,
                        eventIdsJson = JSONArray(eventIds).toString(),
                        nonPredictiveDisclaimer = DISCLAIMER,
                        discoveredAtMs = nowMs
                    )
                )

                val pct = (length.toDouble() / total) * 100.0
                discoveries.add(
                    PatternDiscoveryEntity(
                        patternId = "pat-streak-${type.lowercase()}-$platformId-$categoryId-$executionId",
                        patternName = "$name ($length matches)",
                        patternCategory = "STREAK",
                        platformScope = platformId,
                        categoryId = categoryId,
                        sampleSize = total,
                        occurrencesCount = length,
                        frequencyPercentage = pct,
                        dateRangeStartMs = startDate,
                        dateRangeEndMs = endDate,
                        discoveredAtMs = nowMs,
                        sourceCoverage = "$platformId chronological timeline",
                        verificationCoverage = verLabel,
                        confidenceClassification = confidence.name,
                        supportingEvidenceJson = """{"streakLength":$length,"totalSampleSize":$total,"streakType":"$type"}""",
                        knownLimitations = DISCLAIMER,
                        datasetVersion = "omega-v6-vault",
                        executionId = executionId
                    )
                )
            }
        }

        addStreak("CONSECUTIVE_HOME_WINS", "Longest Consecutive Home Win Run", maxHwStreak, bestHwEvents)
        addStreak("CONSECUTIVE_AWAY_WINS", "Longest Consecutive Away Win Run", maxAwStreak, bestAwEvents)
        addStreak("CONSECUTIVE_DRAWS", "Longest Consecutive Draw Run", maxDrawStreak, bestDrawEvents)
        addStreak("HIGH_SCORING_RUN", "Consecutive Over 2.5 Goals Run", maxOverStreak, bestOverEvents)

        if (maxScoreStreak >= 2 && mostRepeatedScore.isNotBlank()) {
            addStreak("REPEATED_SCORELINE", "Repeated Exact Scoreline ($mostRepeatedScore)", maxScoreStreak, bestScoreEvents)
        }

        return Pair(sequences, discoveries)
    }
}
