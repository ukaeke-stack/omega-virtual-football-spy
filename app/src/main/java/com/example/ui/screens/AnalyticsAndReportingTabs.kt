package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.local.PlatformEntity
import com.example.data.local.ReportTemplateEntity
import com.example.data.model.EventVerificationStatus
import com.example.data.model.VirtualCategory
import com.example.data.phase9.AnalyticsDashboardSnapshot
import com.example.data.phase9.ReportCategory
import com.example.data.phase9.ReportConfiguration
import com.example.data.phase9.ReportContentKind
import com.example.data.phase9.ReportOutputFormat
import com.example.data.phase9.StructuredReportDocument
import com.example.ui.components.OmegaCard
import com.example.ui.components.StatusBadge
import com.example.ui.theme.OmegaCyan
import com.example.ui.theme.OmegaError
import com.example.ui.theme.OmegaSuccess
import com.example.ui.theme.OmegaSurfaceOutline
import com.example.ui.theme.OmegaTextMuted
import com.example.ui.theme.OmegaTextSecondary
import com.example.ui.theme.OmegaWarning

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun AnalyticsOverviewTab(
    snapshot: AnalyticsDashboardSnapshot,
    onRefresh: () -> Unit,
    onOpenBuilder: () -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        if (snapshot.crossPlatform.verifiedDataPlatforms == 0) {
            OmegaCard(borderColor = OmegaWarning.copy(alpha = 0.55f)) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    StatusBadge("SOURCES UNCONFIGURED / NO VERIFIED LIVE DATA", OmegaWarning)
                    Text(
                        "Analytics and reports reflect stored database records only. External platforms without verified feeds remain NOT_CONFIGURED / NO_DATA.",
                        style = MaterialTheme.typography.bodySmall,
                        color = OmegaTextSecondary
                    )
                }
            }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(
                onClick = onRefresh,
                border = BorderStroke(1.dp, OmegaSurfaceOutline),
                modifier = Modifier.testTag("rpt_refresh_dashboard_btn")
            ) { Text("Refresh Metrics") }
            Button(
                onClick = onOpenBuilder,
                colors = ButtonDefaults.buttonColors(containerColor = OmegaCyan),
                modifier = Modifier.testTag("rpt_open_builder_btn")
            ) { Text("Build Report", color = Color(0xFF06131E), fontWeight = FontWeight.SemiBold) }
        }

        // A. Historical Data Intelligence
        OmegaCard {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("A. Historical Data Intelligence", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                Text("Coverage: ${snapshot.timeCoverageLabel}", style = MaterialTheme.typography.labelSmall, color = OmegaTextMuted)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    RptMetricChip("Total Events", "${snapshot.historical.totalEvents}", OmegaCyan)
                    RptMetricChip("Verified Done", "${snapshot.historical.verifiedCompletedEvents}", OmegaSuccess)
                    RptMetricChip("Observations", "${snapshot.historical.totalObservations}", OmegaCyan)
                    RptMetricChip("Reports Saved", "${snapshot.totalReportsGenerated}", OmegaSuccess)
                }
                Text("Quality: ${snapshot.historical.dataQualitySummary}", style = MaterialTheme.typography.bodySmall, color = OmegaTextSecondary)
            }
        }
        OmegaChartCard(snapshot.historical.growthSeries, OmegaCyan)
        OmegaChartCard(snapshot.historical.categoryChart, OmegaSuccess)
        OmegaChartCard(snapshot.historical.scorelineChart, OmegaCyan)
        OmegaChartCard(snapshot.historical.goalDistChart, OmegaWarning)

        // B. Pattern Intelligence
        OmegaCard {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("B. Pattern Intelligence", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    RptMetricChip("Patterns", "${snapshot.patterns.totalPatterns}", OmegaCyan)
                    RptMetricChip("Team Profiles", "${snapshot.patterns.teamProfilesCount}", OmegaSuccess)
                    RptMetricChip("H2H Summaries", "${snapshot.patterns.headToHeadCount}", OmegaCyan)
                    RptMetricChip("Sequences", "${snapshot.patterns.sequencesCount}", OmegaWarning)
                    RptMetricChip("Anomalies", "${snapshot.patterns.anomaliesCount}", if (snapshot.patterns.anomaliesCount > 0) OmegaWarning else OmegaTextMuted)
                }
                Text("Latest Analysis Status: ${snapshot.patterns.latestExecutionStatus}", style = MaterialTheme.typography.bodySmall, color = OmegaTextSecondary)
            }
        }
        OmegaChartCard(snapshot.patterns.discoveryHistoryChart, OmegaCyan)

        // C. Advanced Statistical Intelligence
        OmegaCard {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("C. Advanced Statistical Intelligence", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    RptMetricChip("Runs", "${snapshot.statistical.executionCount}", OmegaCyan)
                    RptMetricChip("Distributions", "${snapshot.statistical.distributionsCount}", OmegaSuccess)
                    RptMetricChip("Bayesian", "${snapshot.statistical.bayesianCount}", OmegaCyan)
                    RptMetricChip("Temporal", "${snapshot.statistical.temporalCount}", OmegaWarning)
                    RptMetricChip("Transitions", "${snapshot.statistical.transitionCount}", OmegaCyan)
                    RptMetricChip("Monte Carlo*", "${snapshot.statistical.monteCarloCount}", OmegaWarning)
                }
                Text("Latest Reliability: ${snapshot.statistical.latestReliabilityRating} · *Monte Carlo outputs are simulated only.", style = MaterialTheme.typography.labelSmall, color = OmegaTextSecondary)
            }
        }
        OmegaChartCard(snapshot.statistical.bayesianChart, OmegaCyan)
        OmegaChartCard(snapshot.statistical.rollingAvgChart, OmegaWarning)
        OmegaChartCard(snapshot.statistical.transitionChart, OmegaCyan)

        // D. Cross-Platform Intelligence
        OmegaCard {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("D. Cross-Platform Intelligence", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    RptMetricChip("Platforms", "${snapshot.crossPlatform.verifiedDataPlatforms}/${snapshot.crossPlatform.registeredPlatforms} verified", OmegaCyan)
                    RptMetricChip("Approved Links", "${snapshot.crossPlatform.approvedIdentities}", OmegaSuccess)
                    RptMetricChip("Pending", "${snapshot.crossPlatform.unresolvedCandidates}", OmegaWarning)
                    RptMetricChip("Discrepancies", "${snapshot.crossPlatform.totalDiscrepancies}", if (snapshot.crossPlatform.totalDiscrepancies > 0) OmegaError else OmegaTextMuted)
                    RptMetricChip("Sync Metrics", "${snapshot.crossPlatform.syncMeasurements}", OmegaCyan)
                }
            }
        }
        OmegaChartCard(snapshot.crossPlatform.coverageChart, OmegaSuccess)
        OmegaChartCard(snapshot.crossPlatform.discrepancyChart, OmegaError)
        OmegaChartCard(snapshot.crossPlatform.syncChart, OmegaCyan)

        // E. Operational Intelligence
        OmegaCard {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("E. Operational Intelligence", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    RptMetricChip("Commands", "${snapshot.operational.totalCommands}", OmegaCyan)
                    RptMetricChip("Succeeded Jobs", "${snapshot.operational.succeededJobs}", OmegaSuccess)
                    RptMetricChip("Failed Jobs", "${snapshot.operational.failedJobs}", if (snapshot.operational.failedJobs > 0) OmegaError else OmegaTextMuted)
                    RptMetricChip("Schedules", "${snapshot.operational.activeSchedules}", OmegaCyan)
                    RptMetricChip("Conn Tests", "${snapshot.operational.connectionTests}", OmegaWarning)
                    RptMetricChip("Warnings", "${snapshot.operational.warningActivities}", OmegaWarning)
                }
            }
        }
        OmegaChartCard(snapshot.operational.executionActivityChart, OmegaCyan)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ReportBuilderTab(
    initialConfig: ReportConfiguration,
    platforms: List<PlatformEntity>,
    canGenerate: Boolean,
    isBusy: Boolean,
    onPreview: (ReportConfiguration) -> Unit,
    onGenerateAndExport: (ReportConfiguration) -> Unit,
    onSaveTemplate: (String, String, ReportConfiguration) -> Unit
) {
    var title by remember(initialConfig) { mutableStateOf(initialConfig.title) }
    var reportCategory by remember(initialConfig) { mutableStateOf(initialConfig.reportCategory) }
    var platformFilter by remember(initialConfig) { mutableStateOf(initialConfig.platformFilter) }
    var categoryFilter by remember(initialConfig) { mutableStateOf(initialConfig.categoryFilter) }
    var verificationFilter by remember(initialConfig) { mutableStateOf(initialConfig.verificationStatusFilter) }
    var outputFormat by remember(initialConfig) { mutableStateOf(initialConfig.outputFormat) }
    var includeCharts by remember(initialConfig) { mutableStateOf(initialConfig.includeCharts) }
    var includeTables by remember(initialConfig) { mutableStateOf(initialConfig.includeTables) }
    var includeEvidence by remember(initialConfig) { mutableStateOf(initialConfig.includeEvidence) }
    var includeMethodology by remember(initialConfig) { mutableStateOf(initialConfig.includeMethodology) }

    val currentConfig = ReportConfiguration(
        title = title,
        reportCategory = reportCategory,
        platformFilter = platformFilter,
        categoryFilter = categoryFilter,
        verificationStatusFilter = verificationFilter,
        includeHistoricalScope = true,
        includeStatisticalScope = true,
        includeCrossPlatformScope = true,
        includeCharts = includeCharts,
        includeTables = includeTables,
        includeEvidence = includeEvidence,
        includeMethodology = includeMethodology,
        outputFormat = outputFormat,
        templateId = initialConfig.templateId
    )

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        OmegaCard {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Report Builder Configuration", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("Report Title") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("rpt_builder_title_input")
                )

                Text("Report Type", style = MaterialTheme.typography.labelMedium, color = OmegaTextSecondary)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    ReportCategory.entries.forEach { cat ->
                        FilterChip(
                            selected = reportCategory == cat,
                            onClick = {
                                reportCategory = cat
                                if (title.isBlank() || ReportCategory.entries.any { it.label == title }) {
                                    title = cat.label
                                }
                            },
                            label = { Text(cat.shortLabel) }
                        )
                    }
                }

                Text("Platform Scope", style = MaterialTheme.typography.labelMedium, color = OmegaTextSecondary)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    FilterChip(selected = platformFilter == null, onClick = { platformFilter = null }, label = { Text("All Platforms") })
                    platforms.forEach { p ->
                        FilterChip(selected = platformFilter == p.platformId, onClick = { platformFilter = p.platformId }, label = { Text(p.name) })
                    }
                }

                Text("Virtual Football Category", style = MaterialTheme.typography.labelMedium, color = OmegaTextSecondary)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    FilterChip(selected = categoryFilter == null, onClick = { categoryFilter = null }, label = { Text("All Categories") })
                    VirtualCategory.entries.forEach { vc ->
                        FilterChip(selected = categoryFilter == vc.id, onClick = { categoryFilter = vc.id }, label = { Text(vc.shortName) })
                    }
                }

                Text("Verification Filter", style = MaterialTheme.typography.labelMedium, color = OmegaTextSecondary)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    FilterChip(selected = verificationFilter == null, onClick = { verificationFilter = null }, label = { Text("Any Status") })
                    listOf(EventVerificationStatus.VERIFIED, EventVerificationStatus.PENDING_VERIFICATION).forEach { vs ->
                        FilterChip(selected = verificationFilter == vs.name, onClick = { verificationFilter = vs.name }, label = { Text(vs.label) })
                    }
                }

                Text("Output Format", style = MaterialTheme.typography.labelMedium, color = OmegaTextSecondary)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    ReportOutputFormat.entries.forEach { fmt ->
                        FilterChip(
                            selected = outputFormat == fmt,
                            onClick = { outputFormat = fmt },
                            label = { Text(fmt.label) },
                            modifier = Modifier.testTag("rpt_format_${fmt.id.lowercase()}")
                        )
                    }
                }

                ToggleLine("Include Charts & Visualizations", includeCharts) { includeCharts = it }
                ToggleLine("Include Statistical & Event Tables", includeTables) { includeTables = it }
                ToggleLine("Include Evidence References", includeEvidence) { includeEvidence = it }
                ToggleLine("Include Methodology & Limitations", includeMethodology) { includeMethodology = it }

                Spacer(modifier = Modifier.height(4.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = { onPreview(currentConfig) },
                        enabled = !isBusy,
                        modifier = Modifier.testTag("rpt_preview_btn")
                    ) { Text("Preview Report") }

                    Button(
                        onClick = { onGenerateAndExport(currentConfig) },
                        enabled = canGenerate && !isBusy,
                        colors = ButtonDefaults.buttonColors(containerColor = OmegaCyan),
                        modifier = Modifier.testTag("rpt_generate_btn")
                    ) {
                        Text(if (isBusy) "Generating..." else "Generate & Export ${outputFormat.label}", color = Color(0xFF06131E), fontWeight = FontWeight.SemiBold)
                    }

                    OutlinedButton(
                        onClick = { onSaveTemplate(title.ifBlank { reportCategory.label }, "Saved from Report Builder", currentConfig) },
                        enabled = canGenerate && !isBusy,
                        modifier = Modifier.testTag("rpt_save_template_btn")
                    ) { Text("Save as Template") }
                }
                if (!canGenerate) {
                    Text("Read-only role can preview permitted reports but cannot generate, export, or save templates.", style = MaterialTheme.typography.labelSmall, color = OmegaWarning)
                }
            }
        }
    }
}

