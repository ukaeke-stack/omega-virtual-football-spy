package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.local.CrossPlatformEventIdentityEntity
import com.example.data.local.CrossPlatformIntelligenceReportEntity
import com.example.data.local.CrossPlatformMatchCandidateEntity
import com.example.data.local.CrossPlatformReviewDecisionEntity
import com.example.data.local.EventDiscrepancyRecordEntity
import com.example.data.local.HistoricalEventRecordEntity
import com.example.data.local.ObservationSynchronizationEntity
import com.example.data.phase8.CrossPlatformPatternFinding
import com.example.data.phase8.DiscrepancySeverity
import com.example.data.phase8.Phase8Utils
import com.example.ui.components.OmegaCard
import com.example.ui.components.StatusBadge
import com.example.ui.theme.OmegaCyan
import com.example.ui.theme.OmegaError
import com.example.ui.theme.OmegaSuccess
import com.example.ui.theme.OmegaSurfaceOutline
import com.example.ui.theme.OmegaTextMuted
import com.example.ui.theme.OmegaTextSecondary
import com.example.ui.theme.OmegaWarning
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun IdentityReviewDecisionHistoryCard(decision: CrossPlatformReviewDecisionEntity) {
    OmegaCard(borderColor = OmegaSurfaceOutline) {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(decision.action, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, color = OmegaCyan)
                Text(Phase8Utils.formatUtcOrUnknown(decision.decidedAtMs), style = MaterialTheme.typography.labelSmall, color = OmegaTextMuted)
            }
            Text(
                "${decision.previousState} → ${decision.newState} · By ${decision.actorRole} (${decision.actorUid.take(12)})",
                style = MaterialTheme.typography.bodySmall,
                color = OmegaTextSecondary
            )
            Text("Reason: ${decision.reason}", style = MaterialTheme.typography.bodySmall)
            Text("Audit Ref: ${decision.auditRef} · Candidate: ${decision.candidateId}", style = MaterialTheme.typography.labelSmall, color = OmegaTextMuted)
        }
    }
}

@Composable
internal fun EventComparisonPairCard(
    candidate: CrossPlatformMatchCandidateEntity,
    eventA: HistoricalEventRecordEntity?,
    eventB: HistoricalEventRecordEntity?
) {
    OmegaCard(modifier = Modifier.testTag("cp_compare_card_${candidate.candidateId}")) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(
                    "${candidate.eventALabel} (${candidate.categoryId})",
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold
                )
                StatusBadge(candidate.reviewStatus, reviewStatusColor(candidate.reviewStatus))
            }
            ComparisonRow("Platform", candidate.platformAId.uppercase(Locale.US), candidate.platformBId.uppercase(Locale.US))
            ComparisonRow("Source Event ID", candidate.sourceEventAId ?: candidate.eventAId, candidate.sourceEventBId ?: candidate.eventBId)
            ComparisonRow("Raw Teams", eventA?.let { "${it.homeTeamRaw} vs ${it.awayTeamRaw}" } ?: candidate.eventALabel, eventB?.let { "${it.homeTeamRaw} vs ${it.awayTeamRaw}" } ?: candidate.eventBLabel)
            ComparisonRow("Score", eventA?.let { if (it.homeScore != null && it.awayScore != null) "${it.homeScore}-${it.awayScore}" else "N/A" } ?: "N/A", eventB?.let { if (it.homeScore != null && it.awayScore != null) "${it.homeScore}-${it.awayScore}" else "N/A" } ?: "N/A")
            ComparisonRow("Lifecycle", eventA?.eventStatusNormalized ?: "Unknown", eventB?.eventStatusNormalized ?: "Unknown")
            ComparisonRow("EVENT_TIME", Phase8Utils.formatUtcOrUnknown(eventA?.scheduledKickoffMs), Phase8Utils.formatUtcOrUnknown(eventB?.scheduledKickoffMs))
            ComparisonRow("LAST_OBSERVED", Phase8Utils.formatUtcOrUnknown(eventA?.latestObservedAtMs), Phase8Utils.formatUtcOrUnknown(eventB?.latestObservedAtMs))
            ComparisonRow("Verification", eventA?.verificationStatus ?: "N/A", eventB?.verificationStatus ?: "N/A")
            ComparisonRow("Observations", (eventA?.observationCount ?: 0).toString(), (eventB?.observationCount ?: 0).toString())
        }
    }
}

