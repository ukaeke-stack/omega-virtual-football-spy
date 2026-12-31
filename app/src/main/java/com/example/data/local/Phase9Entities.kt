package com.example.data.local

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

// ==================== PHASE 9 ENTITIES (Schema v10) ====================

@Entity(
    tableName = "report_definitions",
    indices = [
        Index(value = ["report_category"]),
        Index(value = ["created_by_uid"]),
        Index(value = ["created_at_ms"])
    ]
)
data class ReportDefinitionEntity(
    @PrimaryKey
    @ColumnInfo(name = "report_id")
    val reportId: String,
    @ColumnInfo(name = "title")
    val title: String,
    @ColumnInfo(name = "report_category")
    val reportCategory: String,
    @ColumnInfo(name = "platform_filter")
    val platformFilter: String? = null,
    @ColumnInfo(name = "category_filter")
    val categoryFilter: String? = null,
    @ColumnInfo(name = "start_date_ms")
    val startDateMs: Long? = null,
    @ColumnInfo(name = "end_date_ms")
    val endDateMs: Long? = null,
    @ColumnInfo(name = "verification_status_filter")
    val verificationStatusFilter: String? = null,
    @ColumnInfo(name = "template_id")
    val templateId: String? = null,
    @ColumnInfo(name = "config_json")
    val configJson: String,
    @ColumnInfo(name = "latest_version_number")
    val latestVersionNumber: Int = 1,
    @ColumnInfo(name = "latest_status")
    val latestStatus: String,
    @ColumnInfo(name = "latest_dataset_fingerprint")
    val latestDatasetFingerprint: String,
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
    tableName = "report_templates",
    indices = [
        Index(value = ["report_category"]),
        Index(value = ["is_default"]),
        Index(value = ["updated_at_ms"])
    ]
)
data class ReportTemplateEntity(
    @PrimaryKey
    @ColumnInfo(name = "template_id")
    val templateId: String,
    @ColumnInfo(name = "name")
    val name: String,
    @ColumnInfo(name = "description")
    val description: String,
    @ColumnInfo(name = "report_category")
    val reportCategory: String,
    @ColumnInfo(name = "default_format")
    val defaultFormat: String,
    @ColumnInfo(name = "config_json")
    val configJson: String,
    @ColumnInfo(name = "is_default")
    val isDefault: Boolean = false,
    @ColumnInfo(name = "is_system_template")
    val isSystemTemplate: Boolean = false,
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
    tableName = "report_executions",
    indices = [
        Index(value = ["report_id"]),
        Index(value = ["report_category"]),
        Index(value = ["execution_status"]),
        Index(value = ["dataset_fingerprint"]),
        Index(value = ["started_at_ms"])
    ]
)
data class ReportExecutionEntity(
    @PrimaryKey
    @ColumnInfo(name = "execution_id")
    val executionId: String,
    @ColumnInfo(name = "report_id")
    val reportId: String,
    @ColumnInfo(name = "version_number")
    val versionNumber: Int,
    @ColumnInfo(name = "report_title")
    val reportTitle: String,
    @ColumnInfo(name = "report_category")
    val reportCategory: String,
    @ColumnInfo(name = "output_format")
    val outputFormat: String,
    @ColumnInfo(name = "schedule_id")
    val scheduleId: String? = null,
    @ColumnInfo(name = "execution_status")
    val executionStatus: String, // RUNNING, COMPLETED, INSUFFICIENT_DATA, FAILED
    @ColumnInfo(name = "dataset_fingerprint")
    val datasetFingerprint: String,
    @ColumnInfo(name = "records_examined")
    val recordsExamined: Int = 0,
    @ColumnInfo(name = "records_included")
    val recordsIncluded: Int = 0,
    @ColumnInfo(name = "records_excluded")
    val recordsExcluded: Int = 0,
    @ColumnInfo(name = "summary")
    val summary: String,
    @ColumnInfo(name = "error_message")
    val errorMessage: String? = null,
    @ColumnInfo(name = "duration_ms")
    val durationMs: Long = 0L,
    @ColumnInfo(name = "triggered_by_uid")
    val triggeredByUid: String,
    @ColumnInfo(name = "triggered_by_role")
    val triggeredByRole: String,
    @ColumnInfo(name = "started_at_ms")
    val startedAtMs: Long,
    @ColumnInfo(name = "completed_at_ms")
    val completedAtMs: Long? = null
)

