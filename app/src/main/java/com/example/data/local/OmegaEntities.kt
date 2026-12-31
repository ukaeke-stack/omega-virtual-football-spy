package com.example.data.local

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "platforms",
    indices = [Index(value = ["name"], unique = true)]
)
data class PlatformEntity(
    @PrimaryKey
    @ColumnInfo(name = "platform_id")
    val platformId: String,
    @ColumnInfo(name = "name")
    val name: String,
    @ColumnInfo(name = "connection_status")
    val connectionStatus: String,
    @ColumnInfo(name = "integration_type")
    val integrationType: String,
    @ColumnInfo(name = "endpoint_url")
    val endpointUrl: String = "",
    @ColumnInfo(name = "monitoring_enabled")
    val monitoringEnabled: Boolean = false,
    @ColumnInfo(name = "monitoring_status")
    val monitoringStatus: String = "IDLE",
    @ColumnInfo(name = "data_availability")
    val dataAvailability: String = "PHASE_2_READY_UNVERIFIED",
    @ColumnInfo(name = "data_quality_score")
    val dataQualityScore: Int = 0,
    @ColumnInfo(name = "events_observed_count")
    val eventsObservedCount: Int = 0,
    @ColumnInfo(name = "category_coverage")
    val categoryCoverage: String = "Scheduled Virtual, Instant Virtual, eFootball",
    @ColumnInfo(name = "last_successful_observation_ms")
    val lastSuccessfulObservationMs: Long? = null,
    @ColumnInfo(name = "last_attempted_observation_ms")
    val lastAttemptedObservationMs: Long? = null,
    @ColumnInfo(name = "latest_error")
    val latestError: String? = null,
    @ColumnInfo(name = "error_history")
    val errorHistory: String = "",
    @ColumnInfo(name = "updated_at_ms")
    val updatedAtMs: Long = System.currentTimeMillis(),
    @ColumnInfo(name = "platform_category", defaultValue = "SPORTSBOOK_VIRTUAL_HUB")
    val platformCategory: String = "SPORTSBOOK_VIRTUAL_HUB",
    @ColumnInfo(name = "is_enabled", defaultValue = "1")
    val isEnabled: Boolean = true,
    @ColumnInfo(name = "last_reachability_check_ms")
    val lastReachabilityCheckMs: Long? = null,
    @ColumnInfo(name = "reliability_score", defaultValue = "0")
    val reliabilityScore: Int = 0
)

@Entity(tableName = "virtual_categories")
data class VirtualCategoryEntity(
    @PrimaryKey
    @ColumnInfo(name = "category_id")
    val categoryId: String,
    @ColumnInfo(name = "display_name")
    val displayName: String,
    @ColumnInfo(name = "description")
    val description: String,
    @ColumnInfo(name = "created_at_ms")
    val createdAtMs: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "observation_records",
    foreignKeys = [
        ForeignKey(
            entity = PlatformEntity::class,
            parentColumns = ["platform_id"],
            childColumns = ["platform_id"],
            onDelete = ForeignKey.RESTRICT
        ),
        ForeignKey(
            entity = VirtualCategoryEntity::class,
            parentColumns = ["category_id"],
            childColumns = ["category_id"],
            onDelete = ForeignKey.RESTRICT
        )
    ],
    indices = [
        Index(value = ["platform_id"]),
        Index(value = ["category_id"]),
        Index(value = ["observed_at_ms"]),
        Index(value = ["verification_status"])
    ]
)
data class ObservationRecordEntity(
    @PrimaryKey
    @ColumnInfo(name = "record_id")
    val recordId: String,
    @ColumnInfo(name = "platform_id")
    val platformId: String,
    @ColumnInfo(name = "category_id")
    val categoryId: String,
    @ColumnInfo(name = "source_event_id")
    val sourceEventId: String?,
    @ColumnInfo(name = "competition_name")
    val competitionName: String?,
    @ColumnInfo(name = "home_team")
    val homeTeam: String,
    @ColumnInfo(name = "away_team")
    val awayTeam: String,
    @ColumnInfo(name = "home_score")
    val homeScore: Int?,
    @ColumnInfo(name = "away_score")
    val awayScore: Int?,
    @ColumnInfo(name = "event_status")
    val eventStatus: String,
    @ColumnInfo(name = "verification_status")
    val verificationStatus: String,
    @ColumnInfo(name = "collection_method")
    val collectionMethod: String,
    @ColumnInfo(name = "source_reference")
    val sourceReference: String,
    @ColumnInfo(name = "raw_payload")
    val rawPayload: String,
    @ColumnInfo(name = "normalized_payload")
    val normalizedPayload: String,
    @ColumnInfo(name = "observed_at_ms")
    val observedAtMs: Long,
    @ColumnInfo(name = "version")
    val version: Int = 1,
    @ColumnInfo(name = "supersedes_record_id")
    val supersedesRecordId: String? = null
)

