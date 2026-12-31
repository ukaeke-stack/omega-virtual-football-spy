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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.CompareArrows
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.FactCheck
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import com.example.data.local.DuplicateDetectionRecordEntity
import com.example.data.local.EventIdentityMatchEntity
import com.example.data.local.EventProcessingHistoryEntity
import com.example.data.local.EventVerificationRecordEntity
import com.example.data.local.NormalizedEventEntity
import com.example.data.model.EventVerificationStatus
import com.example.data.model.IdentityMatchStatus
import com.example.data.model.UserRole
import com.example.data.model.VirtualCategory
import com.example.ui.components.EmptyStatePanel
import com.example.ui.components.OmegaCard
import com.example.ui.components.SectionHeader
import com.example.ui.components.StatusBadge
import com.example.ui.components.formatTimestamp
import com.example.ui.theme.OmegaCobalt
import com.example.ui.theme.OmegaCyan
import com.example.ui.theme.OmegaError
import com.example.ui.theme.OmegaNavyBackground
import com.example.ui.theme.OmegaSuccess
import com.example.ui.theme.OmegaSurfaceElevated
import com.example.ui.theme.OmegaSurfaceOutline
import com.example.ui.theme.OmegaTextMuted
import com.example.ui.theme.OmegaTextSecondary
import com.example.ui.theme.OmegaWarning
import org.json.JSONArray

