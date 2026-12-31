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
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.DoneAll
import androidx.compose.material.icons.outlined.NotificationsNone
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.WorkHistory
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.local.CommandExecutionRecordEntity
import com.example.data.local.JobExecutionEntity
import com.example.data.local.JobStateTransitionEntity
import com.example.data.local.ObservationSessionEntity
import com.example.data.local.OperationalNotificationEntity
import com.example.data.local.OperationalScheduleEntity
import com.example.data.local.PlatformEntity
import com.example.data.model.PlatformConnectionStatus
import com.example.data.model.UserRole
import com.example.data.model.VirtualCategory
import com.example.data.phase7.CommandOperationType
import com.example.data.phase7.OperationsMetricsSnapshot
import com.example.data.phase7.ScheduleFrequencyPreset
import com.example.data.phase7.ScheduleRequest
import com.example.data.phase7.ScheduleTimeCalculator
import com.example.ui.components.EmptyStatePanel
import com.example.ui.components.OmegaCard
import com.example.ui.components.SectionHeader
import com.example.ui.components.StatusBadge
import com.example.ui.theme.OmegaCyan
import com.example.ui.theme.OmegaError
import com.example.ui.theme.OmegaNavyBackground
import com.example.ui.theme.OmegaSuccess
import com.example.ui.theme.OmegaSurface
import com.example.ui.theme.OmegaSurfaceOutline
import com.example.ui.theme.OmegaTextMuted
import com.example.ui.theme.OmegaTextSecondary
import com.example.ui.theme.OmegaWarning
import kotlinx.coroutines.launch

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun OperationsDashboardScreen(
    metrics: OperationsMetricsSnapshot,
    platforms: List<PlatformEntity>,
    sessions: List<ObservationSessionEntity>,
    jobs: List<JobExecutionEntity>,
    schedules: List<OperationalScheduleEntity>,
    recentCommands: List<CommandExecutionRecordEntity>,
    transitions: List<JobStateTransitionEntity>,
    notifications: List<OperationalNotificationEntity>,
    currentUserRole: UserRole,
    onCancelJob: (String) -> Unit,
    onRetryJob: (String) -> Unit,
    onFetchJobTransitions: suspend (String) -> List<JobStateTransitionEntity>,
    onSaveSchedule: (ScheduleRequest) -> Unit,
    onToggleSchedule: (String, Boolean) -> Unit,
    onTriggerScheduleNow: (String) -> Unit,
    onDeleteSchedule: (String) -> Unit,
    onMarkNotificationRead: (String) -> Unit,
    onMarkAllNotificationsRead: () -> Unit,
    onDismissNotification: (String) -> Unit
) {
    var selectedTab by remember { mutableIntStateOf(0) }
    var jobFilter by remember { mutableStateOf("ALL") }
    var editingSchedule by remember { mutableStateOf<OperationalScheduleEntity?>(null) }
    var showCreateSchedule by remember { mutableStateOf(false) }
    var schedulePendingDelete by remember { mutableStateOf<OperationalScheduleEntity?>(null) }
    var inspectingJob by remember { mutableStateOf<JobExecutionEntity?>(null) }
    var inspectedTransitions by remember { mutableStateOf<List<JobStateTransitionEntity>>(emptyList()) }
    val scope = rememberCoroutineScope()

    val tabs = listOf("Overview", "Jobs (${jobs.size})", "Schedules (${schedules.size})", "Alerts (${notifications.count { !it.isRead }})")
    val canOperate = currentUserRole.canOperateObservations()
    val canManageSchedules = currentUserRole.canManagePlatforms()

    Column(modifier = Modifier.fillMaxSize()) {
        Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
            SectionHeader(
                title = "Operations Monitor",
                subtitle = "Live command executions, job queue, recurring WorkManager schedules, observation sessions, and deduplicated operational alerts from Room SQLite v${com.example.data.local.OmegaDatabase.CURRENT_SCHEMA_VERSION}.",
                trailing = {
                    StatusBadge(
                        text = currentUserRole.label,
                        color = if (canManageSchedules) OmegaSuccess else if (canOperate) OmegaCyan else OmegaWarning
                    )
                }
            )
        }

        ScrollableTabRow(
            selectedTabIndex = selectedTab,
            containerColor = OmegaSurface,
            contentColor = OmegaCyan,
            edgePadding = 16.dp,
            modifier = Modifier.testTag("operations_tabs")
        ) {
            tabs.forEachIndexed { idx, label ->
                Tab(
                    selected = selectedTab == idx,
                    onClick = { selectedTab = idx },
                    text = { Text(label) },
                    modifier = Modifier.testTag("operations_tab_$idx")
                )
            }
        }

        when (selectedTab) {
            0 -> {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    item {
                        FlowRow(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            OpKpiCard("Active Jobs", metrics.activeJobs.toString(), if (metrics.activeJobs > 0) OmegaCyan else OmegaTextSecondary, Modifier.weight(1f))
                            OpKpiCard("Queued", metrics.queuedJobs.toString(), OmegaWarning, Modifier.weight(1f))
                            OpKpiCard("Completed", metrics.completedJobs.toString(), OmegaSuccess, Modifier.weight(1f))
                            OpKpiCard("Failed", metrics.failedJobs.toString(), if (metrics.failedJobs > 0) OmegaError else OmegaTextSecondary, Modifier.weight(1f))
                        }
                    }
                    item {
                        FlowRow(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            OpKpiCard("Schedules On", "${metrics.enabledSchedules}/${metrics.totalSchedules}", OmegaCyan, Modifier.weight(1f))
                            OpKpiCard("Success Rate", "${metrics.successRatePct}%", if (metrics.successRatePct >= 80 || metrics.completedJobs == 0) OmegaSuccess else OmegaWarning, Modifier.weight(1f))
                            OpKpiCard("Avg Duration", "${metrics.avgJobDurationMs}ms", OmegaTextSecondary, Modifier.weight(1f))
                            OpKpiCard("Unread Alerts", metrics.unreadOperationalAlerts.toString(), if (metrics.unreadOperationalAlerts > 0) OmegaWarning else OmegaTextSecondary, Modifier.weight(1f))
                        }
                    }

                    item {
                        OmegaCard(modifier = Modifier.fillMaxWidth()) {
                            Text("Platform Observation Readiness", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface)
                            Spacer(modifier = Modifier.height(6.dp))
                            val notConfigured = platforms.count { PlatformConnectionStatus.fromRaw(it.connectionStatus) == PlatformConnectionStatus.NOT_CONFIGURED }
                            val verified = platforms.count { PlatformConnectionStatus.fromRaw(it.connectionStatus).isDataReady() }
                            val openSessions = sessions.count { it.sessionStatus == "ACTIVE" || it.sessionStatus == "PAUSED" }
                            Text(
                                text = "Registered: ${platforms.size} | DATA_VERIFIED: $verified | NOT_CONFIGURED: $notConfigured | Open Sessions: $openSessions",
                                style = MaterialTheme.typography.bodySmall,
                                color = OmegaTextSecondary
                            )
                            if (notConfigured > 0) {
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = "Warning: $notConfigured platform(s) remain NOT_CONFIGURED. Scheduled checks report honest state and never invent events.",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = OmegaWarning
                                )
                            }
                            if (metrics.pendingConfirmations > 0) {
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = "${metrics.pendingConfirmations} command confirmation(s) awaiting operator approval in Command Centre.",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = OmegaError
                                )
                            }
                        }
                    }

                    item {
                        Text("Recent Command Activity (${recentCommands.size})", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface)
                    }
                    if (recentCommands.isEmpty()) {
                        item {
                            EmptyStatePanel(
                                icon = Icons.Outlined.WorkHistory,
                                title = "No Operational Executions Yet",
                                description = "Execute commands from the Command Centre to populate live job, schedule, and command telemetry."
                            )
                        }
                    } else {
                        items(recentCommands.take(8), key = { it.executionId }) { rec ->
                            CommandExecutionRecordCard(record = rec, canRerun = false)
                        }
                    }
                }
            }

            1 -> {
                val filteredJobs = remember(jobs, jobFilter) {
                    when (jobFilter) {
                        "ACTIVE" -> jobs.filter { it.currentStatus in setOf("QUEUED", "VALIDATING", "RUNNING", "CANCEL_REQUESTED") }
                        "COMPLETED" -> jobs.filter { it.currentStatus == "COMPLETED" }
                        "FAILED" -> jobs.filter { it.currentStatus in setOf("FAILED", "EXPIRED") }
                        "CANCELLED" -> jobs.filter { it.currentStatus == "CANCELLED" }
                        else -> jobs
                    }
                }
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    item {
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf("ALL", "ACTIVE", "COMPLETED", "FAILED", "CANCELLED").forEach { key ->
                                FilterChip(
                                    selected = jobFilter == key,
                                    onClick = { jobFilter = key },
                                    label = { Text(key) }
                                )
                            }
                        }
                    }
                    if (filteredJobs.isEmpty()) {
                        item {
                            EmptyStatePanel(
                                icon = Icons.Outlined.WorkHistory,
                                title = "No Jobs Matching Filter",
                                description = "Background and Command Centre jobs appear here with live state transitions, progress, and retry controls."
                            )
                        }
                    } else {
                        items(filteredJobs, key = { it.jobId }) { job ->
                            JobExecutionCard(
                                job = job,
                                canOperate = canOperate,
                                onCancel = onCancelJob,
                                onRetry = onRetryJob,
                                onInspectTransitions = { target ->
                                    inspectingJob = target
                                    scope.launch {
                                        inspectedTransitions = onFetchJobTransitions(target.jobId)
                                    }
                                }
                            )
                        }
                    }
                }
            }

            2 -> {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    item {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Recurring Autonomous Schedules",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Button(
                                onClick = { showCreateSchedule = true },
                                enabled = canManageSchedules,
                                colors = ButtonDefaults.buttonColors(containerColor = OmegaCyan, contentColor = OmegaNavyBackground),
                                modifier = Modifier
                                    .height(48.dp)
                                    .testTag("create_schedule_button")
                            ) {
                                Icon(Icons.Outlined.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("New Schedule")
                            }
                        }
                        if (!canManageSchedules) {
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = "Creating, editing, or deleting recurring schedules requires Administrator or Super Administrator role.",
                                style = MaterialTheme.typography.labelSmall,
                                color = OmegaWarning
                            )
                        }
                    }
                    if (schedules.isEmpty()) {
                        item {
                            EmptyStatePanel(
                                icon = Icons.Outlined.Schedule,
                                title = "No Recurring Schedules",
                                description = "Create controlled WorkManager schedules for diagnostics, integrity checks, pattern analysis, or statistical runs."
                            )
                        }
                    } else {
                        items(schedules, key = { it.scheduleId }) { sched ->
                            val platStatus = platforms.firstOrNull { it.platformId == sched.targetPlatform }?.connectionStatus
                            OperationalScheduleCard(
                                schedule = sched,
                                canManage = canManageSchedules,
                                canRunNow = canOperate,
                                platformStatusLabel = platStatus,
                                onToggleEnabled = onToggleSchedule,
                                onRunNow = onTriggerScheduleNow,
                                onEdit = { editingSchedule = it },
                                onDeleteRequest = { schedulePendingDelete = it }
                            )
                        }
                    }
                }
            }

            3 -> {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    item {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Operational Alerts (${notifications.size})", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface)
                            if (notifications.any { !it.isRead }) {
                                OutlinedButton(
                                    onClick = onMarkAllNotificationsRead,
                                    border = BorderStroke(1.dp, OmegaSurfaceOutline),
                                    modifier = Modifier.height(48.dp)
                                ) {
                                    Icon(Icons.Outlined.DoneAll, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("Mark All Read")
                                }
                            }
                        }
                    }
                    if (notifications.isEmpty()) {
                        item {
                            EmptyStatePanel(
                                icon = Icons.Outlined.NotificationsNone,
                                title = "No Operational Alerts",
                                description = "Deduplicated job completions, failures, schedule issues, and integrity warnings appear here."
                            )
                        }
                    } else {
                        items(notifications, key = { it.notificationId }) { notif ->
                            OperationalNotificationCard(
                                notification = notif,
                                onMarkRead = onMarkNotificationRead,
                                onDismiss = onDismissNotification
                            )
                        }
                    }
                    item {
                        Spacer(modifier = Modifier.height(8.dp))
                        Text("Recent Job State Transitions (${transitions.size})", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface)
                    }
                    items(transitions.take(25), key = { it.transitionId }) { tr ->
                        TransitionRow(tr)
                    }
                }
            }
        }
    }

    if (showCreateSchedule || editingSchedule != null) {
        ScheduleEditorDialog(
            existing = editingSchedule,
            platforms = platforms,
            onDismiss = {
                showCreateSchedule = false
                editingSchedule = null
            },
            onSave = { req ->
                onSaveSchedule(req)
                showCreateSchedule = false
                editingSchedule = null
            }
        )
    }

    schedulePendingDelete?.let { sched ->
        AlertDialog(
            onDismissRequest = { schedulePendingDelete = null },
            title = { Text("Delete Recurring Schedule?") },
            text = { Text("This deletes '${sched.name}' and cancels its WorkManager periodic task. Audit records remain preserved.") },
            confirmButton = {
                TextButton(onClick = {
                    onDeleteSchedule(sched.scheduleId)
                    schedulePendingDelete = null
                }) { Text("Confirm Delete", color = OmegaError) }
            },
            dismissButton = {
                TextButton(onClick = { schedulePendingDelete = null }) { Text("Cancel") }
            }
        )
    }

    inspectingJob?.let { job ->
        AlertDialog(
            onDismissRequest = { inspectingJob = null },
            title = { Text("Job Timeline: ${job.jobId}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (inspectedTransitions.isEmpty()) {
                        Text("No transitions recorded.", style = MaterialTheme.typography.bodySmall)
                    } else {
                        inspectedTransitions.forEach { tr -> TransitionRow(tr) }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { inspectingJob = null }) { Text("Close") }
            }
        )
    }
}

