package com.example.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Analytics
import androidx.compose.material.icons.outlined.CompareArrows
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.SportsSoccer
import androidx.compose.material.icons.outlined.Timeline
import androidx.compose.material.icons.outlined.Warning
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.local.AnalysisExecutionHistoryEntity
import com.example.data.local.AnomalyRecordEntity
import com.example.data.local.HeadToHeadSummaryEntity
import com.example.data.local.PatternDiscoveryEntity
import com.example.data.local.SequenceDiscoveryEntity
import com.example.data.local.TeamIntelligenceProfileEntity
import com.example.data.phase5.ScoreDistributionAnalysis
import com.example.ui.components.EmptyStatePanel
import com.example.ui.components.OmegaCard
import com.example.ui.components.StatusBadge
import com.example.ui.components.formatTimestamp
import com.example.ui.theme.OmegaCobalt
import com.example.ui.theme.OmegaCyan
import com.example.ui.theme.OmegaError
import com.example.ui.theme.OmegaSuccess
import com.example.ui.theme.OmegaSurfaceElevated
import com.example.ui.theme.OmegaSurfaceOutline
import com.example.ui.theme.OmegaTextMuted
import com.example.ui.theme.OmegaTextSecondary
import com.example.ui.theme.OmegaWarning
import java.util.Locale

internal fun confidenceColor(conf: String) = when (conf) {
    "HIGH" -> OmegaSuccess
    "MODERATE" -> OmegaCyan
    "LOW" -> OmegaWarning
    else -> OmegaTextMuted
}

@Composable
internal fun PatternDiscoveryCard(
    pattern: PatternDiscoveryEntity,
    onInspectEvidence: () -> Unit
) {
    OmegaCard(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            StatusBadge(text = pattern.patternCategory, color = OmegaCobalt)
            StatusBadge(text = pattern.confidenceClassification, color = confidenceColor(pattern.confidenceClassification))
        }
        Spacer(modifier = Modifier.height(6.dp))
        Text(pattern.patternName, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = "Rate: ${String.format(Locale.US, "%.1f", pattern.frequencyPercentage)}% (${pattern.occurrencesCount} of ${pattern.sampleSize} events)",
            style = MaterialTheme.typography.bodyMedium,
            color = OmegaCyan
        )
        Text(
            text = "Platform: ${pattern.platformScope.uppercase()} · Category: ${pattern.categoryId} · Discovered: ${formatTimestamp(pattern.discoveredAtMs)}",
            style = MaterialTheme.typography.labelSmall,
            color = OmegaTextSecondary
        )
        Text(
            text = "Limits: ${pattern.knownLimitations}",
            style = MaterialTheme.typography.labelSmall,
            color = OmegaTextMuted
        )
        Spacer(modifier = Modifier.height(4.dp))
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
            TextButton(
                onClick = onInspectEvidence,
                modifier = Modifier.testTag("inspect_pattern_${pattern.patternId}")
            ) {
                Text("Inspect Evidence")
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ScoreDistributionPanel(distribution: ScoreDistributionAnalysis?) {
    if (distribution == null || distribution.totalMatches == 0) {
        EmptyStatePanel(
            icon = Icons.Outlined.Analytics,
            title = "No Eligible Score Records",
            description = "Archive verified completed matches with scores into the Historical Vault to calculate exact scoreline distributions."
        )
        return
    }
    OmegaCard(modifier = Modifier.fillMaxWidth(), containerColor = OmegaSurfaceElevated) {
        Text(
            text = "Score Distribution (${distribution.platformScope.uppercase()} · ${distribution.categoryId})",
            style = MaterialTheme.typography.titleMedium,
            color = OmegaCyan
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = "Sample Size: N = ${distribution.totalMatches} unique verified matches (descriptive only)",
            style = MaterialTheme.typography.labelSmall,
            color = OmegaTextSecondary
        )
        Spacer(modifier = Modifier.height(10.dp))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            StatusBadge("Home Wins: ${distribution.homeWinsCount}/${distribution.totalMatches} (${String.format(Locale.US, "%.1f", distribution.homeWinPercentage)}%)", OmegaSuccess)
            StatusBadge("Draws: ${distribution.drawsCount}/${distribution.totalMatches} (${String.format(Locale.US, "%.1f", distribution.drawPercentage)}%)", OmegaWarning)
            StatusBadge("Away Wins: ${distribution.awayWinsCount}/${distribution.totalMatches} (${String.format(Locale.US, "%.1f", distribution.awayWinPercentage)}%)", OmegaCobalt)
            StatusBadge("Over 2.5: ${distribution.over25Count}/${distribution.totalMatches} (${String.format(Locale.US, "%.1f", distribution.over25Percentage)}%)", OmegaCyan)
            StatusBadge("Under 2.5: ${distribution.under25Count}/${distribution.totalMatches} (${String.format(Locale.US, "%.1f", distribution.under25Percentage)}%)", OmegaTextSecondary)
        }
        Spacer(modifier = Modifier.height(10.dp))
        HorizontalDivider(color = OmegaSurfaceOutline)
        Spacer(modifier = Modifier.height(8.dp))
        Text("Most Frequent Exact Scorelines", style = MaterialTheme.typography.labelMedium, color = OmegaCyan)
        Spacer(modifier = Modifier.height(6.dp))
        distribution.exactScoreCounts.entries.sortedByDescending { it.value }.take(12).forEach { (score, count) ->
            val pct = distribution.exactScorePercentages[score] ?: 0.0
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text("Scoreline $score", style = MaterialTheme.typography.bodySmall, fontFamily = FontFamily.Monospace)
                Text(
                    "$count / ${distribution.totalMatches} (${String.format(Locale.US, "%.1f", pct)}%)",
                    style = MaterialTheme.typography.bodySmall,
                    color = OmegaSuccess
                )
            }
        }
        Spacer(modifier = Modifier.height(10.dp))
        HorizontalDivider(color = OmegaSurfaceOutline)
        Spacer(modifier = Modifier.height(8.dp))
        Text("Total Goals Distribution", style = MaterialTheme.typography.labelMedium, color = OmegaCyan)
        distribution.totalGoalsDistribution.entries.sortedBy { it.key }.forEach { (goals, count) ->
            val pct = (count.toDouble() / distribution.totalMatches) * 100.0
            Text(
                "$goals total goals: $count / ${distribution.totalMatches} (${String.format(Locale.US, "%.1f", pct)}%)",
                style = MaterialTheme.typography.bodySmall,
                color = OmegaTextSecondary
            )
        }
    }
}

