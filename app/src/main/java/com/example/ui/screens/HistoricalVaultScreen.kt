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
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.Timeline
import androidx.compose.material.icons.outlined.Warning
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
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import kotlinx.coroutines.launch
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import com.example.data.local.HistoricalCorrectionRecordEntity
import com.example.data.local.HistoricalEventRecordEntity
import com.example.data.local.HistoricalExportJobEntity
import com.example.data.local.HistoricalIntegrityReportEntity
import com.example.data.local.HistoricalObservationEntity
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

private enum class VaultWorkspaceTab(val label: String) {
    EVENTS("Event Explorer"),
    TIMELINE("Observation Timeline"),
    INTEGRITY("Integrity & Exports"),
    CORRECTIONS("Audit Corrections")
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun HistoricalVaultScreen(
    historicalEvents: List<HistoricalEventRecordEntity>,
    historicalObservations: List<HistoricalObservationEntity>,
    historicalCorrections: List<HistoricalCorrectionRecordEntity>,
    historicalIntegrityReports: List<HistoricalIntegrityReportEntity>,
    historicalExportJobs: List<HistoricalExportJobEntity>,
    currentUserRole: UserRole,
    onFetchObservations: suspend (String) -> List<HistoricalObservationEntity>,
    onPerformCorrection: suspend (String, String, String, String, String) -> Result<HistoricalCorrectionRecordEntity>,
    onRunIntegrityCheck: suspend () -> HistoricalIntegrityReportEntity,
    onExportData: suspend (String, String?, String?, Long?, Long?) -> HistoricalExportJobEntity,
    onShowBanner: (String) -> Unit
) {
    var selectedTab by remember { mutableStateOf(VaultWorkspaceTab.EVENTS) }
    var selectedPlatform by remember { mutableStateOf("ALL") }
    var selectedCategory by remember { mutableStateOf("ALL") }
    var searchQuery by remember { mutableStateOf("") }
    var inspectEvent by remember { mutableStateOf<HistoricalEventRecordEntity?>(null) }
    var timelineEventObservations by remember { mutableStateOf<List<HistoricalObservationEntity>>(emptyList()) }
    var correctingEvent by remember { mutableStateOf<HistoricalEventRecordEntity?>(null) }
    var fieldNameDraft by remember { mutableStateOf("status") }
    var originalValueDraft by remember { mutableStateOf("") }
    var correctedValueDraft by remember { mutableStateOf("") }
    var reasonDraft by remember { mutableStateOf("") }
    var exportFormat by remember { mutableStateOf("JSON") }

    val canOperate = currentUserRole.canOperateObservations()
    val coroutineScope = rememberCoroutineScope()

    val filteredEvents = remember(historicalEvents, selectedPlatform, selectedCategory, searchQuery) {
        historicalEvents.filter { ev ->
            val matchPlatform = selectedPlatform == "ALL" || ev.platformId == selectedPlatform
            val matchCategory = selectedCategory == "ALL" || ev.categoryId == selectedCategory
            val matchQuery = searchQuery.isBlank() ||
                ev.homeTeamNormalized.contains(searchQuery, ignoreCase = true) ||
                ev.awayTeamNormalized.contains(searchQuery, ignoreCase = true) ||
                ev.competitionRaw?.contains(searchQuery, ignoreCase = true) == true ||
                ev.sourceEventId?.contains(searchQuery, ignoreCase = true) == true
            matchPlatform && matchCategory && matchQuery
        }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("historical_vault_list"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            SectionHeader(
                title = "Historical Data Vault",
                subtitle = "Permanent append-only repository of virtual football events, chronological observation histories, source provenance, and verified corrections."
            )
        }

        item {
            OmegaCard(modifier = Modifier.fillMaxWidth(), containerColor = OmegaSurfaceElevated) {
                Text("Vault Statistics & Filters", style = MaterialTheme.typography.labelMedium, color = OmegaCyan)
                Spacer(modifier = Modifier.height(6.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    StatusBadge(text = "Archived Events: ${historicalEvents.size}", color = OmegaSuccess)
                    StatusBadge(text = "Observations: ${historicalObservations.size}", color = OmegaCobalt)
                    StatusBadge(text = "Corrections: ${historicalCorrections.size}", color = OmegaWarning)
                }

                Spacer(modifier = Modifier.height(10.dp))
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    label = { Text("Search Vault (Team, Competition, ID)") },
                    leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("vault_search_input")
                )

                Spacer(modifier = Modifier.height(8.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    VaultWorkspaceTab.entries.forEach { tab ->
                        FilterChip(
                            selected = selectedTab == tab,
                            onClick = { selectedTab = tab },
                            label = { Text(tab.label) },
                            modifier = Modifier.testTag("vault_tab_${tab.name.lowercase()}")
                        )
                    }
                }

                val platformOptions = remember(historicalEvents) {
                    (listOf("sportybet", "betking", "bet9ja", "msport") + historicalEvents.map { it.platformId }).distinct()
                }
                Spacer(modifier = Modifier.height(8.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = selectedPlatform == "ALL",
                        onClick = { selectedPlatform = "ALL" },
                        label = { Text("All Platforms") }
                    )
                    platformOptions.forEach { pid ->
                        FilterChip(
                            selected = selectedPlatform == pid,
                            onClick = { selectedPlatform = pid },
                            label = { Text(pid.uppercase()) }
                        )
                    }
                }

                Spacer(modifier = Modifier.height(6.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = selectedCategory == "ALL",
                        onClick = { selectedCategory = "ALL" },
                        label = { Text("All Categories") }
                    )
                    VirtualCategory.entries.forEach { cat ->
                        FilterChip(
                            selected = selectedCategory == cat.id,
                            onClick = { selectedCategory = cat.id },
                            label = { Text(cat.shortName) },
                            modifier = Modifier.testTag("vault_cat_${cat.id}")
                        )
                    }
                }
            }
        }

        when (selectedTab) {
            VaultWorkspaceTab.EVENTS -> {
                if (filteredEvents.isEmpty()) {
                    item {
                        EmptyStatePanel(
                            icon = Icons.Outlined.History,
                            title = "No Archived Historical Events Found",
                            description = "Successfully verified Phase 3 event records are automatically archived here as immutable historical vault records."
                        )
                    }
                } else {
                    items(filteredEvents, key = { it.historicalEventId }) { event ->
                        HistoricalEventCard(
                            event = event,
                            canOperate = canOperate,
                            onInspect = { inspectEvent = event },
                            onOpenTimeline = {
                                coroutineScope.launch(kotlinx.coroutines.Dispatchers.IO) {
                                    val obs = onFetchObservations(event.historicalEventId)
                                    kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main) {
                                        timelineEventObservations = obs
                                        selectedTab = VaultWorkspaceTab.TIMELINE
                                    }
                                }
                            },
                            onCorrect = {
                                correctingEvent = event
                                fieldNameDraft = "status"
                                originalValueDraft = event.eventStatusNormalized
                                correctedValueDraft = event.eventStatusNormalized
                                reasonDraft = ""
                            }
                        )
                    }
                }
            }

            VaultWorkspaceTab.TIMELINE -> {
                item {
                    Text(
                        text = if (timelineEventObservations.isNotEmpty()) "Observation Sequence Timeline (${timelineEventObservations.size} records)" else "Select 'Timeline' on any archived event to inspect its full chronological observation history.",
                        style = MaterialTheme.typography.labelMedium,
                        color = OmegaCyan
                    )
                }
                if (timelineEventObservations.isEmpty()) {
                    item {
                        EmptyStatePanel(
                            icon = Icons.Outlined.Timeline,
                            title = "No Timeline Selected",
                            description = "Navigate to Event Explorer and click 'Timeline' on any archived event record."
                        )
                    }
                } else {
                    items(timelineEventObservations, key = { it.observationId }) { obs ->
                        OmegaCard(modifier = Modifier.fillMaxWidth()) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                StatusBadge(text = "Seq #${obs.observationSequence} · ${obs.platformId.uppercase()}", color = OmegaCobalt)
                                Text(formatTimestamp(obs.observedAtMs), style = MaterialTheme.typography.labelSmall, color = OmegaTextMuted)
                            }
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = "Score: ${obs.homeScore?.toString() ?: "-"} : ${obs.awayScore?.toString() ?: "-"} · Status: ${obs.eventStatusNormalized}",
                                style = MaterialTheme.typography.bodyMedium
                            )
                            Text(
                                text = "Source Ref: ${obs.sourceReference} · SHA-256: ${obs.payloadSha256.take(16)}...",
                                style = MaterialTheme.typography.labelSmall,
                                color = OmegaTextSecondary
                            )
                        }
                    }
                }
            }

