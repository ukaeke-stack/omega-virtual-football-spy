package com.example.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SecondaryScrollableTabRow
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.local.PlatformEntity
import com.example.data.local.ReportAuditRecordEntity
import com.example.data.local.ReportDefinitionEntity
import com.example.data.local.ReportEvidenceReferenceEntity
import com.example.data.local.ReportExecutionEntity
import com.example.data.local.ReportExportMetadataEntity
import com.example.data.local.ReportTemplateEntity
import com.example.data.local.ReportVersionEntity
import com.example.data.local.ScheduledReportConfigEntity
import com.example.data.model.UserRole
import com.example.data.phase9.AnalyticsDashboardSnapshot
import com.example.data.phase9.ReportCategory
import com.example.data.phase9.ReportConfiguration
import com.example.data.phase9.ReportOutputFormat
import com.example.data.phase9.StructuredReportDocument
import com.example.ui.components.OmegaCard
import com.example.ui.components.SectionHeader
import com.example.ui.theme.OmegaCyan

/**
 * Phase 9: Complete 8-tab Analytics, Reporting & Intelligence Exports workspace.
 */
@Composable
fun AnalyticsReportingScreen(
    snapshot: AnalyticsDashboardSnapshot,
    platforms: List<PlatformEntity>,
    definitions: List<ReportDefinitionEntity>,
    templates: List<ReportTemplateEntity>,
    executions: List<ReportExecutionEntity>,
    versions: List<ReportVersionEntity>,
    exports: List<ReportExportMetadataEntity>,
    scheduledReports: List<ScheduledReportConfigEntity>,
    evidence: List<ReportEvidenceReferenceEntity>,
    auditRecords: List<ReportAuditRecordEntity>,
    previewDoc: StructuredReportDocument?,
    currentUserRole: UserRole,
    isBusy: Boolean = false,
    statusMessage: String? = null,
    initialTab: Int = 0,
    onRefreshDashboard: () -> Unit = {},
    onPreviewReport: (ReportConfiguration, () -> Unit) -> Unit = { _, _ -> },
    onGenerateReport: (ReportConfiguration, String?, ReportOutputFormat?) -> Unit = { _, _, _ -> },
    onExportVersion: (String, ReportOutputFormat) -> Unit = { _, _ -> },
    onSaveTemplate: (String, String, ReportConfiguration) -> Unit = { _, _, _ -> },
    onDuplicateTemplate: (String) -> Unit = {},
    onSetDefaultTemplate: (String) -> Unit = {},
    onDeleteTemplate: (String) -> Unit = {},
    onCreateSchedule: (String, ReportCategory, ReportOutputFormat, String, Int, String) -> Unit = { _, _, _, _, _, _ -> },
    onToggleSchedule: (String, Boolean) -> Unit = { _, _ -> },
    onRunScheduleNow: (String) -> Unit = {},
    onDismissStatus: () -> Unit = {}
) {
    val tabs = listOf("Overview", "Builder", "Templates", "Preview", "Library", "Scheduled", "Exports", "Provenance")
    var selectedTab by remember(initialTab) { mutableIntStateOf(initialTab.coerceIn(0, tabs.lastIndex)) }
    var activeBuilderConfig by remember { mutableStateOf(ReportConfiguration()) }
    var selectedProvenanceVersionId by remember { mutableStateOf<String?>(null) }

    val canOperate = currentUserRole.canOperateObservations()
    val canAdmin = currentUserRole.canManagePlatforms()

    LaunchedEffect(Unit) { onRefreshDashboard() }

    Column(modifier = Modifier.fillMaxSize().testTag("analytics_reporting_screen")) {
        Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)) {
            SectionHeader(
                title = "Analytics & Reporting",
                subtitle = "Unified intelligence dashboard, report builder, templates, scheduled exports & provenance · Phase 9"
            )
            if (!statusMessage.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(8.dp))
                OmegaCard(borderColor = OmegaCyan.copy(alpha = 0.5f)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(statusMessage, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                        TextButton(onClick = onDismissStatus) { Text("Dismiss") }
                    }
                }
            }
        }

        SecondaryScrollableTabRow(selectedTabIndex = selectedTab, edgePadding = 12.dp) {
            tabs.forEachIndexed { idx, label ->
                Tab(
                    selected = selectedTab == idx,
                    onClick = { selectedTab = idx },
                    text = { Text(label, maxLines = 1) },
                    modifier = Modifier.testTag("rpt_tab_${label.lowercase()}")
                )
            }
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                when (selectedTab) {
                    0 -> AnalyticsOverviewTab(
                        snapshot = snapshot,
                        onRefresh = onRefreshDashboard,
                        onOpenBuilder = { selectedTab = 1 }
                    )

                    1 -> ReportBuilderTab(
                        initialConfig = activeBuilderConfig,
                        platforms = platforms,
                        canGenerate = canOperate,
                        isBusy = isBusy,
                        onPreview = { cfg ->
                            activeBuilderConfig = cfg
                            onPreviewReport(cfg) { selectedTab = 3 }
                        },
                        onGenerateAndExport = { cfg ->
                            activeBuilderConfig = cfg
                            onGenerateReport(cfg, null, cfg.outputFormat)
                        },
                        onSaveTemplate = onSaveTemplate
                    )

                    2 -> ReportTemplatesTab(
                        templates = templates,
                        canEdit = canOperate,
                        canDelete = canAdmin,
                        onApplyTemplate = { cfg ->
                            activeBuilderConfig = cfg
                            selectedTab = 1
                        },
                        onDuplicate = onDuplicateTemplate,
                        onSetDefault = onSetDefaultTemplate,
                        onDelete = onDeleteTemplate
                    )

                    3 -> ReportPreviewTab(
                        doc = previewDoc,
                        canExport = canOperate,
                        onExportFormat = { fmt ->
                            previewDoc?.let { d ->
                                onGenerateReport(d.config, d.reportId.takeIf { it != "preview" }, fmt)
                            }
                        },
                        onGoToBuilder = { selectedTab = 1 }
                    )

                    4 -> ReportLibraryTab(
                        definitions = definitions,
                        versions = versions,
                        canOperate = canOperate,
                        onRegenerate = { def ->
                            val cfg = ReportConfiguration.fromJsonString(def.configJson)
                            onGenerateReport(cfg, def.reportId, cfg.outputFormat)
                        },
                        onExportVersion = onExportVersion,
                        onInspectProvenance = { vid ->
                            selectedProvenanceVersionId = vid
                            selectedTab = 7
                        }
                    )

                    5 -> ScheduledReportsTab(
                        schedules = scheduledReports,
                        canManageSchedules = canAdmin,
                        canOperate = canOperate,
                        onCreateSchedule = onCreateSchedule,
                        onToggle = onToggleSchedule,
                        onRunNow = onRunScheduleNow
                    )

                    6 -> ExportHistoryTab(
                        exports = exports,
                        executions = executions
                    )

                    7 -> ReportProvenanceTab(
                        evidence = evidence,
                        auditRecords = auditRecords,
                        selectedVersionId = selectedProvenanceVersionId
                    )
                }
            }
        }
    }
}
