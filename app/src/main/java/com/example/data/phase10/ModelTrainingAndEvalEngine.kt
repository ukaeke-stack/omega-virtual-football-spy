package com.example.data.phase10

import java.util.Locale
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sqrt
import kotlin.random.Random
import org.json.JSONArray
import org.json.JSONObject

/**
 * Pure-Kotlin, zero-external-runtime training & evaluation engine for OMEGA Phase 10.
 *
 * Stage A (Implemented): POISSON_BASELINE, DIXON_COLES
 * Stage B (Prepared for external backend): XGBOOST_CANDIDATE, LIGHTGBM_CANDIDATE, CATBOOST_CANDIDATE
 * Stage C (Implemented): BAYESIAN_HIERARCHICAL, DYNAMIC_ELO, MONTE_CARLO_POISSON
 * Stage C (Prepared for external backend): HIDDEN_MARKOV_MODEL
 */
class ModelTrainingAndEvalEngine {

    private data class FittedPrediction(
        val probHome: Double,
        val probDraw: Double,
        val probAway: Double,
        val expHomeGoals: Double,
        val expAwayGoals: Double
    ) {
        fun probFor(outcome: OutcomeClass): Double = when (outcome) {
            OutcomeClass.HOME_WIN -> probHome
            OutcomeClass.DRAW -> probDraw
            OutcomeClass.AWAY_WIN -> probAway
        }
    }

    private interface FittedModel {
        val algorithm: ModelAlgorithmSpec
        fun predict(sample: EligibleMatchSample): FittedPrediction
        fun toArtifactJson(datasetFingerprint: String, hyperparams: Map<String, Double>): String
        fun featureDefinitionsJson(): String
    }

    fun trainAndEvaluate(
        algorithm: ModelAlgorithmSpec,
        dataset: PreparedDatasetResult,
        hyperparams: Map<String, Double> = emptyMap(),
        randomSeed: Long = 202610L
    ): ModelTrainingOutcome {
        require(algorithm.isImplemented()) {
            "${algorithm.displayName} is ${algorithm.implementationStatus.label}. " +
                "Native training runtime is not bundled on Android; dispatch to backend worker instead."
        }
        require(dataset.trainSamples.isNotEmpty() && dataset.validationSamples.isNotEmpty() && dataset.holdoutSamples.isNotEmpty()) {
            "Chronological train/validation/holdout partitions must all be non-empty before training."
        }
        require(dataset.leakageFindings.isEmpty()) {
            "Training blocked by leakage safeguard: ${dataset.leakageFindings.first()}"
        }

        val model = fitModel(algorithm, dataset.trainSamples, hyperparams, randomSeed)
        val valMetrics = evaluateModel(model, dataset.validationSamples, "VALIDATION", dataset.isSyntheticOnly)
        val holdMetrics = evaluateModel(model, dataset.holdoutSamples, "HOLDOUT", dataset.isSyntheticOnly)

        val backtestBriers = mutableListOf<Double>()
        dataset.backtestFolds.forEach { fold ->
            if (fold.trainSamples.size >= 6 && fold.validationSamples.isNotEmpty()) {
                val fm = fitModel(algorithm, fold.trainSamples, hyperparams, randomSeed + fold.foldIndex)
                val ev = evaluateModel(fm, fold.validationSamples, "${fold.strategy.id}_F${fold.foldIndex}", dataset.isSyntheticOnly)
                backtestBriers.add(ev.brierScore)
            }
        }
        val backtestMean = if (backtestBriers.isNotEmpty()) backtestBriers.average() else null

        val artifactJson = model.toArtifactJson(dataset.datasetFingerprint, hyperparams)
        val artifactSha = Phase10Utils.sha256(artifactJson)

        val simNote = if (algorithm == ModelAlgorithmSpec.MONTE_CARLO_POISSON) " [SIMULATED_ONLY_NOT_OBSERVED]" else ""
        val synthNote = if (dataset.isSyntheticOnly) " [SYNTHETIC_TEST_ONLY]" else ""
        val summary = "${algorithm.displayName}$simNote$synthNote trained on n=${dataset.trainSamples.size} " +
            "| val Brier=${Phase10Utils.round4(valMetrics.brierScore)} " +
            "| holdout Brier=${Phase10Utils.round4(holdMetrics.brierScore)}, " +
            "LogLoss=${Phase10Utils.round4(holdMetrics.logLoss)}, " +
            "ECE=${Phase10Utils.round4(holdMetrics.expectedCalibrationError)}, " +
            "RMSE=${Phase10Utils.round4(holdMetrics.rmse)}"

        return ModelTrainingOutcome(
            algorithm = algorithm,
            artifactJson = artifactJson,
            artifactSha256 = artifactSha,
            featureDefinitionsJson = model.featureDefinitionsJson(),
            validationMetrics = valMetrics,
            holdoutMetrics = holdMetrics,
            backtestMeanBrier = backtestMean,
            summaryMessage = summary
        )
    }

