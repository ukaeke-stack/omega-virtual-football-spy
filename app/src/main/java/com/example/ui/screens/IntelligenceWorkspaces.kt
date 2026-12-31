package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.material.icons.outlined.Analytics
import androidx.compose.material.icons.outlined.Assessment
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.FilterList
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Pause
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Psychology
import androidx.compose.material.icons.outlined.Radar
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.SportsEsports
import androidx.compose.material.icons.outlined.Stop
import androidx.compose.material.icons.outlined.TravelExplore
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.data.local.AcquisitionTaskHistoryEntity
import com.example.data.local.NormalizedEventEntity
import com.example.data.local.ObservationRecordEntity
import com.example.data.local.ObservationSessionEntity
import com.example.data.local.PlatformEntity
import com.example.data.local.SystemActivityEntity
import com.example.data.model.EventVerificationStatus
import com.example.data.model.ObservationSessionStatus
import com.example.data.model.UserRole
import com.example.data.model.VirtualCategory
import com.example.ui.components.EmptyStatePanel
import com.example.ui.components.OmegaCard
import com.example.ui.components.PlannedPhaseBanner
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
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import kotlinx.coroutines.delay

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun LiveObservationScreen(
    platforms: List<PlatformEntity>,
    activities: List<SystemActivityEntity>,
    onRefreshStatus: () -> Unit,
    sessions: List<ObservationSessionEntity> = emptyList(),
    acquisitionTasks: List<AcquisitionTaskHistoryEntity> = emptyList(),
    currentUserRole: UserRole = UserRole.ANALYST,
    onStartSession: (platformId: String, categoryId: String, schedulePeriodic: Boolean) -> Unit = { _, _, _ -> },
    onPauseSession: (sessionId: String) -> Unit = {},
    onResumeSession: (sessionId: String) -> Unit = {},
    onStopSession: (sessionId: String) -> Unit = {},
    onRunImmediateCheck: (platformId: String, sessionId: String?) -> Unit = { _, _ -> }
) {
    var selectedPlatformId by remember(platforms) { mutableStateOf(platforms.firstOrNull()?.platformId ?: "sportybet") }
    var selectedCategory by remember { mutableStateOf(VirtualCategory.SCHEDULED_VIRTUAL) }
    var schedulePeriodic by remember { mutableStateOf(true) }
    var selectedTab by remember { mutableStateOf(ObservationSessionStatus.ACTIVE) }
    var showLogs by remember { mutableStateOf(false) }

    var nowMs by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(sessions.any { it.sessionStatus == ObservationSessionStatus.ACTIVE.name }) {
        while (sessions.any { it.sessionStatus == ObservationSessionStatus.ACTIVE.name }) {
            delay(1000L)
            nowMs = System.currentTimeMillis()
        }
    }

    val filteredSessions = remember(sessions, selectedTab) {
        sessions.filter { ObservationSessionStatus.fromRaw(it.sessionStatus) == selectedTab }
    }
    val canOperate = currentUserRole.canOperateObservations()

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("observation_management_list"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            SectionHeader(
                title = "Observation Management",
                subtitle = "Phase 2 session lifecycle, WorkManager background acquisition, and execution diagnostics."
            )
        }

        item {
            OmegaCard(modifier = Modifier.fillMaxWidth()) {
                Text("Start New Observation Session", style = MaterialTheme.typography.titleMedium)
                Spacer(modifier = Modifier.height(8.dp))
                Text("Target Platform", style = MaterialTheme.typography.labelMedium, color = OmegaCyan)
                Spacer(modifier = Modifier.height(4.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    platforms.forEach { platform ->
                        FilterChip(
                            selected = selectedPlatformId == platform.platformId,
                            onClick = { selectedPlatformId = platform.platformId },
                            label = { Text(platform.name + if (!platform.isEnabled) " (Off)" else "") }
                        )
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))
                Text("Virtual Football Category", style = MaterialTheme.typography.labelMedium, color = OmegaCyan)
                Spacer(modifier = Modifier.height(4.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    VirtualCategory.entries.forEach { category ->
                        FilterChip(
                            selected = selectedCategory == category,
                            onClick = { selectedCategory = category },
                            label = { Text(category.shortName) }
                        )
                    }
                }

                Spacer(modifier = Modifier.height(6.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = schedulePeriodic, onCheckedChange = { schedulePeriodic = it }, enabled = canOperate)
                    Text("Schedule periodic WorkManager checks (min 15m interval)", style = MaterialTheme.typography.bodySmall)
                }

                Spacer(modifier = Modifier.height(8.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = { onStartSession(selectedPlatformId, selectedCategory.id, schedulePeriodic) },
                        enabled = canOperate,
                        colors = ButtonDefaults.buttonColors(containerColor = OmegaCyan, contentColor = OmegaNavyBackground),
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("start_observation_button")
                    ) {
                        Icon(Icons.Outlined.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("START OBSERVATION")
                    }
                    OutlinedButton(
                        onClick = onRefreshStatus,
                        border = BorderStroke(1.dp, OmegaCyan),
                        modifier = Modifier.height(48.dp)
                    ) {
                        Icon(Icons.Outlined.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("REFRESH STATUS")
                    }
                    OutlinedButton(
                        onClick = { showLogs = !showLogs },
                        border = BorderStroke(1.dp, OmegaSurfaceOutline),
                        modifier = Modifier.height(48.dp)
                    ) {
                        Text(if (showLogs) "HIDE LOGS" else "VIEW LOGS")
                    }
                }
                if (!canOperate) {
                    Spacer(modifier = Modifier.height(6.dp))
                    Text("Read-only access: Analyst or Administrator role required to start or control sessions.", style = MaterialTheme.typography.labelSmall, color = OmegaWarning)
                }
            }
        }

        item {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(
                    ObservationSessionStatus.ACTIVE,
                    ObservationSessionStatus.PAUSED,
                    ObservationSessionStatus.COMPLETED,
                    ObservationSessionStatus.FAILED
                ).forEach { tab ->
                    val count = sessions.count { ObservationSessionStatus.fromRaw(it.sessionStatus) == tab }
                    FilterChip(
                        selected = selectedTab == tab,
                        onClick = { selectedTab = tab },
                        label = { Text("${tab.label} ($count)") },
                        modifier = Modifier.testTag("session_tab_${tab.name.lowercase()}")
                    )
                }
            }
        }

        if (filteredSessions.isEmpty()) {
            item {
                EmptyStatePanel(
                    icon = Icons.Outlined.Radar,
                    title = "No ${selectedTab.label} Sessions",
                    description = "Use the controls above to launch a permitted observation session tracked in Room SQLite and WorkManager."
                )
            }
        } else {
            items(filteredSessions, key = { it.sessionId }) { session ->
                val status = ObservationSessionStatus.fromRaw(session.sessionStatus)
                val statusColor = when (status) {
                    ObservationSessionStatus.ACTIVE -> OmegaSuccess
                    ObservationSessionStatus.PAUSED -> OmegaWarning
                    ObservationSessionStatus.COMPLETED -> OmegaCyan
                    else -> OmegaError
                }
                val activeMs = if (status == ObservationSessionStatus.ACTIVE) {
                    val segStart = session.pausedAtMs ?: session.startedAtMs
                    session.accumulatedActiveMs + (nowMs - segStart).coerceAtLeast(0L)
                } else {
                    session.accumulatedActiveMs
                }

                OmegaCard(modifier = Modifier.fillMaxWidth(), containerColor = OmegaSurfaceElevated) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("${session.platformId.uppercase()} · ${session.categoryId}", style = MaterialTheme.typography.titleMedium)
                            Text("Session ${session.sessionId} · ${session.observationMethod}", style = MaterialTheme.typography.labelSmall, color = OmegaTextMuted)
                        }
                        StatusBadge(text = status.label, color = statusColor)
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    Text("Active Duration: ${formatDurationHms(activeMs)} · Checks: ${session.checksExecuted} · Verified Retrievals: ${session.verifiedRetrievals}", style = MaterialTheme.typography.bodySmall, color = OmegaCyan)
                    Text("Started: ${formatTimestamp(session.startedAtMs)} · Last Check: ${formatTimestamp(session.lastSuccessfulCheckMs)}", style = MaterialTheme.typography.labelSmall, color = OmegaTextSecondary)
                    Text("Last Activity: ${session.lastActivity}", style = MaterialTheme.typography.bodySmall, color = OmegaTextSecondary)
                    if (!session.errorInfo.isNullOrBlank()) {
                        Text("Error: ${session.errorInfo}", style = MaterialTheme.typography.bodySmall, color = OmegaWarning)
                    }

                    if (canOperate && (status == ObservationSessionStatus.ACTIVE || status == ObservationSessionStatus.PAUSED)) {
                        Spacer(modifier = Modifier.height(10.dp))
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            if (status == ObservationSessionStatus.ACTIVE) {
                                OutlinedButton(onClick = { onPauseSession(session.sessionId) }, modifier = Modifier.height(48.dp)) {
                                    Icon(Icons.Outlined.Pause, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("PAUSE")
                                }
                                OutlinedButton(onClick = { onRunImmediateCheck(session.platformId, session.sessionId) }, modifier = Modifier.height(48.dp)) {
                                    Text("RUN CHECK NOW")
                                }
                            } else {
                                Button(
                                    onClick = { onResumeSession(session.sessionId) },
                                    colors = ButtonDefaults.buttonColors(containerColor = OmegaCyan, contentColor = OmegaNavyBackground),
                                    modifier = Modifier.height(48.dp)
                                ) {
                                    Icon(Icons.Outlined.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("RESUME")
                                }
                            }
                            OutlinedButton(
                                onClick = { onStopSession(session.sessionId) },
                                border = BorderStroke(1.dp, OmegaError.copy(alpha = 0.7f)),
                                modifier = Modifier.height(48.dp)
                            ) {
                                Icon(Icons.Outlined.Stop, contentDescription = null, modifier = Modifier.size(16.dp), tint = OmegaError)
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("STOP", color = OmegaError)
                            }
                        }
                    }
                }
            }
        }

        if (showLogs) {
            item {
                OmegaCard(modifier = Modifier.fillMaxWidth()) {
                    Text("WorkManager Task History (${acquisitionTasks.size}) & Activity Logs", style = MaterialTheme.typography.titleMedium)
                    Spacer(modifier = Modifier.height(8.dp))
                    acquisitionTasks.take(8).forEach { task ->
                        Text(
                            text = "[${formatTimestamp(task.scheduledAtMs)}] ${task.platformId} · ${task.taskStatus} (${task.triggerType}) · ${task.executionSummary}",
                            style = MaterialTheme.typography.labelSmall,
                            color = OmegaCyan,
                            modifier = Modifier.padding(vertical = 2.dp)
                        )
                    }
                    activities.filter { it.activityType.contains("OBSERVATION") || it.activityType.contains("ACQUISITION") || it.activityType.contains("IMPORT") }
                        .take(10)
                        .forEach { log ->
                            Text(
                                text = "[${formatTimestamp(log.createdAtMs)}] ${log.summary}",
                                style = MaterialTheme.typography.labelSmall,
                                color = OmegaTextSecondary,
                                modifier = Modifier.padding(vertical = 2.dp)
                            )
                        }
                }
            }
        }
    }
}

private fun formatDurationHms(ms: Long): String {
    val totalSec = (ms / 1000L).coerceAtLeast(0L)
    val h = totalSec / 3600L
    val m = (totalSec % 3600L) / 60L
    val s = totalSec % 60L
    return String.format(Locale.US, "%02d:%02d:%02d", h, m, s)
}

@Composable
fun VirtualCategoryScreen(
    category: VirtualCategory,
    platforms: List<PlatformEntity>,
    observations: List<ObservationRecordEntity>,
    normalizedEvents: List<NormalizedEventEntity> = emptyList()
) {
    val categoryNormalized = remember(normalizedEvents, category.id) {
        normalizedEvents.filter { it.categoryId == category.id }
    }
    val categoryVault = remember(observations, category.id) {
        observations.filter { it.categoryId == category.id }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            SectionHeader(
                title = category.displayName,
                subtitle = category.description
            )
        }

        item {
            PlannedPhaseBanner(
                phaseLabel = "ISOLATED DATASET · PHASE 3 ACTIVE",
                title = "Strictly Separated Classification (${category.id})",
                description = "OMEGA enforces independent identification, normalization, duplicate detection, and verification pipelines for ${category.displayName}. Datasets are never merged across categories."
            )
        }

        item {
            OmegaCard(modifier = Modifier.fillMaxWidth()) {
                Text("Category Database Classification", style = MaterialTheme.typography.titleMedium)
                Spacer(modifier = Modifier.height(8.dp))
                Text("Classification Key: ${category.id}", style = MaterialTheme.typography.labelMedium, color = OmegaCyan)
                Text("Phase 3 Normalized Events in Category: ${categoryNormalized.size}", style = MaterialTheme.typography.bodySmall, color = OmegaSuccess)
                Text("Phase 4 Vault Records in Category: ${categoryVault.size}", style = MaterialTheme.typography.bodySmall, color = OmegaTextSecondary)
                Text("Registered Platforms Covering Category: ${platforms.size}", style = MaterialTheme.typography.bodySmall, color = OmegaTextSecondary)
            }
        }

        if (categoryNormalized.isEmpty()) {
            item {
                EmptyStatePanel(
                    icon = Icons.Outlined.SportsEsports,
                    title = "0 Normalized Events in ${category.shortName}",
                    description = "Acquire verified feeds or commit CSV/JSON imports scoped to ${category.displayName} to inspect normalized fixtures here."
                )
            }
        } else {
            items(categoryNormalized, key = { it.normalizedEventId }) { ev ->
                val verStatus = EventVerificationStatus.fromRaw(ev.verificationStatus)
                OmegaCard(modifier = Modifier.fillMaxWidth(), containerColor = OmegaSurfaceElevated) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        StatusBadge(text = verStatus.label, color = verificationStatusColor(verStatus))
                        Text(ev.platformId.uppercase(), style = MaterialTheme.typography.labelMedium, color = OmegaCyan)
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Text("${ev.homeTeamRaw} vs ${ev.awayTeamRaw}", style = MaterialTheme.typography.titleMedium)
                    Text(
                        text = "Normalized: ${ev.homeTeamNormalized} vs ${ev.awayTeamNormalized} · Score: ${ev.homeScore?.toString() ?: "-"}-${ev.awayScore?.toString() ?: "-"} (${ev.eventStatusNormalized})",
                        style = MaterialTheme.typography.bodySmall,
                        color = OmegaTextSecondary
                    )
                    Text(
                        text = "Competition: ${ev.competitionNormalized ?: "Unlisted"} · Kickoff: ${formatTimestamp(ev.scheduledKickoffMs)} · Obs: ${ev.observationCount}",
                        style = MaterialTheme.typography.labelSmall,
                        color = OmegaTextMuted
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun EventExplorerScreen(
    platforms: List<PlatformEntity>,
    observations: List<ObservationRecordEntity>,
    normalizedEvents: List<NormalizedEventEntity> = emptyList(),
    onActionFeedback: (String) -> Unit
) {
    var teamFilter by remember { mutableStateOf("") }
    var scoreFilter by remember { mutableStateOf("") }
    var selectedPlatform by remember { mutableStateOf("ALL") }
    var selectedCategory by remember { mutableStateOf("ALL") }
    var selectedVerification by remember { mutableStateOf("ALL") }
    var inspectedEvent by remember { mutableStateOf<NormalizedEventEntity?>(null) }

    val filtered = remember(normalizedEvents, teamFilter, scoreFilter, selectedPlatform, selectedCategory, selectedVerification) {
        normalizedEvents.filter { rec ->
            (selectedPlatform == "ALL" || rec.platformId == selectedPlatform) &&
                (selectedCategory == "ALL" || rec.categoryId == selectedCategory) &&
                (selectedVerification == "ALL" || rec.verificationStatus == selectedVerification) &&
                (teamFilter.isBlank() ||
                    rec.homeTeamRaw.contains(teamFilter, true) ||
                    rec.awayTeamRaw.contains(teamFilter, true) ||
                    rec.homeTeamNormalized.contains(teamFilter, true) ||
                    rec.awayTeamNormalized.contains(teamFilter, true)) &&
                (scoreFilter.isBlank() || "${rec.homeScore ?: "-"}-${rec.awayScore ?: "-"}" == scoreFilter.trim())
        }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("event_explorer_list"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            SectionHeader(
                title = "Event Explorer",
                subtitle = "Inspect normalized virtual football events across isolated platforms and categories (Phase 3)."
            )
        }

        item {
            PlannedPhaseBanner(
                phaseLabel = "PHASE 3 ACTIVE",
                title = "Event Identification & Normalization",
                description = "Queries below inspect normalized_events (${normalizedEvents.size} rows; Phase 4 vault observations: ${observations.size}). Missing fields remain null or UNKNOWN."
            )
        }

        item {
            OmegaCard(modifier = Modifier.fillMaxWidth()) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = teamFilter,
                        onValueChange = { teamFilter = it },
                        label = { Text("Team") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = scoreFilter,
                        onValueChange = { scoreFilter = it },
                        label = { Text("Score (e.g. 2-1)") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
                Spacer(modifier = Modifier.height(8.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(selected = selectedPlatform == "ALL", onClick = { selectedPlatform = "ALL" }, label = { Text("All Platforms") })
                    platforms.forEach { p ->
                        FilterChip(selected = selectedPlatform == p.platformId, onClick = { selectedPlatform = p.platformId }, label = { Text(p.name) })
                    }
                }
                Spacer(modifier = Modifier.height(6.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(selected = selectedCategory == "ALL", onClick = { selectedCategory = "ALL" }, label = { Text("All Categories") })
                    VirtualCategory.entries.forEach { cat ->
                        FilterChip(selected = selectedCategory == cat.id, onClick = { selectedCategory = cat.id }, label = { Text(cat.shortName) })
                    }
                }
                Spacer(modifier = Modifier.height(6.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(selected = selectedVerification == "ALL", onClick = { selectedVerification = "ALL" }, label = { Text("All Statuses") })
                    EventVerificationStatus.entries.forEach { vs ->
                        FilterChip(selected = selectedVerification == vs.name, onClick = { selectedVerification = vs.name }, label = { Text(vs.label) })
                    }
                }
                Spacer(modifier = Modifier.height(10.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = { onActionFeedback("Searched normalized_events: ${filtered.size} matching event(s).") },
                        colors = ButtonDefaults.buttonColors(containerColor = OmegaCyan, contentColor = OmegaNavyBackground),
                        modifier = Modifier.height(48.dp)
                    ) {
                        Icon(Icons.Outlined.Search, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("SEARCH")
                    }
                    OutlinedButton(
                        onClick = { onActionFeedback("Applied filter criteria (${filtered.size} matching records).") },
                        border = BorderStroke(1.dp, OmegaSurfaceOutline),
                        modifier = Modifier.height(48.dp)
                    ) {
                        Icon(Icons.Outlined.FilterList, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("FILTER")
                    }
                    OutlinedButton(
                        onClick = {
                            teamFilter = ""
                            scoreFilter = ""
                            selectedPlatform = "ALL"
                            selectedCategory = "ALL"
                            selectedVerification = "ALL"
                            onActionFeedback("Filters reset.")
                        },
                        border = BorderStroke(1.dp, OmegaSurfaceOutline),
                        modifier = Modifier.height(48.dp)
                    ) {
                        Text("RESET FILTERS")
                    }
                    OutlinedButton(
                        onClick = {
                            onActionFeedback("Phase 8 CSV/PDF export scheduled; currently ${filtered.size} normalized event(s) available for inspection.")
                        },
                        border = BorderStroke(1.dp, OmegaSurfaceOutline),
                        modifier = Modifier.height(48.dp)
                    ) {
                        Icon(Icons.Outlined.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("EXPORT")
                    }
                }
            }
        }

        if (filtered.isEmpty()) {
            item {
                EmptyStatePanel(
                    icon = Icons.Outlined.TravelExplore,
                    title = "0 Events Match Query",
                    description = "Total normalized events: ${normalizedEvents.size}. Verify an API/Web feed or commit a manual CSV/JSON import to inspect events."
                )
            }
        } else {
            items(filtered, key = { it.normalizedEventId }) { ev ->
                val verStatus = EventVerificationStatus.fromRaw(ev.verificationStatus)
                OmegaCard(
                    modifier = Modifier.fillMaxWidth(),
                    containerColor = OmegaSurfaceElevated
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            StatusBadge(text = verStatus.label, color = verificationStatusColor(verStatus))
                            StatusBadge(text = ev.categoryId, color = OmegaCobalt)
                        }
                        Text(ev.platformId.uppercase(), style = MaterialTheme.typography.labelMedium, color = OmegaCyan)
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    Text("${ev.homeTeamRaw} vs ${ev.awayTeamRaw}", style = MaterialTheme.typography.titleMedium)
                    Text(
                        text = "Normalized: ${ev.homeTeamNormalized} vs ${ev.awayTeamNormalized} · Score: ${ev.homeScore?.toString() ?: "-"}-${ev.awayScore?.toString() ?: "-"} (${ev.eventStatusNormalized})",
                        style = MaterialTheme.typography.bodySmall,
                        color = OmegaTextSecondary
                    )
                    Text(
                        text = "Method: ${ev.acquisitionMethod} · Source ID: ${ev.sourceEventId} · Observations: ${ev.observationCount}",
                        style = MaterialTheme.typography.labelSmall,
                        color = OmegaTextMuted
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedButton(
                        onClick = { inspectedEvent = ev },
                        border = BorderStroke(1.dp, OmegaCyan),
                        modifier = Modifier.height(48.dp)
                    ) {
                        Text("Inspect Raw vs Normalized")
                    }
                }
            }
        }
    }

    inspectedEvent?.let { ev ->
        AlertDialog(
            onDismissRequest = { inspectedEvent = null },
            title = { Text("${ev.homeTeamRaw} vs ${ev.awayTeamRaw}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Platform: ${ev.platformId} · Category: ${ev.categoryId}", style = MaterialTheme.typography.labelMedium, color = OmegaCyan)
                    Text("Raw Teams: ${ev.homeTeamRaw} vs ${ev.awayTeamRaw}", style = MaterialTheme.typography.bodySmall)
                    Text("Normalized Teams: ${ev.homeTeamNormalized} vs ${ev.awayTeamNormalized}", style = MaterialTheme.typography.bodySmall, color = OmegaSuccess)
                    Text("Competition: ${ev.competitionRaw ?: "Null"} -> ${ev.competitionNormalized ?: "Null"}", style = MaterialTheme.typography.bodySmall)
                    Text("Status: ${ev.eventStatusRaw ?: "Null"} -> ${ev.eventStatusNormalized}", style = MaterialTheme.typography.bodySmall)
                    Text("Checksum: ${ev.normalizedEventChecksum.take(16)}...", style = MaterialTheme.typography.labelSmall, color = OmegaTextMuted)
                    HorizontalDivider(color = OmegaSurfaceOutline)
                    Text("Source Payload:", style = MaterialTheme.typography.labelSmall, color = OmegaCyan)
                    Text(
                        text = ev.rawPayload.take(900),
                        style = MaterialTheme.typography.labelSmall,
                        fontFamily = FontFamily.Monospace,
                        color = OmegaTextSecondary
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = { inspectedEvent = null }) { Text("Close") }
            }
        )
    }
}

@Composable
fun HistoricalVaultScreen(observations: List<ObservationRecordEntity>) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            SectionHeader(
                title = "Historical Vault (Append-Only)",
                subtitle = "Permanent versioned archive starting from Day Zero. Earlier records are never silently overwritten."
            )
        }

        item {
            PlannedPhaseBanner(
                phaseLabel = "PHASE 4 MODULE",
                title = "Append-Only Historical Ledger Ready",
                description = "Schema enforces foreign keys to platforms and virtual_categories, version numbering, and supersedes_record_id lineage. Total stored observations: ${observations.size}."
            )
        }

        item {
            EmptyStatePanel(
                icon = Icons.Outlined.History,
                title = "Day Zero Vault Empty (0 Records)",
                description = "OMEGA will not import or invent historical records that were never observed or supplied."
            )
        }
    }
}

@Composable
fun ObservationCalendarScreen(
    activities: List<SystemActivityEntity>,
    observations: List<ObservationRecordEntity>
) {
    val todayCal = remember { Calendar.getInstance() }
    val year = todayCal.get(Calendar.YEAR)
    val month = todayCal.get(Calendar.MONTH)
    val daysInMonth = todayCal.getActualMaximum(Calendar.DAY_OF_MONTH)
    val monthTitle = remember(year, month) {
        SimpleDateFormat("MMMM yyyy", Locale.getDefault()).format(todayCal.time)
    }

    var selectedDay by remember { mutableStateOf(todayCal.get(Calendar.DAY_OF_MONTH)) }

    val activityByDay = remember(activities, year, month) {
        activities.groupBy { act ->
            val c = Calendar.getInstance().apply { timeInMillis = act.createdAtMs }
            if (c.get(Calendar.YEAR) == year && c.get(Calendar.MONTH) == month) c.get(Calendar.DAY_OF_MONTH) else -1
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            SectionHeader(
                title = "Observation Calendar",
                subtitle = "Historical retrieval by date. Selecting a date reads stored records only and never triggers collection."
            )
        }

        item {
            OmegaCard(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Outlined.CalendarMonth, contentDescription = null, tint = OmegaCyan)
                        Text(monthTitle, style = MaterialTheme.typography.titleMedium)
                    }
                    StatusBadge(text = "READ-ONLY RETRIEVAL", color = OmegaCyan)
                }
                Spacer(modifier = Modifier.height(12.dp))

                val rows = (1..daysInMonth).chunked(7)
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    rows.forEach { week ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            week.forEach { day ->
                                val dayActs = activityByDay[day].orEmpty()
                                val hasErr = dayActs.any { it.severity == "ERROR" }
                                val hasAct = dayActs.isNotEmpty()
                                val isSelected = day == selectedDay
                                Surface(
                                    color = when {
                                        isSelected -> OmegaCyan.copy(alpha = 0.22f)
                                        hasErr -> OmegaError.copy(alpha = 0.14f)
                                        hasAct -> OmegaSuccess.copy(alpha = 0.14f)
                                        else -> OmegaSurfaceElevated
                                    },
                                    shape = MaterialTheme.shapes.small,
                                    border = BorderStroke(
                                        1.dp,
                                        when {
                                            isSelected -> OmegaCyan
                                            hasErr -> OmegaError.copy(alpha = 0.5f)
                                            hasAct -> OmegaSuccess.copy(alpha = 0.5f)
                                            else -> OmegaSurfaceOutline
                                        }
                                    ),
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                        .clickable { selectedDay = day }
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Text(
                                            text = "$day",
                                            style = MaterialTheme.typography.labelMedium,
                                            textAlign = TextAlign.Center,
                                            color = if (isSelected) OmegaCyan else MaterialTheme.colorScheme.onSurface
                                        )
                                    }
                                }
                            }
                            repeat(7 - week.size) {
                                Spacer(modifier = Modifier.weight(1f))
                            }
                        }
                    }
                }
            }
        }

        item {
            val selectedActs = activityByDay[selectedDay].orEmpty()
            OmegaCard(modifier = Modifier.fillMaxWidth(), containerColor = OmegaSurfaceElevated) {
                Text(
                    text = "Stored Records for $monthTitle $selectedDay",
                    style = MaterialTheme.typography.titleMedium
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "Normalized Vault Events: ${observations.size} · Acquisition & System Activities: ${selectedActs.size}",
                    style = MaterialTheme.typography.bodySmall,
                    color = OmegaTextSecondary
                )
                selectedActs.forEach { act ->
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "• [${formatTimestamp(act.createdAtMs)}] ${act.activityType}: ${act.summary}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }
        }
    }
}

@Composable
fun PlannedIntelligenceScreen(
    title: String,
    phaseLabel: String,
    subtitle: String,
    capabilities: List<String>
) {
    val icon = when {
        title.contains("Pattern") -> Icons.Outlined.Psychology
        title.contains("Analytics") -> Icons.Outlined.Analytics
        else -> Icons.Outlined.Assessment
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            SectionHeader(title = title, subtitle = subtitle)
        }
        item {
            PlannedPhaseBanner(
                phaseLabel = phaseLabel,
                title = "$title Scheduled After Phase 3 Normalization",
                description = "Phase 3 Event Identification, Normalization & Verification are active. This analytical module awaits Phase 4 Historical Vault population."
            )
        }
        item {
            OmegaCard(modifier = Modifier.fillMaxWidth()) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(icon, contentDescription = null, tint = OmegaCobalt)
                    Text("Planned Analytical Scope", style = MaterialTheme.typography.titleMedium)
                }
                Spacer(modifier = Modifier.height(10.dp))
                capabilities.forEach { cap ->
                    Text(
                        text = "• $cap",
                        style = MaterialTheme.typography.bodySmall,
                        color = OmegaTextSecondary,
                        modifier = Modifier.padding(vertical = 3.dp)
                    )
                }
                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    text = "Governance Rule: Every future finding must display sample size, observation period, data source, and statistical limitations — never predictive certainty.",
                    style = MaterialTheme.typography.bodySmall,
                    color = OmegaWarning
                )
            }
        }
    }
}
