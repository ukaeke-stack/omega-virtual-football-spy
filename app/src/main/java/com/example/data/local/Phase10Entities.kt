package com.example.data.local

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

// ==================== PHASE 10 ENTITIES (Schema v11) ====================
// Governed Autonomous Learning & Model Evolution Infrastructure

@Entity(
    tableName = "model_registry",
    indices = [
        Index(value = ["model_family"]),
        Index(value = ["algorithm_id"]),
        Index(value = ["current_status"]),
        Index(value = ["updated_at_ms"])
    ]
)
data class ModelRegistryEntity(
    @PrimaryKey
    @ColumnInfo(name = "model_id")
    val modelId: String,
    @ColumnInfo(name = "model_name")
    val modelName: String,
    @ColumnInfo(name = "model_family")
    val modelFamily: String,
    @ColumnInfo(name = "algorithm_id")
    val algorithmId: String,
    @ColumnInfo(name = "execution_stage")
    val executionStage: String, // STAGE_A_STATISTICAL, STAGE_B_ML, STAGE_C_RESEARCH
    @ColumnInfo(name = "implementation_status")
    val implementationStatus: String, // IMPLEMENTED, PREPARED_BACKEND_ONLY
    @ColumnInfo(name = "category_scope")
    val categoryScope: String,
    @ColumnInfo(name = "platform_scope")
    val platformScope: String,
    @ColumnInfo(name = "latest_version_id")
    val latestVersionId: String? = null,
    @ColumnInfo(name = "latest_version_number")
    val latestVersionNumber: Int = 0,
    @ColumnInfo(name = "approved_version_id")
    val approvedVersionId: String? = null,
    @ColumnInfo(name = "current_status")
    val currentStatus: String,
    @ColumnInfo(name = "description")
    val description: String,
    @ColumnInfo(name = "created_by_uid")
    val createdByUid: String,
    @ColumnInfo(name = "created_at_ms")
    val createdAtMs: Long,
    @ColumnInfo(name = "updated_at_ms")
    val updatedAtMs: Long
)

@Entity(
    tableName = "model_versions",
    indices = [
        Index(value = ["model_id"]),
        Index(value = ["lifecycle_status"]),
        Index(value = ["dataset_fingerprint"]),
        Index(value = ["is_synthetic_only"]),
        Index(value = ["created_at_ms"])
    ]
)
data class ModelVersionEntity(
    @PrimaryKey
    @ColumnInfo(name = "version_id")
    val versionId: String,
    @ColumnInfo(name = "model_id")
    val modelId: String,
    @ColumnInfo(name = "model_name")
    val modelName: String,
    @ColumnInfo(name = "version_number")
    val versionNumber: Int,
    @ColumnInfo(name = "algorithm_id")
    val algorithmId: String,
    @ColumnInfo(name = "model_family")
    val modelFamily: String,
    @ColumnInfo(name = "lifecycle_status")
    val lifecycleStatus: String,
    @ColumnInfo(name = "config_json")
    val configJson: String,
    @ColumnInfo(name = "feature_definitions_json")
    val featureDefinitionsJson: String,
    @ColumnInfo(name = "dataset_snapshot_id")
    val datasetSnapshotId: String,
    @ColumnInfo(name = "dataset_fingerprint")
    val datasetFingerprint: String,
    @ColumnInfo(name = "category_scope")
    val categoryScope: String,
    @ColumnInfo(name = "platform_scope")
    val platformScope: String,
    @ColumnInfo(name = "is_synthetic_only")
    val isSyntheticOnly: Boolean = false,
    @ColumnInfo(name = "artifact_storage_ref")
    val artifactStorageRef: String? = null,
    @ColumnInfo(name = "artifact_sha256")
    val artifactSha256: String? = null,
    @ColumnInfo(name = "metrics_summary_json")
    val metricsSummaryJson: String = "{}",
    @ColumnInfo(name = "holdout_brier_score")
    val holdoutBrierScore: Double? = null,
    @ColumnInfo(name = "holdout_log_loss")
    val holdoutLogLoss: Double? = null,
    @ColumnInfo(name = "holdout_ece")
    val holdoutEce: Double? = null,
    @ColumnInfo(name = "training_execution_id")
    val trainingExecutionId: String? = null,
    @ColumnInfo(name = "trained_by_uid")
    val trainedByUid: String,
    @ColumnInfo(name = "trained_by_role")
    val trainedByRole: String,
    @ColumnInfo(name = "trained_at_ms")
    val trainedAtMs: Long? = null,
    @ColumnInfo(name = "approved_at_ms")
    val approvedAtMs: Long? = null,
    @ColumnInfo(name = "approved_by_uid")
    val approvedByUid: String? = null,
    @ColumnInfo(name = "rejection_reason")
    val rejectionReason: String? = null,
    @ColumnInfo(name = "created_at_ms")
    val createdAtMs: Long
)

