package com.example.data.phase6

import com.example.data.local.HistoricalEventRecordEntity
import com.example.data.local.TransitionAnalysisResultEntity
import java.util.UUID
import kotlin.math.abs
import org.json.JSONArray
import org.json.JSONObject

object TransitionStatsAnalyzer {

    private const val NON_PREDICTIVE_DISCLAIMER =
        "Historical transition matrix and descriptive Markov stationary distribution summarize observed past ordering only. They do NOT imply causal dependence or predict future event outcomes."

    fun analyzeAllDomains(
        executionId: String,
        platformScope: String,
        categoryId: String,
        events: List<HistoricalEventRecordEntity>,
        missingRatePct: Double,
        verifiedCoveragePct: Double,
        config: StatisticalConfig,
        computedAtMs: Long
    ): List<TransitionAnalysisResultEntity> {
        val ordered = events.filter { it.homeScore != null && it.awayScore != null }
            .sortedBy { e ->
                val kickoff = e.scheduledKickoffMs
                if (kickoff != null && kickoff > 0L) kickoff else e.firstObservedAtMs
            }

        if (ordered.size < 2) return emptyList()

        val (reliability, _) = StatisticalReliability.evaluate(
            sampleSize = ordered.size - 1,
            missingRatePct = missingRatePct,
            verifiedCoveragePct = verifiedCoveragePct,
            config = config
        )

        val outcomeStates = ordered.map { e ->
            when {
                e.homeScore!! > e.awayScore!! -> "H"
                e.homeScore == e.awayScore -> "D"
                else -> "A"
            }
        }
        val goalBandStates = ordered.map { e ->
            val tot = e.homeScore!! + e.awayScore!!
            when {
                tot == 0 -> "0"
                tot <= 2 -> "1-2"
                tot == 3 -> "3"
                else -> "4+"
            }
        }
        val scoreStates = ordered.map { e ->
            val hs = e.homeScore!!
            val asg = e.awayScore!!
            when {
                hs == 0 && asg == 0 -> "0-0"
                hs == 1 && asg == 0 || hs == 0 && asg == 1 -> "1-0/0-1"
                hs == 1 && asg == 1 -> "1-1"
                hs == 2 && asg == 1 || hs == 1 && asg == 2 -> "2-1/1-2"
                hs == 2 && asg == 0 || hs == 0 && asg == 2 -> "2-0/0-2"
                else -> "OTHER_HIGH"
            }
        }

        return listOf(
            buildMatrix(
                executionId, platformScope, categoryId, "OUTCOME_STATE",
                listOf("H", "D", "A"), outcomeStates, reliability.name, computedAtMs
            ),
            buildMatrix(
                executionId, platformScope, categoryId, "GOAL_BAND_STATE",
                listOf("0", "1-2", "3", "4+"), goalBandStates, reliability.name, computedAtMs
            ),
            buildMatrix(
                executionId, platformScope, categoryId, "SCORE_STATE",
                listOf("0-0", "1-0/0-1", "1-1", "2-1/1-2", "2-0/0-2", "OTHER_HIGH"),
                scoreStates, reliability.name, computedAtMs
            )
        )
    }

