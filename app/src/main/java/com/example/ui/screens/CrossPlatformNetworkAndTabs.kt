package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.local.CrossPlatformMatchCandidateEntity
import com.example.data.local.PlatformCoverageAssessmentEntity
import com.example.data.phase8.CrossPlatformComparisonAndSyncEngine
import com.example.data.phase8.CrossPlatformMatchClassification
import com.example.data.phase8.CrossPlatformOverviewMetrics
import com.example.data.phase8.NetworkGraphSnapshot
import com.example.data.phase8.Phase8Utils
import com.example.data.phase8.PlatformCoverageTier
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
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun CrossPlatformOverviewSection(
    metrics: CrossPlatformOverviewMetrics,
    network: NetworkGraphSnapshot,
    isBusy: Boolean,
    canOperate: Boolean,
    onRunScan: () -> Unit,
    onRefreshCoverage: () -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        if (metrics.dataVerifiedPlatforms == 0) {
            OmegaCard(borderColor = OmegaWarning.copy(alpha = 0.55f)) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    StatusBadge("SOURCES UNCONFIGURED / NO VERIFIED LIVE DATA", OmegaWarning)
                    Text(
                        "Registered platforms currently have no verified live retrieval. Manual imports or authorized configured feeds are required to populate genuine observations. OMEGA never populates production screens with synthetic test records.",
                        style = MaterialTheme.typography.bodySmall,
                        color = OmegaTextSecondary
                    )
                }
            }
        }

        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            CpMetricChip("Platforms", "${metrics.registeredPlatforms} (${metrics.dataVerifiedPlatforms} verified)", OmegaCyan)
            CpMetricChip("Vault Events", "${metrics.totalHistoricalEvents}", OmegaSuccess)
            CpMetricChip("Candidates", "${metrics.totalCandidates} (${metrics.unresolvedCandidates} pending)", OmegaWarning)
            CpMetricChip("Approved Links", "${metrics.approvedIdentities}", OmegaSuccess)
            CpMetricChip("Discrepancies", "${metrics.totalDiscrepancies} (${metrics.scoreConflicts} score)", if (metrics.scoreConflicts > 0) OmegaError else OmegaTextSecondary)
            CpMetricChip("Sync Metrics", "${metrics.syncMeasurements}", OmegaCyan)
        }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(
                onClick = onRunScan,
                enabled = canOperate && !isBusy,
                colors = ButtonDefaults.buttonColors(containerColor = OmegaCyan),
                modifier = Modifier.testTag("cp_run_scan_button")
            ) {
                Text(if (isBusy) "Scanning..." else "Run Correlation Scan", color = Color(0xFF06131E), fontWeight = FontWeight.SemiBold)
            }
            OutlinedButton(
                onClick = onRefreshCoverage,
                enabled = !isBusy,
                border = BorderStroke(1.dp, OmegaSurfaceOutline),
                modifier = Modifier.testTag("cp_refresh_coverage_button")
            ) {
                Text("Refresh Coverage")
            }
        }

        // Visual relationship network canvas
        OmegaCard(modifier = Modifier.testTag("cp_network_graph_card")) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    "Cross-Platform Relationship Network",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    "Solid cyan = human-approved verified relationships · Dashed amber = unverified candidates (never auto-merged) · Red label = discrepancies.",
                    style = MaterialTheme.typography.labelSmall,
                    color = OmegaTextMuted
                )

                CrossPlatformNetworkCanvas(
                    network = network,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(230.dp)
                )

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    StatusBadge("Approved: ${network.totalApprovedLinks}", OmegaSuccess)
                    StatusBadge("Candidates: ${network.totalPendingCandidates}", OmegaWarning)
                    StatusBadge("Discrepancies: ${network.totalDiscrepancies}", if (network.totalDiscrepancies > 0) OmegaError else OmegaTextMuted)
                }

                if (network.nodes.isNotEmpty()) {
                    HorizontalDivider(color = OmegaSurfaceOutline)
                    network.nodes.forEach { n ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(n.platformName, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                                Text(
                                    "Events: ${n.totalEvents} (${n.verifiedEvents} verified) · HTTP=${if (n.isHttpReachable) "OK" else "No"} · Data=${if (n.isDataVerified) "VERIFIED" else "NO"}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = OmegaTextSecondary
                                )
                            }
                            StatusBadge(n.coverageTier.label, coverageTierColor(n.coverageTier))
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun CrossPlatformNetworkCanvas(
    network: NetworkGraphSnapshot,
    modifier: Modifier = Modifier
) {
    val nodeCount = network.nodes.size
    if (nodeCount == 0) {
        Box(modifier = modifier, contentAlignment = Alignment.Center) {
            Text("No registered platforms yet.", color = OmegaTextMuted, style = MaterialTheme.typography.bodySmall)
        }
        return
    }

    Box(modifier = modifier) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val cx = size.width / 2f
            val cy = size.height / 2f
            val radius = (minOf(size.width, size.height) * 0.34f).coerceAtLeast(48f)

            val positions = network.nodes.mapIndexed { idx, node ->
                val angle = (2.0 * PI * idx / nodeCount) - PI / 2.0
                node.platformId to Offset(
                    cx + (radius * cos(angle)).toFloat(),
                    cy + (radius * sin(angle)).toFloat()
                )
            }.toMap()

            // Draw relationship edges
            network.edges.forEach { edge ->
                val pA = positions[edge.platformAId] ?: return@forEach
                val pB = positions[edge.platformBId] ?: return@forEach
                val isApproved = edge.isVerifiedConnection
                val edgeColor = when {
                    edge.discrepancyCount > 0 && isApproved -> OmegaError
                    isApproved -> OmegaCyan
                    else -> OmegaWarning
                }
                val strokeWidth = (2.5f + edge.approvedCount * 1.2f).coerceAtMost(8f)
                val effect = if (isApproved) null else PathEffect.dashPathEffect(floatArrayOf(12f, 10f), 0f)
                drawLine(
                    color = edgeColor.copy(alpha = 0.85f),
                    start = pA,
                    end = pB,
                    strokeWidth = strokeWidth,
                    pathEffect = effect
                )
            }

            // Draw platform nodes
            network.nodes.forEach { node ->
                val pos = positions[node.platformId] ?: return@forEach
                val ringColor = when {
                    node.isDataVerified -> OmegaSuccess
                    node.isHttpReachable -> OmegaWarning
                    else -> OmegaTextMuted
                }
                drawCircle(color = Color(0xFF0E1D2F), radius = 26f, center = pos)
                drawCircle(
                    color = ringColor,
                    radius = 26f,
                    center = pos,
                    style = Stroke(width = 4f)
                )
            }
        }

        // Compact legend chips in corners for clear non-overlapping labels
        Column(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(4.dp)
        ) {
            Text(
                "${network.nodes.size} node(s) · ${network.edges.size} link group(s)",
                style = MaterialTheme.typography.labelSmall,
                color = OmegaTextMuted
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun PlatformCoverageCard(item: PlatformCoverageAssessmentEntity) {
    val tier = PlatformCoverageTier.fromRaw(item.coverageTier)
    OmegaCard(modifier = Modifier.testTag("cp_coverage_card_${item.platformId}")) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(item.platformName, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    Text(
                        "Status: ${item.connectionStatus} · Freshness: ${item.freshnessLabel}",
                        style = MaterialTheme.typography.labelSmall,
                        color = OmegaTextSecondary
                    )
                }
                StatusBadge(tier.label, coverageTierColor(tier))
            }

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                StatusBadge(if (item.isConfigured) "CONFIGURED" else "NOT CONFIGURED", if (item.isConfigured) OmegaCyan else OmegaTextMuted)
                StatusBadge(if (item.isHttpReachable) "HTTP REACHABLE" else "UNREACHABLE", if (item.isHttpReachable) OmegaWarning else OmegaTextMuted)
                StatusBadge(if (item.isDataVerified) "DATA VERIFIED" else "DATA NOT VERIFIED", if (item.isDataVerified) OmegaSuccess else OmegaError)
            }

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("Events: ${item.totalEvents} (${item.verifiedEvents} verified)", style = MaterialTheme.typography.bodySmall)
                Text(
                    "Reliability: ${item.reliabilityScore?.let { "%.2f".format(Locale.US, it) } ?: "N/A (no data)"}",
                    style = MaterialTheme.typography.bodySmall,
                    color = if (item.reliabilityScore != null) OmegaCyan else OmegaTextMuted,
                    fontWeight = FontWeight.SemiBold
                )
            }

            Text(
                "Missing: ${Phase8Utils.pctOrUnknown(item.missingDataRate)} · Duplicates: ${Phase8Utils.pctOrUnknown(item.duplicateRate)} · " +
                    "Conflicts: ${Phase8Utils.pctOrUnknown(item.conflictRate)} · Match Rate: ${Phase8Utils.pctOrUnknown(item.matchSuccessRate)} · " +
                    "Conn Failures: ${item.connectionFailureCount}/${item.connectionTestCount}",
                style = MaterialTheme.typography.labelSmall,
                color = OmegaTextSecondary
            )

            Text(
                "Categories: ${item.categoryBreakdownJson} · Earliest EVENT_TIME: ${Phase8Utils.formatUtcOrUnknown(item.earliestEventMs)}",
                style = MaterialTheme.typography.labelSmall,
                color = OmegaTextMuted,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
internal fun CoverageMethodologyCard() {
    OmegaCard(borderColor = OmegaCyan.copy(alpha = 0.4f)) {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text("Coverage & Reliability Methodology", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold, color = OmegaCyan)
            Text(
                CrossPlatformComparisonAndSyncEngine.COVERAGE_METHODOLOGY,
                style = MaterialTheme.typography.bodySmall,
                color = OmegaTextSecondary
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun MatchCandidateCard(
    candidate: CrossPlatformMatchCandidateEntity,
    onInspectEvidence: () -> Unit,
    onOpenReview: (() -> Unit)? = null
) {
    val cls = CrossPlatformMatchClassification.fromRaw(candidate.matchClassification)
    OmegaCard(modifier = Modifier.testTag("cp_candidate_card_${candidate.candidateId}")) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    "${candidate.platformAId.uppercase(Locale.US)} ↔ ${candidate.platformBId.uppercase(Locale.US)}",
                    style = MaterialTheme.typography.labelMedium,
                    color = OmegaCyan,
                    fontWeight = FontWeight.Bold
                )
                StatusBadge(cls.label, classificationColor(cls))
            }

            Text(
                "${candidate.eventALabel}  vs  ${candidate.eventBLabel}",
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold
            )

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                StatusBadge("Score: ${"%.2f".format(Locale.US, candidate.confidenceScore)}", OmegaCyan)
                StatusBadge("Category: ${candidate.categoryId}", OmegaTextSecondary)
                StatusBadge("Review: ${candidate.reviewStatus}", reviewStatusColor(candidate.reviewStatus))
                if (candidate.isAmbiguous) {
                    StatusBadge("AMBIGUOUS", OmegaError)
                }
            }

            Text(
                "Original IDs: [${candidate.platformAId}: ${candidate.sourceEventAId ?: candidate.eventAId}] · " +
                    "[${candidate.platformBId}: ${candidate.sourceEventBId ?: candidate.eventBId}]",
                style = MaterialTheme.typography.labelSmall,
                color = OmegaTextMuted
            )

            if (!candidate.ambiguityNotes.isNullOrBlank()) {
                Text(candidate.ambiguityNotes, style = MaterialTheme.typography.labelSmall, color = OmegaError)
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = onInspectEvidence,
                    border = BorderStroke(1.dp, OmegaSurfaceOutline),
                    modifier = Modifier.testTag("cp_evidence_btn_${candidate.candidateId}")
                ) {
                    Text("Inspect Evidence")
                }
                if (onOpenReview != null) {
                    Spacer(modifier = Modifier.width(4.dp))
                    Button(
                        onClick = onOpenReview,
                        colors = ButtonDefaults.buttonColors(containerColor = OmegaCyan),
                        modifier = Modifier.testTag("cp_review_btn_${candidate.candidateId}")
                    ) {
                        Text("Review", color = Color(0xFF06131E), fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
    }
}

@Composable
internal fun CpMetricChip(label: String, value: String, accent: Color) {
    OmegaCard(borderColor = accent.copy(alpha = 0.45f)) {
        Column {
            Text(label, style = MaterialTheme.typography.labelSmall, color = OmegaTextMuted)
            Text(value, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold, color = accent)
        }
    }
}

internal fun coverageTierColor(tier: PlatformCoverageTier): Color = when (tier) {
    PlatformCoverageTier.NO_DATA -> OmegaTextMuted
    PlatformCoverageTier.INSUFFICIENT_EVIDENCE -> OmegaWarning
    PlatformCoverageTier.LIMITED_COVERAGE -> OmegaCyan
    PlatformCoverageTier.MODERATE_COVERAGE -> OmegaSuccess
    PlatformCoverageTier.STRONG_COVERAGE -> OmegaSuccess
}

internal fun classificationColor(cls: CrossPlatformMatchClassification): Color = when (cls) {
    CrossPlatformMatchClassification.EXACT_MATCH -> OmegaSuccess
    CrossPlatformMatchClassification.HIGH_CONFIDENCE_CANDIDATE -> OmegaCyan
    CrossPlatformMatchClassification.MODERATE_CONFIDENCE_CANDIDATE -> OmegaWarning
    CrossPlatformMatchClassification.LOW_CONFIDENCE_CANDIDATE -> OmegaTextSecondary
    CrossPlatformMatchClassification.REQUIRES_MANUAL_REVIEW -> OmegaError
    CrossPlatformMatchClassification.REJECTED_MATCH -> OmegaError
    CrossPlatformMatchClassification.UNMATCHED -> OmegaTextMuted
}

internal fun reviewStatusColor(status: String): Color = when (status) {
    "APPROVED" -> OmegaSuccess
    "REJECTED", "REVOKED_CORRECTED" -> OmegaError
    "FURTHER_REVIEW_REQUESTED", "PENDING_REVIEW" -> OmegaWarning
    else -> OmegaTextMuted
}