@Composable
private fun OpKpiCard(label: String, value: String, color: androidx.compose.ui.graphics.Color, modifier: Modifier = Modifier) {
    OmegaCard(modifier = modifier) {
        Text(text = label, style = MaterialTheme.typography.labelSmall, color = OmegaTextSecondary)
        Spacer(modifier = Modifier.height(4.dp))
        Text(text = value, style = MaterialTheme.typography.headlineSmall, color = color, fontWeight = FontWeight.Bold)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ScheduleEditorDialog(
    existing: OperationalScheduleEntity?,
    platforms: List<PlatformEntity>,
    onDismiss: () -> Unit,
    onSave: (ScheduleRequest) -> Unit
) {
    val schedulableOps = remember { CommandOperationType.schedulableOperations() }
    var name by remember { mutableStateOf(existing?.name ?: "") }
    var selectedOp by remember {
        mutableStateOf(existing?.let { CommandOperationType.fromRaw(it.operationType) } ?: CommandOperationType.PLATFORM_CONNECTION_DIAGNOSTICS)
    }
    var targetPlatform by remember { mutableStateOf(existing?.targetPlatform ?: "ALL") }
    var targetCategory by remember { mutableStateOf(existing?.targetCategory ?: "ALL") }
    var frequencyMinutes by remember { mutableIntStateOf(existing?.frequencyMinutes ?: 60) }
    var timezoneId by remember { mutableStateOf(existing?.timezoneId ?: "UTC") }
    var retryLimit by remember { mutableIntStateOf(existing?.retryLimit ?: 2) }
    var isEnabled by remember { mutableStateOf(existing?.isEnabled ?: true) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (existing == null) "Create Recurring Schedule" else "Edit Schedule") },
        text = {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                item {
                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it },
                        label = { Text("Schedule Name") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                item {
                    Text("Operation", style = MaterialTheme.typography.labelSmall, color = OmegaTextSecondary)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        schedulableOps.forEach { op ->
                            FilterChip(
                                selected = selectedOp == op,
                                onClick = { selectedOp = op },
                                label = { Text(op.label, style = MaterialTheme.typography.labelSmall) }
                            )
                        }
                    }
                }
                item {
                    Text("Platform", style = MaterialTheme.typography.labelSmall, color = OmegaTextSecondary)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("ALL" to "All")
                            .plus(platforms.map { it.platformId to it.name })
                            .forEach { (id, lbl) ->
                                FilterChip(
                                    selected = targetPlatform == id,
                                    onClick = { targetPlatform = id },
                                    label = { Text(lbl, style = MaterialTheme.typography.labelSmall) }
                                )
                            }
                    }
                }
                item {
                    Text("Category", style = MaterialTheme.typography.labelSmall, color = OmegaTextSecondary)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("ALL" to "All")
                            .plus(VirtualCategory.entries.map { it.id to it.shortName })
                            .forEach { (id, lbl) ->
                                FilterChip(
                                    selected = targetCategory == id,
                                    onClick = { targetCategory = id },
                                    label = { Text(lbl, style = MaterialTheme.typography.labelSmall) }
                                )
                            }
                    }
                }
                item {
                    Text("Frequency (WorkManager min 15m)", style = MaterialTheme.typography.labelSmall, color = OmegaTextSecondary)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        ScheduleFrequencyPreset.entries.forEach { preset ->
                            FilterChip(
                                selected = frequencyMinutes == preset.minutes,
                                onClick = { frequencyMinutes = preset.minutes },
                                label = { Text(preset.label, style = MaterialTheme.typography.labelSmall) }
                            )
                        }
                    }
                }
                item {
                    Text("Timezone", style = MaterialTheme.typography.labelSmall, color = OmegaTextSecondary)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        ScheduleTimeCalculator.supportedTimezones.forEach { tz ->
                            FilterChip(
                                selected = timezoneId == tz,
                                onClick = { timezoneId = tz },
                                label = { Text(tz, style = MaterialTheme.typography.labelSmall) }
                            )
                        }
                    }
                }
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Enabled", style = MaterialTheme.typography.bodyMedium)
                        Switch(checked = isEnabled, onCheckedChange = { isEnabled = it })
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val effectiveName = name.ifBlank { "${selectedOp.label} (${frequencyMinutes}m)" }
                    onSave(
                        ScheduleRequest(
                            scheduleId = existing?.scheduleId,
                            name = effectiveName,
                            operationType = selectedOp,
                            targetPlatform = targetPlatform,
                            targetCategory = targetCategory,
                            frequencyMinutes = frequencyMinutes,
                            timezoneId = timezoneId,
                            retryLimit = retryLimit,
                            isEnabled = isEnabled
                        )
                    )
                },
                colors = ButtonDefaults.buttonColors(containerColor = OmegaCyan, contentColor = OmegaNavyBackground)
            ) {
                Text("Save Schedule")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
