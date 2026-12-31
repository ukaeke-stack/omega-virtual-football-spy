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
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.outlined.Clear
import androidx.compose.material.icons.outlined.DeleteSweep
import androidx.compose.material.icons.outlined.MonitorHeart
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Terminal
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.local.CommandConfirmationEntity
import com.example.data.local.CommandExecutionRecordEntity
import com.example.data.local.CommandLogEntity
import com.example.data.model.CommandExecutionStatus
import com.example.data.model.UserRole
import com.example.data.phase7.CommandExecutionOutcomeP7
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
import com.example.ui.theme.OmegaSurface
import com.example.ui.theme.OmegaSurfaceElevated
import com.example.ui.theme.OmegaSurfaceOutline
import com.example.ui.theme.OmegaTextMuted
import com.example.ui.theme.OmegaTextSecondary
import com.example.ui.theme.OmegaWarning

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CommandCentreScreen(
    commandInput: String,
    isProcessing: Boolean,
    lastResult: CommandLogEntity?,
    history: List<CommandLogEntity>,
    onInputChange: (String) -> Unit,
    onSend: () -> Unit,
    onClearInput: () -> Unit,
    onClearHistory: () -> Unit,
    onSelectExample: (String) -> Unit,
    // Phase 7 optional extensions (preserve backward compatibility with existing tests)
    currentUserRole: UserRole = UserRole.ANALYST,
    lastOutcomeP7: CommandExecutionOutcomeP7? = null,
    executionRecords: List<CommandExecutionRecordEntity> = emptyList(),
    pendingConfirmations: List<CommandConfirmationEntity> = emptyList(),
    activeJobsCount: Int = 0,
    onRerunCommand: (String) -> Unit = onSelectExample,
    onCancelJob: (String) -> Unit = {},
    onRetryJob: (String) -> Unit = {},
    onDecideConfirmation: (String, Boolean, String) -> Unit = { _, _, _ -> },
    onOpenOperationsMonitor: () -> Unit = {}
) {
    var showClearConfirm by remember { mutableStateOf(false) }
    var historySearch by remember { mutableStateOf("") }
    var statusFilter by remember { mutableStateOf("ALL") }

    val exampleCommands = remember {
        listOf(
            "Run diagnostic on all platforms",
            "Show system health report",
            "Search historical vault",
            "Run historical integrity check",
            "Run pattern analysis",
            "Run statistical analysis",
            "Compare available platform datasets",
            "List recurring schedules",
            "List active jobs",
            "Export historical CSV",
            "Show pending event verification"
        )
    }

    val filteredRecords = remember(executionRecords, historySearch, statusFilter) {
        executionRecords.filter { rec ->
            val okStatus = statusFilter == "ALL" || rec.executionStatus.equals(statusFilter, true)
            val q = historySearch.trim()
            val okSearch = q.isBlank() ||
                rec.originalCommand.contains(q, true) ||
                rec.operationType.contains(q, true) ||
                rec.resultSummary.contains(q, true) ||
                rec.targetPlatform.contains(q, true)
            okStatus && okSearch
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            SectionHeader(
                title = "OMEGA Command Centre",
                subtitle = "Phase 7 Operational: Safe natural-language command execution, RBAC & confirmation gates, live job tracking, and recurring autonomous operations backed by Room SQLite v${com.example.data.local.OmegaDatabase.CURRENT_SCHEMA_VERSION}.",
                trailing = {
                    OutlinedButton(
                        onClick = onOpenOperationsMonitor,
                        border = BorderStroke(1.dp, OmegaCyan.copy(alpha = 0.6f)),
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("open_operations_monitor_button")
                    ) {
                        Icon(Icons.Outlined.MonitorHeart, contentDescription = "Open Operations Monitor", tint = OmegaCyan, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(if (activeJobsCount > 0) "Ops ($activeJobsCount active)" else "Ops Monitor", color = OmegaCyan)
                    }
                }
            )
        }

        if (pendingConfirmations.isNotEmpty()) {
            items(pendingConfirmations, key = { it.confirmationId }) { cfm ->
                PendingConfirmationCard(
                    confirmation = cfm,
                    onApprove = { id -> onDecideConfirmation(id, true, "Approved from Command Centre") },
                    onReject = { id -> onDecideConfirmation(id, false, "Rejected from Command Centre") }
                )
            }
        }

        item {
            OmegaCard(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Terminal,
                            contentDescription = null,
                            tint = OmegaCyan
                        )
                        Text(
                            text = "Command Workstation",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                    StatusBadge(
                        text = currentUserRole.label,
                        color = if (currentUserRole.canManagePlatforms()) OmegaSuccess else if (currentUserRole.canOperateObservations()) OmegaCyan else OmegaWarning
                    )
                }
                Spacer(modifier = Modifier.height(10.dp))

                OutlinedTextField(
                    value = commandInput,
                    onValueChange = onInputChange,
                    placeholder = {
                        Text(
                            text = stringResource(R.string.command_placeholder),
                            color = OmegaTextMuted
                        )
                    },
                    minLines = 3,
                    maxLines = 6,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                    keyboardActions = KeyboardActions(onSend = { if (!isProcessing) onSend() }),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = OmegaCyan,
                        unfocusedBorderColor = OmegaSurfaceOutline,
                        focusedContainerColor = OmegaNavyBackground,
                        unfocusedContainerColor = OmegaNavyBackground,
                        focusedTextColor = MaterialTheme.colorScheme.onSurface,
                        unfocusedTextColor = MaterialTheme.colorScheme.onSurface
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("command_input_field")
                )

                Spacer(modifier = Modifier.height(12.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Button(
                        onClick = onSend,
                        enabled = !isProcessing,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = OmegaCyan,
                            contentColor = OmegaNavyBackground
                        ),
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("command_send_button")
                    ) {
                        if (isProcessing) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                color = OmegaNavyBackground,
                                strokeWidth = 2.dp
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Executing...")
                        } else {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.Send,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("SEND")
                        }
                    }

                    OutlinedButton(
                        onClick = onClearInput,
                        enabled = !isProcessing && commandInput.isNotEmpty(),
                        border = BorderStroke(1.dp, OmegaSurfaceOutline),
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("command_clear_button")
                    ) {
                        Icon(Icons.Outlined.Clear, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("CLEAR")
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))
                Text(
                    text = "SUPPORTED OPERATIONAL TEMPLATES",
                    style = MaterialTheme.typography.labelMedium,
                    color = OmegaTextSecondary
                )
                Spacer(modifier = Modifier.height(8.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    exampleCommands.forEach { sample ->
                        AssistChip(
                            onClick = { onSelectExample(sample) },
                            label = { Text(text = sample, style = MaterialTheme.typography.bodySmall) },
                            colors = AssistChipDefaults.assistChipColors(
                                containerColor = OmegaSurfaceElevated,
                                labelColor = MaterialTheme.colorScheme.onSurface
                            ),
                            border = BorderStroke(1.dp, OmegaSurfaceOutline)
                        )
                    }
                }
            }
        }

        if (lastOutcomeP7 != null) {
            val matchRec = executionRecords.firstOrNull { it.executionId == lastOutcomeP7.executionId }
            if (matchRec != null) {
                item {
                    CommandExecutionRecordCard(
                        record = matchRec,
                        isHighlighted = true,
                        onRerun = onRerunCommand,
                        onCancelJob = onCancelJob,
                        onRetryJob = onRetryJob
                    )
                }
            }
        } else if (lastResult != null) {
            item {
                LegacyCommandResultCard(record = lastResult, title = "Latest Execution Result")
            }
        }

        item {
            SectionHeader(
                title = "Execution Ledger (${if (executionRecords.isNotEmpty()) executionRecords.size else history.size})",
                subtitle = "Durable, append-only Room SQLite v${com.example.data.local.OmegaDatabase.CURRENT_SCHEMA_VERSION} history. Re-running commands creates new traceable records.",
                trailing = {
                    if (history.isNotEmpty()) {
                        OutlinedButton(
                            onClick = { showClearConfirm = true },
                            border = BorderStroke(1.dp, OmegaError.copy(alpha = 0.5f)),
                            modifier = Modifier.height(48.dp)
                        ) {
                            Icon(
                                Icons.Outlined.DeleteSweep,
                                contentDescription = "Clear legacy log",
                                tint = OmegaError,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Clear Log", color = OmegaError)
                        }
                    }
                }
            )
        }

        if (executionRecords.isNotEmpty()) {
            item {
                OutlinedTextField(
                    value = historySearch,
                    onValueChange = { historySearch = it },
                    placeholder = { Text("Search command history, operation, or platform...", color = OmegaTextMuted) },
                    leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null, tint = OmegaTextMuted) },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("command_history_search")
                )
                Spacer(modifier = Modifier.height(8.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("ALL", "EXECUTED", "FAILED", "DENIED", "UNSUPPORTED", "CONFIRMATION_REQUIRED", "CANCELLED").forEach { st ->
                        FilterChip(
                            selected = statusFilter == st,
                            onClick = { statusFilter = st },
                            label = { Text(st.replace('_', ' '), style = MaterialTheme.typography.labelSmall) }
                        )
                    }
                }
            }
            if (filteredRecords.isEmpty()) {
                item {
                    EmptyStatePanel(
                        icon = Icons.Outlined.Terminal,
                        title = "No Matching Executions",
                        description = "Adjust the search query or status filter to inspect other ledger entries."
                    )
                }
            } else {
                items(filteredRecords, key = { it.executionId }) { rec ->
                    CommandExecutionRecordCard(
                        record = rec,
                        onRerun = onRerunCommand,
                        onCancelJob = onCancelJob,
                        onRetryJob = onRetryJob
                    )
                }
            }
        } else if (history.isEmpty()) {
            item {
                EmptyStatePanel(
                    icon = Icons.Outlined.Terminal,
                    title = "No Commands Executed Yet",
                    description = "Submit an instruction above to inspect safe classification, RBAC checks, job execution, provenance, and limitations."
                )
            }
        } else {
            items(history, key = { it.commandId }) { item ->
                LegacyCommandResultCard(record = item, title = null)
            }
        }
    }

    if (showClearConfirm) {
        AlertDialog(
            onDismissRequest = { showClearConfirm = false },
            title = { Text("Clear Legacy Command Log?") },
            text = { Text("Clears the legacy session command log. Durable execution ledger and immutable audit records remain preserved.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        showClearConfirm = false
                        onClearHistory()
                    }
                ) {
                    Text("Confirm Clear", color = OmegaError)
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearConfirm = false }) {
                    Text("Cancel")
                }
            }
        )
    }
}

