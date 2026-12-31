package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface StatisticalAnalysisConfigDao {
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insert(config: StatisticalAnalysisConfigEntity): Long

    @Query("SELECT * FROM statistical_analysis_configs WHERE config_id = :configId LIMIT 1")
    suspend fun getById(configId: String): StatisticalAnalysisConfigEntity?

    @Query("SELECT * FROM statistical_analysis_configs ORDER BY created_at_ms DESC LIMIT :limit")
    fun observeRecent(limit: Int = 50): Flow<List<StatisticalAnalysisConfigEntity>>

    @Query("SELECT COUNT(*) FROM statistical_analysis_configs")
    suspend fun count(): Int
}

@Dao
interface StatisticalAnalysisExecutionDao {
    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(execution: StatisticalAnalysisExecutionEntity)

    @Query("SELECT * FROM statistical_analysis_executions ORDER BY started_at_ms DESC LIMIT :limit")
    fun observeRecent(limit: Int = 100): Flow<List<StatisticalAnalysisExecutionEntity>>

    @Query("SELECT * FROM statistical_analysis_executions WHERE execution_status = 'COMPLETED' ORDER BY completed_at_ms DESC LIMIT 1")
    suspend fun getLatestCompleted(): StatisticalAnalysisExecutionEntity?

    @Query("SELECT * FROM statistical_analysis_executions ORDER BY started_at_ms DESC")
    suspend fun getAll(): List<StatisticalAnalysisExecutionEntity>

    @Query("SELECT COUNT(*) FROM statistical_analysis_executions")
    suspend fun count(): Int
}

@Dao
interface StatisticalResultSummaryDao {
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertAll(summaries: List<StatisticalResultSummaryEntity>)

    @Query("SELECT * FROM statistical_result_summaries ORDER BY computed_at_ms DESC LIMIT :limit")
    fun observeRecent(limit: Int = 100): Flow<List<StatisticalResultSummaryEntity>>

    @Query("SELECT * FROM statistical_result_summaries WHERE execution_id = :executionId")
    suspend fun getForExecution(executionId: String): List<StatisticalResultSummaryEntity>

    @Query("SELECT COUNT(*) FROM statistical_result_summaries")
    suspend fun count(): Int
}

@Dao
interface StatisticalDistributionDao {
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertAll(distributions: List<StatisticalDistributionEntity>)

    @Query("SELECT * FROM statistical_distributions ORDER BY computed_at_ms DESC LIMIT :limit")
    fun observeRecent(limit: Int = 200): Flow<List<StatisticalDistributionEntity>>

    @Query("SELECT * FROM statistical_distributions WHERE execution_id = :executionId")
    suspend fun getForExecution(executionId: String): List<StatisticalDistributionEntity>

    @Query("SELECT COUNT(*) FROM statistical_distributions")
    suspend fun count(): Int
}

@Dao
interface BayesianAnalysisResultDao {
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertAll(results: List<BayesianAnalysisResultEntity>)

    @Query("SELECT * FROM bayesian_analysis_results ORDER BY computed_at_ms DESC LIMIT :limit")
    fun observeRecent(limit: Int = 200): Flow<List<BayesianAnalysisResultEntity>>

    @Query("SELECT * FROM bayesian_analysis_results WHERE execution_id = :executionId")
    suspend fun getForExecution(executionId: String): List<BayesianAnalysisResultEntity>

    @Query("SELECT COUNT(*) FROM bayesian_analysis_results")
    suspend fun count(): Int
}

@Dao
interface TemporalAnalysisResultDao {
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertAll(results: List<TemporalAnalysisResultEntity>)

    @Query("SELECT * FROM temporal_analysis_results ORDER BY computed_at_ms DESC LIMIT :limit")
    fun observeRecent(limit: Int = 100): Flow<List<TemporalAnalysisResultEntity>>

    @Query("SELECT * FROM temporal_analysis_results WHERE execution_id = :executionId")
    suspend fun getForExecution(executionId: String): List<TemporalAnalysisResultEntity>

    @Query("SELECT COUNT(*) FROM temporal_analysis_results")
    suspend fun count(): Int
}

@Dao
interface TransitionAnalysisResultDao {
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertAll(results: List<TransitionAnalysisResultEntity>)

    @Query("SELECT * FROM transition_analysis_results ORDER BY computed_at_ms DESC LIMIT :limit")
    fun observeRecent(limit: Int = 150): Flow<List<TransitionAnalysisResultEntity>>

    @Query("SELECT * FROM transition_analysis_results WHERE execution_id = :executionId")
    suspend fun getForExecution(executionId: String): List<TransitionAnalysisResultEntity>

    @Query("SELECT COUNT(*) FROM transition_analysis_results")
    suspend fun count(): Int
}

@Dao
interface StatisticalAnomalyResultDao {
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertAll(anomalies: List<StatisticalAnomalyResultEntity>)

    @Query("SELECT * FROM statistical_anomaly_results ORDER BY detected_at_ms DESC LIMIT :limit")
    fun observeRecent(limit: Int = 200): Flow<List<StatisticalAnomalyResultEntity>>

    @Query("SELECT * FROM statistical_anomaly_results WHERE execution_id = :executionId")
    suspend fun getForExecution(executionId: String): List<StatisticalAnomalyResultEntity>

    @Query("SELECT COUNT(*) FROM statistical_anomaly_results")
    suspend fun count(): Int
}

@Dao
interface MonteCarloSimulationDao {
    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(simulation: MonteCarloSimulationEntity)

    @Query("SELECT * FROM monte_carlo_simulations ORDER BY executed_at_ms DESC LIMIT :limit")
    fun observeRecent(limit: Int = 50): Flow<List<MonteCarloSimulationEntity>>

    @Query("SELECT * FROM monte_carlo_simulations WHERE simulation_id = :simulationId LIMIT 1")
    suspend fun getById(simulationId: String): MonteCarloSimulationEntity?

    @Query("SELECT COUNT(*) FROM monte_carlo_simulations")
    suspend fun count(): Int
}
