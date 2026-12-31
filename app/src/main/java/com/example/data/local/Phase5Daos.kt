package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface PatternDiscoveryDao {
    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(discovery: PatternDiscoveryEntity)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertAll(discoveries: List<PatternDiscoveryEntity>)

    @Query("SELECT * FROM pattern_discoveries ORDER BY discovered_at_ms DESC, frequency_percentage DESC, sample_size DESC")
    fun observeAll(): Flow<List<PatternDiscoveryEntity>>

    @Query("SELECT * FROM pattern_discoveries WHERE category_id = :categoryId OR category_id = 'ALL' ORDER BY frequency_percentage DESC")
    fun observeByCategory(categoryId: String): Flow<List<PatternDiscoveryEntity>>

    @Query("SELECT * FROM pattern_discoveries WHERE platform_scope = :platformScope OR platform_scope = 'ALL' ORDER BY frequency_percentage DESC")
    fun observeByPlatform(platformScope: String): Flow<List<PatternDiscoveryEntity>>

    @Query("SELECT * FROM pattern_discoveries WHERE pattern_id = :patternId LIMIT 1")
    suspend fun getById(patternId: String): PatternDiscoveryEntity?

    @Query("SELECT * FROM pattern_discoveries ORDER BY discovered_at_ms DESC")
    suspend fun getAll(): List<PatternDiscoveryEntity>

    @Query("SELECT COUNT(*) FROM pattern_discoveries")
    suspend fun count(): Int
}

@Dao
interface PatternObservationDao {
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertAll(observations: List<PatternObservationEntity>)

    @Query("SELECT * FROM pattern_observations WHERE pattern_id = :patternId ORDER BY observed_at_ms ASC")
    suspend fun getForPattern(patternId: String): List<PatternObservationEntity>

    @Query("SELECT * FROM pattern_observations ORDER BY observed_at_ms DESC LIMIT :limit")
    fun observeRecent(limit: Int = 200): Flow<List<PatternObservationEntity>>

    @Query("SELECT COUNT(*) FROM pattern_observations")
    suspend fun count(): Int
}

@Dao
interface PatternEvidenceDao {
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertAll(evidenceList: List<PatternEvidenceEntity>)

    @Query("SELECT * FROM pattern_evidence WHERE pattern_id = :patternId ORDER BY created_at_ms ASC")
    suspend fun getForPattern(patternId: String): List<PatternEvidenceEntity>

    @Query("SELECT * FROM pattern_evidence ORDER BY created_at_ms DESC LIMIT :limit")
    fun observeRecent(limit: Int = 300): Flow<List<PatternEvidenceEntity>>

    @Query("SELECT COUNT(*) FROM pattern_evidence")
    suspend fun count(): Int
}

@Dao
interface TeamIntelligenceProfileDao {
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insert(profile: TeamIntelligenceProfileEntity): Long

    @Update
    suspend fun update(profile: TeamIntelligenceProfileEntity)

    suspend fun upsertSafe(profile: TeamIntelligenceProfileEntity) {
        if (insert(profile) == -1L) {
            update(profile)
        }
    }

    @Query("SELECT * FROM team_intelligence_profiles ORDER BY total_events_recorded DESC, team_display_name ASC")
    fun observeAll(): Flow<List<TeamIntelligenceProfileEntity>>

    @Query("SELECT * FROM team_intelligence_profiles WHERE platform_id = :platformId AND category_id = :categoryId ORDER BY total_events_recorded DESC")
    fun observeByPlatformAndCategory(platformId: String, categoryId: String): Flow<List<TeamIntelligenceProfileEntity>>

    @Query("SELECT * FROM team_intelligence_profiles WHERE platform_id = :platformId AND category_id = :categoryId AND team_normalized = :teamNormalized LIMIT 1")
    suspend fun getProfile(platformId: String, categoryId: String, teamNormalized: String): TeamIntelligenceProfileEntity?

