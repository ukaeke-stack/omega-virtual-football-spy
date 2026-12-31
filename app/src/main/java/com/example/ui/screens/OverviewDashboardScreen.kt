package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.material.icons.automirrored.outlined.EventNote
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.CloudUpload
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Dns
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.FactCheck
import androidx.compose.material.icons.outlined.Hub
import androidx.compose.material.icons.outlined.NetworkCheck
import androidx.compose.material.icons.outlined.PauseCircle
import androidx.compose.material.icons.outlined.PendingActions
import androidx.compose.material.icons.outlined.PlayCircle
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.Storage
import androidx.compose.material.icons.outlined.Verified
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.local.NormalizedEventEntity
import com.example.data.local.ObservationRecordEntity
import com.example.data.local.PlatformEntity
import com.example.data.local.SystemActivityEntity
import com.example.data.model.ActivitySeverity
import com.example.data.model.EventVerificationStatus
import com.example.data.model.IntegrationMethod
import com.example.data.model.NavDestination
import com.example.data.model.PlatformConnectionStatus
import com.example.ui.components.DayZeroDataCharts
import com.example.ui.components.EmptyStatePanel
import com.example.ui.components.OmegaCard
import com.example.ui.components.SectionHeader
import com.example.ui.components.StatusBadge
import com.example.ui.components.connectionStatusColor
import com.example.ui.components.formatTimestamp
import com.example.ui.components.severityColor
import com.example.ui.state.BackendHealthSnapshot
import com.example.ui.state.DashboardMetrics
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
fun OverviewDashboardScreen(
    metrics: DashboardMetrics,
    platforms: List<PlatformEntity>,
    recentActivities: List<SystemActivityEntity>,
    recentObservations: List<ObservationRecordEntity>,
    backendHealth: BackendHealthSnapshot,
    testingPlatformId: String?,
    isWideLayout: Boolean,
    onOpenPlatformDetails: (String) -> Unit,
    onTestPlatform: (String) -> Unit,
    onNavigate: (NavDestination) -> Unit,
    onRefreshHealth: () -> Unit,
    normalizedEvents: List<NormalizedEventEntity> = emptyList()
) {
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("overview_lazy_column"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp)
    ) {
        item {
            SectionHeader(
                title = "System Intelligence Overview",
                subtitle = "Phases 1–12: Model Intelligence (P10), Analytics & Reporting (P9), Cross-Platform (P8), Autonomous Ops (P7), Statistical (P6), Pattern Engine (P5), Historical Vault (P4), Verification (P3) & Acquisition (P2) backed by Room SQLite v${com.example.data.local.OmegaDatabase.CURRENT_SCHEMA_VERSION}, WorkManager, and Cloud Firestore."
            )
            Spacer(modifier = Modifier.height(10.dp))
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                maxItemsInEachRow = if (isWideLayout) 4 else 2
            ) {
                val cardModifier = Modifier.weight(1f)
                MetricStatCard("Platforms Registered", "${metrics.totalPlatforms}", Icons.Outlined.Dns, OmegaCyan, cardModifier)
                MetricStatCard("HTTP Reachable", "${metrics.reachablePlatforms}", Icons.Outlined.Hub, if (metrics.reachablePlatforms > 0) OmegaCyan else OmegaTextSecondary, cardModifier)
                MetricStatCard("Data Verified", "${metrics.dataVerifiedPlatforms}", Icons.Outlined.Verified, if (metrics.dataVerifiedPlatforms > 0) OmegaSuccess else OmegaWarning, cardModifier)
                MetricStatCard("Identified Events", "${metrics.totalIdentifiedEvents}", Icons.Outlined.FactCheck, OmegaCyan, cardModifier)
                MetricStatCard("Verified Events", "${metrics.verifiedEvents}", Icons.Outlined.CheckCircle, if (metrics.verifiedEvents > 0) OmegaSuccess else OmegaTextSecondary, cardModifier)
                MetricStatCard("Vault Events", "${metrics.vaultEventsTotal}", Icons.Outlined.Schedule, if (metrics.vaultEventsTotal > 0) OmegaSuccess else OmegaTextSecondary, cardModifier)
                MetricStatCard("Patterns Discovered", "${metrics.patternsDiscovered}", Icons.Outlined.CheckCircle, if (metrics.patternsDiscovered > 0) OmegaCyan else OmegaTextSecondary, cardModifier)
                MetricStatCard("Teams Analysed", "${metrics.teamsAnalysed}", Icons.Outlined.Hub, if (metrics.teamsAnalysed > 0) OmegaSuccess else OmegaTextSecondary, cardModifier)
                MetricStatCard("Sequence Runs", "${metrics.sequencesFound}", Icons.Outlined.PendingActions, if (metrics.sequencesFound > 0) OmegaWarning else OmegaTextSecondary, cardModifier)
                MetricStatCard("Anomalies Flagged", "${metrics.anomaliesIdentified}", Icons.Outlined.ErrorOutline, if (metrics.anomaliesIdentified > 0) OmegaError else OmegaSuccess, cardModifier)
                MetricStatCard("Stat Runs (P6)", "${metrics.statRunsTotal}", Icons.Outlined.CheckCircle, if (metrics.statRunsTotal > 0) OmegaCyan else OmegaTextSecondary, cardModifier)
                MetricStatCard("Stat Anomalies", "${metrics.statAnomaliesTotal}", Icons.Outlined.ErrorOutline, if (metrics.statAnomaliesTotal > 0) OmegaWarning else OmegaSuccess, cardModifier)
                MetricStatCard("Monte Carlo Sims", "${metrics.monteCarloRunsTotal}", Icons.Outlined.Schedule, if (metrics.monteCarloRunsTotal > 0) OmegaWarning else OmegaTextSecondary, cardModifier)
                MetricStatCard("Active Sessions", "${metrics.activeSessions}", Icons.Outlined.PlayCircle, if (metrics.activeSessions > 0) OmegaSuccess else OmegaTextSecondary, cardModifier)
                MetricStatCard("Manual Imports", "${metrics.importJobsTotal}", Icons.Outlined.CloudUpload, OmegaCyan, cardModifier)
            }
            if (metrics.latestAnalysisTimestampMs != null || metrics.statRunsTotal > 0) {
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "Statistical Reliability: ${metrics.latestStatReliability} · Vault: ${metrics.vaultEventsTotal} events, ${metrics.vaultObservationsTotal} obs" +
                        (metrics.latestAnalysisTimestampMs?.let { " · Latest P5 Run: ${formatTimestamp(it)}" } ?: ""),
                    style = MaterialTheme.typography.labelSmall,
                    color = OmegaTextSecondary
                )
            }
        }

        item {
            SectionHeader(
                title = "Platform Monitoring Panel",
                subtitle = "Target virtual football sources. HTTP_REACHABLE is strictly separated from DATA_VERIFIED.",
                trailing = {
                    TextButton(onClick = { onNavigate(NavDestination.PLATFORM_CONNECTIONS) }) {
                        Text("Manage All")
                    }
                }
            )
        }

        items(platforms, key = { it.platformId }) { platform ->
            PlatformMonitorCard(
                platform = platform,
                isTesting = testingPlatformId == platform.platformId,
                onOpenDetails = { onOpenPlatformDetails(platform.platformId) },
                onTestConnection = { onTestPlatform(platform.platformId) }
            )
        }

        item {
            DayZeroDataCharts(metrics = metrics, platforms = platforms)
        }

        item {
            if (isWideLayout) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    Box(modifier = Modifier.weight(1f)) {
                        ObservationActivityCard(recentActivities)
                    }
                    Box(modifier = Modifier.weight(1f)) {
                        RecentEventsCard(
                            normalizedEvents = normalizedEvents,
                            observations = recentObservations,
                            onViewAll = { onNavigate(NavDestination.EVENT_VERIFICATION) }
                        )
                    }
                }
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    ObservationActivityCard(recentActivities)
                    RecentEventsCard(
                        normalizedEvents = normalizedEvents,
                        observations = recentObservations,
                        onViewAll = { onNavigate(NavDestination.EVENT_VERIFICATION) }
                    )
                }
            }
        }

        item {
            SystemHealthSummaryCard(
                metrics = metrics,
                backendHealth = backendHealth,
                onRefresh = onRefreshHealth,
                onOpenHealth = { onNavigate(NavDestination.SYSTEM_HEALTH) }
            )
        }
    }
}

