package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.FactCheck
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Science
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.local.DatasetEligibilityAssessmentEntity
import com.example.data.local.DatasetSnapshotEntity
import com.example.data.local.ModelRegistryEntity
import com.example.data.local.ModelVersionEntity
import com.example.data.local.PlatformEntity
import com.example.data.model.UserRole
import com.example.data.model.VirtualCategory
import com.example.data.phase10.ModelAlgorithmSpec
import com.example.data.phase10.Phase10Utils
import com.example.data.phase10.SplitStrategy
import com.example.ui.components.StatusBadge
import com.example.ui.theme.OmegaCyan
import com.example.ui.theme.OmegaError
import com.example.ui.theme.OmegaSuccess
import com.example.ui.theme.OmegaSurface
import com.example.ui.theme.OmegaSurfaceElevated
import com.example.ui.theme.OmegaSurfaceOutline
import com.example.ui.theme.OmegaTextMuted
import com.example.ui.theme.OmegaTextSecondary
import com.example.ui.theme.OmegaWarning

@Composable
internal fun ModelSectionCard(
    title: String,
    subtitle: String? = null,
    badge: String? = null,
    badgeColor: Color = OmegaCyan,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    Surface(
        color = OmegaSurface,
        border = BorderStroke(1.dp, OmegaSurfaceOutline),
        shape = MaterialTheme.shapes.medium,
        modifier = modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                    if (!subtitle.isNullOrBlank()) {
                        Text(subtitle, style = MaterialTheme.typography.bodySmall, color = OmegaTextSecondary)
                    }
                }
                if (badge != null) {
                    Spacer(Modifier.width(8.dp))
                    StatusBadge(badge, badgeColor)
                }
            }
            content()
        }
    }
}

@Composable
internal fun ModelEmptyNotice(message: String) {
    Surface(
        color = OmegaSurfaceElevated,
        border = BorderStroke(1.dp, OmegaSurfaceOutline),
        shape = MaterialTheme.shapes.small,
        modifier = Modifier.fillMaxWidth()
    ) {
        Text(
            text = message,
            style = MaterialTheme.typography.bodySmall,
            color = OmegaTextSecondary,
            modifier = Modifier.padding(14.dp)
        )
    }
}

@Composable
internal fun ModelRegistryTab(
    registry: List<ModelRegistryEntity>,
    versions: List<ModelVersionEntity>
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            ModelSectionCard(
                title = "Governed Model Registry",
                subtitle = "Clearly distinguishes pure-Kotlin implemented algorithms from backend-only prepared ML specifications.",
                badge = "${registry.count { it.implementationStatus == "IMPLEMENTED" }} IMPL / ${registry.size} TOTAL"
            ) {
                Text(
                    "Trained model versions persisted: ${versions.size} (Approved: ${versions.count { it.lifecycleStatus == "APPROVED" }}). Completed training runs NEVER auto-promote.",
                    style = MaterialTheme.typography.bodySmall,
                    color = OmegaTextMuted
                )
            }
        }
        if (registry.isEmpty()) {
            item { ModelEmptyNotice("Model registry is empty. Run Room v${com.example.data.local.OmegaDatabase.CURRENT_SCHEMA_VERSION} migration initialization.") }
        } else {
            items(registry, key = { it.modelId }) { m ->
                val isImpl = m.implementationStatus == "IMPLEMENTED"
                ModelSectionCard(
                    title = m.modelName,
                    subtitle = "${m.executionStage} · ${m.algorithmId} · Family: ${m.modelFamily}",
                    badge = if (isImpl) "IMPLEMENTED" else "BACKEND ONLY",
                    badgeColor = if (isImpl) OmegaSuccess else OmegaWarning
                ) {
                    Text(m.description, style = MaterialTheme.typography.bodySmall, color = OmegaTextSecondary)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        StatusBadge("Status: ${m.currentStatus}", OmegaCyan)
                        StatusBadge("Versions: ${m.latestVersionNumber}", OmegaTextSecondary)
                        if (m.approvedVersionId != null) {
                            StatusBadge("Approved: ${m.approvedVersionId.take(16)}", OmegaSuccess)
                        }
                    }
                    ModelAlgorithmSpec.fromId(m.algorithmId)?.let { spec ->
                        Text(spec.computeNote, style = MaterialTheme.typography.labelSmall, color = OmegaTextMuted)
                    }
                }
            }
        }
    }
}

