package com.example.data.phase6

import java.security.MessageDigest
import java.util.Locale
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.log2
import kotlin.math.sqrt
import org.json.JSONObject

enum class StatisticalReliability(val label: String, val minSampleSize: Int) {
    INSUFFICIENT_DATA("Insufficient Data", 0),
    LOW_RELIABILITY("Low Reliability", 10),
    MODERATE_RELIABILITY("Moderate Reliability", 30),
    HIGH_RELIABILITY("High Reliability", 100);

    companion object {
        fun evaluate(
            sampleSize: Int,
            missingRatePct: Double,
            verifiedCoveragePct: Double,
            config: StatisticalConfig = StatisticalConfig()
        ): Pair<StatisticalReliability, String> {
            return when {
                sampleSize < config.minLowReliabilitySample ->
                    INSUFFICIENT_DATA to "Sample size n=$sampleSize is below minimum threshold (${config.minLowReliabilitySample}). Results are descriptive only."
                sampleSize < config.minModerateReliabilitySample ->
                    LOW_RELIABILITY to "Sample size n=$sampleSize satisfies minimum (${config.minLowReliabilitySample}) but is below moderate threshold (${config.minModerateReliabilitySample})."
                missingRatePct > 25.0 || verifiedCoveragePct < 80.0 ->
                    LOW_RELIABILITY to "Downgraded due to missing-data rate (${fmt(missingRatePct)}%) or verified coverage (${fmt(verifiedCoveragePct)}%)."
                sampleSize < config.minHighReliabilitySample ->
                    MODERATE_RELIABILITY to "Sample size n=$sampleSize with ${fmt(verifiedCoveragePct)}% verified coverage and ${fmt(missingRatePct)}% missing rate."
                verifiedCoveragePct >= 95.0 && missingRatePct <= 5.0 ->
                    HIGH_RELIABILITY to "Sample size n=$sampleSize (>=${config.minHighReliabilitySample}), verified coverage ${fmt(verifiedCoveragePct)}% (>=95%), missing rate ${fmt(missingRatePct)}% (<=5%)."
                else ->
                    MODERATE_RELIABILITY to "Sample size n=$sampleSize meets high threshold, but held at MODERATE (verified ${fmt(verifiedCoveragePct)}%, missing ${fmt(missingRatePct)}%)."
            }
        }
    }
}

data class BayesianPriorSpec(
    val label: String,
    val alpha: Double,
    val beta: Double,
    val description: String
)

data class StatisticalConfig(
    val configVersion: String = "omega-p6-v1",
    val priorLabel: String = "UNIFORM_BETA_1_1",
    val priorAlpha: Double = 1.0,
    val priorBeta: Double = 1.0,
    val rollingWindowSize: Int = 5,
    val zScoreThreshold: Double = 2.5,
    val iqrMultiplier: Double = 1.5,
    val anomalyScorelineFreqPct: Double = 35.0,
    val anomalyScorelineMinSample: Int = 15,
    val minComparablePlatformSample: Int = 10,
    val minLowReliabilitySample: Int = 10,
    val minModerateReliabilitySample: Int = 30,
    val minHighReliabilitySample: Int = 100,
    val defaultMonteCarloRuns: Int = 1000
) {
    fun toJson(): String = JSONObject()
        .put("configVersion", configVersion)
        .put("priorLabel", priorLabel)
        .put("priorAlpha", priorAlpha)
        .put("priorBeta", priorBeta)
        .put("rollingWindowSize", rollingWindowSize)
        .put("zScoreThreshold", zScoreThreshold)
        .put("iqrMultiplier", iqrMultiplier)
        .put("anomalyScorelineFreqPct", anomalyScorelineFreqPct)
        .put("anomalyScorelineMinSample", anomalyScorelineMinSample)
        .put("minComparablePlatformSample", minComparablePlatformSample)
        .put("minLowReliabilitySample", minLowReliabilitySample)
        .put("minModerateReliabilitySample", minModerateReliabilitySample)
        .put("minHighReliabilitySample", minHighReliabilitySample)
        .put("defaultMonteCarloRuns", defaultMonteCarloRuns)
        .toString()

    companion object {
        val STANDARD_PRIORS = listOf(
            BayesianPriorSpec("JEFFREYS_0_5", 0.5, 0.5, "Jeffreys non-informative Beta(0.5, 0.5)"),
            BayesianPriorSpec("UNIFORM_BETA_1_1", 1.0, 1.0, "Flat uniform Beta(1, 1)"),
            BayesianPriorSpec("WEAK_INFO_2_2", 2.0, 2.0, "Weakly informative symmetric Beta(2, 2)"),
            BayesianPriorSpec("MODERATE_INFO_5_5", 5.0, 5.0, "Moderately informative symmetric Beta(5, 5)")
        )
    }
}

