package com.example.data.local

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "pattern_discoveries",
    indices = [
        Index(value = ["pattern_category"]),
        Index(value = ["platform_scope"]),
        Index(value = ["category_id"]),
        Index(value = ["confidence_classification"]),
        Index(value = ["discovered_at_ms"]),
        Index(value = ["execution_id"])
    ]
)
data class PatternDiscoveryEntity(
    @PrimaryKey
    @ColumnInfo(name = "pattern_id")
    val patternId: String,
    @ColumnInfo(name = "pattern_name")
    val patternName: String,
    @ColumnInfo(name = "pattern_category")
    val patternCategory: String, // SCORE_DISTRIBUTION, STREAK, TEMPORAL, TEAM_TENDENCY, CROSS_PLATFORM
    @ColumnInfo(name = "platform_scope")
    val platformScope: String, // ALL, sportybet, betking, bet9ja, msport
    @ColumnInfo(name = "category_id")
    val categoryId: String, // scheduled_virtual, instant_virtual, efootball, ALL
    @ColumnInfo(name = "sample_size")
    val sampleSize: Int,
    @ColumnInfo(name = "occurrences_count")
    val occurrencesCount: Int,
    @ColumnInfo(name = "frequency_percentage")
    val frequencyPercentage: Double,
    @ColumnInfo(name = "date_range_start_ms")
    val dateRangeStartMs: Long?,
    @ColumnInfo(name = "date_range_end_ms")
    val dateRangeEndMs: Long?,
    @ColumnInfo(name = "discovered_at_ms")
    val discoveredAtMs: Long,
    @ColumnInfo(name = "source_coverage")
    val sourceCoverage: String,
    @ColumnInfo(name = "verification_coverage")
    val verificationCoverage: String,
    @ColumnInfo(name = "confidence_classification")
    val confidenceClassification: String, // INSUFFICIENT_DATA, LOW, MODERATE, HIGH
    @ColumnInfo(name = "supporting_evidence_json")
    val supportingEvidenceJson: String,
    @ColumnInfo(name = "known_limitations")
    val knownLimitations: String,
    @ColumnInfo(name = "dataset_version")
    val datasetVersion: String,
    @ColumnInfo(name = "analysis_config_json")
    val analysisConfigJson: String = "{}",
    @ColumnInfo(name = "execution_id")
    val executionId: String
)