@Entity(
    tableName = "report_versions",
    indices = [
        Index(value = ["report_id"]),
        Index(value = ["execution_id"]),
        Index(value = ["dataset_fingerprint"]),
        Index(value = ["generated_at_ms"])
    ]
)
data class ReportVersionEntity(
    @PrimaryKey
    @ColumnInfo(name = "version_id")
    val versionId: String,
    @ColumnInfo(name = "report_id")
    val reportId: String,
    @ColumnInfo(name = "execution_id")
    val executionId: String,
    @ColumnInfo(name = "version_number")
    val versionNumber: Int,
    @ColumnInfo(name = "title")
    val title: String,
    @ColumnInfo(name = "report_category")
    val reportCategory: String,
    @ColumnInfo(name = "dataset_fingerprint")
    val datasetFingerprint: String,
    @ColumnInfo(name = "config_json")
    val configJson: String,
    @ColumnInfo(name = "executive_summary")
    val executiveSummary: String,
    @ColumnInfo(name = "methodology")
    val methodology: String,
    @ColumnInfo(name = "exclusions_json")
    val exclusionsJson: String,
    @ColumnInfo(name = "reliability_summary")
    val reliabilitySummary: String,
    @ColumnInfo(name = "limitations")
    val limitations: String,
    @ColumnInfo(name = "document_json")
    val documentJson: String,
    @ColumnInfo(name = "status")
    val status: String,
    @ColumnInfo(name = "generated_by_uid")
    val generatedByUid: String,
    @ColumnInfo(name = "generated_by_role")
    val generatedByRole: String,
    @ColumnInfo(name = "generated_at_ms")
    val generatedAtMs: Long
)

@Entity(
    tableName = "report_export_metadata",
    indices = [
        Index(value = ["report_id"]),
        Index(value = ["version_id"]),
        Index(value = ["format"]),
        Index(value = ["export_status"]),
        Index(value = ["exported_at_ms"])
    ]
)
data class ReportExportMetadataEntity(
    @PrimaryKey
    @ColumnInfo(name = "export_id")
    val exportId: String,
    @ColumnInfo(name = "report_id")
    val reportId: String,
    @ColumnInfo(name = "version_id")
    val versionId: String,
    @ColumnInfo(name = "version_number")
    val versionNumber: Int,
    @ColumnInfo(name = "report_title")
    val reportTitle: String,
    @ColumnInfo(name = "format")
    val format: String, // CSV, JSON, PDF, HTML
    @ColumnInfo(name = "file_name")
    val fileName: String,
    @ColumnInfo(name = "file_path")
    val filePath: String,
    @ColumnInfo(name = "mime_type")
    val mimeType: String,
    @ColumnInfo(name = "file_size_bytes")
    val fileSizeBytes: Long,
    @ColumnInfo(name = "sha256_checksum")
    val sha256Checksum: String,
    @ColumnInfo(name = "dataset_fingerprint")
    val datasetFingerprint: String,
    @ColumnInfo(name = "validation_passed")
    val validationPassed: Boolean,
    @ColumnInfo(name = "secrets_stripped")
    val secretsStripped: Boolean,
    @ColumnInfo(name = "export_status")
    val exportStatus: String, // SUCCEEDED, FAILED
    @ColumnInfo(name = "error_details")
    val errorDetails: String? = null,
    @ColumnInfo(name = "exported_by_uid")
    val exportedByUid: String,
    @ColumnInfo(name = "exported_by_role")
    val exportedByRole: String,
    @ColumnInfo(name = "exported_at_ms")
    val exportedAtMs: Long
)

