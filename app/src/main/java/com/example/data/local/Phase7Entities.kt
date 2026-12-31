package com.example.data.local

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

// ==================== PHASE 7 ENTITIES (Schema v8) ====================

@Entity(
    tableName = "command_execution_records",
    indices = [
        Index(value = ["responsible_uid"]),
        Index(value = ["operation_type"]),
        Index(value = ["execution_status"]),
        Index(value = ["risk_level"]),
        Index(value = ["created_at_ms"]),
        Index(value = ["job_id"])
    ]
)
data class CommandExecutionRecordEntity(
    @PrimaryKey
    @ColumnInfo(name = "execution_id")
    val executionId: String,
    @ColumnInfo(name = "original_command")
    val originalCommand: String,
    @ColumnInfo(name = "normalized_command")
    val normalizedCommand: String,
    @ColumnInfo(name = "operation_type")
    val operationType: String,
    @ColumnInfo(name = "risk_level")
    val riskLevel: String,
    @ColumnInfo(name = "required_role")
    val requiredRole: String,
    @ColumnInfo(name = "extracted_params_json")
    val extractedParamsJson: String,
    @ColumnInfo(name = "target_platform")
    val targetPlatform: String,
    @ColumnInfo(name = "target_category")
    val targetCategory: String,
    @ColumnInfo(name = "target_timeframe")
    val targetTimeframe: String,
    @ColumnInfo(name = "responsible_uid")
    val responsibleUid: String,
    @ColumnInfo(name = "responsible_role")
    val responsibleRole: String,
    @ColumnInfo(name = "execution_status")
    val executionStatus: String,
    @ColumnInfo(name = "job_id")
    val jobId: String? = null,
    @ColumnInfo(name = "confirmation_id")
    val confirmationId: String? = null,
    @ColumnInfo(name = "result_summary")
    val resultSummary: String,
    @ColumnInfo(name = "error_details")
    val errorDetails: String? = null,
    @ColumnInfo(name = "limitations")
    val limitations: String = "",
    @ColumnInfo(name = "source_references")
    val sourceReferences: String = "none",
    @ColumnInfo(name = "dataset_fingerprint")
    val datasetFingerprint: String? = null,
    @ColumnInfo(name = "duration_ms")
    val durationMs: Long = 0L,
    @ColumnInfo(name = "audit_ref")
    val auditRef: String,
    @ColumnInfo(name = "created_at_ms")
    val createdAtMs: Long,
    @ColumnInfo(name = "completed_at_ms")
    val completedAtMs: Long? = null
)

@Entity(
    tableName = "job_executions",
    indices = [
        Index(value = ["current_status"]),
        Index(value = ["operation_type"]),
        Index(value = ["responsible_uid"]),
        Index(value = ["schedule_id"]),
        Index(value = ["dedup_key"]),
        Index(value = ["created_at_ms"])
    ]
)
data class JobExecutionEntity(
    @PrimaryKey
    @ColumnInfo(name = "job_id")
    val jobId: String,
    @ColumnInfo(name = "execution_id")
    val executionId: String? = null,
    @ColumnInfo(name = "schedule_id")
    val scheduleId: String? = null,
    @ColumnInfo(name = "work_request_id")
    val workRequestId: String? = null,
    @ColumnInfo(name = "unique_work_name")
    val uniqueWorkName: String,
    @ColumnInfo(name = "original_command")
    val originalCommand: String,
    @ColumnInfo(name = "normalized_command")
    val normalizedCommand: String,
    @ColumnInfo(name = "responsible_uid")
    val responsibleUid: String,
    @ColumnInfo(name = "responsible_role")
    val responsibleRole: String,
    @ColumnInfo(name = "operation_type")
    val operationType: String,
    @ColumnInfo(name = "risk_level")
    val riskLevel: String,
    @ColumnInfo(name = "params_json")
    val paramsJson: String,
    @ColumnInfo(name = "target_platform")
    val targetPlatform: String,
    @ColumnInfo(name = "target_category")
    val targetCategory: String,
    @ColumnInfo(name = "dedup_key")
    val dedupKey: String,
    @ColumnInfo(name = "current_status")
    val currentStatus: String,
    @ColumnInfo(name = "progress_percent")
    val progressPercent: Int = 0,
    @ColumnInfo(name = "progress_label")
    val progressLabel: String = "Queued",
    @ColumnInfo(name = "result_summary")
    val resultSummary: String? = null,
    @ColumnInfo(name = "error_details")
    val errorDetails: String? = null,
    @ColumnInfo(name = "retry_count")
    val retryCount: Int = 0,
    @ColumnInfo(name = "max_retries")
    val maxRetries: Int = 2,
    @ColumnInfo(name = "next_retry_at_ms")
    val nextRetryAtMs: Long? = null,
    @ColumnInfo(name = "audit_ref")
    val auditRef: String,
    @ColumnInfo(name = "created_at_ms")
    val createdAtMs: Long,
    @ColumnInfo(name = "started_at_ms")
    val startedAtMs: Long? = null,
    @ColumnInfo(name = "completed_at_ms")
    val completedAtMs: Long? = null,
    @ColumnInfo(name = "updated_at_ms")
    val updatedAtMs: Long
)