@Composable
private fun ComparisonRow(field: String, valA: String, valB: String) {
    val differs = valA != valB && valA != "N/A" && valB != "N/A" && field != "Platform" && field != "Source Event ID"
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(field, style = MaterialTheme.typography.labelSmall, color = OmegaTextMuted, modifier = Modifier.weight(0.28f))
        Text(valA, style = MaterialTheme.typography.labelSmall, color = if (differs) OmegaWarning else OmegaTextSecondary, modifier = Modifier.weight(0.36f))
        Text(valB, style = MaterialTheme.typography.labelSmall, color = if (differs) OmegaWarning else OmegaTextSecondary, modifier = Modifier.weight(0.36f))
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun SynchronizationCard(row: ObservationSynchronizationEntity) {
    OmegaCard(modifier = Modifier.testTag("cp_sync_card_${row.syncId}")) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(
                    "${row.platformAId.uppercase(Locale.US)} ↔ ${row.platformBId.uppercase(Locale.US)} · ${row.eventLabel}",
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f)
                )
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                StatusBadge(if (row.stateSynchronized) "STATE SYNCED" else "STATE DIFF", if (row.stateSynchronized) OmegaSuccess else OmegaWarning)
                StatusBadge(if (row.scoreSynchronized) "SCORE SYNCED" else "SCORE DIFF", if (row.scoreSynchronized) OmegaSuccess else OmegaError)
                StatusBadge("FirstObs Δ: ${Phase8Utils.formatDeltaMs(row.firstObservedDeltaMs)}", OmegaCyan)
            }
            ComparisonRow("EVENT_TIME", Phase8Utils.formatUtcOrUnknown(row.eventTimeAMs), Phase8Utils.formatUtcOrUnknown(row.eventTimeBMs))
            ComparisonRow("SOURCE_PUBLISHED", Phase8Utils.formatUtcOrUnknown(row.sourcePublishedTimeAMs), Phase8Utils.formatUtcOrUnknown(row.sourcePublishedTimeBMs))
            ComparisonRow("FIRST_OBSERVED", Phase8Utils.formatUtcOrUnknown(row.firstObservedAMs), Phase8Utils.formatUtcOrUnknown(row.firstObservedBMs))
            ComparisonRow("LAST_OBSERVED", Phase8Utils.formatUtcOrUnknown(row.lastObservedAMs), Phase8Utils.formatUtcOrUnknown(row.lastObservedBMs))
            ComparisonRow("DATA_RETRIEVAL", Phase8Utils.formatUtcOrUnknown(row.dataRetrievalTimeAMs), Phase8Utils.formatUtcOrUnknown(row.dataRetrievalTimeBMs))
            Text(
                "Obs Freq: ${row.observationCountA} vs ${row.observationCountB} · Max Gap: ${Phase8Utils.formatDeltaMs(row.missingObservationGapMs)} · " +
                    "Retrieval Delay: ${Phase8Utils.formatDeltaMs(row.retrievalDelayAMs)} / ${Phase8Utils.formatDeltaMs(row.retrievalDelayBMs)}",
                style = MaterialTheme.typography.labelSmall,
                color = OmegaTextMuted
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun DiscrepancyCard(d: EventDiscrepancyRecordEntity) {
    val sevColor = when (DiscrepancySeverity.fromRaw(d.severity)) {
        DiscrepancySeverity.CRITICAL -> OmegaError
        DiscrepancySeverity.HIGH -> OmegaError
        DiscrepancySeverity.MEDIUM -> OmegaWarning
        DiscrepancySeverity.LOW -> OmegaCyan
    }
    OmegaCard(borderColor = sevColor.copy(alpha = 0.5f), modifier = Modifier.testTag("cp_disc_card_${d.discrepancyId}")) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text(d.discrepancyType.replace("_", " "), style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, color = sevColor)
                StatusBadge(d.severity, sevColor)
            }
            Text(
                "${d.platformAId.uppercase(Locale.US)}: ${d.valueA}   vs   ${d.platformBId.uppercase(Locale.US)}: ${d.valueB}",
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                "Field: ${d.fieldName} · Category: ${d.categoryId} · Δ=${Phase8Utils.formatDeltaMs(d.deltaMs)}",
                style = MaterialTheme.typography.labelSmall,
                color = OmegaTextSecondary
            )
            Text(
                "Observed: ${Phase8Utils.formatUtcOrUnknown(d.observedAMs)} vs ${Phase8Utils.formatUtcOrUnknown(d.observedBMs)}",
                style = MaterialTheme.typography.labelSmall,
                color = OmegaTextMuted
            )
            Text(d.evidenceSummary, style = MaterialTheme.typography.bodySmall, color = OmegaTextSecondary)
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun CrossPlatformPatternCard(p: CrossPlatformPatternFinding) {
    val statusColor = when (p.status) {
        "COMPARABLE" -> OmegaSuccess
        "INSUFFICIENT_DATA" -> OmegaWarning
        else -> OmegaCyan
    }
    OmegaCard(modifier = Modifier.testTag("cp_pattern_card_${p.id}")) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(p.title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                StatusBadge(p.status, statusColor)
            }
            Text(p.scopeLabel, style = MaterialTheme.typography.labelSmall, color = OmegaCyan)
            Text(p.metricSummary, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Medium)
            Text(p.detail, style = MaterialTheme.typography.bodySmall, color = OmegaTextSecondary)
            Text("Limitation: ${p.limitation}", style = MaterialTheme.typography.labelSmall, color = OmegaTextMuted)
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun IntelligenceReportCard(
    report: CrossPlatformIntelligenceReportEntity,
    onPreview: () -> Unit
) {
    OmegaCard(modifier = Modifier.testTag("cp_report_card_${report.reportId}")) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(report.title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                StatusBadge(report.format, OmegaCyan)
            }
            Text(
                "ID: ${report.reportId} · Records: ${report.recordsIncluded} · ${Phase8Utils.formatUtcOrUnknown(report.generatedAtMs)}",
                style = MaterialTheme.typography.labelSmall,
                color = OmegaTextSecondary
            )
            Text("Scope: ${report.datasetScope} | Platforms: ${report.platformsIncludedCsv}", style = MaterialTheme.typography.labelSmall, color = OmegaTextMuted)
            Text("Exclusions: ${report.exclusionsSummary}", style = MaterialTheme.typography.labelSmall, color = OmegaTextMuted)
            Text("SHA-256: ${report.contentSha256.take(24)}…", style = MaterialTheme.typography.labelSmall, color = OmegaCyan)
            OutlinedButton(
                onClick = onPreview,
                border = BorderStroke(1.dp, OmegaSurfaceOutline),
                modifier = Modifier.testTag("cp_preview_report_${report.reportId}")
            ) {
                Text("Inspect Report Payload")
            }
        }
    }
}

