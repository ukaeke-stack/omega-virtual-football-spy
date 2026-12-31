package com.example.data.phase6

import com.example.data.local.HistoricalEventRecordEntity
import com.example.data.local.StatisticalDistributionEntity
import java.util.UUID
import org.json.JSONObject

object DistributionStatsAnalyzer {

    fun analyzeAllMetrics(
        executionId: String,
        platformScope: String,
        categoryId: String,
        events: List<HistoricalEventRecordEntity>,
        missingRatePct: Double,
        verifiedCoveragePct: Double,
        config: StatisticalConfig,
        computedAtMs: Long
    ): List<StatisticalDistributionEntity> {
        val scored = events.filter { it.homeScore != null && it.awayScore != null }
        if (scored.isEmpty()) return emptyList()

        val homeGoals = scored.map { it.homeScore!!.toDouble() }
        val awayGoals = scored.map { it.awayScore!!.toDouble() }
        val totalGoals = scored.map { (it.homeScore!! + it.awayScore!!).toDouble() }
        val goalDiffs = scored.map { (it.homeScore!! - it.awayScore!!).toDouble() }
        val scorelines = scored.map { "${it.homeScore}-${it.awayScore}" }

        val (reliability, _) = StatisticalReliability.evaluate(
            sampleSize = scored.size,
            missingRatePct = missingRatePct,
            verifiedCoveragePct = verifiedCoveragePct,
            config = config
        )

        val results = mutableListOf<StatisticalDistributionEntity>()
        results += numericDistribution(
            executionId, platformScope, categoryId, "HOME_GOALS",
            homeGoals, reliability.name, "Sample variance uses Bessel correction (n-1) when n>=2. Underlying n=${scored.size}.", computedAtMs
        )
        results += numericDistribution(
            executionId, platformScope, categoryId, "AWAY_GOALS",
            awayGoals, reliability.name, "Sample variance uses Bessel correction (n-1) when n>=2. Underlying n=${scored.size}.", computedAtMs
        )
        results += numericDistribution(
            executionId, platformScope, categoryId, "TOTAL_GOALS",
            totalGoals, reliability.name, "Sum of home and away goals for verified final results only. n=${scored.size}.", computedAtMs
        )
        results += numericDistribution(
            executionId, platformScope, categoryId, "GOAL_DIFFERENCE",
            goalDiffs, reliability.name, "Signed difference (home - away goals). Positive favors home side. n=${scored.size}.", computedAtMs
        )

        // Scoreline frequency categorical distribution summarized by total-goals numerics for scale
        val scoreCounts = scorelines.groupingBy { it }.eachCount()
            .entries.sortedWith(compareByDescending<Map.Entry<String, Int>> { it.value }.thenBy { it.key })
        val freqJson = JSONObject()
        scoreCounts.forEach { (score, cnt) ->
            freqJson.put(score, JSONObject()
                .put("count", cnt)
                .put("pct", round4(cnt * 100.0 / scored.size))
            )
        }
        val totalSorted = totalGoals.sorted()
        val q1 = StatisticalMath.percentile(totalSorted, 25.0)
        val q3 = StatisticalMath.percentile(totalSorted, 75.0)
        results += StatisticalDistributionEntity(
            distributionId = "dist-${UUID.randomUUID().toString().take(12)}",
            executionId = executionId,
            platformScope = platformScope,
            categoryId = categoryId,
            metricName = "SCORELINE_FREQ",
            sampleSize = scored.size,
            meanValue = round4(StatisticalMath.mean(totalGoals)),
            medianValue = round4(StatisticalMath.median(totalSorted)),
            modeLabel = StatisticalMath.modeLabel(scorelines),
            varianceValue = round4(StatisticalMath.sampleVariance(totalGoals)),
            stdDevValue = round4(StatisticalMath.stdDev(totalGoals)),
            q1Value = round4(q1),
            q3Value = round4(q3),
            iqrValue = round4(q3 - q1),
            minValue = round4(totalSorted.first()),
            maxValue = round4(totalSorted.last()),
            percentilesJson = buildPercentilesJson(totalSorted),
            frequencyMapJson = freqJson.toString(),
            reliabilityRating = reliability.name,
            assumptionsNote = "Categorical exact scoreline frequencies (numeric summary reflects total goals). Observed descriptive counts only; n=${scored.size}.",
            computedAtMs = computedAtMs
        )
        return results
    }

    private fun numericDistribution(
        executionId: String,
        platformScope: String,
        categoryId: String,
        metricName: String,
        values: List<Double>,
        reliabilityRating: String,
        assumptionsNote: String,
        computedAtMs: Long
    ): StatisticalDistributionEntity {
        val sorted = values.sorted()
        val q1 = StatisticalMath.percentile(sorted, 25.0)
        val q3 = StatisticalMath.percentile(sorted, 75.0)
        val labels = values.map { it.toInt().toString() }
        val counts = labels.groupingBy { it }.eachCount().toSortedMap(compareBy { it.toIntOrNull() ?: 0 })
        val freqJson = JSONObject()
        counts.forEach { (k, v) ->
            freqJson.put(k, JSONObject()
                .put("count", v)
                .put("pct", round4(v * 100.0 / values.size))
            )
        }
        return StatisticalDistributionEntity(
            distributionId = "dist-${UUID.randomUUID().toString().take(12)}",
            executionId = executionId,
            platformScope = platformScope,
            categoryId = categoryId,
            metricName = metricName,
            sampleSize = values.size,
            meanValue = round4(StatisticalMath.mean(values)),
            medianValue = round4(StatisticalMath.median(sorted)),
            modeLabel = StatisticalMath.modeLabel(labels),
            varianceValue = round4(StatisticalMath.sampleVariance(values)),
            stdDevValue = round4(StatisticalMath.stdDev(values)),
            q1Value = round4(q1),
            q3Value = round4(q3),
            iqrValue = round4(q3 - q1),
            minValue = round4(sorted.first()),
            maxValue = round4(sorted.last()),
            percentilesJson = buildPercentilesJson(sorted),
            frequencyMapJson = freqJson.toString(),
            reliabilityRating = reliabilityRating,
            assumptionsNote = assumptionsNote,
            computedAtMs = computedAtMs
        )
    }

    private fun buildPercentilesJson(sorted: List<Double>): String = JSONObject()
        .put("p10", round4(StatisticalMath.percentile(sorted, 10.0)))
        .put("p25", round4(StatisticalMath.percentile(sorted, 25.0)))
        .put("p50", round4(StatisticalMath.percentile(sorted, 50.0)))
        .put("p75", round4(StatisticalMath.percentile(sorted, 75.0)))
        .put("p90", round4(StatisticalMath.percentile(sorted, 90.0)))
        .put("p95", round4(StatisticalMath.percentile(sorted, 95.0)))
        .toString()
}
