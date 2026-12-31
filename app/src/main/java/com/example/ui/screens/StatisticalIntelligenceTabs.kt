package com.example.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import com.example.data.local.BayesianAnalysisResultEntity
import com.example.data.local.MonteCarloSimulationEntity
import com.example.data.local.StatisticalAnalysisExecutionEntity
import com.example.data.local.StatisticalAnomalyResultEntity
import com.example.data.local.StatisticalDistributionEntity
import com.example.data.local.StatisticalResultSummaryEntity
import com.example.data.local.TemporalAnalysisResultEntity
import com.example.data.local.TransitionAnalysisResultEntity
import com.example.data.phase6.CrossPlatformStatComparison
import com.example.ui.components.OmegaCard
import com.example.ui.components.StatusBadge
import com.example.ui.components.formatTimestamp
import com.example.ui.theme.OmegaCobalt
import com.example.ui.theme.OmegaCyan
import com.example.ui.theme.OmegaError
import com.example.ui.theme.OmegaSuccess
import com.example.ui.theme.OmegaSurfaceOutline
import com.example.ui.theme.OmegaTextMuted
import com.example.ui.theme.OmegaTextSecondary
import com.example.ui.theme.OmegaWarning
import java.util.Locale
import org.json.JSONArray
import org.json.JSONObject

internal fun reliabilityColor(rating: String) = when (rating) {
    "HIGH_RELIABILITY" -> OmegaSuccess
    "MODERATE_RELIABILITY" -> OmegaCyan
    "LOW_RELIABILITY" -> OmegaWarning
    else -> OmegaError
}

private fun f2(v: Double) = String.format(Locale.US, "%.2f", v)
private fun f3(v: Double) = String.format(Locale.US, "%.3f", v)
private fun pct(v: Double) = String.format(Locale.US, "%.1f%%", v * 100.0)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun StatSummaryCard(summary: StatisticalResultSummaryEntity) {
    OmegaCard(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                "${summary.platformScope.uppercase()} · ${summary.categoryId}",
                style = MaterialTheme.typography.titleSmall,
                color = OmegaCyan
            )
            StatusBadge(summary.reliabilityRating, reliabilityColor(summary.reliabilityRating))
        }
        Spacer(modifier = Modifier.height(6.dp))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            StatusBadge("Eligible n=${summary.eligibleCount}", OmegaSuccess)
            StatusBadge("Excluded=${summary.excludedCount}", OmegaTextSecondary)
            StatusBadge("Missing=${f2(summary.missingDataRatePct)}%", OmegaWarning)
            StatusBadge("Dups=${summary.duplicateExcludedCount}", OmegaCobalt)
        }
        Spacer(modifier = Modifier.height(6.dp))
        Text("Rationale: ${summary.reliabilityRationale}", style = MaterialTheme.typography.bodySmall, color = OmegaTextSecondary)
        Text("Uncertainty: ${summary.uncertaintySummary}", style = MaterialTheme.typography.labelSmall, color = OmegaTextMuted)
        Text("Sources: ${summary.sourceCompositionJson}", style = MaterialTheme.typography.labelSmall, fontFamily = FontFamily.Monospace, color = OmegaTextMuted)
        Text("Limitations: ${summary.knownLimitations}", style = MaterialTheme.typography.labelSmall, color = OmegaWarning)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun StatDistributionCard(dist: StatisticalDistributionEntity) {
    val percentiles = runCatching { JSONObject(dist.percentilesJson) }.getOrNull()
    OmegaCard(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(dist.metricName.replace('_', ' '), style = MaterialTheme.typography.titleSmall)
                Text(
                    "${dist.platformScope.uppercase()} · ${dist.categoryId} · n=${dist.sampleSize}",
                    style = MaterialTheme.typography.labelSmall,
                    color = OmegaTextMuted
                )
            }
            StatusBadge(dist.reliabilityRating, reliabilityColor(dist.reliabilityRating))
        }
        Spacer(modifier = Modifier.height(8.dp))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text("Mean: ${f2(dist.meanValue)}", style = MaterialTheme.typography.bodySmall, fontFamily = FontFamily.Monospace, color = OmegaCyan)
            Text("Median: ${f2(dist.medianValue)}", style = MaterialTheme.typography.bodySmall, fontFamily = FontFamily.Monospace)
            Text("Mode: ${dist.modeLabel}", style = MaterialTheme.typography.bodySmall, fontFamily = FontFamily.Monospace)
            Text("SD: ${f2(dist.stdDevValue)}", style = MaterialTheme.typography.bodySmall, fontFamily = FontFamily.Monospace)
            Text("Var: ${f2(dist.varianceValue)}", style = MaterialTheme.typography.bodySmall, fontFamily = FontFamily.Monospace)
            Text("IQR: ${f2(dist.iqrValue)} (${f2(dist.q1Value)}–${f2(dist.q3Value)})", style = MaterialTheme.typography.bodySmall, fontFamily = FontFamily.Monospace)
            Text("Min/Max: ${f2(dist.minValue)} / ${f2(dist.maxValue)}", style = MaterialTheme.typography.bodySmall, fontFamily = FontFamily.Monospace)
        }
        percentiles?.let { p ->
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                "Percentiles: P10=${f2(p.optDouble("p10"))} · P25=${f2(p.optDouble("p25"))} · P50=${f2(p.optDouble("p50"))} · P75=${f2(p.optDouble("p75"))} · P90=${f2(p.optDouble("p90"))} · P95=${f2(p.optDouble("p95"))}",
                style = MaterialTheme.typography.labelSmall,
                fontFamily = FontFamily.Monospace,
                color = OmegaTextSecondary
            )
        }
        Spacer(modifier = Modifier.height(8.dp))
        DistributionBarChart(frequencyMapJson = dist.frequencyMapJson)
        Spacer(modifier = Modifier.height(6.dp))
        Text(dist.assumptionsNote, style = MaterialTheme.typography.labelSmall, color = OmegaTextMuted)
    }
}

