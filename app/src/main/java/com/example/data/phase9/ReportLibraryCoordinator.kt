package com.example.data.phase9

import androidx.room.withTransaction
import com.example.data.local.AuditTrailEntity
import com.example.data.local.OmegaDatabase
import com.example.data.local.ReportAuditRecordEntity
import com.example.data.local.ReportDefinitionEntity
import com.example.data.local.ReportExecutionEntity
import com.example.data.local.ReportExportMetadataEntity
import com.example.data.local.ReportTemplateEntity
import com.example.data.local.ReportVersionEntity
import com.example.data.local.ScheduledReportConfigEntity
import com.example.data.model.UserRole
import com.example.data.phase7.CommandOperationType
import com.example.data.phase7.OperationalSchedulerService
import com.example.data.phase7.ScheduleRequest
import com.example.data.phase7.ScheduleTimeCalculator
import java.io.File
import java.util.UUID

/**
 * Coordinates all Phase 9 Analytics, Reporting, Templates, Versioning, Exports,
 * Scheduled Reports, Provenance Inspection, RBAC enforcement, and immutable audit logging.
 */
class ReportLibraryCoordinator(
    private val db: OmegaDatabase,
    private val exportDirectoryProvider: () -> File,
    private val dashboardAggregator: AnalyticsDashboardAggregator = AnalyticsDashboardAggregator(db),
    private val generatorEngine: ReportGeneratorEngine = ReportGeneratorEngine(db, dashboardAggregator)
) {

    suspend fun getDashboardSnapshot(
        platformFilter: String? = null,
        categoryFilter: String? = null,
        startDateMs: Long? = null,
        endDateMs: Long? = null
    ): AnalyticsDashboardSnapshot =
        dashboardAggregator.buildSnapshot(platformFilter, categoryFilter, startDateMs, endDateMs)

    /**
     * Generates a read-only in-memory preview without persisting a new version or audit export.
     */
    suspend fun previewReport(
        config: ReportConfiguration,
        actorUid: String,
        actorRole: UserRole
    ): Result<StructuredReportDocument> {
        val errs = config.validate()
        if (errs.isNotEmpty()) return Result.failure(IllegalArgumentException(errs.joinToString(" ")))
        return runCatching {
            generatorEngine.generateReport(
                config = config,
                actorUid = actorUid,
                actorRole = actorRole,
                reportId = config.reportIdOverride ?: "preview",
                versionNumber = 1,
                executionId = "preview-${UUID.randomUUID().toString().take(8)}"
            ).document
        }
    }

    /**
     * Generates and persists a versioned report (never silently overwrites prior versions!).
     * Enforces RBAC: ANALYST+ can generate reports; READ_ONLY is denied and audited.
     */
    suspend fun generateAndPersistReport(
        config: ReportConfiguration,
        actorUid: String,
        actorRole: UserRole,
        existingReportId: String? = null,
        scheduleId: String? = null,
        alsoExportFormat: ReportOutputFormat? = null
    ): Result<Pair<ReportVersionEntity, ReportExportMetadataEntity?>> {
        if (!actorRole.canOperateObservations()) {
            appendReportAudit(
                reportId = existingReportId,
                versionId = null,
                action = "ACCESS_DENIED",
                actorUid = actorUid,
                actorRole = actorRole,
                outcome = "DENIED",
                details = "Role ${actorRole.label} denied report generation for '${config.title}'."
            )
            return Result.failure(SecurityException("Role '${actorRole.label}' is not permitted to generate reports."))
        }
        val errs = config.validate()
        if (errs.isNotEmpty()) return Result.failure(IllegalArgumentException(errs.joinToString(" ")))

        val startMs = System.currentTimeMillis()
        val executionId = "rexec-${UUID.randomUUID().toString().take(12)}"
        val targetReportId = existingReportId ?: config.reportIdOverride ?: "rpt-${UUID.randomUUID().toString().take(10)}"
        val existingDef = db.reportDefinitionDao().getById(targetReportId)
        val nextVersion = (existingDef?.latestVersionNumber ?: 0) + 1
        val isRegen = existingDef != null

        return try {
            val bundle = generatorEngine.generateReport(
                config = config,
                actorUid = actorUid,
                actorRole = actorRole,
                reportId = targetReportId,
                versionNumber = nextVersion,
                executionId = executionId
            )
            val doc = bundle.document
            val endMs = System.currentTimeMillis()

            val versionEntity = ReportVersionEntity(
                versionId = doc.versionId,
                reportId = targetReportId,
                executionId = executionId,
                versionNumber = nextVersion,
                title = doc.title,
                reportCategory = doc.reportCategory.id,
                datasetFingerprint = doc.datasetFingerprint,
                configJson = ExportSecretSanitizer.redactSecrets(config.toJsonString()),
                executiveSummary = doc.executiveSummary,
                methodology = doc.methodology,
                exclusionsJson = doc.exclusions.toJsonString(),
                reliabilitySummary = doc.reliabilitySummary,
                limitations = doc.limitations.joinToString("\n"),
                documentJson = ExportSecretSanitizer.redactSecrets(doc.toJsonString()),
                status = doc.status.name,
                generatedByUid = actorUid,
                generatedByRole = actorRole.wireValue,
                generatedAtMs = doc.generatedAtMs
            )

            val execEntity = ReportExecutionEntity(
                executionId = executionId,
                reportId = targetReportId,
                versionNumber = nextVersion,
                reportTitle = doc.title,
                reportCategory = doc.reportCategory.id,
                outputFormat = (alsoExportFormat ?: config.outputFormat).id,
                scheduleId = scheduleId,
                executionStatus = doc.status.name,
                datasetFingerprint = doc.datasetFingerprint,
                recordsExamined = doc.exclusions.totalExamined,
                recordsIncluded = doc.exclusions.totalIncluded,
                recordsExcluded = doc.exclusions.totalExcluded,
                summary = doc.executiveSummary,
                errorMessage = null,
                durationMs = (endMs - startMs).coerceAtLeast(0L),
                triggeredByUid = actorUid,
                triggeredByRole = actorRole.wireValue,
                startedAtMs = startMs,
                completedAtMs = endMs
            )

            // Export first if requested — fail execution honestly if export fails!
            var exportMeta: ReportExportMetadataEntity? = null
            if (alsoExportFormat != null) {
                val expRes = ReportExporter.exportToDirectory(doc, alsoExportFormat, exportDirectoryProvider())
                if (expRes.isFailure) {
                    val expErr = expRes.exceptionOrNull()?.localizedMessage ?: "Export failed"
                    val failedExec = execEntity.copy(
                        executionStatus = ReportStatus.FAILED.name,
                        errorMessage = expErr,
                        summary = "Export (${alsoExportFormat.id}) failed: $expErr"
                    )
                    db.reportExecutionDao().insert(failedExec)
                    exportMeta = ReportExportMetadataEntity(
                        exportId = "exp-${UUID.randomUUID().toString().take(12)}",
                        reportId = targetReportId,
                        versionId = doc.versionId,
                        versionNumber = nextVersion,
                        reportTitle = doc.title,
                        format = alsoExportFormat.id,
                        fileName = "",
                        filePath = "",
                        mimeType = alsoExportFormat.mimeType,
                        fileSizeBytes = 0L,
                        sha256Checksum = "",
                        datasetFingerprint = doc.datasetFingerprint,
                        validationPassed = false,
                        secretsStripped = false,
                        exportStatus = "FAILED",
                        errorDetails = expErr,
                        exportedByUid = actorUid,
                        exportedByRole = actorRole.wireValue,
                        exportedAtMs = endMs
                    )
                    db.reportExportMetadataDao().insert(exportMeta)
                    appendReportAudit(
                        targetReportId, doc.versionId, "EXPORT", actorUid, actorRole, "FAILED",
                        "Failed ${alsoExportFormat.id} export: $expErr"
                    )
                    return Result.failure(expRes.exceptionOrNull() ?: IllegalStateException(expErr))
                }
                val artifact = expRes.getOrThrow()
                exportMeta = ReportExportMetadataEntity(
                    exportId = artifact.exportId,
                    reportId = targetReportId,
                    versionId = doc.versionId,
                    versionNumber = nextVersion,
                    reportTitle = doc.title,
                    format = artifact.format.id,
                    fileName = artifact.fileName,
                    filePath = artifact.filePath,
                    mimeType = artifact.mimeType,
                    fileSizeBytes = artifact.sizeBytes,
                    sha256Checksum = artifact.sha256Checksum,
                    datasetFingerprint = doc.datasetFingerprint,
                    validationPassed = artifact.validationPassed,
                    secretsStripped = artifact.secretsStripped,
                    exportStatus = "SUCCEEDED",
                    errorDetails = null,
                    exportedByUid = actorUid,
                    exportedByRole = actorRole.wireValue,
                    exportedAtMs = endMs
                )
            }

            db.withTransaction {
                if (existingDef == null) {
                    db.reportDefinitionDao().insert(
                        ReportDefinitionEntity(
                            reportId = targetReportId,
                            title = doc.title,
                            reportCategory = doc.reportCategory.id,
                            platformFilter = config.platformFilter,
                            categoryFilter = config.categoryFilter,
                            startDateMs = config.startDateMs,
                            endDateMs = config.endDateMs,
                            verificationStatusFilter = config.verificationStatusFilter,
                            templateId = config.templateId,
                            configJson = versionEntity.configJson,
                            latestVersionNumber = nextVersion,
                            latestStatus = doc.status.name,
                            latestDatasetFingerprint = doc.datasetFingerprint,
                            createdByUid = actorUid,
                            createdByRole = actorRole.wireValue,
                            createdAtMs = startMs,
                            updatedAtMs = endMs
                        )
                    )
                } else {
                    db.reportDefinitionDao().update(
                        existingDef.copy(
                            title = doc.title,
                            configJson = versionEntity.configJson,
                            latestVersionNumber = nextVersion,
                            latestStatus = doc.status.name,
                            latestDatasetFingerprint = doc.datasetFingerprint,
                            updatedAtMs = endMs
                        )
                    )
                }
                db.reportExecutionDao().insert(execEntity)
                db.reportVersionDao().insert(versionEntity)
                if (bundle.evidenceEntities.isNotEmpty()) {
                    db.reportEvidenceReferenceDao().insertAll(bundle.evidenceEntities)
                }
                if (exportMeta != null) {
                    db.reportExportMetadataDao().insert(exportMeta)
                }
                val action = if (isRegen) "REGENERATE" else "GENERATE"
                db.reportAuditRecordDao().append(
                    ReportAuditRecordEntity(
                        reportAuditId = "raud-${UUID.randomUUID().toString().take(12)}",
                        reportId = targetReportId,
                        versionId = doc.versionId,
                        action = action,
                        actorUid = actorUid,
                        actorRole = actorRole.wireValue,
                        outcome = "SUCCEEDED",
                        details = "${doc.title} v$nextVersion [${doc.status.name}] fp=${doc.datasetFingerprint.take(12)}",
                        createdAtMs = endMs
                    )
                )
                db.auditTrailDao().append(
                    AuditTrailEntity(
                        auditId = "aud-${UUID.randomUUID().toString().take(12)}",
                        actorUid = actorUid,
                        actorRole = actorRole.wireValue,
                        action = "REPORT_$action",
                        targetType = "REPORT",
                        targetId = targetReportId,
                        outcome = doc.status.name,
                        details = "${doc.title} v$nextVersion (${doc.exclusions.totalIncluded} included, fp=${doc.datasetFingerprint.take(12)})",
                        createdAtMs = endMs
                    )
                )
            }

            Result.success(versionEntity to exportMeta)
        } catch (e: Exception) {
            val failMs = System.currentTimeMillis()
            val errMsg = e.localizedMessage ?: e.javaClass.simpleName
            runCatching {
                db.reportExecutionDao().insert(
                    ReportExecutionEntity(
                        executionId = executionId,
                        reportId = targetReportId,
                        versionNumber = nextVersion,
                        reportTitle = config.title,
                        reportCategory = config.reportCategory.id,
                        outputFormat = (alsoExportFormat ?: config.outputFormat).id,
                        scheduleId = scheduleId,
                        executionStatus = ReportStatus.FAILED.name,
                        datasetFingerprint = "",
                        summary = "Report generation failed: $errMsg",
                        errorMessage = errMsg,
                        durationMs = (failMs - startMs).coerceAtLeast(0L),
                        triggeredByUid = actorUid,
                        triggeredByRole = actorRole.wireValue,
                        startedAtMs = startMs,
                        completedAtMs = failMs
                    )
                )
            }
            appendReportAudit(targetReportId, null, "GENERATE", actorUid, actorRole, "FAILED", errMsg)
            Result.failure(e)
        }
    }

    /**
     * Exports an existing persisted report version to CSV, JSON, PDF, or HTML.
     */
    suspend fun exportExistingVersion(
        versionId: String,
        format: ReportOutputFormat,
        actorUid: String,
        actorRole: UserRole
    ): Result<ReportExportMetadataEntity> {
        if (!actorRole.canOperateObservations()) {
            appendReportAudit(
                null, versionId, "ACCESS_DENIED", actorUid, actorRole, "DENIED",
                "Role ${actorRole.label} denied exporting report version $versionId as ${format.id}."
            )
            return Result.failure(SecurityException("Role '${actorRole.label}' is not permitted to export reports."))
        }
        val version = db.reportVersionDao().getById(versionId)
            ?: return Result.failure(IllegalArgumentException("Report version '$versionId' not found."))

        // Reconstruct document from config + persisted timestamp & fingerprint for deterministic export
        val cfg = ReportConfiguration.fromJsonString(version.configJson)
        val bundle = generatorEngine.generateReport(
            config = cfg,
            actorUid = version.generatedByUid,
            actorRole = UserRole.fromWire(version.generatedByRole),
            reportId = version.reportId,
            versionNumber = version.versionNumber,
            executionId = version.executionId
        )
        val doc = bundle.document.copy(
            versionId = version.versionId,
            datasetFingerprint = version.datasetFingerprint,
            generatedAtMs = version.generatedAtMs,
            executiveSummary = version.executiveSummary,
            methodology = version.methodology
        )

        val now = System.currentTimeMillis()
        val expRes = ReportExporter.exportToDirectory(doc, format, exportDirectoryProvider())
        return expRes.fold(
            onSuccess = { artifact ->
                val meta = ReportExportMetadataEntity(
                    exportId = artifact.exportId,
                    reportId = version.reportId,
                    versionId = version.versionId,
                    versionNumber = version.versionNumber,
                    reportTitle = version.title,
                    format = artifact.format.id,
                    fileName = artifact.fileName,
                    filePath = artifact.filePath,
                    mimeType = artifact.mimeType,
                    fileSizeBytes = artifact.sizeBytes,
                    sha256Checksum = artifact.sha256Checksum,
                    datasetFingerprint = version.datasetFingerprint,
                    validationPassed = artifact.validationPassed,
                    secretsStripped = artifact.secretsStripped,
                    exportStatus = "SUCCEEDED",
                    errorDetails = null,
                    exportedByUid = actorUid,
                    exportedByRole = actorRole.wireValue,
                    exportedAtMs = now
                )
                db.reportExportMetadataDao().insert(meta)
                appendReportAudit(
                    version.reportId, version.versionId, "EXPORT", actorUid, actorRole, "SUCCEEDED",
                    "Exported ${format.id} (${artifact.sizeBytes} bytes, sha256=${artifact.sha256Checksum.take(10)})"
                )
                Result.success(meta)
            },
            onFailure = { err ->
                val msg = err.localizedMessage ?: err.javaClass.simpleName
                val failed = ReportExportMetadataEntity(
                    exportId = "exp-${UUID.randomUUID().toString().take(12)}",
                    reportId = version.reportId,
                    versionId = version.versionId,
                    versionNumber = version.versionNumber,
                    reportTitle = version.title,
                    format = format.id,
                    fileName = "",
                    filePath = "",
                    mimeType = format.mimeType,
                    fileSizeBytes = 0L,
                    sha256Checksum = "",
                    datasetFingerprint = version.datasetFingerprint,
                    validationPassed = false,
                    secretsStripped = false,
                    exportStatus = "FAILED",
                    errorDetails = msg,
                    exportedByUid = actorUid,
                    exportedByRole = actorRole.wireValue,
                    exportedAtMs = now
                )
                db.reportExportMetadataDao().insert(failed)
                appendReportAudit(version.reportId, version.versionId, "EXPORT", actorUid, actorRole, "FAILED", msg)
                Result.failure(err)
            }
        )
    }

    // ==================== REPORT TEMPLATES ====================

    suspend fun saveTemplate(
        name: String,
        description: String,
        config: ReportConfiguration,
        setAsDefault: Boolean,
        actorUid: String,
        actorRole: UserRole,
        existingTemplateId: String? = null
    ): Result<ReportTemplateEntity> {
        if (!actorRole.canOperateObservations()) {
            return Result.failure(SecurityException("Role '${actorRole.label}' cannot create or edit templates."))
        }
        if (name.isBlank()) return Result.failure(IllegalArgumentException("Template name cannot be empty."))
        val errs = config.validate()
        if (errs.isNotEmpty()) return Result.failure(IllegalArgumentException(errs.joinToString(" ")))

        val now = System.currentTimeMillis()
        val existing = existingTemplateId?.let { db.reportTemplateDao().getById(it) }
        val tpl = ReportTemplateEntity(
            templateId = existing?.templateId ?: "tpl-${UUID.randomUUID().toString().take(10)}",
            name = name.trim(),
            description = description.trim().ifBlank { "Custom configuration for ${config.reportCategory.label}." },
            reportCategory = config.reportCategory.id,
            defaultFormat = config.outputFormat.id,
            configJson = ExportSecretSanitizer.redactSecrets(config.toJsonString()),
            isDefault = setAsDefault || (existing?.isDefault ?: false),
            isSystemTemplate = existing?.isSystemTemplate ?: false,
            createdByUid = existing?.createdByUid ?: actorUid,
            createdByRole = existing?.createdByRole ?: actorRole.wireValue,
            createdAtMs = existing?.createdAtMs ?: now,
            updatedAtMs = now
        )
        db.withTransaction {
            if (setAsDefault) {
                db.reportTemplateDao().clearDefaultForCategory(config.reportCategory.id)
            }
            if (existing == null) db.reportTemplateDao().insert(tpl) else db.reportTemplateDao().update(tpl)
        }
        appendReportAudit(
            null, null, if (existing == null) "TEMPLATE_SAVE" else "TEMPLATE_EDIT",
            actorUid, actorRole, "SUCCEEDED", "Template '${tpl.name}' (${tpl.reportCategory})"
        )
        return Result.success(tpl)
    }

    suspend fun duplicateTemplate(
        templateId: String,
        actorUid: String,
        actorRole: UserRole
    ): Result<ReportTemplateEntity> {
        if (!actorRole.canOperateObservations()) {
            return Result.failure(SecurityException("Role '${actorRole.label}' cannot duplicate templates."))
        }
        val src = db.reportTemplateDao().getById(templateId)
            ?: return Result.failure(IllegalArgumentException("Template not found."))
        val now = System.currentTimeMillis()
        val copy = src.copy(
            templateId = "tpl-${UUID.randomUUID().toString().take(10)}",
            name = "${src.name} (Copy)",
            isDefault = false,
            isSystemTemplate = false,
            createdByUid = actorUid,
            createdByRole = actorRole.wireValue,
            createdAtMs = now,
            updatedAtMs = now
        )
        db.reportTemplateDao().insert(copy)
        appendReportAudit(null, null, "TEMPLATE_DUPLICATE", actorUid, actorRole, "SUCCEEDED", "Duplicated '${src.name}'")
        return Result.success(copy)
    }

    suspend fun deleteTemplate(
        templateId: String,
        actorUid: String,
        actorRole: UserRole
    ): Result<Unit> {
        if (!actorRole.canManagePlatforms()) {
            return Result.failure(SecurityException("Only Administrators can delete report templates."))
        }
        val src = db.reportTemplateDao().getById(templateId)
            ?: return Result.failure(IllegalArgumentException("Template not found."))
        if (src.isSystemTemplate && actorRole != UserRole.SUPER_ADMINISTRATOR) {
            return Result.failure(SecurityException("Only Super Administrators can delete system default templates."))
        }
        db.reportTemplateDao().deleteById(templateId)
        appendReportAudit(null, null, "TEMPLATE_DELETE", actorUid, actorRole, "SUCCEEDED", "Deleted template '${src.name}'")
        return Result.success(Unit)
    }

    suspend fun setDefaultTemplate(
        templateId: String,
        actorUid: String,
        actorRole: UserRole
    ): Result<ReportTemplateEntity> {
        if (!actorRole.canManagePlatforms()) {
            return Result.failure(SecurityException("Only Administrators can change default report templates."))
        }
        val src = db.reportTemplateDao().getById(templateId)
            ?: return Result.failure(IllegalArgumentException("Template not found."))
        val updated = src.copy(isDefault = true, updatedAtMs = System.currentTimeMillis())
        db.withTransaction {
            db.reportTemplateDao().clearDefaultForCategory(src.reportCategory)
            db.reportTemplateDao().update(updated)
        }
        appendReportAudit(null, null, "TEMPLATE_EDIT", actorUid, actorRole, "SUCCEEDED", "Set '${src.name}' as default")
        return Result.success(updated)
    }

    // ==================== SCHEDULED REPORTS ====================

    suspend fun createScheduledReport(
        name: String,
        reportCategory: ReportCategory,
        outputFormat: ReportOutputFormat,
        frequencyLabel: String,
        frequencyMinutes: Int,
        timezoneId: String,
        platformFilter: String?,
        categoryFilter: String?,
        templateId: String?,
        schedulerService: OperationalSchedulerService,
        actorUid: String,
        actorRole: UserRole
    ): Result<ScheduledReportConfigEntity> {
        if (!actorRole.canManagePlatforms()) {
            return Result.failure(SecurityException("Only Administrators can schedule recurring reports."))
        }
        if (name.isBlank()) return Result.failure(IllegalArgumentException("Scheduled report name cannot be empty."))
        val safeMinutes = frequencyMinutes.coerceAtLeast(15)
        val normTz = if (ScheduleTimeCalculator.isValidTimezone(timezoneId)) ScheduleTimeCalculator.normalizeTimezone(timezoneId) else "UTC"

        val cfg = ReportConfiguration(
            title = name.trim(),
            reportCategory = reportCategory,
            platformFilter = platformFilter,
            categoryFilter = categoryFilter,
            outputFormat = outputFormat,
            templateId = templateId
        )

        val opType = when (reportCategory) {
            ReportCategory.PLATFORM_COVERAGE -> CommandOperationType.REPORT_GENERATE_COVERAGE
            ReportCategory.STATISTICAL_INTELLIGENCE -> CommandOperationType.REPORT_GENERATE_STATISTICAL
            ReportCategory.DATA_QUALITY_INTEGRITY -> CommandOperationType.REPORT_DATA_QUALITY_FINDINGS
            ReportCategory.CROSS_PLATFORM_INTELLIGENCE -> CommandOperationType.REPORT_COMPARE_CROSS_PLATFORM_COVERAGE
            else -> CommandOperationType.REPORT_GENERATE_COMPREHENSIVE
        }

        val opSchedRes = schedulerService.createOrUpdateSchedule(
            request = ScheduleRequest(
                name = "Report: ${name.trim()}",
                operationType = opType,
                targetPlatform = platformFilter ?: "ALL",
                targetCategory = categoryFilter ?: "ALL",
                frequencyMinutes = safeMinutes,
                timezoneId = normTz,
                isEnabled = true,
                retryLimit = 2
            ),
            actorUid = actorUid,
            actorRole = actorRole
        )
        if (opSchedRes.isFailure) return Result.failure(opSchedRes.exceptionOrNull()!!)
        val opSched = opSchedRes.getOrThrow()

        val now = System.currentTimeMillis()
        val entity = ScheduledReportConfigEntity(
            scheduledReportId = "srpt-${UUID.randomUUID().toString().take(10)}",
            operationalScheduleId = opSched.scheduleId,
            name = name.trim(),
            reportCategory = reportCategory.id,
            outputFormat = outputFormat.id,
            templateId = templateId,
            platformFilter = platformFilter,
            categoryFilter = categoryFilter,
            configJson = cfg.toJsonString(),
            frequencyLabel = frequencyLabel.uppercase(),
            frequencyMinutes = safeMinutes,
            timezoneId = normTz,
            isEnabled = true,
            nextExecutionAtMs = opSched.nextExecutionAtMs,
            createdByUid = actorUid,
            createdByRole = actorRole.wireValue,
            createdAtMs = now,
            updatedAtMs = now
        )
        db.scheduledReportConfigDao().insert(entity)
        appendReportAudit(null, null, "SCHEDULE_CREATE", actorUid, actorRole, "SUCCEEDED", "Scheduled '${entity.name}' ($frequencyLabel, $normTz)")
        return Result.success(entity)
    }

    suspend fun toggleScheduledReport(
        scheduledReportId: String,
        enabled: Boolean,
        schedulerService: OperationalSchedulerService,
        actorUid: String,
        actorRole: UserRole
    ): Result<ScheduledReportConfigEntity> {
        if (!actorRole.canManagePlatforms()) {
            return Result.failure(SecurityException("Only Administrators can modify scheduled reports."))
        }
        val existing = db.scheduledReportConfigDao().getById(scheduledReportId)
            ?: return Result.failure(IllegalArgumentException("Scheduled report not found."))
        existing.operationalScheduleId?.let { opId ->
            schedulerService.setScheduleEnabled(opId, enabled, actorUid, actorRole)
        }
        val updated = existing.copy(isEnabled = enabled, updatedAtMs = System.currentTimeMillis())
        db.scheduledReportConfigDao().update(updated)
        appendReportAudit(null, null, "SCHEDULE_TOGGLE", actorUid, actorRole, "SUCCEEDED", "${existing.name} -> enabled=$enabled")
        return Result.success(updated)
    }

    suspend fun runScheduledReportNow(
        scheduledReportId: String,
        actorUid: String,
        actorRole: UserRole
    ): Result<Pair<ReportVersionEntity, ReportExportMetadataEntity?>> {
        if (!actorRole.canOperateObservations()) {
            return Result.failure(SecurityException("Role '${actorRole.label}' cannot execute scheduled reports."))
        }
        val sched = db.scheduledReportConfigDao().getById(scheduledReportId)
            ?: return Result.failure(IllegalArgumentException("Scheduled report not found."))
        val cfg = ReportConfiguration.fromJsonString(sched.configJson)
        val fmt = ReportOutputFormat.fromRaw(sched.outputFormat)
        val res = generateAndPersistReport(
            config = cfg,
            actorUid = actorUid,
            actorRole = actorRole,
            scheduleId = scheduledReportId,
            alsoExportFormat = fmt
        )
        val now = System.currentTimeMillis()
        val updated = if (res.isSuccess) {
            sched.copy(
                lastExecutionAtMs = now,
                lastExecutionStatus = res.getOrThrow().first.status,
                lastError = null,
                nextExecutionAtMs = now + sched.frequencyMinutes * 60_000L,
                updatedAtMs = now
            )
        } else {
            sched.copy(
                lastExecutionAtMs = now,
                lastExecutionStatus = ReportStatus.FAILED.name,
                lastError = res.exceptionOrNull()?.localizedMessage ?: "Generation/export failed",
                failureCount = sched.failureCount + 1,
                updatedAtMs = now
            )
        }
        db.scheduledReportConfigDao().update(updated)
        appendReportAudit(
            res.getOrNull()?.first?.reportId,
            res.getOrNull()?.first?.versionId,
            "SCHEDULE_RUN",
            actorUid,
            actorRole,
            if (res.isSuccess) "SUCCEEDED" else "FAILED",
            "Scheduled run '${sched.name}'"
        )
        return res
    }

    suspend fun getProvenanceForVersion(versionId: String) =
        db.reportEvidenceReferenceDao().getForVersion(versionId)

    suspend fun getVersionHistory(reportId: String) =
        db.reportVersionDao().getForReport(reportId)

    private suspend fun appendReportAudit(
        reportId: String?,
        versionId: String?,
        action: String,
        actorUid: String,
        actorRole: UserRole,
        outcome: String,
        details: String
    ) {
        runCatching {
            db.reportAuditRecordDao().append(
                ReportAuditRecordEntity(
                    reportAuditId = "raud-${UUID.randomUUID().toString().take(12)}",
                    reportId = reportId,
                    versionId = versionId,
                    action = action,
                    actorUid = actorUid,
                    actorRole = actorRole.wireValue,
                    outcome = outcome,
                    details = ExportSecretSanitizer.redactSecrets(details),
                    createdAtMs = System.currentTimeMillis()
                )
            )
        }
    }
}
