package com.example.data.phase10

import java.security.MessageDigest
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import org.json.JSONArray
import org.json.JSONObject

// ==================== PHASE 10 MODELS & TAXONOMY ====================

enum class ModelLifecycleStatus(val label: String) {
    REGISTERED("Registered"),
    DATA_ASSESSMENT("Data Assessment"),
    NOT_TRAINABLE("Not Trainable"),
    TRAINING("Training"),
    TRAINED("Trained"),
    VALIDATING("Validating"),
    SHADOW("Shadow"),
    APPROVED("Approved"),
    REJECTED("Rejected"),
    RETIRED("Retired"),
    FAILED("Failed");

    companion object {
        fun fromRaw(raw: String?): ModelLifecycleStatus =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: REGISTERED
    }
}

enum class DatasetEligibilityStatus(val label: String) {
    ELIGIBLE("Eligible"),
    RESEARCH_ONLY("Research Only"),
    INSUFFICIENT_DATA("Insufficient Data"),
    NOT_TRAINABLE("Not Trainable");

    companion object {
        fun fromRaw(raw: String?): DatasetEligibilityStatus =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: INSUFFICIENT_DATA
    }
}

enum class SplitStrategy(val id: String, val label: String) {
    CHRONOLOGICAL_3WAY("CHRONOLOGICAL_3WAY", "Chronological 60/20/20"),
    ROLLING_WINDOW("ROLLING_WINDOW", "Rolling-Window Backtest"),
    EXPANDING_WINDOW("EXPANDING_WINDOW", "Expanding-Window Backtest");

    companion object {
        fun fromRaw(raw: String?): SplitStrategy =
            entries.firstOrNull { it.id.equals(raw, ignoreCase = true) || it.name.equals(raw, ignoreCase = true) }
                ?: CHRONOLOGICAL_3WAY
    }
}

enum class ExecutionStage(val label: String) {
    STAGE_A_STATISTICAL("Stage A · Statistical Baseline"),
    STAGE_B_ML("Stage B · Gradient Boosting ML"),
    STAGE_C_RESEARCH("Stage C · Advanced Research")
}

enum class ImplementationStatus(val label: String) {
    IMPLEMENTED("Implemented (Pure Kotlin JVM)"),
    PREPARED_BACKEND_ONLY("Prepared (Backend Worker Required)")
}

