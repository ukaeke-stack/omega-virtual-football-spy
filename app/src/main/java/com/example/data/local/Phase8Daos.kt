package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

@Dao
interface CrossPlatformEventIdentityDao {
    @Query("SELECT * FROM cross_platform_event_identities ORDER BY updated_at_ms DESC LIMIT :limit")
    fun observeAll(limit: Int = 200): Flow<List<CrossPlatformEventIdentityEntity>>

    @Query("SELECT * FROM cross_platform_event_identities WHERE identity_status = 'ACTIVE_APPROVED' ORDER BY updated_at_ms DESC")
    suspend fun getActiveApproved(): List<CrossPlatformEventIdentityEntity>

    @Query("SELECT * FROM cross_platform_event_identities WHERE identity_id = :identityId LIMIT 1")
    suspend fun getById(identityId: String): CrossPlatformEventIdentityEntity?

    @Query("SELECT COUNT(*) FROM cross_platform_event_identities WHERE identity_status = 'ACTIVE_APPROVED'")
    suspend fun countActiveApproved(): Int

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(identity: CrossPlatformEventIdentityEntity)

    @Update
    suspend fun update(identity: CrossPlatformEventIdentityEntity)
}

@Dao
interface CrossPlatformMatchCandidateDao {
    @Query("SELECT * FROM cross_platform_match_candidates ORDER BY confidence_score DESC, updated_at_ms DESC LIMIT :limit")
    fun observeAll(limit: Int = 300): Flow<List<CrossPlatformMatchCandidateEntity>>

    @Query("SELECT * FROM cross_platform_match_candidates ORDER BY confidence_score DESC, updated_at_ms DESC")
    suspend fun getAll(): List<CrossPlatformMatchCandidateEntity>

    @Query("SELECT * FROM cross_platform_match_candidates WHERE candidate_id = :candidateId LIMIT 1")
    suspend fun getById(candidateId: String): CrossPlatformMatchCandidateEntity?

    @Query("SELECT * FROM cross_platform_match_candidates WHERE pair_key = :pairKey LIMIT 1")
    suspend fun getByPairKey(pairKey: String): CrossPlatformMatchCandidateEntity?

    @Query("SELECT * FROM cross_platform_match_candidates WHERE review_status IN ('PENDING_REVIEW', 'FURTHER_REVIEW_REQUESTED') ORDER BY is_ambiguous DESC, confidence_score DESC")
    suspend fun getUnresolved(): List<CrossPlatformMatchCandidateEntity>

    @Query("SELECT COUNT(*) FROM cross_platform_match_candidates WHERE review_status IN ('PENDING_REVIEW', 'FURTHER_REVIEW_REQUESTED')")
    suspend fun countUnresolved(): Int

    @Query("SELECT COUNT(*) FROM cross_platform_match_candidates WHERE review_status = 'APPROVED'")
    suspend fun countApproved(): Int

    @Query("SELECT COUNT(*) FROM cross_platform_match_candidates")
    suspend fun count(): Int

    @Upsert
    suspend fun upsert(candidate: CrossPlatformMatchCandidateEntity)

    @Update
    suspend fun update(candidate: CrossPlatformMatchCandidateEntity)
}

@Dao
interface ApprovedIdentityRelationshipDao {
    @Query("SELECT * FROM approved_identity_relationships WHERE relationship_status = 'APPROVED' ORDER BY linked_at_ms DESC LIMIT :limit")
    fun observeActive(limit: Int = 300): Flow<List<ApprovedIdentityRelationshipEntity>>

    @Query("SELECT * FROM approved_identity_relationships WHERE identity_id = :identityId")
    suspend fun getForIdentity(identityId: String): List<ApprovedIdentityRelationshipEntity>

    @Query("SELECT * FROM approved_identity_relationships WHERE relationship_status = 'APPROVED'")
    suspend fun getAllActive(): List<ApprovedIdentityRelationshipEntity>

    @Query("SELECT COUNT(*) FROM approved_identity_relationships WHERE relationship_status = 'APPROVED'")
    suspend fun countActive(): Int

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertIgnore(rel: ApprovedIdentityRelationshipEntity): Long

    @Update
    suspend fun update(rel: ApprovedIdentityRelationshipEntity)
}

@Dao
interface CrossPlatformMatchEvidenceDao {
    @Query("SELECT * FROM cross_platform_match_evidence WHERE candidate_id = :candidateId ORDER BY contribution DESC")
    suspend fun getForCandidate(candidateId: String): List<CrossPlatformMatchEvidenceEntity>

    @Query("SELECT * FROM cross_platform_match_evidence ORDER BY recorded_at_ms DESC LIMIT :limit")
    fun observeRecent(limit: Int = 300): Flow<List<CrossPlatformMatchEvidenceEntity>>

    @Query("DELETE FROM cross_platform_match_evidence WHERE candidate_id = :candidateId")
    suspend fun replaceClearForCandidate(candidateId: String)

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertAll(items: List<CrossPlatformMatchEvidenceEntity>)
}