@Composable
private fun MetricStatCard(
    label: String,
    value: String,
    icon: ImageVector,
    accent: Color,
    modifier: Modifier = Modifier
) {
    OmegaCard(
        modifier = modifier,
        containerColor = OmegaSurfaceElevated
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = label.uppercase(),
                style = MaterialTheme.typography.labelSmall,
                color = OmegaTextSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = accent,
                modifier = Modifier.size(16.dp)
            )
        }
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = value,
            style = MaterialTheme.typography.headlineMedium,
            color = MaterialTheme.colorScheme.onSurface,
            fontWeight = FontWeight.Bold
        )
    }
}

@Composable
private fun PlatformMonitorCard(
    platform: PlatformEntity,
    isTesting: Boolean,
    onOpenDetails: () -> Unit,
    onTestConnection: () -> Unit
) {
    val status = PlatformConnectionStatus.fromRaw(platform.connectionStatus)
    val statusColor = connectionStatusColor(status)
    val method = IntegrationMethod.fromRaw(platform.integrationType)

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
                    tint = if (platform.isEnabled) OmegaCyan else OmegaTextMuted,
                    modifier = Modifier.size(22.dp)
                )
                Column {
                    Text(
                        text = platform.name,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "${method.label} · Reliability ${platform.reliabilityScore}%",
                        style = MaterialTheme.typography.bodySmall,
                        color = OmegaTextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            StatusBadge(text = status.label, color = statusColor)
        }

        Spacer(modifier = Modifier.height(10.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "Last Reachability: ${formatTimestamp(platform.lastReachabilityCheckMs)}",
                style = MaterialTheme.typography.labelMedium,
                color = OmegaTextMuted
            )
            Text(
                text = "Verified Data: ${formatTimestamp(platform.lastSuccessfulObservationMs)}",
                style = MaterialTheme.typography.labelMedium,
                color = OmegaCyan
            )
        }
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = "Data Integration: ${platform.dataAvailability}",
            style = MaterialTheme.typography.labelSmall,
            color = OmegaTextSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )

        if (!platform.latestError.isNullOrBlank()) {
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = "Latest Note: ${platform.latestError}",
                style = MaterialTheme.typography.bodySmall,
                color = OmegaWarning,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }

        Spacer(modifier = Modifier.height(12.dp))
        Row(
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            OutlinedButton(
                onClick = onOpenDetails,
                border = BorderStroke(1.dp, OmegaSurfaceOutline),
                modifier = Modifier
                    .height(48.dp)
                    .testTag("open_details_${platform.platformId}")
            ) {
                Text("Configure")
            }
            Button(
                onClick = onTestConnection,
                enabled = !isTesting && platform.isEnabled,
                colors = ButtonDefaults.buttonColors(
                    containerColor = OmegaCyan,
                    contentColor = OmegaNavyBackground
                ),
                modifier = Modifier
                    .height(48.dp)
                    .testTag("test_connection_${platform.platformId}")
            ) {
                if (isTesting) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(16.dp),
                        color = OmegaNavyBackground,
                        strokeWidth = 2.dp
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Testing...")
                } else {
                    Icon(
                        imageVector = Icons.Outlined.NetworkCheck,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Test Reachability")
                }
            }
        }
    }
}

