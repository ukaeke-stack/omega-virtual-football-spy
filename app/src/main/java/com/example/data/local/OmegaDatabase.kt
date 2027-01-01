package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.example.data.model.PlatformConnectionStatus
import com.example.data.model.VirtualCategory

@Database(
    entities = [
        PlatformEntity::class,
        VirtualCategoryEntity::class,
        ObservationRecordEntity::class,
        CommandLogEntity::class,
        SystemActivityEntity::class,
        SystemNotificationEntity::class,
        AppSettingEntity::class,
        AuditTrailEntity::class,
        SchemaMigrationEntity::class,
        SourceConfigEntity::class,
        ConnectionTestHistoryEntity::class,
        ObservationSessionEntity::class,
        AcquisitionTaskHistoryEntity::class,
        SourceDiagnosticEntity::class,
        ImportJobEntity::class,
        NormalizedEventEntity::class,
        SourceEventMappingEntity::class,
        EventVerificationRecordEntity::class,
        EventIdentityMatchEntity::class,
        DuplicateDetectionRecordEntity::class,
        EventProcessingHistoryEntity::class,
        HistoricalEventRecordEntity::class,
        HistoricalObservationEntity::class,
        HistoricalCorrectionRecordEntity::class,
        HistoricalSourceReferenceEntity::class,
        HistoricalIntegrityReportEntity::class,
        HistoricalExportJobEntity::class,
        PatternDiscoveryEntity::class,
        PatternObservationEntity::class,
        PatternEvidenceEntity::class,
        TeamIntelligenceProfileEntity::class,
        HeadToHeadSummaryEntity::class,
        SequenceDiscoveryEntity::class,
        AnomalyRecordEntity::class,
        AnalysisExecutionHistoryEntity::class,
        StatisticalAnalysisConfigEntity::class,
        StatisticalAnalysisExecutionEntity::class,
        StatisticalResultSummaryEntity::class,
        StatisticalDistributionEntity::class,
        BayesianAnalysisResultEntity::class,
        TemporalAnalysisResultEntity::class,
        TransitionAnalysisResultEntity::class,
        StatisticalAnomalyResultEntity::class,
        MonteCarloSimulationEntity::class,
        CommandExecutionRecordEntity::class,
        JobExecutionEntity::class,
        OperationalScheduleEntity::class,
        JobStateTransitionEntity::class,
        CommandConfirmationEntity::class,
        OperationalNotificationEntity::class,
        CrossPlatformEventIdentityEntity::class,
        CrossPlatformMatchCandidateEntity::class,
        ApprovedIdentityRelationshipEntity::class,
        CrossPlatformMatchEvidenceEntity::class,
        CrossPlatformComparisonExecutionEntity::class,
        EventDiscrepancyRecordEntity::class,
        ObservationSynchronizationEntity::class,
        PlatformCoverageAssessmentEntity::class,
        CrossPlatformReviewDecisionEntity::class,
        CrossPlatformIntelligenceReportEntity::class,
        ReportDefinitionEntity::class,
        ReportTemplateEntity::class,
        ReportExecutionEntity::class,
        ReportVersionEntity::class,
        ReportExportMetadataEntity::class,
        ScheduledReportConfigEntity::class,
        ReportEvidenceReferenceEntity::class,
        ReportAuditRecordEntity::class,
        ModelRegistryEntity::class,
        ModelVersionEntity::class,
        DatasetSnapshotEntity::class,
        DatasetEligibilityAssessmentEntity::class,
        ExperimentConfigurationEntity::class,
        TrainingExecutionEntity::class,
        ModelEvaluationResultEntity::class,
        ModelCompetitionResultEntity::class,
        PerformanceLedgerEntity::class,
        DriftAssessmentEntity::class,
        PromotionDecisionEntity::class,
        ModelLifecycleHistoryEntity::class
    ],
    version = 12,
    exportSchema = false
)
abstract class OmegaDatabase : RoomDatabase() {
    abstract fun platformDao(): PlatformDao
    abstract fun virtualCategoryDao(): VirtualCategoryDao
    abstract fun observationRecordDao(): ObservationRecordDao
    abstract fun commandLogDao(): CommandLogDao
    abstract fun systemActivityDao(): SystemActivityDao
    abstract fun systemNotificationDao(): SystemNotificationDao
    abstract fun appSettingDao(): AppSettingDao
    abstract fun auditTrailDao(): AuditTrailDao
    abstract fun schemaMigrationDao(): SchemaMigrationDao

    // Phase 2 DAOs
    abstract fun sourceConfigDao(): SourceConfigDao
    abstract fun connectionTestHistoryDao(): ConnectionTestHistoryDao
    abstract fun observationSessionDao(): ObservationSessionDao
    abstract fun acquisitionTaskHistoryDao(): AcquisitionTaskHistoryDao
    abstract fun sourceDiagnosticDao(): SourceDiagnosticDao
    abstract fun importJobDao(): ImportJobDao

    // Phase 3 DAOs
    abstract fun normalizedEventDao(): NormalizedEventDao
    abstract fun sourceEventMappingDao(): SourceEventMappingDao
    abstract fun eventVerificationRecordDao(): EventVerificationRecordDao
    abstract fun eventIdentityMatchDao(): EventIdentityMatchDao
    abstract fun duplicateDetectionRecordDao(): DuplicateDetectionRecordDao
    abstract fun eventProcessingHistoryDao(): EventProcessingHistoryDao

    // Phase 4 DAOs (Historical Vault)
    abstract fun historicalEventRecordDao(): HistoricalEventRecordDao
    abstract fun historicalObservationDao(): HistoricalObservationDao
    abstract fun historicalCorrectionRecordDao(): HistoricalCorrectionRecordDao
    abstract fun historicalSourceReferenceDao(): HistoricalSourceReferenceDao
    abstract fun historicalIntegrityReportDao(): HistoricalIntegrityReportDao
    abstract fun historicalExportJobDao(): HistoricalExportJobDao

    // Phase 5 DAOs (Pattern Intelligence)
    abstract fun patternDiscoveryDao(): PatternDiscoveryDao
    abstract fun patternObservationDao(): PatternObservationDao
    abstract fun patternEvidenceDao(): PatternEvidenceDao
    abstract fun teamIntelligenceProfileDao(): TeamIntelligenceProfileDao
    abstract fun headToHeadSummaryDao(): HeadToHeadSummaryDao
    abstract fun sequenceDiscoveryDao(): SequenceDiscoveryDao
    abstract fun anomalyRecordDao(): AnomalyRecordDao
    abstract fun analysisExecutionHistoryDao(): AnalysisExecutionHistoryDao

    // Phase 6 DAOs (Advanced Statistical Intelligence)
    abstract fun statisticalAnalysisConfigDao(): StatisticalAnalysisConfigDao
    abstract fun statisticalAnalysisExecutionDao(): StatisticalAnalysisExecutionDao
    abstract fun statisticalResultSummaryDao(): StatisticalResultSummaryDao
    abstract fun statisticalDistributionDao(): StatisticalDistributionDao
    abstract fun bayesianAnalysisResultDao(): BayesianAnalysisResultDao
    abstract fun temporalAnalysisResultDao(): TemporalAnalysisResultDao
    abstract fun transitionAnalysisResultDao(): TransitionAnalysisResultDao
    abstract fun statisticalAnomalyResultDao(): StatisticalAnomalyResultDao
    abstract fun monteCarloSimulationDao(): MonteCarloSimulationDao

    // Phase 7 DAOs (Command Centre Execution & Autonomous Operations)
    abstract fun commandExecutionRecordDao(): CommandExecutionRecordDao
    abstract fun jobExecutionDao(): JobExecutionDao
    abstract fun operationalScheduleDao(): OperationalScheduleDao
    abstract fun jobStateTransitionDao(): JobStateTransitionDao
    abstract fun commandConfirmationDao(): CommandConfirmationDao
    abstract fun operationalNotificationDao(): OperationalNotificationDao

    // Phase 8 DAOs (Cross-Platform Intelligence)
    abstract fun crossPlatformEventIdentityDao(): CrossPlatformEventIdentityDao
    abstract fun crossPlatformMatchCandidateDao(): CrossPlatformMatchCandidateDao
    abstract fun approvedIdentityRelationshipDao(): ApprovedIdentityRelationshipDao
    abstract fun crossPlatformMatchEvidenceDao(): CrossPlatformMatchEvidenceDao
    abstract fun crossPlatformComparisonExecutionDao(): CrossPlatformComparisonExecutionDao
    abstract fun eventDiscrepancyRecordDao(): EventDiscrepancyRecordDao
    abstract fun observationSynchronizationDao(): ObservationSynchronizationDao
    abstract fun platformCoverageAssessmentDao(): PlatformCoverageAssessmentDao
    abstract fun crossPlatformReviewDecisionDao(): CrossPlatformReviewDecisionDao
    abstract fun crossPlatformIntelligenceReportDao(): CrossPlatformIntelligenceReportDao

    // Phase 9 DAOs (Analytics, Reporting & Intelligence Exports)
    abstract fun reportDefinitionDao(): ReportDefinitionDao
    abstract fun reportTemplateDao(): ReportTemplateDao
    abstract fun reportExecutionDao(): ReportExecutionDao
    abstract fun reportVersionDao(): ReportVersionDao
    abstract fun reportExportMetadataDao(): ReportExportMetadataDao
    abstract fun scheduledReportConfigDao(): ScheduledReportConfigDao
    abstract fun reportEvidenceReferenceDao(): ReportEvidenceReferenceDao
    abstract fun reportAuditRecordDao(): ReportAuditRecordDao

    // Phase 10 DAOs (Autonomous Learning & Model Evolution Engine)
    abstract fun modelRegistryDao(): ModelRegistryDao
    abstract fun modelVersionDao(): ModelVersionDao
    abstract fun datasetSnapshotDao(): DatasetSnapshotDao
    abstract fun datasetEligibilityAssessmentDao(): DatasetEligibilityAssessmentDao
    abstract fun experimentConfigurationDao(): ExperimentConfigurationDao
    abstract fun trainingExecutionDao(): TrainingExecutionDao
    abstract fun modelEvaluationResultDao(): ModelEvaluationResultDao
    abstract fun modelCompetitionResultDao(): ModelCompetitionResultDao
    abstract fun performanceLedgerDao(): PerformanceLedgerDao
    abstract fun driftAssessmentDao(): DriftAssessmentDao
    abstract fun promotionDecisionDao(): PromotionDecisionDao
    abstract fun modelLifecycleHistoryDao(): ModelLifecycleHistoryDao