@Dao
interface CrossPlatformComparisonExecutionDao {
    @Query("SELECT * FROM cross_platform_comparison_executions ORDER BY started_at_ms DESC LIMIT :limit")
    fun observeRecent(limit: Int = 50): Flow<List<CrossPlatformComparisonExecutionEntity>>

    @Query("SELECT * FROM cross_platform_comparison_executions ORDER BY started_at_ms DESC LIMIT 1")
    suspend fun getLatest(): CrossPlatformComparisonExecutionEntity?

    @Query("SELECT COUNT(*) FROM cross_platform_comparison_executions")
    suspend fun count(): Int

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(exec: CrossPlatformComparisonExecutionEntity)
}

@Dao
interface EventDiscrepancyRecordDao {
    @Query("SELECT * FROM event_discrepancy_records ORDER BY detected_at_ms DESC LIMIT :limit")
    fun observeRecent(limit: Int = 300): Flow<List<EventDiscrepancyRecordEntity>>

    @Query("SELECT * FROM event_discrepancy_records ORDER BY detected_at_ms DESC")
    suspend fun getAll(): List<EventDiscrepancyRecordEntity>

    @Query("SELECT COUNT(*) FROM event_discrepancy_records")
    suspend fun count(): Int

    @Query("SELECT COUNT(*) FROM event_discrepancy_records WHERE discrepancy_type IN ('SCORE_DISCREPANCY', 'FINAL_SCORE_DISCREPANCY', 'CONFLICTING_OBSERVATION')")
    suspend fun countScoreConflicts(): Int

    @Query("DELETE FROM event_discrepancy_records WHERE execution_id = :executionId")
    suspend fun deleteForExecution(executionId: String)

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertAll(items: List<EventDiscrepancyRecordEntity>)
}

@Dao
interface ObservationSynchronizationDao {
    @Query("SELECT * FROM observation_synchronization_measurements ORDER BY measured_at_ms DESC LIMIT :limit")
    fun observeRecent(limit: Int = 250): Flow<List<ObservationSynchronizationEntity>>

    @Query("SELECT * FROM observation_synchronization_measurements ORDER BY measured_at_ms DESC")
    suspend fun getAll(): List<ObservationSynchronizationEntity>

    @Query("SELECT COUNT(*) FROM observation_synchronization_measurements")
    suspend fun count(): Int

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertAll(items: List<ObservationSynchronizationEntity>)
}

@Dao
interface PlatformCoverageAssessmentDao {
    @Query("SELECT * FROM platform_coverage_assessments ORDER BY assessed_at_ms DESC, platform_name ASC LIMIT :limit")
    fun observeRecent(limit: Int = 100): Flow<List<PlatformCoverageAssessmentEntity>>

    @Query("SELECT * FROM platform_coverage_assessments WHERE assessed_at_ms = (SELECT MAX(assessed_at_ms) FROM platform_coverage_assessments) ORDER BY platform_name ASC")
    suspend fun getLatestSnapshot(): List<PlatformCoverageAssessmentEntity>

    @Query("SELECT * FROM platform_coverage_assessments WHERE platform_id = :platformId ORDER BY assessed_at_ms DESC LIMIT 1")
    suspend fun getLatestForPlatform(platformId: String): PlatformCoverageAssessmentEntity?

    @Query("SELECT COUNT(*) FROM platform_coverage_assessments")
    suspend fun count(): Int

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertAll(items: List<PlatformCoverageAssessmentEntity>)
}

@Dao
interface CrossPlatformReviewDecisionDao {
    @Query("SELECT * FROM cross_platform_review_decisions ORDER BY decided_at_ms DESC LIMIT :limit")
    fun observeRecent(limit: Int = 200): Flow<List<CrossPlatformReviewDecisionEntity>>

    @Query("SELECT * FROM cross_platform_review_decisions WHERE candidate_id = :candidateId ORDER BY decided_at_ms DESC")
    suspend fun getForCandidate(candidateId: String): List<CrossPlatformReviewDecisionEntity>

    @Query("SELECT COUNT(*) FROM cross_platform_review_decisions")
    suspend fun count(): Int

    // Append-only immutable review decision history
    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun append(decision: CrossPlatformReviewDecisionEntity)
}

@Dao
interface CrossPlatformIntelligenceReportDao {
    @Query("SELECT * FROM cross_platform_intelligence_reports ORDER BY generated_at_ms DESC LIMIT :limit")
    fun observeRecent(limit: Int = 50): Flow<List<CrossPlatformIntelligenceReportEntity>>

    @Query("SELECT * FROM cross_platform_intelligence_reports WHERE report_id = :reportId LIMIT 1")
    suspend fun getById(reportId: String): CrossPlatformIntelligenceReportEntity?

    @Query("SELECT COUNT(*) FROM cross_platform_intelligence_reports")
    suspend fun count(): Int

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(report: CrossPlatformIntelligenceReportEntity)
}
