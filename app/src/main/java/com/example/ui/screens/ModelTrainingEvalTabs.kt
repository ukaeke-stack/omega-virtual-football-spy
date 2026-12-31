package com.example.ui.screens

import androidx.compose.foundation.Canvas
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CompareArrows
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.local.ModelCompetitionResultEntity
import com.example.data.local.ModelEvaluationResultEntity
import com.example.data.local.ModelVersionEntity
import com.example.data.local.TrainingExecutionEntity
import com.example.data.phase10.Phase10Utils
import com.example.data.phase10.ReliabilityBin
import com.example.ui.components.StatusBadge
import com.example.ui.theme.OmegaCyan
import com.example.ui.theme.OmegaError
import com.example.ui.theme.OmegaSuccess
import com.example.ui.theme.OmegaSurfaceOutline
import com.example.ui.theme.OmegaTextMuted
import com.example.ui.theme.OmegaTextSecondary
import com.example.ui.theme.OmegaWarning

@Composable
internal fun ExperimentHistoryTab(executions: List<TrainingExecutionEntity>) {
    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            ModelSectionCard(
                title = "Training Execution History",
                subtitle = "Immutable log of attempted, blocked (NOT_TRAINABLE), failed, and completed experiments.",
                badge = "${executions.size} RUNS"
            ) {}
        }
        if (executions.isEmpty()) {
            item {
                ModelEmptyNotice("No training executions recorded yet. All counts reflect persisted Room SQLite v${com.example.data.local.OmegaDatabase.CURRENT_SCHEMA_VERSION} rows.")
            }
        } else {
            items(executions, key = { it.executionId }) { ex ->
                val color = when (ex.executionStatus) {
                    "TRAINED" -> OmegaSuccess
                    "NOT_TRAINABLE" -> OmegaWarning
                    "FAILED" -> OmegaError
                    else -> OmegaCyan
                }
                ModelSectionCard(
                    title = "${ex.algorithmId} · ${ex.executionEnvironment}",
                    subtitle = "${Phase10Utils.formatTimestamp(ex.startedAtMs)} · fp=${ex.datasetFingerprint.take(12)} · ${ex.durationMs} ms",
                    badge = ex.executionStatus,
                    badgeColor = color
                ) {
                    Text(ex.summaryMessage, style = MaterialTheme.typography.bodySmall, color = OmegaTextSecondary)
                    if (!ex.errorDetails.isNullOrBlank()) {
                        Text("Detail: ${ex.errorDetails}", style = MaterialTheme.typography.labelSmall, color = OmegaWarning)
                    }
                    if (ex.isSyntheticOnly) {
                        StatusBadge("SYNTHETIC_TEST_ONLY", OmegaError)
                    }
                }
            }
        }
    }
}

@Composable
internal fun ModelCompetitionTab(
    versions: List<ModelVersionEntity>,
    competitions: List<ModelCompetitionResultEntity>,
    onCompareVersions: (List<String>) -> Unit
) {
    val selected = remember { mutableStateListOf<String>() }

    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            ModelSectionCard(
                title = "Model Competition (Identical Partitions Only)",
                subtitle = "Select 2+ trained versions sharing the exact same chronological SHA-256 dataset fingerprint.",
                badge = "${selected.size} SELECTED"
            ) {
                if (versions.isEmpty()) {
                    ModelEmptyNotice("No trained model versions available for competition yet.")
                } else {
                    versions.take(12).forEach { v ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Checkbox(
                                checked = v.versionId in selected,
                                onCheckedChange = { checked ->
                                    if (checked) selected.add(v.versionId) else selected.remove(v.versionId)
                                }
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text("${v.modelName} v${v.versionNumber} (${v.lifecycleStatus})", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Medium)
                                Text(
                                    "fp=${v.datasetFingerprint.take(10)} · Brier=${v.holdoutBrierScore ?: "N/A"} · LogLoss=${v.holdoutLogLoss ?: "N/A"} · ECE=${v.holdoutEce ?: "N/A"}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = OmegaTextMuted
                                )
                            }
                        }
                    }
                    Spacer(Modifier.height(4.dp))
                    Button(
                        onClick = { onCompareVersions(selected.toList()) },
                        enabled = selected.size >= 2,
                        modifier = Modifier.testTag("phase10_compare_models_button")
                    ) {
                        Icon(Icons.Outlined.CompareArrows, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text("Run Fair Competition")
                    }
                }
            }
        }
        if (competitions.isNotEmpty()) {
            item { Text("Recorded Competitions (${competitions.size})", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold) }
            items(competitions, key = { it.competitionId }) { c ->
                ModelSectionCard(
                    title = "Competition ${c.competitionId}",
                    subtitle = "Partition: ${c.partitionName} · fp=${c.datasetFingerprint.take(12)}",
                    badge = "LEADER: ${c.leadingVersionId?.take(12) ?: "NONE"}",
                    badgeColor = OmegaCyan
                ) {
                    Text(c.conclusionNotes, style = MaterialTheme.typography.bodySmall, color = OmegaTextSecondary)
                }
            }
        }
    }
}

