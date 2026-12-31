package com.example.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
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
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.local.ReportAuditRecordEntity
import com.example.data.local.ReportDefinitionEntity
import com.example.data.local.ReportEvidenceReferenceEntity
import com.example.data.local.ReportExecutionEntity
import com.example.data.local.ReportExportMetadataEntity
import com.example.data.local.ReportVersionEntity
import com.example.data.local.ScheduledReportConfigEntity
import com.example.data.phase9.Phase9Utils
import com.example.data.phase9.ReportCategory
import com.example.data.phase9.ReportConfiguration
import com.example.data.phase9.ReportOutputFormat
import com.example.ui.components.OmegaCard
import com.example.ui.components.StatusBadge
import com.example.ui.theme.OmegaCyan
import com.example.ui.theme.OmegaError
import com.example.ui.theme.OmegaSuccess
import com.example.ui.theme.OmegaTextMuted
import com.example.ui.theme.OmegaTextSecondary
import com.example.ui.theme.OmegaWarning

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ReportLibraryTab(
    definitions: List<ReportDefinitionEntity>,
    versions: List<ReportVersionEntity>,
    canOperate: Boolean,
    onRegenerate: (ReportDefinitionEntity) -> Unit,
    onExportVersion: (String, ReportOutputFormat) -> Unit,
    onInspectProvenance: (String) -> Unit
) {
    var searchQuery by remember { mutableStateOf("") }
    var sortNewest by remember { mutableStateOf(true) }
    var page by remember { mutableIntStateOf(0) }
    val pageSize = 10

    val filtered = remember(definitions, searchQuery, sortNewest) {
        val base = definitions.filter {
            searchQuery.isBlank() ||
                it.title.contains(searchQuery, true) ||
                it.reportCategory.contains(searchQuery, true) ||
                it.latestDatasetFingerprint.contains(searchQuery, true)
        }
        if (sortNewest) base.sortedByDescending { it.updatedAtMs } else base.sortedBy { it.title }
    }
    val pageCount = ((filtered.size + pageSize - 1) / pageSize).coerceAtLeast(1)
    val safePage = page.coerceIn(0, pageCount - 1)
    val pageItems = filtered.drop(safePage * pageSize).take(pageSize)

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        OutlinedTextField(
            value = searchQuery,
            onValueChange = { searchQuery = it; page = 0 },
            label = { Text("Search report title, category, or fingerprint") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth().testTag("rpt_library_search")
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            FilterChip(selected = sortNewest, onClick = { sortNewest = true }, label = { Text("Newest First") })
            FilterChip(selected = !sortNewest, onClick = { sortNewest = false }, label = { Text("A–Z Title") })
            Text("${filtered.size} report(s)", style = MaterialTheme.typography.labelSmall, color = OmegaTextMuted)
        }

        if (pageItems.isEmpty()) {
            OmegaCard {
                Text("No reports generated yet. Use Report Builder to generate a traceable, versioned intelligence report.", style = MaterialTheme.typography.bodySmall, color = OmegaTextMuted)
            }
        } else {
            pageItems.forEach { def ->
                val latestVer = versions.filter { it.reportId == def.reportId }.maxByOrNull { it.versionNumber }
                OmegaCard(modifier = Modifier.testTag("rpt_lib_${def.reportId}")) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(def.title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                            StatusBadge("v${def.latestVersionNumber}", OmegaCyan)
                        }
                        Text("${def.reportCategory} · ${def.latestStatus} · Updated ${Phase9Utils.formatIsoUtc(def.updatedAtMs)}", style = MaterialTheme.typography.labelSmall, color = OmegaTextMuted)
                        Text("Fingerprint: ${def.latestDatasetFingerprint}", style = MaterialTheme.typography.labelSmall, color = OmegaTextSecondary)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            if (canOperate) {
                                Button(
                                    onClick = { onRegenerate(def) },
                                    colors = ButtonDefaults.buttonColors(containerColor = OmegaCyan)
                                ) { Text("Regenerate (v${def.latestVersionNumber + 1})", color = Color(0xFF06131E)) }
                            }
                            if (latestVer != null) {
                                TextButton(onClick = { onInspectProvenance(latestVer.versionId) }) { Text("Provenance") }
                                if (canOperate) {
                                    TextButton(onClick = { onExportVersion(latestVer.versionId, ReportOutputFormat.PDF) }) { Text("PDF") }
                                    TextButton(onClick = { onExportVersion(latestVer.versionId, ReportOutputFormat.CSV) }) { Text("CSV") }
                                    TextButton(onClick = { onExportVersion(latestVer.versionId, ReportOutputFormat.JSON) }) { Text("JSON") }
                                    TextButton(onClick = { onExportVersion(latestVer.versionId, ReportOutputFormat.HTML) }) { Text("HTML") }
                                }
                            }
                        }
                    }
                }
            }
            if (pageCount > 1) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    TextButton(onClick = { page = (safePage - 1).coerceAtLeast(0) }, enabled = safePage > 0) { Text("Previous") }
                    Text("Page ${safePage + 1} of $pageCount", style = MaterialTheme.typography.labelSmall, color = OmegaTextMuted)
                    TextButton(onClick = { page = (safePage + 1).coerceAtMost(pageCount - 1) }, enabled = safePage < pageCount - 1) { Text("Next") }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ScheduledReportsTab(
    schedules: List<ScheduledReportConfigEntity>,
    canManageSchedules: Boolean,
    canOperate: Boolean,
    onCreateSchedule: (String, ReportCategory, ReportOutputFormat, String, Int, String) -> Unit,
    onToggle: (String, Boolean) -> Unit,
    onRunNow: (String) -> Unit
) {
    var name by remember { mutableStateOf("Weekly Intelligence Summary") }
    var category by remember { mutableStateOf(ReportCategory.COMPREHENSIVE_INTELLIGENCE) }
    var format by remember { mutableStateOf(ReportOutputFormat.PDF) }
    var freqLabel by remember { mutableStateOf("WEEKLY") }
    var tz by remember { mutableStateOf("UTC") }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        if (canManageSchedules) {
            OmegaCard {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Create Scheduled Report", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                    OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Schedule Name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("DAILY" to 1440, "WEEKLY" to 10080, "MONTHLY" to 43200).forEach { (lbl, _) ->
                            FilterChip(selected = freqLabel == lbl, onClick = { freqLabel = lbl }, label = { Text(lbl) })
                        }
                    }
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        ReportOutputFormat.entries.forEach { fmt ->
                            FilterChip(selected = format == fmt, onClick = { format = fmt }, label = { Text(fmt.label) })
                        }
                    }
                    OutlinedTextField(value = tz, onValueChange = { tz = it }, label = { Text("Timezone (e.g. UTC)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    Button(
                        onClick = {
                            val mins = when (freqLabel) { "DAILY" -> 1440; "MONTHLY" -> 43200; else -> 10080 }
                            onCreateSchedule(name, category, format, freqLabel, mins, tz)
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = OmegaCyan),
                        modifier = Modifier.testTag("rpt_create_schedule_btn")
                    ) { Text("Schedule Recurring Report", color = Color(0xFF06131E), fontWeight = FontWeight.SemiBold) }
                }
            }
        }

        if (schedules.isEmpty()) {
            OmegaCard {
                Text("No scheduled reports configured yet. Uses WorkManager locally with zero paid subscriptions.", style = MaterialTheme.typography.bodySmall, color = OmegaTextMuted)
            }
        } else {
            schedules.forEach { s ->
                OmegaCard {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Text(s.name, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                            Switch(checked = s.isEnabled, onCheckedChange = { if (canManageSchedules) onToggle(s.scheduledReportId, it) }, enabled = canManageSchedules)
                        }
                        Text("${s.frequencyLabel} (${s.timezoneId}) · ${s.outputFormat} · Next: ${Phase9Utils.formatIsoUtc(s.nextExecutionAtMs)}", style = MaterialTheme.typography.labelSmall, color = OmegaTextSecondary)
                        Text("Last Run: ${Phase9Utils.formatIsoUtc(s.lastExecutionAtMs)} · Status: ${s.lastExecutionStatus ?: "NEVER"} · Failures: ${s.failureCount}", style = MaterialTheme.typography.labelSmall, color = OmegaTextMuted)
                        if (!s.lastError.isNullOrBlank()) {
                            Text("Error: ${s.lastError}", style = MaterialTheme.typography.labelSmall, color = OmegaError)
                        }
                        if (canOperate) {
                            OutlinedButton(onClick = { onRunNow(s.scheduledReportId) }) { Text("Run / Retry Now") }
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun ExportHistoryTab(
    exports: List<ReportExportMetadataEntity>,
    executions: List<ReportExecutionEntity>
) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        if (exports.isEmpty() && executions.isEmpty()) {
            OmegaCard {
                Text("No report exports generated yet.", style = MaterialTheme.typography.bodySmall, color = OmegaTextMuted)
            }
        }
        exports.forEach { exp ->
            val ok = exp.exportStatus == "SUCCEEDED"
            OmegaCard(borderColor = if (ok) OmegaSuccess.copy(alpha = 0.4f) else OmegaError.copy(alpha = 0.5f)) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("${exp.reportTitle} (v${exp.versionNumber})", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                        StatusBadge("${exp.format} · ${exp.exportStatus}", if (ok) OmegaSuccess else OmegaError)
                    }
                    Text("File: ${exp.fileName.ifBlank { "N/A" }} (${exp.fileSizeBytes} B)", style = MaterialTheme.typography.labelSmall, color = OmegaTextSecondary)
                    Text("Validated=${exp.validationPassed} · SecretsStripped=${exp.secretsStripped} · SHA-256: ${exp.sha256Checksum.take(16).ifBlank { "N/A" }}", style = MaterialTheme.typography.labelSmall, color = OmegaTextMuted)
                    if (!exp.errorDetails.isNullOrBlank()) {
                        Text("Error: ${exp.errorDetails}", style = MaterialTheme.typography.labelSmall, color = OmegaError)
                    }
                }
            }
        }
    }
}