@Entity(
    tableName = "command_logs",
    indices = [Index(value = ["user_id"]), Index(value = ["executed_at_ms"])]
)
data class CommandLogEntity(
    @PrimaryKey
    @ColumnInfo(name = "command_id")
    val commandId: String,
    @ColumnInfo(name = "user_id")
    val userId: String,
    @ColumnInfo(name = "raw_command")
    val rawCommand: String,
    @ColumnInfo(name = "interpreted_intent")
    val interpretedIntent: String,
    @ColumnInfo(name = "target_platform")
    val targetPlatform: String,
    @ColumnInfo(name = "target_category")
    val targetCategory: String,
    @ColumnInfo(name = "target_timeframe")
    val targetTimeframe: String,
    @ColumnInfo(name = "execution_status")
    val executionStatus: String,
    @ColumnInfo(name = "result_summary")
    val resultSummary: String,
    @ColumnInfo(name = "limitations")
    val limitations: String,
    @ColumnInfo(name = "evidence_refs")
    val evidenceRefs: String,
    @ColumnInfo(name = "executed_at_ms")
    val executedAtMs: Long
)

@Entity(
    tableName = "system_activities",
    indices = [Index(value = ["created_at_ms"]), Index(value = ["platform_id"])]
)
data class SystemActivityEntity(
    @PrimaryKey
    @ColumnInfo(name = "activity_id")
    val activityId: String,
    @ColumnInfo(name = "activity_type")
    val activityType: String,
    @ColumnInfo(name = "platform_id")
    val platformId: String? = null,
    @ColumnInfo(name = "category_id")
    val categoryId: String? = null,
    @ColumnInfo(name = "summary")
    val summary: String,
    @ColumnInfo(name = "severity")
    val severity: String,
    @ColumnInfo(name = "created_at_ms")
    val createdAtMs: Long
)

@Entity(
    tableName = "system_notifications",
    indices = [Index(value = ["created_at_ms"]), Index(value = ["is_read"]), Index(value = ["is_cleared"])]
)
data class SystemNotificationEntity(
    @PrimaryKey
    @ColumnInfo(name = "notification_id")
    val notificationId: String,
    @ColumnInfo(name = "title")
    val title: String,
    @ColumnInfo(name = "message")
    val message: String,
    @ColumnInfo(name = "severity")
    val severity: String,
    @ColumnInfo(name = "category")
    val category: String,
    @ColumnInfo(name = "is_read")
    val isRead: Boolean = false,
    @ColumnInfo(name = "is_cleared")
    val isCleared: Boolean = false,
    @ColumnInfo(name = "audit_preserved")
    val auditPreserved: Boolean = true,
    @ColumnInfo(name = "created_at_ms")
    val createdAtMs: Long
)

@Entity(tableName = "app_settings")
data class AppSettingEntity(
    @PrimaryKey
    @ColumnInfo(name = "setting_key")
    val settingKey: String,
    @ColumnInfo(name = "setting_value")
    val settingValue: String,
    @ColumnInfo(name = "section")
    val section: String,
    @ColumnInfo(name = "updated_at_ms")
    val updatedAtMs: Long
)

