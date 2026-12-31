package com.example.data.phase6

import com.example.data.local.BayesianAnalysisResultEntity
import com.example.data.local.HistoricalEventRecordEntity
import java.util.UUID
import kotlin.math.sqrt
import org.json.JSONArray
import org.json.JSONObject

object BayesianStatsAnalyzer {

    private const val BAYESIAN_DISCLAIMER =
        "Posterior estimates combine historical counts with a conjugate Beta prior. They describe uncertainty in observed historical frequencies and are NOT verified real-world future probabilities or betting odds."

    fun analyzeOutcomes(
        executionId: String,
        platformScope: String,
        categoryId: String,
        events: List<HistoricalEventRecordEntity>,
        missingRatePct: Double,
        verifiedCoveragePct: Double,
        config: StatisticalConfig,
        computedAtMs: Long
    ): List<BayesianAnalysisResultEntity> {
        val scored = events.filter { it.homeScore != null && it.awayScore != null }
        val n = scored.size
        if (n == 0) return emptyList()

        val (reliability, _) = StatisticalReliability.evaluate(
            sampleSize = n,
            missingRatePct = missingRatePct,
            verifiedCoveragePct = verifiedCoveragePct,
            config = config
        )

        val outcomes = listOf(
            "HOME_WIN" to scored.count { it.homeScore!! > it.awayScore!! },
            "DRAW" to scored.count { it.homeScore!! == it.awayScore!! },
            "AWAY_WIN" to scored.count { it.homeScore!! < it.awayScore!! },
            "OVER_2_5" to scored.count { it.homeScore!! + it.awayScore!! >= 3 },
            "BTTS" to scored.count { it.homeScore!! > 0 && it.awayScore!! > 0 }
        )

        val alpha0 = config.priorAlpha.coerceAtLeast(0.05)
        val beta0 = config.priorBeta.coerceAtLeast(0.05)

        return outcomes.map { (key, k) ->
            val obsFreq = k.toDouble() / n
            val postA = alpha0 + k
            val postB = beta0 + (n - k)
            val sumAB = postA + postB
            val postMean = postA / sumAB
            val postVar = (postA * postB) / (sumAB * sumAB * (sumAB + 1.0))
            val postSd = sqrt(postVar.coerceAtLeast(0.0))
            val ciLow = StatisticalMath.betaQuantile(0.025, postA, postB)
            val ciHigh = StatisticalMath.betaQuantile(0.975, postA, postB)

            val sensitivityArray = JSONArray()
            StatisticalConfig.STANDARD_PRIORS.forEach { prior ->
                val pA = prior.alpha + k
                val pB = prior.beta + (n - k)
                val pMean = pA / (pA + pB)
                val pLo = StatisticalMath.betaQuantile(0.025, pA, pB)
                val pHi = StatisticalMath.betaQuantile(0.975, pA, pB)
                sensitivityArray.put(
                    JSONObject()
                        .put("priorLabel", prior.label)
                        .put("alpha", prior.alpha)
                        .put("beta", prior.beta)
                        .put("posteriorMean", round4(pMean))
                        .put("ci95Low", round4(pLo))
                        .put("ci95High", round4(pHi))
                        .put("deltaFromObserved", round4(pMean - obsFreq))
                )
            }

            BayesianAnalysisResultEntity(
                bayesianId = "bayes-${UUID.randomUUID().toString().take(12)}",
                executionId = executionId,
                platformScope = platformScope,
                categoryId = categoryId,
                eventOutcomeKey = key,
                observedSuccesses = k,
                sampleSize = n,
                observedFrequency = round4(obsFreq),
                priorLabel = config.priorLabel,
                priorAlpha = alpha0,
                priorBeta = beta0,
                posteriorAlpha = round4(postA),
                posteriorBeta = round4(postB),
                posteriorMean = round4(postMean),
                posteriorStdDev = round4(postSd),
                ci95Low = round4(ciLow),
                ci95High = round4(ciHigh),
                sensitivityJson = sensitivityArray.toString(),
                reliabilityRating = reliability.name,
                disclaimer = BAYESIAN_DISCLAIMER,
                computedAtMs = computedAtMs
            )
        }
    }
}
