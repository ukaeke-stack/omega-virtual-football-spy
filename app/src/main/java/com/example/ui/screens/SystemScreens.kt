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
import androidx.compose.material.icons.outlined.AdminPanelSettings
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Clear
import androidx.compose.material.icons.outlined.DoneAll
import androidx.compose.material.icons.outlined.HelpOutline
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.NotificationsNone
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Security
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Storage
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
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
import androidx.compose.ui.unit.dp
import com.example.data.local.AcquisitionTaskHistoryEntity
import com.example.data.local.AppSettingEntity
import com.example.data.local.AuditTrailEntity
import com.example.data.local.ObservationSessionEntity
import com.example.data.local.PlatformEntity
import com.example.data.local.SchemaMigrationEntity
import com.example.data.local.SourceDiagnosticEntity
import com.example.data.local.SystemActivityEntity
import com.example.data.local.SystemNotificationEntity
import com.example.data.model.ObservationSessionStatus
import com.example.data.model.PlatformConnectionStatus
import com.example.data.model.UserRole
import com.example.data.remote.FirestoreAuditLog
import com.example.data.remote.FirestoreUserProfile
import com.example.ui.components.EmptyStatePanel
import com.example.ui.components.OmegaCard
import com.example.ui.components.SectionHeader
import com.example.ui.components.StatusBadge
import com.example.ui.components.formatTimestamp
import com.example.ui.state.BackendHealthSnapshot
import com.example.ui.state.DashboardMetrics
import com.example.ui.state.UiState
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