@Composable
fun BayesianResultCard(item: BayesianAnalysisResultEntity) {
    val sensitivities = runCatching { JSONArray(item.sensitivityJson) }.getOrNull()
    OmegaCard(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text("${item.eventOutcomeKey.replace('_', ' ')} (${item.platformScope.uppercase()})", style = MaterialTheme.typography.titleSmall)
                Text("${item.categoryId} · Observed ${item.observedSuccesses}/${item.sampleSize} (${pct(item.observedFrequency)})", style = MaterialTheme.typography.labelSmall, color = OmegaTextSecondary)
            }
            StatusBadge(item.reliabilityRating, reliabilityColor(item.reliabilityRating))
        }
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            "Posterior Beta(${f2(item.posteriorAlpha)}, ${f2(item.posteriorBeta)}) · Mean: ${pct(item.posteriorMean)} ± ${pct(item.posteriorStdDev)} · 95% CI: [${pct(item.ci95Low)}, ${pct(item.ci95High)}]",
            style = MaterialTheme.typography.bodySmall,
            fontFamily = FontFamily.Monospace,
            color = OmegaCyan
        )
        Spacer(modifier = Modifier.height(6.dp))
        CredibleIntervalBar(
            observedFreq = item.observedFrequency,
            posteriorMean = item.posteriorMean,
            ciLow = item.ci95Low,
            ciHigh = item.ci95High
        )
        sensitivities?.let { arr ->
            Spacer(modifier = Modifier.height(6.dp))
            HorizontalDivider(color = OmegaSurfaceOutline)
            Spacer(modifier = Modifier.height(4.dp))
            Text("Prior Sensitivity Analysis:", style = MaterialTheme.typography.labelSmall, color = OmegaTextSecondary)
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                Text(
                    "• ${o.optString("priorLabel")}: post=${pct(o.optDouble("posteriorMean"))} [${pct(o.optDouble("ci95Low"))}–${pct(o.optDouble("ci95High"))}] (Δ=${f3(o.optDouble("deltaFromObserved"))})",
                    style = MaterialTheme.typography.labelSmall,
                    fontFamily = FontFamily.Monospace,
                    color = OmegaTextMuted
                )
            }
        }
        Spacer(modifier = Modifier.height(6.dp))
        Text(item.disclaimer, style = MaterialTheme.typography.labelSmall, color = OmegaWarning)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TemporalResultCard(item: TemporalAnalysisResultEntity) {
    val cpCount = runCatching { JSONArray(item.changePointsJson).length() }.getOrDefault(0)
    OmegaCard(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("${item.platformScope.uppercase()} · ${item.categoryId}", style = MaterialTheme.typography.titleSmall)
            StatusBadge(item.reliabilityRating, reliabilityColor(item.reliabilityRating))
        }
        Spacer(modifier = Modifier.height(6.dp))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            StatusBadge("n=${item.sampleSize}", OmegaCyan)
            StatusBadge("Window=${item.windowSize}", OmegaCobalt)
            StatusBadge("Slope=${f3(item.trendSlopePerEvent)}/evt", OmegaTextSecondary)
            StatusBadge("Volatility=${f2(item.volatilityStdDev)}", OmegaWarning)
            StatusBadge("ChangePts=$cpCount", if (cpCount > 0) OmegaError else OmegaSuccess)
        }
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            "Timestamp Basis: ${item.timestampBasis} (event=${item.eventTimeCount}, obsSub=${item.observationSubstituteCount})",
            style = MaterialTheme.typography.labelSmall,
            color = OmegaTextSecondary
        )
        Spacer(modifier = Modifier.height(8.dp))
        RollingAverageLineChart(rollingJson = item.rollingAveragesJson)
        Spacer(modifier = Modifier.height(6.dp))
        Text(item.leakageGuardNote, style = MaterialTheme.typography.labelSmall, color = OmegaSuccess)
    }
}