@Entity(
    tableName = "scheduled_report_configs",
    indices = [
        Index(value = ["report_category"]),
        Index(value = ["is_enabled"]),
        Index(value = ["operational_schedule_id"]),
        Index(value = ["next_execution_at_ms"])
    ]
)
data class ScheduledReportConfigEntity(
    @PrimaryKey
    @ColumnInfo(name = "scheduled_report_id")
    val scheduledReportId: String,
    @ColumnInfo(name = "operational_schedule_id")
    val operationalScheduleId: String? = null,
    @ColumnInfo(name = "name")
    val name: String,
    @ColumnInfo(name = "report_category")
    val reportCategory: String,
    @ColumnInfo(name = "output_format")
    val outputFormat: String,
    @ColumnInfo(name = "template_id")
    val templateId: String? = null,
    @ColumnInfo(name = "platform_filter")
    val platformFilter: String? = null,
    @ColumnInfo(name = "category_filter")
    val categoryFilter: String? = null,
    @ColumnInfo(name = "config_json")
    val configJson: String,
    @ColumnInfo(name = "frequency_label")
    val frequencyLabel: String, // DAILY, WEEKLY, MONTHLY, CUSTOM
    @ColumnInfo(name = "frequency_minutes")
    val frequencyMinutes: Int,
    @ColumnInfo(name = "timezone_id")
    val timezoneId: String = "UTC",
    @ColumnInfo(name = "is_enabled")
    val isEnabled: Boolean = true,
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
    @ColumnInfo(name = "retry_limit")
    val retryLimit: Int = 2,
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
    tableName = "report_evidence_references",
    indices = [
        Index(value = ["report_id"]),
        Index(value = ["version_id"]),
        Index(value = ["reference_type"]),
        Index(value = ["source_entity_id"])
    ]
)
data class ReportEvidenceReferenceEntity(
    @PrimaryKey
    @ColumnInfo(name = "evidence_ref_id")
    val evidenceRefId: String,
    @ColumnInfo(name = "report_id")
    val reportId: String,
    @ColumnInfo(name = "version_id")
    val versionId: String,
    @ColumnInfo(name = "reference_type")
    val referenceType: String, // HISTORICAL_EVENT, PATTERN_EXECUTION, STATISTICAL_EXECUTION, CROSS_PLATFORM_EXECUTION, MONTE_CARLO, PLATFORM_COVERAGE, OPERATIONAL_JOB
    @ColumnInfo(name = "source_entity_id")
    val sourceEntityId: String,
    @ColumnInfo(name = "platform_id")
    val platformId: String? = null,
    @ColumnInfo(name = "category_id")
    val categoryId: String? = null,
    @ColumnInfo(name = "summary_note")
    val summaryNote: String,
    @ColumnInfo(name = "recorded_at_ms")
    val recordedAtMs: Long
)

@Entity(
    tableName = "report_audit_records",
    indices = [
        Index(value = ["report_id"]),
        Index(value = ["action"]),
        Index(value = ["actor_uid"]),
        Index(value = ["created_at_ms"])
    ]
)
data class ReportAuditRecordEntity(
    @PrimaryKey
    @ColumnInfo(name = "report_audit_id")
    val reportAuditId: String,
    @ColumnInfo(name = "report_id")
    val reportId: String? = null,
    @ColumnInfo(name = "version_id")
    val versionId: String? = null,
    @ColumnInfo(name = "action")
    val action: String, // GENERATE, REGENERATE, EXPORT, TEMPLATE_SAVE, TEMPLATE_EDIT, TEMPLATE_DUPLICATE, TEMPLATE_DELETE, SCHEDULE_CREATE, SCHEDULE_TOGGLE, SCHEDULE_RUN, ACCESS_DENIED
    @ColumnInfo(name = "actor_uid")
    val actorUid: String,
    @ColumnInfo(name = "actor_role")
    val actorRole: String,
    @ColumnInfo(name = "outcome")
    val outcome: String, // SUCCEEDED, FAILED, DENIED
    @ColumnInfo(name = "details")
    val details: String,
    @ColumnInfo(name = "created_at_ms")
    val createdAtMs: Long
)
