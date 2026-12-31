package com.example.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.local.DriftAssessmentEntity
import com.example.data.local.ExperimentConfigurationEntity
import com.example.data.local.ModelLifecycleHistoryEntity
import com.example.data.local.ModelRegistryEntity
import com.example.data.local.ModelVersionEntity
import com.example.data.local.PerformanceLedgerEntity
import com.example.data.local.PromotionDecisionEntity
import com.example.data.model.UserRole
import com.example.data.phase10.Phase10Utils
import com.example.data.phase10.PromotionGateItem
import com.example.ui.components.StatusBadge
import com.example.ui.theme.OmegaCyan
import com.example.ui.theme.OmegaError
import com.example.ui.theme.OmegaSuccess
import com.example.ui.theme.OmegaTextMuted
import com.example.ui.theme.OmegaTextSecondary
import com.example.ui.theme.OmegaWarning

@Composable
internal fun PerformanceLedgerTab(entries: List<PerformanceLedgerEntity>) {
    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            ModelSectionCard(
                title = "Append-Only Performance Ledger",
                subtitle = "Immutable governance record of evaluations, drift checks, approval decisions, rollbacks, and retraining recommendations.",
                badge = "${entries.size} ENTRIES"
            ) {}
        }
        if (entries.isEmpty()) {
            item { ModelEmptyNotice("Performance ledger is empty. Zero genuine model evaluations or promotion decisions recorded yet.") }
        } else {
            items(entries, key = { it.ledgerId }) { e ->
                ModelSectionCard(
                    title = "${e.entryType} · ${e.versionId}",
                    subtitle = "${e.evaluationPeriodLabel} · fp=${e.datasetFingerprint.take(10)}",
                    badge = e.retrainingRecommendation,
                    badgeColor = OmegaCyan
                ) {
                    Text("Baseline: ${e.baselineComparisonSummary}", style = MaterialTheme.typography.bodySmall, color = OmegaTextSecondary)
                    Text("Drift: ${e.driftFindingsSummary}", style = MaterialTheme.typography.bodySmall, color = OmegaTextSecondary)
                    Text("Decision: ${e.approvalDecisionSummary}", style = MaterialTheme.typography.labelSmall, color = OmegaTextMuted)
                }
            }
        }
    }
}

@Composable
internal fun DriftMonitorTab(
    versions: List<ModelVersionEntity>,
    drifts: List<DriftAssessmentEntity>,
    onAssessDrift: (versionId: String) -> Unit
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            ModelSectionCard(
                title = "Data-Drift & Degradation Monitor",
                subtitle = "Explainable Population Stability Index (PSI) and goal-rate shift checks. Retraining is only recommended when real data meets eligibility requirements.",
                badge = "${drifts.size} CHECKS"
            ) {
                if (versions.isEmpty()) {
                    ModelEmptyNotice("No trained model versions exist yet to assess drift against.")
                } else {
                    versions.take(5).forEach { v ->
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("${v.modelName} v${v.versionNumber}", style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                            OutlinedButton(onClick = { onAssessDrift(v.versionId) }) {
                                Text("Check Drift")
                            }
                        }
                    }
                }
            }
        }
        items(drifts, key = { it.driftId }) { d ->
            val col = when (d.driftSeverity) {
                "CRITICAL" -> OmegaError
                "WARNING" -> OmegaWarning
                "NONE" -> OmegaSuccess
                else -> OmegaCyan
            }
            ModelSectionCard(
                title = "${d.versionId} · PSI=${d.outcomePsi}",
                subtitle = "Goal-rate shift=${d.goalRateShift} · ${Phase10Utils.formatTimestamp(d.assessedAtMs)}",
                badge = d.driftSeverity,
                badgeColor = col
            ) {
                Text(d.explanation, style = MaterialTheme.typography.bodySmall, color = OmegaTextSecondary)
                if (d.retrainingRecommended) {
                    StatusBadge("RETRAINING RECOMMENDED (HUMAN REVIEW REQUIRED)", OmegaWarning)
                }
            }
        }
    }
}