enum class ModelAlgorithmSpec(
    val algorithmId: String,
    val modelId: String,
    val displayName: String,
    val family: String,
    val stage: ExecutionStage,
    val implementationStatus: ImplementationStatus,
    val executionEnvironment: String,
    val minSamplesRecommended: Int,
    val description: String,
    val computeNote: String
) {
    POISSON_BASELINE(
        algorithmId = "POISSON_BASELINE",
        modelId = "mdl-poisson-baseline",
        displayName = "Poisson Goal-Rate Baseline",
        family = "STATISTICAL_BASELINE",
        stage = ExecutionStage.STAGE_A_STATISTICAL,
        implementationStatus = ImplementationStatus.IMPLEMENTED,
        executionEnvironment = "ON_DEVICE_KOTLIN_JVM",
        minSamplesRecommended = 30,
        description = "Independent regularized Poisson attack/defence MLE baseline with home-advantage term.",
        computeNote = "Lightweight O(iter * N) pure Kotlin fitting; safe on Android."
    ),
    DIXON_COLES(
        algorithmId = "DIXON_COLES",
        modelId = "mdl-dixon-coles",
        displayName = "Dixon-Coles Low-Score Model",
        family = "STATISTICAL_BASELINE",
        stage = ExecutionStage.STAGE_A_STATISTICAL,
        implementationStatus = ImplementationStatus.IMPLEMENTED,
        executionEnvironment = "ON_DEVICE_KOTLIN_JVM",
        minSamplesRecommended = 40,
        description = "Poisson rates augmented with Dixon-Coles low-score dependence (rho/tau) grid MLE.",
        computeNote = "Lightweight pure Kotlin grid search over rho in [-0.25, 0.25]; requires >= 40 matches."
    ),
    XGBOOST_CANDIDATE(
        algorithmId = "XGBOOST_CANDIDATE",
        modelId = "mdl-xgboost-prep",
        displayName = "XGBoost Gradient Boosted Trees",
        family = "GRADIENT_BOOSTING_ML",
        stage = ExecutionStage.STAGE_B_ML,
        implementationStatus = ImplementationStatus.PREPARED_BACKEND_ONLY,
        executionEnvironment = "BACKEND_WORKER_REQUIRED",
        minSamplesRecommended = 500,
        description = "Gradient-boosted decision trees specification for tabular lag/rating features.",
        computeNote = "Native xgboost C++ library not bundled in Android APK; execute via Python backend worker."
    ),
    LIGHTGBM_CANDIDATE(
        algorithmId = "LIGHTGBM_CANDIDATE",
        modelId = "mdl-lightgbm-prep",
        displayName = "LightGBM Leaf-Wise GBDT",
        family = "GRADIENT_BOOSTING_ML",
        stage = ExecutionStage.STAGE_B_ML,
        implementationStatus = ImplementationStatus.PREPARED_BACKEND_ONLY,
        executionEnvironment = "BACKEND_WORKER_REQUIRED",
        minSamplesRecommended = 500,
        description = "Histogram leaf-wise GBDT specification prepared for large chronological tables.",
        computeNote = "Native lightgbm library not bundled in Android APK; execute via Python backend worker."
    ),
    CATBOOST_CANDIDATE(
        algorithmId = "CATBOOST_CANDIDATE",
        modelId = "mdl-catboost-prep",
        displayName = "CatBoost Symmetric GBDT",
        family = "GRADIENT_BOOSTING_ML",
        stage = ExecutionStage.STAGE_B_ML,
        implementationStatus = ImplementationStatus.PREPARED_BACKEND_ONLY,
        executionEnvironment = "BACKEND_WORKER_REQUIRED",
        minSamplesRecommended = 500,
        description = "Oblivious-tree GBDT specification suited for high-cardinality team/category IDs.",
        computeNote = "Native catboost library not bundled in Android APK; execute via Python backend worker."
    ),
    BAYESIAN_HIERARCHICAL(
        algorithmId = "BAYESIAN_HIERARCHICAL",
        modelId = "mdl-bayesian-hier",
        displayName = "Bayesian Hierarchical Gamma-Poisson",
        family = "ADVANCED_RESEARCH",
        stage = ExecutionStage.STAGE_C_RESEARCH,
        implementationStatus = ImplementationStatus.IMPLEMENTED,
        executionEnvironment = "ON_DEVICE_KOTLIN_JVM",
        minSamplesRecommended = 30,
        description = "Conjugate Gamma-Poisson partial pooling shrinking sparse teams toward league prior.",
        computeNote = "Closed-form conjugate posterior updates in pure Kotlin; zero external runtime."
    ),
    DYNAMIC_ELO(
        algorithmId = "DYNAMIC_ELO",
        modelId = "mdl-dynamic-elo",
        displayName = "Dynamic Elo Rating Classifier",
        family = "ADVANCED_RESEARCH",
        stage = ExecutionStage.STAGE_C_RESEARCH,
        implementationStatus = ImplementationStatus.IMPLEMENTED,
        executionEnvironment = "ON_DEVICE_KOTLIN_JVM",
        minSamplesRecommended = 30,
        description = "Chronological online Elo ratings with margin weighting and calibrated 3-way probabilities.",
        computeNote = "Single chronological O(N) pass in pure Kotlin; naturally leakage-free."
    ),
    MONTE_CARLO_POISSON(
        algorithmId = "MONTE_CARLO_POISSON",
        modelId = "mdl-monte-carlo",
        displayName = "Monte Carlo Poisson Simulator",
        family = "ADVANCED_RESEARCH",
        stage = ExecutionStage.STAGE_C_RESEARCH,
        implementationStatus = ImplementationStatus.IMPLEMENTED,
        executionEnvironment = "ON_DEVICE_KOTLIN_JVM",
        minSamplesRecommended = 30,
        description = "Seeded Monte Carlo sampling over fitted Poisson rates (SIMULATED_ONLY_NOT_OBSERVED).",
        computeNote = "Seeded deterministic PRNG in pure Kotlin; research simulation only."
    ),
    HIDDEN_MARKOV_MODEL(
        algorithmId = "HIDDEN_MARKOV_MODEL",
        modelId = "mdl-hmm-prep",
        displayName = "Hidden Markov Regime Model",
        family = "ADVANCED_RESEARCH",
        stage = ExecutionStage.STAGE_C_RESEARCH,
        implementationStatus = ImplementationStatus.PREPARED_BACKEND_ONLY,
        executionEnvironment = "BACKEND_WORKER_REQUIRED",
        minSamplesRecommended = 300,
        description = "Latent scoring-regime HMM specification prepared for backend Baum-Welch EM fitting.",
        computeNote = "Multi-restart EM sequence estimation reserved for backend training worker."
    );

    fun isImplemented(): Boolean = implementationStatus == ImplementationStatus.IMPLEMENTED

    companion object {
        fun fromId(raw: String?): ModelAlgorithmSpec? =
            entries.firstOrNull { it.algorithmId.equals(raw, ignoreCase = true) || it.name.equals(raw, ignoreCase = true) }
    }
}