@Entity(
    tableName = "dataset_snapshots",
    indices = [
        Index(value = ["dataset_fingerprint"]),
        Index(value = ["category_scope"]),
        Index(value = ["platform_scope"]),
        Index(value = ["eligibility_status"]),
        Index(value = ["created_at_ms"])
    ]
)
data class DatasetSnapshotEntity(
    @PrimaryKey
    @ColumnInfo(name = "snapshot_id")
    val snapshotId: String,
    @ColumnInfo(name = "snapshot_name")
    val snapshotName: String,
    @ColumnInfo(name = "dataset_fingerprint")
    val datasetFingerprint: String,
    @ColumnInfo(name = "category_scope")
    val categoryScope: String,
    @ColumnInfo(name = "platform_scope")
    val platformScope: String,
    @ColumnInfo(name = "split_strategy")
    val splitStrategy: String, // CHRONOLOGICAL_3WAY, ROLLING_WINDOW, EXPANDING_WINDOW
    @ColumnInfo(name = "eligibility_status")
    val eligibilityStatus: String, // ELIGIBLE, RESEARCH_ONLY, INSUFFICIENT_DATA, NOT_TRAINABLE
    @ColumnInfo(name = "is_synthetic_only")
    val isSyntheticOnly: Boolean = false,
    @ColumnInfo(name = "total_source_records")
    val totalSourceRecords: Int,
    @ColumnInfo(name = "eligible_record_count")
    val eligibleRecordCount: Int,
    @ColumnInfo(name = "train_count")
    val trainCount: Int,
    @ColumnInfo(name = "validation_count")
    val validationCount: Int,
    @ColumnInfo(name = "holdout_count")
    val holdoutCount: Int,
    @ColumnInfo(name = "excluded_count")
    val excludedCount: Int,
    @ColumnInfo(name = "exclusions_json")
    val exclusionsJson: String,
    @ColumnInfo(name = "leakage_defects_count")
    val leakageDefectsCount: Int,
    @ColumnInfo(name = "leakage_findings_json")
    val leakageFindingsJson: String,
    @ColumnInfo(name = "source_refs_json")
    val sourceRefsJson: String,
    @ColumnInfo(name = "time_start_ms")
    val timeStartMs: Long? = null,
    @ColumnInfo(name = "time_end_ms")
    val timeEndMs: Long? = null,
    @ColumnInfo(name = "train_cutoff_ms")
    val trainCutoffMs: Long? = null,
    @ColumnInfo(name = "val_cutoff_ms")
    val valCutoffMs: Long? = null,
    @ColumnInfo(name = "created_by_uid")
    val createdByUid: String,
    @ColumnInfo(name = "created_by_role")
    val createdByRole: String,
    @ColumnInfo(name = "created_at_ms")
    val createdAtMs: Long
)