@Composable
internal fun ReportTemplatesTab(
    templates: List<ReportTemplateEntity>,
    canEdit: Boolean,
    canDelete: Boolean,
    onApplyTemplate: (ReportConfiguration) -> Unit,
    onDuplicate: (String) -> Unit,
    onSetDefault: (String) -> Unit,
    onDelete: (String) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        if (templates.isEmpty()) {
            OmegaCard {
                Text("No saved report templates yet.", style = MaterialTheme.typography.bodySmall, color = OmegaTextMuted)
            }
        } else {
            templates.forEach { tpl ->
                OmegaCard(modifier = Modifier.testTag("rpt_tpl_${tpl.templateId}")) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(tpl.name, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                            if (tpl.isDefault) StatusBadge("DEFAULT", OmegaSuccess)
                            else if (tpl.isSystemTemplate) StatusBadge("SYSTEM", OmegaCyan)
                        }
                        Text(tpl.description, style = MaterialTheme.typography.bodySmall, color = OmegaTextSecondary)
                        Text("Category: ${tpl.reportCategory} · Default Format: ${tpl.defaultFormat}", style = MaterialTheme.typography.labelSmall, color = OmegaTextMuted)
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Button(
                                onClick = {
                                    onApplyTemplate(ReportConfiguration.fromJsonString(tpl.configJson).copy(templateId = tpl.templateId))
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = OmegaCyan)
                            ) { Text("Use", color = Color(0xFF06131E)) }
                            if (canEdit) {
                                TextButton(onClick = { onDuplicate(tpl.templateId) }) { Text("Duplicate") }
                            }
                            if (canDelete && !tpl.isDefault) {
                                TextButton(onClick = { onSetDefault(tpl.templateId) }) { Text("Set Default") }
                            }
                            if (canDelete && !tpl.isSystemTemplate) {
                                TextButton(onClick = { onDelete(tpl.templateId) }) { Text("Delete", color = OmegaError) }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun ReportPreviewTab(
    doc: StructuredReportDocument?,
    canExport: Boolean,
    onExportFormat: (ReportOutputFormat) -> Unit,
    onGoToBuilder: () -> Unit
) {
    if (doc == null) {
        OmegaCard {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("No Report Preview Loaded", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                Text("Open the Report Builder and tap Preview Report to inspect findings, tables, charts, exclusions, and limitations before exporting.", style = MaterialTheme.typography.bodySmall, color = OmegaTextSecondary)
                Button(onClick = onGoToBuilder, colors = ButtonDefaults.buttonColors(containerColor = OmegaCyan)) {
                    Text("Open Report Builder", color = Color(0xFF06131E))
                }
            }
        }
        return
    }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        OmegaCard(borderColor = OmegaCyan.copy(alpha = 0.5f)) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    StatusBadge(doc.status.name, if (doc.status.name == "COMPLETED") OmegaSuccess else OmegaWarning)
                    StatusBadge("v${doc.versionNumber}", OmegaCyan)
                }
                Text(doc.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Text("Fingerprint: ${doc.datasetFingerprint} · Role: ${doc.generatedByRole}", style = MaterialTheme.typography.labelSmall, color = OmegaTextMuted)
                Text(doc.executiveSummary, style = MaterialTheme.typography.bodySmall, color = OmegaTextSecondary)
                Text("Reliability: ${doc.reliabilitySummary}", style = MaterialTheme.typography.labelSmall, color = OmegaCyan)
                if (canExport) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        ReportOutputFormat.entries.forEach { fmt ->
                            OutlinedButton(onClick = { onExportFormat(fmt) }) { Text(fmt.label) }
                        }
                    }
                }
            }
        }

        doc.findings.forEach { f ->
            val badgeColor = when (f.contentKind) {
                ReportContentKind.OBSERVED_FACT -> OmegaSuccess
                ReportContentKind.CALCULATED_STATISTIC -> OmegaCyan
                ReportContentKind.SIMULATED_RESULT -> OmegaWarning
                ReportContentKind.UNVERIFIED_INFORMATION -> OmegaError
                else -> OmegaCyan
            }
            OmegaCard {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    StatusBadge(f.contentKind.label, badgeColor)
                    Text("${f.title}: ${f.metricValue}", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                    Text(f.detail, style = MaterialTheme.typography.bodySmall, color = OmegaTextSecondary)
                    Text("Sample size n=${f.sampleSize} ${if (f.evidenceRef.isNotBlank()) "· ref: ${f.evidenceRef}" else ""}", style = MaterialTheme.typography.labelSmall, color = OmegaTextMuted)
                }
            }
        }

        doc.charts.forEach { chart -> OmegaChartCard(chart, OmegaCyan) }

        OmegaCard {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Methodology & Limitations", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                Text(doc.methodology, style = MaterialTheme.typography.bodySmall, color = OmegaTextSecondary)
                Text(
                    "Exclusions: examined=${doc.exclusions.totalExamined}, included=${doc.exclusions.totalIncluded}, excluded=${doc.exclusions.totalExcluded}",
                    style = MaterialTheme.typography.labelSmall,
                    color = OmegaTextMuted
                )
                doc.limitations.forEach { lim ->
                    Text("• $lim", style = MaterialTheme.typography.labelSmall, color = OmegaWarning)
                }
            }
        }
    }
}

@Composable
private fun ToggleLine(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, style = MaterialTheme.typography.bodySmall, color = OmegaTextSecondary, modifier = Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = onChange)
    }
}

@Composable
internal fun RptMetricChip(label: String, value: String, color: Color) {
    OmegaCard(borderColor = color.copy(alpha = 0.45f)) {
        Column(modifier = Modifier.padding(horizontal = 4.dp)) {
            Text(label, style = MaterialTheme.typography.labelSmall, color = OmegaTextMuted)
            Text(value, style = MaterialTheme.typography.titleSmall, color = color, fontWeight = FontWeight.Bold)
        }
    }
}