@Entity(
    tableName = "audit_trail",
    indices = [Index(value = ["created_at_ms"]), Index(value = ["actor_uid"])]
)
data class AuditTrailEntity(
    @PrimaryKey
    @ColumnInfo(name = "audit_id")
    val auditId: String,
    @ColumnInfo(name = "actor_uid")
    val actorUid: String,
    @ColumnInfo(name = "actor_role")
    val actorRole: String,
    @ColumnInfo(name = "action")
    val action: String,
    @ColumnInfo(name = "target_type")
    val targetType: String,
    @ColumnInfo(name = "target_id")
    val targetId: String,
    @ColumnInfo(name = "outcome")
    val outcome: String,
    @ColumnInfo(name = "details")
    val details: String,
    @ColumnInfo(name = "created_at_ms")
    val createdAtMs: Long
)

@Entity(tableName = "schema_migrations")
data class SchemaMigrationEntity(
    @PrimaryKey
    @ColumnInfo(name = "migration_version")
    val migrationVersion: Int,
    @ColumnInfo(name = "description")
    val description: String,
    @ColumnInfo(name = "applied_at_ms")
    val appliedAtMs: Long,
    @ColumnInfo(name = "checksum")
    val checksum: String
)

// ==================== PHASE 2 ENTITIES (Schema v3) ====================