@Entity(
    tableName = "dataset_eligibility_assessments",
    indices = [
        Index(value = ["snapshot_id"]),
        Index(value = ["category_scope"]),
        Index(value = ["eligibility_status"]),
        Index(value = ["assessed_at_ms"])
    ]
)
data class DatasetEligibilityAssessmentEntity(
    @PrimaryKey
    @ColumnInfo(name = "assessment_id")
    val assessmentId: String,
    @ColumnInfo(name = "snapshot_id")
    val snapshotId: String? = null,
    @ColumnInfo(name = "category_scope")
    val categoryScope: String,
    @ColumnInfo(name = "platform_scope")
    val platformScope: String,
    @ColumnInfo(name = "eligibility_status")
    val eligibilityStatus: String,
    @ColumnInfo(name = "is_synthetic_only")
    val isSyntheticOnly: Boolean = false,
    @ColumnInfo(name = "total_records_scanned")
    val totalRecordsScanned: Int,
    @ColumnInfo(name = "eligible_real_records")
    val eligibleRealRecords: Int,
    @ColumnInfo(name = "excluded_rejected")
    val excludedRejected: Int,
    @ColumnInfo(name = "excluded_duplicate")
    val excludedDuplicate: Int,
    @ColumnInfo(name = "excluded_unverified")
    val excludedUnverified: Int,
    @ColumnInfo(name = "excluded_incomplete")
    val excludedIncomplete: Int,
    @ColumnInfo(name = "excluded_conflicting")
    val excludedConflicting: Int,
    @ColumnInfo(name = "excluded_missing_timestamps")
    val excludedMissingTimestamps: Int,
    @ColumnInfo(name = "excluded_category_mismatch")
    val excludedCategoryMismatch: Int,
    @ColumnInfo(name = "provenance_score_pct")
    val provenanceScorePct: Int,
    @ColumnInfo(name = "blocking_reasons_json")
    val blockingReasonsJson: String,
    @ColumnInfo(name = "dataset_fingerprint")
    val datasetFingerprint: String,
    @ColumnInfo(name = "assessed_by_uid")
    val assessedByUid: String,
    @ColumnInfo(name = "assessed_by_role")
    val assessedByRole: String,
    @ColumnInfo(name = "assessed_at_ms")
    val assessedAtMs: Long
)

@Entity(
    tableName = "experiment_configurations",
    indices = [
        Index(value = ["algorithm_id"]),
        Index(value = ["category_scope"]),
        Index(value = ["updated_at_ms"])
    ]
)
data class ExperimentConfigurationEntity(
    @PrimaryKey
    @ColumnInfo(name = "config_id")
    val configId: String,
    @ColumnInfo(name = "name")
    val name: String,
    @ColumnInfo(name = "algorithm_id")
    val algorithmId: String,
    @ColumnInfo(name = "category_scope")
    val categoryScope: String,
    @ColumnInfo(name = "platform_scope")
    val platformScope: String,
    @ColumnInfo(name = "split_strategy")
    val splitStrategy: String,
    @ColumnInfo(name = "hyperparameters_json")
    val hyperparametersJson: String,
    @ColumnInfo(name = "min_real_samples")
    val minRealSamples: Int = 30,
    @ColumnInfo(name = "max_allowed_brier")
    val maxAllowedBrier: Double = 0.72,
    @ColumnInfo(name = "max_allowed_ece")
    val maxAllowedEce: Double = 0.12,
    @ColumnInfo(name = "drift_psi_threshold")
    val driftPsiThreshold: Double = 0.20,
    @ColumnInfo(name = "retraining_enabled")
    val retrainingEnabled: Boolean = false,
    @ColumnInfo(name = "is_default")
    val isDefault: Boolean = false,
    @ColumnInfo(name = "created_by_uid")
    val createdByUid: String,
    @ColumnInfo(name = "created_at_ms")
    val createdAtMs: Long,
    @ColumnInfo(name = "updated_at_ms")
    val updatedAtMs: Long
)

