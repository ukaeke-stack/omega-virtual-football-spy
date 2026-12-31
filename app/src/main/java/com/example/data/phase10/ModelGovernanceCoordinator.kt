package com.example.data.phase10

import androidx.room.withTransaction
import com.example.data.local.AuditTrailEntity
import com.example.data.local.DatasetEligibilityAssessmentEntity
import com.example.data.local.DatasetSnapshotEntity
import com.example.data.local.DriftAssessmentEntity
import com.example.data.local.ExperimentConfigurationEntity
import com.example.data.local.ModelCompetitionResultEntity
import com.example.data.local.ModelEvaluationResultEntity
import com.example.data.local.ModelLifecycleHistoryEntity
import com.example.data.local.ModelRegistryEntity
import com.example.data.local.ModelVersionEntity
import com.example.data.local.OmegaDatabase
import com.example.data.local.PerformanceLedgerEntity
import com.example.data.local.PromotionDecisionEntity
import com.example.data.local.TrainingExecutionEntity
import com.example.data.model.UserRole
import java.io.File
import java.util.UUID
import kotlin.math.abs
import kotlin.math.ln
import kotlin.math.max
import org.json.JSONArray
import org.json.JSONObject

/**
 * Governed Phase 10 coordinator enforcing RBAC, chronological data eligibility, immutable model
 * versioning, SHA-256 artifact integrity, drift detection, append-only performance ledger,
 * 8-gate human-approved promotion, and safe rollback.
 */