@Composable
private fun ObservationActivityCard(activities: List<SystemActivityEntity>) {
    OmegaCard(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = "Observation & Acquisition Activity",
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface
        )
        Spacer(modifier = Modifier.height(10.dp))
        if (activities.isEmpty()) {
            Text(
                text = "No activity entries recorded yet.",
                style = MaterialTheme.typography.bodySmall,
                color = OmegaTextSecondary
            )
        } else {
            activities.take(8).forEachIndexed { index, item ->
                val sev = ActivitySeverity.fromRaw(item.severity)
                Column(modifier = Modifier.padding(vertical = 6.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        StatusBadge(text = item.activityType, color = severityColor(sev))
                        Text(
                            text = formatTimestamp(item.createdAtMs),
                            style = MaterialTheme.typography.labelSmall,
                            color = OmegaTextMuted
                        )
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = item.summary,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
                if (index < minOf(activities.size, 8) - 1) {
                    HorizontalDivider(color = OmegaSurfaceOutline)
                }
            }
        }
    }
}

@Composable
private fun RecentEventsCard(
    normalizedEvents: List<NormalizedEventEntity>,
    observations: List<ObservationRecordEntity>,
    onViewAll: () -> Unit
) {
    OmegaCard(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Recent Normalized Events Preview",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
            TextButton(
                onClick = onViewAll,
                modifier = Modifier.testTag("recent_events_view_all")
            ) {
                Text("View All")
            }
        }
        Spacer(modifier = Modifier.height(8.dp))
        if (normalizedEvents.isEmpty() && observations.isEmpty()) {
            EmptyStatePanel(
                icon = Icons.AutoMirrored.Outlined.EventNote,
                title = "Day Zero Ledger: 0 Normalized Events",
                description = "OMEGA never fabricates fixtures or scores. Verified data feeds and committed CSV/JSON imports populate Phase 3 normalized events automatically."
            )
        } else {
            normalizedEvents.take(6).forEachIndexed { idx, ev ->
                val verStatus = EventVerificationStatus.fromRaw(ev.verificationStatus)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "${ev.platformId.uppercase()} · ${ev.homeTeamRaw} vs ${ev.awayTeamRaw} (${ev.homeScore ?: "-"}-${ev.awayScore ?: "-"})",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "${ev.categoryId} · ${ev.eventStatusNormalized}",
                            style = MaterialTheme.typography.labelSmall,
                            color = OmegaTextMuted
                        )
                    }
                    StatusBadge(text = verStatus.label, color = verificationStatusColor(verStatus))
                }
                if (idx < minOf(normalizedEvents.size, 6) - 1) {
                    HorizontalDivider(color = OmegaSurfaceOutline)
                }
            }
        }
    }
}