    private fun fitModel(
        algorithm: ModelAlgorithmSpec,
        train: List<EligibleMatchSample>,
        hyperparams: Map<String, Double>,
        seed: Long
    ): FittedModel = when (algorithm) {
        ModelAlgorithmSpec.POISSON_BASELINE -> fitPoisson(train, hyperparams, withDixonColes = false)
        ModelAlgorithmSpec.DIXON_COLES -> fitPoisson(train, hyperparams, withDixonColes = true)
        ModelAlgorithmSpec.BAYESIAN_HIERARCHICAL -> fitBayesianHierarchical(train, hyperparams)
        ModelAlgorithmSpec.DYNAMIC_ELO -> fitDynamicElo(train, hyperparams)
        ModelAlgorithmSpec.MONTE_CARLO_POISSON -> fitMonteCarloPoisson(train, hyperparams, seed)
        else -> throw IllegalStateException("${algorithm.algorithmId} requires external backend worker.")
    }

    // ==================== STAGE A: POISSON & DIXON-COLES ====================

    private fun fitPoisson(
        train: List<EligibleMatchSample>,
        hyperparams: Map<String, Double>,
        withDixonColes: Boolean
    ): FittedModel {
        val teams = train.flatMap { listOf(it.homeTeam, it.awayTeam) }.distinct().sorted()
        val attack = teams.associateWith { 0.0 }.toMutableMap()
        val defense = teams.associateWith { 0.0 }.toMutableMap()

        val meanGoals = train.flatMap { listOf(it.homeScore, it.awayScore) }.average().coerceIn(0.3, 4.5)
        val homeMean = train.map { it.homeScore.toDouble() }.average().coerceIn(0.2, 5.0)
        val awayMean = train.map { it.awayScore.toDouble() }.average().coerceIn(0.2, 5.0)

        var mu = ln(meanGoals)
        var homeAdv = (ln(homeMean) - ln(awayMean)).coerceIn(-0.6, 0.8)

        val lr = (hyperparams["learningRate"] ?: 0.03).coerceIn(0.005, 0.15)
        val reg = (hyperparams["regLambda"] ?: 0.18).coerceIn(0.01, 2.0)
        val maxIter = (hyperparams["maxIter"]?.toInt() ?: 80).coerceIn(15, 250)

        val invN = 1.0 / max(1, train.size)
        repeat(maxIter) {
            val gAtt = teams.associateWith { 0.0 }.toMutableMap()
            val gDef = teams.associateWith { 0.0 }.toMutableMap()
            var gHome = 0.0
            var gMu = 0.0

            for (m in train) {
                val lh = exp((mu + homeAdv + (attack[m.homeTeam] ?: 0.0) - (defense[m.awayTeam] ?: 0.0)).coerceIn(-3.0, 2.5))
                val la = exp((mu + (attack[m.awayTeam] ?: 0.0) - (defense[m.homeTeam] ?: 0.0)).coerceIn(-3.0, 2.5))
                val dh = m.homeScore - lh
                val da = m.awayScore - la

                gAtt[m.homeTeam] = (gAtt[m.homeTeam] ?: 0.0) + dh
                gDef[m.awayTeam] = (gDef[m.awayTeam] ?: 0.0) - dh
                gAtt[m.awayTeam] = (gAtt[m.awayTeam] ?: 0.0) + da
                gDef[m.homeTeam] = (gDef[m.homeTeam] ?: 0.0) - da
                gHome += dh
                gMu += dh + da
            }

            teams.forEach { t ->
                attack[t] = ((attack[t] ?: 0.0) + lr * ((gAtt[t] ?: 0.0) * invN - reg * (attack[t] ?: 0.0))).coerceIn(-1.5, 1.5)
                defense[t] = ((defense[t] ?: 0.0) + lr * ((gDef[t] ?: 0.0) * invN - reg * (defense[t] ?: 0.0))).coerceIn(-1.5, 1.5)
            }
            // Identifiability: zero-sum centering
            val attMean = if (teams.isNotEmpty()) attack.values.average() else 0.0
            val defMean = if (teams.isNotEmpty()) defense.values.average() else 0.0
            teams.forEach { t ->
                attack[t] = (attack[t] ?: 0.0) - attMean
                defense[t] = (defense[t] ?: 0.0) - defMean
            }
            homeAdv = (homeAdv + lr * (gHome * invN - reg * homeAdv)).coerceIn(-0.6, 0.8)
            mu = (mu + lr * (gMu * invN)).coerceIn(-1.2, 1.5)
        }

        // Fit Dixon-Coles rho via grid MLE if requested and assumptions satisfied
        var bestRho = 0.0
        if (withDixonColes && train.size >= 12) {
            val steps = (hyperparams["rhoGridSteps"]?.toInt() ?: 21).coerceIn(5, 41)
            val rhoMin = (hyperparams["rhoMin"] ?: -0.25).coerceIn(-0.4, 0.0)
            val rhoMax = (hyperparams["rhoMax"] ?: 0.25).coerceIn(0.0, 0.4)
            var bestLl = Double.NEGATIVE_INFINITY
            for (s in 0 until steps) {
                val rho = if (steps == 1) 0.0 else rhoMin + (rhoMax - rhoMin) * (s.toDouble() / (steps - 1))
                var ll = 0.0
                for (m in train) {
                    val lh = exp((mu + homeAdv + (attack[m.homeTeam] ?: 0.0) - (defense[m.awayTeam] ?: 0.0)).coerceIn(-3.0, 2.5))
                    val la = exp((mu + (attack[m.awayTeam] ?: 0.0) - (defense[m.homeTeam] ?: 0.0)).coerceIn(-3.0, 2.5))
                    val tau = dixonColesTau(m.homeScore, m.awayScore, lh, la, rho)
                    if (tau <= 1e-6) {
                        ll = Double.NEGATIVE_INFINITY
                        break
                    }
                    ll += ln(tau)
                }
                if (ll > bestLl) {
                    bestLl = ll
                    bestRho = rho
                }
            }
        }

        val alg = if (withDixonColes) ModelAlgorithmSpec.DIXON_COLES else ModelAlgorithmSpec.POISSON_BASELINE
        return object : FittedModel {
            override val algorithm = alg
            override fun predict(sample: EligibleMatchSample): FittedPrediction {
                val lh = exp((mu + homeAdv + (attack[sample.homeTeam] ?: 0.0) - (defense[sample.awayTeam] ?: 0.0)).coerceIn(-2.5, 2.2))
                val la = exp((mu + (attack[sample.awayTeam] ?: 0.0) - (defense[sample.homeTeam] ?: 0.0)).coerceIn(-2.5, 2.2))
                val probs = outcomeProbsFromPoisson(lh, la, if (withDixonColes) bestRho else 0.0)
                return FittedPrediction(probs[0], probs[1], probs[2], lh, la)
            }

            override fun toArtifactJson(datasetFingerprint: String, hyperparams: Map<String, Double>): String =
                JSONObject().apply {
                    put("schema", "omega.model.artifact.v10")
                    put("algorithmId", alg.algorithmId)
                    put("datasetFingerprint", datasetFingerprint)
                    put("mu", Phase10Utils.round4(mu))
                    put("homeAdvantage", Phase10Utils.round4(homeAdv))
                    put("rho", Phase10Utils.round4(bestRho))
                    put("teamCount", teams.size)
                    put("attack", JSONObject().apply { attack.forEach { (k, v) -> put(k, Phase10Utils.round4(v)) } })
                    put("defense", JSONObject().apply { defense.forEach { (k, v) -> put(k, Phase10Utils.round4(v)) } })
                }.toString()

            override fun featureDefinitionsJson(): String = JSONArray(
                listOf("home_team_id", "away_team_id", "home_indicator", "league_base_goal_rate") +
                    if (withDixonColes) listOf("low_score_dependence_tau") else emptyList()
            ).toString()
        }
    }

