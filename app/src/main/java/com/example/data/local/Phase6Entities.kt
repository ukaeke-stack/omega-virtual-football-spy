package com.example.data.local

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "statistical_analysis_configs",
    indices = [
        Index(value = ["dataset_fingerprint"]),
        Index(value = ["created_at_ms"])
    ]
)
data class StatisticalAnalysisConfigEntity(
    @PrimaryKey
    @ColumnInfo(name = "config_id")
    val configId: String,
    @ColumnInfo(name = "config_version")
    val configVersion: String,
    @ColumnInfo(name = "dataset_fingerprint")
    val datasetFingerprint: String,
    @ColumnInfo(name = "prior_label")
    val priorLabel: String,
    @ColumnInfo(name = "prior_alpha")
    val priorAlpha: Double,
    @ColumnInfo(name = "prior_beta")
    val priorBeta: Double,
    @ColumnInfo(name = "rolling_window_size")
    val rollingWindowSize: Int,
    @ColumnInfo(name = "z_score_threshold")
    val zScoreThreshold: Double,
    @ColumnInfo(name = "iqr_multiplier")
    val iqrMultiplier: Double,
    @ColumnInfo(name = "min_low_reliability_sample")
    val minLowReliabilitySample: Int,
    @ColumnInfo(name = "min_moderate_reliability_sample")
    val minModerateReliabilitySample: Int,
    @ColumnInfo(name = "min_high_reliability_sample")
    val minHighReliabilitySample: Int,
    @ColumnInfo(name = "default_monte_carlo_runs")
    val defaultMonteCarloRuns: Int,
    @ColumnInfo(name = "full_config_json")
    val fullConfigJson: String,
    @ColumnInfo(name = "created_at_ms")
    val createdAtMs: Long
)

@Entity(
    tableName = "statistical_analysis_executions",
    foreignKeys = [
        ForeignKey(
            entity = StatisticalAnalysisConfigEntity::class,
            parentColumns = ["config_id"],
            childColumns = ["config_id"],
            onDelete = ForeignKey.RESTRICT
        )
    ],
    indices = [
        Index(value = ["config_id"]),
        Index(value = ["scope_type"]),
        Index(value = ["execution_status"]),
        Index(value = ["started_at_ms"]),
        Index(value = ["reliability_rating"])
    ]
)
data class StatisticalAnalysisExecutionEntity(
    @PrimaryKey
    @ColumnInfo(name = "execution_id")
    val executionId: String,
    @ColumnInfo(name = "config_id")
    val configId: String,
    @ColumnInfo(name = "scope_type")
    val scopeType: String, // FULL_VAULT, FILTERED, CROSS_PLATFORM, MONTE_CARLO
    @ColumnInfo(name = "platform_filter")
    val platformFilter: String?,
    @ColumnInfo(name = "category_filter")
    val categoryFilter: String?,
    @ColumnInfo(name = "start_date_ms")
    val startDateMs: Long?,
    @ColumnInfo(name = "end_date_ms")
    val endDateMs: Long?,
    @ColumnInfo(name = "records_examined")
    val recordsExamined: Int,
    @ColumnInfo(name = "records_eligible")
    val recordsEligible: Int,
    @ColumnInfo(name = "records_excluded")
    val recordsExcluded: Int,
    @ColumnInfo(name = "exclusion_breakdown_json")
    val exclusionBreakdownJson: String,
    @ColumnInfo(name = "reliability_rating")
    val reliabilityRating: String, // INSUFFICIENT_DATA, LOW_RELIABILITY, MODERATE_RELIABILITY, HIGH_RELIABILITY
    @ColumnInfo(name = "distributions_computed")
    val distributionsComputed: Int,
    @ColumnInfo(name = "bayesian_results_computed")
    val bayesianResultsComputed: Int,
    @ColumnInfo(name = "temporal_results_computed")
    val temporalResultsComputed: Int,
    @ColumnInfo(name = "transition_results_computed")
    val transitionResultsComputed: Int,
    @ColumnInfo(name = "anomalies_flagged")
    val anomaliesFlagged: Int,
    @ColumnInfo(name = "actor_uid")
    val actorUid: String,
    @ColumnInfo(name = "actor_role")
    val actorRole: String,
    @ColumnInfo(name = "execution_status")
    val executionStatus: String, // COMPLETED, FAILED
    @ColumnInfo(name = "error_message")
    val errorMessage: String?,
    @ColumnInfo(name = "duration_ms")
    val durationMs: Long,
    @ColumnInfo(name = "started_at_ms")
    val startedAtMs: Long,
    @ColumnInfo(name = "completed_at_ms")
    val completedAtMs: Long
)