@Composable
private fun SystemHealthSummaryCard(
    metrics: DashboardMetrics,
    backendHealth: BackendHealthSnapshot,
    onRefresh: () -> Unit,
    onOpenHealth: () -> Unit
) {
    OmegaCard(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Outlined.Storage,
                    contentDescription = "System Health",
                    tint = OmegaCyan
                )
                Text(
                    text = "System Health Snapshot",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
            Row {
                OutlinedButton(
                    onClick = onRefresh,
                    border = BorderStroke(1.dp, OmegaSurfaceOutline),
                    modifier = Modifier.height(48.dp)
                ) {
                    Icon(Icons.Outlined.Refresh, contentDescription = "Refresh health", modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Refresh")
                }
                Spacer(modifier = Modifier.width(8.dp))
                TextButton(
                    onClick = onOpenHealth,
                    modifier = Modifier.height(48.dp)
                ) {
                    Text("Diagnostics")
                }
            }
        }
        Spacer(modifier = Modifier.height(10.dp))
        Text(
            text = "Database Health: Room SQLite v${com.example.data.local.OmegaDatabase.CURRENT_SCHEMA_VERSION} Connected (${backendHealth.storageDiagnostics.databaseFileBytes / 1024} KB)",
            style = MaterialTheme.typography.bodySmall,
            color = OmegaSuccess
        )
        Text(
            text = "Backend Status: ${backendHealth.statusDetail}",
            style = MaterialTheme.typography.bodySmall,
            color = if (backendHealth.firestoreConnected) OmegaSuccess else OmegaWarning
        )
        Text(
            text = "Acquisition Health: ${metrics.dataVerifiedPlatforms}/${metrics.totalPlatforms} verified · ${metrics.reachablePlatforms} reachable · ${metrics.activeSessions} active session(s) · ${metrics.backgroundTasksTotal} background check(s)",
            style = MaterialTheme.typography.bodySmall,
            color = OmegaTextSecondary
        )
    }
}