@Composable
internal fun DatasetEligibilityTab(
    platforms: List<PlatformEntity>,
    snapshots: List<DatasetSnapshotEntity>,
    assessments: List<DatasetEligibilityAssessmentEntity>,
    currentUserRole: UserRole,
    isBusy: Boolean,
    onAssessDataset: (category: String, platform: String, strategy: SplitStrategy) -> Unit
) {
    var selectedCategory by remember { mutableStateOf(VirtualCategory.SCHEDULED_VIRTUAL.id) }
    var selectedPlatform by remember { mutableStateOf("ALL") }
    var selectedSplit by remember { mutableStateOf(SplitStrategy.CHRONOLOGICAL_3WAY) }

    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            ModelSectionCard(
                title = "Dataset Eligibility & Chronological Splitter",
                subtitle = "Excludes rejected, duplicate, unverified, incomplete, conflicting, and missing-timestamp records. Enforces category isolation and SHA-256 dataset fingerprints.",
                badge = "NO RANDOM SPLITS",
                badgeColor = OmegaWarning
            ) {
                Text("Category Scope (strictly separated):", style = MaterialTheme.typography.labelSmall, color = OmegaTextMuted)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(VirtualCategory.entries) { cat ->
                        FilterChip(
                            selected = selectedCategory == cat.id,
                            onClick = { selectedCategory = cat.id },
                            label = { Text(cat.shortName) }
                        )
                    }
                }
                Text("Platform Scope:", style = MaterialTheme.typography.labelSmall, color = OmegaTextMuted)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    item {
                        FilterChip(
                            selected = selectedPlatform == "ALL",
                            onClick = { selectedPlatform = "ALL" },
                            label = { Text("All Platforms") }
                        )
                    }
                    items(platforms) { p ->
                        FilterChip(
                            selected = selectedPlatform == p.platformId,
                            onClick = { selectedPlatform = p.platformId },
                            label = { Text(p.name) }
                        )
                    }
                }
                Text("Chronological Strategy:", style = MaterialTheme.typography.labelSmall, color = OmegaTextMuted)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(SplitStrategy.entries) { st ->
                        FilterChip(
                            selected = selectedSplit == st,
                            onClick = { selectedSplit = st },
                            label = { Text(st.label) }
                        )
                    }
                }
                Spacer(Modifier.height(4.dp))
                Button(
                    onClick = { onAssessDataset(selectedCategory, selectedPlatform, selectedSplit) },
                    enabled = !isBusy && currentUserRole.level >= UserRole.ANALYST.level,
                    modifier = Modifier.testTag("phase10_assess_dataset_button")
                ) {
                    Icon(Icons.Outlined.FactCheck, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text(if (currentUserRole.level >= UserRole.ANALYST.level) "Assess & Snapshot Dataset" else "ANALYST Role Required")
                }
            }
        }
        item {
            Text("Dataset Snapshots (${snapshots.size})", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
        }
        if (snapshots.isEmpty()) {
            item {
                ModelEmptyNotice("No dataset snapshots created yet. Run an eligibility assessment above to inspect real verified Room records.")
            }
        } else {
            items(snapshots, key = { it.snapshotId }) { s ->
                val color = when (s.eligibilityStatus) {
                    "ELIGIBLE" -> OmegaSuccess
                    "RESEARCH_ONLY" -> OmegaWarning
                    else -> OmegaError
                }
                ModelSectionCard(
                    title = s.snapshotName,
                    subtitle = "${s.categoryScope} · ${s.platformScope} · ${s.splitStrategy} · fp=${s.datasetFingerprint.take(12)}",
                    badge = s.eligibilityStatus,
                    badgeColor = color
                ) {
                    Text(
                        "Scanned=${s.totalSourceRecords} · Eligible=${s.eligibleRecordCount} (Train=${s.trainCount}, Val=${s.validationCount}, Holdout=${s.holdoutCount}) · Excluded=${s.excludedCount} · Leakage defects=${s.leakageDefectsCount}",
                        style = MaterialTheme.typography.bodySmall,
                        color = OmegaTextSecondary
                    )
                    if (s.isSyntheticOnly) {
                        StatusBadge("SYNTHETIC_TEST_ONLY — BLOCKED FROM PRODUCTION", OmegaError)
                    }
                    Text(
                        "Window: ${Phase10Utils.formatTimestamp(s.timeStartMs)} → ${Phase10Utils.formatTimestamp(s.timeEndMs)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = OmegaTextMuted
                    )
                }
            }
        }
        if (assessments.isNotEmpty()) {
            item {
                Text("Recent Eligibility Audits (${assessments.size})", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
            }
            items(assessments.take(6), key = { it.assessmentId }) { a ->
                ModelSectionCard(
                    title = "${a.categoryScope} (${a.platformScope})",
                    subtitle = "Provenance score: ${a.provenanceScorePct}% · Real eligible: ${a.eligibleRealRecords}",
                    badge = a.eligibilityStatus,
                    badgeColor = if (a.eligibilityStatus == "ELIGIBLE") OmegaSuccess else OmegaWarning
                ) {
                    Text(
                        "Exclusions — Rejected=${a.excludedRejected}, Dup=${a.excludedDuplicate}, Unverified=${a.excludedUnverified}, Incomplete=${a.excludedIncomplete}, Conflict=${a.excludedConflicting}, MissingTS=${a.excludedMissingTimestamps}",
                        style = MaterialTheme.typography.labelSmall,
                        color = OmegaTextSecondary
                    )
                }
            }
        }
    }
}

