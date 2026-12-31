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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.CloudUpload
import androidx.compose.material.icons.outlined.Dns
import androidx.compose.material.icons.outlined.NetworkCheck
import androidx.compose.material.icons.outlined.Verified
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.local.ConnectionTestHistoryEntity
import com.example.data.local.ImportJobEntity
import com.example.data.local.PlatformEntity
import com.example.data.local.SourceConfigEntity
import com.example.data.local.SourceDiagnosticEntity
import com.example.data.model.IntegrationMethod
import com.example.data.model.PlatformCategory
import com.example.data.model.PlatformConnectionStatus
import com.example.data.model.UserRole
import com.example.data.remote.ImportPreviewResult
import com.example.ui.components.OmegaCard
import com.example.ui.components.SectionHeader
import com.example.ui.components.StatusBadge
import com.example.ui.components.connectionStatusColor
import com.example.ui.components.formatTimestamp
import com.example.ui.theme.OmegaCyan
import com.example.ui.theme.OmegaNavyBackground
import com.example.ui.theme.OmegaSuccess
import com.example.ui.theme.OmegaSurfaceOutline
import com.example.ui.theme.OmegaTextMuted
import com.example.ui.theme.OmegaTextSecondary
import com.example.ui.theme.OmegaWarning

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PlatformConnectionsScreen(
    platforms: List<PlatformEntity>,
    selectedPlatformId: String?,
    testingPlatformId: String?,
    currentUserRole: UserRole,
    onSelectPlatform: (String) -> Unit,
    onBackToList: () -> Unit,
    onTestConnection: (String) -> Unit,
    onSaveConfig: (platformId: String, endpointUrl: String, monitoringEnabled: Boolean, integrationType: String) -> Unit,
    onRegisterPlatform: (name: String, integrationType: String, endpointUrl: String) -> Unit,
    sourceConfigs: List<SourceConfigEntity> = emptyList(),
    testHistory: List<ConnectionTestHistoryEntity> = emptyList(),
    diagnostics: List<SourceDiagnosticEntity> = emptyList(),
    importJobs: List<ImportJobEntity> = emptyList(),
    activeImportPreview: ImportPreviewResult? = null,
    hasStoredCredential: (String) -> Boolean = { false },
    onTestDataIntegration: (String) -> Unit = {},
    onToggleEnabled: (String, Boolean) -> Unit = { _, _ -> },
    onSaveFullSourceConfig: (
        platformId: String,
        platformCategory: String,
        integrationMethod: String,
        websiteUrl: String,
        apiEndpointUrl: String,
        authScheme: String,
        authHeaderName: String,
        newSecret: String?,
        clearStoredSecret: Boolean,
        rateLimitRpm: Int,
        connectTimeoutSec: Int,
        retryLimit: Int,
        checkIntervalMinutes: Int,
        experimentalEndpoint: Boolean,
        allowWebObservation: Boolean,
        monitoringEnabled: Boolean
    ) -> Unit = { id, _, method, _, apiUrl, _, _, _, _, _, _, _, _, _, _, enabled ->
        onSaveConfig(id, apiUrl, enabled, method)
    },
    onRegisterExtendedPlatform: (
        name: String,
        platformCategory: String,
        integrationMethod: String,
        endpointUrl: String,
        experimentalEndpoint: Boolean
    ) -> Unit = { name, _, method, url, _ -> onRegisterPlatform(name, method, url) },
    onEnqueueImmediateCheck: (String) -> Unit = {},
    onCancelBackgroundWork: (String) -> Unit = {},
    onPreviewImport: (platformId: String, categoryId: String, format: String, label: String, raw: String) -> Unit = { _, _, _, _, _ -> },
    onCommitImport: (platformId: String, categoryId: String, format: String, label: String, raw: String) -> Unit = { _, _, _, _, _ -> },
    onClearImportPreview: () -> Unit = {}
) {
    val selectedPlatform = platforms.firstOrNull { it.platformId == selectedPlatformId }
    if (selectedPlatform != null) {
        val cfg = sourceConfigs.firstOrNull { it.platformId == selectedPlatform.platformId }
        val alias = cfg?.credentialAlias?.ifBlank { "cred_${selectedPlatform.platformId}" } ?: "cred_${selectedPlatform.platformId}"
        PlatformDetailScreen(
            platform = selectedPlatform,
            config = cfg,
            testHistory = testHistory.filter { it.platformId == selectedPlatform.platformId },
            diagnostics = diagnostics.filter { it.platformId == selectedPlatform.platformId },
            importJobs = importJobs.filter { it.platformId == selectedPlatform.platformId },
            isTesting = testingPlatformId == selectedPlatform.platformId,
            hasStoredSecret = hasStoredCredential(alias) || (cfg?.hasCredentials == true),
            canEditConfig = currentUserRole.canOperateObservations() || currentUserRole.canManagePlatforms(),
            onBack = onBackToList,
            onTestReachability = { onTestConnection(selectedPlatform.platformId) },
            onTestDataIntegration = { onTestDataIntegration(selectedPlatform.platformId) },
            onToggleEnabled = { onToggleEnabled(selectedPlatform.platformId, it) },
            onSaveFullConfig = { cat, method, webUrl, apiUrl, scheme, header, secret, clearSec, rpm, timeout, retry, interval, exp, allowWeb, mon ->
                onSaveFullSourceConfig(
                    selectedPlatform.platformId, cat, method, webUrl, apiUrl,
                    scheme, header, secret, clearSec, rpm, timeout, retry, interval, exp, allowWeb, mon
                )
            },
            onRunBackgroundCheck = { onEnqueueImmediateCheck(selectedPlatform.platformId) },
            onCancelBackgroundWork = { onCancelBackgroundWork(selectedPlatform.platformId) }
        )
        return
    }

    var showRegisterDialog by remember { mutableStateOf(false) }
    var importTargetPlatform by remember { mutableStateOf<PlatformEntity?>(null) }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("platform_connections_lazy_column"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            SectionHeader(
                title = "Platform Connections Registry",
                subtitle = "Modular source connectors. Reachability probes (HTTP_REACHABLE) never imply DATA_VERIFIED.",
                trailing = {
                    if (currentUserRole.canManagePlatforms()) {
                        Button(
                            onClick = { showRegisterDialog = true },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = OmegaCyan,
                                contentColor = OmegaNavyBackground
                            ),
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("add_platform_button")
                        ) {
                            Icon(Icons.Outlined.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Add Source")
                        }
                    }
                }
            )
        }

        items(platforms, key = { it.platformId }) { platform ->
            val status = PlatformConnectionStatus.fromRaw(platform.connectionStatus)
            val statusColor = connectionStatusColor(status)
            val cfg = sourceConfigs.firstOrNull { it.platformId == platform.platformId }
            val method = IntegrationMethod.fromRaw(cfg?.integrationMethod ?: platform.integrationType)
            val category = PlatformCategory.fromRaw(cfg?.platformCategory ?: platform.platformCategory)
            val latestCheck = testHistory.firstOrNull { it.platformId == platform.platformId }
            val canVerifyData = platform.isEnabled && (
                ((method == IntegrationMethod.AUTHORIZED_API || method == IntegrationMethod.CUSTOM_PERMITTED_SOURCE) &&
                    (cfg?.apiEndpointUrl?.isNotBlank() == true || platform.endpointUrl.isNotBlank())) ||
                    (method == IntegrationMethod.PERMITTED_WEB_OBSERVATION && cfg?.allowWebObservation == true &&
                        (cfg.websiteUrl.isNotBlank() || platform.endpointUrl.isNotBlank()))
                )

            OmegaCard(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Dns,
                            contentDescription = platform.name,
                            tint = if (platform.isEnabled) OmegaCyan else OmegaTextMuted
                        )
                        Column {
                            Text(
                                text = platform.name,
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "${category.label} · ${method.label}",
                                style = MaterialTheme.typography.labelSmall,
                                color = OmegaTextMuted
                            )
                        }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        StatusBadge(text = status.label, color = statusColor)
                        if (currentUserRole.canOperateObservations()) {
                            Switch(
                                checked = platform.isEnabled,
                                onCheckedChange = { onToggleEnabled(platform.platformId, it) },
                                modifier = Modifier.testTag("enable_switch_${platform.platformId}")
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))
                val configuredAddr = cfg?.apiEndpointUrl?.ifBlank { cfg.websiteUrl }.orEmpty().ifBlank { platform.endpointUrl }
                Text(
                    text = "Source Address: ${configuredAddr.ifBlank { "Not configured (Manual CSV/JSON Import or authorized endpoint)" }}",
                    style = MaterialTheme.typography.bodySmall,
                    color = OmegaTextSecondary
                )
                Text(
                    text = "Reliability: ${platform.reliabilityScore}% · Monitoring: ${if (platform.monitoringEnabled) platform.monitoringStatus else "Idle"}",
                    style = MaterialTheme.typography.bodySmall,
                    color = OmegaTextMuted
                )
                Text(
                    text = "Data Integration: ${platform.dataAvailability}",
                    style = MaterialTheme.typography.labelSmall,
                    color = OmegaCyan
                )
                Text(
                    text = "Reachability: ${formatTimestamp(platform.lastReachabilityCheckMs)} · Verified Data: ${formatTimestamp(platform.lastSuccessfulObservationMs)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = OmegaTextMuted
                )

                if (latestCheck != null) {
                    Spacer(modifier = Modifier.height(6.dp))
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        StatusBadge("Web: ${if (latestCheck.websiteReachable) "OK" else "No"}", if (latestCheck.websiteReachable) OmegaSuccess else OmegaTextMuted)
                        StatusBadge("Auth: ${if (latestCheck.authSucceeded) "OK" else "N/A"}", if (latestCheck.authSucceeded) OmegaSuccess else OmegaTextMuted)
                        StatusBadge("Data: ${if (latestCheck.validationPassed) "Verified" else "Unverified"}", if (latestCheck.validationPassed) OmegaSuccess else OmegaWarning)
                    }
                }

                if (!platform.latestError.isNullOrBlank()) {
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = platform.latestError,
                        style = MaterialTheme.typography.bodySmall,
                        color = OmegaWarning
                    )
                }

                Spacer(modifier = Modifier.height(10.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = { onSelectPlatform(platform.platformId) },
                        border = BorderStroke(1.dp, OmegaSurfaceOutline),
                        modifier = Modifier.height(48.dp)
                    ) {
                        Text("Inspect & Configure")
                    }
                    Button(
                        onClick = { onTestConnection(platform.platformId) },
                        enabled = testingPlatformId != platform.platformId && platform.isEnabled,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = OmegaCyan,
                            contentColor = OmegaNavyBackground
                        ),
                        modifier = Modifier.height(48.dp)
                    ) {
                        if (testingPlatformId == platform.platformId) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                color = OmegaNavyBackground,
                                strokeWidth = 2.dp
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Testing...")
                        } else {
                            Icon(Icons.Outlined.NetworkCheck, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Test Reachability")
                        }
                    }
                    if (canVerifyData) {
                        OutlinedButton(
                            onClick = { onTestDataIntegration(platform.platformId) },
                            enabled = testingPlatformId != platform.platformId,
                            border = BorderStroke(1.dp, OmegaSuccess.copy(alpha = 0.7f)),
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("verify_data_button_${platform.platformId}")
                        ) {
                            Icon(Icons.Outlined.Verified, contentDescription = null, modifier = Modifier.size(16.dp), tint = OmegaSuccess)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Verify Data", color = OmegaSuccess)
                        }
                    }
                    if (currentUserRole.canOperateObservations() && platform.isEnabled) {
                        OutlinedButton(
                            onClick = {
                                onClearImportPreview()
                                importTargetPlatform = platform
                            },
                            border = BorderStroke(1.dp, OmegaCyan.copy(alpha = 0.6f)),
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("manual_import_button_${platform.platformId}")
                        ) {
                            Icon(Icons.Outlined.CloudUpload, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Manual Import")
                        }
                    }
                }
            }
        }
    }

    if (showRegisterDialog) {
        RegisterSourceDialog(
            onDismiss = { showRegisterDialog = false },
            onRegister = { name, cat, method, url, exp ->
                onRegisterExtendedPlatform(name, cat, method, url, exp)
                showRegisterDialog = false
            }
        )
    }

    val targetForImport = importTargetPlatform
    if (targetForImport != null) {
        ManualImportDialog(
            platform = targetForImport,
            preview = activeImportPreview,
            onDismiss = {
                onClearImportPreview()
                importTargetPlatform = null
            },
            onPreview = { catId, fmt, label, raw ->
                onPreviewImport(targetForImport.platformId, catId, fmt, label, raw)
            },
            onCommit = { catId, fmt, label, raw ->
                onCommitImport(targetForImport.platformId, catId, fmt, label, raw)
                importTargetPlatform = null
            }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun RegisterSourceDialog(
    onDismiss: () -> Unit,
    onRegister: (name: String, category: String, method: String, url: String, experimental: Boolean) -> Unit
) {
    var name by remember { mutableStateOf("") }
    var selectedCat by remember { mutableStateOf(PlatformCategory.SPORTSBOOK_VIRTUAL_HUB) }
    var selectedMethod by remember { mutableStateOf(IntegrationMethod.AUTHORIZED_API) }
    var endpointUrl by remember { mutableStateOf("") }
    var experimental by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Register New Platform Source") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Register an additional virtual football source. Credentials are entered securely in the device Credential Vault after registration.",
                    style = MaterialTheme.typography.bodySmall,
                    color = OmegaTextSecondary
                )
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Platform Name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Text("Category", style = MaterialTheme.typography.labelSmall, color = OmegaCyan)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    PlatformCategory.entries.forEach { cat ->
                        FilterChip(
                            selected = selectedCat == cat,
                            onClick = { selectedCat = cat },
                            label = { Text(cat.label) }
                        )
                    }
                }
                Text("Integration Method", style = MaterialTheme.typography.labelSmall, color = OmegaCyan)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    IntegrationMethod.entries.forEach { m ->
                        FilterChip(
                            selected = selectedMethod == m,
                            onClick = { selectedMethod = m },
                            label = { Text(m.label) }
                        )
                    }
                }
                OutlinedTextField(
                    value = endpointUrl,
                    onValueChange = { endpointUrl = it },
                    label = { Text("Permitted HTTPS URL (Optional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = experimental, onCheckedChange = { experimental = it })
                    Text("Mark as Experimental / Unverified Source", style = MaterialTheme.typography.bodySmall)
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    if (name.isNotBlank()) {
                        onRegister(name, selectedCat.id, selectedMethod.id, endpointUrl, experimental)
                    }
                }
            ) {
                Text("Register")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