enum class DriftSeverity(val label: String) {
    NONE("No Drift"),
    WATCH("Watch"),
    WARNING("Warning"),
    CRITICAL("Critical"),
    INSUFFICIENT_DATA("Insufficient Data");

    companion object {
        fun fromRaw(raw: String?): DriftSeverity =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: INSUFFICIENT_DATA
    }
}

enum class OutcomeClass(val index: Int, val label: String) {
    HOME_WIN(0, "Home Win"),
    DRAW(1, "Draw"),
    AWAY_WIN(2, "Away Win");

    companion object {
        fun fromScores(home: Int, away: Int): OutcomeClass = when {
            home > away -> HOME_WIN
            home == away -> DRAW
            else -> AWAY_WIN
        }
    }
}

data class EligibleMatchSample(
    val historicalEventId: String,
    val normalizedEventId: String,
    val platformId: String,
    val categoryId: String,
    val sourceEventId: String?,
    val homeTeam: String,
    val awayTeam: String,
    val homeScore: Int,
    val awayScore: Int,
    val eventTimestampMs: Long,
    val resultAvailableAtMs: Long,
    val payloadSha256: String,
    val sourceReference: String,
    val isSynthetic: Boolean = false
) {
    val outcome: OutcomeClass get() = OutcomeClass.fromScores(homeScore, awayScore)
    val totalGoals: Int get() = homeScore + awayScore
    val eventKey: String get() = "${categoryId}|${homeTeam.lowercase(Locale.US)}|${awayTeam.lowercase(Locale.US)}|${eventTimestampMs / 300_000L}"
}

data class ExclusionCounts(
    val rejected: Int = 0,
    val duplicate: Int = 0,
    val unverified: Int = 0,
    val incomplete: Int = 0,
    val conflicting: Int = 0,
    val missingTimestamps: Int = 0,
    val categoryMismatch: Int = 0,
    val platformMismatch: Int = 0,
    val crossPlatformDuplicate: Int = 0
) {
    val totalExcluded: Int
        get() = rejected + duplicate + unverified + incomplete + conflicting +
            missingTimestamps + categoryMismatch + platformMismatch + crossPlatformDuplicate

    fun toJsonString(): String = JSONObject().apply {
        put("rejected", rejected)
        put("duplicate", duplicate)
        put("unverified", unverified)
        put("incomplete", incomplete)
        put("conflicting", conflicting)
        put("missingTimestamps", missingTimestamps)
        put("categoryMismatch", categoryMismatch)
        put("platformMismatch", platformMismatch)
        put("crossPlatformDuplicate", crossPlatformDuplicate)
        put("totalExcluded", totalExcluded)
    }.toString()
}

data class BacktestFold(
    val foldIndex: Int,
    val strategy: SplitStrategy,
    val trainSamples: List<EligibleMatchSample>,
    val validationSamples: List<EligibleMatchSample>,
    val maxTrainTimestampMs: Long,
    val minValidationTimestampMs: Long
)

data class PreparedDatasetResult(
    val snapshotId: String,
    val snapshotName: String,
    val categoryScope: String,
    val platformScope: String,
    val splitStrategy: SplitStrategy,
    val eligibilityStatus: DatasetEligibilityStatus,
    val isSyntheticOnly: Boolean,
    val totalScanned: Int,
    val eligibleSamples: List<EligibleMatchSample>,
    val trainSamples: List<EligibleMatchSample>,
    val validationSamples: List<EligibleMatchSample>,
    val holdoutSamples: List<EligibleMatchSample>,
    val backtestFolds: List<BacktestFold>,
    val exclusions: ExclusionCounts,
    val leakageFindings: List<String>,
    val blockingReasons: List<String>,
    val provenanceScorePct: Int,
    val datasetFingerprint: String,
    val sourceRefs: List<String>,
    val timeStartMs: Long?,
    val timeEndMs: Long?,
    val trainCutoffMs: Long?,
    val valCutoffMs: Long?
)