    // ==================== STAGE C: BAYESIAN HIERARCHICAL ====================

    private fun fitBayesianHierarchical(
        train: List<EligibleMatchSample>,
        hyperparams: Map<String, Double>
    ): FittedModel {
        val priorStrength = (hyperparams["priorStrength"] ?: 6.0).coerceIn(1.0, 40.0)
        val baseRate = (hyperparams["baseGoalRate"] ?: train.flatMap { listOf(it.homeScore, it.awayScore) }.average().coerceIn(0.4, 3.5)).coerceIn(0.4, 3.5)
        val homeRate = train.map { it.homeScore.toDouble() }.average().coerceIn(0.2, 4.5)
        val awayRate = train.map { it.awayScore.toDouble() }.average().coerceIn(0.2, 4.5)
        val homeBoost = (homeRate / max(0.2, baseRate)).coerceIn(0.7, 1.5)
        val awayBoost = (awayRate / max(0.2, baseRate)).coerceIn(0.7, 1.5)

        val alpha0 = priorStrength * baseRate
        val beta0 = priorStrength

        val scoredSum = mutableMapOf<String, Double>()
        val concededSum = mutableMapOf<String, Double>()
        val played = mutableMapOf<String, Int>()
        train.forEach { m ->
            scoredSum[m.homeTeam] = (scoredSum[m.homeTeam] ?: 0.0) + m.homeScore
            scoredSum[m.awayTeam] = (scoredSum[m.awayTeam] ?: 0.0) + m.awayScore
            concededSum[m.homeTeam] = (concededSum[m.homeTeam] ?: 0.0) + m.awayScore
            concededSum[m.awayTeam] = (concededSum[m.awayTeam] ?: 0.0) + m.homeScore
            played[m.homeTeam] = (played[m.homeTeam] ?: 0) + 1
            played[m.awayTeam] = (played[m.awayTeam] ?: 0) + 1
        }

        val attackPost = played.mapValues { (t, n) -> (alpha0 + (scoredSum[t] ?: 0.0)) / (beta0 + n) }
        val defensePost = played.mapValues { (t, n) -> (alpha0 + (concededSum[t] ?: 0.0)) / (beta0 + n) }

        return object : FittedModel {
            override val algorithm = ModelAlgorithmSpec.BAYESIAN_HIERARCHICAL
            override fun predict(sample: EligibleMatchSample): FittedPrediction {
                val ha = attackPost[sample.homeTeam] ?: baseRate
                val ad = defensePost[sample.awayTeam] ?: baseRate
                val aa = attackPost[sample.awayTeam] ?: baseRate
                val hd = defensePost[sample.homeTeam] ?: baseRate
                val lh = (ha * (ad / baseRate) * homeBoost).coerceIn(0.15, 5.5)
                val la = (aa * (hd / baseRate) * awayBoost).coerceIn(0.15, 5.5)
                val probs = outcomeProbsFromPoisson(lh, la, 0.0)
                return FittedPrediction(probs[0], probs[1], probs[2], lh, la)
            }

            override fun toArtifactJson(datasetFingerprint: String, hyperparams: Map<String, Double>): String =
                JSONObject().apply {
                    put("schema", "omega.model.artifact.v10")
                    put("algorithmId", algorithm.algorithmId)
                    put("datasetFingerprint", datasetFingerprint)
                    put("priorStrength", priorStrength)
                    put("baseRate", Phase10Utils.round4(baseRate))
                    put("homeBoost", Phase10Utils.round4(homeBoost))
                    put("awayBoost", Phase10Utils.round4(awayBoost))
                    put("teamCount", played.size)
                    put("posteriorAttack", JSONObject().apply { attackPost.forEach { (k, v) -> put(k, Phase10Utils.round4(v)) } })
                    put("posteriorDefense", JSONObject().apply { defensePost.forEach { (k, v) -> put(k, Phase10Utils.round4(v)) } })
                }.toString()

            override fun featureDefinitionsJson(): String =
                JSONArray(listOf("home_team_id", "away_team_id", "gamma_poisson_prior", "home_away_boost")).toString()
        }
    }

