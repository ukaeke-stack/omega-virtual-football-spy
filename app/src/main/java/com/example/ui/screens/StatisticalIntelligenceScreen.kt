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
import androidx.compose.material.icons.outlined.CompareArrows
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Science
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.ShowChart
import androidx.compose.material.icons.outlined.Timeline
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
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import com.example.data.local.BayesianAnalysisResultEntity
import com.example.data.local.MonteCarloSimulationEntity
import com.example.data.local.StatisticalAnalysisConfigEntity
import com.example.data.local.StatisticalAnalysisExecutionEntity
import com.example.data.local.StatisticalAnomalyResultEntity
import com.example.data.local.StatisticalDistributionEntity
import com.example.data.local.StatisticalResultSummaryEntity
import com.example.data.local.TemporalAnalysisResultEntity
import com.example.data.local.TransitionAnalysisResultEntity
import com.example.data.model.UserRole
import com.example.data.model.VirtualCategory
import com.example.data.phase6.CrossPlatformStatComparison
import com.example.data.phase6.StatisticalConfig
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

private enum class StatisticalWorkspaceTab(val label: String) {
    OVERVIEW("Overview"),
    DISTRIBUTIONS("Distribution"),
    BAYESIAN("Bayesian"),
    TEMPORAL("Temporal"),
    TRANSITIONS("Transitions"),
    ANOMALIES("Anomalies"),
    CROSS_PLATFORM("Cross-Platform"),
    MONTE_CARLO("Monte Carlo Lab"),
    HISTORY("History")
}

