package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

// ==================== PHASE 10 DAOs (Schema v11) ====================

@Dao
interface ModelRegistryDao {
    @Query("SELECT * FROM model_registry ORDER BY updated_at_ms DESC")
    fun observeAll(): Flow<List<ModelRegistryEntity>>

    @Query("SELECT * FROM model_registry ORDER BY updated_at_ms DESC")
    suspend fun getAll(): List<ModelRegistryEntity>

    @Query("SELECT * FROM model_registry WHERE model_id = :modelId LIMIT 1")
    suspend fun getById(modelId: String): ModelRegistryEntity?

    @Query("SELECT COUNT(*) FROM model_registry")
    suspend fun count(): Int

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(entity: ModelRegistryEntity)

    @Update
    suspend fun update(entity: ModelRegistryEntity)
}

@Dao
interface ModelVersionDao {
    @Query("SELECT * FROM model_versions ORDER BY created_at_ms DESC")
    fun observeAll(): Flow<List<ModelVersionEntity>>

    @Query("SELECT * FROM model_versions ORDER BY created_at_ms DESC")
    suspend fun getAll(): List<ModelVersionEntity>

    @Query("SELECT * FROM model_versions WHERE model_id = :modelId ORDER BY version_number DESC")
    suspend fun getForModel(modelId: String): List<ModelVersionEntity>

    @Query("SELECT * FROM model_versions WHERE version_id = :versionId LIMIT 1")
    suspend fun getById(versionId: String): ModelVersionEntity?

    @Query("SELECT * FROM model_versions WHERE lifecycle_status = :status ORDER BY created_at_ms DESC")
    suspend fun getByStatus(status: String): List<ModelVersionEntity>

    @Query("SELECT COUNT(*) FROM model_versions")
    suspend fun count(): Int

    // Immutable insert: ABORT prevents silent overwriting of historical model versions
    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(entity: ModelVersionEntity)

    @Update
    suspend fun update(entity: ModelVersionEntity)
}

@Dao
interface DatasetSnapshotDao {
    @Query("SELECT * FROM dataset_snapshots ORDER BY created_at_ms DESC")
    fun observeAll(): Flow<List<DatasetSnapshotEntity>>

    @Query("SELECT * FROM dataset_snapshots ORDER BY created_at_ms DESC")
    suspend fun getAll(): List<DatasetSnapshotEntity>

    @Query("SELECT * FROM dataset_snapshots WHERE snapshot_id = :snapshotId LIMIT 1")
    suspend fun getById(snapshotId: String): DatasetSnapshotEntity?

    @Query("SELECT COUNT(*) FROM dataset_snapshots")
    suspend fun count(): Int

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(entity: DatasetSnapshotEntity)
}

@Dao
interface DatasetEligibilityAssessmentDao {
    @Query("SELECT * FROM dataset_eligibility_assessments ORDER BY assessed_at_ms DESC")
    fun observeAll(): Flow<List<DatasetEligibilityAssessmentEntity>>

    @Query("SELECT * FROM dataset_eligibility_assessments ORDER BY assessed_at_ms DESC LIMIT :limit")
    suspend fun getRecent(limit: Int = 25): List<DatasetEligibilityAssessmentEntity>

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(entity: DatasetEligibilityAssessmentEntity)
}

@Dao
interface ExperimentConfigurationDao {
    @Query("SELECT * FROM experiment_configurations ORDER BY is_default DESC, updated_at_ms DESC")
    fun observeAll(): Flow<List<ExperimentConfigurationEntity>>

    @Query("SELECT * FROM experiment_configurations ORDER BY is_default DESC, updated_at_ms DESC")
    suspend fun getAll(): List<ExperimentConfigurationEntity>

    @Query("SELECT * FROM experiment_configurations WHERE config_id = :configId LIMIT 1")
    suspend fun getById(configId: String): ExperimentConfigurationEntity?

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertIgnore(entity: ExperimentConfigurationEntity)

    @Update
    suspend fun update(entity: ExperimentConfigurationEntity)

    @Query("DELETE FROM experiment_configurations WHERE config_id = :configId")
    suspend fun deleteById(configId: String)
}