@Entity(
    tableName = "training_executions",
    indices = [
        Index(value = ["model_id"]),
        Index(value = ["version_id"]),
        Index(value = ["dataset_snapshot_id"]),
        Index(value = ["execution_status"]),
        Index(value = ["started_at_ms"])
    ]
)
data class TrainingExecutionEntity(
    @PrimaryKey
    @ColumnInfo(name = "execution_id")
    val executionId: String,
    @ColumnInfo(name = "model_id")
    val modelId: String,
    @ColumnInfo(name = "version_id")
    val versionId: String? = null,
    @ColumnInfo(name = "algorithm_id")
    val algorithmId: String,
    @ColumnInfo(name = "dataset_snapshot_id")
    val datasetSnapshotId: String,
    @ColumnInfo(name = "dataset_fingerprint")
    val datasetFingerprint: String,
    @ColumnInfo(name = "execution_environment")
    val executionEnvironment: String, // ON_DEVICE_KOTLIN_JVM, BACKEND_WORKER_REQUIRED
    @ColumnInfo(name = "execution_status")
    val executionStatus: String,
    @ColumnInfo(name = "is_synthetic_only")
    val isSyntheticOnly: Boolean = false,
    @ColumnInfo(name = "hyperparameters_json")
    val hyperparametersJson: String,
    @ColumnInfo(name = "summary_message")
    val summaryMessage: String,
    @ColumnInfo(name = "error_details")
    val errorDetails: String? = null,
    @ColumnInfo(name = "duration_ms")
    val durationMs: Long = 0L,
    @ColumnInfo(name = "actor_uid")
    val actorUid: String,
    @ColumnInfo(name = "actor_role")
    val actorRole: String,
    @ColumnInfo(name = "started_at_ms")
    val startedAtMs: Long,
    @ColumnInfo(name = "completed_at_ms")
    val completedAtMs: Long? = null
)

@Entity(
    tableName = "model_evaluation_results",
    indices = [
        Index(value = ["version_id"]),
        Index(value = ["model_id"]),
        Index(value = ["dataset_fingerprint"]),
        Index(value = ["partition_name"]),
        Index(value = ["evaluated_at_ms"])
    ]
)
data class ModelEvaluationResultEntity(
    @PrimaryKey
    @ColumnInfo(name = "evaluation_id")
    val evaluationId: String,
    @ColumnInfo(name = "model_id")
    val modelId: String,
    @ColumnInfo(name = "version_id")
    val versionId: String,
    @ColumnInfo(name = "dataset_snapshot_id")
    val datasetSnapshotId: String,
    @ColumnInfo(name = "dataset_fingerprint")
    val datasetFingerprint: String,
    @ColumnInfo(name = "partition_name")
    val partitionName: String, // VALIDATION, HOLDOUT, BACKTEST_ROLLING, BACKTEST_EXPANDING
    @ColumnInfo(name = "sample_size")
    val sampleSize: Int,
    @ColumnInfo(name = "period_start_ms")
    val periodStartMs: Long? = null,
    @ColumnInfo(name = "period_end_ms")
    val periodEndMs: Long? = null,
    @ColumnInfo(name = "excluded_count")
    val excludedCount: Int,
    @ColumnInfo(name = "brier_score")
    val brierScore: Double,
    @ColumnInfo(name = "log_loss")
    val logLoss: Double,
    @ColumnInfo(name = "expected_calibration_error")
    val expectedCalibrationError: Double,
    @ColumnInfo(name = "roc_auc_macro")
    val rocAucMacro: Double? = null,
    @ColumnInfo(name = "pr_auc_macro")
    val prAucMacro: Double? = null,
    @ColumnInfo(name = "mae")
    val mae: Double,
    @ColumnInfo(name = "rmse")
    val rmse: Double,
    @ColumnInfo(name = "residual_mean")
    val residualMean: Double,
    @ColumnInfo(name = "residual_std")
    val residualStd: Double,
    @ColumnInfo(name = "baseline_brier_delta")
    val baselineBrierDelta: Double? = null,
    @ColumnInfo(name = "calibration_bins_json")
    val calibrationBinsJson: String,
    @ColumnInfo(name = "limitations")
    val limitations: String,
    @ColumnInfo(name = "evaluated_by_uid")
    val evaluatedByUid: String,
    @ColumnInfo(name = "evaluated_at_ms")
    val evaluatedAtMs: Long
)