private enum class StatDateWindow(val label: String, val durationMs: Long?) {
    ALL_TIME("All Time", null),
    LAST_7D("Last 7d", 7L * 24 * 60 * 60 * 1000L),
    LAST_30D("Last 30d", 30L * 24 * 60 * 60 * 1000L),
    LAST_90D("Last 90d", 90L * 24 * 60 * 60 * 1000L)
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun StatisticalIntelligenceScreen(
    configs: List<StatisticalAnalysisConfigEntity>,
    executions: List<StatisticalAnalysisExecutionEntity>,
    summaries: List<StatisticalResultSummaryEntity>,
    distributions: List<StatisticalDistributionEntity>,
    bayesianResults: List<BayesianAnalysisResultEntity>,
    temporalResults: List<TemporalAnalysisResultEntity>,
    transitionResults: List<TransitionAnalysisResultEntity>,
    anomalies: List<StatisticalAnomalyResultEntity>,
    monteCarloRuns: List<MonteCarloSimulationEntity>,
    isRunning: Boolean,
    currentUserRole: UserRole,
    onRunAnalysis: suspend (String?, String?, Long?, Long?, StatisticalConfig?) -> Result<StatisticalAnalysisExecutionEntity>,
    onRunMonteCarlo: suspend (String?, String?, Long, Int) -> Result<MonteCarloSimulationEntity>,
    onComputeCrossComparisons: suspend (String?, String?) -> List<CrossPlatformStatComparison>,
    onShowBanner: (String) -> Unit
) {
    var selectedTab by remember { mutableStateOf(StatisticalWorkspaceTab.OVERVIEW) }
    var selectedPlatform by remember { mutableStateOf("ALL") }
    var selectedCategory by remember { mutableStateOf("ALL") }
    var selectedWindow by remember { mutableStateOf(StatDateWindow.ALL_TIME) }
    var selectedPriorIndex by remember { mutableIntStateOf(1) } // Uniform Beta(1,1)
    var mcSeedInput by remember { mutableStateOf("202606") }
    var mcTrials by remember { mutableIntStateOf(1000) }
    var crossComparisons by remember { mutableStateOf<List<CrossPlatformStatComparison>>(emptyList()) }
    var inspectedConfig by remember { mutableStateOf<StatisticalAnalysisConfigEntity?>(null) }

    val canExecute = currentUserRole.canOperateObservations()
    val scope = rememberCoroutineScope()

    LaunchedEffect(selectedTab, selectedPlatform, selectedCategory, executions.size) {
        if (selectedTab == StatisticalWorkspaceTab.CROSS_PLATFORM) {
            crossComparisons = onComputeCrossComparisons(
                selectedPlatform.takeIf { it != "ALL" },
                selectedCategory.takeIf { it != "ALL" }
            )
        }
    }

    val filteredSummaries = remember(summaries, selectedPlatform, selectedCategory) {
        summaries.filter { (selectedPlatform == "ALL" || it.platformScope == selectedPlatform) && (selectedCategory == "ALL" || it.categoryId == selectedCategory) }
    }
    val filteredDistributions = remember(distributions, selectedPlatform, selectedCategory) {
        distributions.filter { (selectedPlatform == "ALL" || it.platformScope == selectedPlatform) && (selectedCategory == "ALL" || it.categoryId == selectedCategory) }
    }
    val filteredBayesian = remember(bayesianResults, selectedPlatform, selectedCategory) {
        bayesianResults.filter { (selectedPlatform == "ALL" || it.platformScope == selectedPlatform) && (selectedCategory == "ALL" || it.categoryId == selectedCategory) }
    }
    val filteredTemporal = remember(temporalResults, selectedPlatform, selectedCategory) {
        temporalResults.filter { (selectedPlatform == "ALL" || it.platformScope == selectedPlatform) && (selectedCategory == "ALL" || it.categoryId == selectedCategory) }
    }
    val filteredTransitions = remember(transitionResults, selectedPlatform, selectedCategory) {
        transitionResults.filter { (selectedPlatform == "ALL" || it.platformScope == selectedPlatform) && (selectedCategory == "ALL" || it.categoryId == selectedCategory) }
    }
    val filteredAnomalies = remember(anomalies, selectedPlatform, selectedCategory) {
        anomalies.filter { (selectedPlatform == "ALL" || it.platformScope.contains(selectedPlatform)) && (selectedCategory == "ALL" || it.categoryId == selectedCategory) }
    }
    val filteredMc = remember(monteCarloRuns, selectedPlatform, selectedCategory) {
        monteCarloRuns.filter { (selectedPlatform == "ALL" || it.platformScope == selectedPlatform) && (selectedCategory == "ALL" || it.categoryId == selectedCategory) }
    }

    val latestRun = executions.firstOrNull { it.executionStatus == "COMPLETED" }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("statistical_intelligence_list"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            SectionHeader(
                title = "Advanced Statistical Intelligence",
                subtitle = "Distributions, Bayesian credible intervals, backward-looking temporal series, transition matrices, statistical anomalies, cross-platform divergence, and seeded bootstrap simulations. Strictly descriptive — never predictive."
            )
        }

        item {
            OmegaCard(modifier = Modifier.fillMaxWidth(), containerColor = OmegaSurfaceElevated) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Statistical Control Deck", style = MaterialTheme.typography.labelMedium, color = OmegaCyan)
                    if (isRunning) {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp), color = OmegaCyan, strokeWidth = 2.dp)
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    StatusBadge("Runs: ${executions.size}", OmegaCyan)
                    StatusBadge("Reliability: ${latestRun?.reliabilityRating ?: "INSUFFICIENT_DATA"}", reliabilityColor(latestRun?.reliabilityRating ?: "INSUFFICIENT_DATA"))
                    StatusBadge("Dist: ${distributions.size}", OmegaCobalt)
                    StatusBadge("Bayes: ${bayesianResults.size}", OmegaSuccess)
                    StatusBadge("Anom: ${anomalies.size}", if (anomalies.isNotEmpty()) OmegaError else OmegaTextSecondary)
                    StatusBadge("MC Sim: ${monteCarloRuns.size}", OmegaWarning)
                }
                Spacer(modifier = Modifier.height(10.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        enabled = !isRunning && canExecute,
                        onClick = {
                            scope.launch {
                                val prior = StatisticalConfig.STANDARD_PRIORS[selectedPriorIndex]
                                val now = System.currentTimeMillis()
                                val startMs = selectedWindow.durationMs?.let { now - it }
                                val cfg = StatisticalConfig(
                                    priorLabel = prior.label,
                                    priorAlpha = prior.alpha,
                                    priorBeta = prior.beta
                                )
                                onRunAnalysis(
                                    selectedPlatform.takeIf { it != "ALL" },
                                    selectedCategory.takeIf { it != "ALL" },
                                    startMs,
                                    if (startMs != null) now else null,
                                    cfg
                                ).onSuccess {
                                    onShowBanner("Statistical analysis complete: eligible=${it.recordsEligible}, reliability=${it.reliabilityRating} (${it.durationMs}ms).")
                                }.onFailure {
                                    onShowBanner("Analysis error: ${it.message}")
                                }
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = OmegaCyan, contentColor = OmegaNavyBackground),
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("run_statistical_analysis_button")
                    ) {
                        Icon(Icons.Outlined.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Run Statistical Analysis")
                    }
                    if (!canExecute) {
                        StatusBadge("Read-Only: View Only", OmegaWarning)
                    }
                }
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    "Reliability thresholds: <10 INSUFFICIENT_DATA · 10–29 LOW · 30–99 MODERATE · 100+ (>=95% verified, <=5% missing) HIGH.",
                    style = MaterialTheme.typography.labelSmall,
                    color = OmegaTextMuted
                )
            }
        }

        item {
            OmegaCard(modifier = Modifier.fillMaxWidth()) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    StatisticalWorkspaceTab.entries.forEach { tab ->
                        FilterChip(
                            selected = selectedTab == tab,
                            onClick = { selectedTab = tab },
                            label = { Text(tab.label) },
                            modifier = Modifier.testTag("stat_tab_${tab.name.lowercase()}")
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
                            label = { Text(cat.shortName) }
                        )
                    }
                }
                Spacer(modifier = Modifier.height(4.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    StatDateWindow.entries.forEach { win ->
                        FilterChip(
                            selected = selectedWindow == win,
                            onClick = { selectedWindow = win },
                            label = { Text(win.label) }
                        )
                    }
                }
            }
        }

        when (selectedTab) {
            StatisticalWorkspaceTab.OVERVIEW -> {
                if (filteredSummaries.isEmpty()) {
                    item {
                        EmptyStatePanel(
                            icon = Icons.Outlined.Analytics,
                            title = "No Statistical Runs Yet",
                            description = "Tap 'Run Statistical Analysis' to evaluate verified final matches in the Historical Vault with full reliability and exclusion accounting."
                        )
                    }
                } else {
                    items(filteredSummaries, key = { it.summaryId }) { summary ->
                        StatSummaryCard(summary = summary)
                    }
                }
            }

            StatisticalWorkspaceTab.DISTRIBUTIONS -> {
                if (filteredDistributions.isEmpty()) {
                    item {
                        EmptyStatePanel(
                            icon = Icons.Outlined.ShowChart,
                            title = "No Distribution Measurements",
                            description = "Mean, median, mode, variance, SD, IQR, percentiles, and histograms are calculated per platform and category."
                        )
                    }
                } else {
                    items(filteredDistributions, key = { it.distributionId }) { dist ->
                        StatDistributionCard(dist = dist)
                    }
                }
            }

            StatisticalWorkspaceTab.BAYESIAN -> {
                item {
                    OmegaCard(modifier = Modifier.fillMaxWidth()) {
                        Text("Bayesian Conjugate Beta Prior Configuration", style = MaterialTheme.typography.labelMedium, color = OmegaCyan)
                        Spacer(modifier = Modifier.height(6.dp))
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            StatisticalConfig.STANDARD_PRIORS.forEachIndexed { idx, prior ->
                                FilterChip(
                                    selected = selectedPriorIndex == idx,
                                    onClick = { selectedPriorIndex = idx },
                                    label = { Text(prior.label) }
                                )
                            }
                        }
                        Text(
                            StatisticalConfig.STANDARD_PRIORS[selectedPriorIndex].description + " — applied on next Run Statistical Analysis.",
                            style = MaterialTheme.typography.labelSmall,
                            color = OmegaTextMuted
                        )
                    }
                }
                if (filteredBayesian.isEmpty()) {
                    item {
                        EmptyStatePanel(
                            icon = Icons.Outlined.Science,
                            title = "No Bayesian Posteriors Yet",
                            description = "Run analysis to compute Beta-Binomial posterior means, 95% credible intervals, and multi-prior sensitivity tables."
                        )
                    }
                } else {
                    items(filteredBayesian, key = { it.bayesianId }) { item ->
                        BayesianResultCard(item = item)
                    }
                }
            }

            StatisticalWorkspaceTab.TEMPORAL -> {
                if (filteredTemporal.isEmpty()) {
                    item {
                        EmptyStatePanel(
                            icon = Icons.Outlined.Timeline,
                            title = "No Temporal Intelligence Data",
                            description = "Run analysis to compute strictly backward-looking rolling averages, OLS trend slopes, volatility, and change points."
                        )
                    }
                } else {
                    items(filteredTemporal, key = { it.temporalId }) { item ->
                        TemporalResultCard(item = item)
                    }
                }
            }

            StatisticalWorkspaceTab.TRANSITIONS -> {
                if (filteredTransitions.isEmpty()) {
                    item {
                        EmptyStatePanel(
                            icon = Icons.Outlined.Timeline,
                            title = "No Transition Matrices Yet",
                            description = "Requires at least 2 chronological verified final events within the same platform and category."
                        )
                    }
                } else {
                    items(filteredTransitions, key = { it.transitionId }) { item ->
                        TransitionResultCard(item = item)
                    }
                }
            }

            StatisticalWorkspaceTab.ANOMALIES -> {
                if (filteredAnomalies.isEmpty()) {
                    item {
                        EmptyStatePanel(
                            icon = Icons.Outlined.Shield,
                            title = "No Statistical Anomalies Flagged",
                            description = "Explainable anomaly checks evaluate Z-score, Tukey IQR, chi-square deviation, frequency spikes, temporal shifts, and cross-platform JSD."
                        )
                    }
                } else {
                    items(filteredAnomalies, key = { it.statAnomalyId }) { item ->
                        StatAnomalyCard(item = item)
                    }
                }
            }

            StatisticalWorkspaceTab.CROSS_PLATFORM -> {
                if (crossComparisons.isEmpty()) {
                    item {
                        EmptyStatePanel(
                            icon = Icons.Outlined.CompareArrows,
                            title = "No Comparable Datasets Available",
                            description = "Cross-platform and category comparisons require verified final records in at least two platforms or categories. Datasets are never merged."
                        )
                    }
                } else {
                    items(crossComparisons) { cmp ->
                        CrossStatComparisonCard(cmp = cmp)
                    }
                }
            }

            StatisticalWorkspaceTab.MONTE_CARLO -> {
                item {
                    OmegaCard(modifier = Modifier.fillMaxWidth()) {
                        Text("Monte Carlo Bootstrap Laboratory (SIMULATED ONLY)", style = MaterialTheme.typography.titleSmall, color = OmegaWarning)
                        Text(
                            "Reproducible seeded resampling of observed historical scorelines to inspect sampling uncertainty. Never produces future match predictions.",
                            style = MaterialTheme.typography.labelSmall,
                            color = OmegaTextSecondary
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        OutlinedTextField(
                            value = mcSeedInput,
                            onValueChange = { mcSeedInput = it.filter { ch -> ch.isDigit() || ch == '-' } },
                            label = { Text("Random Seed (Long)") },
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("monte_carlo_seed_input")
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            listOf(500, 1000, 5000, 10000).forEach { count ->
                                FilterChip(
                                    selected = mcTrials == count,
                                    onClick = { mcTrials = count },
                                    label = { Text("$count trials") }
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        OutlinedButton(
                            enabled = !isRunning && canExecute,
                            border = BorderStroke(1.dp, OmegaWarning),
                            onClick = {
                                scope.launch {
                                    val seed = mcSeedInput.toLongOrNull() ?: 202606L
                                    onRunMonteCarlo(
                                        selectedPlatform.takeIf { it != "ALL" },
                                        selectedCategory.takeIf { it != "ALL" },
                                        seed,
                                        mcTrials
                                    ).onSuccess {
                                        onShowBanner("Monte Carlo complete (SIMULATED): seed=${it.randomSeed}, trials=${it.simulationCount}, mean=${it.simulatedMeanTotalGoals}.")
                                    }.onFailure {
                                        onShowBanner("Simulation error: ${it.message}")
                                    }
                                }
                            },
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("run_monte_carlo_button")
                        ) {
                            Icon(Icons.Outlined.Science, contentDescription = null, modifier = Modifier.size(16.dp), tint = OmegaWarning)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Run Bootstrap Simulation", color = OmegaWarning)
                        }
                    }
                }
                if (filteredMc.isEmpty()) {
                    item {
                        EmptyStatePanel(
                            icon = Icons.Outlined.Science,
                            title = "No Simulations Executed",
                            description = "Requires at least 5 eligible verified final matches in the Historical Vault."
                        )
                    }
                } else {
                    items(filteredMc, key = { it.simulationId }) { sim ->
                        MonteCarloCard(sim = sim)
                    }
                }
            }

            StatisticalWorkspaceTab.HISTORY -> {
                if (executions.isEmpty()) {
                    item {
                        EmptyStatePanel(
                            icon = Icons.Outlined.History,
                            title = "No Analysis Executions Logged",
                            description = "Every statistical run creates an immutable execution record with configuration hash, dataset SHA-256 fingerprint, and exclusion counts."
                        )
                    }
                } else {
                    items(executions, key = { it.executionId }) { run ->
                        StatExecutionCard(
                            run = run,
                            onInspectConfig = {
                                inspectedConfig = configs.firstOrNull { it.configId == run.configId }
                            }
                        )
                    }
                }
            }
        }
    }

    inspectedConfig?.let { cfg ->
        AlertDialog(
            onDismissRequest = { inspectedConfig = null },
            title = { Text("Provenance & Configuration") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Config ID: ${cfg.configId}", style = MaterialTheme.typography.labelSmall, fontFamily = FontFamily.Monospace, color = OmegaCyan)
                    Text("Version: ${cfg.configVersion}", style = MaterialTheme.typography.bodySmall)
                    Text("Dataset SHA-256: ${cfg.datasetFingerprint}", style = MaterialTheme.typography.labelSmall, fontFamily = FontFamily.Monospace, color = OmegaSuccess)
                    HorizontalDivider(color = OmegaSurfaceOutline)
                    Text("Prior: ${cfg.priorLabel} Beta(${cfg.priorAlpha}, ${cfg.priorBeta})", style = MaterialTheme.typography.bodySmall)
                    Text("Rolling Window: ${cfg.rollingWindowSize} · Z-Threshold: ${cfg.zScoreThreshold} · IQR×${cfg.iqrMultiplier}", style = MaterialTheme.typography.bodySmall)
                    Text("Reliability Thresholds: Low=${cfg.minLowReliabilitySample}, Mod=${cfg.minModerateReliabilitySample}, High=${cfg.minHighReliabilitySample}", style = MaterialTheme.typography.labelSmall, color = OmegaTextSecondary)
                    Text(cfg.fullConfigJson, style = MaterialTheme.typography.labelSmall, fontFamily = FontFamily.Monospace, color = OmegaTextMuted)
                }
            },
            confirmButton = {
                TextButton(onClick = { inspectedConfig = null }) { Text("Close") }
            }
        )
    }
}