            VaultWorkspaceTab.INTEGRITY -> {
                item {
                    OmegaCard(modifier = Modifier.fillMaxWidth()) {
                        Text("Integrity Diagnostics & Data Export", style = MaterialTheme.typography.titleMedium, color = OmegaCyan)
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = "Run automated integrity checks verifying chronological sequence, missing observations, and source consistency.",
                            style = MaterialTheme.typography.bodySmall,
                            color = OmegaTextSecondary
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf("JSON", "CSV").forEach { fmt ->
                                FilterChip(
                                    selected = exportFormat == fmt,
                                    onClick = { exportFormat = fmt },
                                    label = { Text("Format: $fmt") },
                                    modifier = Modifier.testTag("export_format_${fmt.lowercase()}")
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(10.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = {
                                    coroutineScope.launch(kotlinx.coroutines.Dispatchers.IO) {
                                        val report = onRunIntegrityCheck()
                                        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main) {
                                            onShowBanner("Integrity check completed: ${report.status}")
                                        }
                                    }
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = OmegaCyan, contentColor = OmegaNavyBackground),
                                modifier = Modifier.testTag("run_integrity_button")
                            ) {
                                Icon(Icons.Outlined.Shield, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Run Integrity Check")
                            }

                            OutlinedButton(
                                onClick = {
                                    coroutineScope.launch(kotlinx.coroutines.Dispatchers.IO) {
                                        val job = onExportData(exportFormat, selectedPlatform, selectedCategory, null, null)
                                        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main) {
                                            onShowBanner("Exported ${job.recordsExported} records as $exportFormat")
                                        }
                                    }
                                },
                                border = BorderStroke(1.dp, OmegaSurfaceOutline),
                                modifier = Modifier.testTag("export_vault_button")
                            ) {
                                Icon(Icons.Outlined.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Export ($exportFormat)")
                            }
                        }
                    }
                }

                item {
                    SectionHeader(title = "Recent Integrity Reports (${historicalIntegrityReports.size})", subtitle = "Diagnostic audit results")
                }
                items(historicalIntegrityReports, key = { it.reportId }) { rep ->
                    OmegaCard(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            StatusBadge(text = rep.status, color = if (rep.status == "PASSED") OmegaSuccess else OmegaWarning)
                            Text(formatTimestamp(rep.generatedAtMs), style = MaterialTheme.typography.labelSmall, color = OmegaTextMuted)
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(rep.summaryNotes, style = MaterialTheme.typography.bodySmall)
                    }
                }

                item {
                    SectionHeader(title = "Export Jobs History (${historicalExportJobs.size})", subtitle = "CSV & JSON export tracking")
                }
                items(historicalExportJobs, key = { it.jobId }) { job ->
                    OmegaCard(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            StatusBadge(text = "${job.exportFormat} · ${job.jobStatus}", color = OmegaSuccess)
                            Text(formatTimestamp(job.createdAtMs), style = MaterialTheme.typography.labelSmall, color = OmegaTextMuted)
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        Text("Exported ${job.recordsExported} records (Platform: ${job.filterPlatform ?: "All"}, Category: ${job.filterCategory ?: "All"})", style = MaterialTheme.typography.bodySmall)
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = job.filePathOrStatusSummary(),
                            style = MaterialTheme.typography.labelSmall,
                            fontFamily = FontFamily.Monospace,
                            color = OmegaTextSecondary
                        )
                    }
                }
            }