@Composable
fun NotificationsScreen(
    notifications: List<SystemNotificationEntity>,
    onMarkRead: (String) -> Unit,
    onMarkAllRead: () -> Unit,
    onClearNotification: (SystemNotificationEntity) -> Unit
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            SectionHeader(
                title = "Notifications Centre",
                subtitle = "Connection alerts, collection failures, and system updates. Clearing preserves immutable audit records.",
                trailing = {
                    if (notifications.any { !it.isRead }) {
                        Button(
                            onClick = onMarkAllRead,
                            colors = ButtonDefaults.buttonColors(containerColor = OmegaCyan, contentColor = OmegaNavyBackground),
                            modifier = Modifier.height(48.dp)
                        ) {
                            Icon(Icons.Outlined.DoneAll, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("MARK ALL AS READ")
                        }
                    }
                }
            )
        }

        if (notifications.isEmpty()) {
            item {
                EmptyStatePanel(
                    icon = Icons.Outlined.NotificationsNone,
                    title = "No Active Notifications",
                    description = "All cleared notifications retain their underlying records in the Audit Trail."
                )
            }
        } else {
            items(notifications, key = { it.notificationId }) { item ->
                val color = when (item.severity) {
                    "ERROR" -> OmegaError
                    "WARNING" -> OmegaWarning
                    "SUCCESS" -> OmegaSuccess
                    else -> OmegaCyan
                }
                OmegaCard(
                    modifier = Modifier.fillMaxWidth(),
                    containerColor = if (item.isRead) OmegaSurface else OmegaSurfaceElevated,
                    borderColor = if (item.isRead) OmegaSurfaceOutline else color.copy(alpha = 0.55f)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        StatusBadge(text = "${item.category} · ${if (item.isRead) "READ" else "UNREAD"}", color = color)
                        Text(formatTimestamp(item.createdAtMs), style = MaterialTheme.typography.labelSmall, color = OmegaTextMuted)
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(item.title, style = MaterialTheme.typography.titleMedium)
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(item.message, style = MaterialTheme.typography.bodySmall, color = OmegaTextSecondary)
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (!item.isRead) {
                            OutlinedButton(
                                onClick = { onMarkRead(item.notificationId) },
                                border = BorderStroke(1.dp, OmegaCyan),
                                modifier = Modifier.height(48.dp)
                            ) {
                                Icon(Icons.Outlined.CheckCircle, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("MARK AS READ")
                            }
                        }
                        OutlinedButton(
                            onClick = { onClearNotification(item) },
                            border = BorderStroke(1.dp, OmegaSurfaceOutline),
                            modifier = Modifier.height(48.dp)
                        ) {
                            Icon(Icons.Outlined.Clear, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("CLEAR NOTIFICATION")
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun SystemHealthScreen(
    backendHealth: BackendHealthSnapshot,
    migrations: List<SchemaMigrationEntity>,
    platforms: List<PlatformEntity>,
    recentErrors: List<SystemActivityEntity>,
    onRefresh: () -> Unit,
    sessions: List<ObservationSessionEntity> = emptyList(),
    tasks: List<AcquisitionTaskHistoryEntity> = emptyList(),
    diagnostics: List<SourceDiagnosticEntity> = emptyList()
) {
    val verifiedCount = platforms.count { PlatformConnectionStatus.fromRaw(it.connectionStatus).isDataReady() }
    val reachableCount = platforms.count { PlatformConnectionStatus.fromRaw(it.connectionStatus) == PlatformConnectionStatus.HTTP_REACHABLE }
    val activeSessionsCount = sessions.count { it.sessionStatus == ObservationSessionStatus.ACTIVE.name }
    val pausedSessionsCount = sessions.count { it.sessionStatus == ObservationSessionStatus.PAUSED.name }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            SectionHeader(
                title = "System Health & Diagnostics",
                subtitle = "Live operational metrics from Room SQLite v${com.example.data.local.OmegaDatabase.CURRENT_SCHEMA_VERSION}, WorkManager, Credential Vault, and Cloud Firestore.",
                trailing = {
                    Button(
                        onClick = onRefresh,
                        colors = ButtonDefaults.buttonColors(containerColor = OmegaCyan, contentColor = OmegaNavyBackground),
                        modifier = Modifier.height(48.dp)
                    ) {
                        Icon(Icons.Outlined.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Run Check")
                    }
                }
            )
        }

        item {
            OmegaCard(modifier = Modifier.fillMaxWidth()) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Outlined.Storage, contentDescription = null, tint = OmegaCyan)
                    Text("Core Infrastructure Status", style = MaterialTheme.typography.titleMedium)
                }
                Spacer(modifier = Modifier.height(10.dp))
                HealthRow("Local Relational DB", "Room SQLite v${com.example.data.local.OmegaDatabase.CURRENT_SCHEMA_VERSION} (${backendHealth.storageDiagnostics.databasePath})", OmegaSuccess)
                HealthRow(
                    "Cloud Backend (Firestore)",
                    if (backendHealth.firestoreConnected) "Connected (${backendHealth.firestoreLatencyMs}ms)" else backendHealth.statusDetail,
                    if (backendHealth.firestoreConnected) OmegaSuccess else OmegaError
                )
                HealthRow(
                    "Connector Health",
                    "$verifiedCount/${platforms.size} data-verified ($reachableCount HTTP reachable)",
                    if (verifiedCount > 0) OmegaSuccess else OmegaWarning
                )
                HealthRow(
                    "Credential Vault",
                    if (backendHealth.hardwareKeystoreBacked) "AndroidKeyStore AES-256-GCM Active" else "Local AES-256-GCM Active",
                    OmegaCyan
                )
                HealthRow(
                    "Acquisition Sessions",
                    "$activeSessionsCount active · $pausedSessionsCount paused",
                    if (activeSessionsCount > 0) OmegaSuccess else OmegaCyan
                )
                HealthRow(
                    "Background WorkManager Tasks",
                    "${tasks.size} recorded (${tasks.count { it.taskStatus == "FAILED" }} failed)",
                    OmegaCyan
                )
                HealthRow("DB Storage Used", "${backendHealth.storageDiagnostics.databaseFileBytes / 1024} KB (${backendHealth.storageDiagnostics.databaseFileBytes} bytes)", OmegaCyan)
                HealthRow("App Storage Used", "${backendHealth.storageDiagnostics.appFilesBytes / 1024} KB", OmegaCyan)
                HealthRow("Last Cloud Check", formatTimestamp(backendHealth.lastCheckedMs), OmegaTextSecondary)
            }
        }

        if (tasks.isNotEmpty() || diagnostics.isNotEmpty()) {
            item {
                OmegaCard(modifier = Modifier.fillMaxWidth()) {
                    Text("Recent Acquisition Tasks & Source Diagnostics", style = MaterialTheme.typography.titleMedium)
                    Spacer(modifier = Modifier.height(8.dp))
                    tasks.take(6).forEach { task ->
                        Text(
                            text = "[${task.taskStatus}] ${task.platformId} (${task.triggerType}, attempt ${task.attemptCount}): ${task.executionSummary}",
                            style = MaterialTheme.typography.bodySmall,
                            color = if (task.taskStatus == "FAILED") OmegaError else OmegaTextSecondary,
                            modifier = Modifier.padding(vertical = 2.dp)
                        )
                    }
                    diagnostics.take(6).forEach { diag ->
                        Text(
                            text = "[${diag.diagnosticType}] ${diag.platformId} (HTTP ${diag.httpCode ?: "-"}, ${diag.latencyMs ?: 0}ms): ${diag.message}",
                            style = MaterialTheme.typography.labelSmall,
                            color = OmegaTextMuted,
                            modifier = Modifier.padding(vertical = 2.dp)
                        )
                    }
                }
            }
        }

        item {
            OmegaCard(modifier = Modifier.fillMaxWidth(), containerColor = OmegaSurfaceElevated) {
                Text("Executed Database Migrations (${migrations.size})", style = MaterialTheme.typography.titleMedium)
                Spacer(modifier = Modifier.height(8.dp))
                migrations.forEach { m ->
                    Text(
                        text = "v${m.migrationVersion} · ${m.description}",
                        style = MaterialTheme.typography.bodySmall,
                        color = OmegaSuccess
                    )
                    Text(
                        text = "Checksum: ${m.checksum} · Applied: ${formatTimestamp(m.appliedAtMs)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = OmegaTextMuted
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                }
            }
        }

        item {
            OmegaCard(modifier = Modifier.fillMaxWidth()) {
                Text("Recent Failure Logs (${recentErrors.size})", style = MaterialTheme.typography.titleMedium)
                Spacer(modifier = Modifier.height(8.dp))
                if (recentErrors.isEmpty()) {
                    Text("No critical runtime or database errors recorded.", style = MaterialTheme.typography.bodySmall, color = OmegaSuccess)
                } else {
                    recentErrors.forEach { err ->
                        Text(
                            text = "[${formatTimestamp(err.createdAtMs)}] ${err.summary}",
                            style = MaterialTheme.typography.bodySmall,
                            color = OmegaError,
                            modifier = Modifier.padding(vertical = 3.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun HealthRow(label: String, value: String, color: androidx.compose.ui.graphics.Color) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label, style = MaterialTheme.typography.bodySmall, color = OmegaTextSecondary)
        Text(value, style = MaterialTheme.typography.labelMedium, color = color)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    settings: List<AppSettingEntity>,
    userProfile: FirestoreUserProfile?,
    userRole: UserRole,
    backendHealth: BackendHealthSnapshot,
    onSaveSetting: (key: String, value: String, section: String) -> Unit,
    onSignOut: () -> Unit
) {
    var selectedSection by remember { mutableStateOf("GENERAL") }
    val sections = listOf("GENERAL", "OBSERVATION", "DATA", "SECURITY", "SYSTEM")
    val settingsMap = remember(settings) { settings.associate { it.settingKey to it.settingValue } }
    var showSignOutConfirm by remember { mutableStateOf(false) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            SectionHeader(
                title = "System & Operator Settings",
                subtitle = "Persisted to local SQLite v3 and Cloud Firestore. API keys and tokens belong in Credential Vault, not settings."
            )
        }

        item {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                sections.forEach { sec ->
                    FilterChip(
                        selected = selectedSection == sec,
                        onClick = { selectedSection = sec },
                        label = { Text(sec) }
                    )
                }
            }
        }

        item {
            when (selectedSection) {
                "GENERAL" -> {
                    SettingSectionCard(
                        title = "General Settings",
                        items = listOf(
                            Triple("general.timezone", "Time Zone", settingsMap["general.timezone"] ?: "UTC"),
                            Triple("general.date_format", "Date Format", settingsMap["general.date_format"] ?: "yyyy-MM-dd HH:mm:ss"),
                            Triple("general.language", "Language", settingsMap["general.language"] ?: "English (EN)"),
                            Triple("general.default_dashboard", "Default Dashboard", settingsMap["general.default_dashboard"] ?: "Overview")
                        ),
                        section = "GENERAL",
                        onSaveSetting = onSaveSetting
                    )
                }

                "OBSERVATION" -> {
                    SettingSectionCard(
                        title = "Observation Preferences",
                        items = listOf(
                            Triple("observation.default_platform", "Default Platform", settingsMap["observation.default_platform"] ?: "sportybet"),
                            Triple("observation.default_category", "Default Category", settingsMap["observation.default_category"] ?: "scheduled_virtual"),
                            Triple("observation.interval_seconds", "Collection Interval (sec)", settingsMap["observation.interval_seconds"] ?: "1800"),
                            Triple("observation.retention_days", "Retention Policy (days)", settingsMap["observation.retention_days"] ?: "365")
                        ),
                        section = "OBSERVATION",
                        onSaveSetting = onSaveSetting
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    OmegaCard(modifier = Modifier.fillMaxWidth()) {
                        val notifyOnError = (settingsMap["observation.notify_on_error"] ?: "true").toBoolean()
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Notify on Collection Errors", style = MaterialTheme.typography.bodyMedium)
                            Switch(
                                checked = notifyOnError,
                                onCheckedChange = {
                                    onSaveSetting("observation.notify_on_error", it.toString(), "OBSERVATION")
                                }
                            )
                        }
                    }
                }

                "DATA" -> {
                    SettingSectionCard(
                        title = "Data & Backup Settings",
                        items = listOf(
                            Triple("data.export_format", "Default Export Format", settingsMap["data.export_format"] ?: "CSV"),
                            Triple("data.backup_mode", "Backup Mode", settingsMap["data.backup_mode"] ?: "CLOUD_FIRESTORE_SYNC"),
                            Triple("data.strict_validation", "Strict Schema Validation", settingsMap["data.strict_validation"] ?: "true")
                        ),
                        section = "DATA",
                        onSaveSetting = onSaveSetting
                    )
                }

                "SECURITY" -> {
                    OmegaCard(modifier = Modifier.fillMaxWidth()) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(Icons.Outlined.Security, contentDescription = null, tint = OmegaCyan)
                            Text("Security & Session Profile", style = MaterialTheme.typography.titleMedium)
                        }
                        Spacer(modifier = Modifier.height(10.dp))
                        Text("Operator: ${userProfile?.displayName ?: "Authenticated User"}", style = MaterialTheme.typography.bodyMedium)
                        Text("Email: ${userProfile?.email ?: "Verified Google Account"}", style = MaterialTheme.typography.bodySmall, color = OmegaTextSecondary)
                        Text("Backend Role: ${userRole.label}", style = MaterialTheme.typography.labelMedium, color = OmegaCyan)
                        Text("Authentication: Google Identity (Jetpack Credential Manager)", style = MaterialTheme.typography.bodySmall, color = OmegaTextMuted)
                        Text(
                            text = "Credential Vault: ${if (backendHealth.hardwareKeystoreBacked) "AndroidKeyStore AES-256-GCM" else "Local AES-256-GCM"}",
                            style = MaterialTheme.typography.bodySmall,
                            color = OmegaSuccess
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        OutlinedButton(
                            onClick = { showSignOutConfirm = true },
                            border = BorderStroke(1.dp, OmegaError.copy(alpha = 0.6f)),
                            modifier = Modifier.height(48.dp)
                        ) {
                            Text("Sign Out Session", color = OmegaError)
                        }
                    }
                }

                "SYSTEM" -> {
                    OmegaCard(modifier = Modifier.fillMaxWidth()) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(Icons.Outlined.Settings, contentDescription = null, tint = OmegaCyan)
                            Text("System Diagnostics Summary", style = MaterialTheme.typography.titleMedium)
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        Text("Application Version: ${com.example.BuildConfig.VERSION_NAME} (Code ${com.example.BuildConfig.VERSION_CODE}) — Phases 1–12 Final Release", style = MaterialTheme.typography.bodySmall, color = OmegaTextSecondary)
                        Text("Local Database: Room SQLite v${com.example.data.local.OmegaDatabase.CURRENT_SCHEMA_VERSION} (${backendHealth.storageDiagnostics.databaseFileBytes / 1024} KB)", style = MaterialTheme.typography.bodySmall, color = OmegaTextSecondary)
                        Text("Backend Status: ${backendHealth.statusDetail}", style = MaterialTheme.typography.bodySmall, color = OmegaCyan)
                    }
                }
            }
        }
    }

    if (showSignOutConfirm) {
        AlertDialog(
            onDismissRequest = { showSignOutConfirm = false },
            title = { Text("Sign Out of OMEGA?") },
            text = { Text("Your local SQLite archive remains preserved and cloud listeners will be cleanly detached.") },
            confirmButton = {
                TextButton(onClick = {
                    showSignOutConfirm = false
                    onSignOut()
                }) {
                    Text("Sign Out", color = OmegaError)
                }
            },
            dismissButton = {
                TextButton(onClick = { showSignOutConfirm = false }) {
                    Text("Cancel")
                }
            }
        )
    }
}

@Composable
private fun SettingSectionCard(
    title: String,
    items: List<Triple<String, String, String>>,
    section: String,
    onSaveSetting: (key: String, value: String, section: String) -> Unit
) {
    OmegaCard(modifier = Modifier.fillMaxWidth()) {
        Text(title, style = MaterialTheme.typography.titleMedium)
        Spacer(modifier = Modifier.height(10.dp))
        items.forEach { (key, label, currentVal) ->
            var draft by remember(key, currentVal) { mutableStateOf(currentVal) }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = draft,
                    onValueChange = { draft = it },
                    label = { Text(label) },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                Button(
                    onClick = { onSaveSetting(key, draft, section) },
                    enabled = draft != currentVal && draft.isNotBlank(),
                    colors = ButtonDefaults.buttonColors(containerColor = OmegaCyan, contentColor = OmegaNavyBackground),
                    modifier = Modifier.height(48.dp)
                ) {
                    Text("Save")
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AdministrationScreen(
    currentUserRole: UserRole,
    adminUsersState: UiState<List<FirestoreUserProfile>>,
    localAuditTrail: List<AuditTrailEntity>,
    cloudAuditState: UiState<List<FirestoreAuditLog>>,
    metrics: DashboardMetrics,
    onUpdateUserRole: (FirestoreUserProfile, UserRole) -> Unit
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            SectionHeader(
                title = "Administration Console",
                subtitle = "Role-Based Access Control enforced on Cloud Firestore backend rules, not just UI."
            )
        }

        item {
            OmegaCard(
                modifier = Modifier.fillMaxWidth(),
                borderColor = if (currentUserRole.canManageRoles()) OmegaSuccess.copy(alpha = 0.5f) else OmegaWarning.copy(alpha = 0.5f)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(
                            imageVector = if (currentUserRole.canManageRoles()) Icons.Outlined.AdminPanelSettings else Icons.Outlined.Lock,
                            contentDescription = null,
                            tint = if (currentUserRole.canManageRoles()) OmegaSuccess else OmegaWarning
                        )
                        Text("Your Verified Role", style = MaterialTheme.typography.titleMedium)
                    }
                    StatusBadge(
                        text = currentUserRole.label,
                        color = if (currentUserRole.canManageRoles()) OmegaSuccess else OmegaWarning
                    )
                }
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = "Database Stats: ${metrics.totalPlatforms} platforms · ${metrics.dataVerifiedPlatforms} data-verified · ${metrics.activeSessions} active session(s) · ${metrics.importJobsTotal} import job(s).",
                    style = MaterialTheme.typography.bodySmall,
                    color = OmegaTextSecondary
                )
            }
        }

        item {
            OmegaCard(modifier = Modifier.fillMaxWidth()) {
                Text("User & Role Management (Backend Enforced)", style = MaterialTheme.typography.titleMedium)
                Spacer(modifier = Modifier.height(8.dp))
                when (adminUsersState) {
                    is UiState.Loading -> Text("Verifying backend permissions...", style = MaterialTheme.typography.bodySmall, color = OmegaTextSecondary)
                    is UiState.Error -> {
                        Text(
                            text = adminUsersState.message,
                            style = MaterialTheme.typography.bodySmall,
                            color = OmegaWarning
                        )
                    }
                    is UiState.Success -> {
                        val users = adminUsersState.data
                        if (users.isEmpty()) {
                            Text("No users registered in directory yet.", style = MaterialTheme.typography.bodySmall, color = OmegaTextMuted)
                        } else {
                            users.forEachIndexed { idx, profile ->
                                val role = UserRole.fromWire(profile.role)
                                Column(modifier = Modifier.padding(vertical = 8.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(profile.displayName, style = MaterialTheme.typography.titleSmall)
                                            Text(profile.email, style = MaterialTheme.typography.bodySmall, color = OmegaTextSecondary)
                                        }
                                        StatusBadge(text = role.label, color = OmegaCyan)
                                    }
                                    Spacer(modifier = Modifier.height(6.dp))
                                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        val isTargetProtectedBootstrap = UserRole.fromWire(profile.role) == UserRole.SUPER_ADMINISTRATOR &&
                                            profile.email.equals("ukaeke@gmail.com", ignoreCase = true)
                                        UserRole.entries.forEach { candidate ->
                                            val canAssign = currentUserRole.canManageRoles() &&
                                                (!isTargetProtectedBootstrap || candidate == UserRole.SUPER_ADMINISTRATOR) &&
                                                (currentUserRole == UserRole.SUPER_ADMINISTRATOR || candidate != UserRole.SUPER_ADMINISTRATOR)
                                            FilterChip(
                                                selected = role == candidate,
                                                enabled = role == candidate || canAssign,
                                                onClick = {
                                                    if (role != candidate && canAssign) {
                                                        onUpdateUserRole(profile, candidate)
                                                    }
                                                },
                                                label = { Text(candidate.label) }
                                            )
                                        }
                                    }
                                }
                                if (idx < users.lastIndex) HorizontalDivider(color = OmegaSurfaceOutline)
                            }
                        }
                    }
                }
            }
        }

        item {
            OmegaCard(modifier = Modifier.fillMaxWidth(), containerColor = OmegaSurfaceElevated) {
                Text("Immutable Audit Logs (${localAuditTrail.size} local)", style = MaterialTheme.typography.titleMedium)
                Spacer(modifier = Modifier.height(6.dp))
                val cloudCount = (cloudAuditState as? UiState.Success)?.data?.size ?: 0
                Text("Cloud Audit Trail Synced: $cloudCount entries", style = MaterialTheme.typography.labelSmall, color = OmegaCyan)
                Spacer(modifier = Modifier.height(8.dp))
                localAuditTrail.take(15).forEach { entry ->
                    Text(
                        text = "[${formatTimestamp(entry.createdAtMs)}] ${entry.action} (${entry.outcome}) · ${entry.details}",
                        style = MaterialTheme.typography.bodySmall,
                        color = OmegaTextSecondary,
                        modifier = Modifier.padding(vertical = 3.dp)
                    )
                }
            }
        }
    }
}

@Composable
fun HelpDocsScreen() {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            SectionHeader(
                title = "Help & System Documentation",
                subtitle = "OMEGA VIRTUAL FOOTBALL SPY — Architecture, Ethics Charter, and Phases 1–12 Delivery Status."
            )
        }
        item {
            OmegaCard(modifier = Modifier.fillMaxWidth()) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Outlined.HelpOutline, contentDescription = null, tint = OmegaCyan)
                    Text("Non-Bookmaker Intelligence Charter", style = MaterialTheme.typography.titleMedium)
                }
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = "OMEGA observes accessible virtual football environments, records verified observations from Day Zero, strictly isolates Scheduled Virtual, Instant Virtual, and eFootball datasets, and produces evidence-backed analysis. It never places bets, recommends stakes, bypasses anti-bot/auth controls, or fabricates data.",
                    style = MaterialTheme.typography.bodySmall,
                    color = OmegaTextSecondary
                )
            }
        }
        item {
            val roadmap = listOf(
                "Phase 1 (IMPLEMENTED): Foundation, Room SQLite, Firestore backend, Google Auth, UI shell, Command Centre, Settings, System Health." to true,
                "Phase 2 (IMPLEMENTED): Modular source registry, AES-GCM Credential Vault, HTTP_REACHABLE vs DATA_VERIFIED separation, WorkManager scheduler, Manual CSV/JSON import." to true,
                "Phase 3 (IMPLEMENTED): Event identification, canonical normalization, duplicate detection, cross-platform identity review & verification audit trail." to true,
                "Phase 4 (IMPLEMENTED): Append-only Historical Vault, chronological observations, controlled corrections, integrity diagnostics & CSV/JSON exports." to true,
                "Phase 5 (IMPLEMENTED): Pattern Intelligence Engine (score distributions, team profiles, H2H, sequences, temporal patterns, anomalies)." to true,
                "Phase 6 (IMPLEMENTED): Advanced Statistical Intelligence (distributions, Bayesian updates, change-point/drift, transitions, Monte Carlo)." to true,
                "Phase 7 (IMPLEMENTED): Command Centre NLP intent routing, job execution lifecycle, WorkManager schedules & operational notifications." to true,
                "Phase 8 (IMPLEMENTED): Cross-Platform Intelligence matching, discrepancy checks, coverage & reliability scoring." to true,
                "Phase 9 (IMPLEMENTED): Analytics, Reporting, versioned report templates, evidence references & sanitized exports." to true,
                "Phase 10 (IMPLEMENTED — NO_REAL_ELIGIBLE_DATA): Dataset eligibility gates, leakage checks, model registry, backtesting, promotion & rollback (Stage B/C prepared backend-only)." to true,
                "Phase 11 (IMPLEMENTED): RBAC & audit-rule hardening, SSRF/HTTPS validation, WAL & transactions, paginated vault exports, health diagnostics & recovery runbook." to true,
                "Phase 12 (FINAL RELEASE): Integration audit, release/signing readiness, emulator/automated verification, device checklist & delivery documentation." to true
            )
            OmegaCard(modifier = Modifier.fillMaxWidth(), containerColor = OmegaSurfaceElevated) {
                Text("Phases 1–12 Architecture & Delivery Summary", style = MaterialTheme.typography.titleMedium)
                Spacer(modifier = Modifier.height(8.dp))
                roadmap.forEach { (line, active) ->
                    Text(
                        text = line,
                        style = MaterialTheme.typography.bodySmall,
                        color = if (active) OmegaSuccess else OmegaTextSecondary,
                        modifier = Modifier.padding(vertical = 3.dp)
                    )
                }
            }
        }
    }
}