@Entity(
    tableName = "model_competition_results",
    indices = [
        Index(value = ["dataset_fingerprint"]),
        Index(value = ["compared_at_ms"])
    ]
)
data class ModelCompetitionResultEntity(
    @PrimaryKey
    @ColumnInfo(name = "competition_id")
    val competitionId: String,
    @ColumnInfo(name = "dataset_snapshot_id")
    val datasetSnapshotId: String,
    @ColumnInfo(name = "dataset_fingerprint")
    val datasetFingerprint: String,
    @ColumnInfo(name = "partition_name")
    val partitionName: String,
    @ColumnInfo(name = "candidate_version_ids_json")
    val candidateVersionIdsJson: String,
    @ColumnInfo(name = "rankings_json")
    val rankingsJson: String,
    @ColumnInfo(name = "leading_version_id")
    val leadingVersionId: String? = null,
    @ColumnInfo(name = "baseline_version_id")
    val baselineVersionId: String? = null,
    @ColumnInfo(name = "conclusion_notes")
    val conclusionNotes: String,
    @ColumnInfo(name = "compared_by_uid")
    val comparedByUid: String,
    @ColumnInfo(name = "compared_at_ms")
    val comparedAtMs: Long
)

@Entity(
    tableName = "performance_ledger",
    indices = [
        Index(value = ["version_id"]),
        Index(value = ["model_id"]),
        Index(value = ["dataset_fingerprint"]),
        Index(value = ["recorded_at_ms"])
    ]
)
data class PerformanceLedgerEntity(
    @PrimaryKey
    @ColumnInfo(name = "ledger_id")
    val ledgerId: String,
    @ColumnInfo(name = "model_id")
    val modelId: String,
    @ColumnInfo(name = "version_id")
    val versionId: String,
    @ColumnInfo(name = "entry_type")
    val entryType: String, // EVALUATION, DRIFT_CHECK, APPROVAL_DECISION, RETRAINING_RECOMMENDATION, ROLLBACK
    @ColumnInfo(name = "dataset_fingerprint")
    val datasetFingerprint: String,
    @ColumnInfo(name = "evaluation_period_label")
    val evaluationPeriodLabel: String,
    @ColumnInfo(name = "sample_size")
    val sampleSize: Int,
    @ColumnInfo(name = "metrics_json")
    val metricsJson: String,
    @ColumnInfo(name = "baseline_comparison_summary")
    val baselineComparisonSummary: String,
    @ColumnInfo(name = "drift_findings_summary")
    val driftFindingsSummary: String,
    @ColumnInfo(name = "approval_decision_summary")
    val approvalDecisionSummary: String,
    @ColumnInfo(name = "retraining_recommendation")
    val retrainingRecommendation: String,
    @ColumnInfo(name = "actor_uid")
    val actorUid: String,
    @ColumnInfo(name = "recorded_at_ms")
    val recordedAtMs: Long
)