@Entity(
    tableName = "operational_schedules",
    indices = [
        Index(value = ["operation_type"]),
        Index(value = ["is_enabled"]),
        Index(value = ["target_platform"]),
        Index(value = ["next_execution_at_ms"])
    ]
)
data class OperationalScheduleEntity(
    @PrimaryKey
    @ColumnInfo(name = "schedule_id")
    val scheduleId: String,
    @ColumnInfo(name = "name")
    val name: String,
    @ColumnInfo(name = "operation_type")
    val operationType: String,
    @ColumnInfo(name = "target_platform")
    val targetPlatform: String,
    @ColumnInfo(name = "target_category")
    val targetCategory: String,
    @ColumnInfo(name = "params_json")
    val paramsJson: String = "{}",
    @ColumnInfo(name = "frequency_minutes")
    val frequencyMinutes: Int,
    @ColumnInfo(name = "timezone_id")
    val timezoneId: String = "UTC",
    @ColumnInfo(name = "is_enabled")
    val isEnabled: Boolean = true,
    @ColumnInfo(name = "retry_limit")
    val retryLimit: Int = 2,
    @ColumnInfo(name = "backoff_seconds")
    val backoffSeconds: Int = 60,
    @ColumnInfo(name = "work_request_id")
    val workRequestId: String? = null,
    @ColumnInfo(name = "unique_work_name")
    val uniqueWorkName: String,
    @ColumnInfo(name = "last_execution_at_ms")
    val lastExecutionAtMs: Long? = null,
    @ColumnInfo(name = "last_execution_status")
    val lastExecutionStatus: String? = null,
    @ColumnInfo(name = "last_error")
    val lastError: String? = null,
    @ColumnInfo(name = "next_execution_at_ms")
    val nextExecutionAtMs: Long? = null,
    @ColumnInfo(name = "failure_count")
    val failureCount: Int = 0,
    @ColumnInfo(name = "consecutive_failures")
    val consecutiveFailures: Int = 0,
    @ColumnInfo(name = "created_by_uid")
    val createdByUid: String,
    @ColumnInfo(name = "created_by_role")
    val createdByRole: String,
    @ColumnInfo(name = "created_at_ms")
    val createdAtMs: Long,
    @ColumnInfo(name = "updated_at_ms")
    val updatedAtMs: Long
)