    internal fun buildMatrix(
        executionId: String,
        platformScope: String,
        categoryId: String,
        domain: String,
        labels: List<String>,
        sequence: List<String>,
        reliabilityRating: String,
        computedAtMs: Long
    ): TransitionAnalysisResultEntity {
        val k = labels.size
        val indexByLabel = labels.withIndex().associate { (i, l) -> l to i }
        val counts = Array(k) { IntArray(k) }
        var totalTransitions = 0

        for (i in 0 until sequence.lastIndex) {
            val from = indexByLabel[sequence[i]] ?: continue
            val to = indexByLabel[sequence[i + 1]] ?: continue
            counts[from][to]++
            totalTransitions++
        }

        val probs = Array(k) { r ->
            val rowSum = counts[r].sum()
            DoubleArray(k) { c -> if (rowSum > 0) counts[r][c].toDouble() / rowSum else 0.0 }
        }

        val labelsJson = JSONArray().apply { labels.forEach { put(it) } }
        val countsJson = JSONObject()
        val probJson = JSONObject()
        val conditionalJson = JSONArray()

        for (r in 0 until k) {
            val rowSum = counts[r].sum()
            val cRow = JSONObject()
            val pRow = JSONObject()
            for (c in 0 until k) {
                cRow.put(labels[c], counts[r][c])
                pRow.put(labels[c], round4(probs[r][c]))
                if (counts[r][c] > 0) {
                    conditionalJson.put(
                        JSONObject()
                            .put("from", labels[r])
                            .put("to", labels[c])
                            .put("count", counts[r][c])
                            .put("rowTotal", rowSum)
                            .put("probability", round4(probs[r][c]))
                    )
                }
            }
            countsJson.put(labels[r], cRow)
            probJson.put(labels[r], pRow)
        }

        // Descriptive Markov stationary distribution via power iteration only when n >= 20
        val stationaryJson = if (totalTransitions >= 20) {
            val stationary = computeStationaryDistribution(probs)
            stationary?.let { vec ->
                JSONObject().apply {
                    labels.forEachIndexed { idx, label -> put(label, round4(vec[idx])) }
                }.toString()
            }
        } else null

        // Split-half stability (average row Total Variation distance between first and second half)
        val splitTv = if (totalTransitions >= 12) {
            val mid = sequence.size / 2
            val p1 = computeProbMatrix(labels, indexByLabel, sequence.subList(0, mid))
            val p2 = computeProbMatrix(labels, indexByLabel, sequence.subList(mid, sequence.size))
            var tvSum = 0.0
            var activeRows = 0
            for (r in 0 until k) {
                val sum1 = p1[r].sum()
                val sum2 = p2[r].sum()
                if (sum1 > 0.0 && sum2 > 0.0) {
                    var l1 = 0.0
                    for (c in 0 until k) l1 += abs(p1[r][c] - p2[r][c])
                    tvSum += 0.5 * l1
                    activeRows++
                }
            }
            if (activeRows > 0) round4(tvSum / activeRows) else null
        } else null

        return TransitionAnalysisResultEntity(
            transitionId = "trans-${UUID.randomUUID().toString().take(12)}",
            executionId = executionId,
            platformScope = platformScope,
            categoryId = categoryId,
            transitionDomain = domain,
            transitionCount = totalTransitions,
            stateLabelsJson = labelsJson.toString(),
            countsMatrixJson = countsJson.toString(),
            probabilityMatrixJson = probJson.toString(),
            conditionalFrequenciesJson = conditionalJson.toString(),
            markovStationaryJson = stationaryJson,
            splitHalfStabilityTv = splitTv,
            reliabilityRating = reliabilityRating,
            nonPredictiveDisclaimer = NON_PREDICTIVE_DISCLAIMER,
            computedAtMs = computedAtMs
        )
    }

    private fun computeProbMatrix(
        labels: List<String>,
        indexByLabel: Map<String, Int>,
        seq: List<String>
    ): Array<DoubleArray> {
        val k = labels.size
        val c = Array(k) { IntArray(k) }
        for (i in 0 until seq.lastIndex) {
            val f = indexByLabel[seq[i]] ?: continue
            val t = indexByLabel[seq[i + 1]] ?: continue
            c[f][t]++
        }
        return Array(k) { r ->
            val rs = c[r].sum()
            DoubleArray(k) { col -> if (rs > 0) c[r][col].toDouble() / rs else 0.0 }
        }
    }

    private fun computeStationaryDistribution(probs: Array<DoubleArray>): DoubleArray? {
        val k = probs.size
        if (k == 0) return null
        // Require every row to have outgoing mass to treat as stochastic
        if (probs.any { it.sum() < 0.99 }) return null
        var v = DoubleArray(k) { 1.0 / k }
        repeat(60) {
            val next = DoubleArray(k)
            for (r in 0 until k) {
                for (c in 0 until k) {
                    next[c] += v[r] * probs[r][c]
                }
            }
            val s = next.sum()
            if (s <= 0.0) return null
            for (c in 0 until k) next[c] /= s
            val diff = (0 until k).maxOf { abs(next[it] - v[it]) }
            v = next
            if (diff < 1e-6) return v
        }
        return v
    }
}
