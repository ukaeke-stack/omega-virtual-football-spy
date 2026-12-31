package com.example.data.local

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "historical_event_records",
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
        Index(value = ["home_team_normalized"]),
        Index(value = ["away_team_normalized"]),
        Index(value = ["verification_status"]),
        Index(value = ["scheduled_kickoff_ms"]),
        Index(value = ["archived_at_ms"])
    ]
)
data class HistoricalEventRecordEntity(
    @PrimaryKey
    @ColumnInfo(name = "historical_event_id")
    val historicalEventId: String,
    @ColumnInfo(name = "normalized_event_id")
    val normalizedEventId: String,
    @ColumnInfo(name = "platform_id")
    val platformId: String,
    @ColumnInfo(name = "category_id")
    val categoryId: String,
    @ColumnInfo(name = "source_event_id")
    val sourceEventId: String?,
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
    @ColumnInfo(name = "first_observed_at_ms")
    val firstObservedAtMs: Long,
    @ColumnInfo(name = "latest_observed_at_ms")
    val latestObservedAtMs: Long,
    @ColumnInfo(name = "home_score")
    val homeScore: Int?,
    @ColumnInfo(name = "away_score")
    val awayScore: Int?,
    @ColumnInfo(name = "event_status_raw")
    val eventStatusRaw: String?,
    @ColumnInfo(name = "event_status_normalized")
    val eventStatusNormalized: String,
    @ColumnInfo(name = "verification_status")
    val verificationStatus: String,
    @ColumnInfo(name = "acquisition_method")
    val acquisitionMethod: String,
    @ColumnInfo(name = "source_reference")
    val sourceReference: String,
    @ColumnInfo(name = "raw_payload")
    val rawPayload: String,
    @ColumnInfo(name = "raw_payload_sha256")
    val rawPayloadSha256: String,
    @ColumnInfo(name = "observation_count")
    val observationCount: Int,
    @ColumnInfo(name = "archived_at_ms")
    val archivedAtMs: Long
)

@Entity(
    tableName = "historical_observations",
    foreignKeys = [
        ForeignKey(
            entity = HistoricalEventRecordEntity::class,
            parentColumns = ["historical_event_id"],
            childColumns = ["historical_event_id"],
            onDelete = ForeignKey.RESTRICT
        ),
        ForeignKey(
            entity = PlatformEntity::class,
            parentColumns = ["platform_id"],
            childColumns = ["platform_id"],
            onDelete = ForeignKey.RESTRICT
        )
    ],
    indices = [
        Index(value = ["historical_event_id"]),
        Index(value = ["platform_id"]),
        Index(value = ["observed_at_ms"]),
        Index(value = ["session_id"])
    ]
)
data class HistoricalObservationEntity(
    @PrimaryKey
    @ColumnInfo(name = "observation_id")
    val observationId: String,
    @ColumnInfo(name = "historical_event_id")
    val historicalEventId: String,
    @ColumnInfo(name = "platform_id")
    val platformId: String,
    @ColumnInfo(name = "session_id")
    val sessionId: String?,
    @ColumnInfo(name = "observation_sequence")
    val observationSequence: Int,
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
    @ColumnInfo(name = "verification_status")
    val verificationStatus: String,
    @ColumnInfo(name = "source_reference")
    val sourceReference: String,
    @ColumnInfo(name = "raw_payload")
    val rawPayload: String,
    @ColumnInfo(name = "payload_sha256")
    val payloadSha256: String,
    @ColumnInfo(name = "recorded_at_ms")
    val recordedAtMs: Long
)