@Composable
internal fun ReportProvenanceTab(
    evidence: List<ReportEvidenceReferenceEntity>,
    auditRecords: List<ReportAuditRecordEntity>,
    selectedVersionId: String?
) {
    val shownEvidence = if (selectedVersionId != null) evidence.filter { it.versionId == selectedVersionId } else evidence
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        OmegaCard {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Evidence References (${shownEvidence.size})", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                if (shownEvidence.isEmpty()) {
                    Text("No evidence references recorded yet. Generate a report with 'Include Evidence References' enabled.", style = MaterialTheme.typography.bodySmall, color = OmegaTextMuted)
                } else {
                    shownEvidence.take(30).forEach { ev ->
                        Text("[${ev.referenceType}] ${ev.sourceEntityId} — ${ev.summaryNote}", style = MaterialTheme.typography.labelSmall, color = OmegaTextSecondary)
                    }
                }
            }
        }
        OmegaCard {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Immutable Report Audit Trail (${auditRecords.size})", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                if (auditRecords.isEmpty()) {
                    Text("No report audit records yet.", style = MaterialTheme.typography.bodySmall, color = OmegaTextMuted)
                } else {
                    auditRecords.take(30).forEach { aud ->
                        val color = when (aud.outcome) {
                            "SUCCEEDED" -> OmegaSuccess
                            "DENIED" -> OmegaWarning
                            else -> OmegaError
                        }
                        Text("[${aud.action} · ${aud.outcome}] ${aud.actorRole}: ${aud.details}", style = MaterialTheme.typography.labelSmall, color = color)
                    }
                }
            }
        }
    }
}