@Entity(
    tableName = "source_configs",
    foreignKeys = [
        ForeignKey(
            entity = PlatformEntity::class,
            parentColumns = ["platform_id"],
            childColumns = ["platform_id"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index(value = ["integration_method"])]
)
data class SourceConfigEntity(
    @PrimaryKey
    @ColumnInfo(name = "platform_id")
    val platformId: String,
    @ColumnInfo(name = "platform_category")
    val platformCategory: String = "SPORTSBOOK_VIRTUAL_HUB",
    @ColumnInfo(name = "integration_method")
    val integrationMethod: String = "MANUAL_IMPORT",
    @ColumnInfo(name = "website_url")
    val websiteUrl: String = "",
    @ColumnInfo(name = "api_endpoint_url")
    val apiEndpointUrl: String = "",
    @ColumnInfo(name = "auth_scheme")
    val authScheme: String = "NONE",
    @ColumnInfo(name = "auth_header_name")
    val authHeaderName: String = "",
    @ColumnInfo(name = "credential_alias")
    val credentialAlias: String = "",
    @ColumnInfo(name = "has_credentials")
    val hasCredentials: Boolean = false,
    @ColumnInfo(name = "rate_limit_rpm")
    val rateLimitRpm: Int = 12,
    @ColumnInfo(name = "connect_timeout_sec")
    val connectTimeoutSec: Int = 8,
    @ColumnInfo(name = "retry_limit")
    val retryLimit: Int = 3,
    @ColumnInfo(name = "check_interval_minutes")
    val checkIntervalMinutes: Int = 30,
    @ColumnInfo(name = "experimental_endpoint")
    val experimentalEndpoint: Boolean = false,
    @ColumnInfo(name = "allow_web_observation")
    val allowWebObservation: Boolean = false,
    @ColumnInfo(name = "updated_at_ms")
    val updatedAtMs: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "connection_test_history",
    foreignKeys = [
        ForeignKey(
            entity = PlatformEntity::class,
            parentColumns = ["platform_id"],
            childColumns = ["platform_id"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [
        Index(value = ["platform_id"]),
        Index(value = ["tested_at_ms"]),
        Index(value = ["resulting_status"])
    ]
)
data class ConnectionTestHistoryEntity(
    @PrimaryKey
    @ColumnInfo(name = "test_id")
    val testId: String,
    @ColumnInfo(name = "platform_id")
    val platformId: String,
    @ColumnInfo(name = "tested_method")
    val testedMethod: String,
    @ColumnInfo(name = "resulting_status")
    val resultingStatus: String,
    @ColumnInfo(name = "website_reachable")
    val websiteReachable: Boolean,
    @ColumnInfo(name = "endpoint_reachable")
    val endpointReachable: Boolean,
    @ColumnInfo(name = "auth_succeeded")
    val authSucceeded: Boolean,
    @ColumnInfo(name = "relevant_data_retrieved")
    val relevantDataRetrieved: Boolean,
    @ColumnInfo(name = "validation_passed")
    val validationPassed: Boolean,
    @ColumnInfo(name = "http_code")
    val httpCode: Int?,
    @ColumnInfo(name = "latency_ms")
    val latencyMs: Long?,
    @ColumnInfo(name = "content_hash")
    val contentHash: String?,
    @ColumnInfo(name = "extracted_sample_count")
    val extractedSampleCount: Int = 0,
    @ColumnInfo(name = "summary_message")
    val summaryMessage: String,
    @ColumnInfo(name = "failure_reason")
    val failureReason: String?,
    @ColumnInfo(name = "tested_at_ms")
    val testedAtMs: Long
)

@Entity(
    tableName = "observation_sessions",
    foreignKeys = [
        ForeignKey(
            entity = PlatformEntity::class,
            parentColumns = ["platform_id"],
            childColumns = ["platform_id"],
            onDelete = ForeignKey.RESTRICT
        ),
        ForeignKey(
            entity = VirtualCategoryEntity::class,
            parentColumns = ["category_id"],
            childColumns = ["category_id"],
            onDelete = ForeignKey.RESTRICT
        )
    ],
    indices = [
        Index(value = ["platform_id"]),
        Index(value = ["category_id"]),
        Index(value = ["session_status"]),
        Index(value = ["started_at_ms"])
    ]
)
data class ObservationSessionEntity(
    @PrimaryKey
    @ColumnInfo(name = "session_id")
    val sessionId: String,
    @ColumnInfo(name = "platform_id")
    val platformId: String,
    @ColumnInfo(name = "category_id")
    val categoryId: String,
    @ColumnInfo(name = "observation_method")
    val observationMethod: String,
    @ColumnInfo(name = "started_at_ms")
    val startedAtMs: Long,
    @ColumnInfo(name = "paused_at_ms")
    val pausedAtMs: Long? = null,
    @ColumnInfo(name = "accumulated_active_ms")
    val accumulatedActiveMs: Long = 0L,
    @ColumnInfo(name = "ended_at_ms")
    val endedAtMs: Long? = null,
    @ColumnInfo(name = "session_status")
    val sessionStatus: String,
    @ColumnInfo(name = "last_activity")
    val lastActivity: String,
    @ColumnInfo(name = "last_successful_check_ms")
    val lastSuccessfulCheckMs: Long? = null,
    @ColumnInfo(name = "error_info")
    val errorInfo: String? = null,
    @ColumnInfo(name = "execution_history")
    val executionHistory: String = "",
    @ColumnInfo(name = "checks_executed")
    val checksExecuted: Int = 0,
    @ColumnInfo(name = "verified_retrievals")
    val verifiedRetrievals: Int = 0
)

@Entity(
    tableName = "acquisition_task_history",
    foreignKeys = [
        ForeignKey(
            entity = PlatformEntity::class,
            parentColumns = ["platform_id"],
            childColumns = ["platform_id"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [
        Index(value = ["platform_id"]),
        Index(value = ["work_request_id"]),
        Index(value = ["unique_work_name"]),
        Index(value = ["task_status"]),
        Index(value = ["scheduled_at_ms"])
    ]
)
data class AcquisitionTaskHistoryEntity(
    @PrimaryKey
    @ColumnInfo(name = "task_id")
    val taskId: String,
    @ColumnInfo(name = "work_request_id")
    val workRequestId: String,
    @ColumnInfo(name = "unique_work_name")
    val uniqueWorkName: String,
    @ColumnInfo(name = "platform_id")
    val platformId: String,
    @ColumnInfo(name = "session_id")
    val sessionId: String? = null,
    @ColumnInfo(name = "trigger_type")
    val triggerType: String,
    @ColumnInfo(name = "task_status")
    val taskStatus: String,
    @ColumnInfo(name = "attempt_count")
    val attemptCount: Int = 1,
    @ColumnInfo(name = "network_type")
    val networkType: String = "CONNECTED",
    @ColumnInfo(name = "execution_summary")
    val executionSummary: String,
    @ColumnInfo(name = "error_message")
    val errorMessage: String? = null,
    @ColumnInfo(name = "scheduled_at_ms")
    val scheduledAtMs: Long,
    @ColumnInfo(name = "completed_at_ms")
    val completedAtMs: Long? = null
)

@Entity(
    tableName = "source_diagnostics",
    foreignKeys = [
        ForeignKey(
            entity = PlatformEntity::class,
            parentColumns = ["platform_id"],
            childColumns = ["platform_id"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [
        Index(value = ["platform_id"]),
        Index(value = ["created_at_ms"]),
        Index(value = ["diagnostic_type"])
    ]
)
data class SourceDiagnosticEntity(
    @PrimaryKey
    @ColumnInfo(name = "diagnostic_id")
    val diagnosticId: String,
    @ColumnInfo(name = "platform_id")
    val platformId: String,
    @ColumnInfo(name = "diagnostic_type")
    val diagnosticType: String,
    @ColumnInfo(name = "severity")
    val severity: String,
    @ColumnInfo(name = "http_code")
    val httpCode: Int? = null,
    @ColumnInfo(name = "latency_ms")
    val latencyMs: Long? = null,
    @ColumnInfo(name = "payload_fingerprint")
    val payloadFingerprint: String? = null,
    @ColumnInfo(name = "message")
    val message: String,
    @ColumnInfo(name = "created_at_ms")
    val createdAtMs: Long
)

@Entity(
    tableName = "import_jobs",
    foreignKeys = [
        ForeignKey(
            entity = PlatformEntity::class,
            parentColumns = ["platform_id"],
            childColumns = ["platform_id"],
            onDelete = ForeignKey.RESTRICT
        ),
        ForeignKey(
            entity = VirtualCategoryEntity::class,
            parentColumns = ["category_id"],
            childColumns = ["category_id"],
            onDelete = ForeignKey.RESTRICT
        )
    ],
    indices = [
        Index(value = ["platform_id"]),
        Index(value = ["category_id"]),
        Index(value = ["content_sha256"]),
        Index(value = ["created_at_ms"])
    ]
)
data class ImportJobEntity(
    @PrimaryKey
    @ColumnInfo(name = "import_id")
    val importId: String,
    @ColumnInfo(name = "platform_id")
    val platformId: String,
    @ColumnInfo(name = "category_id")
    val categoryId: String,
    @ColumnInfo(name = "format")
    val format: String,
    @ColumnInfo(name = "source_label")
    val sourceLabel: String,
    @ColumnInfo(name = "job_status")
    val jobStatus: String,
    @ColumnInfo(name = "total_rows")
    val totalRows: Int,
    @ColumnInfo(name = "valid_rows")
    val validRows: Int,
    @ColumnInfo(name = "duplicate_rows")
    val duplicateRows: Int,
    @ColumnInfo(name = "invalid_rows")
    val invalidRows: Int,
    @ColumnInfo(name = "content_sha256")
    val contentSha256: String,
    @ColumnInfo(name = "error_report")
    val errorReport: String,
    @ColumnInfo(name = "preview_json")
    val previewJson: String,
    @ColumnInfo(name = "imported_by_uid")
    val importedByUid: String,
    @ColumnInfo(name = "created_at_ms")
    val createdAtMs: Long,
    @ColumnInfo(name = "completed_at_ms")
    val completedAtMs: Long? = null
)

// ==================== PHASE 3 ENTITIES (Schema v4) ====================

@Entity(
    tableName = "normalized_events",
    foreignKeys = [
        ForeignKey(
            entity = PlatformEntity::class,
            parentColumns = ["platform_id"],
            childColumns = ["platform_id"],
            onDelete = ForeignKey.RESTRICT
        ),
        ForeignKey(
            entity = VirtualCategoryEntity::class,
            parentColumns = ["category_id"],
            childColumns = ["category_id"],
            onDelete = ForeignKey.RESTRICT
        )
    ],
    indices = [
        Index(value = ["platform_id"]),
        Index(value = ["category_id"]),
        Index(value = ["source_event_id"]),
        Index(value = ["normalized_event_checksum"]),
        Index(value = ["event_identity_key"]),
        Index(value = ["verification_status"]),
        Index(value = ["observed_at_ms"])
    ]
)
data class NormalizedEventEntity(
    @PrimaryKey
    @ColumnInfo(name = "normalized_event_id")
    val normalizedEventId: String,
    @ColumnInfo(name = "platform_id")
    val platformId: String,
    @ColumnInfo(name = "category_id")
    val categoryId: String,
    @ColumnInfo(name = "source_event_id")
    val sourceEventId: String?,
    @ColumnInfo(name = "event_name")
    val eventName: String,
    @ColumnInfo(name = "home_team_raw")
    val homeTeamRaw: String,
    @ColumnInfo(name = "away_team_raw")
    val awayTeamRaw: String,
    @ColumnInfo(name = "home_team_normalized")
    val homeTeamNormalized: String,
    @ColumnInfo(name = "away_team_normalized")
    val awayTeamNormalized: String,
    @ColumnInfo(name = "competition_raw")
    val competitionRaw: String?,
    @ColumnInfo(name = "competition_normalized")
    val competitionNormalized: String?,
    @ColumnInfo(name = "scheduled_kickoff_ms")
    val scheduledKickoffMs: Long?,
    @ColumnInfo(name = "observed_at_ms")
    val observedAtMs: Long,
    @ColumnInfo(name = "home_score")
    val homeScore: Int?,
    @ColumnInfo(name = "away_score")
    val awayScore: Int?,
    @ColumnInfo(name = "event_status_raw")
    val eventStatusRaw: String?,
    @ColumnInfo(name = "event_status_normalized")
    val eventStatusNormalized: String,
    @ColumnInfo(name = "acquisition_method")
    val acquisitionMethod: String,
    @ColumnInfo(name = "source_reference")
    val sourceReference: String,
    @ColumnInfo(name = "raw_payload")
    val rawPayload: String,
    @ColumnInfo(name = "normalized_payload")
    val normalizedPayload: String,
    @ColumnInfo(name = "raw_payload_sha256")
    val rawPayloadSha256: String,
    @ColumnInfo(name = "normalized_event_checksum")
    val normalizedEventChecksum: String,
    @ColumnInfo(name = "event_identity_key")
    val eventIdentityKey: String,
    @ColumnInfo(name = "verification_status")
    val verificationStatus: String,
    @ColumnInfo(name = "duplicate_status")
    val duplicateStatus: String,
    @ColumnInfo(name = "observation_count")
    val observationCount: Int = 1,
    @ColumnInfo(name = "latest_observation_at_ms")
    val latestObservationAtMs: Long,
    @ColumnInfo(name = "created_at_ms")
    val createdAtMs: Long,
    @ColumnInfo(name = "updated_at_ms")
    val updatedAtMs: Long
)

@Entity(
    tableName = "source_event_mappings",
    foreignKeys = [
        ForeignKey(
            entity = NormalizedEventEntity::class,
            parentColumns = ["normalized_event_id"],
            childColumns = ["normalized_event_id"],
            onDelete = ForeignKey.CASCADE
        ),
        ForeignKey(
            entity = PlatformEntity::class,
            parentColumns = ["platform_id"],
            childColumns = ["platform_id"],
            onDelete = ForeignKey.RESTRICT
        ),
        ForeignKey(
            entity = VirtualCategoryEntity::class,
            parentColumns = ["category_id"],
            childColumns = ["category_id"],
            onDelete = ForeignKey.RESTRICT
        )
    ],
    indices = [
        Index(value = ["normalized_event_id"]),
        Index(value = ["platform_id"]),
        Index(value = ["category_id"]),
        Index(value = ["source_event_id"])
    ]
)
data class SourceEventMappingEntity(
    @PrimaryKey
    @ColumnInfo(name = "mapping_id")
    val mappingId: String,
    @ColumnInfo(name = "normalized_event_id")
    val normalizedEventId: String,
    @ColumnInfo(name = "platform_id")
    val platformId: String,
    @ColumnInfo(name = "category_id")
    val categoryId: String,
    @ColumnInfo(name = "source_event_id")
    val sourceEventId: String?,
    @ColumnInfo(name = "acquisition_method")
    val acquisitionMethod: String,
    @ColumnInfo(name = "source_reference")
    val sourceReference: String,
    @ColumnInfo(name = "first_seen_at_ms")
    val firstSeenAtMs: Long,
    @ColumnInfo(name = "last_seen_at_ms")
    val lastSeenAtMs: Long,
    @ColumnInfo(name = "raw_payload_sha256")
    val rawPayloadSha256: String
)

@Entity(
    tableName = "event_verification_records",
    foreignKeys = [
        ForeignKey(
            entity = NormalizedEventEntity::class,
            parentColumns = ["normalized_event_id"],
            childColumns = ["normalized_event_id"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [
        Index(value = ["normalized_event_id"]),
        Index(value = ["resulting_status"]),
        Index(value = ["verified_at_ms"])
    ]
)
data class EventVerificationRecordEntity(
    @PrimaryKey
    @ColumnInfo(name = "verification_id")
    val verificationId: String,
    @ColumnInfo(name = "normalized_event_id")
    val normalizedEventId: String,
    @ColumnInfo(name = "previous_status")
    val previousStatus: String?,
    @ColumnInfo(name = "resulting_status")
    val resultingStatus: String,
    @ColumnInfo(name = "reasons_json")
    val reasonsJson: String,
    @ColumnInfo(name = "reviewed_by_uid")
    val reviewedByUid: String? = null,
    @ColumnInfo(name = "reviewer_role")
    val reviewerRole: String? = null,
    @ColumnInfo(name = "is_manual_override")
    val isManualOverride: Boolean = false,
    @ColumnInfo(name = "notes")
    val notes: String? = null,
    @ColumnInfo(name = "verified_at_ms")
    val verifiedAtMs: Long
)

@Entity(
    tableName = "event_identity_matches",
    foreignKeys = [
        ForeignKey(
            entity = NormalizedEventEntity::class,
            parentColumns = ["normalized_event_id"],
            childColumns = ["primary_event_id"],
            onDelete = ForeignKey.CASCADE
        ),
        ForeignKey(
            entity = NormalizedEventEntity::class,
            parentColumns = ["normalized_event_id"],
            childColumns = ["candidate_event_id"],
            onDelete = ForeignKey.CASCADE
        ),
        ForeignKey(
            entity = VirtualCategoryEntity::class,
            parentColumns = ["category_id"],
            childColumns = ["category_id"],
            onDelete = ForeignKey.RESTRICT
        )
    ],
    indices = [
        Index(value = ["primary_event_id"]),
        Index(value = ["candidate_event_id"]),
        Index(value = ["category_id"]),
        Index(value = ["match_status"])
    ]
)
data class EventIdentityMatchEntity(
    @PrimaryKey
    @ColumnInfo(name = "match_id")
    val matchId: String,
    @ColumnInfo(name = "primary_event_id")
    val primaryEventId: String,
    @ColumnInfo(name = "candidate_event_id")
    val candidateEventId: String,
    @ColumnInfo(name = "category_id")
    val categoryId: String,
    @ColumnInfo(name = "confidence_score")
    val confidenceScore: Double,
    @ColumnInfo(name = "match_status")
    val matchStatus: String,
    @ColumnInfo(name = "evidence_json")
    val evidenceJson: String,
    @ColumnInfo(name = "reviewed_by_uid")
    val reviewedByUid: String? = null,
    @ColumnInfo(name = "review_notes")
    val reviewNotes: String? = null,
    @ColumnInfo(name = "created_at_ms")
    val createdAtMs: Long,
    @ColumnInfo(name = "reviewed_at_ms")
    val reviewedAtMs: Long? = null
)

@Entity(
    tableName = "duplicate_detection_records",
    foreignKeys = [
        ForeignKey(
            entity = NormalizedEventEntity::class,
            parentColumns = ["normalized_event_id"],
            childColumns = ["existing_event_id"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [
        Index(value = ["existing_event_id"]),
        Index(value = ["incoming_platform_id"]),
        Index(value = ["incoming_category_id"]),
        Index(value = ["duplicate_type"]),
        Index(value = ["detected_at_ms"])
    ]
)
data class DuplicateDetectionRecordEntity(
    @PrimaryKey
    @ColumnInfo(name = "duplicate_id")
    val duplicateId: String,
    @ColumnInfo(name = "existing_event_id")
    val existingEventId: String,
    @ColumnInfo(name = "incoming_platform_id")
    val incomingPlatformId: String,
    @ColumnInfo(name = "incoming_category_id")
    val incomingCategoryId: String,
    @ColumnInfo(name = "incoming_source_event_id")
    val incomingSourceEventId: String?,
    @ColumnInfo(name = "duplicate_type")
    val duplicateType: String,
    @ColumnInfo(name = "incoming_checksum")
    val incomingChecksum: String,
    @ColumnInfo(name = "existing_checksum")
    val existingChecksum: String,
    @ColumnInfo(name = "resolution_note")
    val resolutionNote: String,
    @ColumnInfo(name = "raw_payload")
    val rawPayload: String,
    @ColumnInfo(name = "detected_at_ms")
    val detectedAtMs: Long
)

@Entity(
    tableName = "event_processing_history",
    foreignKeys = [
        ForeignKey(
            entity = PlatformEntity::class,
            parentColumns = ["platform_id"],
            childColumns = ["platform_id"],
            onDelete = ForeignKey.RESTRICT
        )
    ],
    indices = [
        Index(value = ["platform_id"]),
        Index(value = ["started_at_ms"]),
        Index(value = ["outcome"])
    ]
)
data class EventProcessingHistoryEntity(
    @PrimaryKey
    @ColumnInfo(name = "processing_id")
    val processingId: String,
    @ColumnInfo(name = "platform_id")
    val platformId: String,
    @ColumnInfo(name = "category_id")
    val categoryId: String?,
    @ColumnInfo(name = "acquisition_method")
    val acquisitionMethod: String,
    @ColumnInfo(name = "source_reference")
    val sourceReference: String,
    @ColumnInfo(name = "started_at_ms")
    val startedAtMs: Long,
    @ColumnInfo(name = "completed_at_ms")
    val completedAtMs: Long,
    @ColumnInfo(name = "outcome")
    val outcome: String,
    @ColumnInfo(name = "records_received")
    val recordsReceived: Int,
    @ColumnInfo(name = "records_normalized")
    val recordsNormalized: Int,
    @ColumnInfo(name = "records_verified")
    val recordsVerified: Int,
    @ColumnInfo(name = "records_partially_verified")
    val recordsPartiallyVerified: Int,
    @ColumnInfo(name = "records_rejected")
    val recordsRejected: Int,
    @ColumnInfo(name = "records_duplicated")
    val recordsDuplicated: Int,
    @ColumnInfo(name = "records_requiring_review")
    val recordsRequiringReview: Int,
    @ColumnInfo(name = "error_summary")
    val errorSummary: String? = null
)