@Composable
fun TransitionResultCard(item: TransitionAnalysisResultEntity) {
    OmegaCard(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text("${item.transitionDomain.replace('_', ' ')} (${item.platformScope.uppercase()})", style = MaterialTheme.typography.titleSmall)
                Text("${item.categoryId} · transitions=${item.transitionCount}", style = MaterialTheme.typography.labelSmall, color = OmegaTextSecondary)
            }
            StatusBadge(item.reliabilityRating, reliabilityColor(item.reliabilityRating))
        }
        Spacer(modifier = Modifier.height(8.dp))
        TransitionMatrixGrid(
            stateLabelsJson = item.stateLabelsJson,
            probabilityMatrixJson = item.probabilityMatrixJson,
            countsMatrixJson = item.countsMatrixJson
        )
        Spacer(modifier = Modifier.height(6.dp))
        item.splitHalfStabilityTv?.let { tv ->
            Text("Split-half Stability (avg TV distance): ${f3(tv)} (0 = identical halves)", style = MaterialTheme.typography.labelSmall, color = OmegaCyan)
        }
        item.markovStationaryJson?.let { stat ->
            Text("Descriptive Markov Stationary Vector: $stat", style = MaterialTheme.typography.labelSmall, fontFamily = FontFamily.Monospace, color = OmegaTextSecondary)
        } ?: Text("Markov stationary vector suppressed (requires >=20 transitions and ergodic rows).", style = MaterialTheme.typography.labelSmall, color = OmegaTextMuted)
        Spacer(modifier = Modifier.height(4.dp))
        Text(item.nonPredictiveDisclaimer, style = MaterialTheme.typography.labelSmall, color = OmegaWarning)
    }
}