private enum class VerificationWorkspaceTab(val label: String) {
    PENDING("Pending"),
    VERIFIED("Verified"),
    PARTIAL("Partial"),
    REQUIRES_REVIEW("Review"),
    REJECTED("Rejected"),
    DUPLICATES("Duplicates"),
    MATCHES("Uncertain Matches"),
    HISTORY("Runs")
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun EventVerificationScreen(
    normalizedEvents: List<NormalizedEventEntity>,
    verificationRecords: List<EventVerificationRecordEntity>,
    identityMatches: List<EventIdentityMatchEntity>,
    duplicateRecords: List<DuplicateDetectionRecordEntity>,
    processingHistory: List<EventProcessingHistoryEntity>,
    currentUserRole: UserRole,
    onReviewEvent: (normalizedEventId: String, newStatus: EventVerificationStatus, notes: String) -> Unit,
    onReviewIdentityMatch: (matchId: String, confirmed: Boolean, notes: String) -> Unit
) {
    var selectedTab by remember { mutableStateOf(VerificationWorkspaceTab.PENDING) }
    var selectedCategory by remember { mutableStateOf("ALL") }
    var inspectEvent by remember { mutableStateOf<NormalizedEventEntity?>(null) }
    var reviewTarget by remember { mutableStateOf<Pair<NormalizedEventEntity, EventVerificationStatus>?>(null) }
    var reviewNotesDraft by remember { mutableStateOf("") }
    var matchReviewTarget by remember { mutableStateOf<Pair<EventIdentityMatchEntity, Boolean>?>(null) }
    var matchNotesDraft by remember { mutableStateOf("") }

    val canOperate = currentUserRole.canOperateObservations()
    val categoryFilteredEvents = remember(normalizedEvents, selectedCategory) {
        if (selectedCategory == "ALL") normalizedEvents
        else normalizedEvents.filter { it.categoryId == selectedCategory }
    }
    val recordsByEvent = remember(verificationRecords) {
        verificationRecords.groupBy { it.normalizedEventId }
    }
    val eventsById = remember(normalizedEvents) {
        normalizedEvents.associateBy { it.normalizedEventId }
    }

    val pendingList = remember(categoryFilteredEvents) {
        categoryFilteredEvents.filter { it.verificationStatus == EventVerificationStatus.PENDING_VERIFICATION.name }
    }
    val verifiedList = remember(categoryFilteredEvents) {
        categoryFilteredEvents.filter { it.verificationStatus == EventVerificationStatus.VERIFIED.name }
    }
    val partialList = remember(categoryFilteredEvents) {
        categoryFilteredEvents.filter { it.verificationStatus == EventVerificationStatus.PARTIALLY_VERIFIED.name }
    }
    val reviewList = remember(categoryFilteredEvents) {
        categoryFilteredEvents.filter { it.verificationStatus == EventVerificationStatus.REQUIRES_REVIEW.name }
    }
    val rejectedList = remember(categoryFilteredEvents) {
        categoryFilteredEvents.filter { it.verificationStatus == EventVerificationStatus.REJECTED.name }
    }
    val uncertainMatches = remember(identityMatches, selectedCategory) {
        identityMatches.filter {
            selectedCategory == "ALL" || it.categoryId == selectedCategory
        }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("event_verification_list"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            SectionHeader(
                title = "Event Verification & Normalization",
                subtitle = "Phase 3 identification, canonical normalization, duplicate classification, and cross-platform identity review."
            )
        }

        item {
            OmegaCard(modifier = Modifier.fillMaxWidth(), containerColor = OmegaSurfaceElevated) {
                Text("Category Isolation Filter", style = MaterialTheme.typography.labelMedium, color = OmegaCyan)
                Spacer(modifier = Modifier.height(6.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = selectedCategory == "ALL",
                        onClick = { selectedCategory = "ALL" },
                        label = { Text("All (${normalizedEvents.size})") }
                    )
                    VirtualCategory.entries.forEach { cat ->
                        val cnt = normalizedEvents.count { it.categoryId == cat.id }
                        FilterChip(
                            selected = selectedCategory == cat.id,
                            onClick = { selectedCategory = cat.id },
                            label = { Text("${cat.shortName} ($cnt)") }
                        )
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    val tabCounts = mapOf(
                        VerificationWorkspaceTab.PENDING to pendingList.size,
                        VerificationWorkspaceTab.VERIFIED to verifiedList.size,
                        VerificationWorkspaceTab.PARTIAL to partialList.size,
                        VerificationWorkspaceTab.REQUIRES_REVIEW to reviewList.size,
                        VerificationWorkspaceTab.REJECTED to rejectedList.size,
                        VerificationWorkspaceTab.DUPLICATES to duplicateRecords.size,
                        VerificationWorkspaceTab.MATCHES to uncertainMatches.count {
                            it.matchStatus == IdentityMatchStatus.UNCERTAIN_PENDING_REVIEW.name
                        },
                        VerificationWorkspaceTab.HISTORY to processingHistory.size
                    )
                    VerificationWorkspaceTab.entries.forEach { tab ->
                        FilterChip(
                            selected = selectedTab == tab,
                            onClick = { selectedTab = tab },
                            label = { Text("${tab.label} (${tabCounts[tab] ?: 0})") },
                            modifier = Modifier.testTag("verification_tab_${tab.name.lowercase()}")
                        )
                    }
                }

                if (!canOperate) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = "Read-only role (${currentUserRole.label}): Verification overrides and cross-platform match confirmations require Analyst or Administrator privileges.",
                        style = MaterialTheme.typography.labelSmall,
                        color = OmegaWarning
                    )
                }
            }
        }

        when (selectedTab) {
            VerificationWorkspaceTab.PENDING,
            VerificationWorkspaceTab.VERIFIED,
            VerificationWorkspaceTab.PARTIAL,
            VerificationWorkspaceTab.REQUIRES_REVIEW,
            VerificationWorkspaceTab.REJECTED -> {
                val activeList = when (selectedTab) {
                    VerificationWorkspaceTab.PENDING -> pendingList
                    VerificationWorkspaceTab.VERIFIED -> verifiedList
                    VerificationWorkspaceTab.PARTIAL -> partialList
                    VerificationWorkspaceTab.REQUIRES_REVIEW -> reviewList
                    VerificationWorkspaceTab.REJECTED -> rejectedList
                    else -> emptyList()
                }
                if (activeList.isEmpty()) {
                    item {
                        EmptyStatePanel(
                            icon = Icons.Outlined.FactCheck,
                            title = "No ${selectedTab.label} Events",
                            description = "Verify a data feed in Platform Connections or commit a CSV/JSON import to inspect normalized Phase 3 records."
                        )
                    }
                } else {
                    items(activeList, key = { it.normalizedEventId }) { event ->
                        NormalizedEventVerificationCard(
                            event = event,
                            auditTrail = recordsByEvent[event.normalizedEventId].orEmpty(),
                            canOperate = canOperate,
                            onInspectRaw = { inspectEvent = event },
                            onRequestReview = { targetStatus ->
                                reviewNotesDraft = ""
                                reviewTarget = event to targetStatus
                            }
                        )
                    }
                }
            }

            VerificationWorkspaceTab.DUPLICATES -> {
                if (duplicateRecords.isEmpty()) {
                    item {
                        EmptyStatePanel(
                            icon = Icons.Outlined.ContentCopy,
                            title = "No Duplicate Checks Logged",
                            description = "Exact source duplicates, content duplicates, and lifecycle repeated observations appear here with full provenance."
                        )
                    }
                } else {
                    items(duplicateRecords, key = { it.duplicateId }) { dup ->
                        OmegaCard(modifier = Modifier.fillMaxWidth()) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                StatusBadge(text = dup.duplicateType, color = OmegaWarning)
                                Text(formatTimestamp(dup.detectedAtMs), style = MaterialTheme.typography.labelSmall, color = OmegaTextMuted)
                            }
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = "${dup.incomingPlatformId.uppercase()} · ${dup.incomingCategoryId} · Source ID: ${dup.incomingSourceEventId}",
                                style = MaterialTheme.typography.titleSmall
                            )
                            Text(
                                text = "Linked Event: ${dup.existingEventId}",
                                style = MaterialTheme.typography.labelSmall,
                                color = OmegaCyan
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(dup.resolutionNote, style = MaterialTheme.typography.bodySmall, color = OmegaTextSecondary)
                        }
                    }
                }
            }