@Entity(
    tableName = "historical_corrections",
    foreignKeys = [
        ForeignKey(
            entity = HistoricalEventRecordEntity::class,
            parentColumns = ["historical_event_id"],
            childColumns = ["historical_event_id"],
            onDelete = ForeignKey.RESTRICT
        )
    ],
    indices = [
        Index(value = ["historical_event_id"]),
        Index(value = ["responsible_uid"]),
        Index(value = ["corrected_at_ms"])
    ]
)
data class HistoricalCorrectionRecordEntity(
    @PrimaryKey
    @ColumnInfo(name = "correction_id")
    val correctionId: String,
    @ColumnInfo(name = "historical_event_id")
    val historicalEventId: String,
    @ColumnInfo(name = "field_name")
    val fieldName: String,
    @ColumnInfo(name = "original_value")
    val originalValue: String,
    @ColumnInfo(name = "corrected_value")
    val correctedValue: String,
    @ColumnInfo(name = "correction_reason")
    val correctionReason: String,
    @ColumnInfo(name = "responsible_uid")
    val responsibleUid: String,
    @ColumnInfo(name = "responsible_role")
    val responsibleRole: String,
    @ColumnInfo(name = "corrected_at_ms")
    val correctedAtMs: Long
)

@Entity(
    tableName = "historical_source_references",
    foreignKeys = [
        ForeignKey(
            entity = HistoricalEventRecordEntity::class,
            parentColumns = ["historical_event_id"],
            childColumns = ["historical_event_id"],
            onDelete = ForeignKey.RESTRICT
        ),
        ForeignKey(
            entity = PlatformEntity::class,
            parentColumns = ["platform_id"],
            childColumns = ["platform_id"],
            onDelete = ForeignKey.RESTRICT
        )
    ],
    indices = [
        Index(value = ["historical_event_id"]),
        Index(value = ["platform_id"]),
        Index(value = ["source_event_id"])
    ]
)
data class HistoricalSourceReferenceEntity(
    @PrimaryKey
    @ColumnInfo(name = "source_ref_id")
    val sourceRefId: String,
    @ColumnInfo(name = "historical_event_id")
    val historicalEventId: String,
    @ColumnInfo(name = "platform_id")
    val platformId: String,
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
    @ColumnInfo(name = "payload_sha256")
    val payloadSha256: String
)

@Entity(
    tableName = "historical_integrity_reports",
    indices = [
        Index(value = ["generated_at_ms"]),
        Index(value = ["status"])
    ]
)
data class HistoricalIntegrityReportEntity(
    @PrimaryKey
    @ColumnInfo(name = "report_id")
    val reportId: String,
    @ColumnInfo(name = "status")
    val status: String, // PASSED, WARNING, FAILED
    @ColumnInfo(name = "total_records_checked")
    val totalRecordsChecked: Int,
    @ColumnInfo(name = "missing_observations_count")
    val missingObservationsCount: Int,
    @ColumnInfo(name = "chronological_anomaly_count")
    val chronologicalAnomalyCount: Int,
    @ColumnInfo(name = "conflicting_source_count")
    val conflictingSourceCount: Int,
    @ColumnInfo(name = "summary_notes")
    val summaryNotes: String,
    @ColumnInfo(name = "generated_at_ms")
    val generatedAtMs: Long
)

@Entity(
    tableName = "historical_export_jobs",
    indices = [
        Index(value = ["created_at_ms"]),
        Index(value = ["job_status"])
    ]
)
data class HistoricalExportJobEntity(
    @PrimaryKey
    @ColumnInfo(name = "job_id")
    val jobId: String,
    @ColumnInfo(name = "export_format")
    val exportFormat: String, // CSV, JSON
    @ColumnInfo(name = "filter_platform")
    val filterPlatform: String?,
    @ColumnInfo(name = "filter_category")
    val filterCategory: String?,
    @ColumnInfo(name = "start_date_ms")
    val startDateMs: Long?,
    @ColumnInfo(name = "end_date_ms")
    val endDateMs: Long?,
    @ColumnInfo(name = "job_status")
    val jobStatus: String, // COMPLETED, FAILED
    @ColumnInfo(name = "records_exported")
    val recordsExported: Int,
    @ColumnInfo(name = "file_path_or_summary")
    val filePathOrSummary: String,
    @ColumnInfo(name = "created_at_ms")
    val createdAtMs: Long
)