@Composable
internal fun PromotionRollbackTab(
    registry: List<ModelRegistryEntity>,
    versions: List<ModelVersionEntity>,
    decisions: List<PromotionDecisionEntity>,
    lifecycleHistory: List<ModelLifecycleHistoryEntity>,
    selectedGates: List<PromotionGateItem>,
    currentUserRole: UserRole,
    onInspectGates: (String) -> Unit,
    onShadow: (String, String) -> Unit,
    onRequestPromotion: (String, String) -> Unit,
    onApprove: (String, String) -> Unit,
    onReject: (String, String) -> Unit,
    onRollback: (String, String, String) -> Unit
) {
    var rationale by remember { mutableStateOf("") }

    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            ModelSectionCard(
                title = "8-Gate Promotion & Rollback Governance",
                subtitle = "Unrestricted automatic promotion is strictly prohibited. Final approval & rollback require explicit SUPER_ADMINISTRATOR approval.",
                badge = "ROLE: ${currentUserRole.wireValue}",
                badgeColor = if (currentUserRole == UserRole.SUPER_ADMINISTRATOR) OmegaSuccess else OmegaWarning
            ) {
                OutlinedTextField(
                    value = rationale,
                    onValueChange = { rationale = it },
                    label = { Text("Governance Rationale / Audit Note") },
                    modifier = Modifier.fillMaxWidth().testTag("phase10_governance_rationale")
                )
            }
        }
        if (selectedGates.isNotEmpty()) {
            item {
                ModelSectionCard(
                    title = "Evaluated 8-Gate Checklist",
                    badge = "${selectedGates.count { it.passed }}/${selectedGates.size} PASS",
                    badgeColor = if (selectedGates.all { it.passed }) OmegaSuccess else OmegaWarning
                ) {
                    selectedGates.forEach { g ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("G${g.gateNumber}: ${g.label}", style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                            StatusBadge(if (g.passed) "PASS" else "BLOCK", if (g.passed) OmegaSuccess else OmegaError)
                        }
                        Text(g.detail, style = MaterialTheme.typography.labelSmall, color = OmegaTextMuted)
                    }
                }
            }
        }
        if (versions.isEmpty()) {
            item { ModelEmptyNotice("No trained model versions exist yet to evaluate for promotion or rollback.") }
        } else {
            items(versions, key = { it.versionId }) { v ->
                val modelApprovedId = registry.firstOrNull { it.modelId == v.modelId }?.approvedVersionId
                val note = rationale.ifBlank { "Reviewed in Model Intelligence workspace" }
                ModelSectionCard(
                    title = "${v.modelName} v${v.versionNumber}",
                    subtitle = "${v.versionId} · ${v.categoryScope} · fp=${v.datasetFingerprint.take(10)}",
                    badge = v.lifecycleStatus,
                    badgeColor = when (v.lifecycleStatus) {
                        "APPROVED" -> OmegaSuccess
                        "SHADOW" -> OmegaCyan
                        "REJECTED", "FAILED" -> OmegaError
                        else -> OmegaWarning
                    }
                ) {
                    if (v.isSyntheticOnly) {
                        StatusBadge("SYNTHETIC_TEST_ONLY — PROMOTION BLOCKED", OmegaError)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = { onInspectGates(v.versionId) }) { Text("Check 8 Gates") }
                        OutlinedButton(
                            onClick = { onShadow(v.versionId, note) },
                            enabled = currentUserRole.level >= UserRole.ADMINISTRATOR.level && !v.isSyntheticOnly
                        ) { Text("Shadow") }
                        OutlinedButton(
                            onClick = { onRequestPromotion(v.versionId, note) },
                            enabled = currentUserRole.level >= UserRole.ADMINISTRATOR.level
                        ) { Text("Request") }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = { onApprove(v.versionId, note) },
                            enabled = currentUserRole == UserRole.SUPER_ADMINISTRATOR
                        ) { Text("Approve") }
                        OutlinedButton(
                            onClick = { onReject(v.versionId, note) },
                            enabled = currentUserRole.level >= UserRole.ADMINISTRATOR.level,
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = OmegaError)
                        ) { Text("Reject") }
                        if (modelApprovedId != null && modelApprovedId != v.versionId && v.lifecycleStatus == "RETIRED") {
                            OutlinedButton(
                                onClick = { onRollback(v.modelId, v.versionId, note) },
                                enabled = currentUserRole == UserRole.SUPER_ADMINISTRATOR
                            ) { Text("Rollback Here") }
                        }
                    }
                }
            }
        }
        if (decisions.isNotEmpty()) {
            item { Text("Promotion Audit Decisions (${decisions.size})", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold) }
            items(decisions.take(8), key = { it.decisionId }) { d ->
                ModelSectionCard(
                    title = "${d.actionType} · ${d.versionId}",
                    subtitle = "By ${d.requestedByUid} (${d.requestedByRole}) · ${Phase10Utils.formatTimestamp(d.createdAtMs)}",
                    badge = d.decisionStatus,
                    badgeColor = if (d.decisionStatus == "APPROVED" || d.decisionStatus == "EXECUTED") OmegaSuccess else OmegaWarning
                ) {
                    Text(d.rationale, style = MaterialTheme.typography.bodySmall, color = OmegaTextSecondary)
                }
            }
        }
        if (lifecycleHistory.isNotEmpty()) {
            item { Text("Lifecycle History (${lifecycleHistory.size})", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold) }
            items(lifecycleHistory.take(8), key = { it.historyId }) { h ->
                Text(
                    "• ${h.versionId}: ${h.fromStatus} → ${h.toStatus} (${h.actorRole}) — ${h.reason.take(90)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = OmegaTextSecondary
                )
            }
        }
    }
}