@Composable
internal fun TeamProfileCard(profile: TeamIntelligenceProfileEntity) {
    OmegaCard(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(profile.teamDisplayName, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            StatusBadge(profile.reliabilityRating, confidenceColor(profile.reliabilityRating))
        }
        Text(
            text = "${profile.platformId.uppercase()} · ${profile.categoryId} · Normalized: ${profile.teamNormalized}",
            style = MaterialTheme.typography.labelSmall,
            color = OmegaCyan
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = "Matches: ${profile.totalEventsRecorded} (H: ${profile.homeAppearances}, A: ${profile.awayAppearances}) · W/D/L: ${profile.wins}/${profile.draws}/${profile.losses}",
            style = MaterialTheme.typography.bodySmall
        )
        Text(
            text = "Goals: ${profile.goalsScored} scored (avg ${String.format(Locale.US, "%.2f", profile.averageGoalsScored)}) · ${profile.goalsConceded} conceded (avg ${String.format(Locale.US, "%.2f", profile.averageGoalsConceded)})",
            style = MaterialTheme.typography.bodySmall,
            color = OmegaTextSecondary
        )
        Text(
            text = "Scoring Freq: ${String.format(Locale.US, "%.1f", profile.scoringFrequencyPercentage)}% · Conceding Freq: ${String.format(Locale.US, "%.1f", profile.concedingFrequencyPercentage)}% (N=${profile.totalEventsRecorded})",
            style = MaterialTheme.typography.labelSmall,
            color = OmegaSuccess
        )
        Text(
            text = "Recent: ${profile.recentResultsJson}",
            style = MaterialTheme.typography.labelSmall,
            color = OmegaTextMuted
        )
    }
}

@Composable
internal fun HeadToHeadCard(summary: HeadToHeadSummaryEntity) {
    OmegaCard(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Icon(Icons.Outlined.SportsSoccer, contentDescription = null, tint = OmegaCyan, modifier = Modifier.size(16.dp))
                Text("${summary.teamANormalized} vs ${summary.teamBNormalized}", style = MaterialTheme.typography.titleMedium)
            }
            StatusBadge("N=${summary.totalMeetings}", OmegaCobalt)
        }
        Spacer(modifier = Modifier.height(4.dp))
        Text("${summary.platformId.uppercase()} · ${summary.categoryId}", style = MaterialTheme.typography.labelSmall, color = OmegaCyan)
        Text(
            text = "${summary.teamANormalized} Wins: ${summary.teamAWins} · Draws: ${summary.draws} · ${summary.teamBNormalized} Wins: ${summary.teamBWins}",
            style = MaterialTheme.typography.bodySmall
        )
        Text(
            text = "Goals: ${summary.teamAGoals} - ${summary.teamBGoals} · Coverage: ${summary.observationCoverage}",
            style = MaterialTheme.typography.bodySmall,
            color = OmegaTextSecondary
        )
        Text(
            text = "Common Scorelines: ${summary.commonScorelinesJson}",
            style = MaterialTheme.typography.labelSmall,
            color = OmegaTextMuted
        )
    }
}