@Composable
internal fun TrainingCentreTab(
    platforms: List<PlatformEntity>,
    currentUserRole: UserRole,
    isBusy: Boolean,
    onRunExperiment: (algorithmId: String, category: String, platform: String, strategy: SplitStrategy) -> Unit
) {
    var selectedAlg by remember { mutableStateOf(ModelAlgorithmSpec.POISSON_BASELINE) }
    var selectedCategory by remember { mutableStateOf(VirtualCategory.SCHEDULED_VIRTUAL.id) }
    var selectedPlatform by remember { mutableStateOf("ALL") }
    var selectedSplit by remember { mutableStateOf(SplitStrategy.CHRONOLOGICAL_3WAY) }

    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            ModelSectionCard(
                title = "Governed Training Centre",
                subtitle = "Runs genuine pure-Kotlin training ONLY when eligible real data passes chronological validation and leakage safeguards.",
                badge = "ZERO AUTO-PROMOTION",
                badgeColor = OmegaWarning
            ) {
                Text("Select Algorithm:", style = MaterialTheme.typography.labelSmall, color = OmegaTextMuted)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(ModelAlgorithmSpec.entries) { spec ->
                        FilterChip(
                            selected = selectedAlg == spec,
                            onClick = { selectedAlg = spec },
                            label = {
                                Text(if (spec.isImplemented()) spec.displayName.substringBefore(" ") else "${spec.displayName.substringBefore(" ")} (Prep)")
                            }
                        )
                    }
                }
                Text("Category:", style = MaterialTheme.typography.labelSmall, color = OmegaTextMuted)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(VirtualCategory.entries) { cat ->
                        FilterChip(
                            selected = selectedCategory == cat.id,
                            onClick = { selectedCategory = cat.id },
                            label = { Text(cat.shortName) }
                        )
                    }
                }
                Text("Platform:", style = MaterialTheme.typography.labelSmall, color = OmegaTextMuted)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    item {
                        FilterChip(selected = selectedPlatform == "ALL", onClick = { selectedPlatform = "ALL" }, label = { Text("All Platforms") })
                    }
                    items(platforms) { p ->
                        FilterChip(selected = selectedPlatform == p.platformId, onClick = { selectedPlatform = p.platformId }, label = { Text(p.name) })
                    }
                }
                Text("Partition Strategy:", style = MaterialTheme.typography.labelSmall, color = OmegaTextMuted)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(SplitStrategy.entries) { st ->
                        FilterChip(selected = selectedSplit == st, onClick = { selectedSplit = st }, label = { Text(st.label) })
                    }
                }
                Surface(
                    color = OmegaSurfaceElevated,
                    border = BorderStroke(1.dp, OmegaSurfaceOutline),
                    shape = MaterialTheme.shapes.small,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(Icons.Outlined.Science, contentDescription = null, tint = OmegaCyan)
                            Text(selectedAlg.displayName, style = MaterialTheme.typography.titleSmall)
                        }
                        Text(selectedAlg.description, style = MaterialTheme.typography.bodySmall, color = OmegaTextSecondary)
                        Text("Environment: ${selectedAlg.executionEnvironment} · Min recommended samples: ${selectedAlg.minSamplesRecommended}", style = MaterialTheme.typography.labelSmall, color = OmegaTextMuted)
                        if (!selectedAlg.isImplemented()) {
                            StatusBadge("PREPARED_BACKEND_ONLY — Android execution blocked honestly", OmegaWarning)
                        }
                    }
                }
                Button(
                    onClick = { onRunExperiment(selectedAlg.algorithmId, selectedCategory, selectedPlatform, selectedSplit) },
                    enabled = !isBusy && currentUserRole.level >= UserRole.ANALYST.level,
                    modifier = Modifier.testTag("phase10_run_experiment_button")
                ) {
                    Icon(Icons.Outlined.PlayArrow, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text(if (selectedAlg.isImplemented()) "Run Eligible Experiment" else "Record Backend-Only Block")
                }
            }
        }
    }
}
