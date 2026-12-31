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
import androidx.compose.material.icons.outlined.Analytics
import androidx.compose.material.icons.outlined.Groups
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.SportsSoccer
import androidx.compose.material.icons.outlined.Timeline
import androidx.compose.material.icons.outlined.Update
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import com.example.data.local.AnalysisExecutionHistoryEntity
import com.example.data.local.AnomalyRecordEntity
import com.example.data.local.HeadToHeadSummaryEntity
import com.example.data.local.PatternDiscoveryEntity
import com.example.data.local.PatternEvidenceEntity
import com.example.data.local.PatternObservationEntity
import com.example.data.local.SequenceDiscoveryEntity
import com.example.data.local.TeamIntelligenceProfileEntity
import com.example.data.model.VirtualCategory
import com.example.data.phase5.ScoreDistributionAnalysis
import com.example.ui.components.EmptyStatePanel
import com.example.ui.components.OmegaCard
import com.example.ui.components.SectionHeader
import com.example.ui.components.StatusBadge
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
import kotlinx.coroutines.launch

private enum class PatternWorkspaceTab(val label: String) {
    OVERVIEW("Overview"),
    DISTRIBUTIONS("Score Distributions"),
    TEAMS("Teams"),
    H2H("Head-to-Head"),
    SEQUENCES("Sequences"),
    TEMPORAL("Temporal"),
    CROSS_PLATFORM("Cross-Platform"),
    ANOMALIES("Anomalies"),
    HISTORY("Runs")
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PatternIntelligenceScreen(
    patterns: List<PatternDiscoveryEntity>,
    teamProfiles: List<TeamIntelligenceProfileEntity>,
    h2hSummaries: List<HeadToHeadSummaryEntity>,
    sequences: List<SequenceDiscoveryEntity>,
    anomalies: List<AnomalyRecordEntity>,
    executionHistory: List<AnalysisExecutionHistoryEntity>,
    isAnalysisRunning: Boolean,
    onRunAnalysis: suspend (String, String?, String?) -> Result<AnalysisExecutionHistoryEntity>,
    onComputeScoreDistribution: suspend (String, String) -> ScoreDistributionAnalysis,
    onFetchPatternEvidence: suspend (String) -> List<PatternEvidenceEntity>,
    onFetchPatternObservations: suspend (String) -> List<PatternObservationEntity>,
    onSchedulePeriodic: (Long, String) -> Unit,
    onCancelSchedule: () -> Unit,
    onShowBanner: (String) -> Unit
) {
    var selectedTab by remember { mutableStateOf(PatternWorkspaceTab.OVERVIEW) }
    var selectedPlatform by remember { mutableStateOf("ALL") }
    var selectedCategory by remember { mutableStateOf("ALL") }
    var selectedConfidence by remember { mutableStateOf("ALL") }
    var searchQuery by remember { mutableStateOf("") }
    var distribution by remember { mutableStateOf<ScoreDistributionAnalysis?>(null) }

    var inspectedPattern by remember { mutableStateOf<PatternDiscoveryEntity?>(null) }
    var inspectedEvidence by remember { mutableStateOf<List<PatternEvidenceEntity>>(emptyList()) }
    var inspectedObs by remember { mutableStateOf<List<PatternObservationEntity>>(emptyList()) }

    val scope = rememberCoroutineScope()

    LaunchedEffect(selectedTab, selectedPlatform, selectedCategory, executionHistory.size) {
        if (selectedTab == PatternWorkspaceTab.DISTRIBUTIONS) {
            distribution = onComputeScoreDistribution(selectedPlatform, selectedCategory)
        }
    }

    val filteredPatterns = remember(patterns, selectedPlatform, selectedCategory, selectedConfidence, searchQuery) {
        patterns.filter { p ->
            val matchPlat = selectedPlatform == "ALL" || p.platformScope == selectedPlatform || p.platformScope.contains(selectedPlatform)
            val matchCat = selectedCategory == "ALL" || p.categoryId == selectedCategory
            val matchConf = selectedConfidence == "ALL" || p.confidenceClassification == selectedConfidence
            val matchQ = searchQuery.isBlank() ||
                p.patternName.contains(searchQuery, ignoreCase = true) ||
                p.patternCategory.contains(searchQuery, ignoreCase = true)
            matchPlat && matchCat && matchConf && matchQ
        }
    }

    val filteredTeams = remember(teamProfiles, selectedPlatform, selectedCategory, selectedConfidence, searchQuery) {
        teamProfiles.filter { t ->
            (selectedPlatform == "ALL" || t.platformId == selectedPlatform) &&
                (selectedCategory == "ALL" || t.categoryId == selectedCategory) &&
                (selectedConfidence == "ALL" || t.reliabilityRating == selectedConfidence) &&
                (searchQuery.isBlank() || t.teamDisplayName.contains(searchQuery, true) || t.teamNormalized.contains(searchQuery, true))
        }
    }

    val filteredH2h = remember(h2hSummaries, selectedPlatform, selectedCategory, searchQuery) {
        h2hSummaries.filter { h ->
            (selectedPlatform == "ALL" || h.platformId == selectedPlatform) &&
                (selectedCategory == "ALL" || h.categoryId == selectedCategory) &&
                (searchQuery.isBlank() || h.teamANormalized.contains(searchQuery, true) || h.teamBNormalized.contains(searchQuery, true))
        }
    }

    val filteredSequences = remember(sequences, selectedPlatform, selectedCategory, searchQuery) {
        sequences.filter { s ->
            (selectedPlatform == "ALL" || s.platformId == selectedPlatform) &&
                (selectedCategory == "ALL" || s.categoryId == selectedCategory) &&
                (searchQuery.isBlank() || s.sequenceName.contains(searchQuery, true))
        }
    }

    val filteredAnomalies = remember(anomalies, selectedPlatform, selectedCategory, searchQuery) {
        anomalies.filter { a ->
            (selectedPlatform == "ALL" || a.platformId == selectedPlatform) &&
                (selectedCategory == "ALL" || a.categoryId == selectedCategory) &&
                (searchQuery.isBlank() || a.anomalyType.contains(searchQuery, true) || a.observedValue.contains(searchQuery, true))
        }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("pattern_intelligence_list"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            SectionHeader(
                title = "Pattern Intelligence Engine",
                subtitle = "Evidence-based discovery of recurring virtual football distributions, team profiles, sequences, temporal patterns, and statistical anomalies. Descriptive only — never predictive."
            )
        }

        item {
            OmegaCard(modifier = Modifier.fillMaxWidth(), containerColor = OmegaSurfaceElevated) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Intelligence Controls", style = MaterialTheme.typography.labelMedium, color = OmegaCyan)
                    if (isAnalysisRunning) {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp), color = OmegaCyan, strokeWidth = 2.dp)
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    StatusBadge("Patterns: ${patterns.size}", OmegaSuccess)
                    StatusBadge("Teams: ${teamProfiles.size}", OmegaCobalt)
                    StatusBadge("H2H: ${h2hSummaries.size}", OmegaCyan)
                    StatusBadge("Sequences: ${sequences.size}", OmegaWarning)
                    StatusBadge("Anomalies: ${anomalies.size}", if (anomalies.isNotEmpty()) OmegaError else OmegaTextSecondary)
                }
                Spacer(modifier = Modifier.height(10.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        enabled = !isAnalysisRunning,
                        onClick = {
                            scope.launch {
                                val plat = if (selectedPlatform == "ALL") null else selectedPlatform
                                val cat = if (selectedCategory == "ALL") null else selectedCategory
                                val res = onRunAnalysis("FULL_VAULT", plat, cat)
                                res.onSuccess {
                                    onShowBanner("Full analysis done: ${it.patternsGenerated} patterns, ${it.teamsAnalysed} teams (${it.durationMs}ms).")
                                }.onFailure {
                                    onShowBanner("Analysis error: ${it.message}")
                                }
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = OmegaCyan, contentColor = OmegaNavyBackground),
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("run_full_analysis_button")
                    ) {
                        Icon(Icons.Outlined.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Run Full Analysis")
                    }
                    OutlinedButton(
                        enabled = !isAnalysisRunning,
                        onClick = {
                            scope.launch {
                                val res = onRunAnalysis("INCREMENTAL", null, null)
                                res.onSuccess {
                                    onShowBanner("Incremental scan: ${it.recordsEligible} new eligible records examined.")
                                }.onFailure {
                                    onShowBanner("Incremental scan error: ${it.message}")
                                }
                            }
                        },
                        border = BorderStroke(1.dp, OmegaCyan.copy(alpha = 0.6f)),
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("run_incremental_analysis_button")
                    ) {
                        Icon(Icons.Outlined.Update, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Incremental")
                    }
                    OutlinedButton(
                        onClick = { onSchedulePeriodic(6L, "INCREMENTAL") },
                        border = BorderStroke(1.dp, OmegaSurfaceOutline),
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("schedule_analysis_button")
                    ) {
                        Icon(Icons.Outlined.Schedule, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Schedule 6h")
                    }
                    TextButton(
                        onClick = onCancelSchedule,
                        modifier = Modifier.height(48.dp)
                    ) {
                        Text("Cancel Schedule", color = OmegaTextSecondary)
                    }
                }
            }
        }

        item {
            OmegaCard(modifier = Modifier.fillMaxWidth()) {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    label = { Text("Filter patterns, teams, H2H, or anomalies...") },
                    leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("pattern_search_input")
                )
                Spacer(modifier = Modifier.height(8.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    PatternWorkspaceTab.entries.forEach { tab ->
                        FilterChip(
                            selected = selectedTab == tab,
                            onClick = { selectedTab = tab },
                            label = { Text(tab.label) },
                            modifier = Modifier.testTag("pattern_tab_${tab.name.lowercase()}")
                        )
                    }
                }
                Spacer(modifier = Modifier.height(6.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    listOf("ALL", "sportybet", "betking", "bet9ja", "msport").forEach { plat ->
                        FilterChip(
                            selected = selectedPlatform == plat,
                            onClick = { selectedPlatform = plat },
                            label = { Text(if (plat == "ALL") "All Platforms" else plat.uppercase()) }
                        )
                    }
                }
                Spacer(modifier = Modifier.height(4.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    FilterChip(
                        selected = selectedCategory == "ALL",
                        onClick = { selectedCategory = "ALL" },
                        label = { Text("All Categories") }
                    )
                    VirtualCategory.entries.forEach { cat ->
                        FilterChip(
                            selected = selectedCategory == cat.id,
                            onClick = { selectedCategory = cat.id },
                            label = { Text(cat.displayName) }
                        )
                    }
                }
                Spacer(modifier = Modifier.height(4.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    listOf("ALL", "HIGH", "MODERATE", "LOW", "INSUFFICIENT_DATA").forEach { conf ->
                        FilterChip(
                            selected = selectedConfidence == conf,
                            onClick = { selectedConfidence = conf },
                            label = { Text(if (conf == "ALL") "All Confidence" else conf) }
                        )
                    }
                }
            }
        }

        when (selectedTab) {
            PatternWorkspaceTab.OVERVIEW -> {
                if (filteredPatterns.isEmpty()) {
                    item {
                        EmptyStatePanel(
                            icon = Icons.Outlined.Analytics,
                            title = "No Pattern Discoveries Found",
                            description = "Tap 'Run Full Analysis' to inspect verified records in the Historical Vault across strict category boundaries."
                        )
                    }
                } else {
                    items(filteredPatterns, key = { it.patternId }) { pat ->
                        PatternDiscoveryCard(
                            pattern = pat,
                            onInspectEvidence = {
                                inspectedPattern = pat
                                scope.launch {
                                    inspectedEvidence = onFetchPatternEvidence(pat.patternId)
                                    inspectedObs = onFetchPatternObservations(pat.patternId)
                                }
                            }
                        )
                    }
                }
            }

            PatternWorkspaceTab.DISTRIBUTIONS -> {
                item {
                    ScoreDistributionPanel(distribution = distribution)
                }
            }

            PatternWorkspaceTab.TEAMS -> {
                if (filteredTeams.isEmpty()) {
                    item {
                        EmptyStatePanel(
                            icon = Icons.Outlined.Groups,
                            title = "No Team Profiles Available",
                            description = "Team profiles are generated from verified matches in the Historical Vault, keeping platforms and categories isolated."
                        )
                    }
                } else {
                    items(filteredTeams, key = { it.profileId }) { profile ->
                        TeamProfileCard(profile = profile)
                    }
                }
            }

            PatternWorkspaceTab.H2H -> {
                if (filteredH2h.isEmpty()) {
                    item {
                        EmptyStatePanel(
                            icon = Icons.Outlined.SportsSoccer,
                            title = "No Head-to-Head Summaries",
                            description = "Run analysis after recording repeat fixtures between teams on the same platform and category."
                        )
                    }
                } else {
                    items(filteredH2h, key = { it.h2hId }) { summary ->
                        HeadToHeadCard(summary = summary)
                    }
                }
            }

            PatternWorkspaceTab.SEQUENCES -> {
                if (filteredSequences.isEmpty()) {
                    item {
                        EmptyStatePanel(
                            icon = Icons.Outlined.Timeline,
                            title = "No Sequence Discoveries",
                            description = "Consecutive streaks and repeated scoreline runs require at least 3 chronological verified matches."
                        )
                    }
                } else {
                    items(filteredSequences, key = { it.sequenceId }) { seq ->
                        SequenceCard(seq = seq)
                    }
                }
            }

            PatternWorkspaceTab.TEMPORAL -> {
                val temporal = filteredPatterns.filter { it.patternCategory == "TEMPORAL" }
                if (temporal.isEmpty()) {
                    item {
                        EmptyStatePanel(
                            icon = Icons.Outlined.Schedule,
                            title = "No Temporal Patterns Yet",
                            description = "Hourly and daily distributions require at least 5 eligible events with valid timestamps."
                        )
                    }
                } else {
                    items(temporal, key = { it.patternId }) { pat ->
                        PatternDiscoveryCard(
                            pattern = pat,
                            onInspectEvidence = {
                                inspectedPattern = pat
                                scope.launch {
                                    inspectedEvidence = onFetchPatternEvidence(pat.patternId)
                                    inspectedObs = onFetchPatternObservations(pat.patternId)
                                }
                            }
                        )
                    }
                }
            }

            PatternWorkspaceTab.CROSS_PLATFORM -> {
                item {
                    CrossPlatformInfoPanel(
                        crossPatterns = filteredPatterns.filter { it.patternCategory == "CROSS_PLATFORM" }
                    )
                }
            }

            PatternWorkspaceTab.ANOMALIES -> {
                if (filteredAnomalies.isEmpty()) {
                    item {
                        EmptyStatePanel(
                            icon = Icons.Outlined.Shield,
                            title = "No Statistical Anomalies Flagged",
                            description = "Outlier rules inspect extreme goal differences (>=5), high totals (>=7), negative intervals, and high exact-score clustering."
                        )
                    }
                } else {
                    items(filteredAnomalies, key = { it.anomalyId }) { anom ->
                        AnomalyCard(anomaly = anom)
                    }
                }
            }

            PatternWorkspaceTab.HISTORY -> {
                if (executionHistory.isEmpty()) {
                    item {
                        EmptyStatePanel(
                            icon = Icons.Outlined.History,
                            title = "No Analysis Executions Logged",
                            description = "Run a manual or scheduled analysis to view record eligibility counts, exclusion breakdowns, and durations."
                        )
                    }
                } else {
                    items(executionHistory, key = { it.executionId }) { run ->
                        ExecutionHistoryCard(run = run)
                    }
                }
            }
        }
    }

    inspectedPattern?.let { pat ->
        AlertDialog(
            onDismissRequest = { inspectedPattern = null },
            title = { Text(pat.patternName) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("ID: ${pat.patternId}", style = MaterialTheme.typography.labelSmall, color = OmegaTextMuted)
                    Text("Confidence: ${pat.confidenceClassification} · Dataset: ${pat.datasetVersion}", style = MaterialTheme.typography.labelMedium, color = OmegaCyan)
                    Text("Sample: ${pat.occurrencesCount} / ${pat.sampleSize} (${String.format(java.util.Locale.US, "%.2f", pat.frequencyPercentage)}%)", style = MaterialTheme.typography.bodySmall)
                    Text("Coverage: ${pat.sourceCoverage} | ${pat.verificationCoverage}", style = MaterialTheme.typography.bodySmall, color = OmegaTextSecondary)
                    HorizontalDivider(color = OmegaSurfaceOutline)
                    Text("Structured Evidence (${inspectedEvidence.size} rows):", style = MaterialTheme.typography.labelSmall, color = OmegaCyan)
                    inspectedEvidence.take(5).forEach { ev ->
                        Text("• [${ev.evidenceType}] ${ev.evidenceKey}: ${ev.evidenceValue}", style = MaterialTheme.typography.labelSmall, fontFamily = FontFamily.Monospace)
                    }
                    Text("Linked Pattern Observations: ${inspectedObs.size}", style = MaterialTheme.typography.labelSmall, color = OmegaSuccess)
                    Text("Config: ${pat.analysisConfigJson}", style = MaterialTheme.typography.labelSmall, fontFamily = FontFamily.Monospace, color = OmegaTextMuted)
                    Text("Limitations: ${pat.knownLimitations}", style = MaterialTheme.typography.labelSmall, color = OmegaWarning)
                }
            },
            confirmButton = {
                TextButton(onClick = { inspectedPattern = null }) { Text("Close") }
            }
        )
    }
}