data class StatisticalExclusionSummary(
    val examinedTotal: Int,
    val eligibleTotal: Int,
    val excludedTotal: Int,
    val unverifiedCount: Int,
    val conflictingCount: Int,
    val nonFinalStatusCount: Int,
    val missingScoreCount: Int,
    val invalidTimestampCount: Int,
    val duplicateEventCount: Int,
    val outOfScopeCount: Int
) {
    val missingDataRatePct: Double
        get() {
            val inScope = examinedTotal - outOfScopeCount
            return if (inScope <= 0) 0.0 else (missingScoreCount + invalidTimestampCount) * 100.0 / inScope
        }

    fun toJson(): String = JSONObject()
        .put("unverified_or_rejected", unverifiedCount)
        .put("conflicting", conflictingCount)
        .put("non_final_status", nonFinalStatusCount)
        .put("missing_score", missingScoreCount)
        .put("invalid_timestamp", invalidTimestampCount)
        .put("duplicate_event", duplicateEventCount)
        .put("out_of_scope", outOfScopeCount)
        .put("missing_data_rate_pct", round4(missingDataRatePct))
        .toString()
}

data class CrossPlatformStatComparison(
    val labelA: String,
    val labelB: String,
    val comparisonType: String, // PLATFORM_WITHIN_CATEGORY or CATEGORY_COMPARISON
    val scopeContext: String,
    val sampleSizeA: Int,
    val sampleSizeB: Int,
    val meanGoalsA: Double,
    val meanGoalsB: Double,
    val meanGoalsDiff: Double,
    val drawRateDiffPct: Double,
    val homeWinRateDiffPct: Double,
    val outcomeJsd: Double, // Jensen-Shannon divergence [0, 1] (base 2)
    val goalDistJsd: Double,
    val isComparable: Boolean,
    val warningMessage: String?
)

internal fun fmt(value: Double, decimals: Int = 2): String =
    String.format(Locale.US, "%.${decimals}f", value)

internal fun round4(value: Double): Double =
    if (value.isNaN() || value.isInfinite()) 0.0 else kotlin.math.round(value * 10_000.0) / 10_000.0

object StatisticalMath {

    fun mean(values: List<Double>): Double =
        if (values.isEmpty()) 0.0 else values.sum() / values.size

    /** Sample variance (n - 1 denominator when n >= 2). */
    fun sampleVariance(values: List<Double>): Double {
        if (values.size < 2) return 0.0
        val m = mean(values)
        return values.sumOf { (it - m) * (it - m) } / (values.size - 1)
    }

    fun stdDev(values: List<Double>): Double = sqrt(sampleVariance(values).coerceAtLeast(0.0))

    /** Linear-interpolated percentile (R-7 / NumPy default), p in [0, 100]. */
    fun percentile(sortedValues: List<Double>, p: Double): Double {
        if (sortedValues.isEmpty()) return 0.0
        if (sortedValues.size == 1) return sortedValues.first()
        val clamped = p.coerceIn(0.0, 100.0)
        val idx = (clamped / 100.0) * (sortedValues.size - 1)
        val lo = idx.toInt()
        val hi = (lo + 1).coerceAtMost(sortedValues.lastIndex)
        val frac = idx - lo
        return sortedValues[lo] + frac * (sortedValues[hi] - sortedValues[lo])
    }

    fun median(sortedValues: List<Double>): Double = percentile(sortedValues, 50.0)

    fun modeLabel(values: List<String>): String {
        if (values.isEmpty()) return "N/A"
        val counts = values.groupingBy { it }.eachCount()
        val maxCount = counts.values.maxOrNull() ?: return "N/A"
        val modes = counts.filterValues { it == maxCount }.keys.sorted()
        return if (modes.size > 3) "${modes.take(3).joinToString(", ")} (+${modes.size - 3} tied)"
        else modes.joinToString(", ")
    }