@Dao
interface TrainingExecutionDao {
    @Query("SELECT * FROM training_executions ORDER BY started_at_ms DESC")
    fun observeAll(): Flow<List<TrainingExecutionEntity>>

    @Query("SELECT * FROM training_executions ORDER BY started_at_ms DESC LIMIT :limit")
    suspend fun getRecent(limit: Int = 50): List<TrainingExecutionEntity>

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(entity: TrainingExecutionEntity)

    @Update
    suspend fun update(entity: TrainingExecutionEntity)
}

@Dao
interface ModelEvaluationResultDao {
    @Query("SELECT * FROM model_evaluation_results ORDER BY evaluated_at_ms DESC")
    fun observeAll(): Flow<List<ModelEvaluationResultEntity>>

    @Query("SELECT * FROM model_evaluation_results WHERE version_id = :versionId ORDER BY evaluated_at_ms DESC")
    suspend fun getForVersion(versionId: String): List<ModelEvaluationResultEntity>

    @Query("SELECT * FROM model_evaluation_results ORDER BY evaluated_at_ms DESC LIMIT :limit")
    suspend fun getRecent(limit: Int = 50): List<ModelEvaluationResultEntity>

    // Immutable evaluation records
    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(entity: ModelEvaluationResultEntity)
}

@Dao
interface ModelCompetitionResultDao {
    @Query("SELECT * FROM model_competition_results ORDER BY compared_at_ms DESC")
    fun observeAll(): Flow<List<ModelCompetitionResultEntity>>

    @Query("SELECT * FROM model_competition_results ORDER BY compared_at_ms DESC LIMIT :limit")
    suspend fun getRecent(limit: Int = 25): List<ModelCompetitionResultEntity>

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(entity: ModelCompetitionResultEntity)
}

@Dao
interface PerformanceLedgerDao {
    @Query("SELECT * FROM performance_ledger ORDER BY recorded_at_ms DESC")
    fun observeAll(): Flow<List<PerformanceLedgerEntity>>

    @Query("SELECT * FROM performance_ledger ORDER BY recorded_at_ms DESC LIMIT :limit")
    suspend fun getRecent(limit: Int = 100): List<PerformanceLedgerEntity>

    // Append-only ledger: ABORT guarantees immutability
    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun append(entity: PerformanceLedgerEntity)
}

@Dao
interface DriftAssessmentDao {
    @Query("SELECT * FROM drift_assessments ORDER BY assessed_at_ms DESC")
    fun observeAll(): Flow<List<DriftAssessmentEntity>>

    @Query("SELECT * FROM drift_assessments ORDER BY assessed_at_ms DESC LIMIT :limit")
    suspend fun getRecent(limit: Int = 50): List<DriftAssessmentEntity>

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(entity: DriftAssessmentEntity)
}

@Dao
interface PromotionDecisionDao {
    @Query("SELECT * FROM promotion_decisions ORDER BY created_at_ms DESC")
    fun observeAll(): Flow<List<PromotionDecisionEntity>>

    @Query("SELECT * FROM promotion_decisions ORDER BY created_at_ms DESC LIMIT :limit")
    suspend fun getRecent(limit: Int = 50): List<PromotionDecisionEntity>

    @Query("SELECT * FROM promotion_decisions WHERE decision_id = :decisionId LIMIT 1")
    suspend fun getById(decisionId: String): PromotionDecisionEntity?

    @Query("SELECT * FROM promotion_decisions WHERE decision_status = 'PENDING_APPROVAL' ORDER BY created_at_ms DESC")
    suspend fun getPending(): List<PromotionDecisionEntity>

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(entity: PromotionDecisionEntity)

    @Update
    suspend fun update(entity: PromotionDecisionEntity)
}

@Dao
interface ModelLifecycleHistoryDao {
    @Query("SELECT * FROM model_lifecycle_history ORDER BY transitioned_at_ms DESC")
    fun observeAll(): Flow<List<ModelLifecycleHistoryEntity>>

    @Query("SELECT * FROM model_lifecycle_history WHERE version_id = :versionId ORDER BY transitioned_at_ms DESC")
    suspend fun getForVersion(versionId: String): List<ModelLifecycleHistoryEntity>

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun append(entity: ModelLifecycleHistoryEntity)
}
