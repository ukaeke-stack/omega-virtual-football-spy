package com.example.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.outlined.Cancel
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.NetworkCheck
import androidx.compose.material.icons.outlined.PlayCircle
import androidx.compose.material.icons.outlined.Preview
import androidx.compose.material.icons.outlined.Save
import androidx.compose.material.icons.outlined.Verified
import androidx.compose.material.icons.outlined.VpnKey
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.example.data.local.ConnectionTestHistoryEntity
import com.example.data.local.ImportJobEntity
import com.example.data.local.PlatformEntity
import com.example.data.local.SourceConfigEntity
import com.example.data.local.SourceDiagnosticEntity
import com.example.data.model.AuthScheme
import com.example.data.model.ImportJobStatus
import com.example.data.model.IntegrationMethod
import com.example.data.model.PlatformCategory
import com.example.data.model.PlatformConnectionStatus
import com.example.data.model.VirtualCategory
import com.example.data.remote.ImportPreviewResult
import com.example.ui.components.OmegaCard
import com.example.ui.components.StatusBadge
import com.example.ui.components.connectionStatusColor
import com.example.ui.components.formatTimestamp
import com.example.ui.theme.OmegaCyan
import com.example.ui.theme.OmegaError
import com.example.ui.theme.OmegaNavyBackground
import com.example.ui.theme.OmegaSuccess
import com.example.ui.theme.OmegaSurfaceElevated
import com.example.ui.theme.OmegaSurfaceOutline
import com.example.ui.theme.OmegaTextMuted
import com.example.ui.theme.OmegaTextSecondary
import com.example.ui.theme.OmegaWarning

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PlatformDetailScreen(
    platform: PlatformEntity,
    config: SourceConfigEntity?,
    testHistory: List<ConnectionTestHistoryEntity>,
    diagnostics: List<SourceDiagnosticEntity>,
    importJobs: List<ImportJobEntity>,
    isTesting: Boolean,
    hasStoredSecret: Boolean,
    canEditConfig: Boolean,
    onBack: () -> Unit,
    onTestReachability: () -> Unit,
    onTestDataIntegration: () -> Unit,
    onToggleEnabled: (Boolean) -> Unit,
    onSaveFullConfig: (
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
    ) -> Unit,
    onRunBackgroundCheck: () -> Unit,
    onCancelBackgroundWork: () -> Unit
) {
    var selectedCategory by remember(platform.platformId, config?.platformCategory) {
        mutableStateOf(PlatformCategory.fromRaw(config?.platformCategory ?: platform.platformCategory))
    }
    var selectedMethod by remember(platform.platformId, config?.integrationMethod) {
        mutableStateOf(IntegrationMethod.fromRaw(config?.integrationMethod ?: platform.integrationType))
    }
    var websiteUrl by remember(platform.platformId, config?.websiteUrl) {
        mutableStateOf(config?.websiteUrl.orEmpty())
    }
    var apiEndpointUrl by remember(platform.platformId, config?.apiEndpointUrl, platform.endpointUrl) {
        mutableStateOf(config?.apiEndpointUrl ?: platform.endpointUrl)
    }
    var selectedAuthScheme by remember(platform.platformId, config?.authScheme) {
        mutableStateOf(AuthScheme.fromRaw(config?.authScheme))
    }
    var authHeaderName by remember(platform.platformId, config?.authHeaderName) {
        mutableStateOf(config?.authHeaderName.orEmpty())
    }
    var secretDraft by remember(platform.platformId) { mutableStateOf("") }
    var clearSecret by remember(platform.platformId) { mutableStateOf(false) }
    var rateLimitText by remember(platform.platformId, config?.rateLimitRpm) {
        mutableStateOf((config?.rateLimitRpm ?: 12).toString())
    }
    var timeoutText by remember(platform.platformId, config?.connectTimeoutSec) {
        mutableStateOf((config?.connectTimeoutSec ?: 8).toString())
    }
    var retryText by remember(platform.platformId, config?.retryLimit) {
        mutableStateOf((config?.retryLimit ?: 3).toString())
    }
    var intervalText by remember(platform.platformId, config?.checkIntervalMinutes) {
        mutableStateOf((config?.checkIntervalMinutes ?: 30).toString())
    }
    var experimentalEndpoint by remember(platform.platformId, config?.experimentalEndpoint) {
        mutableStateOf(config?.experimentalEndpoint ?: false)
    }
    var allowWebObservation by remember(platform.platformId, config?.allowWebObservation) {
        mutableStateOf(config?.allowWebObservation ?: false)
    }
    var monitoringEnabled by remember(platform.platformId, platform.monitoringEnabled) {
        mutableStateOf(platform.monitoringEnabled)
    }

    val status = PlatformConnectionStatus.fromRaw(platform.connectionStatus)
    val latestCheck = testHistory.firstOrNull()
    val canVerifyData = platform.isEnabled && (
        ((selectedMethod == IntegrationMethod.AUTHORIZED_API || selectedMethod == IntegrationMethod.CUSTOM_PERMITTED_SOURCE) &&
            apiEndpointUrl.isNotBlank()) ||
            (selectedMethod == IntegrationMethod.PERMITTED_WEB_OBSERVATION && allowWebObservation && websiteUrl.isNotBlank())
        )

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back to platforms")
                }
                Spacer(modifier = Modifier.width(4.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(platform.name, style = MaterialTheme.typography.headlineSmall)
                    Text("ID: ${platform.platformId} · Reliability ${platform.reliabilityScore}%", style = MaterialTheme.typography.labelMedium, color = OmegaTextMuted)
                }
                StatusBadge(text = status.label, color = connectionStatusColor(status))
            }
        }

        if (latestCheck != null) {
            item {
                OmegaCard(modifier = Modifier.fillMaxWidth(), containerColor = OmegaSurfaceElevated) {
                    Text("5-Stage Verification Checkpoints", style = MaterialTheme.typography.titleMedium)
                    Spacer(modifier = Modifier.height(8.dp))
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        StatusBadge("Website Reachable: ${yesNo(latestCheck.websiteReachable)}", if (latestCheck.websiteReachable) OmegaSuccess else OmegaTextMuted)
                        StatusBadge("Endpoint Reachable: ${yesNo(latestCheck.endpointReachable)}", if (latestCheck.endpointReachable) OmegaSuccess else OmegaTextMuted)
                        StatusBadge("Auth OK: ${yesNo(latestCheck.authSucceeded)}", if (latestCheck.authSucceeded) OmegaSuccess else OmegaTextMuted)
                        StatusBadge("Data Retrieved: ${yesNo(latestCheck.relevantDataRetrieved)}", if (latestCheck.relevantDataRetrieved) OmegaSuccess else OmegaWarning)
                        StatusBadge("Schema Validated: ${yesNo(latestCheck.validationPassed)}", if (latestCheck.validationPassed) OmegaSuccess else OmegaWarning)
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(latestCheck.summaryMessage, style = MaterialTheme.typography.bodySmall, color = OmegaTextSecondary)
                }
            }
        }

        item {
            OmegaCard(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Source Configuration & Credential Vault", style = MaterialTheme.typography.titleMedium)
                    if (canEditConfig) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(if (platform.isEnabled) "Enabled" else "Disabled", style = MaterialTheme.typography.labelMedium)
                            Spacer(modifier = Modifier.width(6.dp))
                            Switch(checked = platform.isEnabled, onCheckedChange = onToggleEnabled)
                        }
                    }
                }
                Spacer(modifier = Modifier.height(10.dp))
                Text("Integration Method", style = MaterialTheme.typography.labelSmall, color = OmegaCyan)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    IntegrationMethod.entries.forEach { method ->
                        FilterChip(
                            selected = selectedMethod == method,
                            onClick = { if (canEditConfig) selectedMethod = method },
                            label = { Text(method.label) }
                        )
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
                Text("Platform Category", style = MaterialTheme.typography.labelSmall, color = OmegaCyan)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    PlatformCategory.entries.forEach { cat ->
                        FilterChip(
                            selected = selectedCategory == cat,
                            onClick = { if (canEditConfig) selectedCategory = cat },
                            label = { Text(cat.label) }
                        )
                    }
                }
                Spacer(modifier = Modifier.height(10.dp))
                OutlinedTextField(
                    value = websiteUrl,
                    onValueChange = { websiteUrl = it },
                    enabled = canEditConfig,
                    label = { Text("Website URL (Public Reachability / Observation)") },
                    placeholder = { Text("https://...") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Text(
                    "Recommended no-key route: observe a publicly accessible virtual-football page and extract only structured data it openly exposes. Login pages, HTTP 403/429, CAPTCHA and anti-bot challenges are respected; no hidden endpoints or bypasses are used.",
                    style = MaterialTheme.typography.bodySmall,
                    color = OmegaTextSecondary
                )
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedTextField(
                    value = apiEndpointUrl,
                    onValueChange = { apiEndpointUrl = it },
                    enabled = canEditConfig,
                    label = { Text("Authorized API / Custom Feed Endpoint URL") },
                    placeholder = { Text("https://api.example.com/virtual-football/events") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                Spacer(modifier = Modifier.height(10.dp))
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Icon(Icons.Outlined.VpnKey, contentDescription = null, tint = OmegaCyan, modifier = Modifier.size(16.dp))
                    Text(
                        text = if (hasStoredSecret) "Device Vault: Secret stored (AES-256-GCM; never synced to cloud)" else "Device Vault: No secret stored",
                        style = MaterialTheme.typography.labelMedium,
                        color = if (hasStoredSecret) OmegaSuccess else OmegaTextMuted
                    )
                }
                Spacer(modifier = Modifier.height(6.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    AuthScheme.entries.forEach { scheme ->
                        FilterChip(
                            selected = selectedAuthScheme == scheme,
                            onClick = {
                                if (canEditConfig) {
                                    selectedAuthScheme = scheme
                                    if (authHeaderName.isBlank()) authHeaderName = scheme.defaultHeader
                                }
                            },
                            label = { Text(scheme.label) }
                        )
                    }
                }
                if (selectedAuthScheme != AuthScheme.NONE) {
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedTextField(
                        value = authHeaderName,
                        onValueChange = { authHeaderName = it },
                        enabled = canEditConfig,
                        label = { Text("Auth Header Name") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedTextField(
                        value = secretDraft,
                        onValueChange = {
                            secretDraft = it
                            if (it.isNotEmpty()) clearSecret = false
                        },
                        enabled = canEditConfig,
                        visualTransformation = PasswordVisualTransformation(),
                        label = { Text(if (hasStoredSecret) "Replace Stored Vault Token / Key (Optional)" else "Enter Token / API Key (Stored Only in Device Vault)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    if (hasStoredSecret) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(checked = clearSecret, onCheckedChange = { clearSecret = it }, enabled = canEditConfig)
                            Text("Clear stored vault secret on save", style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = rateLimitText,
                        onValueChange = { rateLimitText = it.filter(Char::isDigit) },
                        enabled = canEditConfig,
                        label = { Text("RPM Limit") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = timeoutText,
                        onValueChange = { timeoutText = it.filter(Char::isDigit) },
                        enabled = canEditConfig,
                        label = { Text("Timeout (s)") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = retryText,
                        onValueChange = { retryText = it.filter(Char::isDigit) },
                        enabled = canEditConfig,
                        label = { Text("Retries") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = intervalText,
                        onValueChange = { intervalText = it.filter(Char::isDigit) },
                        enabled = canEditConfig,
                        label = { Text("Interval (m)") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }

                Spacer(modifier = Modifier.height(8.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = experimentalEndpoint, onCheckedChange = { experimentalEndpoint = it }, enabled = canEditConfig)
                    Text("Experimental / Research Endpoint (tagged clearly)", style = MaterialTheme.typography.bodySmall)
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = allowWebObservation, onCheckedChange = { allowWebObservation = it }, enabled = canEditConfig)
                    Text("Permit Public Web Metadata Extraction (no login or challenge bypass)", style = MaterialTheme.typography.bodySmall)
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Schedule WorkManager Periodic Checks (min 15m)", style = MaterialTheme.typography.bodySmall)
                    Switch(checked = monitoringEnabled, onCheckedChange = { monitoringEnabled = it }, enabled = canEditConfig)
                }

                Spacer(modifier = Modifier.height(12.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (canEditConfig) {
                        Button(
                            onClick = {
                                onSaveFullConfig(
                                    selectedCategory.id,
                                    selectedMethod.id,
                                    websiteUrl,
                                    apiEndpointUrl,
                                    selectedAuthScheme.id,
                                    authHeaderName,
                                    secretDraft.takeIf { it.isNotBlank() },
                                    clearSecret,
                                    rateLimitText.toIntOrNull() ?: 12,
                                    timeoutText.toIntOrNull() ?: 8,
                                    retryText.toIntOrNull() ?: 3,
                                    intervalText.toIntOrNull() ?: 30,
                                    experimentalEndpoint,
                                    allowWebObservation,
                                    monitoringEnabled
                                )
                                secretDraft = ""
                                clearSecret = false
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = OmegaCyan, contentColor = OmegaNavyBackground),
                            modifier = Modifier.height(48.dp)
                        ) {
                            Icon(Icons.Outlined.Save, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Save Config")
                        }
                    }
                    OutlinedButton(
                        onClick = onTestReachability,
                        enabled = !isTesting && platform.isEnabled,
                        border = BorderStroke(1.dp, OmegaCyan),
                        modifier = Modifier.height(48.dp)
                    ) {
                        if (isTesting) {
                            CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Checking...")
                        } else {
                            Icon(Icons.Outlined.NetworkCheck, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Test Reachability")
                        }
                    }
                    if (canVerifyData) {
                        OutlinedButton(
                            onClick = onTestDataIntegration,
                            enabled = !isTesting,
                            border = BorderStroke(1.dp, OmegaSuccess),
                            modifier = Modifier.height(48.dp)
                        ) {
                            Icon(Icons.Outlined.Verified, contentDescription = null, modifier = Modifier.size(16.dp), tint = OmegaSuccess)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Test Data Integration", color = OmegaSuccess)
                        }
                    }
                    if (canEditConfig) {
                        OutlinedButton(onClick = onRunBackgroundCheck, modifier = Modifier.height(48.dp)) {
                            Icon(Icons.Outlined.PlayCircle, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Enqueue Task")
                        }
                        OutlinedButton(onClick = onCancelBackgroundWork, modifier = Modifier.height(48.dp)) {
                            Icon(Icons.Outlined.Cancel, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Cancel Schedule")
                        }
                    }
                }
            }
        }

        item {
            OmegaCard(modifier = Modifier.fillMaxWidth(), containerColor = OmegaSurfaceElevated) {
                Text("Connection Test History (${testHistory.size})", style = MaterialTheme.typography.titleMedium)
                Spacer(modifier = Modifier.height(6.dp))
                if (testHistory.isEmpty()) {
                    Text("No connection checks executed yet.", style = MaterialTheme.typography.bodySmall, color = OmegaTextMuted)
                } else {
                    testHistory.take(10).forEach { entry ->
                        Text(
                            text = "[${formatTimestamp(entry.testedAtMs)}] ${entry.resultingStatus} (HTTP ${entry.httpCode ?: "-"}, ${entry.latencyMs ?: 0}ms) · ${entry.summaryMessage}",
                            style = MaterialTheme.typography.bodySmall,
                            color = OmegaTextSecondary,
                            modifier = Modifier.padding(vertical = 3.dp)
                        )
                    }
                }
            }
        }

        if (importJobs.isNotEmpty() || diagnostics.isNotEmpty()) {
            item {
                OmegaCard(modifier = Modifier.fillMaxWidth()) {
                    Text("Staged Import Jobs (${importJobs.size}) & Diagnostics (${diagnostics.size})", style = MaterialTheme.typography.titleMedium)
                    Spacer(modifier = Modifier.height(6.dp))
                    importJobs.take(5).forEach { job ->
                        Text(
                            text = "${job.sourceLabel} (${job.format}) · ${job.jobStatus} · ${job.validRows}/${job.totalRows} valid, ${job.duplicateRows} dup",
                            style = MaterialTheme.typography.bodySmall,
                            color = OmegaCyan,
                            modifier = Modifier.padding(vertical = 2.dp)
                        )
                    }
                    diagnostics.take(8).forEach { diag ->
                        Text(
                            text = "[${diag.diagnosticType}] ${diag.message}",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (diag.severity == "ERROR") OmegaError else OmegaTextMuted,
                            modifier = Modifier.padding(vertical = 2.dp)
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ManualImportDialog(
    platform: PlatformEntity,
    preview: ImportPreviewResult?,
    onDismiss: () -> Unit,
    onPreview: (categoryId: String, format: String, sourceLabel: String, rawContent: String) -> Unit,
    onCommit: (categoryId: String, format: String, sourceLabel: String, rawContent: String) -> Unit
) {
    val context = LocalContext.current
    var selectedCategory by remember { mutableStateOf(VirtualCategory.SCHEDULED_VIRTUAL) }
    var selectedFormat by remember { mutableStateOf("CSV") }
    var sourceLabel by remember { mutableStateOf("manual_import.csv") }
    var rawContent by remember { mutableStateOf("") }

    val filePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            val text = context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }.orEmpty()
            val name = uri.lastPathSegment?.substringAfterLast('/') ?: "picked_file"
            sourceLabel = name
            selectedFormat = if (name.endsWith(".json", true) || text.trimStart().startsWith("{") || text.trimStart().startsWith("[")) "JSON" else "CSV"
            rawContent = text
            onPreview(selectedCategory.id, selectedFormat, sourceLabel, rawContent)
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Manual Data Import — ${platform.name}") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "Zero-permission CSV or JSON import. Validates rows, detects duplicate SHA-256 files and duplicate keys, and stages verified batches for Phase 3 normalization.",
                    style = MaterialTheme.typography.bodySmall,
                    color = OmegaTextSecondary
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("CSV", "JSON").forEach { fmt ->
                        FilterChip(
                            selected = selectedFormat == fmt,
                            onClick = {
                                selectedFormat = fmt
                                if (sourceLabel.startsWith("manual_import.")) {
                                    sourceLabel = "manual_import.${fmt.lowercase()}"
                                }
                            },
                            label = { Text(fmt) }
                        )
                    }
                    OutlinedButton(
                        onClick = { filePicker.launch(arrayOf("text/csv", "text/comma-separated-values", "application/json", "text/plain")) },
                        modifier = Modifier.height(48.dp)
                    ) {
                        Icon(Icons.Outlined.FolderOpen, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Pick File")
                    }
                }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    VirtualCategory.entries.forEach { cat ->
                        FilterChip(
                            selected = selectedCategory == cat,
                            onClick = { selectedCategory = cat },
                            label = { Text(cat.shortName) }
                        )
                    }
                }
                OutlinedTextField(
                    value = sourceLabel,
                    onValueChange = { sourceLabel = it },
                    label = { Text("Source Label / Filename") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = rawContent,
                    onValueChange = { rawContent = it },
                    label = { Text("Paste CSV or JSON Payload") },
                    placeholder = { Text("home_team,away_team,home_score,away_score\nArsenal V,Chelsea V,2,1") },
                    minLines = 4,
                    maxLines = 8,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("manual_import_payload_input")
                )

                if (preview != null) {
                    OmegaCard(modifier = Modifier.fillMaxWidth(), containerColor = OmegaSurfaceElevated) {
                        Text(
                            text = "Preview Status: ${preview.status.label}",
                            style = MaterialTheme.typography.titleSmall,
                            color = if (preview.validRows.isNotEmpty() && !preview.duplicateFileMatched) OmegaSuccess else OmegaError
                        )
                        Text(
                            text = "Valid: ${preview.validRows.size}/${preview.totalRows} · Duplicates skipped: ${preview.duplicateRowCount} · SHA-256: ${preview.contentSha256.take(12)}...",
                            style = MaterialTheme.typography.labelSmall,
                            color = OmegaTextSecondary
                        )
                        preview.validRows.take(3).forEach { r ->
                            Text(
                                text = "• Row ${r.rowNumber}: ${r.homeTeam} vs ${r.awayTeam} (${r.homeScore ?: "-"}-${r.awayScore ?: "-"})",
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                        preview.errors.take(4).forEach { err ->
                            Text(err, style = MaterialTheme.typography.labelSmall, color = OmegaWarning)
                        }
                    }
                }
            }
        },
        confirmButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TextButton(
                    onClick = { onPreview(selectedCategory.id, selectedFormat, sourceLabel, rawContent) },
                    enabled = rawContent.isNotBlank()
                ) {
                    Icon(Icons.Outlined.Preview, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Preview")
                }
                TextButton(
                    onClick = { onCommit(selectedCategory.id, selectedFormat, sourceLabel, rawContent) },
                    enabled = preview != null &&
                        preview.status != ImportJobStatus.FAILED &&
                        preview.validRows.isNotEmpty() &&
                        !preview.duplicateFileMatched
                ) {
                    Text("Commit Import", color = OmegaSuccess)
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Close") }
        }
    )
}

private fun yesNo(flag: Boolean): String = if (flag) "Yes" else "No"