@Entity(
    tableName = "statistical_result_summaries",
    foreignKeys = [
        ForeignKey(
            entity = StatisticalAnalysisExecutionEntity::class,
            parentColumns = ["execution_id"],
            childColumns = ["execution_id"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [
        Index(value = ["execution_id"]),
        Index(value = ["platform_scope"]),
        Index(value = ["category_id"]),
        Index(value = ["reliability_rating"]),
        Index(value = ["computed_at_ms"])
    ]
)
data class StatisticalResultSummaryEntity(
    @PrimaryKey
    @ColumnInfo(name = "summary_id")
    val summaryId: String,
    @ColumnInfo(name = "execution_id")
    val executionId: String,
    @ColumnInfo(name = "platform_scope")
    val platformScope: String,
    @ColumnInfo(name = "category_id")
    val categoryId: String,
    @ColumnInfo(name = "eligible_count")
    val eligibleCount: Int,
    @ColumnInfo(name = "excluded_count")
    val excludedCount: Int,
    @ColumnInfo(name = "missing_data_rate_pct")
    val missingDataRatePct: Double,
    @ColumnInfo(name = "source_composition_json")
    val sourceCompositionJson: String,
    @ColumnInfo(name = "time_coverage_start_ms")
    val timeCoverageStartMs: Long?,
    @ColumnInfo(name = "time_coverage_end_ms")
    val timeCoverageEndMs: Long?,
    @ColumnInfo(name = "duplicate_excluded_count")
    val duplicateExcludedCount: Int,
    @ColumnInfo(name = "conflicting_excluded_count")
    val conflictingExcludedCount: Int,
    @ColumnInfo(name = "reliability_rating")
    val reliabilityRating: String,
    @ColumnInfo(name = "reliability_rationale")
    val reliabilityRationale: String,
    @ColumnInfo(name = "uncertainty_summary")
    val uncertaintySummary: String,
    @ColumnInfo(name = "known_limitations")
    val knownLimitations: String,
    @ColumnInfo(name = "computed_at_ms")
    val computedAtMs: Long
)

@Entity(
    tableName = "statistical_distributions",
    foreignKeys = [
        ForeignKey(
            entity = StatisticalAnalysisExecutionEntity::class,
            parentColumns = ["execution_id"],
            childColumns = ["execution_id"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [
        Index(value = ["execution_id"]),
        Index(value = ["platform_scope"]),
        Index(value = ["category_id"]),
        Index(value = ["metric_name"])
    ]
)
data class StatisticalDistributionEntity(
    @PrimaryKey
    @ColumnInfo(name = "distribution_id")
    val distributionId: String,
    @ColumnInfo(name = "execution_id")
    val executionId: String,
    @ColumnInfo(name = "platform_scope")
    val platformScope: String,
    @ColumnInfo(name = "category_id")
    val categoryId: String,
    @ColumnInfo(name = "metric_name")
    val metricName: String, // HOME_GOALS, AWAY_GOALS, TOTAL_GOALS, GOAL_DIFFERENCE, SCORELINE_FREQ
    @ColumnInfo(name = "sample_size")
    val sampleSize: Int,
    @ColumnInfo(name = "mean_value")
    val meanValue: Double,
    @ColumnInfo(name = "median_value")
    val medianValue: Double,
    @ColumnInfo(name = "mode_label")
    val modeLabel: String,
    @ColumnInfo(name = "variance_value")
    val varianceValue: Double,
    @ColumnInfo(name = "std_dev_value")
    val stdDevValue: Double,
    @ColumnInfo(name = "q1_value")
    val q1Value: Double,
    @ColumnInfo(name = "q3_value")
    val q3Value: Double,
    @ColumnInfo(name = "iqr_value")
    val iqrValue: Double,
    @ColumnInfo(name = "min_value")
    val minValue: Double,
    @ColumnInfo(name = "max_value")
    val maxValue: Double,
    @ColumnInfo(name = "percentiles_json")
    val percentilesJson: String,
    @ColumnInfo(name = "frequency_map_json")
    val frequencyMapJson: String,
    @ColumnInfo(name = "reliability_rating")
    val reliabilityRating: String,
    @ColumnInfo(name = "assumptions_note")
    val assumptionsNote: String,
    @ColumnInfo(name = "computed_at_ms")
    val computedAtMs: Long
)

@Entity(
    tableName = "bayesian_analysis_results",
    foreignKeys = [
        ForeignKey(
            entity = StatisticalAnalysisExecutionEntity::class,
            parentColumns = ["execution_id"],
            childColumns = ["execution_id"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [
        Index(value = ["execution_id"]),
        Index(value = ["platform_scope"]),
        Index(value = ["category_id"]),
        Index(value = ["event_outcome_key"])
    ]
)
data class BayesianAnalysisResultEntity(
    @PrimaryKey
    @ColumnInfo(name = "bayesian_id")
    val bayesianId: String,
    @ColumnInfo(name = "execution_id")
    val executionId: String,
    @ColumnInfo(name = "platform_scope")
    val platformScope: String,
    @ColumnInfo(name = "category_id")
    val categoryId: String,
    @ColumnInfo(name = "event_outcome_key")
    val eventOutcomeKey: String, // HOME_WIN, DRAW, AWAY_WIN, OVER_2_5, BTTS
    @ColumnInfo(name = "observed_successes")
    val observedSuccesses: Int,
    @ColumnInfo(name = "sample_size")
    val sampleSize: Int,
    @ColumnInfo(name = "observed_frequency")
    val observedFrequency: Double,
    @ColumnInfo(name = "prior_label")
    val priorLabel: String,
    @ColumnInfo(name = "prior_alpha")
    val priorAlpha: Double,
    @ColumnInfo(name = "prior_beta")
    val priorBeta: Double,
    @ColumnInfo(name = "posterior_alpha")
    val posteriorAlpha: Double,
    @ColumnInfo(name = "posterior_beta")
    val posteriorBeta: Double,
    @ColumnInfo(name = "posterior_mean")
    val posteriorMean: Double,
    @ColumnInfo(name = "posterior_std_dev")
    val posteriorStdDev: Double,
    @ColumnInfo(name = "ci_95_low")
    val ci95Low: Double,
    @ColumnInfo(name = "ci_95_high")
    val ci95High: Double,
    @ColumnInfo(name = "sensitivity_json")
    val sensitivityJson: String,
    @ColumnInfo(name = "reliability_rating")
    val reliabilityRating: String,
    @ColumnInfo(name = "disclaimer")
    val disclaimer: String,
    @ColumnInfo(name = "computed_at_ms")
    val computedAtMs: Long
)

@Entity(
    tableName = "temporal_analysis_results",
    foreignKeys = [
        ForeignKey(
            entity = StatisticalAnalysisExecutionEntity::class,
            parentColumns = ["execution_id"],
            childColumns = ["execution_id"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [
        Index(value = ["execution_id"]),
        Index(value = ["platform_scope"]),
        Index(value = ["category_id"])
    ]
)
data class TemporalAnalysisResultEntity(
    @PrimaryKey
    @ColumnInfo(name = "temporal_id")
    val temporalId: String,
    @ColumnInfo(name = "execution_id")
    val executionId: String,
    @ColumnInfo(name = "platform_scope")
    val platformScope: String,
    @ColumnInfo(name = "category_id")
    val categoryId: String,
    @ColumnInfo(name = "timestamp_basis")
    val timestampBasis: String, // EVENT_KICKOFF, MIXED_WITH_OBSERVATION_SUBSTITUTE, OBSERVATION_TIME_SUBSTITUTE
    @ColumnInfo(name = "event_time_count")
    val eventTimeCount: Int,
    @ColumnInfo(name = "observation_substitute_count")
    val observationSubstituteCount: Int,
    @ColumnInfo(name = "sample_size")
    val sampleSize: Int,
    @ColumnInfo(name = "window_size")
    val windowSize: Int,
    @ColumnInfo(name = "trend_slope_per_event")
    val trendSlopePerEvent: Double,
    @ColumnInfo(name = "volatility_std_dev")
    val volatilityStdDev: Double,
    @ColumnInfo(name = "rolling_averages_json")
    val rollingAveragesJson: String,
    @ColumnInfo(name = "period_distributions_json")
    val periodDistributionsJson: String,
    @ColumnInfo(name = "change_points_json")
    val changePointsJson: String,
    @ColumnInfo(name = "leakage_guard_note")
    val leakageGuardNote: String,
    @ColumnInfo(name = "reliability_rating")
    val reliabilityRating: String,
    @ColumnInfo(name = "computed_at_ms")
    val computedAtMs: Long
)

@Entity(
    tableName = "transition_analysis_results",
    foreignKeys = [
        ForeignKey(
            entity = StatisticalAnalysisExecutionEntity::class,
            parentColumns = ["execution_id"],
            childColumns = ["execution_id"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [
        Index(value = ["execution_id"]),
        Index(value = ["platform_scope"]),
        Index(value = ["category_id"]),
        Index(value = ["transition_domain"])
    ]
)
data class TransitionAnalysisResultEntity(
    @PrimaryKey
    @ColumnInfo(name = "transition_id")
    val transitionId: String,
    @ColumnInfo(name = "execution_id")
    val executionId: String,
    @ColumnInfo(name = "platform_scope")
    val platformScope: String,
    @ColumnInfo(name = "category_id")
    val categoryId: String,
    @ColumnInfo(name = "transition_domain")
    val transitionDomain: String, // OUTCOME_STATE, GOAL_BAND_STATE, SCORE_STATE
    @ColumnInfo(name = "transition_count")
    val transitionCount: Int,
    @ColumnInfo(name = "state_labels_json")
    val stateLabelsJson: String,
    @ColumnInfo(name = "counts_matrix_json")
    val countsMatrixJson: String,
    @ColumnInfo(name = "probability_matrix_json")
    val probabilityMatrixJson: String,
    @ColumnInfo(name = "conditional_frequencies_json")
    val conditionalFrequenciesJson: String,
    @ColumnInfo(name = "markov_stationary_json")
    val markovStationaryJson: String?,
    @ColumnInfo(name = "split_half_stability_tv")
    val splitHalfStabilityTv: Double?,
    @ColumnInfo(name = "reliability_rating")
    val reliabilityRating: String,
    @ColumnInfo(name = "non_predictive_disclaimer")
    val nonPredictiveDisclaimer: String,
    @ColumnInfo(name = "computed_at_ms")
    val computedAtMs: Long
)

@Entity(
    tableName = "statistical_anomaly_results",
    foreignKeys = [
        ForeignKey(
            entity = StatisticalAnalysisExecutionEntity::class,
            parentColumns = ["execution_id"],
            childColumns = ["execution_id"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [
        Index(value = ["execution_id"]),
        Index(value = ["platform_scope"]),
        Index(value = ["category_id"]),
        Index(value = ["detection_method"]),
        Index(value = ["severity"])
    ]
)
data class StatisticalAnomalyResultEntity(
    @PrimaryKey
    @ColumnInfo(name = "stat_anomaly_id")
    val statAnomalyId: String,
    @ColumnInfo(name = "execution_id")
    val executionId: String,
    @ColumnInfo(name = "platform_scope")
    val platformScope: String,
    @ColumnInfo(name = "category_id")
    val categoryId: String,
    @ColumnInfo(name = "event_id")
    val eventId: String?,
    @ColumnInfo(name = "detection_method")
    val detectionMethod: String, // Z_SCORE, IQR_OUTLIER, DISTRIBUTION_DEVIATION, TEMPORAL_CHANGE, FREQUENCY_SPIKE, CROSS_PLATFORM_DEVIATION
    @ColumnInfo(name = "metric_name")
    val metricName: String,
    @ColumnInfo(name = "baseline_description")
    val baselineDescription: String,
    @ColumnInfo(name = "observed_value")
    val observedValue: String,
    @ColumnInfo(name = "threshold_description")
    val thresholdDescription: String,
    @ColumnInfo(name = "statistic_value")
    val statisticValue: Double,
    @ColumnInfo(name = "sample_size")
    val sampleSize: Int,
    @ColumnInfo(name = "severity")
    val severity: String, // INFORMATIONAL, MODERATE, SIGNIFICANT
    @ColumnInfo(name = "limitation_note")
    val limitationNote: String,
    @ColumnInfo(name = "detected_at_ms")
    val detectedAtMs: Long
)

@Entity(
    tableName = "monte_carlo_simulations",
    indices = [
        Index(value = ["platform_scope"]),
        Index(value = ["category_id"]),
        Index(value = ["random_seed"]),
        Index(value = ["executed_at_ms"])
    ]
)
data class MonteCarloSimulationEntity(
    @PrimaryKey
    @ColumnInfo(name = "simulation_id")
    val simulationId: String,
    @ColumnInfo(name = "execution_id")
    val executionId: String?,
    @ColumnInfo(name = "platform_scope")
    val platformScope: String,
    @ColumnInfo(name = "category_id")
    val categoryId: String,
    @ColumnInfo(name = "random_seed")
    val randomSeed: Long,
    @ColumnInfo(name = "simulation_count")
    val simulationCount: Int,
    @ColumnInfo(name = "observed_sample_size")
    val observedSampleSize: Int,
    @ColumnInfo(name = "dataset_fingerprint")
    val datasetFingerprint: String,
    @ColumnInfo(name = "assumptions_json")
    val assumptionsJson: String,
    @ColumnInfo(name = "observed_mean_total_goals")
    val observedMeanTotalGoals: Double,
    @ColumnInfo(name = "simulated_mean_total_goals")
    val simulatedMeanTotalGoals: Double,
    @ColumnInfo(name = "simulated_median_total_goals")
    val simulatedMedianTotalGoals: Double,
    @ColumnInfo(name = "simulated_std_dev_goals")
    val simulatedStdDevGoals: Double,
    @ColumnInfo(name = "mean_goals_ci95_low")
    val meanGoalsCi95Low: Double,
    @ColumnInfo(name = "mean_goals_ci95_high")
    val meanGoalsCi95High: Double,
    @ColumnInfo(name = "outcome_comparison_json")
    val outcomeComparisonJson: String,
    @ColumnInfo(name = "simulated_scoreline_probs_json")
    val simulatedScorelineProbsJson: String,
    @ColumnInfo(name = "simulation_label")
    val simulationLabel: String, // Always "SIMULATED_ONLY_NOT_OBSERVED"
    @ColumnInfo(name = "reliability_rating")
    val reliabilityRating: String,
    @ColumnInfo(name = "disclaimer")
    val disclaimer: String,
    @ColumnInfo(name = "executed_by_uid")
    val executedByUid: String,
    @ColumnInfo(name = "executed_at_ms")
    val executedAtMs: Long
)