    @Query("SELECT * FROM team_intelligence_profiles ORDER BY team_normalized ASC")
    suspend fun getAll(): List<TeamIntelligenceProfileEntity>

    @Query("SELECT COUNT(*) FROM team_intelligence_profiles")
    suspend fun count(): Int
}

@Dao
interface HeadToHeadSummaryDao {
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insert(summary: HeadToHeadSummaryEntity): Long

    @Update
    suspend fun update(summary: HeadToHeadSummaryEntity)

    suspend fun upsertSafe(summary: HeadToHeadSummaryEntity) {
        if (insert(summary) == -1L) {
            update(summary)
        }
    }

    @Query("SELECT * FROM head_to_head_summaries ORDER BY total_meetings DESC, last_calculated_at_ms DESC")
    fun observeAll(): Flow<List<HeadToHeadSummaryEntity>>

    @Query("SELECT * FROM head_to_head_summaries WHERE platform_id = :platformId AND category_id = :categoryId AND ((team_a_normalized = :teamA AND team_b_normalized = :teamB) OR (team_a_normalized = :teamB AND team_b_normalized = :teamA)) LIMIT 1")
    suspend fun getSummary(platformId: String, categoryId: String, teamA: String, teamB: String): HeadToHeadSummaryEntity?

    @Query("SELECT * FROM head_to_head_summaries ORDER BY total_meetings DESC")
    suspend fun getAll(): List<HeadToHeadSummaryEntity>

    @Query("SELECT COUNT(*) FROM head_to_head_summaries")
    suspend fun count(): Int
}

@Dao
interface SequenceDiscoveryDao {
    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(sequence: SequenceDiscoveryEntity)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertAll(sequences: List<SequenceDiscoveryEntity>)

    @Query("SELECT * FROM sequence_discoveries ORDER BY sequence_length DESC, occurrences_count DESC")
    fun observeAll(): Flow<List<SequenceDiscoveryEntity>>

    @Query("SELECT * FROM sequence_discoveries ORDER BY discovered_at_ms DESC")
    suspend fun getAll(): List<SequenceDiscoveryEntity>

    @Query("SELECT COUNT(*) FROM sequence_discoveries")
    suspend fun count(): Int
}

@Dao
interface AnomalyRecordDao {
    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(anomaly: AnomalyRecordEntity)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertAll(anomalies: List<AnomalyRecordEntity>)

    @Query("SELECT * FROM anomaly_records ORDER BY detected_at_ms DESC")
    fun observeAll(): Flow<List<AnomalyRecordEntity>>

    @Query("SELECT * FROM anomaly_records ORDER BY detected_at_ms DESC")
    suspend fun getAll(): List<AnomalyRecordEntity>

    @Query("SELECT COUNT(*) FROM anomaly_records")
    suspend fun count(): Int
}

@Dao
interface AnalysisExecutionHistoryDao {
    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(history: AnalysisExecutionHistoryEntity)

    @Update
    suspend fun update(history: AnalysisExecutionHistoryEntity)

    @Query("SELECT * FROM analysis_execution_history ORDER BY started_at_ms DESC")
    fun observeAll(): Flow<List<AnalysisExecutionHistoryEntity>>

    @Query("SELECT * FROM analysis_execution_history WHERE execution_status = 'COMPLETED' ORDER BY completed_at_ms DESC LIMIT 1")
    suspend fun getLatestCompleted(): AnalysisExecutionHistoryEntity?

    @Query("SELECT * FROM analysis_execution_history ORDER BY started_at_ms DESC LIMIT 1")
    suspend fun getLatest(): AnalysisExecutionHistoryEntity?

    @Query("SELECT * FROM analysis_execution_history ORDER BY started_at_ms DESC")
    suspend fun getAll(): List<AnalysisExecutionHistoryEntity>

    @Query("SELECT COUNT(*) FROM analysis_execution_history")
    suspend fun count(): Int
}