@Composable
internal fun ApprovedIdentitySummaryCard(identity: CrossPlatformEventIdentityEntity) {
    OmegaCard(borderColor = OmegaSuccess.copy(alpha = 0.4f)) {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(identity.canonicalLabel, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                StatusBadge(identity.identityStatus, if (identity.identityStatus == "ACTIVE_APPROVED") OmegaSuccess else OmegaWarning)
            }
            Text(
                "ID: ${identity.identityId} · Platforms: ${identity.platformsCsv} · Category: ${identity.categoryId}",
                style = MaterialTheme.typography.labelSmall,
                color = OmegaTextSecondary
            )
            Text(
                "Approved by ${identity.approvedByRole} · Reason: ${identity.approvalReason}",
                style = MaterialTheme.typography.labelSmall,
                color = OmegaTextMuted
            )
        }
    }
}

@Composable
internal fun GenerateReportActionsRow(
    isBusy: Boolean,
    canOperate: Boolean,
    onGenerateCsv: () -> Unit,
    onGenerateJson: () -> Unit
) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Button(
            onClick = onGenerateCsv,
            enabled = canOperate && !isBusy,
            colors = ButtonDefaults.buttonColors(containerColor = OmegaCyan),
            modifier = Modifier.testTag("cp_generate_csv_btn")
        ) {
            Text("Generate CSV Report", color = Color(0xFF06131E), fontWeight = FontWeight.SemiBold)
        }
        OutlinedButton(
            onClick = onGenerateJson,
            enabled = canOperate && !isBusy,
            border = BorderStroke(1.dp, OmegaCyan),
            modifier = Modifier.testTag("cp_generate_json_btn")
        ) {
            Text("Generate JSON Report")
        }
    }
}
