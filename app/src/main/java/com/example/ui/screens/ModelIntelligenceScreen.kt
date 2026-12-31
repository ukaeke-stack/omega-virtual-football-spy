package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.ModelTraining
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PrimaryScrollableTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.local.DatasetEligibilityAssessmentEntity
import com.example.data.local.DatasetSnapshotEntity
import com.example.data.local.DriftAssessmentEntity
import com.example.data.local.ExperimentConfigurationEntity
import com.example.data.local.ModelCompetitionResultEntity
import com.example.data.local.ModelEvaluationResultEntity
import com.example.data.local.ModelLifecycleHistoryEntity
import com.example.data.local.ModelRegistryEntity
import com.example.data.local.ModelVersionEntity
import com.example.data.local.PerformanceLedgerEntity
import com.example.data.local.PlatformEntity
import com.example.data.local.PromotionDecisionEntity
import com.example.data.local.TrainingExecutionEntity
import com.example.data.model.UserRole
import com.example.data.phase10.PromotionGateItem
import com.example.data.phase10.SplitStrategy
import com.example.ui.components.StatusBadge
import com.example.ui.theme.OmegaCyan
import com.example.ui.theme.OmegaSurface
import com.example.ui.theme.OmegaSurfaceElevated
import com.example.ui.theme.OmegaSurfaceOutline
import com.example.ui.theme.OmegaTextSecondary
import com.example.ui.theme.OmegaWarning

@Composable
fun ModelIntelligenceScreen(
    platforms: List<PlatformEntity>,
    registry: List<ModelRegistryEntity>,
    versions: List<ModelVersionEntity>,
    snapshots: List<DatasetSnapshotEntity>,
    assessments: List<DatasetEligibilityAssessmentEntity>,
    configs: List<ExperimentConfigurationEntity>,
    executions: List<TrainingExecutionEntity>,
    evaluations: List<ModelEvaluationResultEntity>,
    competitions: List<ModelCompetitionResultEntity>,
    ledger: List<PerformanceLedgerEntity>,
    drifts: List<DriftAssessmentEntity>,
    decisions: List<PromotionDecisionEntity>,
    lifecycleHistory: List<ModelLifecycleHistoryEntity>,
    selectedGates: List<PromotionGateItem>,
    currentUserRole: UserRole,
    isBusy: Boolean,
    statusMessage: String?,
    onAssessDataset: (category: String, platform: String, strategy: SplitStrategy) -> Unit,
    onRunExperiment: (algorithmId: String, category: String, platform: String, strategy: SplitStrategy) -> Unit,
    onCompareVersions: (List<String>) -> Unit,
    onInspectGates: (String) -> Unit,
    onShadow: (String, String) -> Unit,
    onRequestPromotion: (String, String) -> Unit,
    onApprove: (String, String) -> Unit,
    onReject: (String, String) -> Unit,
    onRollback: (String, String, String) -> Unit,
    onAssessDrift: (String) -> Unit,
    onSaveConfig: (ExperimentConfigurationEntity) -> Unit,
    onDismissStatus: () -> Unit,
    initialTab: Int = 0
) {
    var selectedTab by remember { mutableIntStateOf(initialTab.coerceIn(0, 9)) }
    val tabLabels = remember {
        listOf(
            "Registry",
            "Eligibility",
            "Training",
            "Experiments",
            "Competition",
            "Evaluation",
            "Ledger",
            "Drift",
            "Promotion",
            "Config"
        )
    }

    Column(modifier = Modifier.fillMaxSize().testTag("model_intelligence_screen")) {
        Surface(
            color = OmegaSurface,
            border = BorderStroke(1.dp, OmegaSurfaceOutline),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                    Icon(Icons.Outlined.ModelTraining, contentDescription = null, tint = OmegaCyan)
                    Spacer(Modifier.width(10.dp))
                    Column {
                        Text(
                            "Model Intelligence & Evolution",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            "Phase 10 · Governed ML research & evaluation (NO betting tips, NO auto-promotion)",
                            style = MaterialTheme.typography.labelSmall,
                            color = OmegaTextSecondary
                        )
                    }
                }
                StatusBadge(if (isBusy) "RUNNING" else "ROOM v11", if (isBusy) OmegaWarning else OmegaCyan)
            }
        }

        if (!statusMessage.isNullOrBlank()) {
            Surface(
                color = OmegaSurfaceElevated,
                border = BorderStroke(1.dp, OmegaCyan.copy(alpha = 0.5f)),
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp),
                shape = MaterialTheme.shapes.small
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = statusMessage,
                        style = MaterialTheme.typography.bodySmall,
                        color = OmegaCyan,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(onClick = onDismissStatus) {
                        Icon(
                            Icons.Outlined.Close,
                            contentDescription = "Dismiss status message",
                            tint = OmegaTextSecondary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }

        PrimaryScrollableTabRow(
            selectedTabIndex = selectedTab,
            containerColor = OmegaSurface,
            edgePadding = 8.dp
        ) {
            tabLabels.forEachIndexed { idx, label ->
                Tab(
                    selected = selectedTab == idx,
                    onClick = { selectedTab = idx },
                    text = { Text(label) },
                    modifier = Modifier.testTag("phase10_tab_${label.lowercase()}")
                )
            }
        }

        when (selectedTab) {
            0 -> ModelRegistryTab(registry, versions)
            1 -> DatasetEligibilityTab(platforms, snapshots, assessments, currentUserRole, isBusy, onAssessDataset)
            2 -> TrainingCentreTab(platforms, currentUserRole, isBusy, onRunExperiment)
            3 -> ExperimentHistoryTab(executions)
            4 -> ModelCompetitionTab(versions, competitions, onCompareVersions)
            5 -> EvaluationCalibrationTab(evaluations)
            6 -> PerformanceLedgerTab(ledger)
            7 -> DriftMonitorTab(versions, drifts, onAssessDrift)
            8 -> PromotionRollbackTab(
                registry, versions, decisions, lifecycleHistory, selectedGates,
                currentUserRole, onInspectGates, onShadow, onRequestPromotion, onApprove, onReject, onRollback
            )
            9 -> ModelConfigurationTab(configs, currentUserRole, onSaveConfig)
        }
    }
}
