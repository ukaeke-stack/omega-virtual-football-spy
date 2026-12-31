package com.example.data.phase6

import com.example.data.local.HistoricalEventRecordEntity
import com.example.data.local.StatisticalAnomalyResultEntity
import java.util.UUID
import kotlin.math.abs

object StatisticalAnomalyAnalyzer {

    private const val NON_FRAUD_NOTE =
        "Statistical anomaly only — reflects deviation from historical baseline and does NOT constitute proof of manipulation, fraud, or wrongdoing."

    fun detect(
        executionId: String,
        platformScope: String,
        categoryId: String,
        events: List<HistoricalEventRecordEntity>,
        config: StatisticalConfig,
        crossComparisons: List<CrossPlatformStatComparison>,
        detectedAtMs: Long
    ): List<StatisticalAnomalyResultEntity> {
        val anomalies = mutableListOf<StatisticalAnomalyResultEntity>()
        val scored = events.filter { it.homeScore != null && it.awayScore != null }
        val n = scored.size
        if (n < 10) return anomalies

        val totals = scored.map { (it.homeScore!! + it.awayScore!!).toDouble() }
        val meanGoals = StatisticalMath.mean(totals)
        val sdGoals = StatisticalMath.stdDev(totals)
        val sortedTotals = totals.sorted()
        val q1 = StatisticalMath.percentile(sortedTotals, 25.0)
        val q3 = StatisticalMath.percentile(sortedTotals, 75.0)
        val iqr = q3 - q1

        // 1. Z-Score Outliers (requires n >= 15 and sd > 0)
        if (n >= 15 && sdGoals > 0.0) {
            scored.forEach { e ->
                val tot = (e.homeScore!! + e.awayScore!!).toDouble()
                val z = (tot - meanGoals) / sdGoals
                if (abs(z) >= config.zScoreThreshold) {
                    anomalies += StatisticalAnomalyResultEntity(
                        statAnomalyId = "sanom-${UUID.randomUUID().toString().take(12)}",
                        executionId = executionId,
                        platformScope = e.platformId,
                        categoryId = e.categoryId,
                        eventId = e.historicalEventId,
                        detectionMethod = "Z_SCORE",
                        metricName = "TOTAL_GOALS",
                        baselineDescription = "mean=${fmt(meanGoals)}, sd=${fmt(sdGoals)} (n=$n)",
                        observedValue = "${e.homeScore}-${e.awayScore} (total=${tot.toInt()}, z=${fmt(z)})",
                        thresholdDescription = "|z| >= ${fmt(config.zScoreThreshold)}",
                        statisticValue = round4(z),
                        sampleSize = n,
                        severity = if (abs(z) >= config.zScoreThreshold + 1.0) "SIGNIFICANT" else "MODERATE",
                        limitationNote = "Assumes approximate normality of goal totals; discrete counts may produce false positives in small samples. $NON_FRAUD_NOTE",
                        detectedAtMs = detectedAtMs
                    )
                }
            }
        }

        // 2. IQR Outlier Detection (Tukey fences, requires IQR > 0)
        if (iqr > 0.0) {
            val lowerFence = q1 - config.iqrMultiplier * iqr
            val upperFence = q3 + config.iqrMultiplier * iqr
            scored.forEach { e ->
                val tot = (e.homeScore!! + e.awayScore!!).toDouble()
                if (tot < lowerFence || tot > upperFence) {
                    val dist = if (tot > upperFence) tot - upperFence else lowerFence - tot
                    anomalies += StatisticalAnomalyResultEntity(
                        statAnomalyId = "sanom-${UUID.randomUUID().toString().take(12)}",
                        executionId = executionId,
                        platformScope = e.platformId,
                        categoryId = e.categoryId,
                        eventId = e.historicalEventId,
                        detectionMethod = "IQR_OUTLIER",
                        metricName = "TOTAL_GOALS",
                        baselineDescription = "Q1=${fmt(q1)}, Q3=${fmt(q3)}, IQR=${fmt(iqr)} (n=$n)",
                        observedValue = "${e.homeScore}-${e.awayScore} (total=${tot.toInt()})",
                        thresholdDescription = "Outside [${fmt(lowerFence)}, ${fmt(upperFence)}] (${config.iqrMultiplier}×IQR)",
                        statisticValue = round4(dist),
                        sampleSize = n,
                        severity = if (dist >= 2.0) "SIGNIFICANT" else "MODERATE",
                        limitationNote = "Non-parametric Tukey fence outlier test. Discrete goal ties can narrow IQR. $NON_FRAUD_NOTE",
                        detectedAtMs = detectedAtMs
                    )
                }
            }
        }

        // 3. Frequency Spike (exact scoreline concentration)
        if (n >= config.anomalyScorelineMinSample) {
            val scoreCounts = scored.groupingBy { "${it.homeScore}-${it.awayScore}" }.eachCount()
            scoreCounts.forEach { (score, cnt) ->
                val pct = cnt * 100.0 / n
                if (pct >= config.anomalyScorelineFreqPct) {
                    anomalies += StatisticalAnomalyResultEntity(
                        statAnomalyId = "sanom-${UUID.randomUUID().toString().take(12)}",
                        executionId = executionId,
                        platformScope = platformScope,
                        categoryId = categoryId,
                        eventId = null,
                        detectionMethod = "FREQUENCY_SPIKE",
                        metricName = "EXACT_SCORELINE_SHARE",
                        baselineDescription = "Scoreline share among n=$n eligible matches",
                        observedValue = "$score occurred $cnt/$n times (${fmt(pct)}%)",
                        thresholdDescription = "share >= ${fmt(config.anomalyScorelineFreqPct)}% (min n=${config.anomalyScorelineMinSample})",
                        statisticValue = round4(pct),
                        sampleSize = n,
                        severity = if (pct >= config.anomalyScorelineFreqPct + 15.0) "SIGNIFICANT" else "MODERATE",
                        limitationNote = "Concentration check only; reflects sample composition. $NON_FRAUD_NOTE",
                        detectedAtMs = detectedAtMs
                    )
                }
            }
        }

        // 4. Distribution Deviation (outcome balance vs uniform 1/3 chi-square statistic, df=2)
        if (n >= 20) {
            val h = scored.count { it.homeScore!! > it.awayScore!! }.toDouble()
            val d = scored.count { it.homeScore!! == it.awayScore!! }.toDouble()
            val a = scored.count { it.homeScore!! < it.awayScore!! }.toDouble()
            val expected = n / 3.0
            val chiSq = ((h - expected) * (h - expected) + (d - expected) * (d - expected) + (a - expected) * (a - expected)) / expected
            if (chiSq >= 9.21) { // p < 0.01 critical value for df=2
                anomalies += StatisticalAnomalyResultEntity(
                    statAnomalyId = "sanom-${UUID.randomUUID().toString().take(12)}",
                    executionId = executionId,
                    platformScope = platformScope,
                    categoryId = categoryId,
                    eventId = null,
                    detectionMethod = "DISTRIBUTION_DEVIATION",
                    metricName = "OUTCOME_CHI_SQUARE",
                    baselineDescription = "Uniform H/D/A expectation (${fmt(expected)} each, n=$n)",
                    observedValue = "H=${h.toInt()}, D=${d.toInt()}, A=${a.toInt()} (χ²=${fmt(chiSq)})",
                    thresholdDescription = "χ² >= 9.21 (df=2, α=0.01 reference)",
                    statisticValue = round4(chiSq),
                    sampleSize = n,
                    severity = "MODERATE",
                    limitationNote = "Football outcomes are naturally non-uniform (home advantage / draw rates); deviation highlights skew vs flat baseline only. $NON_FRAUD_NOTE",
                    detectedAtMs = detectedAtMs
                )
            }
        }

        // 5. Temporal Change (strictly backward-looking sliding window comparison)
        val ordered = scored.sortedBy { e ->
            val k = e.scheduledKickoffMs
            if (k != null && k > 0L) k else e.firstObservedAtMs
        }
        val w = config.rollingWindowSize.coerceIn(3, 25)
        if (ordered.size >= w * 2) {
            val prior = ordered.subList(ordered.size - w * 2, ordered.size - w).map { (it.homeScore!! + it.awayScore!!).toDouble() }
            val recent = ordered.subList(ordered.size - w, ordered.size).map { (it.homeScore!! + it.awayScore!!).toDouble() }
            val priorMean = StatisticalMath.mean(prior)
            val recentMean = StatisticalMath.mean(recent)
            val priorSd = StatisticalMath.stdDev(prior).coerceAtLeast(0.5)
            val shiftZ = abs(recentMean - priorMean) / priorSd
            if (shiftZ >= 2.0) {
                anomalies += StatisticalAnomalyResultEntity(
                    statAnomalyId = "sanom-${UUID.randomUUID().toString().take(12)}",
                    executionId = executionId,
                    platformScope = platformScope,
                    categoryId = categoryId,
                    eventId = null,
                    detectionMethod = "TEMPORAL_CHANGE",
                    metricName = "ROLLING_TOTAL_GOALS_SHIFT",
                    baselineDescription = "Prior $w events mean=${fmt(priorMean)}, sd=${fmt(priorSd)}",
                    observedValue = "Latest $w events mean=${fmt(recentMean)} (shift=${fmt(shiftZ)} SD)",
                    thresholdDescription = "|mean_diff| / prior_sd >= 2.00",
                    statisticValue = round4(shiftZ),
                    sampleSize = w * 2,
                    severity = "INFORMATIONAL",
                    limitationNote = "Small rolling windows are noisy; backward-looking comparison only. $NON_FRAUD_NOTE",
                    detectedAtMs = detectedAtMs
                )
            }
        }

        // 6. Cross-Platform Deviation (Jensen-Shannon divergence on outcomes or total goals)
        crossComparisons.filter { it.isComparable && it.comparisonType == "PLATFORM_WITHIN_CATEGORY" }.forEach { cmp ->
            if (cmp.outcomeJsd >= 0.15 || abs(cmp.meanGoalsDiff) >= 0.8) {
                anomalies += StatisticalAnomalyResultEntity(
                    statAnomalyId = "sanom-${UUID.randomUUID().toString().take(12)}",
                    executionId = executionId,
                    platformScope = "${cmp.labelA}_vs_${cmp.labelB}",
                    categoryId = cmp.scopeContext,
                    eventId = null,
                    detectionMethod = "CROSS_PLATFORM_DEVIATION",
                    metricName = "PLATFORM_DISTRIBUTION_JSD",
                    baselineDescription = "${cmp.labelA} (n=${cmp.sampleSizeA}, mean=${fmt(cmp.meanGoalsA)}) vs ${cmp.labelB} (n=${cmp.sampleSizeB}, mean=${fmt(cmp.meanGoalsB)})",
                    observedValue = "JSD=${fmt(cmp.outcomeJsd, 3)}, Δmean=${fmt(cmp.meanGoalsDiff)}",
                    thresholdDescription = "JSD >= 0.150 or |Δmean| >= 0.80",
                    statisticValue = round4(cmp.outcomeJsd),
                    sampleSize = cmp.sampleSizeA + cmp.sampleSizeB,
                    severity = if (cmp.outcomeJsd >= 0.25) "SIGNIFICANT" else "MODERATE",
                    limitationNote = "Cross-platform divergence may reflect distinct match schedules, engines, or sampling windows. $NON_FRAUD_NOTE",
                    detectedAtMs = detectedAtMs
                )
            }
        }

        return anomalies
    }
}
