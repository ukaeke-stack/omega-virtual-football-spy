package com.example.data.local

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

// ==================== PHASE 8 ENTITIES (Schema v9) ====================

@Entity(
    tableName = "cross_platform_event_identities",
    foreignKeys = [
        ForeignKey(
            entity = VirtualCategoryEntity::class,
            parentColumns = ["category_id"],
            childColumns = ["category_id"],
            onDelete = ForeignKey.RESTRICT
        )
    ],
    indices = [
        Index(value = ["category_id"]),
        Index(value = ["identity_status"]),
        Index(value = ["created_at_ms"])
    ]
)
data class CrossPlatformEventIdentityEntity(
    @PrimaryKey
    @ColumnInfo(name = "identity_id")
    val identityId: String,
    @ColumnInfo(name = "category_id")
    val categoryId: String,
    @ColumnInfo(name = "canonical_label")
    val canonicalLabel: String,
    @ColumnInfo(name = "home_team_normalized")
    val homeTeamNormalized: String,
    @ColumnInfo(name = "away_team_normalized")
    val awayTeamNormalized: String,
    @ColumnInfo(name = "reference_event_time_ms")
    val referenceEventTimeMs: Long?,
    @ColumnInfo(name = "identity_status")
    val identityStatus: String, // ACTIVE_APPROVED, REVOKED_CORRECTED, SUPERSEDED
    @ColumnInfo(name = "platforms_csv")
    val platformsCsv: String,
    @ColumnInfo(name = "linked_event_count")
    val linkedEventCount: Int,
    @ColumnInfo(name = "approved_by_uid")
    val approvedByUid: String,
    @ColumnInfo(name = "approved_by_role")
    val approvedByRole: String,
    @ColumnInfo(name = "approval_reason")
    val approvalReason: String,
    @ColumnInfo(name = "created_at_ms")
    val createdAtMs: Long,
    @ColumnInfo(name = "updated_at_ms")
    val updatedAtMs: Long
)

