package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Hub
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.local.CrossPlatformEventIdentityEntity
import com.example.data.local.CrossPlatformIntelligenceReportEntity
import com.example.data.local.CrossPlatformMatchCandidateEntity
import com.example.data.local.CrossPlatformMatchEvidenceEntity
import com.example.data.local.CrossPlatformReviewDecisionEntity
import com.example.data.local.EventDiscrepancyRecordEntity
import com.example.data.local.HistoricalEventRecordEntity
import com.example.data.local.ObservationSynchronizationEntity
import com.example.data.local.PlatformCoverageAssessmentEntity
import com.example.data.local.PlatformEntity
import com.example.data.model.UserRole
import com.example.data.model.VirtualCategory
import com.example.data.phase8.CrossPlatformMatchClassification
import com.example.data.phase8.CrossPlatformOverviewMetrics
import com.example.data.phase8.CrossPlatformPatternFinding
import com.example.data.phase8.DiscrepancyType
import com.example.data.phase8.NetworkGraphSnapshot
import com.example.data.phase8.ReviewDecisionAction
import com.example.ui.components.EmptyStatePanel
import com.example.ui.components.OmegaCard
import com.example.ui.components.SectionHeader
import com.example.ui.components.StatusBadge
import com.example.ui.theme.OmegaCyan
import com.example.ui.theme.OmegaError
import com.example.ui.theme.OmegaSuccess
import com.example.ui.theme.OmegaSurfaceOutline
import com.example.ui.theme.OmegaTextMuted
import com.example.ui.theme.OmegaTextSecondary
import com.example.ui.theme.OmegaWarning
import kotlinx.coroutines.launch

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CrossPlatformIntelligenceScreen(
    metrics: CrossPlatformOverviewMetrics,
    platforms: List<PlatformEntity>,
    historicalEvents: List<HistoricalEventRecordEntity>,
    identities: List<CrossPlatformEventIdentityEntity>,
    candidates: List<CrossPlatformMatchCandidateEntity>,
    discrepancies: List<EventDiscrepancyRecordEntity>,
    syncMeasurements: List<ObservationSynchronizationEntity>,
    coverageAssessments: List<PlatformCoverageAssessmentEntity>,
    reviewDecisions: List<CrossPlatformReviewDecisionEntity>,
    patterns: List<CrossPlatformPatternFinding>,
    reports: List<CrossPlatformIntelligenceReportEntity>,
    networkGraph: NetworkGraphSnapshot,
    currentUserRole: UserRole,
    isBusy: Boolean = false,
    statusMessage: String? = null,
    initialTab: Int = 0,
    onRefreshWorkspace: (String?, String?, String?) -> Unit = { _, _, _ -> },
    onRunScan: (String?, String?) -> Unit = { _, _ -> },
    onSubmitReview: (String, ReviewDecisionAction, String) -> Unit = { _, _, _ -> },
    onGenerateReport: (String, String?, String?) -> Unit = { _, _, _ -> },
    onLoadEvidence: suspend (String) -> List<CrossPlatformMatchEvidenceEntity> = { emptyList() },
    onDismissStatus: () -> Unit = {}
) {
    val tabs = remember {
        listOf(
            "Overview",
            "Coverage",
            "Matching",
            "Review",
            "Comparison",
            "Sync",
            "Discrepancies",
            "Patterns",
            "Reports"
        )
    }

    var selectedTab by remember(initialTab) { mutableIntStateOf(initialTab.coerceIn(0, tabs.lastIndex)) }
    var searchQuery by remember { mutableStateOf("") }
    var selectedPlatform by remember { mutableStateOf<String?>(null) }
    var selectedCategory by remember { mutableStateOf<String?>(null) }
    var selectedClassification by remember { mutableStateOf<String?>(null) }
    var selectedDiscrepancyType by remember { mutableStateOf<String?>(null) }
    var pageLimit by remember { mutableIntStateOf(20) }

    var evidenceDialogTarget by remember { mutableStateOf<CrossPlatformMatchCandidateEntity?>(null) }
    var evidenceItems by remember { mutableStateOf<List<CrossPlatformMatchEvidenceEntity>>(emptyList()) }
    var reviewDialogTarget by remember { mutableStateOf<CrossPlatformMatchCandidateEntity?>(null) }
    var reviewReason by remember { mutableStateOf("") }
    var reportPreviewTarget by remember { mutableStateOf<CrossPlatformIntelligenceReportEntity?>(null) }

    val scope = rememberCoroutineScope()
    val canOperate = currentUserRole.canOperateObservations()
    val canAdmin = currentUserRole.canManagePlatforms()
    val eventMap = remember(historicalEvents) { historicalEvents.associateBy { it.historicalEventId } }

    LaunchedEffect(selectedPlatform, selectedCategory, selectedClassification) {
        onRefreshWorkspace(selectedPlatform, selectedCategory, selectedClassification)
    }

    val filteredCandidates = remember(candidates, selectedPlatform, selectedCategory, selectedClassification, searchQuery) {
        candidates.filter { c ->
            (selectedPlatform == null || c.platformAId == selectedPlatform || c.platformBId == selectedPlatform) &&
                (selectedCategory == null || c.categoryId == selectedCategory) &&
                (selectedClassification == null || c.matchClassification == selectedClassification) &&
                (searchQuery.isBlank() ||
                    c.eventALabel.contains(searchQuery, true) ||
                    c.eventBLabel.contains(searchQuery, true) ||
                    c.platformAId.contains(searchQuery, true) ||
                    c.platformBId.contains(searchQuery, true))
        }
    }

    val unresolvedCandidates = remember(filteredCandidates) {
        filteredCandidates.filter { it.reviewStatus == "PENDING_REVIEW" || it.reviewStatus == "FURTHER_REVIEW_REQUESTED" }
    }

    val filteredDiscrepancies = remember(discrepancies, selectedPlatform, selectedCategory, selectedDiscrepancyType) {
        discrepancies.filter { d ->
            (selectedPlatform == null || d.platformAId == selectedPlatform || d.platformBId == selectedPlatform) &&
                (selectedCategory == null || d.categoryId == selectedCategory) &&
                (selectedDiscrepancyType == null || d.discrepancyType == selectedDiscrepancyType)
        }
    }

    val filteredSync = remember(syncMeasurements, selectedPlatform, selectedCategory) {
        syncMeasurements.filter { s ->
            (selectedPlatform == null || s.platformAId == selectedPlatform || s.platformBId == selectedPlatform) &&
                (selectedCategory == null || s.categoryId == selectedCategory)
        }
    }

    val latestCoverage = remember(coverageAssessments) {
        coverageAssessments.groupBy { it.platformId }.values.mapNotNull { list -> list.maxByOrNull { it.assessedAtMs } }
            .sortedBy { it.platformName }
    }

    Column(modifier = Modifier.fillMaxSize().testTag("cross_platform_intelligence_screen")) {
        Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)) {
            SectionHeader(
                title = "Cross-Platform Intelligence",
                subtitle = "Event identity correlation, discrepancy inspection, sync timing, coverage & reports · Phase 8"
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
                    modifier = Modifier.testTag("cp_tab_${label.lowercase()}")
                )
            }
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Compact shared filter strip for data tabs
            if (selectedTab in listOf(2, 3, 4, 5, 6)) {
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = searchQuery,
                            onValueChange = { searchQuery = it },
                            label = { Text("Search team, platform, or event") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth().testTag("cp_search_input")
                        )
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            FilterChip(
                                selected = selectedPlatform == null,
                                onClick = { selectedPlatform = null },
                                label = { Text("All Platforms") }
                            )
                            platforms.forEach { p ->
                                FilterChip(
                                    selected = selectedPlatform == p.platformId,
                                    onClick = { selectedPlatform = if (selectedPlatform == p.platformId) null else p.platformId },
                                    label = { Text(p.name) }
                                )
                            }
                        }
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            FilterChip(
                                selected = selectedCategory == null,
                                onClick = { selectedCategory = null },
                                label = { Text("All Categories") }
                            )
                            VirtualCategory.entries.forEach { cat ->
                                FilterChip(
                                    selected = selectedCategory == cat.id,
                                    onClick = { selectedCategory = if (selectedCategory == cat.id) null else cat.id },
                                    label = { Text(cat.shortName) }
                                )
                            }
                        }
                    }
                }
            }

            when (selectedTab) {
                0 -> { // Overview
                    item {
                        CrossPlatformOverviewSection(
                            metrics = metrics,
                            network = networkGraph,
                            isBusy = isBusy,
                            canOperate = canOperate,
                            onRunScan = { onRunScan(selectedPlatform, selectedCategory) },
                            onRefreshCoverage = { onRefreshWorkspace(selectedPlatform, selectedCategory, selectedClassification) }
                        )
                    }
                }

                1 -> { // Platform Coverage
                    item { CoverageMethodologyCard() }
                    if (latestCoverage.isEmpty()) {
                        item {
                            EmptyStatePanel(
                                icon = Icons.Outlined.Hub,
                                title = "No coverage snapshot yet",
                                description = "Tap Refresh Coverage or Run Correlation Scan to assess all registered platforms honestly."
                            )
                        }
                    } else {
                        items(latestCoverage, key = { it.assessmentId }) { item ->
                            PlatformCoverageCard(item)
                        }
                    }
                }

                2 -> { // Event Matching
                    item {
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            FilterChip(
                                selected = selectedClassification == null,
                                onClick = { selectedClassification = null },
                                label = { Text("All Confidence") }
                            )
                            CrossPlatformMatchClassification.entries.filter { it != CrossPlatformMatchClassification.UNMATCHED }.forEach { cls ->
                                FilterChip(
                                    selected = selectedClassification == cls.name,
                                    onClick = { selectedClassification = if (selectedClassification == cls.name) null else cls.name },
                                    label = { Text(cls.label) }
                                )
                            }
                        }
                    }
                    if (filteredCandidates.isEmpty()) {
                        item {
                            EmptyStatePanel(
                                icon = Icons.Outlined.Hub,
                                title = "No cross-platform candidates",
                                description = "Import or acquire events from at least two platforms in the same category, then run a correlation scan."
                            )
                        }
                    } else {
                        items(filteredCandidates.take(pageLimit), key = { it.candidateId }) { c ->
                            MatchCandidateCard(
                                candidate = c,
                                onInspectEvidence = {
                                    evidenceDialogTarget = c
                                    scope.launch { evidenceItems = onLoadEvidence(c.candidateId) }
                                },
                                onOpenReview = if (canOperate) {
                                    { reviewDialogTarget = c; reviewReason = "" }
                                } else null
                            )
                        }
                        if (filteredCandidates.size > pageLimit) {
                            item {
                                OutlinedButton(onClick = { pageLimit += 20 }, modifier = Modifier.fillMaxWidth()) {
                                    Text("Load More (${filteredCandidates.size - pageLimit} remaining)")
                                }
                            }
                        }
                    }
                }

                3 -> { // Identity Review
                    item {
                        OmegaCard(borderColor = if (canOperate) OmegaCyan.copy(alpha = 0.45f) else OmegaWarning.copy(alpha = 0.45f)) {
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                StatusBadge("Role: ${currentUserRole.label}", if (canOperate) OmegaCyan else OmegaWarning)
                                Text(
                                    if (canOperate) "All manual decisions record your UID, role, timestamp, previous/new state, reason, and evidence snapshot in append-only audit history."
                                    else "READ_ONLY role cannot approve, reject, or modify cross-platform identity relationships.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = OmegaTextSecondary
                                )
                            }
                        }
                    }
                    if (unresolvedCandidates.isEmpty()) {
                        item {
                            EmptyStatePanel(
                                icon = Icons.Outlined.Hub,
                                title = "No unresolved identity candidates",
                                description = "All pending cross-platform candidates will appear here for manual governance review."
                            )
                        }
                    } else {
                        items(unresolvedCandidates.take(pageLimit), key = { it.candidateId }) { c ->
                            MatchCandidateCard(
                                candidate = c,
                                onInspectEvidence = {
                                    evidenceDialogTarget = c
                                    scope.launch { evidenceItems = onLoadEvidence(c.candidateId) }
                                },
                                onOpenReview = if (canOperate) {
                                    { reviewDialogTarget = c; reviewReason = "" }
                                } else null
                            )
                        }
                    }
                    if (identities.isNotEmpty()) {
                        item { Text("Approved / Historical Identities", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold) }
                        items(identities.take(15), key = { it.identityId }) { id -> ApprovedIdentitySummaryCard(id) }
                    }
                    if (reviewDecisions.isNotEmpty()) {
                        item { Text("Immutable Review Decision History", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold) }
                        items(reviewDecisions.take(20), key = { it.decisionId }) { d -> IdentityReviewDecisionHistoryCard(d) }
                    }
                }

                4 -> { // Event Comparison
                    val comparable = filteredCandidates.filter { it.reviewStatus != "REJECTED" }
                    if (comparable.isEmpty()) {
                        item {
                            EmptyStatePanel(
                                icon = Icons.Outlined.Hub,
                                title = "No events ready for comparison",
                                description = "Approve or discover cross-platform candidate matches to compare original platform records side-by-side."
                            )
                        }
                    } else {
                        items(comparable.take(pageLimit), key = { it.candidateId }) { c ->
                            EventComparisonPairCard(c, eventMap[c.eventAId], eventMap[c.eventBId])
                        }
                    }
                }

                5 -> { // Synchronization Analysis
                    if (filteredSync.isEmpty()) {
                        item {
                            EmptyStatePanel(
                                icon = Icons.Outlined.Hub,
                                title = "No synchronization measurements",
                                description = "EVENT_TIME, SOURCE_PUBLISHED_TIME, FIRST_OBSERVED_TIME, LAST_OBSERVED_TIME, and DATA_RETRIEVAL_TIME are measured separately once corresponding events exist."
                            )
                        }
                    } else {
                        items(filteredSync.take(pageLimit), key = { it.syncId }) { s -> SynchronizationCard(s) }
                    }
                }

                6 -> { // Discrepancies
                    item {
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            FilterChip(
                                selected = selectedDiscrepancyType == null,
                                onClick = { selectedDiscrepancyType = null },
                                label = { Text("All Types") }
                            )
                            DiscrepancyType.entries.forEach { t ->
                                FilterChip(
                                    selected = selectedDiscrepancyType == t.name,
                                    onClick = { selectedDiscrepancyType = if (selectedDiscrepancyType == t.name) null else t.name },
                                    label = { Text(t.label) }
                                )
                            }
                        }
                    }
                    if (filteredDiscrepancies.isEmpty()) {
                        item {
                            EmptyStatePanel(
                                icon = Icons.Outlined.Hub,
                                title = "No discrepancies detected",
                                description = "When corresponding platform records disagree on scores, teams, timestamps, or states, both raw values are preserved here without picking a winner."
                            )
                        }
                    } else {
                        items(filteredDiscrepancies.take(pageLimit), key = { it.discrepancyId }) { d -> DiscrepancyCard(d) }
                    }
                }

                7 -> { // Cross-Platform Patterns
                    if (patterns.isEmpty()) {
                        item {
                            EmptyStatePanel(
                                icon = Icons.Outlined.Hub,
                                title = "No cross-platform patterns yet",
                                description = "Run a correlation scan or refresh workspace to compute comparable Phase 5/6 cross-platform patterns."
                            )
                        }
                    } else {
                        items(patterns, key = { it.id }) { p -> CrossPlatformPatternCard(p) }
                    }
                }

                8 -> { // Intelligence Reports
                    item {
                        GenerateReportActionsRow(
                            isBusy = isBusy,
                            canOperate = canOperate,
                            onGenerateCsv = { onGenerateReport("CSV", selectedPlatform, selectedCategory) },
                            onGenerateJson = { onGenerateReport("JSON", selectedPlatform, selectedCategory) }
                        )
                    }
                    if (reports.isEmpty()) {
                        item {
                            EmptyStatePanel(
                                icon = Icons.Outlined.Hub,
                                title = "No reports generated yet",
                                description = "Generate evidence-backed CSV or JSON intelligence reports with scope, exclusions, limitations, and SHA-256 checksums."
                            )
                        }
                    } else {
                        items(reports, key = { it.reportId }) { r ->
                            IntelligenceReportCard(report = r, onPreview = { reportPreviewTarget = r })
                        }
                    }
                }
            }
        }
    }

    // Evidence inspection dialog
    evidenceDialogTarget?.let { cand ->
        AlertDialog(
            onDismissRequest = { evidenceDialogTarget = null },
            title = { Text("Match Evidence · ${cand.platformAId} ↔ ${cand.platformBId}") },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text("${cand.eventALabel} vs ${cand.eventBLabel}", fontWeight = FontWeight.SemiBold)
                    Text("Classification: ${cand.matchClassification} (score=${cand.confidenceScore})", style = MaterialTheme.typography.bodySmall, color = OmegaCyan)
                    if (evidenceItems.isEmpty()) {
                        Text("No granular evidence rows loaded.", color = OmegaTextMuted, style = MaterialTheme.typography.bodySmall)
                    } else {
                        evidenceItems.forEach { ev ->
                            OmegaCard(borderColor = if (ev.isSupporting) OmegaSuccess.copy(alpha = 0.45f) else OmegaWarning.copy(alpha = 0.45f)) {
                                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text("${ev.evidenceType} (Δ=${ev.contribution})", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                                    Text("A: ${ev.valueA} | B: ${ev.valueB}", style = MaterialTheme.typography.labelSmall)
                                    Text(ev.notes, style = MaterialTheme.typography.labelSmall, color = OmegaTextMuted)
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { evidenceDialogTarget = null }) { Text("Close") }
            }
        )
    }

    // Manual review decision dialog
    reviewDialogTarget?.let { cand ->
        AlertDialog(
            onDismissRequest = { reviewDialogTarget = null },
            title = { Text("Identity Review Decision") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("${cand.platformAId}: ${cand.eventALabel}\n${cand.platformBId}: ${cand.eventBLabel}", style = MaterialTheme.typography.bodySmall)
                    Text("Original IDs preserved even upon approval.", style = MaterialTheme.typography.labelSmall, color = OmegaTextMuted)
                    OutlinedTextField(
                        value = reviewReason,
                        onValueChange = { reviewReason = it },
                        label = { Text("Audit Reason (required)") },
                        minLines = 2,
                        modifier = Modifier.fillMaxWidth().testTag("cp_review_reason_input")
                    )
                }
            },
            confirmButton = {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Button(
                        onClick = {
                            onSubmitReview(cand.candidateId, ReviewDecisionAction.APPROVE, reviewReason)
                            reviewDialogTarget = null
                        },
                        enabled = reviewReason.isNotBlank() && canOperate,
                        colors = ButtonDefaults.buttonColors(containerColor = OmegaSuccess)
                    ) { Text("Approve", color = Color(0xFF06131E)) }
                    OutlinedButton(
                        onClick = {
                            onSubmitReview(cand.candidateId, ReviewDecisionAction.REQUEST_FURTHER_REVIEW, reviewReason)
                            reviewDialogTarget = null
                        },
                        enabled = reviewReason.isNotBlank() && canOperate,
                        border = BorderStroke(1.dp, OmegaWarning)
                    ) { Text("Hold", color = OmegaWarning) }
                    OutlinedButton(
                        onClick = {
                            onSubmitReview(cand.candidateId, ReviewDecisionAction.REJECT, reviewReason)
                            reviewDialogTarget = null
                        },
                        enabled = reviewReason.isNotBlank() && canOperate,
                        border = BorderStroke(1.dp, OmegaError)
                    ) { Text("Reject", color = OmegaError) }
                    if (canAdmin && cand.reviewStatus == "APPROVED") {
                        OutlinedButton(
                            onClick = {
                                onSubmitReview(cand.candidateId, ReviewDecisionAction.CORRECT_REVOKE, reviewReason)
                                reviewDialogTarget = null
                            },
                            enabled = reviewReason.isNotBlank(),
                            border = BorderStroke(1.dp, OmegaError)
                        ) { Text("Revoke", color = OmegaError) }
                    }
                }
            },
            dismissButton = {
                TextButton(onClick = { reviewDialogTarget = null }) { Text("Cancel") }
            }
        )
    }

    // Report payload preview dialog
    reportPreviewTarget?.let { rep ->
        AlertDialog(
            onDismissRequest = { reportPreviewTarget = null },
            title = { Text("${rep.format} Report · ${rep.reportId}") },
            text = {
                Column(modifier = Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Limitations: ${rep.limitations}", style = MaterialTheme.typography.labelSmall, color = OmegaWarning)
                    Text(rep.contentPayload.take(4000), style = MaterialTheme.typography.bodySmall)
                }
            },
            confirmButton = {
                TextButton(onClick = { reportPreviewTarget = null }) { Text("Close") }
            }
        )
    }
}