            VerificationWorkspaceTab.MATCHES -> {
                if (uncertainMatches.isEmpty()) {
                    item {
                        EmptyStatePanel(
                            icon = Icons.Outlined.CompareArrows,
                            title = "No Cross-Platform Identity Matches",
                            description = "When distinct platforms observe similar fixtures within the same category, OMEGA flags uncertain candidates here without auto-merging."
                        )
                    }
                } else {
                    items(uncertainMatches, key = { it.matchId }) { match ->
                        val primary = eventsById[match.primaryEventId]
                        val candidate = eventsById[match.candidateEventId]
                        val status = IdentityMatchStatus.fromRaw(match.matchStatus)
                        val color = when (status) {
                            IdentityMatchStatus.CONFIRMED_MATCH -> OmegaSuccess
                            IdentityMatchStatus.REJECTED_DIFFERENT_EVENTS -> OmegaError
                            IdentityMatchStatus.UNCERTAIN_PENDING_REVIEW -> OmegaWarning
                        }
                        OmegaCard(modifier = Modifier.fillMaxWidth(), containerColor = OmegaSurfaceElevated) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                StatusBadge(text = "${status.label} (${(match.confidenceScore * 100).toInt()}%)", color = color)
                                Text(match.categoryId, style = MaterialTheme.typography.labelSmall, color = OmegaCyan)
                            }
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = "Primary: ${primary?.let { "${it.platformId.uppercase()} · ${it.homeTeamRaw} vs ${it.awayTeamRaw}" } ?: match.primaryEventId}",
                                style = MaterialTheme.typography.bodySmall
                            )
                            Text(
                                text = "Candidate: ${candidate?.let { "${it.platformId.uppercase()} · ${it.homeTeamRaw} vs ${it.awayTeamRaw}" } ?: match.candidateEventId}",
                                style = MaterialTheme.typography.bodySmall,
                                color = OmegaCyan
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = "Evidence: ${match.evidenceJson}",
                                style = MaterialTheme.typography.labelSmall,
                                fontFamily = FontFamily.Monospace,
                                color = OmegaTextSecondary
                            )
                            if (!match.reviewNotes.isNullOrBlank()) {
                                Spacer(modifier = Modifier.height(4.dp))
                                Text("Review Note: ${match.reviewNotes}", style = MaterialTheme.typography.labelSmall, color = OmegaTextMuted)
                            }
                            if (canOperate && status == IdentityMatchStatus.UNCERTAIN_PENDING_REVIEW) {
                                Spacer(modifier = Modifier.height(10.dp))
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Button(
                                        onClick = {
                                            matchNotesDraft = ""
                                            matchReviewTarget = match to true
                                        },
                                        colors = ButtonDefaults.buttonColors(containerColor = OmegaCyan, contentColor = OmegaNavyBackground),
                                        modifier = Modifier.height(48.dp)
                                    ) {
                                        Text("Confirm Equivalent")
                                    }
                                    OutlinedButton(
                                        onClick = {
                                            matchNotesDraft = ""
                                            matchReviewTarget = match to false
                                        },
                                        border = BorderStroke(1.dp, OmegaError.copy(alpha = 0.7f)),
                                        modifier = Modifier.height(48.dp)
                                    ) {
                                        Text("Different Events", color = OmegaError)
                                    }
                                }
                            }
                        }
                    }
                }
            }

            VerificationWorkspaceTab.HISTORY -> {
                if (processingHistory.isEmpty()) {
                    item {
                        EmptyStatePanel(
                            icon = Icons.Outlined.ErrorOutline,
                            title = "No Processing Pipeline Runs Yet",
                            description = "Pipeline execution metrics from API checks, Web observations, WorkManager, and manual imports are audited here."
                        )
                    }
                } else {
                    items(processingHistory, key = { it.processingId }) { run ->
                        val color = when (run.outcome) {
                            "SUCCEEDED" -> OmegaSuccess
                            "ALL_REJECTED" -> OmegaError
                            else -> OmegaWarning
                        }
                        OmegaCard(modifier = Modifier.fillMaxWidth()) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                StatusBadge(text = "${run.platformId.uppercase()} · ${run.outcome}", color = color)
                                Text(formatTimestamp(run.completedAtMs), style = MaterialTheme.typography.labelSmall, color = OmegaTextMuted)
                            }
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = "Method: ${run.acquisitionMethod} · Received ${run.recordsReceived} · Normalized ${run.recordsNormalized} · Verified ${run.recordsVerified} · Partial ${run.recordsPartiallyVerified} · Dups ${run.recordsDuplicated} · Review ${run.recordsRequiringReview} · Rejected ${run.recordsRejected}",
                                style = MaterialTheme.typography.bodySmall
                            )
                            if (run.sourceReference.isNotBlank()) {
                                Text("Source: ${run.sourceReference}", style = MaterialTheme.typography.labelSmall, color = OmegaTextSecondary)
                            }
                            if (!run.errorSummary.isNullOrBlank()) {
                                Spacer(modifier = Modifier.height(4.dp))
                                Text("Flags: ${run.errorSummary}", style = MaterialTheme.typography.labelSmall, color = OmegaWarning)
                            }
                        }
                    }
                }
            }
        }
    }

    inspectEvent?.let { ev ->
        AlertDialog(
            onDismissRequest = { inspectEvent = null },
            title = { Text("${ev.homeTeamRaw} vs ${ev.awayTeamRaw}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Platform: ${ev.platformId} · Category: ${ev.categoryId}", style = MaterialTheme.typography.labelMedium, color = OmegaCyan)
                    Text("Source Event ID: ${ev.sourceEventId}", style = MaterialTheme.typography.bodySmall)
                    Text("Raw Teams: ${ev.homeTeamRaw} vs ${ev.awayTeamRaw}", style = MaterialTheme.typography.bodySmall)
                    Text("Normalized Teams: ${ev.homeTeamNormalized} vs ${ev.awayTeamNormalized}", style = MaterialTheme.typography.bodySmall, color = OmegaSuccess)
                    Text("Raw Competition: ${ev.competitionRaw ?: "Null (Unlisted)"}", style = MaterialTheme.typography.bodySmall)
                    Text("Normalized Competition: ${ev.competitionNormalized ?: "Null (Unlisted)"}", style = MaterialTheme.typography.bodySmall)
                    Text("Status Raw -> Std: ${ev.eventStatusRaw ?: "Null"} -> ${ev.eventStatusNormalized}", style = MaterialTheme.typography.bodySmall)
                    Text("Score: ${ev.homeScore?.toString() ?: "-"} - ${ev.awayScore?.toString() ?: "-"}", style = MaterialTheme.typography.bodySmall)
                    Text("Scheduled Kickoff: ${formatTimestamp(ev.scheduledKickoffMs)}", style = MaterialTheme.typography.bodySmall)
                    Text("Observations: ${ev.observationCount} · SHA-256: ${ev.rawPayloadSha256.take(16)}...", style = MaterialTheme.typography.labelSmall, color = OmegaTextMuted)
                    HorizontalDivider(color = OmegaSurfaceOutline)
                    Text("Original Raw Payload:", style = MaterialTheme.typography.labelSmall, color = OmegaCyan)
                    Text(
                        text = ev.rawPayload.take(900),
                        style = MaterialTheme.typography.labelSmall,
                        fontFamily = FontFamily.Monospace,
                        color = OmegaTextSecondary
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = { inspectEvent = null }) {
                    Text("Close")
                }
            }
        )
    }

    reviewTarget?.let { (ev, targetStatus) ->
        AlertDialog(
            onDismissRequest = { reviewTarget = null },
            title = { Text("Set Verification: ${targetStatus.label}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("${ev.homeTeamRaw} vs ${ev.awayTeamRaw} (${ev.platformId})", style = MaterialTheme.typography.bodySmall)
                    OutlinedTextField(
                        value = reviewNotesDraft,
                        onValueChange = { reviewNotesDraft = it },
                        label = { Text("Required Audit Notes") },
                        placeholder = { Text("Explain verification evidence or rejection reason") },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("verification_notes_input")
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onReviewEvent(ev.normalizedEventId, targetStatus, reviewNotesDraft)
                        reviewTarget = null
                    },
                    enabled = reviewNotesDraft.isNotBlank(),
                    colors = ButtonDefaults.buttonColors(containerColor = OmegaCyan, contentColor = OmegaNavyBackground)
                ) {
                    Text("Submit Decision")
                }
            },
            dismissButton = {
                TextButton(onClick = { reviewTarget = null }) { Text("Cancel") }
            }
        )
    }

    matchReviewTarget?.let { (match, confirmed) ->
        AlertDialog(
            onDismissRequest = { matchReviewTarget = null },
            title = { Text(if (confirmed) "Confirm Cross-Platform Match" else "Reject as Different Events") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Confidence: ${(match.confidenceScore * 100).toInt()}% · Category: ${match.categoryId}", style = MaterialTheme.typography.bodySmall)
                    OutlinedTextField(
                        value = matchNotesDraft,
                        onValueChange = { matchNotesDraft = it },
                        label = { Text("Analyst Review Notes") },
                        placeholder = { Text("Justification for audit trail") },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onReviewIdentityMatch(match.matchId, confirmed, matchNotesDraft)
                        matchReviewTarget = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = OmegaCyan, contentColor = OmegaNavyBackground)
                ) {
                    Text("Confirm")
                }
            },
            dismissButton = {
                TextButton(onClick = { matchReviewTarget = null }) { Text("Cancel") }
            }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun NormalizedEventVerificationCard(
    event: NormalizedEventEntity,
    auditTrail: List<EventVerificationRecordEntity>,
    canOperate: Boolean,
    onInspectRaw: () -> Unit,
    onRequestReview: (EventVerificationStatus) -> Unit
) {
    val status = EventVerificationStatus.fromRaw(event.verificationStatus)
    val statusColor = verificationStatusColor(status)
    val latestReasons = remember(auditTrail) {
        val rawJson = auditTrail.firstOrNull()?.reasonsJson ?: return@remember emptyList<String>()
        runCatching {
            val arr = JSONArray(rawJson)
            (0 until arr.length()).map { arr.optString(it) }.filter { it.isNotBlank() }
        }.getOrDefault(emptyList())
    }

    OmegaCard(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                StatusBadge(text = status.label, color = statusColor)
                StatusBadge(text = event.categoryId, color = OmegaCobalt)
            }
            Text(event.platformId.uppercase(), style = MaterialTheme.typography.labelMedium, color = OmegaCyan)
        }
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = "${event.homeTeamRaw} vs ${event.awayTeamRaw}",
            style = MaterialTheme.typography.titleMedium
        )
        Text(
            text = "Normalized: ${event.homeTeamNormalized} vs ${event.awayTeamNormalized}",
            style = MaterialTheme.typography.labelSmall,
            color = OmegaSuccess
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = "Score: ${event.homeScore?.toString() ?: "-"} : ${event.awayScore?.toString() ?: "-"} · Status: ${event.eventStatusNormalized} · Obs Count: ${event.observationCount}",
            style = MaterialTheme.typography.bodySmall,
            color = OmegaTextSecondary
        )
        Text(
            text = "Competition: ${event.competitionNormalized ?: "Unlisted"} · Kickoff: ${formatTimestamp(event.scheduledKickoffMs)} · Observed: ${formatTimestamp(event.latestObservationAtMs)}",
            style = MaterialTheme.typography.labelSmall,
            color = OmegaTextMuted
        )

        if (latestReasons.isNotEmpty()) {
            Spacer(modifier = Modifier.height(6.dp))
            latestReasons.take(3).forEach { reason ->
                Text("• $reason", style = MaterialTheme.typography.labelSmall, color = OmegaWarning)
            }
        }

        Spacer(modifier = Modifier.height(10.dp))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(
                onClick = onInspectRaw,
                border = BorderStroke(1.dp, OmegaSurfaceOutline),
                modifier = Modifier.height(48.dp)
            ) {
                Icon(Icons.Outlined.Visibility, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text("Raw vs Normalized")
            }
            if (canOperate) {
                if (status != EventVerificationStatus.VERIFIED) {
                    Button(
                        onClick = { onRequestReview(EventVerificationStatus.VERIFIED) },
                        colors = ButtonDefaults.buttonColors(containerColor = OmegaCyan, contentColor = OmegaNavyBackground),
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("verify_event_${event.normalizedEventId}")
                    ) {
                        Icon(Icons.Outlined.CheckCircle, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Verify")
                    }
                }
                if (status != EventVerificationStatus.PARTIALLY_VERIFIED) {
                    OutlinedButton(
                        onClick = { onRequestReview(EventVerificationStatus.PARTIALLY_VERIFIED) },
                        border = BorderStroke(1.dp, OmegaCobalt),
                        modifier = Modifier.height(48.dp)
                    ) {
                        Text("Partial")
                    }
                }
                if (status != EventVerificationStatus.REJECTED) {
                    OutlinedButton(
                        onClick = { onRequestReview(EventVerificationStatus.REJECTED) },
                        border = BorderStroke(1.dp, OmegaError.copy(alpha = 0.7f)),
                        modifier = Modifier.height(48.dp)
                    ) {
                        Text("Reject", color = OmegaError)
                    }
                }
            }
        }
    }
}

fun verificationStatusColor(status: EventVerificationStatus): Color = when (status) {
    EventVerificationStatus.VERIFIED -> OmegaSuccess
    EventVerificationStatus.PARTIALLY_VERIFIED -> OmegaCobalt
    EventVerificationStatus.PENDING_VERIFICATION,
    EventVerificationStatus.REQUIRES_REVIEW,
    EventVerificationStatus.DUPLICATE -> OmegaWarning
    EventVerificationStatus.REJECTED -> OmegaError
}