@Composable
private fun LegacyCommandResultCard(
    record: CommandLogEntity,
    title: String?
) {
    val status = CommandExecutionStatus.fromRaw(record.executionStatus)
    val badgeColor = when (status) {
        CommandExecutionStatus.EXECUTED -> OmegaSuccess
        CommandExecutionStatus.PARTIAL_PHASE_1 -> OmegaCyan
        CommandExecutionStatus.UNSUPPORTED_IN_PHASE_1 -> OmegaWarning
        CommandExecutionStatus.INVALID -> OmegaError
    }

    OmegaCard(
        modifier = Modifier.fillMaxWidth(),
        containerColor = if (title != null) OmegaSurfaceElevated else OmegaSurface,
        borderColor = if (title != null) badgeColor.copy(alpha = 0.55f) else OmegaSurfaceOutline
    ) {
        if (title != null) {
            Text(text = title.uppercase(), style = MaterialTheme.typography.labelMedium, color = OmegaCyan)
            Spacer(modifier = Modifier.height(6.dp))
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            StatusBadge(text = status.label, color = badgeColor)
            Text(text = formatTimestamp(record.executedAtMs), style = MaterialTheme.typography.labelSmall, color = OmegaTextMuted)
        }
        Spacer(modifier = Modifier.height(8.dp))
        Text(text = "> ${record.rawCommand}", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface)
        Spacer(modifier = Modifier.height(6.dp))
        Surface(
            color = OmegaNavyBackground,
            shape = MaterialTheme.shapes.small,
            border = BorderStroke(1.dp, OmegaSurfaceOutline),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(
                    text = "Intent: ${record.interpretedIntent}  |  Platform: ${record.targetPlatform}",
                    style = MaterialTheme.typography.labelSmall,
                    color = OmegaCobalt
                )
                Text(
                    text = "Category: ${record.targetCategory}  |  Timeframe: ${record.targetTimeframe}",
                    style = MaterialTheme.typography.labelSmall,
                    color = OmegaTextSecondary
                )
                Text(
                    text = "Evidence: ${record.evidenceRefs}",
                    style = MaterialTheme.typography.labelSmall,
                    color = OmegaTextMuted
                )
            }
        }
        Spacer(modifier = Modifier.height(8.dp))
        Text(text = record.resultSummary, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface)
        if (record.limitations.isNotBlank()) {
            Spacer(modifier = Modifier.height(6.dp))
            Text(text = "Limitations: ${record.limitations}", style = MaterialTheme.typography.bodySmall, color = OmegaWarning)
        }
    }
}