@Composable
fun StatAnomalyCard(item: StatisticalAnomalyResultEntity) {
    val sevColor = when (item.severity) {
        "SIGNIFICANT" -> OmegaError
        "MODERATE" -> OmegaWarning
        else -> OmegaCyan
    }
    OmegaCard(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("${item.detectionMethod} · ${item.metricName}", style = MaterialTheme.typography.titleSmall)
            StatusBadge(item.severity, sevColor)
        }
        Spacer(modifier = Modifier.height(4.dp))
        Text("Scope: ${item.platformScope.uppercase()} / ${item.categoryId} · n=${item.sampleSize}", style = MaterialTheme.typography.labelSmall, color = OmegaTextMuted)
        Text("Baseline: ${item.baselineDescription}", style = MaterialTheme.typography.bodySmall, color = OmegaTextSecondary)
        Text("Observed: ${item.observedValue}", style = MaterialTheme.typography.bodySmall, fontFamily = FontFamily.Monospace, color = OmegaCyan)
        Text("Threshold: ${item.thresholdDescription} (stat=${f3(item.statisticValue)})", style = MaterialTheme.typography.labelSmall, fontFamily = FontFamily.Monospace)
        Spacer(modifier = Modifier.height(4.dp))
        Text(item.limitationNote, style = MaterialTheme.typography.labelSmall, color = OmegaWarning)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CrossStatComparisonCard(cmp: CrossPlatformStatComparison) {
    OmegaCard(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("${cmp.labelA.uppercase()} vs ${cmp.labelB.uppercase()}", style = MaterialTheme.typography.titleSmall)
            StatusBadge(
                if (cmp.isComparable) "COMPARABLE" else "INSUFFICIENT",
                if (cmp.isComparable) OmegaSuccess else OmegaWarning
            )
        }
        Text("${cmp.comparisonType} · context=${cmp.scopeContext}", style = MaterialTheme.typography.labelSmall, color = OmegaTextMuted)
        Spacer(modifier = Modifier.height(6.dp))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text("nA=${cmp.sampleSizeA}, nB=${cmp.sampleSizeB}", style = MaterialTheme.typography.bodySmall, fontFamily = FontFamily.Monospace)
            Text("MeanA=${f2(cmp.meanGoalsA)}, MeanB=${f2(cmp.meanGoalsB)} (Δ=${f2(cmp.meanGoalsDiff)})", style = MaterialTheme.typography.bodySmall, fontFamily = FontFamily.Monospace, color = OmegaCyan)
            Text("ΔDraw=${f2(cmp.drawRateDiffPct)}%", style = MaterialTheme.typography.bodySmall, fontFamily = FontFamily.Monospace)
            Text("Outcome JSD=${f3(cmp.outcomeJsd)}", style = MaterialTheme.typography.bodySmall, fontFamily = FontFamily.Monospace, color = OmegaCobalt)
            Text("Goals JSD=${f3(cmp.goalDistJsd)}", style = MaterialTheme.typography.bodySmall, fontFamily = FontFamily.Monospace, color = OmegaCobalt)
        }
        cmp.warningMessage?.let { warn ->
            Spacer(modifier = Modifier.height(4.dp))
            Text(warn, style = MaterialTheme.typography.labelSmall, color = OmegaWarning)
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MonteCarloCard(sim: MonteCarloSimulationEntity) {
    val outcomes = runCatching { JSONObject(sim.outcomeComparisonJson) }.getOrNull()
    OmegaCard(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("SIMULATED · Seed ${sim.randomSeed}", style = MaterialTheme.typography.titleSmall, color = OmegaWarning)
            StatusBadge(sim.simulationLabel, OmegaWarning)
        }
        Text(
            "${sim.platformScope.uppercase()} / ${sim.categoryId} · trials=${sim.simulationCount} · observed n=${sim.observedSampleSize} · hash=${sim.datasetFingerprint.take(10)}",
            style = MaterialTheme.typography.labelSmall,
            fontFamily = FontFamily.Monospace,
            color = OmegaTextMuted
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            "Observed Mean Goals: ${f2(sim.observedMeanTotalGoals)} | Simulated Mean: ${f2(sim.simulatedMeanTotalGoals)} (SD ${f2(sim.simulatedStdDevGoals)}) · 95% CI: [${f2(sim.meanGoalsCi95Low)}, ${f2(sim.meanGoalsCi95High)}]",
            style = MaterialTheme.typography.bodySmall,
            fontFamily = FontFamily.Monospace,
            color = OmegaCyan
        )
        outcomes?.let { root ->
            Spacer(modifier = Modifier.height(4.dp))
            listOf("HOME_WIN", "DRAW", "AWAY_WIN", "OVER_2_5").forEach { key ->
                val node = root.optJSONObject(key) ?: return@forEach
                Text(
                    "• $key: obs=${f2(node.optDouble("observedPct"))}% · sim=${f2(node.optDouble("simulatedMeanPct"))}% [${f2(node.optDouble("ci95LowPct"))}–${f2(node.optDouble("ci95HighPct"))}%]",
                    style = MaterialTheme.typography.labelSmall,
                    fontFamily = FontFamily.Monospace,
                    color = OmegaTextSecondary
                )
            }
        }
        Spacer(modifier = Modifier.height(4.dp))
        Text(sim.disclaimer, style = MaterialTheme.typography.labelSmall, color = OmegaWarning)
    }
}

@Composable
fun StatExecutionCard(
    run: StatisticalAnalysisExecutionEntity,
    onInspectConfig: () -> Unit
) {
    OmegaCard(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("${run.scopeType} · ${run.executionStatus}", style = MaterialTheme.typography.titleSmall)
            StatusBadge(run.reliabilityRating, reliabilityColor(run.reliabilityRating))
        }
        Text(
            "${formatTimestamp(run.startedAtMs)} · ${run.durationMs}ms · actor=${run.actorRole}",
            style = MaterialTheme.typography.labelSmall,
            color = OmegaTextMuted
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            "Examined=${run.recordsExamined} | Eligible=${run.recordsEligible} | Excluded=${run.recordsExcluded}",
            style = MaterialTheme.typography.bodySmall,
            color = OmegaCyan
        )
        Text(
            "Dist=${run.distributionsComputed} · Bayes=${run.bayesianResultsComputed} · Temp=${run.temporalResultsComputed} · Trans=${run.transitionResultsComputed} · Anom=${run.anomaliesFlagged}",
            style = MaterialTheme.typography.labelSmall,
            fontFamily = FontFamily.Monospace,
            color = OmegaTextSecondary
        )
        Text("Exclusions: ${run.exclusionBreakdownJson}", style = MaterialTheme.typography.labelSmall, fontFamily = FontFamily.Monospace, color = OmegaTextMuted)
        run.errorMessage?.let { err ->
            Text("Error: $err", style = MaterialTheme.typography.labelSmall, color = OmegaError)
        }
        TextButton(onClick = onInspectConfig) {
            Text("Inspect Provenance & Config")
        }
    }
}