@Composable
internal fun EvaluationCalibrationTab(evaluations: List<ModelEvaluationResultEntity>) {
    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            ModelSectionCard(
                title = "Evaluation & Calibration Diagnostics",
                subtitle = "Probabilistic metrics (Brier, Log Loss, ECE, ROC-AUC, PR-AUC), numerical errors (MAE, RMSE, residuals), and reliability diagrams.",
                badge = "${evaluations.size} EVALS"
            ) {}
        }
        if (evaluations.isEmpty()) {
            item {
                ModelEmptyNotice("No evaluations persisted yet. Train an eligible model on real verified historical data to view calibration diagrams.")
            }
        } else {
            items(evaluations, key = { it.evaluationId }) { ev ->
                val bins = remember(ev.calibrationBinsJson) { Phase10Utils.parseReliabilityBins(ev.calibrationBinsJson) }
                ModelSectionCard(
                    title = "${ev.versionId} · ${ev.partitionName}",
                    subtitle = "n=${ev.sampleSize} · Excluded=${ev.excludedCount} · fp=${ev.datasetFingerprint.take(10)}",
                    badge = "Brier ${ev.brierScore}",
                    badgeColor = if (ev.brierScore <= 0.65) OmegaSuccess else OmegaWarning
                ) {
                    Text(
                        "LogLoss=${ev.logLoss} · ECE=${ev.expectedCalibrationError} · ROC-AUC=${ev.rocAucMacro ?: "N/A"} · PR-AUC=${ev.prAucMacro ?: "N/A"}",
                        style = MaterialTheme.typography.bodySmall,
                        color = OmegaCyan
                    )
                    Text(
                        "MAE=${ev.mae} · RMSE=${ev.rmse} · Residual mean=${ev.residualMean}, std=${ev.residualStd}",
                        style = MaterialTheme.typography.bodySmall,
                        color = OmegaTextSecondary
                    )
                    if (bins.any { it.sampleCount > 0 }) {
                        Spacer(Modifier.height(4.dp))
                        Text("Reliability Diagram (Predicted Prob vs Observed Frequency)", style = MaterialTheme.typography.labelSmall, color = OmegaTextMuted)
                        ReliabilityDiagramCanvas(bins = bins)
                    }
                    Text(ev.limitations, style = MaterialTheme.typography.labelSmall, color = OmegaTextMuted)
                }
            }
        }
    }
}

@Composable
private fun ReliabilityDiagramCanvas(bins: List<ReliabilityBin>) {
    Canvas(
        modifier = Modifier
            .fillMaxWidth()
            .height(140.dp)
            .padding(vertical = 4.dp)
    ) {
        val pad = 20f
        val w = (size.width - pad * 2).coerceAtLeast(10f)
        val h = (size.height - pad * 2).coerceAtLeast(10f)

        // Axes & perfect calibration diagonal
        drawLine(OmegaSurfaceOutline, Offset(pad, pad), Offset(pad, pad + h), strokeWidth = 2f)
        drawLine(OmegaSurfaceOutline, Offset(pad, pad + h), Offset(pad + w, pad + h), strokeWidth = 2f)
        drawLine(Color(0xFF64748B), Offset(pad, pad + h), Offset(pad + w, pad), strokeWidth = 2f)

        val active = bins.filter { it.sampleCount > 0 }.sortedBy { it.meanPredictedProb }
        var prev: Offset? = null
        active.forEach { b ->
            val x = pad + (b.meanPredictedProb.coerceIn(0.0, 1.0) * w).toFloat()
            val y = pad + h - (b.observedFrequency.coerceIn(0.0, 1.0) * h).toFloat()
            val pt = Offset(x, y)
            prev?.let { drawLine(OmegaCyan, it, pt, strokeWidth = 3.5f) }
            drawCircle(OmegaCyan, radius = 6f, center = pt)
            prev = pt
        }
    }
}