    companion object {
        const val DATABASE_NAME = "omega_vfs_intelligence.db"
        const val CURRENT_SCHEMA_VERSION = 12

        val MIGRATION_1_2: Migration = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `audit_trail` (
                        `audit_id` TEXT NOT NULL,
                        `actor_uid` TEXT NOT NULL,
                        `actor_role` TEXT NOT NULL,
                        `action` TEXT NOT NULL,
                        `target_type` TEXT NOT NULL,
                        `target_id` TEXT NOT NULL,
                        `outcome` TEXT NOT NULL,
                        `details` TEXT NOT NULL,
                        `created_at_ms` INTEGER NOT NULL,
                        PRIMARY KEY(`audit_id`)
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_audit_trail_created_at_ms` ON `audit_trail` (`created_at_ms`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_audit_trail_actor_uid` ON `audit_trail` (`actor_uid`)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `schema_migrations` (
                        `migration_version` INTEGER NOT NULL,
                        `description` TEXT NOT NULL,
                        `applied_at_ms` INTEGER NOT NULL,
                        `checksum` TEXT NOT NULL,
                        PRIMARY KEY(`migration_version`)
                    )
                    """.trimIndent()
                )
                val now = System.currentTimeMillis()
                db.execSQL(
                    """
                    INSERT OR IGNORE INTO `schema_migrations` (`migration_version`, `description`, `applied_at_ms`, `checksum`)
                    VALUES (2, 'Add append-only audit_trail and schema_migrations registry', $now, 'omega-v2-audit-registry')
                    """.trimIndent()
                )
            }
        }

        val MIGRATION_2_3: Migration = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                // Safely extend platforms without destroying existing rows
                db.execSQL("ALTER TABLE `platforms` ADD COLUMN `platform_category` TEXT NOT NULL DEFAULT 'SPORTSBOOK_VIRTUAL_HUB'")
                db.execSQL("ALTER TABLE `platforms` ADD COLUMN `is_enabled` INTEGER NOT NULL DEFAULT 1")
                db.execSQL("ALTER TABLE `platforms` ADD COLUMN `last_reachability_check_ms` INTEGER")
                db.execSQL("ALTER TABLE `platforms` ADD COLUMN `reliability_score` INTEGER NOT NULL DEFAULT 0")

                // Normalize legacy Phase 1 status strings to Phase 2 status taxonomy
                db.execSQL("UPDATE `platforms` SET `connection_status` = 'HTTP_REACHABLE' WHERE `connection_status` = 'UNVERIFIED'")
                db.execSQL("UPDATE `platforms` SET `connection_status` = 'DATA_VERIFIED' WHERE `connection_status` = 'CONNECTED'")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `source_configs` (
                        `platform_id` TEXT NOT NULL,
                        `platform_category` TEXT NOT NULL,
                        `integration_method` TEXT NOT NULL,
                        `website_url` TEXT NOT NULL,
                        `api_endpoint_url` TEXT NOT NULL,
                        `auth_scheme` TEXT NOT NULL,
                        `auth_header_name` TEXT NOT NULL,
                        `credential_alias` TEXT NOT NULL,
                        `has_credentials` INTEGER NOT NULL,
                        `rate_limit_rpm` INTEGER NOT NULL,
                        `connect_timeout_sec` INTEGER NOT NULL,
                        `retry_limit` INTEGER NOT NULL,
                        `check_interval_minutes` INTEGER NOT NULL,
                        `experimental_endpoint` INTEGER NOT NULL,
                        `allow_web_observation` INTEGER NOT NULL,
                        `updated_at_ms` INTEGER NOT NULL,
                        PRIMARY KEY(`platform_id`),
                        FOREIGN KEY(`platform_id`) REFERENCES `platforms`(`platform_id`) ON UPDATE NO ACTION ON DELETE CASCADE
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_source_configs_integration_method` ON `source_configs` (`integration_method`)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `connection_test_history` (
                        `test_id` TEXT NOT NULL,
                        `platform_id` TEXT NOT NULL,
                        `tested_method` TEXT NOT NULL,
                        `resulting_status` TEXT NOT NULL,
                        `website_reachable` INTEGER NOT NULL,
                        `endpoint_reachable` INTEGER NOT NULL,
                        `auth_succeeded` INTEGER NOT NULL,
                        `relevant_data_retrieved` INTEGER NOT NULL,
                        `validation_passed` INTEGER NOT NULL,
                        `http_code` INTEGER,
                        `latency_ms` INTEGER,
                        `content_hash` TEXT,
                        `extracted_sample_count` INTEGER NOT NULL,
                        `summary_message` TEXT NOT NULL,
                        `failure_reason` TEXT,
                        `tested_at_ms` INTEGER NOT NULL,
                        PRIMARY KEY(`test_id`),
                        FOREIGN KEY(`platform_id`) REFERENCES `platforms`(`platform_id`) ON UPDATE NO ACTION ON DELETE CASCADE
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_connection_test_history_platform_id` ON `connection_test_history` (`platform_id`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_connection_test_history_tested_at_ms` ON `connection_test_history` (`tested_at_ms`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_connection_test_history_resulting_status` ON `connection_test_history` (`resulting_status`)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `observation_sessions` (
                        `session_id` TEXT NOT NULL,
                        `platform_id` TEXT NOT NULL,
                        `category_id` TEXT NOT NULL,
                        `observation_method` TEXT NOT NULL,
                        `started_at_ms` INTEGER NOT NULL,
                        `paused_at_ms` INTEGER,
                        `accumulated_active_ms` INTEGER NOT NULL,
                        `ended_at_ms` INTEGER,
                        `session_status` TEXT NOT NULL,
                        `last_activity` TEXT NOT NULL,
                        `last_successful_check_ms` INTEGER,
                        `error_info` TEXT,
                        `execution_history` TEXT NOT NULL,
                        `checks_executed` INTEGER NOT NULL,
                        `verified_retrievals` INTEGER NOT NULL,
                        PRIMARY KEY(`session_id`),
                        FOREIGN KEY(`platform_id`) REFERENCES `platforms`(`platform_id`) ON UPDATE NO ACTION ON DELETE RESTRICT,
                        FOREIGN KEY(`category_id`) REFERENCES `virtual_categories`(`category_id`) ON UPDATE NO ACTION ON DELETE RESTRICT
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_observation_sessions_platform_id` ON `observation_sessions` (`platform_id`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_observation_sessions_category_id` ON `observation_sessions` (`category_id`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_observation_sessions_session_status` ON `observation_sessions` (`session_status`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_observation_sessions_started_at_ms` ON `observation_sessions` (`started_at_ms`)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `acquisition_task_history` (
                        `task_id` TEXT NOT NULL,
                        `work_request_id` TEXT NOT NULL,
                        `unique_work_name` TEXT NOT NULL,
                        `platform_id` TEXT NOT NULL,
                        `session_id` TEXT,
                        `trigger_type` TEXT NOT NULL,
                        `task_status` TEXT NOT NULL,
                        `attempt_count` INTEGER NOT NULL,
                        `network_type` TEXT NOT NULL,
                        `execution_summary` TEXT NOT NULL,
                        `error_message` TEXT,
                        `scheduled_at_ms` INTEGER NOT NULL,
                        `completed_at_ms` INTEGER,
                        PRIMARY KEY(`task_id`),
                        FOREIGN KEY(`platform_id`) REFERENCES `platforms`(`platform_id`) ON UPDATE NO ACTION ON DELETE CASCADE
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_acquisition_task_history_platform_id` ON `acquisition_task_history` (`platform_id`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_acquisition_task_history_work_request_id` ON `acquisition_task_history` (`work_request_id`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_acquisition_task_history_unique_work_name` ON `acquisition_task_history` (`unique_work_name`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_acquisition_task_history_task_status` ON `acquisition_task_history` (`task_status`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_acquisition_task_history_scheduled_at_ms` ON `acquisition_task_history` (`scheduled_at_ms`)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `source_diagnostics` (
                        `diagnostic_id` TEXT NOT NULL,
                        `platform_id` TEXT NOT NULL,
                        `diagnostic_type` TEXT NOT NULL,
                        `severity` TEXT NOT NULL,
                        `http_code` INTEGER,
                        `latency_ms` INTEGER,
                        `payload_fingerprint` TEXT,
                        `message` TEXT NOT NULL,
                        `created_at_ms` INTEGER NOT NULL,
                        PRIMARY KEY(`diagnostic_id`),
                        FOREIGN KEY(`platform_id`) REFERENCES `platforms`(`platform_id`) ON UPDATE NO ACTION ON DELETE CASCADE
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_source_diagnostics_platform_id` ON `source_diagnostics` (`platform_id`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_source_diagnostics_created_at_ms` ON `source_diagnostics` (`created_at_ms`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_source_diagnostics_diagnostic_type` ON `source_diagnostics` (`diagnostic_type`)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `import_jobs` (
                        `import_id` TEXT NOT NULL,
                        `platform_id` TEXT NOT NULL,
                        `category_id` TEXT NOT NULL,
                        `format` TEXT NOT NULL,
                        `source_label` TEXT NOT NULL,
                        `job_status` TEXT NOT NULL,
                        `total_rows` INTEGER NOT NULL,
                        `valid_rows` INTEGER NOT NULL,
                        `duplicate_rows` INTEGER NOT NULL,
                        `invalid_rows` INTEGER NOT NULL,
                        `content_sha256` TEXT NOT NULL,
                        `error_report` TEXT NOT NULL,
                        `preview_json` TEXT NOT NULL,
                        `imported_by_uid` TEXT NOT NULL,
                        `created_at_ms` INTEGER NOT NULL,
                        `completed_at_ms` INTEGER,
                        PRIMARY KEY(`import_id`),
                        FOREIGN KEY(`platform_id`) REFERENCES `platforms`(`platform_id`) ON UPDATE NO ACTION ON DELETE RESTRICT,
                        FOREIGN KEY(`category_id`) REFERENCES `virtual_categories`(`category_id`) ON UPDATE NO ACTION ON DELETE RESTRICT
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_import_jobs_platform_id` ON `import_jobs` (`platform_id`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_import_jobs_category_id` ON `import_jobs` (`category_id`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_import_jobs_content_sha256` ON `import_jobs` (`content_sha256`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_import_jobs_created_at_ms` ON `import_jobs` (`created_at_ms`)")

                val now = System.currentTimeMillis()
                db.execSQL(
                    """
                    INSERT OR IGNORE INTO `source_configs` (
                        `platform_id`, `platform_category`, `integration_method`, `website_url`,
                        `api_endpoint_url`, `auth_scheme`, `auth_header_name`, `credential_alias`,
                        `has_credentials`, `rate_limit_rpm`, `connect_timeout_sec`, `retry_limit`,
                        `check_interval_minutes`, `experimental_endpoint`, `allow_web_observation`, `updated_at_ms`
                    )
                    SELECT `platform_id`, `platform_category`, 'MANUAL_IMPORT', '', `endpoint_url`,
                           'NONE', '', 'cred_' || `platform_id`, 0, 12, 8, 3, 30, 0, 0, $now
                    FROM `platforms`
                    """.trimIndent()
                )

                db.execSQL(
                    """
                    INSERT OR IGNORE INTO `schema_migrations` (`migration_version`, `description`, `applied_at_ms`, `checksum`)
                    VALUES (3, 'Phase 2: Add source_configs, connection_test_history, observation_sessions, acquisition_task_history, source_diagnostics, import_jobs', $now, 'omega-v3-phase2-acquisition')
                    """.trimIndent()
                )
            }
        }

        val MIGRATION_3_4: Migration = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `normalized_events` (
                        `normalized_event_id` TEXT NOT NULL,
                        `platform_id` TEXT NOT NULL,
                        `category_id` TEXT NOT NULL,
                        `source_event_id` TEXT,
                        `event_name` TEXT NOT NULL,
                        `home_team_raw` TEXT NOT NULL,
                        `away_team_raw` TEXT NOT NULL,
                        `home_team_normalized` TEXT NOT NULL,
                        `away_team_normalized` TEXT NOT NULL,
                        `competition_raw` TEXT,
                        `competition_normalized` TEXT,
                        `scheduled_kickoff_ms` INTEGER,
                        `observed_at_ms` INTEGER NOT NULL,
                        `home_score` INTEGER,
                        `away_score` INTEGER,
                        `event_status_raw` TEXT,
                        `event_status_normalized` TEXT NOT NULL,
                        `acquisition_method` TEXT NOT NULL,
                        `source_reference` TEXT NOT NULL,
                        `raw_payload` TEXT NOT NULL,
                        `normalized_payload` TEXT NOT NULL,
                        `raw_payload_sha256` TEXT NOT NULL,
                        `normalized_event_checksum` TEXT NOT NULL,
                        `event_identity_key` TEXT NOT NULL,
                        `verification_status` TEXT NOT NULL,
                        `duplicate_status` TEXT NOT NULL,
                        `observation_count` INTEGER NOT NULL,
                        `latest_observation_at_ms` INTEGER NOT NULL,
                        `created_at_ms` INTEGER NOT NULL,
                        `updated_at_ms` INTEGER NOT NULL,
                        PRIMARY KEY(`normalized_event_id`),
                        FOREIGN KEY(`platform_id`) REFERENCES `platforms`(`platform_id`) ON UPDATE NO ACTION ON DELETE RESTRICT,
                        FOREIGN KEY(`category_id`) REFERENCES `virtual_categories`(`category_id`) ON UPDATE NO ACTION ON DELETE RESTRICT
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_normalized_events_platform_id` ON `normalized_events` (`platform_id`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_normalized_events_category_id` ON `normalized_events` (`category_id`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_normalized_events_source_event_id` ON `normalized_events` (`source_event_id`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_normalized_events_normalized_event_checksum` ON `normalized_events` (`normalized_event_checksum`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_normalized_events_event_identity_key` ON `normalized_events` (`event_identity_key`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_normalized_events_verification_status` ON `normalized_events` (`verification_status`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_normalized_events_observed_at_ms` ON `normalized_events` (`observed_at_ms`)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `source_event_mappings` (
                        `mapping_id` TEXT NOT NULL,
                        `normalized_event_id` TEXT NOT NULL,
                        `platform_id` TEXT NOT NULL,
                        `category_id` TEXT NOT NULL,
                        `source_event_id` TEXT,
                        `acquisition_method` TEXT NOT NULL,
                        `source_reference` TEXT NOT NULL,
                        `first_seen_at_ms` INTEGER NOT NULL,
                        `last_seen_at_ms` INTEGER NOT NULL,
                        `raw_payload_sha256` TEXT NOT NULL,
                        PRIMARY KEY(`mapping_id`),
                        FOREIGN KEY(`normalized_event_id`) REFERENCES `normalized_events`(`normalized_event_id`) ON UPDATE NO ACTION ON DELETE CASCADE,
                        FOREIGN KEY(`platform_id`) REFERENCES `platforms`(`platform_id`) ON UPDATE NO ACTION ON DELETE RESTRICT,
                        FOREIGN KEY(`category_id`) REFERENCES `virtual_categories`(`category_id`) ON UPDATE NO ACTION ON DELETE RESTRICT
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_source_event_mappings_normalized_event_id` ON `source_event_mappings` (`normalized_event_id`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_source_event_mappings_platform_id` ON `source_event_mappings` (`platform_id`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_source_event_mappings_category_id` ON `source_event_mappings` (`category_id`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_source_event_mappings_source_event_id` ON `source_event_mappings` (`source_event_id`)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `event_verification_records` (
                        `verification_id` TEXT NOT NULL,
                        `normalized_event_id` TEXT NOT NULL,
                        `previous_status` TEXT,
                        `resulting_status` TEXT NOT NULL,
                        `reasons_json` TEXT NOT NULL,
                        `reviewed_by_uid` TEXT,
                        `reviewer_role` TEXT,
                        `is_manual_override` INTEGER NOT NULL,
                        `notes` TEXT,
                        `verified_at_ms` INTEGER NOT NULL,
                        PRIMARY KEY(`verification_id`),
                        FOREIGN KEY(`normalized_event_id`) REFERENCES `normalized_events`(`normalized_event_id`) ON UPDATE NO ACTION ON DELETE CASCADE
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_event_verification_records_normalized_event_id` ON `event_verification_records` (`normalized_event_id`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_event_verification_records_resulting_status` ON `event_verification_records` (`resulting_status`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_event_verification_records_verified_at_ms` ON `event_verification_records` (`verified_at_ms`)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `event_identity_matches` (
                        `match_id` TEXT NOT NULL,
                        `primary_event_id` TEXT NOT NULL,
                        `candidate_event_id` TEXT NOT NULL,
                        `category_id` TEXT NOT NULL,
                        `confidence_score` REAL NOT NULL,
                        `match_status` TEXT NOT NULL,
                        `evidence_json` TEXT NOT NULL,
                        `reviewed_by_uid` TEXT,
                        `review_notes` TEXT,
                        `created_at_ms` INTEGER NOT NULL,
                        `reviewed_at_ms` INTEGER,
                        PRIMARY KEY(`match_id`),
                        FOREIGN KEY(`primary_event_id`) REFERENCES `normalized_events`(`normalized_event_id`) ON UPDATE NO ACTION ON DELETE CASCADE,
                        FOREIGN KEY(`candidate_event_id`) REFERENCES `normalized_events`(`normalized_event_id`) ON UPDATE NO ACTION ON DELETE CASCADE,
                        FOREIGN KEY(`category_id`) REFERENCES `virtual_categories`(`category_id`) ON UPDATE NO ACTION ON DELETE RESTRICT
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_event_identity_matches_primary_event_id` ON `event_identity_matches` (`primary_event_id`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_event_identity_matches_candidate_event_id` ON `event_identity_matches` (`candidate_event_id`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_event_identity_matches_category_id` ON `event_identity_matches` (`category_id`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_event_identity_matches_match_status` ON `event_identity_matches` (`match_status`)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `duplicate_detection_records` (
                        `duplicate_id` TEXT NOT NULL,
                        `existing_event_id` TEXT NOT NULL,
                        `incoming_platform_id` TEXT NOT NULL,
                        `incoming_category_id` TEXT NOT NULL,
                        `incoming_source_event_id` TEXT,
                        `duplicate_type` TEXT NOT NULL,
                        `incoming_checksum` TEXT NOT NULL,
                        `existing_checksum` TEXT NOT NULL,
                        `resolution_note` TEXT NOT NULL,
                        `raw_payload` TEXT NOT NULL,
                        `detected_at_ms` INTEGER NOT NULL,
                        PRIMARY KEY(`duplicate_id`),
                        FOREIGN KEY(`existing_event_id`) REFERENCES `normalized_events`(`normalized_event_id`) ON UPDATE NO ACTION ON DELETE CASCADE
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_duplicate_detection_records_existing_event_id` ON `duplicate_detection_records` (`existing_event_id`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_duplicate_detection_records_incoming_platform_id` ON `duplicate_detection_records` (`incoming_platform_id`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_duplicate_detection_records_incoming_category_id` ON `duplicate_detection_records` (`incoming_category_id`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_duplicate_detection_records_duplicate_type` ON `duplicate_detection_records` (`duplicate_type`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_duplicate_detection_records_detected_at_ms` ON `duplicate_detection_records` (`detected_at_ms`)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `event_processing_history` (
                        `processing_id` TEXT NOT NULL,
                        `platform_id` TEXT NOT NULL,
                        `category_id` TEXT,
                        `acquisition_method` TEXT NOT NULL,
                        `source_reference` TEXT NOT NULL,
                        `started_at_ms` INTEGER NOT NULL,
                        `completed_at_ms` INTEGER NOT NULL,
                        `outcome` TEXT NOT NULL,
                        `records_received` INTEGER NOT NULL,
                        `records_normalized` INTEGER NOT NULL,
                        `records_verified` INTEGER NOT NULL,
                        `records_partially_verified` INTEGER NOT NULL,
                        `records_rejected` INTEGER NOT NULL,
                        `records_duplicated` INTEGER NOT NULL,
                        `records_requiring_review` INTEGER NOT NULL,
                        `error_summary` TEXT,
                        PRIMARY KEY(`processing_id`),
                        FOREIGN KEY(`platform_id`) REFERENCES `platforms`(`platform_id`) ON UPDATE NO ACTION ON DELETE RESTRICT
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_event_processing_history_platform_id` ON `event_processing_history` (`platform_id`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_event_processing_history_started_at_ms` ON `event_processing_history` (`started_at_ms`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_event_processing_history_outcome` ON `event_processing_history` (`outcome`)")

                val now = System.currentTimeMillis()
                db.execSQL(
                    """
                    INSERT OR IGNORE INTO `schema_migrations` (`migration_version`, `description`, `applied_at_ms`, `checksum`)
                    VALUES (4, 'Phase 3: Add normalized_events, source_event_mappings, event_verification_records, event_identity_matches, duplicate_detection_records, event_processing_history', $now, 'omega-v4-phase3-normalization')
                    """.trimIndent()
                )
            }
        }

        @Volatile
        private var INSTANCE: OmegaDatabase? = null

        fun getInstance(context: Context): OmegaDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: buildDatabase(context.applicationContext).also { INSTANCE = it }
            }
        }

        /** Test-only reset to prevent file-backed Room state leaking between Robolectric tests. */
        internal fun resetForTests(context: Context) {
            synchronized(this) {
                INSTANCE?.close()
                INSTANCE = null
                context.applicationContext.deleteDatabase(DATABASE_NAME)
            }
        }

        val MIGRATION_4_5: Migration = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `historical_event_records` (
                        `historical_event_id` TEXT NOT NULL,
                        `normalized_event_id` TEXT NOT NULL,
                        `platform_id` TEXT NOT NULL,
                        `category_id` TEXT NOT NULL,
                        `source_event_id` TEXT,
                        `home_team_raw` TEXT NOT NULL,
                        `away_team_raw` TEXT NOT NULL,
                        `home_team_normalized` TEXT NOT NULL,
                        `away_team_normalized` TEXT NOT NULL,
                        `competition_raw` TEXT,
                        `competition_normalized` TEXT,
                        `scheduled_kickoff_ms` INTEGER,
                        `first_observed_at_ms` INTEGER NOT NULL,
                        `latest_observed_at_ms` INTEGER NOT NULL,
                        `home_score` INTEGER,
                        `away_score` INTEGER,
                        `event_status_raw` TEXT,
                        `event_status_normalized` TEXT NOT NULL,
                        `verification_status` TEXT NOT NULL,
                        `acquisition_method` TEXT NOT NULL,
                        `source_reference` TEXT NOT NULL,
                        `raw_payload` TEXT NOT NULL,
                        `raw_payload_sha256` TEXT NOT NULL,
                        `observation_count` INTEGER NOT NULL,
                        `archived_at_ms` INTEGER NOT NULL,
                        PRIMARY KEY(`historical_event_id`),
                        FOREIGN KEY(`platform_id`) REFERENCES `platforms`(`platform_id`) ON UPDATE NO ACTION ON DELETE RESTRICT,
                        FOREIGN KEY(`category_id`) REFERENCES `virtual_categories`(`category_id`) ON UPDATE NO ACTION ON DELETE RESTRICT
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_historical_event_records_platform_id` ON `historical_event_records` (`platform_id`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_historical_event_records_category_id` ON `historical_event_records` (`category_id`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_historical_event_records_source_event_id` ON `historical_event_records` (`source_event_id`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_historical_event_records_home_team_normalized` ON `historical_event_records` (`home_team_normalized`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_historical_event_records_away_team_normalized` ON `historical_event_records` (`away_team_normalized`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_historical_event_records_verification_status` ON `historical_event_records` (`verification_status`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_historical_event_records_scheduled_kickoff_ms` ON `historical_event_records` (`scheduled_kickoff_ms`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_historical_event_records_archived_at_ms` ON `historical_event_records` (`archived_at_ms`)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `historical_observations` (
                        `observation_id` TEXT NOT NULL,
                        `historical_event_id` TEXT NOT NULL,
                        `platform_id` TEXT NOT NULL,
                        `session_id` TEXT,
                        `observation_sequence` INTEGER NOT NULL,
                        `observed_at_ms` INTEGER NOT NULL,
                        `home_score` INTEGER,
                        `away_score` INTEGER,
                        `event_status_raw` TEXT,
                        `event_status_normalized` TEXT NOT NULL,
                        `verification_status` TEXT NOT NULL,
                        `source_reference` TEXT NOT NULL,
                        `raw_payload` TEXT NOT NULL,
                        `payload_sha256` TEXT NOT NULL,
                        `recorded_at_ms` INTEGER NOT NULL,
                        PRIMARY KEY(`observation_id`),
                        FOREIGN KEY(`historical_event_id`) REFERENCES `historical_event_records`(`historical_event_id`) ON UPDATE NO ACTION ON DELETE CASCADE,
                        FOREIGN KEY(`platform_id`) REFERENCES `platforms`(`platform_id`) ON UPDATE NO ACTION ON DELETE RESTRICT
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_historical_observations_historical_event_id` ON `historical_observations` (`historical_event_id`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_historical_observations_platform_id` ON `historical_observations` (`platform_id`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_historical_observations_observed_at_ms` ON `historical_observations` (`observed_at_ms`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_historical_observations_session_id` ON `historical_observations` (`session_id`)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `historical_corrections` (
                        `correction_id` TEXT NOT NULL,
                        `historical_event_id` TEXT NOT NULL,
                        `field_name` TEXT NOT NULL,
                        `original_value` TEXT NOT NULL,
                        `corrected_value` TEXT NOT NULL,
                        `correction_reason` TEXT NOT NULL,
                        `responsible_uid` TEXT NOT NULL,
                        `responsible_role` TEXT NOT NULL,
                        `corrected_at_ms` INTEGER NOT NULL,
                        PRIMARY KEY(`correction_id`),
                        FOREIGN KEY(`historical_event_id`) REFERENCES `historical_event_records`(`historical_event_id`) ON UPDATE NO ACTION ON DELETE CASCADE
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_historical_corrections_historical_event_id` ON `historical_corrections` (`historical_event_id`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_historical_corrections_responsible_uid` ON `historical_corrections` (`responsible_uid`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_historical_corrections_corrected_at_ms` ON `historical_corrections` (`corrected_at_ms`)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `historical_source_references` (
                        `source_ref_id` TEXT NOT NULL,
                        `historical_event_id` TEXT NOT NULL,
                        `platform_id` TEXT NOT NULL,
                        `source_event_id` TEXT,
                        `acquisition_method` TEXT NOT NULL,
                        `source_reference` TEXT NOT NULL,
                        `first_seen_at_ms` INTEGER NOT NULL,
                        `last_seen_at_ms` INTEGER NOT NULL,
                        `payload_sha256` TEXT NOT NULL,
                        PRIMARY KEY(`source_ref_id`),
                        FOREIGN KEY(`historical_event_id`) REFERENCES `historical_event_records`(`historical_event_id`) ON UPDATE NO ACTION ON DELETE CASCADE,
                        FOREIGN KEY(`platform_id`) REFERENCES `platforms`(`platform_id`) ON UPDATE NO ACTION ON DELETE RESTRICT
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_historical_source_references_historical_event_id` ON `historical_source_references` (`historical_event_id`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_historical_source_references_platform_id` ON `historical_source_references` (`platform_id`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_historical_source_references_source_event_id` ON `historical_source_references` (`source_event_id`)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `historical_integrity_reports` (
                        `report_id` TEXT NOT NULL,
                        `status` TEXT NOT NULL,
                        `total_records_checked` INTEGER NOT NULL,
                        `missing_observations_count` INTEGER NOT NULL,
                        `chronological_anomaly_count` INTEGER NOT NULL,
                        `conflicting_source_count` INTEGER NOT NULL,
                        `summary_notes` TEXT NOT NULL,
                        `generated_at_ms` INTEGER NOT NULL,
                        PRIMARY KEY(`report_id`)
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_historical_integrity_reports_generated_at_ms` ON `historical_integrity_reports` (`generated_at_ms`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_historical_integrity_reports_status` ON `historical_integrity_reports` (`status`)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `historical_export_jobs` (
                        `job_id` TEXT NOT NULL,
                        `export_format` TEXT NOT NULL,
                        `filter_platform` TEXT,
                        `filter_category` TEXT,
                        `start_date_ms` INTEGER,
                        `end_date_ms` INTEGER,
                        `job_status` TEXT NOT NULL,
                        `records_exported` INTEGER NOT NULL,
                        `file_path_or_summary` TEXT NOT NULL,
                        `created_at_ms` INTEGER NOT NULL,
                        PRIMARY KEY(`job_id`)
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_historical_export_jobs_created_at_ms` ON `historical_export_jobs` (`created_at_ms`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_historical_export_jobs_job_status` ON `historical_export_jobs` (`job_status`)")

                val now = System.currentTimeMillis()
                db.execSQL(
                    """
                    INSERT OR IGNORE INTO `schema_migrations` (`migration_version`, `description`, `applied_at_ms`, `checksum`)
                    VALUES (5, 'Phase 4: Add historical vault tables for events, observations, corrections, source references, integrity reports, and export jobs', $now, 'omega-v5-phase4-historical-vault')
                    """.trimIndent()
                )
            }
        }

        val MIGRATION_5_6: Migration = object : Migration(5, 6) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `pattern_discoveries` (
                        `pattern_id` TEXT NOT NULL,
                        `pattern_name` TEXT NOT NULL,
                        `pattern_category` TEXT NOT NULL,
                        `platform_scope` TEXT NOT NULL,
                        `category_id` TEXT NOT NULL,
                        `sample_size` INTEGER NOT NULL,
                        `occurrences_count` INTEGER NOT NULL,
                        `frequency_percentage` REAL NOT NULL,
                        `date_range_start_ms` INTEGER,
                        `date_range_end_ms` INTEGER,
                        `discovered_at_ms` INTEGER NOT NULL,
                        `source_coverage` TEXT NOT NULL,
                        `verification_coverage` TEXT NOT NULL,
                        `confidence_classification` TEXT NOT NULL,
                        `supporting_evidence_json` TEXT NOT NULL,
                        `known_limitations` TEXT NOT NULL,
                        `dataset_version` TEXT NOT NULL,
                        `analysis_config_json` TEXT NOT NULL,
                        `execution_id` TEXT NOT NULL,
                        PRIMARY KEY(`pattern_id`)
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_pattern_discoveries_pattern_category` ON `pattern_discoveries` (`pattern_category`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_pattern_discoveries_platform_scope` ON `pattern_discoveries` (`platform_scope`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_pattern_discoveries_category_id` ON `pattern_discoveries` (`category_id`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_pattern_discoveries_confidence_classification` ON `pattern_discoveries` (`confidence_classification`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_pattern_discoveries_discovered_at_ms` ON `pattern_discoveries` (`discovered_at_ms`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_pattern_discoveries_execution_id` ON `pattern_discoveries` (`execution_id`)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `pattern_observations` (
                        `pattern_obs_id` TEXT NOT NULL,
                        `pattern_id` TEXT NOT NULL,
                        `historical_event_id` TEXT NOT NULL,
                        `platform_id` TEXT NOT NULL,
                        `category_id` TEXT NOT NULL,
                        `observation_role` TEXT NOT NULL,
                        `observed_scoreline` TEXT NOT NULL,
                        `observed_at_ms` INTEGER NOT NULL,
                        `recorded_at_ms` INTEGER NOT NULL,
                        PRIMARY KEY(`pattern_obs_id`),
                        FOREIGN KEY(`pattern_id`) REFERENCES `pattern_discoveries`(`pattern_id`) ON UPDATE NO ACTION ON DELETE CASCADE
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_pattern_observations_pattern_id` ON `pattern_observations` (`pattern_id`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_pattern_observations_historical_event_id` ON `pattern_observations` (`historical_event_id`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_pattern_observations_observed_at_ms` ON `pattern_observations` (`observed_at_ms`)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `pattern_evidence` (
                        `evidence_id` TEXT NOT NULL,
                        `pattern_id` TEXT NOT NULL,
                        `evidence_type` TEXT NOT NULL,
                        `evidence_key` TEXT NOT NULL,
                        `evidence_value` TEXT NOT NULL,
                        `source_ref` TEXT NOT NULL,
                        `created_at_ms` INTEGER NOT NULL,
                        PRIMARY KEY(`evidence_id`),
                        FOREIGN KEY(`pattern_id`) REFERENCES `pattern_discoveries`(`pattern_id`) ON UPDATE NO ACTION ON DELETE CASCADE
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_pattern_evidence_pattern_id` ON `pattern_evidence` (`pattern_id`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_pattern_evidence_evidence_type` ON `pattern_evidence` (`evidence_type`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_pattern_evidence_created_at_ms` ON `pattern_evidence` (`created_at_ms`)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `team_intelligence_profiles` (
                        `profile_id` TEXT NOT NULL,
                        `platform_id` TEXT NOT NULL,
                        `category_id` TEXT NOT NULL,
                        `team_normalized` TEXT NOT NULL,
                        `team_display_name` TEXT NOT NULL,
                        `total_events_recorded` INTEGER NOT NULL,
                        `home_appearances` INTEGER NOT NULL,
                        `away_appearances` INTEGER NOT NULL,
                        `wins` INTEGER NOT NULL,
                        `draws` INTEGER NOT NULL,
                        `losses` INTEGER NOT NULL,
                        `goals_scored` INTEGER NOT NULL,
                        `goals_conceded` INTEGER NOT NULL,
                        `average_goals_scored` REAL NOT NULL,
                        `average_goals_conceded` REAL NOT NULL,
                        `most_common_scorelines_json` TEXT NOT NULL,
                        `scoring_frequency_percentage` REAL NOT NULL,
                        `conceding_frequency_percentage` REAL NOT NULL,
                        `recent_results_json` TEXT NOT NULL,
                        `data_coverage_summary` TEXT NOT NULL,
                        `reliability_rating` TEXT NOT NULL,
                        `last_calculated_at_ms` INTEGER NOT NULL,
                        PRIMARY KEY(`profile_id`)
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_team_intelligence_profiles_platform_id` ON `team_intelligence_profiles` (`platform_id`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_team_intelligence_profiles_category_id` ON `team_intelligence_profiles` (`category_id`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_team_intelligence_profiles_team_normalized` ON `team_intelligence_profiles` (`team_normalized`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_team_intelligence_profiles_reliability_rating` ON `team_intelligence_profiles` (`reliability_rating`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_team_intelligence_profiles_last_calculated_at_ms` ON `team_intelligence_profiles` (`last_calculated_at_ms`)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `head_to_head_summaries` (
                        `h2h_id` TEXT NOT NULL,
                        `platform_id` TEXT NOT NULL,
                        `category_id` TEXT NOT NULL,
                        `team_a_normalized` TEXT NOT NULL,
                        `team_b_normalized` TEXT NOT NULL,
                        `total_meetings` INTEGER NOT NULL,
                        `team_a_wins` INTEGER NOT NULL,
                        `team_b_wins` INTEGER NOT NULL,
                        `draws` INTEGER NOT NULL,
                        `team_a_goals` INTEGER NOT NULL,
                        `team_b_goals` INTEGER NOT NULL,
                        `common_scorelines_json` TEXT NOT NULL,
                        `total_goals_distribution_json` TEXT NOT NULL,
                        `recent_meetings_json` TEXT NOT NULL,
                        `observation_coverage` TEXT NOT NULL,
                        `last_calculated_at_ms` INTEGER NOT NULL,
                        PRIMARY KEY(`h2h_id`)
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_head_to_head_summaries_platform_id` ON `head_to_head_summaries` (`platform_id`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_head_to_head_summaries_category_id` ON `head_to_head_summaries` (`category_id`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_head_to_head_summaries_team_a_normalized` ON `head_to_head_summaries` (`team_a_normalized`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_head_to_head_summaries_team_b_normalized` ON `head_to_head_summaries` (`team_b_normalized`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_head_to_head_summaries_last_calculated_at_ms` ON `head_to_head_summaries` (`last_calculated_at_ms`)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `sequence_discoveries` (
                        `sequence_id` TEXT NOT NULL,
                        `sequence_name` TEXT NOT NULL,
                        `sequence_type` TEXT NOT NULL,
                        `platform_id` TEXT NOT NULL,
                        `category_id` TEXT NOT NULL,
                        `team_normalized` TEXT,
                        `sequence_length` INTEGER NOT NULL,
                        `occurrences_count` INTEGER NOT NULL,
                        `sample_size` INTEGER NOT NULL,
                        `date_range_start_ms` INTEGER,
                        `date_range_end_ms` INTEGER,
                        `event_ids_json` TEXT NOT NULL,
                        `non_predictive_disclaimer` TEXT NOT NULL,
                        `discovered_at_ms` INTEGER NOT NULL,
                        PRIMARY KEY(`sequence_id`)
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_sequence_discoveries_sequence_type` ON `sequence_discoveries` (`sequence_type`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_sequence_discoveries_platform_id` ON `sequence_discoveries` (`platform_id`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_sequence_discoveries_category_id` ON `sequence_discoveries` (`category_id`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_sequence_discoveries_team_normalized` ON `sequence_discoveries` (`team_normalized`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_sequence_discoveries_discovered_at_ms` ON `sequence_discoveries` (`discovered_at_ms`)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `anomaly_records` (
                        `anomaly_id` TEXT NOT NULL,
                        `anomaly_type` TEXT NOT NULL,
                        `platform_id` TEXT NOT NULL,
                        `category_id` TEXT NOT NULL,
                        `event_id` TEXT,
                        `detection_rule` TEXT NOT NULL,
                        `severity` TEXT NOT NULL,
                        `observed_value` TEXT NOT NULL,
                        `baseline_expectation` TEXT NOT NULL,
                        `details_json` TEXT NOT NULL,
                        `detected_at_ms` INTEGER NOT NULL,
                        PRIMARY KEY(`anomaly_id`)
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_anomaly_records_anomaly_type` ON `anomaly_records` (`anomaly_type`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_anomaly_records_platform_id` ON `anomaly_records` (`platform_id`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_anomaly_records_category_id` ON `anomaly_records` (`category_id`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_anomaly_records_severity` ON `anomaly_records` (`severity`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_anomaly_records_detected_at_ms` ON `anomaly_records` (`detected_at_ms`)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `analysis_execution_history` (
                        `execution_id` TEXT NOT NULL,
                        `scope_type` TEXT NOT NULL,
                        `platform_filter` TEXT,
                        `category_filter` TEXT,
                        `records_examined` INTEGER NOT NULL,
                        `records_eligible` INTEGER NOT NULL,
                        `records_excluded` INTEGER NOT NULL,
                        `exclusion_breakdown_json` TEXT NOT NULL,
                        `patterns_generated` INTEGER NOT NULL,
                        `teams_analysed` INTEGER NOT NULL,
                        `sequences_found` INTEGER NOT NULL,
                        `anomalies_flagged` INTEGER NOT NULL,
                        `duration_ms` INTEGER NOT NULL,
                        `execution_status` TEXT NOT NULL,
                        `error_message` TEXT,
                        `analysis_config_json` TEXT NOT NULL,
                        `started_at_ms` INTEGER NOT NULL,
                        `completed_at_ms` INTEGER NOT NULL,
                        PRIMARY KEY(`execution_id`)
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_analysis_execution_history_scope_type` ON `analysis_execution_history` (`scope_type`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_analysis_execution_history_started_at_ms` ON `analysis_execution_history` (`started_at_ms`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_analysis_execution_history_execution_status` ON `analysis_execution_history` (`execution_status`)")

                val now = System.currentTimeMillis()
                db.execSQL(
                    """
                    INSERT OR IGNORE INTO `schema_migrations` (`migration_version`, `description`, `applied_at_ms`, `checksum`)
                    VALUES (6, 'Phase 5: Add pattern discoveries, team intelligence profiles, head to head summaries, sequence discoveries, anomaly records, and analysis execution history', $now, 'omega-v6-phase5-pattern-intelligence')
                    """.trimIndent()
                )
            }
        }

        val MIGRATION_6_7: Migration = object : Migration(6, 7) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `statistical_analysis_configs` (
                        `config_id` TEXT NOT NULL,
                        `config_version` TEXT NOT NULL,
                        `dataset_fingerprint` TEXT NOT NULL,
                        `prior_label` TEXT NOT NULL,
                        `prior_alpha` REAL NOT NULL,
                        `prior_beta` REAL NOT NULL,
                        `rolling_window_size` INTEGER NOT NULL,
                        `z_score_threshold` REAL NOT NULL,
                        `iqr_multiplier` REAL NOT NULL,
                        `min_low_reliability_sample` INTEGER NOT NULL,
                        `min_moderate_reliability_sample` INTEGER NOT NULL,
                        `min_high_reliability_sample` INTEGER NOT NULL,
                        `default_monte_carlo_runs` INTEGER NOT NULL,
                        `full_config_json` TEXT NOT NULL,
                        `created_at_ms` INTEGER NOT NULL,
                        PRIMARY KEY(`config_id`)
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_statistical_analysis_configs_dataset_fingerprint` ON `statistical_analysis_configs` (`dataset_fingerprint`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_statistical_analysis_configs_created_at_ms` ON `statistical_analysis_configs` (`created_at_ms`)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `statistical_analysis_executions` (
                        `execution_id` TEXT NOT NULL,
                        `config_id` TEXT NOT NULL,
                        `scope_type` TEXT NOT NULL,
                        `platform_filter` TEXT,
                        `category_filter` TEXT,
                        `start_date_ms` INTEGER,
                        `end_date_ms` INTEGER,
                        `records_examined` INTEGER NOT NULL,
                        `records_eligible` INTEGER NOT NULL,
                        `records_excluded` INTEGER NOT NULL,
                        `exclusion_breakdown_json` TEXT NOT NULL,
                        `reliability_rating` TEXT NOT NULL,
                        `distributions_computed` INTEGER NOT NULL,
                        `bayesian_results_computed` INTEGER NOT NULL,
                        `temporal_results_computed` INTEGER NOT NULL,
                        `transition_results_computed` INTEGER NOT NULL,
                        `anomalies_flagged` INTEGER NOT NULL,
                        `actor_uid` TEXT NOT NULL,
                        `actor_role` TEXT NOT NULL,
                        `execution_status` TEXT NOT NULL,
                        `error_message` TEXT,
                        `duration_ms` INTEGER NOT NULL,
                        `started_at_ms` INTEGER NOT NULL,
                        `completed_at_ms` INTEGER NOT NULL,
                        PRIMARY KEY(`execution_id`),
                        FOREIGN KEY(`config_id`) REFERENCES `statistical_analysis_configs`(`config_id`) ON UPDATE NO ACTION ON DELETE RESTRICT
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_statistical_analysis_executions_config_id` ON `statistical_analysis_executions` (`config_id`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_statistical_analysis_executions_scope_type` ON `statistical_analysis_executions` (`scope_type`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_statistical_analysis_executions_execution_status` ON `statistical_analysis_executions` (`execution_status`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_statistical_analysis_executions_started_at_ms` ON `statistical_analysis_executions` (`started_at_ms`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_statistical_analysis_executions_reliability_rating` ON `statistical_analysis_executions` (`reliability_rating`)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `statistical_result_summaries` (
                        `summary_id` TEXT NOT NULL,
                        `execution_id` TEXT NOT NULL,
                        `platform_scope` TEXT NOT NULL,
                        `category_id` TEXT NOT NULL,
                        `eligible_count` INTEGER NOT NULL,
                        `excluded_count` INTEGER NOT NULL,
                        `missing_data_rate_pct` REAL NOT NULL,
                        `source_composition_json` TEXT NOT NULL,
                        `time_coverage_start_ms` INTEGER,
                        `time_coverage_end_ms` INTEGER,
                        `duplicate_excluded_count` INTEGER NOT NULL,
                        `conflicting_excluded_count` INTEGER NOT NULL,
                        `reliability_rating` TEXT NOT NULL,
                        `reliability_rationale` TEXT NOT NULL,
                        `uncertainty_summary` TEXT NOT NULL,
                        `known_limitations` TEXT NOT NULL,
                        `computed_at_ms` INTEGER NOT NULL,
                        PRIMARY KEY(`summary_id`),
                        FOREIGN KEY(`execution_id`) REFERENCES `statistical_analysis_executions`(`execution_id`) ON UPDATE NO ACTION ON DELETE CASCADE
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_statistical_result_summaries_execution_id` ON `statistical_result_summaries` (`execution_id`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_statistical_result_summaries_platform_scope` ON `statistical_result_summaries` (`platform_scope`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_statistical_result_summaries_category_id` ON `statistical_result_summaries` (`category_id`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_statistical_result_summaries_reliability_rating` ON `statistical_result_summaries` (`reliability_rating`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_statistical_result_summaries_computed_at_ms` ON `statistical_result_summaries` (`computed_at_ms`)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `statistical_distributions` (
                        `distribution_id` TEXT NOT NULL,
                        `execution_id` TEXT NOT NULL,
                        `platform_scope` TEXT NOT NULL,
                        `category_id` TEXT NOT NULL,
                        `metric_name` TEXT NOT NULL,
                        `sample_size` INTEGER NOT NULL,
                        `mean_value` REAL NOT NULL,
                        `median_value` REAL NOT NULL,
                        `mode_label` TEXT NOT NULL,
                        `variance_value` REAL NOT NULL,
                        `std_dev_value` REAL NOT NULL,
                        `q1_value` REAL NOT NULL,
                        `q3_value` REAL NOT NULL,
                        `iqr_value` REAL NOT NULL,
                        `min_value` REAL NOT NULL,
                        `max_value` REAL NOT NULL,
                        `percentiles_json` TEXT NOT NULL,
                        `frequency_map_json` TEXT NOT NULL,
                        `reliability_rating` TEXT NOT NULL,
                        `assumptions_note` TEXT NOT NULL,
                        `computed_at_ms` INTEGER NOT NULL,
                        PRIMARY KEY(`distribution_id`),
                        FOREIGN KEY(`execution_id`) REFERENCES `statistical_analysis_executions`(`execution_id`) ON UPDATE NO ACTION ON DELETE CASCADE
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_statistical_distributions_execution_id` ON `statistical_distributions` (`execution_id`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_statistical_distributions_platform_scope` ON `statistical_distributions` (`platform_scope`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_statistical_distributions_category_id` ON `statistical_distributions` (`category_id`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_statistical_distributions_metric_name` ON `statistical_distributions` (`metric_name`)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `bayesian_analysis_results` (
                        `bayesian_id` TEXT NOT NULL,
                        `execution_id` TEXT NOT NULL,
                        `platform_scope` TEXT NOT NULL,
                        `category_id` TEXT NOT NULL,
                        `event_outcome_key` TEXT NOT NULL,
                        `observed_successes` INTEGER NOT NULL,
                        `sample_size` INTEGER NOT NULL,
                        `observed_frequency` REAL NOT NULL,
                        `prior_label` TEXT NOT NULL,
                        `prior_alpha` REAL NOT NULL,
                        `prior_beta` REAL NOT NULL,
                        `posterior_alpha` REAL NOT NULL,
                        `posterior_beta` REAL NOT NULL,
                        `posterior_mean` REAL NOT NULL,
                        `posterior_std_dev` REAL NOT NULL,
                        `ci_95_low` REAL NOT NULL,
                        `ci_95_high` REAL NOT NULL,
                        `sensitivity_json` TEXT NOT NULL,
                        `reliability_rating` TEXT NOT NULL,
                        `disclaimer` TEXT NOT NULL,
                        `computed_at_ms` INTEGER NOT NULL,
                        PRIMARY KEY(`bayesian_id`),
                        FOREIGN KEY(`execution_id`) REFERENCES `statistical_analysis_executions`(`execution_id`) ON UPDATE NO ACTION ON DELETE CASCADE
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_bayesian_analysis_results_execution_id` ON `bayesian_analysis_results` (`execution_id`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_bayesian_analysis_results_platform_scope` ON `bayesian_analysis_results` (`platform_scope`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_bayesian_analysis_results_category_id` ON `bayesian_analysis_results` (`category_id`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_bayesian_analysis_results_event_outcome_key` ON `bayesian_analysis_results` (`event_outcome_key`)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `temporal_analysis_results` (
                        `temporal_id` TEXT NOT NULL,
                        `execution_id` TEXT NOT NULL,
                        `platform_scope` TEXT NOT NULL,
                        `category_id` TEXT NOT NULL,
                        `timestamp_basis` TEXT NOT NULL,
                        `event_time_count` INTEGER NOT NULL,
                        `observation_substitute_count` INTEGER NOT NULL,
                        `sample_size` INTEGER NOT NULL,
                        `window_size` INTEGER NOT NULL,
                        `trend_slope_per_event` REAL NOT NULL,
                        `volatility_std_dev` REAL NOT NULL,
                        `rolling_averages_json` TEXT NOT NULL,
                        `period_distributions_json` TEXT NOT NULL,
                        `change_points_json` TEXT NOT NULL,
                        `leakage_guard_note` TEXT NOT NULL,
                        `reliability_rating` TEXT NOT NULL,
                        `computed_at_ms` INTEGER NOT NULL,
                        PRIMARY KEY(`temporal_id`),
                        FOREIGN KEY(`execution_id`) REFERENCES `statistical_analysis_executions`(`execution_id`) ON UPDATE NO ACTION ON DELETE CASCADE
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_temporal_analysis_results_execution_id` ON `temporal_analysis_results` (`execution_id`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_temporal_analysis_results_platform_scope` ON `temporal_analysis_results` (`platform_scope`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_temporal_analysis_results_category_id` ON `temporal_analysis_results` (`category_id`)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `transition_analysis_results` (
                        `transition_id` TEXT NOT NULL,
                        `execution_id` TEXT NOT NULL,
                        `platform_scope` TEXT NOT NULL,
                        `category_id` TEXT NOT NULL,
                        `transition_domain` TEXT NOT NULL,
                        `transition_count` INTEGER NOT NULL,
                        `state_labels_json` TEXT NOT NULL,
                        `counts_matrix_json` TEXT NOT NULL,
                        `probability_matrix_json` TEXT NOT NULL,
                        `conditional_frequencies_json` TEXT NOT NULL,
                        `markov_stationary_json` TEXT,
                        `split_half_stability_tv` REAL,
                        `reliability_rating` TEXT NOT NULL,
                        `non_predictive_disclaimer` TEXT NOT NULL,
                        `computed_at_ms` INTEGER NOT NULL,
                        PRIMARY KEY(`transition_id`),
                        FOREIGN KEY(`execution_id`) REFERENCES `statistical_analysis_executions`(`execution_id`) ON UPDATE NO ACTION ON DELETE CASCADE
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_transition_analysis_results_execution_id` ON `transition_analysis_results` (`execution_id`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_transition_analysis_results_platform_scope` ON `transition_analysis_results` (`platform_scope`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_transition_analysis_results_category_id` ON `transition_analysis_results` (`category_id`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_transition_analysis_results_transition_domain` ON `transition_analysis_results` (`transition_domain`)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `statistical_anomaly_results` (
                        `stat_anomaly_id` TEXT NOT NULL,
                        `execution_id` TEXT NOT NULL,
                        `platform_scope` TEXT NOT NULL,
                        `category_id` TEXT NOT NULL,
                        `event_id` TEXT,
                        `detection_method` TEXT NOT NULL,
                        `metric_name` TEXT NOT NULL,
                        `baseline_description` TEXT NOT NULL,
                        `observed_value` TEXT NOT NULL,
                        `threshold_description` TEXT NOT NULL,
                        `statistic_value` REAL NOT NULL,
                        `sample_size` INTEGER NOT NULL,
                        `severity` TEXT NOT NULL,
                        `limitation_note` TEXT NOT NULL,
                        `detected_at_ms` INTEGER NOT NULL,
                        PRIMARY KEY(`stat_anomaly_id`),
                        FOREIGN KEY(`execution_id`) REFERENCES `statistical_analysis_executions`(`execution_id`) ON UPDATE NO ACTION ON DELETE CASCADE
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_statistical_anomaly_results_execution_id` ON `statistical_anomaly_results` (`execution_id`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_statistical_anomaly_results_platform_scope` ON `statistical_anomaly_results` (`platform_scope`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_statistical_anomaly_results_category_id` ON `statistical_anomaly_results` (`category_id`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_statistical_anomaly_results_detection_method` ON `statistical_anomaly_results` (`detection_method`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_statistical_anomaly_results_severity` ON `statistical_anomaly_results` (`severity`)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `monte_carlo_simulations` (
                        `simulation_id` TEXT NOT NULL,
                        `execution_id` TEXT,
                        `platform_scope` TEXT NOT NULL,
                        `category_id` TEXT NOT NULL,
                        `random_seed` INTEGER NOT NULL,
                        `simulation_count` INTEGER NOT NULL,
                        `observed_sample_size` INTEGER NOT NULL,
                        `dataset_fingerprint` TEXT NOT NULL,
                        `assumptions_json` TEXT NOT NULL,
                        `observed_mean_total_goals` REAL NOT NULL,
                        `simulated_mean_total_goals` REAL NOT NULL,
                        `simulated_median_total_goals` REAL NOT NULL,
                        `simulated_std_dev_goals` REAL NOT NULL,
                        `mean_goals_ci95_low` REAL NOT NULL,
                        `mean_goals_ci95_high` REAL NOT NULL,
                        `outcome_comparison_json` TEXT NOT NULL,
                        `simulated_scoreline_probs_json` TEXT NOT NULL,
                        `simulation_label` TEXT NOT NULL,
                        `reliability_rating` TEXT NOT NULL,
                        `disclaimer` TEXT NOT NULL,
                        `executed_by_uid` TEXT NOT NULL,
                        `executed_at_ms` INTEGER NOT NULL,
                        PRIMARY KEY(`simulation_id`)
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_monte_carlo_simulations_platform_scope` ON `monte_carlo_simulations` (`platform_scope`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_monte_carlo_simulations_category_id` ON `monte_carlo_simulations` (`category_id`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_monte_carlo_simulations_random_seed` ON `monte_carlo_simulations` (`random_seed`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_monte_carlo_simulations_executed_at_ms` ON `monte_carlo_simulations` (`executed_at_ms`)")

                val now = System.currentTimeMillis()
                db.execSQL(
                    """
                    INSERT OR IGNORE INTO `schema_migrations` (`migration_version`, `description`, `applied_at_ms`, `checksum`)
                    VALUES (7, 'Phase 6: Add advanced statistical intelligence tables (configs, executions, summaries, distributions, Bayesian, temporal, transitions, anomalies, Monte Carlo)', $now, 'omega-v7-phase6-statistical-intelligence')
                    """.trimIndent()
                )
            }
        }

        val MIGRATION_7_8: Migration = object : Migration(7, 8) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `command_execution_records` (
                        `execution_id` TEXT NOT NULL,
                        `original_command` TEXT NOT NULL,
                        `normalized_command` TEXT NOT NULL,
                        `operation_type` TEXT NOT NULL,
                        `risk_level` TEXT NOT NULL,
                        `required_role` TEXT NOT NULL,
                        `extracted_params_json` TEXT NOT NULL,
                        `target_platform` TEXT NOT NULL,
                        `target_category` TEXT NOT NULL,
                        `target_timeframe` TEXT NOT NULL,
                        `responsible_uid` TEXT NOT NULL,
                        `responsible_role` TEXT NOT NULL,
                        `execution_status` TEXT NOT NULL,
                        `job_id` TEXT,
                        `confirmation_id` TEXT,
                        `result_summary` TEXT NOT NULL,
                        `error_details` TEXT,
                        `limitations` TEXT NOT NULL,
                        `source_references` TEXT NOT NULL,
                        `dataset_fingerprint` TEXT,
                        `duration_ms` INTEGER NOT NULL,
                        `audit_ref` TEXT NOT NULL,
                        `created_at_ms` INTEGER NOT NULL,
                        `completed_at_ms` INTEGER,
                        PRIMARY KEY(`execution_id`)
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_command_execution_records_responsible_uid` ON `command_execution_records` (`responsible_uid`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_command_execution_records_operation_type` ON `command_execution_records` (`operation_type`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_command_execution_records_execution_status` ON `command_execution_records` (`execution_status`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_command_execution_records_risk_level` ON `command_execution_records` (`risk_level`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_command_execution_records_created_at_ms` ON `command_execution_records` (`created_at_ms`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_command_execution_records_job_id` ON `command_execution_records` (`job_id`)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `job_executions` (
                        `job_id` TEXT NOT NULL,
                        `execution_id` TEXT,
                        `schedule_id` TEXT,
                        `work_request_id` TEXT,
                        `unique_work_name` TEXT NOT NULL,
                        `original_command` TEXT NOT NULL,
                        `normalized_command` TEXT NOT NULL,
                        `responsible_uid` TEXT NOT NULL,
                        `responsible_role` TEXT NOT NULL,
                        `operation_type` TEXT NOT NULL,
                        `risk_level` TEXT NOT NULL,
                        `params_json` TEXT NOT NULL,
                        `target_platform` TEXT NOT NULL,
                        `target_category` TEXT NOT NULL,
                        `dedup_key` TEXT NOT NULL,
                        `current_status` TEXT NOT NULL,
                        `progress_percent` INTEGER NOT NULL,
                        `progress_label` TEXT NOT NULL,
                        `result_summary` TEXT,
                        `error_details` TEXT,
                        `retry_count` INTEGER NOT NULL,
                        `max_retries` INTEGER NOT NULL,
                        `next_retry_at_ms` INTEGER,
                        `audit_ref` TEXT NOT NULL,
                        `created_at_ms` INTEGER NOT NULL,
                        `started_at_ms` INTEGER,
                        `completed_at_ms` INTEGER,
                        `updated_at_ms` INTEGER NOT NULL,
                        PRIMARY KEY(`job_id`)
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_job_executions_current_status` ON `job_executions` (`current_status`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_job_executions_operation_type` ON `job_executions` (`operation_type`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_job_executions_responsible_uid` ON `job_executions` (`responsible_uid`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_job_executions_schedule_id` ON `job_executions` (`schedule_id`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_job_executions_dedup_key` ON `job_executions` (`dedup_key`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_job_executions_created_at_ms` ON `job_executions` (`created_at_ms`)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `operational_schedules` (
                        `schedule_id` TEXT NOT NULL,
                        `name` TEXT NOT NULL,
                        `operation_type` TEXT NOT NULL,
                        `target_platform` TEXT NOT NULL,
                        `target_category` TEXT NOT NULL,
                        `params_json` TEXT NOT NULL,
                        `frequency_minutes` INTEGER NOT NULL,
                        `timezone_id` TEXT NOT NULL,
                        `is_enabled` INTEGER NOT NULL,
                        `retry_limit` INTEGER NOT NULL,
                        `backoff_seconds` INTEGER NOT NULL,
                        `work_request_id` TEXT,
                        `unique_work_name` TEXT NOT NULL,
                        `last_execution_at_ms` INTEGER,
                        `last_execution_status` TEXT,
                        `last_error` TEXT,
                        `next_execution_at_ms` INTEGER,
                        `failure_count` INTEGER NOT NULL,
                        `consecutive_failures` INTEGER NOT NULL,
                        `created_by_uid` TEXT NOT NULL,
                        `created_by_role` TEXT NOT NULL,
                        `created_at_ms` INTEGER NOT NULL,
                        `updated_at_ms` INTEGER NOT NULL,
                        PRIMARY KEY(`schedule_id`)
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_operational_schedules_operation_type` ON `operational_schedules` (`operation_type`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_operational_schedules_is_enabled` ON `operational_schedules` (`is_enabled`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_operational_schedules_target_platform` ON `operational_schedules` (`target_platform`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_operational_schedules_next_execution_at_ms` ON `operational_schedules` (`next_execution_at_ms`)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `job_state_transitions` (
                        `transition_id` TEXT NOT NULL,
                        `job_id` TEXT NOT NULL,
                        `from_state` TEXT,
                        `to_state` TEXT NOT NULL,
                        `reason` TEXT NOT NULL,
                        `actor_uid` TEXT NOT NULL,
                        `actor_role` TEXT NOT NULL,
                        `transitioned_at_ms` INTEGER NOT NULL,
                        PRIMARY KEY(`transition_id`)
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_job_state_transitions_job_id` ON `job_state_transitions` (`job_id`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_job_state_transitions_to_state` ON `job_state_transitions` (`to_state`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_job_state_transitions_transitioned_at_ms` ON `job_state_transitions` (`transitioned_at_ms`)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `command_confirmations` (
                        `confirmation_id` TEXT NOT NULL,
                        `execution_id` TEXT NOT NULL,
                        `operation_type` TEXT NOT NULL,
                        `risk_level` TEXT NOT NULL,
                        `original_command` TEXT NOT NULL,
                        `normalized_command` TEXT NOT NULL,
                        `params_json` TEXT NOT NULL,
                        `target_platform` TEXT NOT NULL,
                        `target_category` TEXT NOT NULL,
                        `impact_summary` TEXT NOT NULL,
                        `status` TEXT NOT NULL,
                        `requested_by_uid` TEXT NOT NULL,
                        `requested_by_role` TEXT NOT NULL,
                        `decided_by_uid` TEXT,
                        `decided_by_role` TEXT,
                        `decision_notes` TEXT,
                        `requested_at_ms` INTEGER NOT NULL,
                        `decided_at_ms` INTEGER,
                        `expires_at_ms` INTEGER NOT NULL,
                        PRIMARY KEY(`confirmation_id`)
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_command_confirmations_execution_id` ON `command_confirmations` (`execution_id`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_command_confirmations_status` ON `command_confirmations` (`status`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_command_confirmations_requested_by_uid` ON `command_confirmations` (`requested_by_uid`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_command_confirmations_requested_at_ms` ON `command_confirmations` (`requested_at_ms`)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `operational_notifications` (
                        `notification_id` TEXT NOT NULL,
                        `dedup_key` TEXT NOT NULL,
                        `event_type` TEXT NOT NULL,
                        `severity` TEXT NOT NULL,
                        `title` TEXT NOT NULL,
                        `message` TEXT NOT NULL,
                        `related_job_id` TEXT,
                        `related_schedule_id` TEXT,
                        `platform_id` TEXT,
                        `is_read` INTEGER NOT NULL,
                        `is_dismissed` INTEGER NOT NULL,
                        `occurrence_count` INTEGER NOT NULL,
                        `created_at_ms` INTEGER NOT NULL,
                        `last_occurred_at_ms` INTEGER NOT NULL,
                        PRIMARY KEY(`notification_id`)
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_operational_notifications_dedup_key` ON `operational_notifications` (`dedup_key`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_operational_notifications_event_type` ON `operational_notifications` (`event_type`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_operational_notifications_is_dismissed` ON `operational_notifications` (`is_dismissed`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_operational_notifications_is_read` ON `operational_notifications` (`is_read`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_operational_notifications_last_occurred_at_ms` ON `operational_notifications` (`last_occurred_at_ms`)")

                val now = System.currentTimeMillis()
                db.execSQL(
                    """
                    INSERT OR IGNORE INTO `schema_migrations` (`migration_version`, `description`, `applied_at_ms`, `checksum`)
                    VALUES (8, 'Phase 7: Add command_execution_records, job_executions, operational_schedules, job_state_transitions, command_confirmations, and operational_notifications', $now, 'omega-v8-phase7-command-operations')
                    """.trimIndent()
                )
            }
        }

        val MIGRATION_8_9: Migration = object : Migration(8, 9) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `cross_platform_event_identities` (
                        `identity_id` TEXT NOT NULL,
                        `category_id` TEXT NOT NULL,
                        `canonical_label` TEXT NOT NULL,
                        `home_team_normalized` TEXT NOT NULL,
                        `away_team_normalized` TEXT NOT NULL,
                        `reference_event_time_ms` INTEGER,
                        `identity_status` TEXT NOT NULL,
                        `platforms_csv` TEXT NOT NULL,
                        `linked_event_count` INTEGER NOT NULL,
                        `approved_by_uid` TEXT NOT NULL,
                        `approved_by_role` TEXT NOT NULL,
                        `approval_reason` TEXT NOT NULL,
                        `created_at_ms` INTEGER NOT NULL,
                        `updated_at_ms` INTEGER NOT NULL,
                        PRIMARY KEY(`identity_id`),
                        FOREIGN KEY(`category_id`) REFERENCES `virtual_categories`(`category_id`) ON UPDATE NO ACTION ON DELETE RESTRICT
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_cross_platform_event_identities_category_id` ON `cross_platform_event_identities` (`category_id`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_cross_platform_event_identities_identity_status` ON `cross_platform_event_identities` (`identity_status`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_cross_platform_event_identities_created_at_ms` ON `cross_platform_event_identities` (`created_at_ms`)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `cross_platform_match_candidates` (
                        `candidate_id` TEXT NOT NULL,
                        `pair_key` TEXT NOT NULL,
                        `category_id` TEXT NOT NULL,
                        `platform_a_id` TEXT NOT NULL,
                        `platform_b_id` TEXT NOT NULL,
                        `event_a_id` TEXT NOT NULL,
                        `event_b_id` TEXT NOT NULL,
                        `source_event_a_id` TEXT,
                        `source_event_b_id` TEXT,
                        `event_a_label` TEXT NOT NULL,
                        `event_b_label` TEXT NOT NULL,
                        `match_classification` TEXT NOT NULL,
                        `confidence_score` REAL NOT NULL,
                        `is_ambiguous` INTEGER NOT NULL,
                        `ambiguity_notes` TEXT,
                        `review_status` TEXT NOT NULL,
                        `identity_id` TEXT,
                        `score_breakdown_json` TEXT NOT NULL,
                        `evidence_summary` TEXT NOT NULL,
                        `last_reviewed_by_uid` TEXT,
                        `last_reviewed_by_role` TEXT,
                        `last_review_notes` TEXT,
                        `last_reviewed_at_ms` INTEGER,
                        `created_at_ms` INTEGER NOT NULL,
                        `updated_at_ms` INTEGER NOT NULL,
                        PRIMARY KEY(`candidate_id`),
                        FOREIGN KEY(`platform_a_id`) REFERENCES `platforms`(`platform_id`) ON UPDATE NO ACTION ON DELETE RESTRICT,
                        FOREIGN KEY(`platform_b_id`) REFERENCES `platforms`(`platform_id`) ON UPDATE NO ACTION ON DELETE RESTRICT,
                        FOREIGN KEY(`category_id`) REFERENCES `virtual_categories`(`category_id`) ON UPDATE NO ACTION ON DELETE RESTRICT
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_cross_platform_match_candidates_event_a_id` ON `cross_platform_match_candidates` (`event_a_id`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_cross_platform_match_candidates_event_b_id` ON `cross_platform_match_candidates` (`event_b_id`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_cross_platform_match_candidates_platform_a_id` ON `cross_platform_match_candidates` (`platform_a_id`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_cross_platform_match_candidates_platform_b_id` ON `cross_platform_match_candidates` (`platform_b_id`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_cross_platform_match_candidates_category_id` ON `cross_platform_match_candidates` (`category_id`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_cross_platform_match_candidates_match_classification` ON `cross_platform_match_candidates` (`match_classification`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_cross_platform_match_candidates_review_status` ON `cross_platform_match_candidates` (`review_status`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_cross_platform_match_candidates_identity_id` ON `cross_platform_match_candidates` (`identity_id`)")
                db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_cross_platform_match_candidates_pair_key` ON `cross_platform_match_candidates` (`pair_key`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_cross_platform_match_candidates_updated_at_ms` ON `cross_platform_match_candidates` (`updated_at_ms`)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `approved_identity_relationships` (
                        `relationship_id` TEXT NOT NULL,
                        `identity_id` TEXT NOT NULL,
                        `platform_id` TEXT NOT NULL,
                        `category_id` TEXT NOT NULL,
                        `original_event_id` TEXT NOT NULL,
                        `source_event_id` TEXT,
                        `normalized_event_id` TEXT NOT NULL,
                        `relationship_status` TEXT NOT NULL,
                        `linked_by_uid` TEXT NOT NULL,
                        `linked_by_role` TEXT NOT NULL,
                        `linked_at_ms` INTEGER NOT NULL,
                        PRIMARY KEY(`relationship_id`),
                        FOREIGN KEY(`identity_id`) REFERENCES `cross_platform_event_identities`(`identity_id`) ON UPDATE NO ACTION ON DELETE RESTRICT,
                        FOREIGN KEY(`platform_id`) REFERENCES `platforms`(`platform_id`) ON UPDATE NO ACTION ON DELETE RESTRICT
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_approved_identity_relationships_identity_id` ON `approved_identity_relationships` (`identity_id`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_approved_identity_relationships_platform_id` ON `approved_identity_relationships` (`platform_id`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_approved_identity_relationships_original_event_id` ON `approved_identity_relationships` (`original_event_id`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_approved_identity_relationships_relationship_status` ON `approved_identity_relationships` (`relationship_status`)")
                db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_approved_identity_relationships_identity_id_original_event_id` ON `approved_identity_relationships` (`identity_id`, `original_event_id`)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `cross_platform_match_evidence` (
                        `evidence_id` TEXT NOT NULL,
                        `candidate_id` TEXT NOT NULL,
                        `evidence_type` TEXT NOT NULL,
                        `value_a` TEXT NOT NULL,
                        `value_b` TEXT NOT NULL,
                        `weight_applied` REAL NOT NULL,
                        `contribution` REAL NOT NULL,
                        `is_supporting` INTEGER NOT NULL,
                        `notes` TEXT NOT NULL,
                        `recorded_at_ms` INTEGER NOT NULL,
                        PRIMARY KEY(`evidence_id`),
                        FOREIGN KEY(`candidate_id`) REFERENCES `cross_platform_match_candidates`(`candidate_id`) ON UPDATE NO ACTION ON DELETE CASCADE
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_cross_platform_match_evidence_candidate_id` ON `cross_platform_match_evidence` (`candidate_id`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_cross_platform_match_evidence_evidence_type` ON `cross_platform_match_evidence` (`evidence_type`)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `cross_platform_comparison_executions` (
                        `execution_id` TEXT NOT NULL,
                        `scope_type` TEXT NOT NULL,
                        `platform_filter` TEXT,
                        `category_filter` TEXT,
                        `events_examined` INTEGER NOT NULL,
                        `pairs_evaluated` INTEGER NOT NULL,
                        `candidates_found` INTEGER NOT NULL,
                        `ambiguous_count` INTEGER NOT NULL,
                        `approved_compared` INTEGER NOT NULL,
                        `discrepancies_detected` INTEGER NOT NULL,
                        `sync_measurements_created` INTEGER NOT NULL,
                        `dataset_fingerprint` TEXT NOT NULL,
                        `execution_status` TEXT NOT NULL,
                        `summary` TEXT NOT NULL,
                        `error_message` TEXT,
                        `actor_uid` TEXT NOT NULL,
                        `actor_role` TEXT NOT NULL,
                        `duration_ms` INTEGER NOT NULL,
                        `started_at_ms` INTEGER NOT NULL,
                        `completed_at_ms` INTEGER NOT NULL,
                        PRIMARY KEY(`execution_id`)
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_cross_platform_comparison_executions_started_at_ms` ON `cross_platform_comparison_executions` (`started_at_ms`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_cross_platform_comparison_executions_execution_status` ON `cross_platform_comparison_executions` (`execution_status`)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `event_discrepancy_records` (
                        `discrepancy_id` TEXT NOT NULL,
                        `execution_id` TEXT NOT NULL,
                        `candidate_id` TEXT,
                        `identity_id` TEXT,
                        `category_id` TEXT NOT NULL,
                        `discrepancy_type` TEXT NOT NULL,
                        `severity` TEXT NOT NULL,
                        `platform_a_id` TEXT NOT NULL,
                        `platform_b_id` TEXT NOT NULL,
                        `event_a_id` TEXT NOT NULL,
                        `event_b_id` TEXT,
                        `field_name` TEXT NOT NULL,
                        `value_a` TEXT NOT NULL,
                        `value_b` TEXT NOT NULL,
                        `observed_a_ms` INTEGER,
                        `observed_b_ms` INTEGER,
                        `delta_ms` INTEGER,
                        `evidence_summary` TEXT NOT NULL,
                        `is_resolved` INTEGER NOT NULL,
                        `detected_at_ms` INTEGER NOT NULL,
                        PRIMARY KEY(`discrepancy_id`)
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_event_discrepancy_records_candidate_id` ON `event_discrepancy_records` (`candidate_id`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_event_discrepancy_records_identity_id` ON `event_discrepancy_records` (`identity_id`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_event_discrepancy_records_discrepancy_type` ON `event_discrepancy_records` (`discrepancy_type`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_event_discrepancy_records_severity` ON `event_discrepancy_records` (`severity`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_event_discrepancy_records_category_id` ON `event_discrepancy_records` (`category_id`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_event_discrepancy_records_detected_at_ms` ON `event_discrepancy_records` (`detected_at_ms`)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `observation_synchronization_measurements` (
                        `sync_id` TEXT NOT NULL,
                        `execution_id` TEXT NOT NULL,
                        `candidate_id` TEXT,
                        `identity_id` TEXT,
                        `category_id` TEXT NOT NULL,
                        `platform_a_id` TEXT NOT NULL,
                        `platform_b_id` TEXT NOT NULL,
                        `event_label` TEXT NOT NULL,
                        `event_time_a_ms` INTEGER,
                        `event_time_b_ms` INTEGER,
                        `source_published_time_a_ms` INTEGER,
                        `source_published_time_b_ms` INTEGER,
                        `first_observed_a_ms` INTEGER NOT NULL,
                        `first_observed_b_ms` INTEGER NOT NULL,
                        `last_observed_a_ms` INTEGER NOT NULL,
                        `last_observed_b_ms` INTEGER NOT NULL,
                        `data_retrieval_time_a_ms` INTEGER,
                        `data_retrieval_time_b_ms` INTEGER,
                        `observation_count_a` INTEGER NOT NULL,
                        `observation_count_b` INTEGER NOT NULL,
                        `first_observed_delta_ms` INTEGER NOT NULL,
                        `last_observed_delta_ms` INTEGER NOT NULL,
                        `event_time_delta_ms` INTEGER,
                        `retrieval_delay_a_ms` INTEGER,
                        `retrieval_delay_b_ms` INTEGER,
                        `missing_observation_gap_ms` INTEGER NOT NULL,
                        `state_synchronized` INTEGER NOT NULL,
                        `score_synchronized` INTEGER NOT NULL,
                        `sync_notes` TEXT NOT NULL,
                        `measured_at_ms` INTEGER NOT NULL,
                        PRIMARY KEY(`sync_id`)
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_observation_synchronization_measurements_candidate_id` ON `observation_synchronization_measurements` (`candidate_id`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_observation_synchronization_measurements_identity_id` ON `observation_synchronization_measurements` (`identity_id`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_observation_synchronization_measurements_platform_a_id` ON `observation_synchronization_measurements` (`platform_a_id`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_observation_synchronization_measurements_platform_b_id` ON `observation_synchronization_measurements` (`platform_b_id`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_observation_synchronization_measurements_category_id` ON `observation_synchronization_measurements` (`category_id`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_observation_synchronization_measurements_measured_at_ms` ON `observation_synchronization_measurements` (`measured_at_ms`)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `platform_coverage_assessments` (
                        `assessment_id` TEXT NOT NULL,
                        `platform_id` TEXT NOT NULL,
                        `platform_name` TEXT NOT NULL,
                        `is_configured` INTEGER NOT NULL,
                        `is_http_reachable` INTEGER NOT NULL,
                        `is_data_verified` INTEGER NOT NULL,
                        `connection_status` TEXT NOT NULL,
                        `coverage_tier` TEXT NOT NULL,
                        `total_events` INTEGER NOT NULL,
                        `verified_events` INTEGER NOT NULL,
                        `category_breakdown_json` TEXT NOT NULL,
                        `earliest_event_ms` INTEGER,
                        `latest_observed_ms` INTEGER,
                        `missing_data_rate` REAL,
                        `duplicate_rate` REAL,
                        `conflict_rate` REAL,
                        `connection_failure_count` INTEGER NOT NULL,
                        `connection_test_count` INTEGER NOT NULL,
                        `match_success_rate` REAL,
                        `reliability_score` REAL,
                        `freshness_label` TEXT NOT NULL,
                        `methodology_notes` TEXT NOT NULL,
                        `assessed_at_ms` INTEGER NOT NULL,
                        PRIMARY KEY(`assessment_id`),
                        FOREIGN KEY(`platform_id`) REFERENCES `platforms`(`platform_id`) ON UPDATE NO ACTION ON DELETE RESTRICT
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_platform_coverage_assessments_platform_id` ON `platform_coverage_assessments` (`platform_id`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_platform_coverage_assessments_coverage_tier` ON `platform_coverage_assessments` (`coverage_tier`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_platform_coverage_assessments_assessed_at_ms` ON `platform_coverage_assessments` (`assessed_at_ms`)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `cross_platform_review_decisions` (
                        `decision_id` TEXT NOT NULL,
                        `candidate_id` TEXT NOT NULL,
                        `identity_id` TEXT,
                        `action` TEXT NOT NULL,
                        `previous_state` TEXT NOT NULL,
                        `new_state` TEXT NOT NULL,
                        `previous_classification` TEXT NOT NULL,
                        `new_classification` TEXT NOT NULL,
                        `reason` TEXT NOT NULL,
                        `supporting_evidence_json` TEXT NOT NULL,
                        `actor_uid` TEXT NOT NULL,
                        `actor_role` TEXT NOT NULL,
                        `audit_ref` TEXT NOT NULL,
                        `decided_at_ms` INTEGER NOT NULL,
                        PRIMARY KEY(`decision_id`),
                        FOREIGN KEY(`candidate_id`) REFERENCES `cross_platform_match_candidates`(`candidate_id`) ON UPDATE NO ACTION ON DELETE RESTRICT
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_cross_platform_review_decisions_candidate_id` ON `cross_platform_review_decisions` (`candidate_id`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_cross_platform_review_decisions_actor_uid` ON `cross_platform_review_decisions` (`actor_uid`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_cross_platform_review_decisions_decided_at_ms` ON `cross_platform_review_decisions` (`decided_at_ms`)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `cross_platform_intelligence_reports` (
                        `report_id` TEXT NOT NULL,
                        `title` TEXT NOT NULL,
                        `format` TEXT NOT NULL,
                        `dataset_scope` TEXT NOT NULL,
                        `platforms_included_csv` TEXT NOT NULL,
                        `categories_included_csv` TEXT NOT NULL,
                        `start_date_ms` INTEGER,
                        `end_date_ms` INTEGER,
                        `methodology` TEXT NOT NULL,
                        `records_included` INTEGER NOT NULL,
                        `exclusions_summary` TEXT NOT NULL,
                        `evidence_references` TEXT NOT NULL,
                        `limitations` TEXT NOT NULL,
                        `content_payload` TEXT NOT NULL,
                        `content_sha256` TEXT NOT NULL,
                        `generated_by_uid` TEXT NOT NULL,
                        `generated_by_role` TEXT NOT NULL,
                        `generated_at_ms` INTEGER NOT NULL,
                        PRIMARY KEY(`report_id`)
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_cross_platform_intelligence_reports_format` ON `cross_platform_intelligence_reports` (`format`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_cross_platform_intelligence_reports_generated_at_ms` ON `cross_platform_intelligence_reports` (`generated_at_ms`)")

                val now = System.currentTimeMillis()
                db.execSQL(
                    """
                    INSERT OR IGNORE INTO `schema_migrations` (`migration_version`, `description`, `applied_at_ms`, `checksum`)
                    VALUES (9, 'Phase 8: Add cross-platform intelligence tables (identities, candidates, approved relationships, evidence, comparison runs, discrepancies, sync measurements, coverage assessments, review decisions, intelligence reports)', $now, 'omega-v9-phase8-cross-platform-intelligence')
                    """.trimIndent()
                )
            }
        }

        val MIGRATION_9_10: Migration = object : Migration(9, 10) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `report_definitions` (
                        `report_id` TEXT NOT NULL,
                        `title` TEXT NOT NULL,
                        `report_category` TEXT NOT NULL,
                        `platform_filter` TEXT,
                        `category_filter` TEXT,
                        `start_date_ms` INTEGER,
                        `end_date_ms` INTEGER,
                        `verification_status_filter` TEXT,
                        `template_id` TEXT,
                        `config_json` TEXT NOT NULL,
                        `latest_version_number` INTEGER NOT NULL,
                        `latest_status` TEXT NOT NULL,
                        `latest_dataset_fingerprint` TEXT NOT NULL,
                        `created_by_uid` TEXT NOT NULL,
                        `created_by_role` TEXT NOT NULL,
                        `created_at_ms` INTEGER NOT NULL,
                        `updated_at_ms` INTEGER NOT NULL,
                        PRIMARY KEY(`report_id`)
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_report_definitions_report_category` ON `report_definitions` (`report_category`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_report_definitions_created_by_uid` ON `report_definitions` (`created_by_uid`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_report_definitions_created_at_ms` ON `report_definitions` (`created_at_ms`)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `report_templates` (
                        `template_id` TEXT NOT NULL,
                        `name` TEXT NOT NULL,
                        `description` TEXT NOT NULL,
                        `report_category` TEXT NOT NULL,
                        `default_format` TEXT NOT NULL,
                        `config_json` TEXT NOT NULL,
                        `is_default` INTEGER NOT NULL,
                        `is_system_template` INTEGER NOT NULL,
                        `created_by_uid` TEXT NOT NULL,
                        `created_by_role` TEXT NOT NULL,
                        `created_at_ms` INTEGER NOT NULL,
                        `updated_at_ms` INTEGER NOT NULL,
                        PRIMARY KEY(`template_id`)
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_report_templates_report_category` ON `report_templates` (`report_category`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_report_templates_is_default` ON `report_templates` (`is_default`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_report_templates_updated_at_ms` ON `report_templates` (`updated_at_ms`)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `report_executions` (
                        `execution_id` TEXT NOT NULL,
                        `report_id` TEXT NOT NULL,
                        `version_number` INTEGER NOT NULL,
                        `report_title` TEXT NOT NULL,
                        `report_category` TEXT NOT NULL,
                        `output_format` TEXT NOT NULL,
                        `schedule_id` TEXT,
                        `execution_status` TEXT NOT NULL,
                        `dataset_fingerprint` TEXT NOT NULL,
                        `records_examined` INTEGER NOT NULL,
                        `records_included` INTEGER NOT NULL,
                        `records_excluded` INTEGER NOT NULL,
                        `summary` TEXT NOT NULL,
                        `error_message` TEXT,
                        `duration_ms` INTEGER NOT NULL,
                        `triggered_by_uid` TEXT NOT NULL,
                        `triggered_by_role` TEXT NOT NULL,
                        `started_at_ms` INTEGER NOT NULL,
                        `completed_at_ms` INTEGER,
                        PRIMARY KEY(`execution_id`)
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_report_executions_report_id` ON `report_executions` (`report_id`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_report_executions_report_category` ON `report_executions` (`report_category`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_report_executions_execution_status` ON `report_executions` (`execution_status`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_report_executions_dataset_fingerprint` ON `report_executions` (`dataset_fingerprint`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_report_executions_started_at_ms` ON `report_executions` (`started_at_ms`)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `report_versions` (
                        `version_id` TEXT NOT NULL,
                        `report_id` TEXT NOT NULL,
                        `execution_id` TEXT NOT NULL,
                        `version_number` INTEGER NOT NULL,
                        `title` TEXT NOT NULL,
                        `report_category` TEXT NOT NULL,
                        `dataset_fingerprint` TEXT NOT NULL,
                        `config_json` TEXT NOT NULL,
                        `executive_summary` TEXT NOT NULL,
                        `methodology` TEXT NOT NULL,
                        `exclusions_json` TEXT NOT NULL,
                        `reliability_summary` TEXT NOT NULL,
                        `limitations` TEXT NOT NULL,
                        `document_json` TEXT NOT NULL,
                        `status` TEXT NOT NULL,
                        `generated_by_uid` TEXT NOT NULL,
                        `generated_by_role` TEXT NOT NULL,
                        `generated_at_ms` INTEGER NOT NULL,
                        PRIMARY KEY(`version_id`)
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_report_versions_report_id` ON `report_versions` (`report_id`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_report_versions_execution_id` ON `report_versions` (`execution_id`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_report_versions_dataset_fingerprint` ON `report_versions` (`dataset_fingerprint`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_report_versions_generated_at_ms` ON `report_versions` (`generated_at_ms`)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `report_export_metadata` (
                        `export_id` TEXT NOT NULL,
                        `report_id` TEXT NOT NULL,
                        `version_id` TEXT NOT NULL,
                        `version_number` INTEGER NOT NULL,
                        `report_title` TEXT NOT NULL,
                        `format` TEXT NOT NULL,
                        `file_name` TEXT NOT NULL,
                        `file_path` TEXT NOT NULL,
                        `mime_type` TEXT NOT NULL,
                        `file_size_bytes` INTEGER NOT NULL,
                        `sha256_checksum` TEXT NOT NULL,
                        `dataset_fingerprint` TEXT NOT NULL,
                        `validation_passed` INTEGER NOT NULL,
                        `secrets_stripped` INTEGER NOT NULL,
                        `export_status` TEXT NOT NULL,
                        `error_details` TEXT,
                        `exported_by_uid` TEXT NOT NULL,
                        `exported_by_role` TEXT NOT NULL,
                        `exported_at_ms` INTEGER NOT NULL,
                        PRIMARY KEY(`export_id`)
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_report_export_metadata_report_id` ON `report_export_metadata` (`report_id`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_report_export_metadata_version_id` ON `report_export_metadata` (`version_id`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_report_export_metadata_format` ON `report_export_metadata` (`format`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_report_export_metadata_export_status` ON `report_export_metadata` (`export_status`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_report_export_metadata_exported_at_ms` ON `report_export_metadata` (`exported_at_ms`)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `scheduled_report_configs` (
                        `scheduled_report_id` TEXT NOT NULL,
                        `operational_schedule_id` TEXT,
                        `name` TEXT NOT NULL,
                        `report_category` TEXT NOT NULL,
                        `output_format` TEXT NOT NULL,
                        `template_id` TEXT,
                        `platform_filter` TEXT,
                        `category_filter` TEXT,
                        `config_json` TEXT NOT NULL,
                        `frequency_label` TEXT NOT NULL,
                        `frequency_minutes` INTEGER NOT NULL,
                        `timezone_id` TEXT NOT NULL,
                        `is_enabled` INTEGER NOT NULL,
                        `last_execution_at_ms` INTEGER,
                        `last_execution_status` TEXT,
                        `last_error` TEXT,
                        `next_execution_at_ms` INTEGER,
                        `failure_count` INTEGER NOT NULL,
                        `retry_limit` INTEGER NOT NULL,
                        `created_by_uid` TEXT NOT NULL,
                        `created_by_role` TEXT NOT NULL,
                        `created_at_ms` INTEGER NOT NULL,
                        `updated_at_ms` INTEGER NOT NULL,
                        PRIMARY KEY(`scheduled_report_id`)
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_scheduled_report_configs_report_category` ON `scheduled_report_configs` (`report_category`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_scheduled_report_configs_is_enabled` ON `scheduled_report_configs` (`is_enabled`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_scheduled_report_configs_operational_schedule_id` ON `scheduled_report_configs` (`operational_schedule_id`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_scheduled_report_configs_next_execution_at_ms` ON `scheduled_report_configs` (`next_execution_at_ms`)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `report_evidence_references` (
                        `evidence_ref_id` TEXT NOT NULL,
                        `report_id` TEXT NOT NULL,
                        `version_id` TEXT NOT NULL,
                        `reference_type` TEXT NOT NULL,
                        `source_entity_id` TEXT NOT NULL,
                        `platform_id` TEXT,
                        `category_id` TEXT,
                        `summary_note` TEXT NOT NULL,
                        `recorded_at_ms` INTEGER NOT NULL,
                        PRIMARY KEY(`evidence_ref_id`)
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_report_evidence_references_report_id` ON `report_evidence_references` (`report_id`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_report_evidence_references_version_id` ON `report_evidence_references` (`version_id`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_report_evidence_references_reference_type` ON `report_evidence_references` (`reference_type`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_report_evidence_references_source_entity_id` ON `report_evidence_references` (`source_entity_id`)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `report_audit_records` (
                        `report_audit_id` TEXT NOT NULL,
                        `report_id` TEXT,
                        `version_id` TEXT,
                        `action` TEXT NOT NULL,
                        `actor_uid` TEXT NOT NULL,
                        `actor_role` TEXT NOT NULL,
                        `outcome` TEXT NOT NULL,
                        `details` TEXT NOT NULL,
                        `created_at_ms` INTEGER NOT NULL,
                        PRIMARY KEY(`report_audit_id`)
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_report_audit_records_report_id` ON `report_audit_records` (`report_id`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_report_audit_records_action` ON `report_audit_records` (`action`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_report_audit_records_actor_uid` ON `report_audit_records` (`actor_uid`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_report_audit_records_created_at_ms` ON `report_audit_records` (`created_at_ms`)")

                val now = System.currentTimeMillis()
                db.execSQL(
                    """
                    INSERT OR IGNORE INTO `schema_migrations` (`migration_version`, `description`, `applied_at_ms`, `checksum`)
                    VALUES (10, 'Phase 9: Add analytics, reporting & intelligence export tables (definitions, templates, executions, versions, export metadata, scheduled report configs, evidence references, report audit records)', $now, 'omega-v10-phase9-analytics-reporting')
                    """.trimIndent()
                )
                seedDefaultReportTemplates(db, now)
            }
        }

        private fun seedDefaultReportTemplates(db: SupportSQLiteDatabase, now: Long) {
            val templates = listOf(
                Triple("tpl-comprehensive", "Comprehensive Intelligence Report", "COMPREHENSIVE_INTELLIGENCE"),
                Triple("tpl-historical", "Historical Data Report", "HISTORICAL_DATA"),
                Triple("tpl-pattern", "Pattern Intelligence Report", "PATTERN_INTELLIGENCE"),
                Triple("tpl-statistical", "Statistical Intelligence Report", "STATISTICAL_INTELLIGENCE"),
                Triple("tpl-cross-platform", "Cross-Platform Intelligence Report", "CROSS_PLATFORM_INTELLIGENCE"),
                Triple("tpl-coverage", "Platform Coverage Report", "PLATFORM_COVERAGE"),
                Triple("tpl-data-quality", "Data Quality & Integrity Report", "DATA_QUALITY_INTEGRITY"),
                Triple("tpl-operational", "Operational Activity Report", "OPERATIONAL_ACTIVITY")
            )
            templates.forEach { (id, name, cat) ->
                val cfgJson = "{\"title\":\"$name\",\"reportCategory\":\"$cat\",\"outputFormat\":\"PDF\",\"includeHistoricalScope\":true,\"includeStatisticalScope\":true,\"includeCrossPlatformScope\":true,\"includeCharts\":true,\"includeTables\":true,\"includeEvidence\":true,\"includeMethodology\":true}"
                val isDef = if (cat == "COMPREHENSIVE_INTELLIGENCE") 1 else 0
                db.execSQL(
                    """
                    INSERT OR IGNORE INTO `report_templates` (
                        `template_id`, `name`, `description`, `report_category`, `default_format`,
                        `config_json`, `is_default`, `is_system_template`, `created_by_uid`,
                        `created_by_role`, `created_at_ms`, `updated_at_ms`
                    ) VALUES (?, ?, ?, ?, 'PDF', ?, ?, 1, 'system', 'SUPER_ADMINISTRATOR', ?, ?)
                    """.trimIndent(),
                    arrayOf<Any>(id, name, "Default OMEGA template for $name.", cat, cfgJson, isDef, now, now)
                )
            }
        }

        val MIGRATION_10_11: Migration = object : Migration(10, 11) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `model_registry` (
                        `model_id` TEXT NOT NULL,
                        `model_name` TEXT NOT NULL,
                        `model_family` TEXT NOT NULL,
                        `algorithm_id` TEXT NOT NULL,
                        `execution_stage` TEXT NOT NULL,
                        `implementation_status` TEXT NOT NULL,
                        `category_scope` TEXT NOT NULL,
                        `platform_scope` TEXT NOT NULL,
                        `latest_version_id` TEXT,
                        `latest_version_number` INTEGER NOT NULL,
                        `approved_version_id` TEXT,
                        `current_status` TEXT NOT NULL,
                        `description` TEXT NOT NULL,
                        `created_by_uid` TEXT NOT NULL,
                        `created_at_ms` INTEGER NOT NULL,
                        `updated_at_ms` INTEGER NOT NULL,
                        PRIMARY KEY(`model_id`)
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_model_registry_model_family` ON `model_registry` (`model_family`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_model_registry_algorithm_id` ON `model_registry` (`algorithm_id`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_model_registry_current_status` ON `model_registry` (`current_status`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_model_registry_updated_at_ms` ON `model_registry` (`updated_at_ms`)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `model_versions` (
                        `version_id` TEXT NOT NULL,
                        `model_id` TEXT NOT NULL,
                        `model_name` TEXT NOT NULL,
                        `version_number` INTEGER NOT NULL,
                        `algorithm_id` TEXT NOT NULL,
                        `model_family` TEXT NOT NULL,
                        `lifecycle_status` TEXT NOT NULL,
                        `config_json` TEXT NOT NULL,
                        `feature_definitions_json` TEXT NOT NULL,
                        `dataset_snapshot_id` TEXT NOT NULL,
                        `dataset_fingerprint` TEXT NOT NULL,
                        `category_scope` TEXT NOT NULL,
                        `platform_scope` TEXT NOT NULL,
                        `is_synthetic_only` INTEGER NOT NULL,
                        `artifact_storage_ref` TEXT,
                        `artifact_sha256` TEXT,
                        `metrics_summary_json` TEXT NOT NULL,
                        `holdout_brier_score` REAL,
                        `holdout_log_loss` REAL,
                        `holdout_ece` REAL,
                        `training_execution_id` TEXT,
                        `trained_by_uid` TEXT NOT NULL,
                        `trained_by_role` TEXT NOT NULL,
                        `trained_at_ms` INTEGER,
                        `approved_at_ms` INTEGER,
                        `approved_by_uid` TEXT,
                        `rejection_reason` TEXT,
                        `created_at_ms` INTEGER NOT NULL,
                        PRIMARY KEY(`version_id`)
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_model_versions_model_id` ON `model_versions` (`model_id`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_model_versions_lifecycle_status` ON `model_versions` (`lifecycle_status`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_model_versions_dataset_fingerprint` ON `model_versions` (`dataset_fingerprint`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_model_versions_is_synthetic_only` ON `model_versions` (`is_synthetic_only`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_model_versions_created_at_ms` ON `model_versions` (`created_at_ms`)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `dataset_snapshots` (
                        `snapshot_id` TEXT NOT NULL,
                        `snapshot_name` TEXT NOT NULL,
                        `dataset_fingerprint` TEXT NOT NULL,
                        `category_scope` TEXT NOT NULL,
                        `platform_scope` TEXT NOT NULL,
                        `split_strategy` TEXT NOT NULL,
                        `eligibility_status` TEXT NOT NULL,
                        `is_synthetic_only` INTEGER NOT NULL,
                        `total_source_records` INTEGER NOT NULL,
                        `eligible_record_count` INTEGER NOT NULL,
                        `train_count` INTEGER NOT NULL,
                        `validation_count` INTEGER NOT NULL,
                        `holdout_count` INTEGER NOT NULL,
                        `excluded_count` INTEGER NOT NULL,
                        `exclusions_json` TEXT NOT NULL,
                        `leakage_defects_count` INTEGER NOT NULL,
                        `leakage_findings_json` TEXT NOT NULL,
                        `source_refs_json` TEXT NOT NULL,
                        `time_start_ms` INTEGER,
                        `time_end_ms` INTEGER,
                        `train_cutoff_ms` INTEGER,
                        `val_cutoff_ms` INTEGER,
                        `created_by_uid` TEXT NOT NULL,
                        `created_by_role` TEXT NOT NULL,
                        `created_at_ms` INTEGER NOT NULL,
                        PRIMARY KEY(`snapshot_id`)
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_dataset_snapshots_dataset_fingerprint` ON `dataset_snapshots` (`dataset_fingerprint`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_dataset_snapshots_category_scope` ON `dataset_snapshots` (`category_scope`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_dataset_snapshots_platform_scope` ON `dataset_snapshots` (`platform_scope`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_dataset_snapshots_eligibility_status` ON `dataset_snapshots` (`eligibility_status`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_dataset_snapshots_created_at_ms` ON `dataset_snapshots` (`created_at_ms`)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `dataset_eligibility_assessments` (
                        `assessment_id` TEXT NOT NULL,
                        `snapshot_id` TEXT,
                        `category_scope` TEXT NOT NULL,
                        `platform_scope` TEXT NOT NULL,
                        `eligibility_status` TEXT NOT NULL,
                        `is_synthetic_only` INTEGER NOT NULL,
                        `total_records_scanned` INTEGER NOT NULL,
                        `eligible_real_records` INTEGER NOT NULL,
                        `excluded_rejected` INTEGER NOT NULL,
                        `excluded_duplicate` INTEGER NOT NULL,
                        `excluded_unverified` INTEGER NOT NULL,
                        `excluded_incomplete` INTEGER NOT NULL,
                        `excluded_conflicting` INTEGER NOT NULL,
                        `excluded_missing_timestamps` INTEGER NOT NULL,
                        `excluded_category_mismatch` INTEGER NOT NULL,
                        `provenance_score_pct` INTEGER NOT NULL,
                        `blocking_reasons_json` TEXT NOT NULL,
                        `dataset_fingerprint` TEXT NOT NULL,
                        `assessed_by_uid` TEXT NOT NULL,
                        `assessed_by_role` TEXT NOT NULL,
                        `assessed_at_ms` INTEGER NOT NULL,
                        PRIMARY KEY(`assessment_id`)
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_dataset_eligibility_assessments_snapshot_id` ON `dataset_eligibility_assessments` (`snapshot_id`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_dataset_eligibility_assessments_category_scope` ON `dataset_eligibility_assessments` (`category_scope`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_dataset_eligibility_assessments_eligibility_status` ON `dataset_eligibility_assessments` (`eligibility_status`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_dataset_eligibility_assessments_assessed_at_ms` ON `dataset_eligibility_assessments` (`assessed_at_ms`)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `experiment_configurations` (
                        `config_id` TEXT NOT NULL,
                        `name` TEXT NOT NULL,
                        `algorithm_id` TEXT NOT NULL,
                        `category_scope` TEXT NOT NULL,
                        `platform_scope` TEXT NOT NULL,
                        `split_strategy` TEXT NOT NULL,
                        `hyperparameters_json` TEXT NOT NULL,
                        `min_real_samples` INTEGER NOT NULL,
                        `max_allowed_brier` REAL NOT NULL,
                        `max_allowed_ece` REAL NOT NULL,
                        `drift_psi_threshold` REAL NOT NULL,
                        `retraining_enabled` INTEGER NOT NULL,
                        `is_default` INTEGER NOT NULL,
                        `created_by_uid` TEXT NOT NULL,
                        `created_at_ms` INTEGER NOT NULL,
                        `updated_at_ms` INTEGER NOT NULL,
                        PRIMARY KEY(`config_id`)
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_experiment_configurations_algorithm_id` ON `experiment_configurations` (`algorithm_id`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_experiment_configurations_category_scope` ON `experiment_configurations` (`category_scope`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_experiment_configurations_updated_at_ms` ON `experiment_configurations` (`updated_at_ms`)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `training_executions` (
                        `execution_id` TEXT NOT NULL,
                        `model_id` TEXT NOT NULL,
                        `version_id` TEXT,
                        `algorithm_id` TEXT NOT NULL,
                        `dataset_snapshot_id` TEXT NOT NULL,
                        `dataset_fingerprint` TEXT NOT NULL,
                        `execution_environment` TEXT NOT NULL,
                        `execution_status` TEXT NOT NULL,
                        `is_synthetic_only` INTEGER NOT NULL,
                        `hyperparameters_json` TEXT NOT NULL,
                        `summary_message` TEXT NOT NULL,
                        `error_details` TEXT,
                        `duration_ms` INTEGER NOT NULL,
                        `actor_uid` TEXT NOT NULL,
                        `actor_role` TEXT NOT NULL,
                        `started_at_ms` INTEGER NOT NULL,
                        `completed_at_ms` INTEGER,
                        PRIMARY KEY(`execution_id`)
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_training_executions_model_id` ON `training_executions` (`model_id`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_training_executions_version_id` ON `training_executions` (`version_id`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_training_executions_dataset_snapshot_id` ON `training_executions` (`dataset_snapshot_id`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_training_executions_execution_status` ON `training_executions` (`execution_status`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_training_executions_started_at_ms` ON `training_executions` (`started_at_ms`)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `model_evaluation_results` (
                        `evaluation_id` TEXT NOT NULL,
                        `model_id` TEXT NOT NULL,
                        `version_id` TEXT NOT NULL,
                        `dataset_snapshot_id` TEXT NOT NULL,
                        `dataset_fingerprint` TEXT NOT NULL,
                        `partition_name` TEXT NOT NULL,
                        `sample_size` INTEGER NOT NULL,
                        `period_start_ms` INTEGER,
                        `period_end_ms` INTEGER,
                        `excluded_count` INTEGER NOT NULL,
                        `brier_score` REAL NOT NULL,
                        `log_loss` REAL NOT NULL,
                        `expected_calibration_error` REAL NOT NULL,
                        `roc_auc_macro` REAL,
                        `pr_auc_macro` REAL,
                        `mae` REAL NOT NULL,
                        `rmse` REAL NOT NULL,
                        `residual_mean` REAL NOT NULL,
                        `residual_std` REAL NOT NULL,
                        `baseline_brier_delta` REAL,
                        `calibration_bins_json` TEXT NOT NULL,
                        `limitations` TEXT NOT NULL,
                        `evaluated_by_uid` TEXT NOT NULL,
                        `evaluated_at_ms` INTEGER NOT NULL,
                        PRIMARY KEY(`evaluation_id`)
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_model_evaluation_results_version_id` ON `model_evaluation_results` (`version_id`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_model_evaluation_results_model_id` ON `model_evaluation_results` (`model_id`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_model_evaluation_results_dataset_fingerprint` ON `model_evaluation_results` (`dataset_fingerprint`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_model_evaluation_results_partition_name` ON `model_evaluation_results` (`partition_name`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_model_evaluation_results_evaluated_at_ms` ON `model_evaluation_results` (`evaluated_at_ms`)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `model_competition_results` (
                        `competition_id` TEXT NOT NULL,
                        `dataset_snapshot_id` TEXT NOT NULL,
                        `dataset_fingerprint` TEXT NOT NULL,
                        `partition_name` TEXT NOT NULL,
                        `candidate_version_ids_json` TEXT NOT NULL,
                        `rankings_json` TEXT NOT NULL,
                        `leading_version_id` TEXT,
                        `baseline_version_id` TEXT,
                        `conclusion_notes` TEXT NOT NULL,
                        `compared_by_uid` TEXT NOT NULL,
                        `compared_at_ms` INTEGER NOT NULL,
                        PRIMARY KEY(`competition_id`)
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_model_competition_results_dataset_fingerprint` ON `model_competition_results` (`dataset_fingerprint`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_model_competition_results_compared_at_ms` ON `model_competition_results` (`compared_at_ms`)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `performance_ledger` (
                        `ledger_id` TEXT NOT NULL,
                        `model_id` TEXT NOT NULL,
                        `version_id` TEXT NOT NULL,
                        `entry_type` TEXT NOT NULL,
                        `dataset_fingerprint` TEXT NOT NULL,
                        `evaluation_period_label` TEXT NOT NULL,
                        `sample_size` INTEGER NOT NULL,
                        `metrics_json` TEXT NOT NULL,
                        `baseline_comparison_summary` TEXT NOT NULL,
                        `drift_findings_summary` TEXT NOT NULL,
                        `approval_decision_summary` TEXT NOT NULL,
                        `retraining_recommendation` TEXT NOT NULL,
                        `actor_uid` TEXT NOT NULL,
                        `recorded_at_ms` INTEGER NOT NULL,
                        PRIMARY KEY(`ledger_id`)
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_performance_ledger_version_id` ON `performance_ledger` (`version_id`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_performance_ledger_model_id` ON `performance_ledger` (`model_id`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_performance_ledger_dataset_fingerprint` ON `performance_ledger` (`dataset_fingerprint`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_performance_ledger_recorded_at_ms` ON `performance_ledger` (`recorded_at_ms`)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `drift_assessments` (
                        `drift_id` TEXT NOT NULL,
                        `model_id` TEXT NOT NULL,
                        `version_id` TEXT NOT NULL,
                        `reference_fingerprint` TEXT NOT NULL,
                        `current_fingerprint` TEXT NOT NULL,
                        `goal_rate_shift` REAL NOT NULL,
                        `outcome_psi` REAL NOT NULL,
                        `brier_degradation` REAL,
                        `drift_severity` TEXT NOT NULL,
                        `retraining_recommended` INTEGER NOT NULL,
                        `explanation` TEXT NOT NULL,
                        `findings_json` TEXT NOT NULL,
                        `assessed_by_uid` TEXT NOT NULL,
                        `assessed_at_ms` INTEGER NOT NULL,
                        PRIMARY KEY(`drift_id`)
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_drift_assessments_version_id` ON `drift_assessments` (`version_id`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_drift_assessments_drift_severity` ON `drift_assessments` (`drift_severity`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_drift_assessments_assessed_at_ms` ON `drift_assessments` (`assessed_at_ms`)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `promotion_decisions` (
                        `decision_id` TEXT NOT NULL,
                        `model_id` TEXT NOT NULL,
                        `version_id` TEXT NOT NULL,
                        `previous_approved_version_id` TEXT,
                        `action_type` TEXT NOT NULL,
                        `decision_status` TEXT NOT NULL,
                        `gates_checklist_json` TEXT NOT NULL,
                        `all_gates_passed` INTEGER NOT NULL,
                        `rationale` TEXT NOT NULL,
                        `requested_by_uid` TEXT NOT NULL,
                        `requested_by_role` TEXT NOT NULL,
                        `decided_by_uid` TEXT,
                        `decided_by_role` TEXT,
                        `created_at_ms` INTEGER NOT NULL,
                        `decided_at_ms` INTEGER,
                        PRIMARY KEY(`decision_id`)
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_promotion_decisions_version_id` ON `promotion_decisions` (`version_id`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_promotion_decisions_model_id` ON `promotion_decisions` (`model_id`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_promotion_decisions_decision_status` ON `promotion_decisions` (`decision_status`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_promotion_decisions_decided_at_ms` ON `promotion_decisions` (`decided_at_ms`)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `model_lifecycle_history` (
                        `history_id` TEXT NOT NULL,
                        `model_id` TEXT NOT NULL,
                        `version_id` TEXT NOT NULL,
                        `from_status` TEXT NOT NULL,
                        `to_status` TEXT NOT NULL,
                        `reason` TEXT NOT NULL,
                        `actor_uid` TEXT NOT NULL,
                        `actor_role` TEXT NOT NULL,
                        `transitioned_at_ms` INTEGER NOT NULL,
                        PRIMARY KEY(`history_id`)
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_model_lifecycle_history_model_id` ON `model_lifecycle_history` (`model_id`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_model_lifecycle_history_version_id` ON `model_lifecycle_history` (`version_id`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_model_lifecycle_history_transitioned_at_ms` ON `model_lifecycle_history` (`transitioned_at_ms`)")

                val now = System.currentTimeMillis()
                db.execSQL(
                    """
                    INSERT OR IGNORE INTO `schema_migrations` (`migration_version`, `description`, `applied_at_ms`, `checksum`)
                    VALUES (11, 'Phase 10: Add governed autonomous learning & model evolution tables (registry, versions, snapshots, eligibility, configs, training, evaluations, competition, performance ledger, drift, promotions, lifecycle history)', $now, 'omega-v11-phase10-model-evolution')
                    """.trimIndent()
                )
                seedDefaultModelCatalogAndConfigs(db, now)
            }
        }

        val MIGRATION_11_12 = object : Migration(11, 12) {
            override fun migrate(db: SupportSQLiteDatabase) {
                // Recreate Phase 4 child tables with ON DELETE RESTRICT so historical observation history,
                // correction audit records, and source provenance can never be cascade-deleted.
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `historical_observations_new` (
                        `observation_id` TEXT NOT NULL,
                        `historical_event_id` TEXT NOT NULL,
                        `platform_id` TEXT NOT NULL,
                        `session_id` TEXT,
                        `observation_sequence` INTEGER NOT NULL,
                        `observed_at_ms` INTEGER NOT NULL,
                        `home_score` INTEGER,
                        `away_score` INTEGER,
                        `event_status_raw` TEXT,
                        `event_status_normalized` TEXT NOT NULL,
                        `verification_status` TEXT NOT NULL,
                        `source_reference` TEXT NOT NULL,
                        `raw_payload` TEXT NOT NULL,
                        `payload_sha256` TEXT NOT NULL,
                        `recorded_at_ms` INTEGER NOT NULL,
                        PRIMARY KEY(`observation_id`),
                        FOREIGN KEY(`historical_event_id`) REFERENCES `historical_event_records`(`historical_event_id`) ON UPDATE NO ACTION ON DELETE RESTRICT,
                        FOREIGN KEY(`platform_id`) REFERENCES `platforms`(`platform_id`) ON UPDATE NO ACTION ON DELETE RESTRICT
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    INSERT INTO `historical_observations_new` (
                        `observation_id`, `historical_event_id`, `platform_id`, `session_id`, `observation_sequence`,
                        `observed_at_ms`, `home_score`, `away_score`, `event_status_raw`, `event_status_normalized`,
                        `verification_status`, `source_reference`, `raw_payload`, `payload_sha256`, `recorded_at_ms`
                    )
                    SELECT
                        `observation_id`, `historical_event_id`, `platform_id`, `session_id`, `observation_sequence`,
                        `observed_at_ms`, `home_score`, `away_score`, `event_status_raw`, `event_status_normalized`,
                        `verification_status`, `source_reference`, `raw_payload`, `payload_sha256`, `recorded_at_ms`
                    FROM `historical_observations`
                    """.trimIndent()
                )
                db.execSQL("DROP TABLE `historical_observations`")
                db.execSQL("ALTER TABLE `historical_observations_new` RENAME TO `historical_observations`")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_historical_observations_historical_event_id` ON `historical_observations` (`historical_event_id`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_historical_observations_platform_id` ON `historical_observations` (`platform_id`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_historical_observations_observed_at_ms` ON `historical_observations` (`observed_at_ms`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_historical_observations_session_id` ON `historical_observations` (`session_id`)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `historical_corrections_new` (
                        `correction_id` TEXT NOT NULL,
                        `historical_event_id` TEXT NOT NULL,
                        `field_name` TEXT NOT NULL,
                        `original_value` TEXT NOT NULL,
                        `corrected_value` TEXT NOT NULL,
                        `correction_reason` TEXT NOT NULL,
                        `responsible_uid` TEXT NOT NULL,
                        `responsible_role` TEXT NOT NULL,
                        `corrected_at_ms` INTEGER NOT NULL,
                        PRIMARY KEY(`correction_id`),
                        FOREIGN KEY(`historical_event_id`) REFERENCES `historical_event_records`(`historical_event_id`) ON UPDATE NO ACTION ON DELETE RESTRICT
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    INSERT INTO `historical_corrections_new` (
                        `correction_id`, `historical_event_id`, `field_name`, `original_value`, `corrected_value`,
                        `correction_reason`, `responsible_uid`, `responsible_role`, `corrected_at_ms`
                    )
                    SELECT
                        `correction_id`, `historical_event_id`, `field_name`, `original_value`, `corrected_value`,
                        `correction_reason`, `responsible_uid`, `responsible_role`, `corrected_at_ms`
                    FROM `historical_corrections`
                    """.trimIndent()
                )
                db.execSQL("DROP TABLE `historical_corrections`")
                db.execSQL("ALTER TABLE `historical_corrections_new` RENAME TO `historical_corrections`")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_historical_corrections_historical_event_id` ON `historical_corrections` (`historical_event_id`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_historical_corrections_responsible_uid` ON `historical_corrections` (`responsible_uid`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_historical_corrections_corrected_at_ms` ON `historical_corrections` (`corrected_at_ms`)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `historical_source_references_new` (
                        `source_ref_id` TEXT NOT NULL,
                        `historical_event_id` TEXT NOT NULL,
                        `platform_id` TEXT NOT NULL,
                        `source_event_id` TEXT,
                        `acquisition_method` TEXT NOT NULL,
                        `source_reference` TEXT NOT NULL,
                        `first_seen_at_ms` INTEGER NOT NULL,
                        `last_seen_at_ms` INTEGER NOT NULL,
                        `payload_sha256` TEXT NOT NULL,
                        PRIMARY KEY(`source_ref_id`),
                        FOREIGN KEY(`historical_event_id`) REFERENCES `historical_event_records`(`historical_event_id`) ON UPDATE NO ACTION ON DELETE RESTRICT,
                        FOREIGN KEY(`platform_id`) REFERENCES `platforms`(`platform_id`) ON UPDATE NO ACTION ON DELETE RESTRICT
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    INSERT INTO `historical_source_references_new` (
                        `source_ref_id`, `historical_event_id`, `platform_id`, `source_event_id`,
                        `acquisition_method`, `source_reference`, `first_seen_at_ms`, `last_seen_at_ms`, `payload_sha256`
                    )
                    SELECT
                        `source_ref_id`, `historical_event_id`, `platform_id`, `source_event_id`,
                        `acquisition_method`, `source_reference`, `first_seen_at_ms`, `last_seen_at_ms`, `payload_sha256`
                    FROM `historical_source_references`
                    """.trimIndent()
                )
                db.execSQL("DROP TABLE `historical_source_references`")
                db.execSQL("ALTER TABLE `historical_source_references_new` RENAME TO `historical_source_references`")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_historical_source_references_historical_event_id` ON `historical_source_references` (`historical_event_id`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_historical_source_references_platform_id` ON `historical_source_references` (`platform_id`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_historical_source_references_source_event_id` ON `historical_source_references` (`source_event_id`)")

                val now = System.currentTimeMillis()
                db.execSQL(
                    """
                    INSERT OR IGNORE INTO `schema_migrations` (`migration_version`, `description`, `applied_at_ms`, `checksum`)
                    VALUES (12, 'Audit & Integrity Harden: Enforce ON DELETE RESTRICT on Phase 4 Historical Vault child foreign keys (observations, corrections, source references)', $now, 'omega-v12-vault-restrict')
                    """.trimIndent()
                )
            }
        }

        private fun seedDefaultModelCatalogAndConfigs(db: SupportSQLiteDatabase, now: Long) {
            // Seeds algorithm metadata definitions ONLY — zero synthetic training runs, zero fake versions, zero fake metrics.
            data class AlgSeed(
                val id: String, val name: String, val family: String, val algId: String,
                val stage: String, val implStatus: String, val desc: String
            )
            val catalog = listOf(
                AlgSeed("mdl-poisson-baseline", "Poisson Goal-Rate Baseline", "STATISTICAL_BASELINE", "POISSON_BASELINE", "STAGE_A_STATISTICAL", "IMPLEMENTED", "Independent regularized Poisson attack/defence MLE baseline with home-advantage parameter."),
                AlgSeed("mdl-dixon-coles", "Dixon-Coles Low-Score Model", "STATISTICAL_BASELINE", "DIXON_COLES", "STAGE_A_STATISTICAL", "IMPLEMENTED", "Bivariate low-score dependence (tau) adjustment on top of independent Poisson rates when sample size >= 40."),
                AlgSeed("mdl-xgboost-prep", "XGBoost Gradient Boosted Trees", "GRADIENT_BOOSTING_ML", "XGBOOST_CANDIDATE", "STAGE_B_ML", "PREPARED_BACKEND_ONLY", "Prepared specification for external Python backend worker (xgboost native library not bundled in Android APK)."),
                AlgSeed("mdl-lightgbm-prep", "LightGBM Leaf-Wise GBDT", "GRADIENT_BOOSTING_ML", "LIGHTGBM_CANDIDATE", "STAGE_B_ML", "PREPARED_BACKEND_ONLY", "Prepared specification for external Python backend worker (lightgbm native library not bundled in Android APK)."),
                AlgSeed("mdl-catboost-prep", "CatBoost Symmetric GBDT", "GRADIENT_BOOSTING_ML", "CATBOOST_CANDIDATE", "STAGE_B_ML", "PREPARED_BACKEND_ONLY", "Prepared specification for external Python backend worker (catboost native library not bundled in Android APK)."),
                AlgSeed("mdl-bayesian-hier", "Bayesian Hierarchical Gamma-Poisson", "ADVANCED_RESEARCH", "BAYESIAN_HIERARCHICAL", "STAGE_C_RESEARCH", "IMPLEMENTED", "Conjugate Gamma-Poisson partial-pooling shrinkage over team scoring & conceding rates."),
                AlgSeed("mdl-dynamic-elo", "Dynamic Elo Rating Classifier", "ADVANCED_RESEARCH", "DYNAMIC_ELO", "STAGE_C_RESEARCH", "IMPLEMENTED", "Chronological online Elo update with goal-margin scaling and calibrated 3-way outcome softmax."),
                AlgSeed("mdl-monte-carlo", "Monte Carlo Poisson Simulator", "ADVANCED_RESEARCH", "MONTE_CARLO_POISSON", "STAGE_C_RESEARCH", "IMPLEMENTED", "Seeded stochastic resampling over fitted Poisson rates (outputs explicitly flagged SIMULATED_ONLY_NOT_OBSERVED)."),
                AlgSeed("mdl-hmm-prep", "Hidden Markov Regime Model", "ADVANCED_RESEARCH", "HIDDEN_MARKOV_MODEL", "STAGE_C_RESEARCH", "PREPARED_BACKEND_ONLY", "Prepared specification for backend Baum-Welch EM sequence-regime estimation.")
            )
            catalog.forEach { a ->
                db.execSQL(
                    """
                    INSERT OR IGNORE INTO `model_registry` (
                        `model_id`, `model_name`, `model_family`, `algorithm_id`, `execution_stage`,
                        `implementation_status`, `category_scope`, `platform_scope`,
                        `latest_version_id`, `latest_version_number`, `approved_version_id`,
                        `current_status`, `description`, `created_by_uid`, `created_at_ms`, `updated_at_ms`
                    ) VALUES (?, ?, ?, ?, ?, ?, 'scheduled_virtual', 'ALL', NULL, 0, NULL, 'REGISTERED', ?, 'system', ?, ?)
                    """.trimIndent(),
                    arrayOf<Any>(a.id, a.name, a.family, a.algId, a.stage, a.implStatus, a.desc, now, now)
                )
            }
            val defaultConfigs = listOf(
                arrayOf<Any>("cfg-poisson-default", "Poisson Baseline (Default)", "POISSON_BASELINE", "scheduled_virtual", "ALL", "CHRONOLOGICAL_3WAY", "{\"learningRate\":0.05,\"regLambda\":0.15,\"maxIter\":80,\"homeAdvInit\":0.15}", 30, 0.72, 0.12, 0.20, 0, 1, "system", now, now),
                arrayOf<Any>("cfg-dixon-coles-default", "Dixon-Coles (Default)", "DIXON_COLES", "scheduled_virtual", "ALL", "CHRONOLOGICAL_3WAY", "{\"regLambda\":0.15,\"rhoGridSteps\":21,\"rhoMin\":-0.25,\"rhoMax\":0.25}", 40, 0.72, 0.12, 0.20, 0, 0, "system", now, now),
                arrayOf<Any>("cfg-dynamic-elo-default", "Dynamic Elo (Default)", "DYNAMIC_ELO", "scheduled_virtual", "ALL", "CHRONOLOGICAL_3WAY", "{\"kFactor\":24.0,\"homeAdvantageElo\":45.0,\"drawScale\":0.28}", 30, 0.72, 0.12, 0.20, 0, 0, "system", now, now),
                arrayOf<Any>("cfg-bayesian-default", "Bayesian Hierarchical (Default)", "BAYESIAN_HIERARCHICAL", "scheduled_virtual", "ALL", "CHRONOLOGICAL_3WAY", "{\"priorStrength\":6.0,\"baseGoalRate\":1.35}", 30, 0.72, 0.12, 0.20, 0, 0, "system", now, now)
            )
            defaultConfigs.forEach { row ->
                db.execSQL(
                    """
                    INSERT OR IGNORE INTO `experiment_configurations` (
                        `config_id`, `name`, `algorithm_id`, `category_scope`, `platform_scope`,
                        `split_strategy`, `hyperparameters_json`, `min_real_samples`,
                        `max_allowed_brier`, `max_allowed_ece`, `drift_psi_threshold`,
                        `retraining_enabled`, `is_default`, `created_by_uid`, `created_at_ms`, `updated_at_ms`
                    ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                    """.trimIndent(),
                    row
                )
            }
        }

        private fun buildDatabase(appContext: Context): OmegaDatabase {
            return Room.databaseBuilder(
                appContext,
                OmegaDatabase::class.java,
                DATABASE_NAME
            )
                .setJournalMode(RoomDatabase.JournalMode.WRITE_AHEAD_LOGGING)
                .enableMultiInstanceInvalidation()
                .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5, MIGRATION_5_6, MIGRATION_6_7, MIGRATION_7_8, MIGRATION_8_9, MIGRATION_9_10, MIGRATION_10_11, MIGRATION_11_12)
                .addCallback(object : Callback() {
                    override fun onCreate(db: SupportSQLiteDatabase) {
                        super.onCreate(db)
                        seedDayZero(db)
                    }
                })
                .build()
        }

        internal fun seedDayZero(db: SupportSQLiteDatabase) {
            val now = System.currentTimeMillis()

            db.execSQL(
                """
                INSERT OR IGNORE INTO `schema_migrations` (`migration_version`, `description`, `applied_at_ms`, `checksum`)
                VALUES
                (1, 'Initial Phase 1 relational foundation: platforms, categories, observations, commands, settings', $now, 'omega-v1-foundation'),
                (2, 'Add append-only audit_trail and schema_migrations registry', $now, 'omega-v2-audit-registry'),
                (3, 'Phase 2: Add source_configs, connection_test_history, observation_sessions, acquisition_task_history, source_diagnostics, import_jobs', $now, 'omega-v3-phase2-acquisition'),
                (4, 'Phase 3: Add normalized_events, source_event_mappings, event_verification_records, event_identity_matches, duplicate_detection_records, event_processing_history', $now, 'omega-v4-phase3-normalization'),
                (5, 'Phase 4: Add historical vault tables for events, observations, corrections, source references, integrity reports, and export jobs', $now, 'omega-v5-phase4-historical-vault'),
                (6, 'Phase 5: Add pattern discoveries, team intelligence profiles, head to head summaries, sequence discoveries, anomaly records, and analysis execution history', $now, 'omega-v6-phase5-pattern-intelligence'),
                (7, 'Phase 6: Add advanced statistical intelligence tables (configs, executions, summaries, distributions, Bayesian, temporal, transitions, anomalies, Monte Carlo)', $now, 'omega-v7-phase6-statistical-intelligence'),
                (8, 'Phase 7: Add command_execution_records, job_executions, operational_schedules, job_state_transitions, command_confirmations, and operational_notifications', $now, 'omega-v8-phase7-command-operations'),
                (9, 'Phase 8: Add cross-platform intelligence tables (identities, candidates, approved relationships, evidence, comparison runs, discrepancies, sync measurements, coverage assessments, review decisions, intelligence reports)', $now, 'omega-v9-phase8-cross-platform-intelligence'),
                (10, 'Phase 9: Add analytics, reporting & intelligence export tables (definitions, templates, executions, versions, export metadata, scheduled report configs, evidence references, report audit records)', $now, 'omega-v10-phase9-analytics-reporting'),
                (11, 'Phase 10: Add governed autonomous learning & model evolution tables (registry, versions, snapshots, eligibility, configs, training, evaluations, competition, performance ledger, drift, promotions, lifecycle history)', $now, 'omega-v11-phase10-model-evolution'),
                (12, 'Audit & Integrity Harden: Enforce ON DELETE RESTRICT on Phase 4 Historical Vault child foreign keys (observations, corrections, source references)', $now, 'omega-v12-vault-restrict')
                """.trimIndent()
            )
            seedDefaultReportTemplates(db, now)
            seedDefaultModelCatalogAndConfigs(db, now)

            VirtualCategory.entries.forEach { cat ->
                db.execSQL(
                    "INSERT OR IGNORE INTO `virtual_categories` (`category_id`, `display_name`, `description`, `created_at_ms`) VALUES (?, ?, ?, ?)",
                    arrayOf<Any>(cat.id, cat.displayName, cat.description, now)
                )
            }

            val initialPlatforms = listOf(
                Triple("sportybet", "SportyBet", "Scheduled Virtual, Instant Virtual, eFootball"),
                Triple("betking", "BetKing", "Scheduled Virtual, Instant Virtual, eFootball"),
                Triple("bet9ja", "Bet9ja", "Scheduled Virtual, Instant Virtual, eFootball"),
                Triple("msport", "MSport", "Scheduled Virtual, Instant Virtual, eFootball")
            )
            initialPlatforms.forEach { (id, name, coverage) ->
                db.execSQL(
                    """
                    INSERT OR IGNORE INTO `platforms` (
                        `platform_id`, `name`, `connection_status`, `integration_type`,
                        `endpoint_url`, `monitoring_enabled`, `monitoring_status`,
                        `data_availability`, `data_quality_score`, `events_observed_count`,
                        `category_coverage`, `last_successful_observation_ms`,
                        `last_attempted_observation_ms`, `latest_error`, `error_history`,
                        `updated_at_ms`, `platform_category`, `is_enabled`,
                        `last_reachability_check_ms`, `reliability_score`
                    ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, NULL, NULL, NULL, '', ?, 'SPORTSBOOK_VIRTUAL_HUB', 1, NULL, 0)
                    """.trimIndent(),
                    arrayOf<Any>(
                        id,
                        name,
                        PlatformConnectionStatus.NOT_CONFIGURED.name,
                        "MANUAL_IMPORT",
                        "",
                        0,
                        "IDLE",
                        "PHASE_2_AWAITING_SOURCE_CONFIG",
                        0,
                        0,
                        coverage,
                        now
                    )
                )
                db.execSQL(
                    """
                    INSERT OR IGNORE INTO `source_configs` (
                        `platform_id`, `platform_category`, `integration_method`, `website_url`,
                        `api_endpoint_url`, `auth_scheme`, `auth_header_name`, `credential_alias`,
                        `has_credentials`, `rate_limit_rpm`, `connect_timeout_sec`, `retry_limit`,
                        `check_interval_minutes`, `experimental_endpoint`, `allow_web_observation`, `updated_at_ms`
                    ) VALUES (?, 'SPORTSBOOK_VIRTUAL_HUB', 'MANUAL_IMPORT', '', '', 'NONE', '', ?, 0, 12, 8, 3, 30, 0, 0, ?)
                    """.trimIndent(),
                    arrayOf<Any>(id, "cred_$id", now)
                )
            }

            val defaultSettings = listOf(
                arrayOf<Any>("general.app_name", "OMEGA VIRTUAL FOOTBALL SPY", "GENERAL", now),
                arrayOf<Any>("general.theme", "DEEP_NAVY_WORKSTATION", "GENERAL", now),
                arrayOf<Any>("general.timezone", "UTC", "GENERAL", now),
                arrayOf<Any>("general.date_format", "yyyy-MM-dd HH:mm:ss", "GENERAL", now),
                arrayOf<Any>("general.language", "English (EN)", "GENERAL", now),
                arrayOf<Any>("general.default_dashboard", "Overview", "GENERAL", now),
                arrayOf<Any>("observation.default_platform", "sportybet", "OBSERVATION", now),
                arrayOf<Any>("observation.default_category", "scheduled_virtual", "OBSERVATION", now),
                arrayOf<Any>("observation.interval_seconds", "1800", "OBSERVATION", now),
                arrayOf<Any>("observation.retention_days", "365", "OBSERVATION", now),
                arrayOf<Any>("observation.notify_on_error", "true", "OBSERVATION", now),
                arrayOf<Any>("data.export_format", "CSV", "DATA", now),
                arrayOf<Any>("data.backup_mode", "CLOUD_FIRESTORE_SYNC", "DATA", now),
                arrayOf<Any>("data.strict_validation", "true", "DATA", now)
            )
            defaultSettings.forEach { row ->
                db.execSQL(
                    "INSERT OR IGNORE INTO `app_settings` (`setting_key`, `setting_value`, `section`, `updated_at_ms`) VALUES (?, ?, ?, ?)",
                    row
                )
            }

            db.execSQL(
                "INSERT OR IGNORE INTO `system_activities` (`activity_id`, `activity_type`, `platform_id`, `category_id`, `summary`, `severity`, `created_at_ms`) VALUES (?, ?, NULL, NULL, ?, ?, ?)",
                arrayOf<Any>(
                    "init-db-v4",
                    "DATABASE_MIGRATED",
                    "Relational schema v4 initialized with Phase 3 event normalization, verification, duplicate detection, and cross-platform matching tables.",
                    "SUCCESS",
                    now
                )
            )
            db.execSQL(
                "INSERT OR IGNORE INTO `system_activities` (`activity_id`, `activity_type`, `platform_id`, `category_id`, `summary`, `severity`, `created_at_ms`) VALUES (?, ?, NULL, NULL, ?, ?, ?)",
                arrayOf<Any>(
                    "init-registry",
                    "SOURCE_REGISTERED",
                    "Source registry initialized: SportyBet, BetKing, Bet9ja, MSport (status: Not configured).",
                    "INFO",
                    now + 1
                )
            )
            db.execSQL(
                "INSERT OR IGNORE INTO `system_notifications` (`notification_id`, `title`, `message`, `severity`, `category`, `is_read`, `is_cleared`, `audit_preserved`, `created_at_ms`) VALUES (?, ?, ?, ?, ?, 0, 0, 1, ?)",
                arrayOf<Any>(
                    "notif-phase3-init",
                    "Phase 3 Normalization & Verification Ready",
                    "Acquired payloads from Authorized APIs, Permitted Web Observation, and Manual CSV/JSON Imports are automatically identified, normalized, deduplicated, and verified.",
                    "INFO",
                    "SYSTEM",
                    now
                )
            )
        }
    }
}