    // ==================== STAGE C: DYNAMIC ELO ====================

    private fun fitDynamicElo(
        train: List<EligibleMatchSample>,
        hyperparams: Map<String, Double>
    ): FittedModel {
        val k = (hyperparams["kFactor"] ?: 24.0).coerceIn(4.0, 64.0)
        val homeAdvElo = (hyperparams["homeAdvantageElo"] ?: 45.0).coerceIn(-100.0, 150.0)
        val drawScale = (hyperparams["drawScale"] ?: 0.28).coerceIn(0.1, 0.5)
        val ratings = mutableMapOf<String, Double>()
        val avgGoals = train.flatMap { listOf(it.homeScore, it.awayScore) }.average().coerceIn(0.4, 3.5)

        train.sortedBy { it.eventTimestampMs }.forEach { m ->
            val rh = ratings[m.homeTeam] ?: 1500.0
            val ra = ratings[m.awayTeam] ?: 1500.0
            val expH = 1.0 / (1.0 + 10.0.pow((ra - (rh + homeAdvElo)) / 400.0))
            val actualH = when (m.outcome) {
                OutcomeClass.HOME_WIN -> 1.0
                OutcomeClass.DRAW -> 0.5
                OutcomeClass.AWAY_WIN -> 0.0
            }
            val marginMult = 1.0 + ln(1.0 + abs(m.homeScore - m.awayScore).toDouble()) * 0.5
            val delta = k * marginMult * (actualH - expH)
            ratings[m.homeTeam] = (rh + delta).coerceIn(1000.0, 2200.0)
            ratings[m.awayTeam] = (ra - delta).coerceIn(1000.0, 2200.0)
        }

        return object : FittedModel {
            override val algorithm = ModelAlgorithmSpec.DYNAMIC_ELO
            override fun predict(sample: EligibleMatchSample): FittedPrediction {
                val rh = ratings[sample.homeTeam] ?: 1500.0
                val ra = ratings[sample.awayTeam] ?: 1500.0
                val diff = (rh + homeAdvElo) - ra
                val winExp = 1.0 / (1.0 + 10.0.pow(-diff / 400.0))
                val drawP = (drawScale * exp(-(diff / 350.0).pow(2))).coerceIn(0.08, 0.40)
                val homeP = ((1.0 - drawP) * winExp).coerceIn(0.02, 0.96)
                val awayP = (1.0 - drawP - homeP).coerceIn(0.02, 0.96)
                val sum = homeP + drawP + awayP
                val expH = (avgGoals * (0.6 + 0.8 * winExp)).coerceIn(0.2, 4.5)
                val expA = (avgGoals * (0.6 + 0.8 * (1.0 - winExp))).coerceIn(0.2, 4.5)
                return FittedPrediction(homeP / sum, drawP / sum, awayP / sum, expH, expA)
            }

            override fun toArtifactJson(datasetFingerprint: String, hyperparams: Map<String, Double>): String =
                JSONObject().apply {
                    put("schema", "omega.model.artifact.v10")
                    put("algorithmId", algorithm.algorithmId)
                    put("datasetFingerprint", datasetFingerprint)
                    put("kFactor", k)
                    put("homeAdvantageElo", homeAdvElo)
                    put("drawScale", drawScale)
                    put("teamCount", ratings.size)
                    put("ratings", JSONObject().apply { ratings.forEach { (t, v) -> put(t, Phase10Utils.round4(v)) } })
                }.toString()

            override fun featureDefinitionsJson(): String =
                JSONArray(listOf("home_team_elo", "away_team_elo", "home_advantage_elo", "chronological_goal_margin")).toString()
        }
    }