            VaultWorkspaceTab.CORRECTIONS -> {
                item {
                    SectionHeader(title = "Append-Only Correction Audit Trail (${historicalCorrections.size})", subtitle = "Immutable audit log of historical record modifications")
                }
                if (historicalCorrections.isEmpty()) {
                    item {
                        EmptyStatePanel(
                            icon = Icons.Outlined.Warning,
                            title = "No Corrections Logged",
                            description = "Controlled corrections preserve original values and require authorized Analyst or Administrator privileges."
                        )
                    }
                } else {
                    items(historicalCorrections, key = { it.correctionId }) { corr ->
                        OmegaCard(modifier = Modifier.fillMaxWidth()) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                StatusBadge(text = "Field: ${corr.fieldName.uppercase()}", color = OmegaWarning)
                                Text(formatTimestamp(corr.correctedAtMs), style = MaterialTheme.typography.labelSmall, color = OmegaTextMuted)
                            }
                            Spacer(modifier = Modifier.height(6.dp))
                            Text("Original: '${corr.originalValue}' -> Corrected: '${corr.correctedValue}'", style = MaterialTheme.typography.bodyMedium)
                            Text("Reason: ${corr.correctionReason}", style = MaterialTheme.typography.bodySmall, color = OmegaTextSecondary)
                            Text("Responsible UID: ${corr.responsibleUid} (${corr.responsibleRole})", style = MaterialTheme.typography.labelSmall, color = OmegaTextMuted)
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
                    Text("Source Event ID: ${ev.sourceEventId ?: "N/A"}", style = MaterialTheme.typography.bodySmall)
                    Text("Competition: ${ev.competitionNormalized ?: "Unlisted"}", style = MaterialTheme.typography.bodySmall)
                    Text("Score: ${ev.homeScore?.toString() ?: "-"} : ${ev.awayScore?.toString() ?: "-"}", style = MaterialTheme.typography.bodySmall)
                    Text("Status: ${ev.eventStatusNormalized} · Verification: ${ev.verificationStatus}", style = MaterialTheme.typography.bodySmall)
                    Text("Observation Count: ${ev.observationCount}", style = MaterialTheme.typography.bodySmall)
                    Text("First Observed: ${formatTimestamp(ev.firstObservedAtMs)}", style = MaterialTheme.typography.labelSmall, color = OmegaTextMuted)
                    Text("Latest Observed: ${formatTimestamp(ev.latestObservedAtMs)}", style = MaterialTheme.typography.labelSmall, color = OmegaTextMuted)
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
                TextButton(onClick = { inspectEvent = null }) { Text("Close") }
            }
        )
    }

    correctingEvent?.let { ev ->
        AlertDialog(
            onDismissRequest = { correctingEvent = null },
            title = { Text("Submit Historical Correction") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("${ev.homeTeamRaw} vs ${ev.awayTeamRaw}", style = MaterialTheme.typography.bodySmall, color = OmegaCyan)
                    OutlinedTextField(
                        value = fieldNameDraft,
                        onValueChange = { fieldNameDraft = it },
                        label = { Text("Field Name (status, homeScore, awayScore)") },
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = correctedValueDraft,
                        onValueChange = { correctedValueDraft = it },
                        label = { Text("Corrected Value") },
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = reasonDraft,
                        onValueChange = { reasonDraft = it },
                        label = { Text("Required Correction Reason") },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("correction_reason_input")
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val eventId = ev.historicalEventId
                        val fName = fieldNameDraft
                        val origVal = originalValueDraft
                        val corrVal = correctedValueDraft
                        val rsn = reasonDraft
                        correctingEvent = null
                        coroutineScope.launch(kotlinx.coroutines.Dispatchers.IO) {
                            val res = onPerformCorrection(eventId, fName, origVal, corrVal, rsn)
                            kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main) {
                                if (res.isSuccess) {
                                    onShowBanner("Historical correction successfully recorded.")
                                } else {
                                    onShowBanner("Correction denied: ${res.exceptionOrNull()?.localizedMessage}")
                                }
                            }
                        }
                    },
                    enabled = reasonDraft.isNotBlank() && correctedValueDraft.isNotBlank(),
                    colors = ButtonDefaults.buttonColors(containerColor = OmegaCyan, contentColor = OmegaNavyBackground)
                ) {
                    Text("Apply Correction")
                }
            },
            dismissButton = {
                TextButton(onClick = { correctingEvent = null }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun HistoricalEventCard(
    event: HistoricalEventRecordEntity,
    canOperate: Boolean,
    onInspect: () -> Unit,
    onOpenTimeline: () -> Unit,
    onCorrect: () -> Unit
) {
    OmegaCard(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                StatusBadge(text = event.verificationStatus, color = OmegaSuccess)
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
            text = "Score: ${event.homeScore?.toString() ?: "-"} : ${event.awayScore?.toString() ?: "-"} · Status: ${event.eventStatusNormalized} · Observations: ${event.observationCount}",
            style = MaterialTheme.typography.bodySmall,
            color = OmegaTextSecondary
        )
        Text(
            text = "Competition: ${event.competitionNormalized ?: "Unlisted"} · Archived: ${formatTimestamp(event.archivedAtMs)}",
            style = MaterialTheme.typography.labelSmall,
            color = OmegaTextMuted
        )

        Spacer(modifier = Modifier.height(10.dp))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(
                onClick = onInspect,
                border = BorderStroke(1.dp, OmegaSurfaceOutline),
                modifier = Modifier.height(48.dp)
            ) {
                Text("Inspect Event")
            }
            OutlinedButton(
                onClick = onOpenTimeline,
                border = BorderStroke(1.dp, OmegaCobalt),
                modifier = Modifier
                    .height(48.dp)
                    .testTag("timeline_btn_${event.historicalEventId}")
            ) {
                Icon(Icons.Outlined.Timeline, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text("Timeline (${event.observationCount})")
            }
            if (canOperate) {
                OutlinedButton(
                    onClick = onCorrect,
                    border = BorderStroke(1.dp, OmegaWarning.copy(alpha = 0.7f)),
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("correct_btn_${event.historicalEventId}")
                ) {
                    Text("Correct", color = OmegaWarning)
                }
            }
        }
    }
}

private fun HistoricalExportJobEntity.filePathOrStatusSummary(): String = filePathOrSummary
