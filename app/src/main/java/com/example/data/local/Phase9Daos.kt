package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface ReportDefinitionDao {
    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(definition: ReportDefinitionEntity)

    @Update
    suspend fun update(definition: ReportDefinitionEntity)

    @Query("SELECT * FROM report_definitions ORDER BY updated_at_ms DESC LIMIT :limit")
    fun observeAll(limit: Int = 200): Flow<List<ReportDefinitionEntity>>

    @Query("SELECT * FROM report_definitions ORDER BY updated_at_ms DESC")
    suspend fun getAll(): List<ReportDefinitionEntity>

    @Query("SELECT * FROM report_definitions WHERE report_id = :reportId LIMIT 1")
    suspend fun getById(reportId: String): ReportDefinitionEntity?

    @Query("SELECT COUNT(*) FROM report_definitions")
    suspend fun count(): Int
}

@Dao
interface ReportTemplateDao {
    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(template: ReportTemplateEntity)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertAllIgnore(templates: List<ReportTemplateEntity>)

    @Update
    suspend fun update(template: ReportTemplateEntity)

    @Query("DELETE FROM report_templates WHERE template_id = :templateId")
    suspend fun deleteById(templateId: String)

    @Query("UPDATE report_templates SET is_default = 0 WHERE report_category = :reportCategory")
    suspend fun clearDefaultForCategory(reportCategory: String)

    @Query("SELECT * FROM report_templates ORDER BY is_default DESC, is_system_template DESC, updated_at_ms DESC")
    fun observeAll(): Flow<List<ReportTemplateEntity>>

    @Query("SELECT * FROM report_templates ORDER BY is_default DESC, name ASC")
    suspend fun getAll(): List<ReportTemplateEntity>

    @Query("SELECT * FROM report_templates WHERE template_id = :templateId LIMIT 1")
    suspend fun getById(templateId: String): ReportTemplateEntity?
}

@Dao
interface ReportExecutionDao {
    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(execution: ReportExecutionEntity)

    @Update
    suspend fun update(execution: ReportExecutionEntity)

    @Query("SELECT * FROM report_executions ORDER BY started_at_ms DESC LIMIT :limit")
    fun observeRecent(limit: Int = 200): Flow<List<ReportExecutionEntity>>

    @Query("SELECT * FROM report_executions ORDER BY started_at_ms DESC LIMIT :limit")
    suspend fun getRecent(limit: Int = 50): List<ReportExecutionEntity>

    @Query("SELECT * FROM report_executions WHERE report_id = :reportId ORDER BY version_number DESC, started_at_ms DESC")
    suspend fun getForReport(reportId: String): List<ReportExecutionEntity>

    @Query("SELECT * FROM report_executions WHERE execution_id = :executionId LIMIT 1")
    suspend fun getById(executionId: String): ReportExecutionEntity?
}

@Dao
interface ReportVersionDao {
    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(version: ReportVersionEntity)

    @Query("SELECT * FROM report_versions ORDER BY generated_at_ms DESC LIMIT :limit")
    fun observeRecent(limit: Int = 200): Flow<List<ReportVersionEntity>>

    @Query("SELECT * FROM report_versions WHERE report_id = :reportId ORDER BY version_number DESC")
    suspend fun getForReport(reportId: String): List<ReportVersionEntity>

    @Query("SELECT * FROM report_versions WHERE version_id = :versionId LIMIT 1")
    suspend fun getById(versionId: String): ReportVersionEntity?

    @Query("SELECT * FROM report_versions WHERE report_id = :reportId ORDER BY version_number DESC LIMIT 1")
    suspend fun getLatestForReport(reportId: String): ReportVersionEntity?
}

@Dao
interface ReportExportMetadataDao {
    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(export: ReportExportMetadataEntity)

    @Query("SELECT * FROM report_export_metadata ORDER BY exported_at_ms DESC LIMIT :limit")
    fun observeRecent(limit: Int = 200): Flow<List<ReportExportMetadataEntity>>

    @Query("SELECT * FROM report_export_metadata WHERE report_id = :reportId ORDER BY exported_at_ms DESC")
    suspend fun getForReport(reportId: String): List<ReportExportMetadataEntity>

    @Query("SELECT * FROM report_export_metadata WHERE version_id = :versionId ORDER BY exported_at_ms DESC")
    suspend fun getForVersion(versionId: String): List<ReportExportMetadataEntity>

    @Query("SELECT * FROM report_export_metadata WHERE export_id = :exportId LIMIT 1")
    suspend fun getById(exportId: String): ReportExportMetadataEntity?

    @Query("SELECT * FROM report_export_metadata ORDER BY exported_at_ms DESC")
    suspend fun getAll(): List<ReportExportMetadataEntity>
}

@Dao
interface ScheduledReportConfigDao {
    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(config: ScheduledReportConfigEntity)

    @Update
    suspend fun update(config: ScheduledReportConfigEntity)

    @Query("DELETE FROM scheduled_report_configs WHERE scheduled_report_id = :scheduledReportId")
    suspend fun deleteById(scheduledReportId: String)

    @Query("SELECT * FROM scheduled_report_configs ORDER BY is_enabled DESC, next_execution_at_ms ASC, created_at_ms DESC")
    fun observeAll(): Flow<List<ScheduledReportConfigEntity>>

    @Query("SELECT * FROM scheduled_report_configs ORDER BY created_at_ms DESC")
    suspend fun getAll(): List<ScheduledReportConfigEntity>

    @Query("SELECT * FROM scheduled_report_configs WHERE scheduled_report_id = :scheduledReportId LIMIT 1")
    suspend fun getById(scheduledReportId: String): ScheduledReportConfigEntity?

    @Query("SELECT * FROM scheduled_report_configs WHERE operational_schedule_id = :operationalScheduleId LIMIT 1")
    suspend fun getByOperationalScheduleId(operationalScheduleId: String): ScheduledReportConfigEntity?
}

@Dao
interface ReportEvidenceReferenceDao {
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertAll(refs: List<ReportEvidenceReferenceEntity>)

    @Query("SELECT * FROM report_evidence_references WHERE version_id = :versionId ORDER BY recorded_at_ms ASC")
    suspend fun getForVersion(versionId: String): List<ReportEvidenceReferenceEntity>

    @Query("SELECT * FROM report_evidence_references WHERE report_id = :reportId ORDER BY recorded_at_ms DESC LIMIT :limit")
    suspend fun getForReport(reportId: String, limit: Int = 300): List<ReportEvidenceReferenceEntity>

    @Query("SELECT * FROM report_evidence_references ORDER BY recorded_at_ms DESC LIMIT :limit")
    fun observeRecent(limit: Int = 300): Flow<List<ReportEvidenceReferenceEntity>>
}

@Dao
interface ReportAuditRecordDao {
    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun append(record: ReportAuditRecordEntity)

    @Query("SELECT * FROM report_audit_records ORDER BY created_at_ms DESC LIMIT :limit")
    fun observeRecent(limit: Int = 250): Flow<List<ReportAuditRecordEntity>>

    @Query("SELECT * FROM report_audit_records WHERE report_id = :reportId ORDER BY created_at_ms DESC")
    suspend fun getForReport(reportId: String): List<ReportAuditRecordEntity>

    @Query("SELECT * FROM report_audit_records ORDER BY created_at_ms DESC")
    suspend fun getAll(): List<ReportAuditRecordEntity>
}