class ModelGovernanceCoordinator(
    private val db: OmegaDatabase,
    private val artifactDirProvider: () -> File = { File(System.getProperty("java.io.tmpdir") ?: ".", "omega_models") },
    private val splitter: DatasetEligibilityAndSplitter = DatasetEligibilityAndSplitter(db),
    private val trainingEngine: ModelTrainingAndEvalEngine = ModelTrainingAndEvalEngine()
) {

    // ==================== 1. DATASET ELIGIBILITY & SNAPSHOTS ====================

    suspend fun assessAndPersistDataset(
        categoryScope: String,
        platformScope: String = "ALL",
        splitStrategy: SplitStrategy = SplitStrategy.CHRONOLOGICAL_3WAY,
        minRealSamples: Int = DatasetEligibilityAndSplitter.MIN_SAMPLES_ELIGIBLE,
        snapshotName: String = "Dataset ${categoryScope.uppercase()}",
        allowSyntheticForTestingOnly: Boolean = false,
        actorUid: String,
        actorRole: UserRole
    ): Result<Pair<PreparedDatasetResult, DatasetSnapshotEntity>> = runCatching {
        require(actorRole.level >= UserRole.ANALYST.level) {
            "RBAC denied: ANALYST role or higher is required to assess training datasets."
        }
        val prepared = splitter.assessAndPrepare(
            categoryScope = categoryScope,
            platformScope = platformScope,
            splitStrategy = splitStrategy,
            minRealSamplesOverride = minRealSamples,
            snapshotName = snapshotName,
            allowSyntheticForTestingOnly = allowSyntheticForTestingOnly
        )
        val now = System.currentTimeMillis()
        val snapshot = DatasetSnapshotEntity(
            snapshotId = prepared.snapshotId,
            snapshotName = prepared.snapshotName,
            datasetFingerprint = prepared.datasetFingerprint,
            categoryScope = prepared.categoryScope,
            platformScope = prepared.platformScope,
            splitStrategy = prepared.splitStrategy.id,
            eligibilityStatus = prepared.eligibilityStatus.name,
            isSyntheticOnly = prepared.isSyntheticOnly,
            totalSourceRecords = prepared.totalScanned,
            eligibleRecordCount = prepared.eligibleSamples.size,
            trainCount = prepared.trainSamples.size,
            validationCount = prepared.validationSamples.size,
            holdoutCount = prepared.holdoutSamples.size,
            excludedCount = prepared.exclusions.totalExcluded,
            exclusionsJson = prepared.exclusions.toJsonString(),
            leakageDefectsCount = prepared.leakageFindings.size,
            leakageFindingsJson = splitter.toJsonArray(prepared.leakageFindings),
            sourceRefsJson = splitter.toJsonArray(prepared.sourceRefs),
            timeStartMs = prepared.timeStartMs,
            timeEndMs = prepared.timeEndMs,
            trainCutoffMs = prepared.trainCutoffMs,
            valCutoffMs = prepared.valCutoffMs,
            createdByUid = actorUid,
            createdByRole = actorRole.wireValue,
            createdAtMs = now
        )
        val assessment = DatasetEligibilityAssessmentEntity(
            assessmentId = "elig-${UUID.randomUUID().toString().take(12)}",
            snapshotId = snapshot.snapshotId,
            categoryScope = prepared.categoryScope,
            platformScope = prepared.platformScope,
            eligibilityStatus = prepared.eligibilityStatus.name,
            isSyntheticOnly = prepared.isSyntheticOnly,
            totalRecordsScanned = prepared.totalScanned,
            eligibleRealRecords = if (prepared.isSyntheticOnly) 0 else prepared.eligibleSamples.size,
            excludedRejected = prepared.exclusions.rejected,
            excludedDuplicate = prepared.exclusions.duplicate + prepared.exclusions.crossPlatformDuplicate,
            excludedUnverified = prepared.exclusions.unverified,
            excludedIncomplete = prepared.exclusions.incomplete,
            excludedConflicting = prepared.exclusions.conflicting,
            excludedMissingTimestamps = prepared.exclusions.missingTimestamps,
            excludedCategoryMismatch = prepared.exclusions.categoryMismatch,
            provenanceScorePct = prepared.provenanceScorePct,
            blockingReasonsJson = splitter.toJsonArray(prepared.blockingReasons),
            datasetFingerprint = prepared.datasetFingerprint,
            assessedByUid = actorUid,
            assessedByRole = actorRole.wireValue,
            assessedAtMs = now
        )
        db.withTransaction {
            db.datasetSnapshotDao().insert(snapshot)
            db.datasetEligibilityAssessmentDao().insert(assessment)
            appendAudit(actorUid, actorRole, "PHASE10_DATASET_ASSESSED", "DATASET_SNAPSHOT", snapshot.snapshotId, prepared.eligibilityStatus.name, "fp=${snapshot.datasetFingerprint.take(12)}, eligible=${snapshot.eligibleRecordCount}, synth=${snapshot.isSyntheticOnly}", now)
        }
        prepared to snapshot
    }

    // ==================== 2. TRAINING & VERSIONING ====================

    suspend fun runExperiment(
        algorithmId: String,
        categoryScope: String,
        platformScope: String = "ALL",
        splitStrategy: SplitStrategy = SplitStrategy.CHRONOLOGICAL_3WAY,
        hyperparams: Map<String, Double> = emptyMap(),
        minRealSamples: Int = DatasetEligibilityAndSplitter.MIN_SAMPLES_ELIGIBLE,
        allowSyntheticForTestingOnly: Boolean = false,
        actorUid: String,
        actorRole: UserRole
    ): Result<ModelVersionEntity> = runCatching {
        require(actorRole.level >= UserRole.ANALYST.level) {
            "RBAC denied: ANALYST role or higher is required to run model experiments."
        }
        val spec = ModelAlgorithmSpec.fromId(algorithmId)
            ?: throw IllegalArgumentException("Unknown model algorithm '$algorithmId'.")

        // Ensure registry entry exists
        val now = System.currentTimeMillis()
        val registry = db.modelRegistryDao().getById(spec.modelId) ?: ModelRegistryEntity(
            modelId = spec.modelId,
            modelName = spec.displayName,
            modelFamily = spec.family,
            algorithmId = spec.algorithmId,
            executionStage = spec.stage.name,
            implementationStatus = spec.implementationStatus.name,
            categoryScope = categoryScope,
            platformScope = platformScope,
            currentStatus = ModelLifecycleStatus.REGISTERED.name,
            description = spec.description,
            createdByUid = actorUid,
            createdAtMs = now,
            updatedAtMs = now
        ).also { db.modelRegistryDao().insert(it) }

        val execId = "trn-${UUID.randomUUID().toString().take(12)}"
        val (prepared, snapshot) = assessAndPersistDataset(
            categoryScope = categoryScope,
            platformScope = platformScope,
            splitStrategy = splitStrategy,
            minRealSamples = minRealSamples,
            snapshotName = "${spec.displayName} · $categoryScope",
            allowSyntheticForTestingOnly = allowSyntheticForTestingOnly,
            actorUid = actorUid,
            actorRole = actorRole
        ).getOrThrow()

        // Backend-only prepared algorithms must fail honestly instead of simulating training
        if (!spec.isImplemented()) {
            val exec = TrainingExecutionEntity(
                executionId = execId,
                modelId = registry.modelId,
                algorithmId = spec.algorithmId,
                datasetSnapshotId = snapshot.snapshotId,
                datasetFingerprint = snapshot.datasetFingerprint,
                executionEnvironment = spec.executionEnvironment,
                executionStatus = ModelLifecycleStatus.NOT_TRAINABLE.name,
                isSyntheticOnly = prepared.isSyntheticOnly,
                hyperparametersJson = mapToJson(hyperparams),
                summaryMessage = "${spec.displayName} is PREPARED_BACKEND_ONLY; on-device Android training is disabled.",
                errorDetails = spec.computeNote,
                actorUid = actorUid,
                actorRole = actorRole.wireValue,
                startedAtMs = now,
                completedAtMs = System.currentTimeMillis()
            )
            db.trainingExecutionDao().insert(exec)
            throw IllegalStateException(exec.summaryMessage)
        }

        // Strict eligibility gate: block training when dataset is NOT_TRAINABLE or INSUFFICIENT_DATA
        if (prepared.eligibilityStatus == DatasetEligibilityStatus.NOT_TRAINABLE ||
            prepared.eligibilityStatus == DatasetEligibilityStatus.INSUFFICIENT_DATA
        ) {
            val reason = prepared.blockingReasons.joinToString(" | ").ifBlank { "Insufficient eligible data." }
            val exec = TrainingExecutionEntity(
                executionId = execId,
                modelId = registry.modelId,
                algorithmId = spec.algorithmId,
                datasetSnapshotId = snapshot.snapshotId,
                datasetFingerprint = snapshot.datasetFingerprint,
                executionEnvironment = spec.executionEnvironment,
                executionStatus = ModelLifecycleStatus.NOT_TRAINABLE.name,
                isSyntheticOnly = prepared.isSyntheticOnly,
                hyperparametersJson = mapToJson(hyperparams),
                summaryMessage = "Training blocked [${prepared.eligibilityStatus.name}]: $reason",
                errorDetails = reason,
                actorUid = actorUid,
                actorRole = actorRole.wireValue,
                startedAtMs = now,
                completedAtMs = System.currentTimeMillis()
            )
            db.trainingExecutionDao().insert(exec)
            appendAudit(actorUid, actorRole, "PHASE10_TRAINING_BLOCKED", "MODEL_REGISTRY", registry.modelId, prepared.eligibilityStatus.name, reason, now)
            throw IllegalStateException(exec.summaryMessage)
        }

        // Also enforce strict separation for production-eligible attempts on synthetic-only runs
        if (prepared.isSyntheticOnly && !allowSyntheticForTestingOnly) {
            throw IllegalStateException("Synthetic data is prohibited from training.")
        }

        // Record TRAINING execution start
        val startMs = System.currentTimeMillis()
        db.trainingExecutionDao().insert(
            TrainingExecutionEntity(
                executionId = execId,
                modelId = registry.modelId,
                algorithmId = spec.algorithmId,
                datasetSnapshotId = snapshot.snapshotId,
                datasetFingerprint = snapshot.datasetFingerprint,
                executionEnvironment = spec.executionEnvironment,
                executionStatus = ModelLifecycleStatus.TRAINING.name,
                isSyntheticOnly = prepared.isSyntheticOnly,
                hyperparametersJson = mapToJson(hyperparams),
                summaryMessage = "Training ${spec.displayName}...",
                actorUid = actorUid,
                actorRole = actorRole.wireValue,
                startedAtMs = startMs
            )
        )

        val outcome = try {
            trainingEngine.trainAndEvaluate(spec, prepared, hyperparams)
        } catch (e: Exception) {
            val endMs = System.currentTimeMillis()
            db.trainingExecutionDao().update(
                TrainingExecutionEntity(
                    executionId = execId,
                    modelId = registry.modelId,
                    algorithmId = spec.algorithmId,
                    datasetSnapshotId = snapshot.snapshotId,
                    datasetFingerprint = snapshot.datasetFingerprint,
                    executionEnvironment = spec.executionEnvironment,
                    executionStatus = ModelLifecycleStatus.FAILED.name,
                    isSyntheticOnly = prepared.isSyntheticOnly,
                    hyperparametersJson = mapToJson(hyperparams),
                    summaryMessage = "Training failed: ${Phase10Utils.sanitizeLogText(e.message ?: "error")}",
                    errorDetails = Phase10Utils.sanitizeLogText(e.message ?: "Training error"),
                    durationMs = endMs - startMs,
                    actorUid = actorUid,
                    actorRole = actorRole.wireValue,
                    startedAtMs = startMs,
                    completedAtMs = endMs
                )
            )
            throw e
        }

        // Persist model artifact inside private app-internal directory with path safety
        val versionNum = registry.latestVersionNumber + 1
        val versionId = "${spec.algorithmId.lowercase()}-v${versionNum}-${UUID.randomUUID().toString().take(8)}"
        val artifactRef = writeArtifactSafely(versionId, outcome.artifactJson)

        val endMs = System.currentTimeMillis()
        // Completed training run NEVER automatically becomes APPROVED — lands at TRAINED!
        val version = ModelVersionEntity(
            versionId = versionId,
            modelId = registry.modelId,
            modelName = spec.displayName,
            versionNumber = versionNum,
            algorithmId = spec.algorithmId,
            modelFamily = spec.family,
            lifecycleStatus = ModelLifecycleStatus.TRAINED.name,
            configJson = mapToJson(hyperparams),
            featureDefinitionsJson = outcome.featureDefinitionsJson,
            datasetSnapshotId = snapshot.snapshotId,
            datasetFingerprint = snapshot.datasetFingerprint,
            categoryScope = categoryScope,
            platformScope = platformScope,
            isSyntheticOnly = prepared.isSyntheticOnly,
            artifactStorageRef = artifactRef,
            artifactSha256 = outcome.artifactSha256,
            metricsSummaryJson = outcome.holdoutMetrics.toJsonString(),
            holdoutBrierScore = outcome.holdoutMetrics.brierScore,
            holdoutLogLoss = outcome.holdoutMetrics.logLoss,
            holdoutEce = outcome.holdoutMetrics.expectedCalibrationError,
            trainingExecutionId = execId,
            trainedByUid = actorUid,
            trainedByRole = actorRole.wireValue,
            trainedAtMs = endMs,
            createdAtMs = endMs
        )

        val valEval = ModelEvaluationResultEntity(
            evaluationId = "ev-val-${UUID.randomUUID().toString().take(10)}",
            modelId = registry.modelId,
            versionId = versionId,
            datasetSnapshotId = snapshot.snapshotId,
            datasetFingerprint = snapshot.datasetFingerprint,
            partitionName = "VALIDATION",
            sampleSize = outcome.validationMetrics.sampleSize,
            periodStartMs = prepared.trainCutoffMs,
            periodEndMs = prepared.valCutoffMs,
            excludedCount = prepared.exclusions.totalExcluded,
            brierScore = outcome.validationMetrics.brierScore,
            logLoss = outcome.validationMetrics.logLoss,
            expectedCalibrationError = outcome.validationMetrics.expectedCalibrationError,
            rocAucMacro = outcome.validationMetrics.rocAucMacro,
            prAucMacro = outcome.validationMetrics.prAucMacro,
            mae = outcome.validationMetrics.mae,
            rmse = outcome.validationMetrics.rmse,
            residualMean = outcome.validationMetrics.residualMean,
            residualStd = outcome.validationMetrics.residualStd,
            calibrationBinsJson = outcome.validationMetrics.calibrationBinsJson(),
            limitations = outcome.validationMetrics.limitations,
            evaluatedByUid = actorUid,
            evaluatedAtMs = endMs
        )

        val holdEval = ModelEvaluationResultEntity(
            evaluationId = "ev-hold-${UUID.randomUUID().toString().take(10)}",
            modelId = registry.modelId,
            versionId = versionId,
            datasetSnapshotId = snapshot.snapshotId,
            datasetFingerprint = snapshot.datasetFingerprint,
            partitionName = "HOLDOUT",
            sampleSize = outcome.holdoutMetrics.sampleSize,
            periodStartMs = prepared.valCutoffMs,
            periodEndMs = prepared.timeEndMs,
            excludedCount = prepared.exclusions.totalExcluded,
            brierScore = outcome.holdoutMetrics.brierScore,
            logLoss = outcome.holdoutMetrics.logLoss,
            expectedCalibrationError = outcome.holdoutMetrics.expectedCalibrationError,
            rocAucMacro = outcome.holdoutMetrics.rocAucMacro,
            prAucMacro = outcome.holdoutMetrics.prAucMacro,
            mae = outcome.holdoutMetrics.mae,
            rmse = outcome.holdoutMetrics.rmse,
            residualMean = outcome.holdoutMetrics.residualMean,
            residualStd = outcome.holdoutMetrics.residualStd,
            calibrationBinsJson = outcome.holdoutMetrics.calibrationBinsJson(),
            limitations = outcome.holdoutMetrics.limitations,
            evaluatedByUid = actorUid,
            evaluatedAtMs = endMs
        )

        val ledger = PerformanceLedgerEntity(
            ledgerId = "ldg-${UUID.randomUUID().toString().take(12)}",
            modelId = registry.modelId,
            versionId = versionId,
            entryType = "EVALUATION",
            datasetFingerprint = snapshot.datasetFingerprint,
            evaluationPeriodLabel = "${Phase10Utils.formatTimestamp(prepared.valCutoffMs)} -> ${Phase10Utils.formatTimestamp(prepared.timeEndMs)}",
            sampleSize = outcome.holdoutMetrics.sampleSize,
            metricsJson = outcome.holdoutMetrics.toJsonString(),
            baselineComparisonSummary = "Run Model Competition to compare against POISSON_BASELINE on identical fingerprint.",
            driftFindingsSummary = "No drift assessment run yet.",
            approvalDecisionSummary = "Pending governance review (TRAINED != APPROVED).",
            retrainingRecommendation = if (prepared.isSyntheticOnly) "DO_NOT_PROMOTE_SYNTHETIC_ONLY" else "RUN_COMPETITION_BEFORE_PROMOTION",
            actorUid = actorUid,
            recordedAtMs = endMs
        )

        db.withTransaction {
            db.modelVersionDao().insert(version)
            db.modelRegistryDao().update(
                registry.copy(
                    latestVersionId = versionId,
                    latestVersionNumber = versionNum,
                    currentStatus = if (registry.approvedVersionId != null) ModelLifecycleStatus.APPROVED.name else ModelLifecycleStatus.TRAINED.name,
                    categoryScope = categoryScope,
                    platformScope = platformScope,
                    updatedAtMs = endMs
                )
            )
            db.trainingExecutionDao().update(
                TrainingExecutionEntity(
                    executionId = execId,
                    modelId = registry.modelId,
                    versionId = versionId,
                    algorithmId = spec.algorithmId,
                    datasetSnapshotId = snapshot.snapshotId,
                    datasetFingerprint = snapshot.datasetFingerprint,
                    executionEnvironment = spec.executionEnvironment,
                    executionStatus = ModelLifecycleStatus.TRAINED.name,
                    isSyntheticOnly = prepared.isSyntheticOnly,
                    hyperparametersJson = mapToJson(hyperparams),
                    summaryMessage = outcome.summaryMessage,
                    durationMs = endMs - startMs,
                    actorUid = actorUid,
                    actorRole = actorRole.wireValue,
                    startedAtMs = startMs,
                    completedAtMs = endMs
                )
            )
            db.modelEvaluationResultDao().insert(valEval)
            db.modelEvaluationResultDao().insert(holdEval)
            db.performanceLedgerDao().append(ledger)
            db.modelLifecycleHistoryDao().append(
                ModelLifecycleHistoryEntity(
                    historyId = "lh-${UUID.randomUUID().toString().take(12)}",
                    modelId = registry.modelId,
                    versionId = versionId,
                    fromStatus = ModelLifecycleStatus.TRAINING.name,
                    toStatus = ModelLifecycleStatus.TRAINED.name,
                    reason = outcome.summaryMessage,
                    actorUid = actorUid,
                    actorRole = actorRole.wireValue,
                    transitionedAtMs = endMs
                )
            )
            appendAudit(actorUid, actorRole, "PHASE10_MODEL_TRAINED", "MODEL_VERSION", versionId, "TRAINED", outcome.summaryMessage, endMs)
        }
        version
    }

    // ==================== 3. MODEL COMPETITION ====================

    suspend fun compareModels(
        versionIds: List<String>,
        actorUid: String,
        actorRole: UserRole
    ): Result<ModelCompetitionResultEntity> = runCatching {
        require(actorRole.level >= UserRole.READ_ONLY.level)
        val versions = versionIds.mapNotNull { db.modelVersionDao().getById(it) }
        require(versions.size >= 2) { "Select at least 2 trained model versions to compare." }

        val fingerprints = versions.map { it.datasetFingerprint }.distinct()
        require(fingerprints.size == 1) {
            "Fair competition requires identical dataset fingerprints. Found ${fingerprints.size} different snapshots."
        }
        val fp = fingerprints.first()
        val snapId = versions.first().datasetSnapshotId

        val baseline = versions.firstOrNull { it.algorithmId == ModelAlgorithmSpec.POISSON_BASELINE.algorithmId }
            ?: versions.minByOrNull { it.createdAtMs }
        val ranked = versions.sortedWith(
            compareBy<ModelVersionEntity>(
                { it.holdoutBrierScore ?: 9.9 },
                { it.holdoutLogLoss ?: 9.9 },
                { it.holdoutEce ?: 9.9 }
            )
        )
        val arr = JSONArray()
        ranked.forEachIndexed { idx, v ->
            val delta = if (baseline?.holdoutBrierScore != null && v.holdoutBrierScore != null) {
                Phase10Utils.round4(v.holdoutBrierScore - baseline.holdoutBrierScore)
            } else null
            arr.put(
                JSONObject().apply {
                    put("rank", idx + 1)
                    put("versionId", v.versionId)
                    put("modelName", v.modelName)
                    put("versionNumber", v.versionNumber)
                    put("algorithmId", v.algorithmId)
                    put("holdoutBrier", v.holdoutBrierScore ?: JSONObject.NULL)
                    put("holdoutLogLoss", v.holdoutLogLoss ?: JSONObject.NULL)
                    put("holdoutEce", v.holdoutEce ?: JSONObject.NULL)
                    put("deltaVsBaselineBrier", delta ?: JSONObject.NULL)
                    put("isSyntheticOnly", v.isSyntheticOnly)
                }
            )
        }
        val leader = ranked.firstOrNull()
        val now = System.currentTimeMillis()
        val comp = ModelCompetitionResultEntity(
            competitionId = "cmp-${UUID.randomUUID().toString().take(12)}",
            datasetSnapshotId = snapId,
            datasetFingerprint = fp,
            partitionName = "HOLDOUT",
            candidateVersionIdsJson = JSONArray(ranked.map { it.versionId }).toString(),
            rankingsJson = arr.toString(),
            leadingVersionId = leader?.versionId,
            baselineVersionId = baseline?.versionId,
            conclusionNotes = "Ranked ${ranked.size} candidates on holdout partition (fp=${fp.take(12)}). Leader by Brier/LogLoss/ECE: ${leader?.versionId} (${leader?.holdoutBrierScore})." +
                if (ranked.any { it.isSyntheticOnly }) " WARNING: Synthetic test dataset — NOT valid for production promotion." else "",
            comparedByUid = actorUid,
            comparedAtMs = now
        )
        db.modelCompetitionResultDao().insert(comp)
        comp
    }

    // ==================== 4. ARTIFACT INTEGRITY ====================

    fun verifyArtifactIntegrity(version: ModelVersionEntity): Boolean {
        val ref = version.artifactStorageRef ?: return false
        val expectedHash = version.artifactSha256 ?: return false
        val file = File(ref)
        val baseDirPath = artifactDirProvider().canonicalFile.path
        val targetPath = file.canonicalPath
        if (!file.exists() || !targetPath.startsWith(baseDirPath + File.separator)) return false
        val actualHash = Phase10Utils.sha256(file.readText(Charsets.UTF_8))
        return actualHash.equals(expectedHash, ignoreCase = true)
    }

    // ==================== 5. 8-GATE PROMOTION & ROLLBACK GOVERNANCE ====================

    suspend fun evaluatePromotionGates(versionId: String): List<PromotionGateItem> {
        val v = db.modelVersionDao().getById(versionId) ?: return emptyList()
        val snap = db.datasetSnapshotDao().getById(v.datasetSnapshotId)
        val evals = db.modelEvaluationResultDao().getForVersion(versionId)
        val valEval = evals.firstOrNull { it.partitionName == "VALIDATION" }
        val holdEval = evals.firstOrNull { it.partitionName == "HOLDOUT" }
        val comps = db.modelCompetitionResultDao().getRecent(25).any {
            it.datasetFingerprint == v.datasetFingerprint && it.candidateVersionIdsJson.contains(versionId)
        }
        val integrityOk = verifyArtifactIntegrity(v)

        val gate1 = PromotionGateItem(
            1, "Eligible Real Data (Non-Synthetic)",
            passed = !v.isSyntheticOnly && snap?.eligibilityStatus == DatasetEligibilityStatus.ELIGIBLE.name,
            detail = if (v.isSyntheticOnly) "BLOCKED: Synthetic test data only." else "Snapshot status=${snap?.eligibilityStatus ?: "MISSING"} (n=${snap?.eligibleRecordCount ?: 0})"
        )
        val gate2 = PromotionGateItem(
            2, "Chronological Validation Passed",
            passed = valEval != null && valEval.sampleSize >= 3 && valEval.brierScore < 0.85,
            detail = valEval?.let { "n=${it.sampleSize}, Brier=${it.brierScore}" } ?: "No validation evaluation found."
        )
        val gate3 = PromotionGateItem(
            3, "Independent Holdout Evaluation",
            passed = holdEval != null && holdEval.sampleSize >= 3,
            detail = holdEval?.let { "n=${it.sampleSize}, Brier=${it.brierScore}, LogLoss=${it.logLoss}" } ?: "No holdout evaluation found."
        )
        val gate4 = PromotionGateItem(
            4, "Baseline Comparison Completed",
            passed = comps || v.algorithmId == ModelAlgorithmSpec.POISSON_BASELINE.algorithmId,
            detail = if (comps) "Included in competition on fp=${v.datasetFingerprint.take(10)}" else if (v.algorithmId == ModelAlgorithmSpec.POISSON_BASELINE.algorithmId) "Version IS the statistical baseline." else "Run Model Competition first."
        )
        val gate5 = PromotionGateItem(
            5, "Calibration & Reliability Check",
            passed = holdEval != null && holdEval.expectedCalibrationError <= 0.15,
            detail = holdEval?.let { "Holdout ECE=${it.expectedCalibrationError} (max 0.15)" } ?: "Missing holdout calibration."
        )
        val gate6 = PromotionGateItem(
            6, "Zero Leakage & Provenance Defects",
            passed = snap != null && snap.leakageDefectsCount == 0,
            detail = "Leakage defects=${snap?.leakageDefectsCount ?: -1}"
        )
        val gate7 = PromotionGateItem(
            7, "SHA-256 Artifact Integrity Verified",
            passed = integrityOk,
            detail = if (integrityOk) "SHA-256 verified (${v.artifactSha256?.take(12)}...)" else "Missing or tampered model artifact."
        )
        val gate8 = PromotionGateItem(
            8, "Explicit Super Admin Human Approval",
            passed = v.lifecycleStatus == ModelLifecycleStatus.APPROVED.name && !v.approvedByUid.isNullOrBlank(),
            detail = if (!v.approvedByUid.isNullOrBlank()) "Approved by ${v.approvedByUid}" else "Awaiting explicit SUPER_ADMINISTRATOR approval."
        )
        return listOf(gate1, gate2, gate3, gate4, gate5, gate6, gate7, gate8)
    }

    suspend fun transitionToShadow(
        versionId: String,
        rationale: String,
        actorUid: String,
        actorRole: UserRole
    ): Result<ModelVersionEntity> = runCatching {
        require(actorRole.level >= UserRole.ADMINISTRATOR.level) {
            "RBAC denied: ADMINISTRATOR role or higher is required to move a model to SHADOW."
        }
        val v = db.modelVersionDao().getById(versionId) ?: throw IllegalArgumentException("Model version not found.")
        require(!v.isSyntheticOnly) { "Synthetic-only test models cannot enter SHADOW evaluation." }
        val now = System.currentTimeMillis()
        val updated = v.copy(lifecycleStatus = ModelLifecycleStatus.SHADOW.name)
        db.withTransaction {
            db.modelVersionDao().update(updated)
            db.modelLifecycleHistoryDao().append(
                ModelLifecycleHistoryEntity("lh-${UUID.randomUUID().toString().take(12)}", v.modelId, v.versionId, v.lifecycleStatus, ModelLifecycleStatus.SHADOW.name, rationale, actorUid, actorRole.wireValue, now)
            )
            db.promotionDecisionDao().insert(
                PromotionDecisionEntity("prm-${UUID.randomUUID().toString().take(12)}", v.modelId, v.versionId, null, "MOVE_TO_SHADOW", "EXECUTED", "[]", false, rationale, actorUid, actorRole.wireValue, actorUid, actorRole.wireValue, now, now)
            )
            appendAudit(actorUid, actorRole, "PHASE10_MODEL_SHADOW", "MODEL_VERSION", v.versionId, "SHADOW", rationale, now)
        }
        updated
    }

    suspend fun requestPromotion(
        versionId: String,
        rationale: String,
        actorUid: String,
        actorRole: UserRole
    ): Result<PromotionDecisionEntity> = runCatching {
        require(actorRole.level >= UserRole.ADMINISTRATOR.level) {
            "RBAC denied: ADMINISTRATOR role or higher is required to request model promotion."
        }
        val v = db.modelVersionDao().getById(versionId) ?: throw IllegalArgumentException("Model version not found.")
        val gates = evaluatePromotionGates(versionId)
        val preApprovalGatesPass = gates.filter { it.gateNumber < 8 }.all { it.passed }
        val gatesJson = JSONArray().apply { gates.forEach { put(it.toJson()) } }.toString()
        val now = System.currentTimeMillis()
        val reg = db.modelRegistryDao().getById(v.modelId)

        val decision = PromotionDecisionEntity(
            decisionId = "prm-${UUID.randomUUID().toString().take(12)}",
            modelId = v.modelId,
            versionId = v.versionId,
            previousApprovedVersionId = reg?.approvedVersionId,
            actionType = "REQUEST_PROMOTION",
            decisionStatus = if (preApprovalGatesPass) "PENDING_APPROVAL" else "BLOCKED_BY_GATES",
            gatesChecklistJson = gatesJson,
            allGatesPassed = preApprovalGatesPass,
            rationale = rationale.ifBlank { "Governance promotion request." },
            requestedByUid = actorUid,
            requestedByRole = actorRole.wireValue,
            createdAtMs = now
        )
        db.withTransaction {
            db.promotionDecisionDao().insert(decision)
            appendAudit(actorUid, actorRole, "PHASE10_PROMOTION_REQUESTED", "MODEL_VERSION", v.versionId, decision.decisionStatus, rationale, now)
        }
        decision
    }

    suspend fun approvePromotion(
        versionId: String,
        rationale: String,
        actorUid: String,
        actorRole: UserRole
    ): Result<ModelVersionEntity> = runCatching {
        require(actorRole == UserRole.SUPER_ADMINISTRATOR) {
            "RBAC denied: Only SUPER_ADMINISTRATOR can approve governed production model promotions."
        }
        val v = db.modelVersionDao().getById(versionId) ?: throw IllegalArgumentException("Model version not found.")
        val gates = evaluatePromotionGates(versionId)
        val failingPre = gates.filter { it.gateNumber < 8 && !it.passed }
        if (failingPre.isNotEmpty()) {
            val msg = "Promotion blocked by governance gate(s): ${failingPre.joinToString("; ") { "G${it.gateNumber} ${it.label} (${it.detail})" }}"
            val now = System.currentTimeMillis()
            db.promotionDecisionDao().insert(
                PromotionDecisionEntity(
                    decisionId = "prm-${UUID.randomUUID().toString().take(12)}",
                    modelId = v.modelId,
                    versionId = v.versionId,
                    actionType = "APPROVE",
                    decisionStatus = "BLOCKED_BY_GATES",
                    gatesChecklistJson = JSONArray().apply { gates.forEach { put(it.toJson()) } }.toString(),
                    allGatesPassed = false,
                    rationale = msg,
                    requestedByUid = actorUid,
                    requestedByRole = actorRole.wireValue,
                    decidedByUid = actorUid,
                    decidedByRole = actorRole.wireValue,
                    createdAtMs = now,
                    decidedAtMs = now
                )
            )
            throw IllegalStateException(msg)
        }

        val now = System.currentTimeMillis()
        val reg = db.modelRegistryDao().getById(v.modelId)
        val prevApprovedId = reg?.approvedVersionId
        val approved = v.copy(
            lifecycleStatus = ModelLifecycleStatus.APPROVED.name,
            approvedAtMs = now,
            approvedByUid = actorUid
        )
        db.withTransaction {
            if (prevApprovedId != null && prevApprovedId != v.versionId) {
                db.modelVersionDao().getById(prevApprovedId)?.let { old ->
                    db.modelVersionDao().update(old.copy(lifecycleStatus = ModelLifecycleStatus.RETIRED.name))
                    db.modelLifecycleHistoryDao().append(
                        ModelLifecycleHistoryEntity("lh-${UUID.randomUUID().toString().take(12)}", old.modelId, old.versionId, old.lifecycleStatus, ModelLifecycleStatus.RETIRED.name, "Superseded by approved version ${v.versionId}", actorUid, actorRole.wireValue, now)
                    )
                }
            }
            db.modelVersionDao().update(approved)
            reg?.let {
                db.modelRegistryDao().update(it.copy(approvedVersionId = v.versionId, currentStatus = ModelLifecycleStatus.APPROVED.name, updatedAtMs = now))
            }
            db.modelLifecycleHistoryDao().append(
                ModelLifecycleHistoryEntity("lh-${UUID.randomUUID().toString().take(12)}", v.modelId, v.versionId, v.lifecycleStatus, ModelLifecycleStatus.APPROVED.name, rationale, actorUid, actorRole.wireValue, now)
            )
            db.promotionDecisionDao().insert(
                PromotionDecisionEntity(
                    decisionId = "prm-${UUID.randomUUID().toString().take(12)}",
                    modelId = v.modelId,
                    versionId = v.versionId,
                    previousApprovedVersionId = prevApprovedId,
                    actionType = "APPROVE",
                    decisionStatus = "APPROVED",
                    gatesChecklistJson = JSONArray().apply { gates.forEach { put(it.toJson()) } }.toString(),
                    allGatesPassed = true,
                    rationale = rationale.ifBlank { "All 8 governance gates passed; approved by Super Administrator." },
                    requestedByUid = actorUid,
                    requestedByRole = actorRole.wireValue,
                    decidedByUid = actorUid,
                    decidedByRole = actorRole.wireValue,
                    createdAtMs = now,
                    decidedAtMs = now
                )
            )
            db.performanceLedgerDao().append(
                PerformanceLedgerEntity(
                    ledgerId = "ldg-${UUID.randomUUID().toString().take(12)}",
                    modelId = v.modelId,
                    versionId = v.versionId,
                    entryType = "APPROVAL_DECISION",
                    datasetFingerprint = v.datasetFingerprint,
                    evaluationPeriodLabel = "Approved ${Phase10Utils.formatTimestamp(now)}",
                    sampleSize = 0,
                    metricsJson = v.metricsSummaryJson,
                    baselineComparisonSummary = "Previous approved: ${prevApprovedId ?: "NONE"}",
                    driftFindingsSummary = "Gate verification clean.",
                    approvalDecisionSummary = "APPROVED by $actorUid (${actorRole.wireValue})",
                    retrainingRecommendation = "MONITOR_DRIFT",
                    actorUid = actorUid,
                    recordedAtMs = now
                )
            )
            appendAudit(actorUid, actorRole, "PHASE10_MODEL_APPROVED", "MODEL_VERSION", v.versionId, "APPROVED", rationale, now)
        }
        approved
    }

    suspend fun rejectVersion(
        versionId: String,
        rationale: String,
        actorUid: String,
        actorRole: UserRole
    ): Result<ModelVersionEntity> = runCatching {
        require(actorRole.level >= UserRole.ADMINISTRATOR.level) {
            "RBAC denied: ADMINISTRATOR role or higher is required to reject model versions."
        }
        val v = db.modelVersionDao().getById(versionId) ?: throw IllegalArgumentException("Model version not found.")
        val now = System.currentTimeMillis()
        val updated = v.copy(lifecycleStatus = ModelLifecycleStatus.REJECTED.name, rejectionReason = rationale)
        db.withTransaction {
            db.modelVersionDao().update(updated)
            db.modelLifecycleHistoryDao().append(
                ModelLifecycleHistoryEntity("lh-${UUID.randomUUID().toString().take(12)}", v.modelId, v.versionId, v.lifecycleStatus, ModelLifecycleStatus.REJECTED.name, rationale, actorUid, actorRole.wireValue, now)
            )
            db.promotionDecisionDao().insert(
                PromotionDecisionEntity("prm-${UUID.randomUUID().toString().take(12)}", v.modelId, v.versionId, null, "REJECT", "REJECTED", "[]", false, rationale, actorUid, actorRole.wireValue, actorUid, actorRole.wireValue, now, now)
            )
            appendAudit(actorUid, actorRole, "PHASE10_MODEL_REJECTED", "MODEL_VERSION", v.versionId, "REJECTED", rationale, now)
        }
        updated
    }

    suspend fun rollbackModel(
        modelId: String,
        targetVersionId: String,
        rationale: String,
        actorUid: String,
        actorRole: UserRole
    ): Result<ModelVersionEntity> = runCatching {
        require(actorRole == UserRole.SUPER_ADMINISTRATOR) {
            "RBAC denied: Only SUPER_ADMINISTRATOR can roll back an approved model version."
        }
        val reg = db.modelRegistryDao().getById(modelId) ?: throw IllegalArgumentException("Model registry entry not found.")
        val target = db.modelVersionDao().getById(targetVersionId) ?: throw IllegalArgumentException("Target rollback version not found.")
        require(target.modelId == modelId) { "Target version does not belong to model $modelId." }
        require(!target.isSyntheticOnly) { "Cannot roll back to a synthetic-only test model." }
        require(verifyArtifactIntegrity(target)) { "Rollback blocked: target artifact SHA-256 integrity check failed." }

        val now = System.currentTimeMillis()
        val currentApprovedId = reg.approvedVersionId
        val restored = target.copy(lifecycleStatus = ModelLifecycleStatus.APPROVED.name, approvedAtMs = now, approvedByUid = actorUid)
        db.withTransaction {
            if (currentApprovedId != null && currentApprovedId != targetVersionId) {
                db.modelVersionDao().getById(currentApprovedId)?.let { cur ->
                    db.modelVersionDao().update(cur.copy(lifecycleStatus = ModelLifecycleStatus.RETIRED.name))
                    db.modelLifecycleHistoryDao().append(
                        ModelLifecycleHistoryEntity("lh-${UUID.randomUUID().toString().take(12)}", cur.modelId, cur.versionId, cur.lifecycleStatus, ModelLifecycleStatus.RETIRED.name, "Rolled back to $targetVersionId: $rationale", actorUid, actorRole.wireValue, now)
                    )
                }
            }
            db.modelVersionDao().update(restored)
            db.modelRegistryDao().update(reg.copy(approvedVersionId = targetVersionId, currentStatus = ModelLifecycleStatus.APPROVED.name, updatedAtMs = now))
            db.modelLifecycleHistoryDao().append(
                ModelLifecycleHistoryEntity("lh-${UUID.randomUUID().toString().take(12)}", target.modelId, target.versionId, target.lifecycleStatus, ModelLifecycleStatus.APPROVED.name, "Rollback restored: $rationale", actorUid, actorRole.wireValue, now)
            )
            db.promotionDecisionDao().insert(
                PromotionDecisionEntity("prm-${UUID.randomUUID().toString().take(12)}", modelId, targetVersionId, currentApprovedId, "ROLLBACK", "EXECUTED", "[]", true, rationale, actorUid, actorRole.wireValue, actorUid, actorRole.wireValue, now, now)
            )
            db.performanceLedgerDao().append(
                PerformanceLedgerEntity(
                    ledgerId = "ldg-${UUID.randomUUID().toString().take(12)}",
                    modelId = modelId,
                    versionId = targetVersionId,
                    entryType = "ROLLBACK",
                    datasetFingerprint = target.datasetFingerprint,
                    evaluationPeriodLabel = "Rollback ${Phase10Utils.formatTimestamp(now)}",
                    sampleSize = 0,
                    metricsJson = target.metricsSummaryJson,
                    baselineComparisonSummary = "Restored from ${currentApprovedId ?: "NONE"}",
                    driftFindingsSummary = "Rollback executed.",
                    approvalDecisionSummary = "ROLLBACK by $actorUid",
                    retrainingRecommendation = "INVESTIGATE_PRIOR_VERSION",
                    actorUid = actorUid,
                    recordedAtMs = now
                )
            )
            appendAudit(actorUid, actorRole, "PHASE10_MODEL_ROLLBACK", "MODEL_VERSION", targetVersionId, "APPROVED", rationale, now)
        }
        restored
    }

    // ==================== 6. DRIFT DETECTION & RETRAINING RECOMMENDATIONS ====================

    suspend fun assessDrift(
        versionId: String,
        driftPsiThreshold: Double = 0.20,
        allowSyntheticForTestingOnly: Boolean = false,
        actorUid: String,
        actorRole: UserRole
    ): Result<DriftAssessmentEntity> = runCatching {
        val v = db.modelVersionDao().getById(versionId) ?: throw IllegalArgumentException("Model version not found.")
        val current = splitter.assessAndPrepare(
            categoryScope = v.categoryScope,
            platformScope = v.platformScope,
            allowSyntheticForTestingOnly = allowSyntheticForTestingOnly
        )
        val now = System.currentTimeMillis()
        if (current.eligibleSamples.size < 10) {
            val d = DriftAssessmentEntity(
                driftId = "drf-${UUID.randomUUID().toString().take(12)}",
                modelId = v.modelId,
                versionId = v.versionId,
                referenceFingerprint = v.datasetFingerprint,
                currentFingerprint = current.datasetFingerprint,
                goalRateShift = 0.0,
                outcomePsi = 0.0,
                driftSeverity = DriftSeverity.INSUFFICIENT_DATA.name,
                retrainingRecommended = false,
                explanation = "Insufficient eligible events (${current.eligibleSamples.size}) to compute reliable drift PSI.",
                findingsJson = "[]",
                assessedByUid = actorUid,
                assessedAtMs = now
            )
            db.driftAssessmentDao().insert(d)
            return@runCatching d
        }

        // Compare earlier half (reference) vs recent half (current)
        val mid = current.eligibleSamples.size / 2
        val ref = current.eligibleSamples.subList(0, mid)
        val cur = current.eligibleSamples.subList(mid, current.eligibleSamples.size)

        val refGoals = ref.map { it.totalGoals.toDouble() }.average()
        val curGoals = cur.map { it.totalGoals.toDouble() }.average()
        val goalShift = Phase10Utils.round4(curGoals - refGoals)

        val psi = Phase10Utils.round4(computeOutcomePsi(ref, cur))
        val severity = when {
            psi >= driftPsiThreshold * 1.5 || abs(goalShift) >= 0.75 -> DriftSeverity.CRITICAL
            psi >= driftPsiThreshold || abs(goalShift) >= 0.45 -> DriftSeverity.WARNING
            psi >= driftPsiThreshold * 0.5 || abs(goalShift) >= 0.25 -> DriftSeverity.WATCH
            else -> DriftSeverity.NONE
        }
        val recommendRetrain = (severity == DriftSeverity.WARNING || severity == DriftSeverity.CRITICAL) &&
            current.eligibilityStatus == DatasetEligibilityStatus.ELIGIBLE

        val findings = JSONArray().apply {
            put("Reference window n=${ref.size}, avg total goals=${Phase10Utils.round4(refGoals)}")
            put("Current window n=${cur.size}, avg total goals=${Phase10Utils.round4(curGoals)}")
            put("Outcome PSI=$psi (threshold=$driftPsiThreshold)")
            put("Goal-rate shift=$goalShift")
            if (current.eligibilityStatus != DatasetEligibilityStatus.ELIGIBLE) {
                put("Retraining suppressed because current dataset status is ${current.eligibilityStatus.name}.")
            }
        }.toString()

        val explanation = "Drift=${severity.label} (PSI=$psi, goalShift=$goalShift). " +
            if (recommendRetrain) "Eligible real data available — retraining recommended for human review."
            else "No autonomous retraining triggered."

        val assessment = DriftAssessmentEntity(
            driftId = "drf-${UUID.randomUUID().toString().take(12)}",
            modelId = v.modelId,
            versionId = v.versionId,
            referenceFingerprint = v.datasetFingerprint,
            currentFingerprint = current.datasetFingerprint,
            goalRateShift = goalShift,
            outcomePsi = psi,
            driftSeverity = severity.name,
            retrainingRecommended = recommendRetrain,
            explanation = explanation,
            findingsJson = findings,
            assessedByUid = actorUid,
            assessedAtMs = now
        )
        db.withTransaction {
            db.driftAssessmentDao().insert(assessment)
            db.performanceLedgerDao().append(
                PerformanceLedgerEntity(
                    ledgerId = "ldg-${UUID.randomUUID().toString().take(12)}",
                    modelId = v.modelId,
                    versionId = v.versionId,
                    entryType = if (recommendRetrain) "RETRAINING_RECOMMENDATION" else "DRIFT_CHECK",
                    datasetFingerprint = current.datasetFingerprint,
                    evaluationPeriodLabel = "Drift Check ${Phase10Utils.formatTimestamp(now)}",
                    sampleSize = current.eligibleSamples.size,
                    metricsJson = "{\"psi\":$psi,\"goalRateShift\":$goalShift}",
                    baselineComparisonSummary = "Ref n=${ref.size} vs Cur n=${cur.size}",
                    driftFindingsSummary = explanation,
                    approvalDecisionSummary = "No automatic promotion performed.",
                    retrainingRecommendation = if (recommendRetrain) "RECOMMEND_RETRAIN" else "NO_RETRAIN",
                    actorUid = actorUid,
                    recordedAtMs = now
                )
            )
        }
        assessment
    }

    // ==================== 7. EXPERIMENT CONFIGURATION ====================

    suspend fun saveExperimentConfig(
        config: ExperimentConfigurationEntity,
        actorUid: String,
        actorRole: UserRole
    ): Result<ExperimentConfigurationEntity> = runCatching {
        require(actorRole.level >= UserRole.ADMINISTRATOR.level) {
            "RBAC denied: ADMINISTRATOR role or higher is required to modify experiment configurations."
        }
        val now = System.currentTimeMillis()
        val existing = db.experimentConfigurationDao().getById(config.configId)
        val saved = config.copy(updatedAtMs = now, createdByUid = existing?.createdByUid ?: actorUid)
        if (existing != null) db.experimentConfigurationDao().update(saved) else db.experimentConfigurationDao().insertIgnore(saved)
        appendAudit(actorUid, actorRole, "PHASE10_CONFIG_SAVED", "EXPERIMENT_CONFIG", saved.configId, "SAVED", "alg=${saved.algorithmId}, minSamples=${saved.minRealSamples}, psi=${saved.driftPsiThreshold}", now)
        saved
    }

    private fun computeOutcomePsi(ref: List<EligibleMatchSample>, cur: List<EligibleMatchSample>): Double {
        val eps = 1e-4
        val refN = max(1, ref.size).toDouble()
        val curN = max(1, cur.size).toDouble()
        return OutcomeClass.entries.sumOf { oc ->
            val p = (ref.count { it.outcome == oc } / refN).coerceAtLeast(eps)
            val q = (cur.count { it.outcome == oc } / curN).coerceAtLeast(eps)
            (q - p) * ln(q / p)
        }.coerceAtLeast(0.0)
    }

    private fun writeArtifactSafely(versionId: String, content: String): String {
        val dir = artifactDirProvider().apply { mkdirs() }
        val baseDirPath = dir.canonicalFile.path
        val safeName = versionId.replace(Regex("[^a-zA-Z0-9._-]"), "_") + ".json"
        val target = File(dir, safeName).canonicalFile
        require(target.path.startsWith(baseDirPath + File.separator)) { "Invalid artifact storage path." }
        val temp = File(dir, "$safeName.tmp").canonicalFile
        require(temp.path.startsWith(baseDirPath + File.separator)) { "Invalid temporary artifact path." }
        try {
            temp.writeText(content, Charsets.UTF_8)
            if (target.exists()) target.delete()
            if (!temp.renameTo(target)) {
                temp.copyTo(target, overwrite = true)
                temp.delete()
            }
        } catch (e: Exception) {
            if (temp.exists()) temp.delete()
            throw e
        }
        return target.absolutePath
    }

    private fun mapToJson(map: Map<String, Double>): String = JSONObject().apply {
        map.forEach { (k, v) -> put(k, v) }
    }.toString()

    private suspend fun appendAudit(
        actorUid: String,
        actorRole: UserRole,
        action: String,
        targetType: String,
        targetId: String,
        outcome: String,
        details: String,
        now: Long
    ) {
        db.auditTrailDao().append(
            AuditTrailEntity(
                auditId = "aud-${UUID.randomUUID().toString().take(12)}",
                actorUid = actorUid,
                actorRole = actorRole.wireValue,
                action = action,
                targetType = targetType,
                targetId = targetId,
                outcome = outcome,
                details = Phase10Utils.sanitizeLogText(details),
                createdAtMs = now
            )
        )
    }
}