    // ==================== STAGE C: MONTE CARLO POISSON SIMULATOR ====================

    private fun fitMonteCarloPoisson(
        train: List<EligibleMatchSample>,
        hyperparams: Map<String, Double>,
        seed: Long
    ): FittedModel {
        val base = fitPoisson(train, hyperparams, withDixonColes = false)
        val trials = (hyperparams["trials"]?.toInt() ?: 400).coerceIn(100, 2000)

        return object : FittedModel {
            override val algorithm = ModelAlgorithmSpec.MONTE_CARLO_POISSON
            override fun predict(sample: EligibleMatchSample): FittedPrediction {
                val p = base.predict(sample)
                val rng = Random(seed xor sample.historicalEventId.hashCode().toLong())
                var hw = 0
                var dr = 0
                var aw = 0
                var sumH = 0.0
                var sumA = 0.0
                repeat(trials) {
                    val gh = samplePoisson(p.expHomeGoals, rng)
                    val ga = samplePoisson(p.expAwayGoals, rng)
                    sumH += gh
                    sumA += ga
                    when {
                        gh > ga -> hw++
                        gh == ga -> dr++
                        else -> aw++
                    }
                }
                val d = trials.toDouble()
                return FittedPrediction(hw / d, dr / d, aw / d, sumH / d, sumA / d)
            }

            override fun toArtifactJson(datasetFingerprint: String, hyperparams: Map<String, Double>): String =
                JSONObject().apply {
                    put("schema", "omega.model.artifact.v10")
                    put("algorithmId", algorithm.algorithmId)
                    put("simulationDisclaimer", "SIMULATED_ONLY_NOT_OBSERVED")
                    put("seed", seed)
                    put("trials", trials)
                    put("baseArtifact", JSONObject(base.toArtifactJson(datasetFingerprint, hyperparams)))
                }.toString()

            override fun featureDefinitionsJson(): String =
                JSONArray(listOf("poisson_expected_goals", "seeded_monte_carlo_resampling", "SIMULATED_ONLY_NOT_OBSERVED")).toString()
        }
    }