@Composable
internal fun SequenceCard(seq: SequenceDiscoveryEntity) {
    OmegaCard(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            StatusBadge(seq.sequenceType, OmegaCobalt)
            StatusBadge("Length: ${seq.sequenceLength}", OmegaWarning)
        }
        Spacer(modifier = Modifier.height(6.dp))
        Text(seq.sequenceName, style = MaterialTheme.typography.titleMedium)
        Text(
            text = "${seq.platformId.uppercase()} · ${seq.categoryId} · Sample N=${seq.sampleSize} · Occurrences: ${seq.occurrencesCount}",
            style = MaterialTheme.typography.bodySmall,
            color = OmegaCyan
        )
        Text(
            text = seq.nonPredictiveDisclaimer,
            style = MaterialTheme.typography.labelSmall,
            color = OmegaTextMuted
        )
    }
}

@Composable
internal fun AnomalyCard(anomaly: AnomalyRecordEntity) {
    val sevColor = when (anomaly.severity) {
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
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Icon(Icons.Outlined.Warning, contentDescription = null, tint = sevColor, modifier = Modifier.size(16.dp))
                StatusBadge(anomaly.anomalyType, sevColor)
            }
            StatusBadge(anomaly.severity, sevColor)
        }
        Spacer(modifier = Modifier.height(6.dp))
        Text(anomaly.observedValue, style = MaterialTheme.typography.bodyMedium)
        Text("Baseline: ${anomaly.baselineExpectation}", style = MaterialTheme.typography.bodySmall, color = OmegaTextSecondary)
        Text("Rule: ${anomaly.detectionRule}", style = MaterialTheme.typography.labelSmall, color = OmegaCyan)
        Text(
            "Note: Statistical outlier only — not automatically classified as fraud or manipulation.",
            style = MaterialTheme.typography.labelSmall,
            color = OmegaTextMuted
        )
    }
}

@Composable
internal fun ExecutionHistoryCard(run: AnalysisExecutionHistoryEntity) {
    OmegaCard(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            StatusBadge("${run.scopeType} · ${run.executionStatus}", if (run.executionStatus == "COMPLETED") OmegaSuccess else OmegaError)
            Text("${run.durationMs}ms", style = MaterialTheme.typography.labelSmall, color = OmegaCyan)
        }
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = "Examined: ${run.recordsExamined} · Eligible: ${run.recordsEligible} · Excluded: ${run.recordsExcluded}",
            style = MaterialTheme.typography.bodySmall
        )
        Text(
            text = "Patterns: ${run.patternsGenerated} · Teams: ${run.teamsAnalysed} · Sequences: ${run.sequencesFound} · Anomalies: ${run.anomaliesFlagged}",
            style = MaterialTheme.typography.bodySmall,
            color = OmegaTextSecondary
        )
        Text("Exclusions: ${run.exclusionBreakdownJson}", style = MaterialTheme.typography.labelSmall, color = OmegaTextMuted)
        Text("Completed: ${formatTimestamp(run.completedAtMs)}", style = MaterialTheme.typography.labelSmall, color = OmegaTextMuted)
    }
}

@Composable
internal fun CrossPlatformInfoPanel(
    crossPatterns: List<PatternDiscoveryEntity>
) {
    if (crossPatterns.isEmpty()) {
        EmptyStatePanel(
            icon = Icons.Outlined.CompareArrows,
            title = "No Cross-Platform Comparisons Yet",
            description = "At least two platforms (SportyBet, BetKing, Bet9ja, MSport) require verified events in the same category to compute side-by-side comparisons."
        )
        return
    }
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        crossPatterns.forEach { pat ->
            OmegaCard(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    StatusBadge("CROSS_PLATFORM", OmegaCobalt)
                    StatusBadge(pat.confidenceClassification, confidenceColor(pat.confidenceClassification))
                }
                Spacer(modifier = Modifier.height(6.dp))
                Text(pat.patternName, style = MaterialTheme.typography.titleMedium)
                Text("Category: ${pat.categoryId} · Combined Sample N=${pat.sampleSize}", style = MaterialTheme.typography.bodySmall, color = OmegaCyan)
                Text("Evidence: ${pat.supportingEvidenceJson}", style = MaterialTheme.typography.labelSmall, fontFamily = FontFamily.Monospace, color = OmegaTextSecondary)
                Text("Coverage: ${pat.verificationCoverage} · ${pat.knownLimitations}", style = MaterialTheme.typography.labelSmall, color = OmegaTextMuted)
            }
        }
    }
}