@Entity(
    tableName = "cross_platform_match_candidates",
    foreignKeys = [
        ForeignKey(
            entity = PlatformEntity::class,
            parentColumns = ["platform_id"],
            childColumns = ["platform_a_id"],
            onDelete = ForeignKey.RESTRICT
        ),
        ForeignKey(
            entity = PlatformEntity::class,
            parentColumns = ["platform_id"],
            childColumns = ["platform_b_id"],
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
        Index(value = ["event_a_id"]),
        Index(value = ["event_b_id"]),
        Index(value = ["platform_a_id"]),
        Index(value = ["platform_b_id"]),
        Index(value = ["category_id"]),
        Index(value = ["match_classification"]),
        Index(value = ["review_status"]),
        Index(value = ["identity_id"]),
        Index(value = ["pair_key"], unique = true),
        Index(value = ["updated_at_ms"])
    ]
)
data class CrossPlatformMatchCandidateEntity(
    @PrimaryKey
    @ColumnInfo(name = "candidate_id")
    val candidateId: String,
    @ColumnInfo(name = "pair_key")
    val pairKey: String, // sorted(eventA, eventB) joined with '|'
    @ColumnInfo(name = "category_id")
    val categoryId: String,
    @ColumnInfo(name = "platform_a_id")
    val platformAId: String,
    @ColumnInfo(name = "platform_b_id")
    val platformBId: String,
    @ColumnInfo(name = "event_a_id")
    val eventAId: String, // HistoricalEventRecordEntity or NormalizedEventEntity id
    @ColumnInfo(name = "event_b_id")
    val eventBId: String,
    @ColumnInfo(name = "source_event_a_id")
    val sourceEventAId: String?,
    @ColumnInfo(name = "source_event_b_id")
    val sourceEventBId: String?,
    @ColumnInfo(name = "event_a_label")
    val eventALabel: String,
    @ColumnInfo(name = "event_b_label")
    val eventBLabel: String,
    @ColumnInfo(name = "match_classification")
    val matchClassification: String, // EXACT_MATCH, HIGH_CONFIDENCE_CANDIDATE, MODERATE_CONFIDENCE_CANDIDATE, LOW_CONFIDENCE_CANDIDATE, UNMATCHED, REQUIRES_MANUAL_REVIEW, REJECTED_MATCH
    @ColumnInfo(name = "confidence_score")
    val confidenceScore: Double, // 0.0 .. 1.0
    @ColumnInfo(name = "is_ambiguous")
    val isAmbiguous: Boolean,
    @ColumnInfo(name = "ambiguity_notes")
    val ambiguityNotes: String? = null,
    @ColumnInfo(name = "review_status")
    val reviewStatus: String, // PENDING_REVIEW, APPROVED, REJECTED, FURTHER_REVIEW_REQUESTED, REVOKED_CORRECTED
    @ColumnInfo(name = "identity_id")
    val identityId: String? = null,
    @ColumnInfo(name = "score_breakdown_json")
    val scoreBreakdownJson: String,
    @ColumnInfo(name = "evidence_summary")
    val evidenceSummary: String,
    @ColumnInfo(name = "last_reviewed_by_uid")
    val lastReviewedByUid: String? = null,
    @ColumnInfo(name = "last_reviewed_by_role")
    val lastReviewedByRole: String? = null,
    @ColumnInfo(name = "last_review_notes")
    val lastReviewNotes: String? = null,
    @ColumnInfo(name = "last_reviewed_at_ms")
    val lastReviewedAtMs: Long? = null,
    @ColumnInfo(name = "created_at_ms")
    val createdAtMs: Long,
    @ColumnInfo(name = "updated_at_ms")
    val updatedAtMs: Long
)

@Entity(
    tableName = "approved_identity_relationships",
    foreignKeys = [
        ForeignKey(
            entity = CrossPlatformEventIdentityEntity::class,
            parentColumns = ["identity_id"],
            childColumns = ["identity_id"],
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
        Index(value = ["identity_id"]),
        Index(value = ["platform_id"]),
        Index(value = ["original_event_id"]),
        Index(value = ["relationship_status"]),
        Index(value = ["identity_id", "original_event_id"], unique = true)
    ]
)
data class ApprovedIdentityRelationshipEntity(
    @PrimaryKey
    @ColumnInfo(name = "relationship_id")
    val relationshipId: String,
    @ColumnInfo(name = "identity_id")
    val identityId: String,
    @ColumnInfo(name = "platform_id")
    val platformId: String,
    @ColumnInfo(name = "category_id")
    val categoryId: String,
    @ColumnInfo(name = "original_event_id")
    val originalEventId: String, // Preserves original Phase 3/4 record id without overwriting
    @ColumnInfo(name = "source_event_id")
    val sourceEventId: String?, // Preserves original platform event id
    @ColumnInfo(name = "normalized_event_id")
    val normalizedEventId: String,
    @ColumnInfo(name = "relationship_status")
    val relationshipStatus: String, // APPROVED, REVOKED
    @ColumnInfo(name = "linked_by_uid")
    val linkedByUid: String,
    @ColumnInfo(name = "linked_by_role")
    val linkedByRole: String,
    @ColumnInfo(name = "linked_at_ms")
    val linkedAtMs: Long
)

@Entity(
    tableName = "cross_platform_match_evidence",
    foreignKeys = [
        ForeignKey(
            entity = CrossPlatformMatchCandidateEntity::class,
            parentColumns = ["candidate_id"],
            childColumns = ["candidate_id"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [
        Index(value = ["candidate_id"]),
        Index(value = ["evidence_type"])
    ]
)
data class CrossPlatformMatchEvidenceEntity(
    @PrimaryKey
    @ColumnInfo(name = "evidence_id")
    val evidenceId: String,
    @ColumnInfo(name = "candidate_id")
    val candidateId: String,
    @ColumnInfo(name = "evidence_type")
    val evidenceType: String, // EXACT_SOURCE_ID, HOME_TEAM, AWAY_TEAM, EVENT_TIME_PROXIMITY, COMPETITION, SEQUENCE, SCORE_ALIGNMENT, STATUS_ALIGNMENT, EXISTING_PHASE3_LINK, SOURCE_METADATA, CONFLICT_WARNING
    @ColumnInfo(name = "value_a")
    val valueA: String,
    @ColumnInfo(name = "value_b")
    val valueB: String,
    @ColumnInfo(name = "weight_applied")
    val weightApplied: Double,
    @ColumnInfo(name = "contribution")
    val contribution: Double,
    @ColumnInfo(name = "is_supporting")
    val isSupporting: Boolean,
    @ColumnInfo(name = "notes")
    val notes: String,
    @ColumnInfo(name = "recorded_at_ms")
    val recordedAtMs: Long
)

@Entity(
    tableName = "cross_platform_comparison_executions",
    indices = [
        Index(value = ["started_at_ms"]),
        Index(value = ["execution_status"])
    ]
)
data class CrossPlatformComparisonExecutionEntity(
    @PrimaryKey
    @ColumnInfo(name = "execution_id")
    val executionId: String,
    @ColumnInfo(name = "scope_type")
    val scopeType: String, // FULL_SCAN, MANUAL_REVIEW_RECHECK, COMMAND_CENTRE
    @ColumnInfo(name = "platform_filter")
    val platformFilter: String?,
    @ColumnInfo(name = "category_filter")
    val categoryFilter: String?,
    @ColumnInfo(name = "events_examined")
    val eventsExamined: Int,
    @ColumnInfo(name = "pairs_evaluated")
    val pairsEvaluated: Int,
    @ColumnInfo(name = "candidates_found")
    val candidatesFound: Int,
    @ColumnInfo(name = "ambiguous_count")
    val ambiguousCount: Int,
    @ColumnInfo(name = "approved_compared")
    val approvedCompared: Int,
    @ColumnInfo(name = "discrepancies_detected")
    val discrepanciesDetected: Int,
    @ColumnInfo(name = "sync_measurements_created")
    val syncMeasurementsCreated: Int,
    @ColumnInfo(name = "dataset_fingerprint")
    val datasetFingerprint: String,
    @ColumnInfo(name = "execution_status")
    val executionStatus: String, // COMPLETED, INSUFFICIENT_DATA, FAILED
    @ColumnInfo(name = "summary")
    val summary: String,
    @ColumnInfo(name = "error_message")
    val errorMessage: String? = null,
    @ColumnInfo(name = "actor_uid")
    val actorUid: String,
    @ColumnInfo(name = "actor_role")
    val actorRole: String,
    @ColumnInfo(name = "duration_ms")
    val durationMs: Long,
    @ColumnInfo(name = "started_at_ms")
    val startedAtMs: Long,
    @ColumnInfo(name = "completed_at_ms")
    val completedAtMs: Long
)

@Entity(
    tableName = "event_discrepancy_records",
    indices = [
        Index(value = ["candidate_id"]),
        Index(value = ["identity_id"]),
        Index(value = ["discrepancy_type"]),
        Index(value = ["severity"]),
        Index(value = ["category_id"]),
        Index(value = ["detected_at_ms"])
    ]
)
data class EventDiscrepancyRecordEntity(
    @PrimaryKey
    @ColumnInfo(name = "discrepancy_id")
    val discrepancyId: String,
    @ColumnInfo(name = "execution_id")
    val executionId: String,
    @ColumnInfo(name = "candidate_id")
    val candidateId: String?,
    @ColumnInfo(name = "identity_id")
    val identityId: String?,
    @ColumnInfo(name = "category_id")
    val categoryId: String,
    @ColumnInfo(name = "discrepancy_type")
    val discrepancyType: String, // SCORE_DISCREPANCY, FINAL_SCORE_DISCREPANCY, TEAM_NAME_DISCREPANCY, TIMESTAMP_DISCREPANCY, LIFECYCLE_DISCREPANCY, MISSING_RECORD, CONFLICTING_OBSERVATION, DELAYED_OBSERVATION
    @ColumnInfo(name = "severity")
    val severity: String, // LOW, MEDIUM, HIGH, CRITICAL
    @ColumnInfo(name = "platform_a_id")
    val platformAId: String,
    @ColumnInfo(name = "platform_b_id")
    val platformBId: String,
    @ColumnInfo(name = "event_a_id")
    val eventAId: String,
    @ColumnInfo(name = "event_b_id")
    val eventBId: String?,
    @ColumnInfo(name = "field_name")
    val fieldName: String,
    @ColumnInfo(name = "value_a")
    val valueA: String,
    @ColumnInfo(name = "value_b")
    val valueB: String,
    @ColumnInfo(name = "observed_a_ms")
    val observedAMs: Long?,
    @ColumnInfo(name = "observed_b_ms")
    val observedBMs: Long?,
    @ColumnInfo(name = "delta_ms")
    val deltaMs: Long?,
    @ColumnInfo(name = "evidence_summary")
    val evidenceSummary: String,
    @ColumnInfo(name = "is_resolved")
    val isResolved: Boolean = false,
    @ColumnInfo(name = "detected_at_ms")
    val detectedAtMs: Long
)

@Entity(
    tableName = "observation_synchronization_measurements",
    indices = [
        Index(value = ["candidate_id"]),
        Index(value = ["identity_id"]),
        Index(value = ["platform_a_id"]),
        Index(value = ["platform_b_id"]),
        Index(value = ["category_id"]),
        Index(value = ["measured_at_ms"])
    ]
)
data class ObservationSynchronizationEntity(
    @PrimaryKey
    @ColumnInfo(name = "sync_id")
    val syncId: String,
    @ColumnInfo(name = "execution_id")
    val executionId: String,
    @ColumnInfo(name = "candidate_id")
    val candidateId: String?,
    @ColumnInfo(name = "identity_id")
    val identityId: String?,
    @ColumnInfo(name = "category_id")
    val categoryId: String,
    @ColumnInfo(name = "platform_a_id")
    val platformAId: String,
    @ColumnInfo(name = "platform_b_id")
    val platformBId: String,
    @ColumnInfo(name = "event_label")
    val eventLabel: String,
    // Strictly separated timestamp semantics (never fabricated; null = unknown)
    @ColumnInfo(name = "event_time_a_ms")
    val eventTimeAMs: Long?,
    @ColumnInfo(name = "event_time_b_ms")
    val eventTimeBMs: Long?,
    @ColumnInfo(name = "source_published_time_a_ms")
    val sourcePublishedTimeAMs: Long?,
    @ColumnInfo(name = "source_published_time_b_ms")
    val sourcePublishedTimeBMs: Long?,
    @ColumnInfo(name = "first_observed_a_ms")
    val firstObservedAMs: Long,
    @ColumnInfo(name = "first_observed_b_ms")
    val firstObservedBMs: Long,
    @ColumnInfo(name = "last_observed_a_ms")
    val lastObservedAMs: Long,
    @ColumnInfo(name = "last_observed_b_ms")
    val lastObservedBMs: Long,
    @ColumnInfo(name = "data_retrieval_time_a_ms")
    val dataRetrievalTimeAMs: Long?,
    @ColumnInfo(name = "data_retrieval_time_b_ms")
    val dataRetrievalTimeBMs: Long?,
    @ColumnInfo(name = "observation_count_a")
    val observationCountA: Int,
    @ColumnInfo(name = "observation_count_b")
    val observationCountB: Int,
    @ColumnInfo(name = "first_observed_delta_ms")
    val firstObservedDeltaMs: Long, // positive means platform B observed later than A
    @ColumnInfo(name = "last_observed_delta_ms")
    val lastObservedDeltaMs: Long,
    @ColumnInfo(name = "event_time_delta_ms")
    val eventTimeDeltaMs: Long?,
    @ColumnInfo(name = "retrieval_delay_a_ms")
    val retrievalDelayAMs: Long?,
    @ColumnInfo(name = "retrieval_delay_b_ms")
    val retrievalDelayBMs: Long?,
    @ColumnInfo(name = "missing_observation_gap_ms")
    val missingObservationGapMs: Long,
    @ColumnInfo(name = "state_synchronized")
    val stateSynchronized: Boolean,
    @ColumnInfo(name = "score_synchronized")
    val scoreSynchronized: Boolean,
    @ColumnInfo(name = "sync_notes")
    val syncNotes: String,
    @ColumnInfo(name = "measured_at_ms")
    val measuredAtMs: Long
)

@Entity(
    tableName = "platform_coverage_assessments",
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
        Index(value = ["coverage_tier"]),
        Index(value = ["assessed_at_ms"])
    ]
)
data class PlatformCoverageAssessmentEntity(
    @PrimaryKey
    @ColumnInfo(name = "assessment_id")
    val assessmentId: String,
    @ColumnInfo(name = "platform_id")
    val platformId: String,
    @ColumnInfo(name = "platform_name")
    val platformName: String,
    @ColumnInfo(name = "is_configured")
    val isConfigured: Boolean,
    @ColumnInfo(name = "is_http_reachable")
    val isHttpReachable: Boolean,
    @ColumnInfo(name = "is_data_verified")
    val isDataVerified: Boolean,
    @ColumnInfo(name = "connection_status")
    val connectionStatus: String,
    @ColumnInfo(name = "coverage_tier")
    val coverageTier: String, // NO_DATA, INSUFFICIENT_EVIDENCE, LIMITED_COVERAGE, MODERATE_COVERAGE, STRONG_COVERAGE
    @ColumnInfo(name = "total_events")
    val totalEvents: Int,
    @ColumnInfo(name = "verified_events")
    val verifiedEvents: Int,
    @ColumnInfo(name = "category_breakdown_json")
    val categoryBreakdownJson: String,
    @ColumnInfo(name = "earliest_event_ms")
    val earliestEventMs: Long?,
    @ColumnInfo(name = "latest_observed_ms")
    val latestObservedMs: Long?,
    @ColumnInfo(name = "missing_data_rate")
    val missingDataRate: Double?, // null when totalEvents == 0
    @ColumnInfo(name = "duplicate_rate")
    val duplicateRate: Double?, // null when totalEvents == 0
    @ColumnInfo(name = "conflict_rate")
    val conflictRate: Double?, // null when totalEvents == 0
    @ColumnInfo(name = "connection_failure_count")
    val connectionFailureCount: Int,
    @ColumnInfo(name = "connection_test_count")
    val connectionTestCount: Int,
    @ColumnInfo(name = "match_success_rate")
    val matchSuccessRate: Double?, // null when no candidate pairs exist
    @ColumnInfo(name = "reliability_score")
    val reliabilityScore: Double?, // null when NO_DATA (never invented!)
    @ColumnInfo(name = "freshness_label")
    val freshnessLabel: String,
    @ColumnInfo(name = "methodology_notes")
    val methodologyNotes: String,
    @ColumnInfo(name = "assessed_at_ms")
    val assessedAtMs: Long
)

@Entity(
    tableName = "cross_platform_review_decisions",
    foreignKeys = [
        ForeignKey(
            entity = CrossPlatformMatchCandidateEntity::class,
            parentColumns = ["candidate_id"],
            childColumns = ["candidate_id"],
            onDelete = ForeignKey.RESTRICT
        )
    ],
    indices = [
        Index(value = ["candidate_id"]),
        Index(value = ["actor_uid"]),
        Index(value = ["decided_at_ms"])
    ]
)
data class CrossPlatformReviewDecisionEntity(
    @PrimaryKey
    @ColumnInfo(name = "decision_id")
    val decisionId: String,
    @ColumnInfo(name = "candidate_id")
    val candidateId: String,
    @ColumnInfo(name = "identity_id")
    val identityId: String?,
    @ColumnInfo(name = "action")
    val action: String, // APPROVE, REJECT, REQUEST_FURTHER_REVIEW, CORRECT_REVOKE
    @ColumnInfo(name = "previous_state")
    val previousState: String,
    @ColumnInfo(name = "new_state")
    val newState: String,
    @ColumnInfo(name = "previous_classification")
    val previousClassification: String,
    @ColumnInfo(name = "new_classification")
    val newClassification: String,
    @ColumnInfo(name = "reason")
    val reason: String,
    @ColumnInfo(name = "supporting_evidence_json")
    val supportingEvidenceJson: String,
    @ColumnInfo(name = "actor_uid")
    val actorUid: String,
    @ColumnInfo(name = "actor_role")
    val actorRole: String,
    @ColumnInfo(name = "audit_ref")
    val auditRef: String,
    @ColumnInfo(name = "decided_at_ms")
    val decidedAtMs: Long
)

@Entity(
    tableName = "cross_platform_intelligence_reports",
    indices = [
        Index(value = ["format"]),
        Index(value = ["generated_at_ms"])
    ]
)
data class CrossPlatformIntelligenceReportEntity(
    @PrimaryKey
    @ColumnInfo(name = "report_id")
    val reportId: String,
    @ColumnInfo(name = "title")
    val title: String,
    @ColumnInfo(name = "format")
    val format: String, // CSV, JSON
    @ColumnInfo(name = "dataset_scope")
    val datasetScope: String,
    @ColumnInfo(name = "platforms_included_csv")
    val platformsIncludedCsv: String,
    @ColumnInfo(name = "categories_included_csv")
    val categoriesIncludedCsv: String,
    @ColumnInfo(name = "start_date_ms")
    val startDateMs: Long?,
    @ColumnInfo(name = "end_date_ms")
    val endDateMs: Long?,
    @ColumnInfo(name = "methodology")
    val methodology: String,
    @ColumnInfo(name = "records_included")
    val recordsIncluded: Int,
    @ColumnInfo(name = "exclusions_summary")
    val exclusionsSummary: String,
    @ColumnInfo(name = "evidence_references")
    val evidenceReferences: String,
    @ColumnInfo(name = "limitations")
    val limitations: String,
    @ColumnInfo(name = "content_payload")
    val contentPayload: String,
    @ColumnInfo(name = "content_sha256")
    val contentSha256: String,
    @ColumnInfo(name = "generated_by_uid")
    val generatedByUid: String,
    @ColumnInfo(name = "generated_by_role")
    val generatedByRole: String,
    @ColumnInfo(name = "generated_at_ms")
    val generatedAtMs: Long
)