    // ==================== EVALUATION & CALIBRATION ====================

    private fun evaluateModel(
        model: FittedModel,
        samples: List<EligibleMatchSample>,
        partitionName: String,
        isSyntheticOnly: Boolean
    ): EvaluationMetrics {
        if (samples.isEmpty()) {
            return EvaluationMetrics(
                partitionName = partitionName, sampleSize = 0,
                brierScore = 1.0, logLoss = 2.0, expectedCalibrationError = 1.0,
                rocAucMacro = null, prAucMacro = null,
                mae = 0.0, rmse = 0.0, residualMean = 0.0, residualStd = 0.0,
                calibrationBins = emptyList(),
                limitations = "Empty partition — no evaluation possible."
            )
        }

        val preds = samples.map { model.predict(it) }
        val n = samples.size.toDouble()

        var brierSum = 0.0
        var logLossSum = 0.0
        val residuals = mutableListOf<Double>()
        var absErrSum = 0.0
        var sqErrSum = 0.0

        // Collect (predicted_prob, binary_label) across all 3 classes for reliability diagram
        val calibPairs = mutableListOf<Pair<Double, Double>>()

        samples.indices.forEach { i ->
            val s = samples[i]
            val p = preds[i]
            val probs = doubleArrayOf(p.probHome, p.probDraw, p.probAway)
            val targets = doubleArrayOf(
                if (s.outcome == OutcomeClass.HOME_WIN) 1.0 else 0.0,
                if (s.outcome == OutcomeClass.DRAW) 1.0 else 0.0,
                if (s.outcome == OutcomeClass.AWAY_WIN) 1.0 else 0.0
            )
            for (c in 0..2) {
                brierSum += (probs[c] - targets[c]).pow(2)
                calibPairs.add(probs[c] to targets[c])
            }
            val pTrue = probs[s.outcome.index].coerceIn(1e-6, 1.0 - 1e-6)
            logLossSum += -ln(pTrue)

            val errH = s.homeScore - p.expHomeGoals
            val errA = s.awayScore - p.expAwayGoals
            residuals.add(errH)
            residuals.add(errA)
            absErrSum += abs(errH) + abs(errA)
            sqErrSum += errH * errH + errA * errA
        }

        val brier = brierSum / n
        val logLoss = logLossSum / n
        val mae = absErrSum / (2.0 * n)
        val rmse = sqrt(sqErrSum / (2.0 * n))
        val resMean = residuals.average()
        val resStd = sqrt(residuals.map { (it - resMean).pow(2) }.average())

        val bins = buildReliabilityBins(calibPairs, numBins = 5)
        val totalCalib = calibPairs.size.toDouble()
        val ece = bins.sumOf { (it.sampleCount / totalCalib) * abs(it.meanPredictedProb - it.observedFrequency) }

        val rocList = OutcomeClass.entries.mapNotNull { oc ->
            val scores = samples.indices.map { i -> preds[i].probFor(oc) to (samples[i].outcome == oc) }
            computeBinaryRocAuc(scores)
        }
        val prList = OutcomeClass.entries.mapNotNull { oc ->
            val scores = samples.indices.map { i -> preds[i].probFor(oc) to (samples[i].outcome == oc) }
            computeBinaryPrAuc(scores)
        }

        val notes = buildString {
            append("Sample n=${samples.size} on $partitionName partition. ")
            if (isSyntheticOnly) append("SYNTHETIC_TEST data only — NOT valid for production approval. ")
            if (samples.size < 20) append("Small partition; confidence intervals are wide. ")
            if (model.algorithm == ModelAlgorithmSpec.MONTE_CARLO_POISSON) append("SIMULATED_ONLY_NOT_OBSERVED outputs.")
        }

        return EvaluationMetrics(
            partitionName = partitionName,
            sampleSize = samples.size,
            brierScore = Phase10Utils.round4(brier),
            logLoss = Phase10Utils.round4(logLoss),
            expectedCalibrationError = Phase10Utils.round4(ece),
            rocAucMacro = if (rocList.isNotEmpty()) Phase10Utils.round4(rocList.average()) else null,
            prAucMacro = if (prList.isNotEmpty()) Phase10Utils.round4(prList.average()) else null,
            mae = Phase10Utils.round4(mae),
            rmse = Phase10Utils.round4(rmse),
            residualMean = Phase10Utils.round4(resMean),
            residualStd = Phase10Utils.round4(resStd),
            calibrationBins = bins,
            limitations = notes.trim()
        )
    }