@Entity(
    tableName = "drift_assessments",
    indices = [
        Index(value = ["version_id"]),
        Index(value = ["drift_severity"]),
        Index(value = ["assessed_at_ms"])
    ]
)
data class DriftAssessmentEntity(
    @PrimaryKey
    @ColumnInfo(name = "drift_id")
    val driftId: String,
    @ColumnInfo(name = "model_id")
    val modelId: String,
    @ColumnInfo(name = "version_id")
    val versionId: String,
    @ColumnInfo(name = "reference_fingerprint")
    val referenceFingerprint: String,
    @ColumnInfo(name = "current_fingerprint")
    val currentFingerprint: String,
    @ColumnInfo(name = "goal_rate_shift")
    val goalRateShift: Double,
    @ColumnInfo(name = "outcome_psi")
    val outcomePsi: Double,
    @ColumnInfo(name = "brier_degradation")
    val brierDegradation: Double? = null,
    @ColumnInfo(name = "drift_severity")
    val driftSeverity: String, // NONE, WATCH, WARNING, CRITICAL, INSUFFICIENT_DATA
    @ColumnInfo(name = "retraining_recommended")
    val retrainingRecommended: Boolean,
    @ColumnInfo(name = "explanation")
    val explanation: String,
    @ColumnInfo(name = "findings_json")
    val findingsJson: String,
    @ColumnInfo(name = "assessed_by_uid")
    val assessedByUid: String,
    @ColumnInfo(name = "assessed_at_ms")
    val assessedAtMs: Long
)

@Entity(
    tableName = "promotion_decisions",
    indices = [
        Index(value = ["version_id"]),
        Index(value = ["model_id"]),
        Index(value = ["decision_status"]),
        Index(value = ["decided_at_ms"])
    ]
)
data class PromotionDecisionEntity(
    @PrimaryKey
    @ColumnInfo(name = "decision_id")
    val decisionId: String,
    @ColumnInfo(name = "model_id")
    val modelId: String,
    @ColumnInfo(name = "version_id")
    val versionId: String,
    @ColumnInfo(name = "previous_approved_version_id")
    val previousApprovedVersionId: String? = null,
    @ColumnInfo(name = "action_type")
    val actionType: String, // REQUEST_PROMOTION, MOVE_TO_SHADOW, APPROVE, REJECT, RETIRE, ROLLBACK
    @ColumnInfo(name = "decision_status")
    val decisionStatus: String, // PENDING_APPROVAL, APPROVED, REJECTED, BLOCKED_BY_GATES, EXECUTED
    @ColumnInfo(name = "gates_checklist_json")
    val gatesChecklistJson: String,
    @ColumnInfo(name = "all_gates_passed")
    val allGatesPassed: Boolean,
    @ColumnInfo(name = "rationale")
    val rationale: String,
    @ColumnInfo(name = "requested_by_uid")
    val requestedByUid: String,
    @ColumnInfo(name = "requested_by_role")
    val requestedByRole: String,
    @ColumnInfo(name = "decided_by_uid")
    val decidedByUid: String? = null,
    @ColumnInfo(name = "decided_by_role")
    val decidedByRole: String? = null,
    @ColumnInfo(name = "created_at_ms")
    val createdAtMs: Long,
    @ColumnInfo(name = "decided_at_ms")
    val decidedAtMs: Long? = null
)

@Entity(
    tableName = "model_lifecycle_history",
    indices = [
        Index(value = ["model_id"]),
        Index(value = ["version_id"]),
        Index(value = ["transitioned_at_ms"])
    ]
)
data class ModelLifecycleHistoryEntity(
    @PrimaryKey
    @ColumnInfo(name = "history_id")
    val historyId: String,
    @ColumnInfo(name = "model_id")
    val modelId: String,
    @ColumnInfo(name = "version_id")
    val versionId: String,
    @ColumnInfo(name = "from_status")
    val fromStatus: String,
    @ColumnInfo(name = "to_status")
    val toStatus: String,
    @ColumnInfo(name = "reason")
    val reason: String,
    @ColumnInfo(name = "actor_uid")
    val actorUid: String,
    @ColumnInfo(name = "actor_role")
    val actorRole: String,
    @ColumnInfo(name = "transitioned_at_ms")
    val transitionedAtMs: Long
)