@Entity(
    tableName = "pattern_observations",
    foreignKeys = [
        ForeignKey(
            entity = PatternDiscoveryEntity::class,
            parentColumns = ["pattern_id"],
            childColumns = ["pattern_id"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [
        Index(value = ["pattern_id"]),
        Index(value = ["historical_event_id"]),
        Index(value = ["observed_at_ms"])
    ]
)
data class PatternObservationEntity(
    @PrimaryKey
    @ColumnInfo(name = "pattern_obs_id")
    val patternObsId: String,
    @ColumnInfo(name = "pattern_id")
    val patternId: String,
    @ColumnInfo(name = "historical_event_id")
    val historicalEventId: String,
    @ColumnInfo(name = "platform_id")
    val platformId: String,
    @ColumnInfo(name = "category_id")
    val categoryId: String,
    @ColumnInfo(name = "observation_role")
    val observationRole: String, // MATCHING_INSTANCE, BASELINE_CONTEXT, STREAK_MEMBER
    @ColumnInfo(name = "observed_scoreline")
    val observedScoreline: String,
    @ColumnInfo(name = "observed_at_ms")
    val observedAtMs: Long,
    @ColumnInfo(name = "recorded_at_ms")
    val recordedAtMs: Long
)

@Entity(
    tableName = "pattern_evidence",
    foreignKeys = [
        ForeignKey(
            entity = PatternDiscoveryEntity::class,
            parentColumns = ["pattern_id"],
            childColumns = ["pattern_id"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [
        Index(value = ["pattern_id"]),
        Index(value = ["evidence_type"]),
        Index(value = ["created_at_ms"])
    ]
)
data class PatternEvidenceEntity(
    @PrimaryKey
    @ColumnInfo(name = "evidence_id")
    val evidenceId: String,
    @ColumnInfo(name = "pattern_id")
    val patternId: String,
    @ColumnInfo(name = "evidence_type")
    val evidenceType: String, // COUNT_METRIC, DISTRIBUTION_SLICE, TIMESTAMP_PROVENANCE, CONFIDENCE_BASIS, DATA_QUALITY_NOTE
    @ColumnInfo(name = "evidence_key")
    val evidenceKey: String,
    @ColumnInfo(name = "evidence_value")
    val evidenceValue: String,
    @ColumnInfo(name = "source_ref")
    val sourceRef: String,
    @ColumnInfo(name = "created_at_ms")
    val createdAtMs: Long
)

@Entity(
    tableName = "team_intelligence_profiles",
    indices = [
        Index(value = ["platform_id"]),
        Index(value = ["category_id"]),
        Index(value = ["team_normalized"]),
        Index(value = ["reliability_rating"]),
        Index(value = ["last_calculated_at_ms"])
    ]
)
data class TeamIntelligenceProfileEntity(
    @PrimaryKey
    @ColumnInfo(name = "profile_id")
    val profileId: String,
    @ColumnInfo(name = "platform_id")
    val platformId: String,
    @ColumnInfo(name = "category_id")
    val categoryId: String,
    @ColumnInfo(name = "team_normalized")
    val teamNormalized: String,
    @ColumnInfo(name = "team_display_name")
    val teamDisplayName: String,
    @ColumnInfo(name = "total_events_recorded")
    val totalEventsRecorded: Int,
    @ColumnInfo(name = "home_appearances")
    val homeAppearances: Int,
    @ColumnInfo(name = "away_appearances")
    val awayAppearances: Int,
    @ColumnInfo(name = "wins")
    val wins: Int,
    @ColumnInfo(name = "draws")
    val draws: Int,
    @ColumnInfo(name = "losses")
    val losses: Int,
    @ColumnInfo(name = "goals_scored")
    val goalsScored: Int,
    @ColumnInfo(name = "goals_conceded")
    val goalsConceded: Int,
    @ColumnInfo(name = "average_goals_scored")
    val averageGoalsScored: Double,
    @ColumnInfo(name = "average_goals_conceded")
    val averageGoalsConceded: Double,
    @ColumnInfo(name = "most_common_scorelines_json")
    val mostCommonScorelinesJson: String,
    @ColumnInfo(name = "scoring_frequency_percentage")
    val scoringFrequencyPercentage: Double,
    @ColumnInfo(name = "conceding_frequency_percentage")
    val concedingFrequencyPercentage: Double,
    @ColumnInfo(name = "recent_results_json")
    val recentResultsJson: String,
    @ColumnInfo(name = "data_coverage_summary")
    val dataCoverageSummary: String,
    @ColumnInfo(name = "reliability_rating")
    val reliabilityRating: String, // INSUFFICIENT_DATA, LOW, MODERATE, HIGH
    @ColumnInfo(name = "last_calculated_at_ms")
    val lastCalculatedAtMs: Long
)

@Entity(
    tableName = "head_to_head_summaries",
    indices = [
        Index(value = ["platform_id"]),
        Index(value = ["category_id"]),
        Index(value = ["team_a_normalized"]),
        Index(value = ["team_b_normalized"]),
        Index(value = ["last_calculated_at_ms"])
    ]
)
data class HeadToHeadSummaryEntity(
    @PrimaryKey
    @ColumnInfo(name = "h2h_id")
    val h2hId: String,
    @ColumnInfo(name = "platform_id")
    val platformId: String,
    @ColumnInfo(name = "category_id")
    val categoryId: String,
    @ColumnInfo(name = "team_a_normalized")
    val teamANormalized: String,
    @ColumnInfo(name = "team_b_normalized")
    val teamBNormalized: String,
    @ColumnInfo(name = "total_meetings")
    val totalMeetings: Int,
    @ColumnInfo(name = "team_a_wins")
    val teamAWins: Int,
    @ColumnInfo(name = "team_b_wins")
    val teamBWins: Int,
    @ColumnInfo(name = "draws")
    val draws: Int,
    @ColumnInfo(name = "team_a_goals")
    val teamAGoals: Int,
    @ColumnInfo(name = "team_b_goals")
    val teamBGoals: Int,
    @ColumnInfo(name = "common_scorelines_json")
    val commonScorelinesJson: String,
    @ColumnInfo(name = "total_goals_distribution_json")
    val totalGoalsDistributionJson: String,
    @ColumnInfo(name = "recent_meetings_json")
    val recentMeetingsJson: String,
    @ColumnInfo(name = "observation_coverage")
    val observationCoverage: String,
    @ColumnInfo(name = "last_calculated_at_ms")
    val lastCalculatedAtMs: Long
)

@Entity(
    tableName = "sequence_discoveries",
    indices = [
        Index(value = ["sequence_type"]),
        Index(value = ["platform_id"]),
        Index(value = ["category_id"]),
        Index(value = ["team_normalized"]),
        Index(value = ["discovered_at_ms"])
    ]
)
data class SequenceDiscoveryEntity(
    @PrimaryKey
    @ColumnInfo(name = "sequence_id")
    val sequenceId: String,
    @ColumnInfo(name = "sequence_name")
    val sequenceName: String,
    @ColumnInfo(name = "sequence_type")
    val sequenceType: String, // CONSECUTIVE_HOME_WINS, CONSECUTIVE_AWAY_WINS, CONSECUTIVE_DRAWS, HIGH_SCORING_RUN, LOW_SCORING_RUN, REPEATED_SCORELINE
    @ColumnInfo(name = "platform_id")
    val platformId: String,
    @ColumnInfo(name = "category_id")
    val categoryId: String,
    @ColumnInfo(name = "team_normalized")
    val teamNormalized: String?,
    @ColumnInfo(name = "sequence_length")
    val sequenceLength: Int,
    @ColumnInfo(name = "occurrences_count")
    val occurrencesCount: Int,
    @ColumnInfo(name = "sample_size")
    val sampleSize: Int,
    @ColumnInfo(name = "date_range_start_ms")
    val dateRangeStartMs: Long?,
    @ColumnInfo(name = "date_range_end_ms")
    val dateRangeEndMs: Long?,
    @ColumnInfo(name = "event_ids_json")
    val eventIdsJson: String,
    @ColumnInfo(name = "non_predictive_disclaimer")
    val nonPredictiveDisclaimer: String,
    @ColumnInfo(name = "discovered_at_ms")
    val discoveredAtMs: Long
)

@Entity(
    tableName = "anomaly_records",
    indices = [
        Index(value = ["anomaly_type"]),
        Index(value = ["platform_id"]),
        Index(value = ["category_id"]),
        Index(value = ["severity"]),
        Index(value = ["detected_at_ms"])
    ]
)
data class AnomalyRecordEntity(
    @PrimaryKey
    @ColumnInfo(name = "anomaly_id")
    val anomalyId: String,
    @ColumnInfo(name = "anomaly_type")
    val anomalyType: String,
    @ColumnInfo(name = "platform_id")
    val platformId: String,
    @ColumnInfo(name = "category_id")
    val categoryId: String,
    @ColumnInfo(name = "event_id")
    val eventId: String?,
    @ColumnInfo(name = "detection_rule")
    val detectionRule: String,
    @ColumnInfo(name = "severity")
    val severity: String, // INFORMATIONAL, MODERATE, SIGNIFICANT
    @ColumnInfo(name = "observed_value")
    val observedValue: String,
    @ColumnInfo(name = "baseline_expectation")
    val baselineExpectation: String,
    @ColumnInfo(name = "details_json")
    val detailsJson: String,
    @ColumnInfo(name = "detected_at_ms")
    val detectedAtMs: Long
)

@Entity(
    tableName = "analysis_execution_history",
    indices = [
        Index(value = ["scope_type"]),
        Index(value = ["started_at_ms"]),
        Index(value = ["execution_status"])
    ]
)
data class AnalysisExecutionHistoryEntity(
    @PrimaryKey
    @ColumnInfo(name = "execution_id")
    val executionId: String,
    @ColumnInfo(name = "scope_type")
    val scopeType: String, // FULL_VAULT, PLATFORM_FILTERED, CATEGORY_FILTERED, INCREMENTAL, SCHEDULED
    @ColumnInfo(name = "platform_filter")
    val platformFilter: String?,
    @ColumnInfo(name = "category_filter")
    val categoryFilter: String?,
    @ColumnInfo(name = "records_examined")
    val recordsExamined: Int,
    @ColumnInfo(name = "records_eligible")
    val recordsEligible: Int,
    @ColumnInfo(name = "records_excluded")
    val recordsExcluded: Int,
    @ColumnInfo(name = "exclusion_breakdown_json")
    val exclusionBreakdownJson: String,
    @ColumnInfo(name = "patterns_generated")
    val patternsGenerated: Int,
    @ColumnInfo(name = "teams_analysed")
    val teamsAnalysed: Int,
    @ColumnInfo(name = "sequences_found")
    val sequencesFound: Int,
    @ColumnInfo(name = "anomalies_flagged")
    val anomaliesFlagged: Int,
    @ColumnInfo(name = "duration_ms")
    val durationMs: Long,
    @ColumnInfo(name = "execution_status")
    val executionStatus: String, // COMPLETED, FAILED
    @ColumnInfo(name = "error_message")
    val errorMessage: String?,
    @ColumnInfo(name = "analysis_config_json")
    val analysisConfigJson: String = "{}",
    @ColumnInfo(name = "started_at_ms")
    val startedAtMs: Long,
    @ColumnInfo(name = "completed_at_ms")
    val completedAtMs: Long
)