    /** Jensen-Shannon divergence bounded [0, 1] using base-2 log. */
    fun jensenShannonDivergence(countsA: Map<String, Int>, countsB: Map<String, Int>): Double {
        val totalA = countsA.values.sum().toDouble()
        val totalB = countsB.values.sum().toDouble()
        if (totalA <= 0.0 || totalB <= 0.0) return 0.0
        val keys = countsA.keys + countsB.keys
        var klAM = 0.0
        var klBM = 0.0
        for (k in keys) {
            val p = (countsA[k] ?: 0) / totalA
            val q = (countsB[k] ?: 0) / totalB
            val m = 0.5 * (p + q)
            if (p > 0.0 && m > 0.0) klAM += p * log2(p / m)
            if (q > 0.0 && m > 0.0) klBM += q * log2(q / m)
        }
        return (0.5 * (klAM + klBM)).coerceIn(0.0, 1.0)
    }

    /** Lanczos approximation of ln(Gamma(x)) for x > 0. */
    fun logGamma(x: Double): Double {
        val coeff = doubleArrayOf(
            676.5203681218851, -1259.1392167224028, 771.32342877765313,
            -176.61502916214059, 12.507343278686905, -0.13857109526572012,
            9.9843695780195716e-6, 1.5056327351493116e-7
        )
        return if (x < 0.5) {
            ln(Math.PI / kotlin.math.sin(Math.PI * x)) - logGamma(1.0 - x)
        } else {
            val z = x - 1.0
            var sum = 0.99999999999980993
            for (i in coeff.indices) sum += coeff[i] / (z + i + 1.0)
            val t = z + coeff.size - 0.5
            0.5 * ln(2.0 * Math.PI) + (z + 0.5) * ln(t) - t + ln(sum)
        }
    }

    private fun betacf(a: Double, b: Double, x: Double): Double {
        val maxIter = 200
        val eps = 3.0e-12
        val fpMin = 1.0e-30
        val qab = a + b
        val qap = a + 1.0
        val qam = a - 1.0
        var c = 1.0
        var d = 1.0 - qab * x / qap
        if (abs(d) < fpMin) d = fpMin
        d = 1.0 / d
        var h = d
        for (m in 1..maxIter) {
            val m2 = 2 * m
            var aa = m * (b - m) * x / ((qam + m2) * (a + m2))
            d = 1.0 + aa * d
            if (abs(d) < fpMin) d = fpMin
            c = 1.0 + aa / c
            if (abs(c) < fpMin) c = fpMin
            d = 1.0 / d
            h *= d * c

            aa = -(a + m) * (qab + m) * x / ((a + m2) * (qap + m2))
            d = 1.0 + aa * d
            if (abs(d) < fpMin) d = fpMin
            c = 1.0 + aa / c
            if (abs(c) < fpMin) c = fpMin
            d = 1.0 / d
            val del = d * c
            h *= del
            if (abs(del - 1.0) < eps) break
        }
        return h
    }

    /** Regularized incomplete beta function I_x(a, b) for x in [0, 1], a,b > 0. */
    fun regularizedIncompleteBeta(x: Double, a: Double, b: Double): Double {
        if (x <= 0.0) return 0.0
        if (x >= 1.0) return 1.0
        val bt = exp(logGamma(a + b) - logGamma(a) - logGamma(b) + a * ln(x) + b * ln(1.0 - x))
        return if (x < (a + 1.0) / (a + b + 2.0)) {
            bt * betacf(a, b, x) / a
        } else {
            1.0 - bt * betacf(b, a, 1.0 - x) / b
        }.coerceIn(0.0, 1.0)
    }

    /** Inverse regularized incomplete beta (quantile of Beta(a, b)) via bisection. */
    fun betaQuantile(p: Double, a: Double, b: Double): Double {
        val target = p.coerceIn(0.0, 1.0)
        if (target == 0.0) return 0.0
        if (target == 1.0) return 1.0
        var lo = 0.0
        var hi = 1.0
        repeat(80) {
            val mid = 0.5 * (lo + hi)
            if (regularizedIncompleteBeta(mid, a, b) < target) lo = mid else hi = mid
        }
        return 0.5 * (lo + hi)
    }

    fun sha256(input: String): String {
        val bytes = MessageDigest.getInstance("SHA-256").digest(input.toByteArray(Charsets.UTF_8))
        return bytes.joinToString("") { "%02x".format(it) }
    }
}