data class ReliabilityBin(
    val binIndex: Int,
    val lowerBound: Double,
    val upperBound: Double,
    val sampleCount: Int,
    val meanPredictedProb: Double,
    val observedFrequency: Double
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("binIndex", binIndex)
        put("lower", lowerBound)
        put("upper", upperBound)
        put("count", sampleCount)
        put("predicted", meanPredictedProb)
        put("observed", observedFrequency)
    }
}

data class EvaluationMetrics(
    val partitionName: String,
    val sampleSize: Int,
    val brierScore: Double,
    val logLoss: Double,
    val expectedCalibrationError: Double,
    val rocAucMacro: Double?,
    val prAucMacro: Double?,
    val mae: Double,
    val rmse: Double,
    val residualMean: Double,
    val residualStd: Double,
    val calibrationBins: List<ReliabilityBin>,
    val limitations: String
) {
    fun toJsonString(): String = JSONObject().apply {
        put("partitionName", partitionName)
        put("sampleSize", sampleSize)
        put("brierScore", Phase10Utils.round4(brierScore))
        put("logLoss", Phase10Utils.round4(logLoss))
        put("expectedCalibrationError", Phase10Utils.round4(expectedCalibrationError))
        put("rocAucMacro", rocAucMacro?.let { Phase10Utils.round4(it) } ?: JSONObject.NULL)
        put("prAucMacro", prAucMacro?.let { Phase10Utils.round4(it) } ?: JSONObject.NULL)
        put("mae", Phase10Utils.round4(mae))
        put("rmse", Phase10Utils.round4(rmse))
        put("residualMean", Phase10Utils.round4(residualMean))
        put("residualStd", Phase10Utils.round4(residualStd))
        put("limitations", limitations)
    }.toString()

    fun calibrationBinsJson(): String = JSONArray().apply {
        calibrationBins.forEach { put(it.toJson()) }
    }.toString()
}

data class PromotionGateItem(
    val gateNumber: Int,
    val label: String,
    val passed: Boolean,
    val detail: String
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("gate", gateNumber)
        put("label", label)
        put("passed", passed)
        put("detail", detail)
    }
}

data class ModelTrainingOutcome(
    val algorithm: ModelAlgorithmSpec,
    val artifactJson: String,
    val artifactSha256: String,
    val featureDefinitionsJson: String,
    val validationMetrics: EvaluationMetrics,
    val holdoutMetrics: EvaluationMetrics,
    val backtestMeanBrier: Double?,
    val summaryMessage: String
)

object Phase10Utils {
    fun sha256(input: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(input.toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }
    }

    fun round4(v: Double): Double {
        if (!v.isFinite()) return 0.0
        return Math.round(v * 10_000.0) / 10_000.0
    }

    fun formatTimestamp(ms: Long?): String {
        if (ms == null || ms <= 0L) return "N/A"
        val sdf = SimpleDateFormat("yyyy-MM-dd HH:mm 'UTC'", Locale.US)
        sdf.timeZone = TimeZone.getTimeZone("UTC")
        return sdf.format(Date(ms))
    }

    fun parseReliabilityBins(json: String): List<ReliabilityBin> = runCatching {
        val arr = JSONArray(json)
        (0 until arr.length()).map { i ->
            val o = arr.getJSONObject(i)
            ReliabilityBin(
                binIndex = o.optInt("binIndex", i),
                lowerBound = o.optDouble("lower", 0.0),
                upperBound = o.optDouble("upper", 1.0),
                sampleCount = o.optInt("count", 0),
                meanPredictedProb = o.optDouble("predicted", 0.0),
                observedFrequency = o.optDouble("observed", 0.0)
            )
        }
    }.getOrDefault(emptyList())

    fun parsePromotionGates(json: String): List<PromotionGateItem> = runCatching {
        val arr = JSONArray(json)
        (0 until arr.length()).map { i ->
            val o = arr.getJSONObject(i)
            PromotionGateItem(
                gateNumber = o.optInt("gate", i + 1),
                label = o.optString("label", "Gate ${i + 1}"),
                passed = o.optBoolean("passed", false),
                detail = o.optString("detail", "")
            )
        }
    }.getOrDefault(emptyList())

    fun sanitizeLogText(raw: String): String {
        return raw
            .replace(Regex("(?i)(api[_-]?key|token|secret|password|bearer)\\s*[:=]\\s*[^\\s,;]+"), "$1=[REDACTED]")
            .take(500)
    }
}