@Composable
internal fun ModelConfigurationTab(
    configs: List<ExperimentConfigurationEntity>,
    currentUserRole: UserRole,
    onSaveConfig: (ExperimentConfigurationEntity) -> Unit
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            ModelSectionCard(
                title = "Experiment & Retraining Trigger Configurations",
                subtitle = "Controls minimum real sample thresholds, Brier/ECE promotion ceilings, and PSI drift thresholds. Edits require ADMINISTRATOR+.",
                badge = "${configs.size} CONFIGS"
            ) {}
        }
        items(configs, key = { it.configId }) { c ->
            var minSamplesText by remember(c.configId, c.minRealSamples) { mutableStateOf(c.minRealSamples.toString()) }
            var psiText by remember(c.configId, c.driftPsiThreshold) { mutableStateOf(c.driftPsiThreshold.toString()) }

            ModelSectionCard(
                title = c.name,
                subtitle = "${c.algorithmId} · ${c.categoryScope} · ${c.splitStrategy}",
                badge = if (c.isDefault) "DEFAULT" else "CUSTOM"
            ) {
                Text("Hyperparameters: ${c.hyperparametersJson}", style = MaterialTheme.typography.labelSmall, color = OmegaTextMuted)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        value = minSamplesText,
                        onValueChange = { minSamplesText = it.filter(Char::isDigit) },
                        label = { Text("Min Samples") },
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = psiText,
                        onValueChange = { psiText = it },
                        label = { Text("PSI Threshold") },
                        modifier = Modifier.weight(1f)
                    )
                }
                Spacer(Modifier.height(4.dp))
                Button(
                    onClick = {
                        onSaveConfig(
                            c.copy(
                                minRealSamples = minSamplesText.toIntOrNull()?.coerceAtLeast(12) ?: c.minRealSamples,
                                driftPsiThreshold = psiText.toDoubleOrNull()?.coerceIn(0.05, 1.0) ?: c.driftPsiThreshold
                            )
                        )
                    },
                    enabled = currentUserRole.level >= UserRole.ADMINISTRATOR.level
                ) {
                    Text(if (currentUserRole.level >= UserRole.ADMINISTRATOR.level) "Save Governance Config" else "ADMIN Required")
                }
            }
        }
    }
}