    private fun buildReliabilityBins(pairs: List<Pair<Double, Double>>, numBins: Int): List<ReliabilityBin> {
        if (pairs.isEmpty()) return emptyList()
        return (0 until numBins).map { b ->
            val lo = b.toDouble() / numBins
            val hi = (b + 1).toDouble() / numBins
            val inBin = pairs.filter { (prob, _) ->
                if (b == numBins - 1) prob in lo..hi else prob >= lo && prob < hi
            }
            if (inBin.isEmpty()) {
                ReliabilityBin(b, lo, hi, 0, Phase10Utils.round4((lo + hi) / 2.0), 0.0)
            } else {
                ReliabilityBin(
                    binIndex = b,
                    lowerBound = lo,
                    upperBound = hi,
                    sampleCount = inBin.size,
                    meanPredictedProb = Phase10Utils.round4(inBin.map { it.first }.average()),
                    observedFrequency = Phase10Utils.round4(inBin.map { it.second }.average())
                )
            }
        }
    }

    private fun computeBinaryRocAuc(scores: List<Pair<Double, Boolean>>): Double? {
        val pos = scores.count { it.second }
        val neg = scores.size - pos
        if (pos == 0 || neg == 0) return null
        val sorted = scores.sortedByDescending { it.first }
        var tp = 0.0
        var fp = 0.0
        var prevTp = 0.0
        var prevFp = 0.0
        var auc = 0.0
        for ((_, isPos) in sorted) {
            if (isPos) tp += 1.0 else fp += 1.0
            auc += (fp - prevFp) * (tp + prevTp) * 0.5
            prevTp = tp
            prevFp = fp
        }
        return (auc / (pos.toDouble() * neg.toDouble())).coerceIn(0.0, 1.0)
    }

