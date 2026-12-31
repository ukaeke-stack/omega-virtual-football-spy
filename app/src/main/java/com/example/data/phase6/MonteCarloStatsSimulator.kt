package com.example.data.phase6

import com.example.data.local.HistoricalEventRecordEntity
import com.example.data.local.MonteCarloSimulationEntity
import java.util.UUID
import kotlin.random.Random
import org.json.JSONObject

object MonteCarloStatsSimulator {

    const val SIMULATION_LABEL = "SIMULATED_ONLY_NOT_OBSERVED"
    private const val DISCLAIMER =
        "SIMULATED RESULTS ONLY — Empirical bootstrap resampling of observed historical scorelines to inspect sampling uncertainty. NOT real-world match observations, future predictions, or betting guidance."

    /**
     * Runs a seeded empirical bootstrap resampling simulation over verified historical scorelines.
     * Identical dataset + seed + simulationCount guarantees bit-identical results.
     */
    fun simulate(
        events: List<HistoricalEventRecordEntity>,
        platformScope: String,
        categoryId: String,
        randomSeed: Long,
        simulationCount: Int,
        missingRatePct: Double,
        verifiedCoveragePct: Double,
        datasetFingerprint: String,
        actorUid: String,
        executionId: String? = null,
        config: StatisticalConfig = StatisticalConfig(),
        executedAtMs: Long = System.currentTimeMillis()
    ): Result<MonteCarloSimulationEntity> {
        val scored = events.filter { it.homeScore != null && it.awayScore != null }
            .sortedBy { "${it.platformId}|${it.categoryId}|${it.historicalEventId}" }
        val n = scored.size
        if (n < 5) {
            return Result.failure(
                IllegalArgumentException("Monte Carlo simulation requires at least 5 eligible historical matches (found $n).")
            )
        }

        val runs = simulationCount.coerceIn(100, 25_000)
        val rng = Random(randomSeed)

        val obsTotals = scored.map { (it.homeScore!! + it.awayScore!!).toDouble() }
        val obsMean = StatisticalMath.mean(obsTotals)
        val obsHomePct = scored.count { it.homeScore!! > it.awayScore!! } * 100.0 / n
        val obsDrawPct = scored.count { it.homeScore!! == it.awayScore!! } * 100.0 / n
        val obsAwayPct = scored.count { it.homeScore!! < it.awayScore!! } * 100.0 / n
        val obsOver25Pct = scored.count { it.homeScore!! + it.awayScore!! >= 3 } * 100.0 / n

        // Bootstrap resampling: each trial draws `n` matches with replacement from empirical pool
        val simTrialMeans = ArrayList<Double>(runs)
        val simHomePcts = ArrayList<Double>(runs)
        val simDrawPcts = ArrayList<Double>(runs)
        val simAwayPcts = ArrayList<Double>(runs)
        val simOver25Pcts = ArrayList<Double>(runs)
        val scoreCounts = mutableMapOf<String, Int>()

        val scoreArray = Array(n) { i ->
            val e = scored[i]
            Triple(e.homeScore!!, e.awayScore!!, "${e.homeScore}-${e.awayScore}")
        }

        repeat(runs) {
            var goalSum = 0.0
            var h = 0
            var d = 0
            var a = 0
            var o25 = 0
            repeat(n) {
                val sample = scoreArray[rng.nextInt(n)]
                val tot = sample.first + sample.second
                goalSum += tot
                when {
                    sample.first > sample.second -> h++
                    sample.first == sample.second -> d++
                    else -> a++
                }
                if (tot >= 3) o25++
                scoreCounts[sample.third] = (scoreCounts[sample.third] ?: 0) + 1
            }
            simTrialMeans += goalSum / n
            simHomePcts += h * 100.0 / n
            simDrawPcts += d * 100.0 / n
            simAwayPcts += a * 100.0 / n
            simOver25Pcts += o25 * 100.0 / n
        }

        val sortedMeans = simTrialMeans.sorted()
        val simMean = StatisticalMath.mean(simTrialMeans)
        val simMedian = StatisticalMath.median(sortedMeans)
        val simSd = StatisticalMath.stdDev(simTrialMeans)
        val ciLow = StatisticalMath.percentile(sortedMeans, 2.5)
        val ciHigh = StatisticalMath.percentile(sortedMeans, 97.5)

        val totalDraws = runs.toDouble() * n
        val topScoresJson = JSONObject()
        scoreCounts.entries.sortedByDescending { it.value }.take(10).forEach { (sc, cnt) ->
            topScoresJson.put(sc, round4(cnt * 100.0 / totalDraws))
        }

        val outcomeCmp = JSONObject()
            .put("HOME_WIN", outcomeNode(obsHomePct, simHomePcts))
            .put("DRAW", outcomeNode(obsDrawPct, simDrawPcts))
            .put("AWAY_WIN", outcomeNode(obsAwayPct, simAwayPcts))
            .put("OVER_2_5", outcomeNode(obsOver25Pct, simOver25Pcts))

        val assumptions = JSONObject()
            .put("method", "Empirical i.i.d. bootstrap resampling with replacement")
            .put("resamplesPerTrial", n)
            .put("randomSeed", randomSeed)
            .put("simulationTrials", runs)
            .put("stationarityAssumption", "Assumes historical empirical distribution is stationary across the selected window.")
            .put("independenceAssumption", "Assumes sampled matches are conditionally independent; ignores sequential effects.")

        val (reliability, _) = StatisticalReliability.evaluate(
            sampleSize = n,
            missingRatePct = missingRatePct,
            verifiedCoveragePct = verifiedCoveragePct,
            config = config
        )

        return Result.success(
            MonteCarloSimulationEntity(
                simulationId = "mc-${UUID.randomUUID().toString().take(12)}",
                executionId = executionId,
                platformScope = platformScope,
                categoryId = categoryId,
                randomSeed = randomSeed,
                simulationCount = runs,
                observedSampleSize = n,
                datasetFingerprint = datasetFingerprint,
                assumptionsJson = assumptions.toString(),
                observedMeanTotalGoals = round4(obsMean),
                simulatedMeanTotalGoals = round4(simMean),
                simulatedMedianTotalGoals = round4(simMedian),
                simulatedStdDevGoals = round4(simSd),
                meanGoalsCi95Low = round4(ciLow),
                meanGoalsCi95High = round4(ciHigh),
                outcomeComparisonJson = outcomeCmp.toString(),
                simulatedScorelineProbsJson = topScoresJson.toString(),
                simulationLabel = SIMULATION_LABEL,
                reliabilityRating = reliability.name,
                disclaimer = DISCLAIMER,
                executedByUid = actorUid,
                executedAtMs = executedAtMs
            )
        )
    }

    private fun outcomeNode(observedPct: Double, trials: List<Double>): JSONObject {
        val sorted = trials.sorted()
        return JSONObject()
            .put("observedPct", round4(observedPct))
            .put("simulatedMeanPct", round4(StatisticalMath.mean(trials)))
            .put("ci95LowPct", round4(StatisticalMath.percentile(sorted, 2.5)))
            .put("ci95HighPct", round4(StatisticalMath.percentile(sorted, 97.5)))
    }
}