@Entity(
    tableName = "job_state_transitions",
    indices = [
        Index(value = ["job_id"]),
        Index(value = ["to_state"]),
        Index(value = ["transitioned_at_ms"])
    ]
)
data class JobStateTransitionEntity(
    @PrimaryKey
    @ColumnInfo(name = "transition_id")
    val transitionId: String,
    @ColumnInfo(name = "job_id")
    val jobId: String,
    @ColumnInfo(name = "from_state")
    val fromState: String?,
    @ColumnInfo(name = "to_state")
    val toState: String,
    @ColumnInfo(name = "reason")
    val reason: String,
    @ColumnInfo(name = "actor_uid")
    val actorUid: String,
    @ColumnInfo(name = "actor_role")
    val actorRole: String,
    @ColumnInfo(name = "transitioned_at_ms")
    val transitionedAtMs: Long
)

@Entity(
    tableName = "command_confirmations",
    indices = [
        Index(value = ["execution_id"]),
        Index(value = ["status"]),
        Index(value = ["requested_by_uid"]),
        Index(value = ["requested_at_ms"])
    ]
)
data class CommandConfirmationEntity(
    @PrimaryKey
    @ColumnInfo(name = "confirmation_id")
    val confirmationId: String,
    @ColumnInfo(name = "execution_id")
    val executionId: String,
    @ColumnInfo(name = "operation_type")
    val operationType: String,
    @ColumnInfo(name = "risk_level")
    val riskLevel: String,
    @ColumnInfo(name = "original_command")
    val originalCommand: String,
    @ColumnInfo(name = "normalized_command")
    val normalizedCommand: String,
    @ColumnInfo(name = "params_json")
    val paramsJson: String,
    @ColumnInfo(name = "target_platform")
    val targetPlatform: String,
    @ColumnInfo(name = "target_category")
    val targetCategory: String,
    @ColumnInfo(name = "impact_summary")
    val impactSummary: String,
    @ColumnInfo(name = "status")
    val status: String,
    @ColumnInfo(name = "requested_by_uid")
    val requestedByUid: String,
    @ColumnInfo(name = "requested_by_role")
    val requestedByRole: String,
    @ColumnInfo(name = "decided_by_uid")
    val decidedByUid: String? = null,
    @ColumnInfo(name = "decided_by_role")
    val decidedByRole: String? = null,
    @ColumnInfo(name = "decision_notes")
    val decisionNotes: String? = null,
    @ColumnInfo(name = "requested_at_ms")
    val requestedAtMs: Long,
    @ColumnInfo(name = "decided_at_ms")
    val decidedAtMs: Long? = null,
    @ColumnInfo(name = "expires_at_ms")
    val expiresAtMs: Long
)

@Entity(
    tableName = "operational_notifications",
    indices = [
        Index(value = ["dedup_key"]),
        Index(value = ["event_type"]),
        Index(value = ["is_dismissed"]),
        Index(value = ["is_read"]),
        Index(value = ["last_occurred_at_ms"])
    ]
)
data class OperationalNotificationEntity(
    @PrimaryKey
    @ColumnInfo(name = "notification_id")
    val notificationId: String,
    @ColumnInfo(name = "dedup_key")
    val dedupKey: String,
    @ColumnInfo(name = "event_type")
    val eventType: String,
    @ColumnInfo(name = "severity")
    val severity: String,
    @ColumnInfo(name = "title")
    val title: String,
    @ColumnInfo(name = "message")
    val message: String,
    @ColumnInfo(name = "related_job_id")
    val relatedJobId: String? = null,
    @ColumnInfo(name = "related_schedule_id")
    val relatedScheduleId: String? = null,
    @ColumnInfo(name = "platform_id")
    val platformId: String? = null,
    @ColumnInfo(name = "is_read")
    val isRead: Boolean = false,
    @ColumnInfo(name = "is_dismissed")
    val isDismissed: Boolean = false,
    @ColumnInfo(name = "occurrence_count")
    val occurrenceCount: Int = 1,
    @ColumnInfo(name = "created_at_ms")
    val createdAtMs: Long,
    @ColumnInfo(name = "last_occurred_at_ms")
    val lastOccurredAtMs: Long
)