    private fun computeBinaryPrAuc(scores: List<Pair<Double, Boolean>>): Double? {
        val pos = scores.count { it.second }
        if (pos == 0) return null
        val sorted = scores.sortedByDescending { it.first }
        var tp = 0.0
        var fp = 0.0
        var sumPrec = 0.0
        for ((_, isPos) in sorted) {
            if (isPos) {
                tp += 1.0
                sumPrec += tp / (tp + fp)
            } else {
                fp += 1.0
            }
        }
        return (sumPrec / pos.toDouble()).coerceIn(0.0, 1.0)
    }

    private fun outcomeProbsFromPoisson(lh: Double, la: Double, rho: Double, maxGoals: Int = 8): DoubleArray {
        var ph = 0.0
        var pd = 0.0
        var pa = 0.0
        for (h in 0..maxGoals) {
            val pmfH = poissonPmf(h, lh)
            for (a in 0..maxGoals) {
                val pmfA = poissonPmf(a, la)
                val tau = if (rho != 0.0) dixonColesTau(h, a, lh, la, rho) else 1.0
                val p = max(0.0, pmfH * pmfA * tau)
                when {
                    h > a -> ph += p
                    h == a -> pd += p
                    else -> pa += p
                }
            }
        }
        val total = ph + pd + pa
        return if (total <= 1e-9) doubleArrayOf(0.3333, 0.3334, 0.3333)
        else doubleArrayOf(ph / total, pd / total, pa / total)
    }

    private fun dixonColesTau(x: Int, y: Int, lh: Double, la: Double, rho: Double): Double = when {
        x == 0 && y == 0 -> 1.0 - lh * la * rho
        x == 0 && y == 1 -> 1.0 + lh * rho
        x == 1 && y == 0 -> 1.0 + la * rho
        x == 1 && y == 1 -> 1.0 - rho
        else -> 1.0
    }

    private fun poissonPmf(k: Int, lambda: Double): Double {
        var fact = 1.0
        for (i in 2..k) fact *= i.toDouble()
        return (lambda.pow(k) * exp(-lambda)) / fact
    }

    private fun samplePoisson(lambda: Double, rng: Random): Int {
        val l = exp(-lambda.coerceIn(0.05, 8.0))
        var k = 0
        var p = 1.0
        do {
            k++
            p *= rng.nextDouble()
        } while (p > l && k < 15)
        return (k - 1).coerceAtLeast(0)
    }
}
