package com.example.data.phase8

import androidx.room.withTransaction
import com.example.data.local.ApprovedIdentityRelationshipEntity
import com.example.data.local.AuditTrailEntity
import com.example.data.local.CrossPlatformComparisonExecutionEntity
import com.example.data.local.CrossPlatformEventIdentityEntity
import com.example.data.local.CrossPlatformIntelligenceReportEntity
import com.example.data.local.CrossPlatformMatchCandidateEntity
import com.example.data.local.CrossPlatformMatchEvidenceEntity
import com.example.data.local.CrossPlatformReviewDecisionEntity
import com.example.data.local.EventDiscrepancyRecordEntity
import com.example.data.local.HistoricalEventRecordEntity
import com.example.data.local.NormalizedEventEntity
import com.example.data.local.ObservationSynchronizationEntity
import com.example.data.local.OmegaDatabase
import com.example.data.local.PlatformCoverageAssessmentEntity
import com.example.data.local.SystemActivityEntity
import com.example.data.model.ActivitySeverity
import com.example.data.model.EventVerificationStatus
import com.example.data.model.PlatformConnectionStatus
import com.example.data.model.UserRole
import com.example.data.phase6.StatisticalIntelligenceEngine
import java.util.Locale
import java.util.UUID
import kotlin.math.abs
import org.json.JSONArray
import org.json.JSONObject

/**
 * Orchestrates Phase 8 Cross-Platform Intelligence:
 * - Full correlation scan across Historical Vault (falling back to Phase 3 normalized events if unarchived).
 * - Discrepancy detection & synchronization analysis without modifying Phase 3/4 originals.
 * - Platform coverage & reliability snapshot persistence.
 * - Transactional, RBAC-enforced, append-only manual identity review & governance.
 * - Evidence-backed cross-platform pattern intelligence reusing Phase 5 & Phase 6.
 * - Visual network graph snapshot generation.
 * - CSV & JSON intelligence report generation with full provenance, exclusions, and SHA-256 checksums.
 */
class CrossPlatformIntelligenceCoordinator(
    private val db: OmegaDatabase,
    private val statisticalEngine: StatisticalIntelligenceEngine = StatisticalIntelligenceEngine(db)
) {

    suspend fun runCrossPlatformAnalysis(
        platformFilter: String? = null,
        categoryFilter: String? = null,
        scopeType: String = "FULL_SCAN",
        actorUid: String,
        actorRole: UserRole
    ): Result<CrossPlatformComparisonExecutionEntity> {
        if (!actorRole.canOperateObservations()) {
            return Result.failure(
                SecurityException("Role '${actorRole.label}' cannot execute cross-platform correlation scans.")
            )
        }

        val startMs = System.currentTimeMillis()
        val executionId = "cpexec-${UUID.randomUUID().toString().take(12)}"

        return try {
            val allPlatforms = db.platformDao().getAll()
            val allHistorical = db.historicalEventRecordDao().getAll()
            val allNormalized = db.normalizedEventDao().getAll()
            val existingP3Matches = db.eventIdentityMatchDao().observeAll(500).let { _ ->
                // Read existing Phase 3 matches via helper
                allNormalized.flatMap { db.eventIdentityMatchDao().getForEvent(it.normalizedEventId) }
                    .distinctBy { it.matchId }
            }

            // Build event snapshots strictly preserving original platform IDs & timestamps
            val snapshots = buildSnapshots(allHistorical, allNormalized, platformFilter, categoryFilter)
            val fingerprint = Phase8Utils.sha256(
                snapshots.map { "${it.eventId}:${it.platformId}:${it.categoryId}:${it.scoreText}:${it.eventStatusNormalized}" }
                    .sorted().joinToString("\n")
            ).take(24)

            val evaluatedPairs = CrossPlatformMatchingEngine.evaluateAllPairs(snapshots, existingP3Matches)
            val byId = snapshots.associateBy { it.eventId }

            val discrepancies = mutableListOf<EventDiscrepancyRecordEntity>()
            val syncMeasurements = mutableListOf<ObservationSynchronizationEntity>()
            var candidatesPersisted = 0
            var ambiguousCount = 0
            var approvedCompared = 0

            val now = System.currentTimeMillis()

            db.withTransaction {
                // Persist / update candidates while NEVER overwriting existing manual review decisions
                for (pair in evaluatedPairs) {
                    val existing = db.crossPlatformMatchCandidateDao().getByPairKey(pair.pairKey)
                    val candidateId = existing?.candidateId ?: "cand-${UUID.randomUUID().toString().take(12)}"

                    val effectiveReviewStatus = existing?.reviewStatus ?: MatchReviewStatus.PENDING_REVIEW.name
                    val effectiveClassification = when (existing?.reviewStatus) {
                        MatchReviewStatus.REJECTED.name -> CrossPlatformMatchClassification.REJECTED_MATCH.name
                        MatchReviewStatus.APPROVED.name -> existing.matchClassification
                        else -> pair.classification.name
                    }
                    val effectiveIdentityId = existing?.identityId

                    val entity = CrossPlatformMatchCandidateEntity(
                        candidateId = candidateId,
                        pairKey = pair.pairKey,
                        categoryId = pair.eventA.categoryId,
                        platformAId = pair.eventA.platformId,
                        platformBId = pair.eventB.platformId,
                        eventAId = pair.eventA.eventId,
                        eventBId = pair.eventB.eventId,
                        sourceEventAId = pair.eventA.sourceEventId,
                        sourceEventBId = pair.eventB.sourceEventId,
                        eventALabel = pair.eventA.displayLabel,
                        eventBLabel = pair.eventB.displayLabel,
                        matchClassification = effectiveClassification,
                        confidenceScore = pair.confidenceScore,
                        isAmbiguous = pair.isAmbiguous,
                        ambiguityNotes = pair.ambiguityNotes,
                        reviewStatus = effectiveReviewStatus,
                        identityId = effectiveIdentityId,
                        scoreBreakdownJson = pair.scoreBreakdownJson,
                        evidenceSummary = pair.evidenceSummary,
                        lastReviewedByUid = existing?.lastReviewedByUid,
                        lastReviewedByRole = existing?.lastReviewedByRole,
                        lastReviewNotes = existing?.lastReviewNotes,
                        lastReviewedAtMs = existing?.lastReviewedAtMs,
                        createdAtMs = existing?.createdAtMs ?: now,
                        updatedAtMs = now
                    )
                    db.crossPlatformMatchCandidateDao().upsert(entity)
                    db.crossPlatformMatchEvidenceDao().replaceClearForCandidate(candidateId)
                    db.crossPlatformMatchEvidenceDao().insertAll(
                        pair.evidence.map { ev ->
                            CrossPlatformMatchEvidenceEntity(
                                evidenceId = "ev-${UUID.randomUUID().toString().take(12)}",
                                candidateId = candidateId,
                                evidenceType = ev.evidenceType,
                                valueA = ev.valueA,
                                valueB = ev.valueB,
                                weightApplied = ev.weightApplied,
                                contribution = ev.contribution,
                                isSupporting = ev.isSupporting,
                                notes = ev.notes,
                                recordedAtMs = now
                            )
                        }
                    )
                    candidatesPersisted++
                    if (pair.isAmbiguous) ambiguousCount++

                    // Compare & measure sync for approved identities or reliable (>= MODERATE) non-rejected matches
                    val shouldCompare = effectiveReviewStatus == MatchReviewStatus.APPROVED.name ||
                        (effectiveReviewStatus != MatchReviewStatus.REJECTED.name &&
                            pair.classification in setOf(
                                CrossPlatformMatchClassification.EXACT_MATCH,
                                CrossPlatformMatchClassification.HIGH_CONFIDENCE_CANDIDATE,
                                CrossPlatformMatchClassification.MODERATE_CONFIDENCE_CANDIDATE
                            ))

                    if (shouldCompare) {
                        if (effectiveReviewStatus == MatchReviewStatus.APPROVED.name) approvedCompared++
                        val aSnap = byId[pair.eventA.eventId] ?: pair.eventA
                        val bSnap = byId[pair.eventB.eventId] ?: pair.eventB
                        discrepancies.addAll(
                            CrossPlatformComparisonAndSyncEngine.compareEvents(
                                executionId = executionId,
                                candidateId = candidateId,
                                identityId = effectiveIdentityId,
                                eventA = aSnap,
                                eventB = bSnap,
                                nowMs = now
                            )
                        )
                        val obsA = if (aSnap.sourceTable == "HISTORICAL_VAULT") {
                            db.historicalObservationDao().getForEvent(aSnap.eventId)
                        } else emptyList()
                        val obsB = if (bSnap.sourceTable == "HISTORICAL_VAULT") {
                            db.historicalObservationDao().getForEvent(bSnap.eventId)
                        } else emptyList()
                        syncMeasurements.add(
                            CrossPlatformComparisonAndSyncEngine.measureSynchronization(
                                executionId = executionId,
                                candidateId = candidateId,
                                identityId = effectiveIdentityId,
                                eventA = aSnap,
                                eventB = bSnap,
                                obsA = obsA,
                                obsB = obsB,
                                nowMs = now
                            )
                        )
                    }
                }

                if (discrepancies.isNotEmpty()) {
                    db.eventDiscrepancyRecordDao().insertAll(discrepancies)
                }
                if (syncMeasurements.isNotEmpty()) {
                    db.observationSynchronizationDao().insertAll(syncMeasurements)
                }

                // Refresh honest platform coverage assessments
                val assessments = CrossPlatformComparisonAndSyncEngine.assessPlatformCoverage(
                    platforms = allPlatforms,
                    sourceConfigs = db.sourceConfigDao().getAll(),
                    connectionTests = db.connectionTestHistoryDao().getRecent(500),
                    historicalEvents = allHistorical,
                    duplicates = db.duplicateDetectionRecordDao().getRecentList(500),
                    candidates = db.crossPlatformMatchCandidateDao().getAll(),
                    discrepancies = db.eventDiscrepancyRecordDao().getAll(),
                    nowMs = now
                )
                db.platformCoverageAssessmentDao().insertAll(assessments)

                val endMs = System.currentTimeMillis()
                val status = if (snapshots.isEmpty()) "INSUFFICIENT_DATA" else "COMPLETED"
                val summary = if (snapshots.isEmpty()) {
                    "INSUFFICIENT_DATA: 0 events available across registered platforms. Coverage assessments refreshed honestly as NO_DATA."
                } else {
                    "Examined ${snapshots.size} event(s): $candidatesPersisted candidate(s) ($ambiguousCount ambiguous), " +
                        "$approvedCompared approved compared, ${discrepancies.size} discrepancy(ies), ${syncMeasurements.size} sync measurement(s)."
                }

                val exec = CrossPlatformComparisonExecutionEntity(
                    executionId = executionId,
                    scopeType = scopeType,
                    platformFilter = platformFilter,
                    categoryFilter = categoryFilter,
                    eventsExamined = snapshots.size,
                    pairsEvaluated = countPossibleCrossPlatformPairs(snapshots),
                    candidatesFound = candidatesPersisted,
                    ambiguousCount = ambiguousCount,
                    approvedCompared = approvedCompared,
                    discrepanciesDetected = discrepancies.size,
                    syncMeasurementsCreated = syncMeasurements.size,
                    datasetFingerprint = fingerprint,
                    executionStatus = status,
                    summary = summary,
                    actorUid = actorUid,
                    actorRole = actorRole.wireValue,
                    durationMs = (endMs - startMs).coerceAtLeast(0L),
                    startedAtMs = startMs,
                    completedAtMs = endMs
                )
                db.crossPlatformComparisonExecutionDao().insert(exec)
                db.auditTrailDao().append(
                    AuditTrailEntity(
                        auditId = "aud-${UUID.randomUUID().toString().take(12)}",
                        actorUid = actorUid,
                        actorRole = actorRole.wireValue,
                        action = "CROSS_PLATFORM_ANALYSIS_$status",
                        targetType = "CROSS_PLATFORM_EXECUTION",
                        targetId = executionId,
                        outcome = status,
                        details = summary.take(240),
                        createdAtMs = endMs
                    )
                )
                db.systemActivityDao().insert(
                    SystemActivityEntity(
                        activityId = "act-${UUID.randomUUID().toString().take(8)}",
                        activityType = "CROSS_PLATFORM_SCAN",
                        platformId = platformFilter,
                        categoryId = categoryFilter,
                        summary = "[Phase 8] $summary",
                        severity = if (discrepancies.isNotEmpty()) ActivitySeverity.WARNING.name else ActivitySeverity.INFO.name,
                        createdAtMs = endMs
                    )
                )
            }

            val saved = db.crossPlatformComparisonExecutionDao().getLatest()
                ?: error("Comparison execution missing after commit")
            Result.success(saved)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun refreshCoverageAssessments(
        actorUid: String,
        actorRole: UserRole
    ): Result<List<PlatformCoverageAssessmentEntity>> {
        val now = System.currentTimeMillis()
        return try {
            val assessments = CrossPlatformComparisonAndSyncEngine.assessPlatformCoverage(
                platforms = db.platformDao().getAll(),
                sourceConfigs = db.sourceConfigDao().getAll(),
                connectionTests = db.connectionTestHistoryDao().getRecent(500),
                historicalEvents = db.historicalEventRecordDao().getAll(),
                duplicates = db.duplicateDetectionRecordDao().getRecentList(500),
                candidates = db.crossPlatformMatchCandidateDao().getAll(),
                discrepancies = db.eventDiscrepancyRecordDao().getAll(),
                nowMs = now
            )
            db.platformCoverageAssessmentDao().insertAll(assessments)
            Result.success(assessments)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun submitReviewDecision(
        candidateId: String,
        action: ReviewDecisionAction,
        reason: String,
        actorUid: String,
        actorRole: UserRole
    ): Result<CrossPlatformReviewDecisionEntity> {
        if (!actorRole.canOperateObservations()) {
            return Result.failure(
                SecurityException("Role '${actorRole.label}' is read-only and cannot modify cross-platform identity relationships.")
            )
        }
        val cleanReason = reason.trim()
        if (cleanReason.isBlank()) {
            return Result.failure(IllegalArgumentException("A clear decision reason is required for audit governance."))
        }
        if (action == ReviewDecisionAction.CORRECT_REVOKE && !actorRole.canManagePlatforms()) {
            return Result.failure(
                SecurityException("Revoking or correcting an approved identity requires Administrator privileges.")
            )
        }

        val candidate = db.crossPlatformMatchCandidateDao().getById(candidateId)
            ?: return Result.failure(IllegalArgumentException("Candidate match '$candidateId' not found."))

        val now = System.currentTimeMillis()
        val auditRef = "aud-${UUID.randomUUID().toString().take(12)}"
        val decisionId = "rev-${UUID.randomUUID().toString().take(12)}"
        val evidence = db.crossPlatformMatchEvidenceDao().getForCandidate(candidateId)
        val evidenceJson = JSONArray().apply {
            evidence.forEach { ev ->
                put(JSONObject().apply {
                    put("type", ev.evidenceType)
                    put("a", ev.valueA)
                    put("b", ev.valueB)
                    put("contribution", ev.contribution)
                })
            }
        }.toString()

        var savedDecision: CrossPlatformReviewDecisionEntity? = null

        db.withTransaction {
            val prevState = candidate.reviewStatus
            val prevClass = candidate.matchClassification
            var identityId = candidate.identityId
            var newState = prevState
            var newClass = prevClass

            when (action) {
                ReviewDecisionAction.APPROVE -> {
                    val eventA = db.historicalEventRecordDao().getById(candidate.eventAId)
                    val eventB = db.historicalEventRecordDao().getById(candidate.eventBId)
                    val resolvedIdentityId = identityId ?: "cpid-${UUID.randomUUID().toString().take(12)}"
                    val existingIdentity = db.crossPlatformEventIdentityDao().getById(resolvedIdentityId)
                    val platformsCsv = listOf(candidate.platformAId, candidate.platformBId).distinct().sorted().joinToString(",")
                    if (existingIdentity == null) {
                        db.crossPlatformEventIdentityDao().insert(
                            CrossPlatformEventIdentityEntity(
                                identityId = resolvedIdentityId,
                                categoryId = candidate.categoryId,
                                canonicalLabel = candidate.eventALabel,
                                homeTeamNormalized = eventA?.homeTeamNormalized ?: candidate.eventALabel.substringBefore(" vs ").lowercase(Locale.US),
                                awayTeamNormalized = eventA?.awayTeamNormalized ?: candidate.eventALabel.substringAfter(" vs ").lowercase(Locale.US),
                                referenceEventTimeMs = eventA?.scheduledKickoffMs ?: eventB?.scheduledKickoffMs,
                                identityStatus = "ACTIVE_APPROVED",
                                platformsCsv = platformsCsv,
                                linkedEventCount = 2,
                                approvedByUid = actorUid,
                                approvedByRole = actorRole.wireValue,
                                approvalReason = cleanReason,
                                createdAtMs = now,
                                updatedAtMs = now
                            )
                        )
                    } else {
                        db.crossPlatformEventIdentityDao().update(
                            existingIdentity.copy(
                                identityStatus = "ACTIVE_APPROVED",
                                platformsCsv = (existingIdentity.platformsCsv.split(",") + platformsCsv.split(","))
                                    .filter { it.isNotBlank() }.distinct().sorted().joinToString(","),
                                updatedAtMs = now
                            )
                        )
                    }
                    // Preserve original platform event IDs untouched via ApprovedIdentityRelationshipEntity
                    db.approvedIdentityRelationshipDao().insertIgnore(
                        ApprovedIdentityRelationshipEntity(
                            relationshipId = "rel-${UUID.randomUUID().toString().take(12)}",
                            identityId = resolvedIdentityId,
                            platformId = candidate.platformAId,
                            categoryId = candidate.categoryId,
                            originalEventId = candidate.eventAId,
                            sourceEventId = candidate.sourceEventAId,
                            normalizedEventId = eventA?.normalizedEventId ?: candidate.eventAId,
                            relationshipStatus = "APPROVED",
                            linkedByUid = actorUid,
                            linkedByRole = actorRole.wireValue,
                            linkedAtMs = now
                        )
                    )
                    db.approvedIdentityRelationshipDao().insertIgnore(
                        ApprovedIdentityRelationshipEntity(
                            relationshipId = "rel-${UUID.randomUUID().toString().take(12)}",
                            identityId = resolvedIdentityId,
                            platformId = candidate.platformBId,
                            categoryId = candidate.categoryId,
                            originalEventId = candidate.eventBId,
                            sourceEventId = candidate.sourceEventBId,
                            normalizedEventId = eventB?.normalizedEventId ?: candidate.eventBId,
                            relationshipStatus = "APPROVED",
                            linkedByUid = actorUid,
                            linkedByRole = actorRole.wireValue,
                            linkedAtMs = now
                        )
                    )
                    identityId = resolvedIdentityId
                    newState = MatchReviewStatus.APPROVED.name
                    newClass = if (prevClass == CrossPlatformMatchClassification.REJECTED_MATCH.name) {
                        CrossPlatformMatchClassification.HIGH_CONFIDENCE_CANDIDATE.name
                    } else prevClass
                }

                ReviewDecisionAction.REJECT -> {
                    newState = MatchReviewStatus.REJECTED.name
                    newClass = CrossPlatformMatchClassification.REJECTED_MATCH.name
                    if (identityId != null) {
                        revokeIdentityLinks(identityId, now)
                    }
                }

                ReviewDecisionAction.REQUEST_FURTHER_REVIEW -> {
                    newState = MatchReviewStatus.FURTHER_REVIEW_REQUESTED.name
                    newClass = CrossPlatformMatchClassification.REQUIRES_MANUAL_REVIEW.name
                }

                ReviewDecisionAction.CORRECT_REVOKE -> {
                    newState = MatchReviewStatus.REVOKED_CORRECTED.name
                    newClass = CrossPlatformMatchClassification.REQUIRES_MANUAL_REVIEW.name
                    if (identityId != null) {
                        revokeIdentityLinks(identityId, now)
                    }
                }
            }

            db.crossPlatformMatchCandidateDao().update(
                candidate.copy(
                    reviewStatus = newState,
                    matchClassification = newClass,
                    identityId = identityId,
                    lastReviewedByUid = actorUid,
                    lastReviewedByRole = actorRole.wireValue,
                    lastReviewNotes = cleanReason,
                    lastReviewedAtMs = now,
                    updatedAtMs = now
                )
            )

            // Append-only immutable review decision history (never overwrites prior decisions)
            val decision = CrossPlatformReviewDecisionEntity(
                decisionId = decisionId,
                candidateId = candidateId,
                identityId = identityId,
                action = action.name,
                previousState = prevState,
                newState = newState,
                previousClassification = prevClass,
                newClassification = newClass,
                reason = cleanReason,
                supportingEvidenceJson = evidenceJson,
                actorUid = actorUid,
                actorRole = actorRole.wireValue,
                auditRef = auditRef,
                decidedAtMs = now
            )
            db.crossPlatformReviewDecisionDao().append(decision)
            db.auditTrailDao().append(
                AuditTrailEntity(
                    auditId = auditRef,
                    actorUid = actorUid,
                    actorRole = actorRole.wireValue,
                    action = "CROSS_PLATFORM_REVIEW_${action.name}",
                    targetType = "CROSS_PLATFORM_CANDIDATE",
                    targetId = candidateId,
                    outcome = newState,
                    details = "$prevState -> $newState (${candidate.platformAId} vs ${candidate.platformBId}): ${cleanReason.take(180)}",
                    createdAtMs = now
                )
            )
            savedDecision = decision
        }

        return Result.success(savedDecision ?: error("Review decision failed to persist"))
    }

    suspend fun computeCrossPlatformPatterns(
        platformFilter: String? = null,
        categoryFilter: String? = null
    ): List<CrossPlatformPatternFinding> {
        val findings = mutableListOf<CrossPlatformPatternFinding>()
        val events = db.historicalEventRecordDao().getAll()
            .filter { platformFilter == null || it.platformId == platformFilter }
            .filter { categoryFilter == null || it.categoryId == categoryFilter }

        val byCategory = events.groupBy { it.categoryId }
        if (byCategory.isEmpty()) {
            return listOf(
                CrossPlatformPatternFinding(
                    id = "pat-cp-empty",
                    title = "Cross-Platform Historical Patterns",
                    scopeLabel = "All platforms / categories",
                    categoryId = "ALL",
                    platformsInvolved = emptyList(),
                    status = "INSUFFICIENT_DATA",
                    metricSummary = "0 verified historical records",
                    detail = "No verified Historical Vault events are available yet to compare distributions or sequences across platforms.",
                    limitation = "Matching statistical distributions never prove shared event generation or common infrastructure."
                )
            )
        }

        // Reuse Phase 6 cross-comparison engine (preserves platform & category separation)
        val statComparisons = statisticalEngine.computeCrossComparisons(platformFilter, categoryFilter)
        for (c in statComparisons) {
            findings.add(
                CrossPlatformPatternFinding(
                    id = "pat-stat-${c.labelA}-${c.labelB}-${c.scopeContext}",
                    title = "Score & Outcome Distribution Comparison",
                    scopeLabel = "${c.labelA} vs ${c.labelB} (${c.scopeContext})",
                    categoryId = c.scopeContext,
                    platformsInvolved = listOf(c.labelA, c.labelB),
                    status = if (c.isComparable) "COMPARABLE" else "INSUFFICIENT_DATA",
                    metricSummary = if (c.isComparable) {
                        "Mean goals Δ=${"%.2f".format(Locale.US, c.meanGoalsDiff)}, outcome JSD=${"%.3f".format(Locale.US, c.outcomeJsd)}, goal JSD=${"%.3f".format(Locale.US, c.goalDistJsd)}"
                    } else {
                        "nA=${c.sampleSizeA}, nB=${c.sampleSizeB} (min n>=10 per platform)"
                    },
                    detail = c.warningMessage ?: "Comparing strictly verified records without merging platform datasets.",
                    limitation = "Statistical similarity does NOT imply shared event generation or common backend infrastructure."
                )
            )
        }

        // Repeated approved cross-platform fixtures / team pairs
        val approvedIdentities = db.crossPlatformEventIdentityDao().getActiveApproved()
        if (approvedIdentities.isNotEmpty()) {
            val recurringPairs = approvedIdentities
                .groupBy { "${it.categoryId}|${it.homeTeamNormalized}|${it.awayTeamNormalized}" }
                .filter { it.value.size >= 2 }
            for ((key, list) in recurringPairs.entries.take(8)) {
                val parts = key.split("|")
                val cat = parts.getOrNull(0) ?: "ALL"
                findings.add(
                    CrossPlatformPatternFinding(
                        id = "pat-recur-${Phase8Utils.sha256(key).take(8)}",
                        title = "Recurring Approved Cross-Platform Fixture",
                        scopeLabel = "${parts.getOrNull(1)?.uppercase(Locale.US)} vs ${parts.getOrNull(2)?.uppercase(Locale.US)}",
                        categoryId = cat,
                        platformsInvolved = list.flatMap { it.platformsCsv.split(",") }.distinct().sorted(),
                        status = "COMPARABLE",
                        metricSummary = "${list.size} approved multi-platform occurrences",
                        detail = "Observed repeatedly across distinct platforms within the same category using approved identity links.",
                        limitation = "Descriptive historical pattern only; non-predictive."
                    )
                )
            }
        }

        // Platform-specific observation timing differences from Phase 8 sync table
        val syncRows = db.observationSynchronizationDao().getAll()
        if (syncRows.isNotEmpty()) {
            syncRows.groupBy { "${it.platformAId}|${it.platformBId}|${it.categoryId}" }.forEach { (key, rows) ->
                val parts = key.split("|")
                val avgLagMs = rows.map { abs(it.firstObservedDeltaMs) }.average().toLong()
                findings.add(
                    CrossPlatformPatternFinding(
                        id = "pat-lag-${Phase8Utils.sha256(key).take(8)}",
                        title = "Cross-Platform Observation Timing Profile",
                        scopeLabel = "${parts[0]} ↔ ${parts[1]} (${parts[2]})",
                        categoryId = parts[2],
                        platformsInvolved = listOf(parts[0], parts[1]),
                        status = if (rows.size >= 3) "COMPARABLE" else "INSUFFICIENT_DATA",
                        metricSummary = "Avg first-observed Δ=${Phase8Utils.formatDeltaMs(avgLagMs)} across ${rows.size} event(s)",
                        detail = "Reflects observation latency difference (FIRST_OBSERVED_TIME), not event kickoff difference.",
                        limitation = "Observation frequency depends on configured polling schedule and network latency."
                    )
                )
            }
        }

        // Event frequency comparison per category
        for ((catId, catEvents) in byCategory) {
            val byPlat = catEvents.groupBy { it.platformId }
            if (byPlat.size >= 2) {
                val freqStr = byPlat.entries.sortedBy { it.key }.joinToString(" · ") { "${it.key}: ${it.value.size}" }
                findings.add(
                    CrossPlatformPatternFinding(
                        id = "pat-freq-$catId",
                        title = "Event Volume & Coverage Profile",
                        scopeLabel = catId,
                        categoryId = catId,
                        platformsInvolved = byPlat.keys.sorted(),
                        status = if (byPlat.values.all { it.size >= 5 }) "COMPARABLE" else "INSUFFICIENT_DATA",
                        metricSummary = freqStr,
                        detail = "Platform event counts preserved strictly separate within category '$catId'.",
                        limitation = "Unequal counts may reflect acquisition configuration differences rather than source availability."
                    )
                )
            }
        }

        return findings
    }

    suspend fun buildNetworkGraphSnapshot(
        platformFilter: String? = null,
        categoryFilter: String? = null,
        classificationFilter: String? = null
    ): NetworkGraphSnapshot {
        val platforms = db.platformDao().getAll()
        val coverageMap = db.platformCoverageAssessmentDao().getLatestSnapshot().associateBy { it.platformId }
        val eventsByPlat = db.historicalEventRecordDao().getAll().groupBy { it.platformId }

        val nodes = platforms.map { p ->
            val cov = coverageMap[p.platformId]
            val st = PlatformConnectionStatus.fromRaw(p.connectionStatus)
            val pEvents = eventsByPlat[p.platformId].orEmpty()
            NetworkNode(
                platformId = p.platformId,
                platformName = p.name,
                coverageTier = PlatformCoverageTier.fromRaw(cov?.coverageTier),
                totalEvents = cov?.totalEvents ?: pEvents.size,
                verifiedEvents = cov?.verifiedEvents ?: pEvents.count { it.verificationStatus == EventVerificationStatus.VERIFIED.name },
                isDataVerified = st == PlatformConnectionStatus.DATA_VERIFIED,
                isHttpReachable = st.isReachable()
            )
        }

        val candidates = db.crossPlatformMatchCandidateDao().getAll()
            .filter { platformFilter == null || it.platformAId == platformFilter || it.platformBId == platformFilter }
            .filter { categoryFilter == null || it.categoryId == categoryFilter }
            .filter { classificationFilter == null || it.matchClassification == classificationFilter }

        val discrepancies = db.eventDiscrepancyRecordDao().getAll()

        val edges = candidates
            .groupBy {
                val sortedPair = listOf(it.platformAId, it.platformBId).sorted()
                Triple(sortedPair[0], sortedPair[1], it.categoryId)
            }
            .map { (key, list) ->
                val approved = list.count { it.reviewStatus == MatchReviewStatus.APPROVED.name }
                val candCount = list.count { it.reviewStatus != MatchReviewStatus.APPROVED.name && it.reviewStatus != MatchReviewStatus.REJECTED.name }
                val discCount = discrepancies.count { d ->
                    val s = listOf(d.platformAId, d.platformBId).sorted()
                    s[0] == key.first && s[1] == key.second && d.categoryId == key.third
                }
                val avgConf = if (list.isEmpty()) 0.0 else list.map { it.confidenceScore }.average()
                NetworkEdge(
                    edgeId = "${key.first}-${key.second}-${key.third}",
                    platformAId = key.first,
                    platformBId = key.second,
                    categoryId = key.third,
                    approvedCount = approved,
                    candidateCount = candCount,
                    discrepancyCount = discCount,
                    averageConfidence = kotlin.math.round(avgConf * 100.0) / 100.0,
                    isVerifiedConnection = approved > 0
                )
            }

        return NetworkGraphSnapshot(
            nodes = nodes,
            edges = edges,
            totalApprovedLinks = candidates.count { it.reviewStatus == MatchReviewStatus.APPROVED.name },
            totalPendingCandidates = candidates.count {
                it.reviewStatus == MatchReviewStatus.PENDING_REVIEW.name ||
                    it.reviewStatus == MatchReviewStatus.FURTHER_REVIEW_REQUESTED.name
            },
            totalDiscrepancies = discrepancies.size
        )
    }

    suspend fun generateIntelligenceReport(
        format: String,
        platformFilter: String? = null,
        categoryFilter: String? = null,
        startDateMs: Long? = null,
        endDateMs: Long? = null,
        actorUid: String,
        actorRole: UserRole
    ): Result<CrossPlatformIntelligenceReportEntity> {
        if (!actorRole.canOperateObservations()) {
            return Result.failure(SecurityException("Role '${actorRole.label}' cannot export intelligence reports."))
        }
        val cleanFormat = if (format.equals("JSON", true)) "JSON" else "CSV"
        val now = System.currentTimeMillis()
        val reportId = "cprep-${UUID.randomUUID().toString().take(12)}"

        return try {
            val platforms = db.platformDao().getAll()
            val coverage = db.platformCoverageAssessmentDao().getLatestSnapshot()
            val candidates = db.crossPlatformMatchCandidateDao().getAll()
                .filter { platformFilter == null || it.platformAId == platformFilter || it.platformBId == platformFilter }
                .filter { categoryFilter == null || it.categoryId == categoryFilter }
                .filter { startDateMs == null || it.updatedAtMs >= startDateMs }
                .filter { endDateMs == null || it.updatedAtMs <= endDateMs }

            val discrepancies = db.eventDiscrepancyRecordDao().getAll()
                .filter { platformFilter == null || it.platformAId == platformFilter || it.platformBId == platformFilter }
                .filter { categoryFilter == null || it.categoryId == categoryFilter }

            val syncRows = db.observationSynchronizationDao().getAll()
                .filter { platformFilter == null || it.platformAId == platformFilter || it.platformBId == platformFilter }
                .filter { categoryFilter == null || it.categoryId == categoryFilter }

            val approvedCount = candidates.count { it.reviewStatus == MatchReviewStatus.APPROVED.name }
            val unresolvedCount = candidates.count {
                it.reviewStatus == MatchReviewStatus.PENDING_REVIEW.name ||
                    it.reviewStatus == MatchReviewStatus.FURTHER_REVIEW_REQUESTED.name
            }
            val rejectedCount = candidates.count { it.reviewStatus == MatchReviewStatus.REJECTED.name }

            val platformsCsv = (platformFilter?.let { listOf(it) } ?: platforms.map { it.platformId }).distinct().sorted().joinToString(",")
            val categoriesCsv = categoryFilter ?: candidates.map { it.categoryId }.distinct().sorted().joinToString(",").ifBlank { "ALL" }
            val scopeLabel = "platforms=${platformFilter ?: "ALL"}, category=${categoryFilter ?: "ALL"}"
            val methodology = "Phase 8 deterministic & weighted multi-signal correlation. Exact IDs verified against team alignment. " +
                "Category isolation enforced. Uncertain matches never auto-merged. HTTP 200 reachability excluded from DATA_VERIFIED."
            val exclusions = "Excluded $rejectedCount rejected match(es) from verified links; unverified candidates labeled separately; " +
                "no fabricated or simulated records included."
            val limitations = "External unconfigured platforms report NO_DATA. Statistical similarity does not prove shared infrastructure. " +
                "Non-predictive historical analysis only."
            val evidenceRefs = "candidates:${candidates.size};approved:$approvedCount;unresolved:$unresolvedCount;discrepancies:${discrepancies.size};sync:${syncRows.size}"

            val payload = if (cleanFormat == "JSON") {
                JSONObject().apply {
                    put("reportId", reportId)
                    put("generatedAtUtc", Phase8Utils.formatUtcOrUnknown(now))
                    put("datasetScope", scopeLabel)
                    put("platformsIncluded", platformsCsv)
                    put("categoriesIncluded", categoriesCsv)
                    put("methodology", methodology)
                    put("exclusions", exclusions)
                    put("limitations", limitations)
                    put("summary", JSONObject().apply {
                        put("approvedRelationships", approvedCount)
                        put("unresolvedCandidates", unresolvedCount)
                        put("rejectedMatches", rejectedCount)
                        put("discrepancies", discrepancies.size)
                        put("syncMeasurements", syncRows.size)
                    })
                    put("coverageAssessments", JSONArray().apply {
                        coverage.forEach { c ->
                            put(JSONObject().apply {
                                put("platformId", c.platformId)
                                put("connectionStatus", c.connectionStatus)
                                put("coverageTier", c.coverageTier)
                                put("totalEvents", c.totalEvents)
                                put("verifiedEvents", c.verifiedEvents)
                                put("reliabilityScore", c.reliabilityScore ?: JSONObject.NULL)
                                put("isHttpReachable", c.isHttpReachable)
                                put("isDataVerified", c.isDataVerified)
                            })
                        }
                    })
                    put("matchCandidates", JSONArray().apply {
                        candidates.forEach { m ->
                            put(JSONObject().apply {
                                put("candidateId", m.candidateId)
                                put("categoryId", m.categoryId)
                                put("platformA", m.platformAId)
                                put("platformB", m.platformBId)
                                put("originalEventAId", m.eventAId)
                                put("originalEventBId", m.eventBId)
                                put("classification", m.matchClassification)
                                put("reviewStatus", m.reviewStatus)
                                put("confidenceScore", m.confidenceScore)
                                put("isAmbiguous", m.isAmbiguous)
                            })
                        }
                    })
                    put("discrepancies", JSONArray().apply {
                        discrepancies.forEach { d ->
                            put(JSONObject().apply {
                                put("discrepancyId", d.discrepancyId)
                                put("type", d.discrepancyType)
                                put("severity", d.severity)
                                put("platformA", d.platformAId)
                                put("platformB", d.platformBId)
                                put("valueA", d.valueA)
                                put("valueB", d.valueB)
                                put("fieldName", d.fieldName)
                            })
                        }
                    })
                }.toString(2)
            } else {
                buildString {
                    appendLine("# OMEGA Phase 8 Cross-Platform Intelligence Report ($reportId)")
                    appendLine("# Generated: ${Phase8Utils.formatUtcOrUnknown(now)}")
                    appendLine("# Scope: $scopeLabel | Methodology: $methodology")
                    appendLine("# Exclusions: $exclusions")
                    appendLine("# Limitations: $limitations")
                    appendLine("section,id,category,platform_a,platform_b,classification_or_type,status_or_severity,value_a,value_b,confidence_or_delta")
                    coverage.forEach { c ->
                        appendLine(
                            listOf("COVERAGE", c.platformId, "ALL", c.platformId, "", c.coverageTier, c.connectionStatus,
                                "events=${c.totalEvents}", "verified=${c.verifiedEvents}",
                                c.reliabilityScore?.toString() ?: "NULL"
                            ).joinToString(",") { Phase8Utils.csvEscape(it) }
                        )
                    }
                    candidates.forEach { m ->
                        appendLine(
                            listOf("MATCH", m.candidateId, m.categoryId, m.platformAId, m.platformBId,
                                m.matchClassification, m.reviewStatus, m.eventALabel, m.eventBLabel,
                                "%.3f".format(Locale.US, m.confidenceScore)
                            ).joinToString(",") { Phase8Utils.csvEscape(it) }
                        )
                    }
                    discrepancies.forEach { d ->
                        appendLine(
                            listOf("DISCREPANCY", d.discrepancyId, d.categoryId, d.platformAId, d.platformBId,
                                d.discrepancyType, d.severity, d.valueA, d.valueB, Phase8Utils.formatDeltaMs(d.deltaMs)
                            ).joinToString(",") { Phase8Utils.csvEscape(it) }
                        )
                    }
                }
            }

            val checksum = Phase8Utils.sha256(payload)
            val report = CrossPlatformIntelligenceReportEntity(
                reportId = reportId,
                title = "Cross-Platform Intelligence Report ($cleanFormat)",
                format = cleanFormat,
                datasetScope = scopeLabel,
                platformsIncludedCsv = platformsCsv,
                categoriesIncludedCsv = categoriesCsv,
                startDateMs = startDateMs,
                endDateMs = endDateMs,
                methodology = methodology,
                recordsIncluded = coverage.size + candidates.size + discrepancies.size,
                exclusionsSummary = exclusions,
                evidenceReferences = evidenceRefs,
                limitations = limitations,
                contentPayload = payload,
                contentSha256 = checksum,
                generatedByUid = actorUid,
                generatedByRole = actorRole.wireValue,
                generatedAtMs = now
            )
            db.crossPlatformIntelligenceReportDao().insert(report)
            db.auditTrailDao().append(
                AuditTrailEntity(
                    auditId = "aud-${UUID.randomUUID().toString().take(12)}",
                    actorUid = actorUid,
                    actorRole = actorRole.wireValue,
                    action = "CROSS_PLATFORM_REPORT_GENERATED",
                    targetType = "CROSS_PLATFORM_REPORT",
                    targetId = reportId,
                    outcome = "GENERATED",
                    details = "Format=$cleanFormat, records=${report.recordsIncluded}, sha256=${checksum.take(12)}",
                    createdAtMs = now
                )
            )
            Result.success(report)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private suspend fun revokeIdentityLinks(identityId: String, nowMs: Long) {
        val identity = db.crossPlatformEventIdentityDao().getById(identityId)
        if (identity != null) {
            db.crossPlatformEventIdentityDao().update(
                identity.copy(identityStatus = "REVOKED_CORRECTED", updatedAtMs = nowMs)
            )
        }
        db.approvedIdentityRelationshipDao().getForIdentity(identityId).forEach { rel ->
            db.approvedIdentityRelationshipDao().update(
                rel.copy(relationshipStatus = "REVOKED")
            )
        }
    }

    private fun buildSnapshots(
        historical: List<HistoricalEventRecordEntity>,
        normalized: List<NormalizedEventEntity>,
        platformFilter: String?,
        categoryFilter: String?
    ): List<CrossPlatformEventSnapshot> {
        val sourceList = if (historical.isNotEmpty()) {
            historical.map { h ->
                CrossPlatformEventSnapshot(
                    eventId = h.historicalEventId,
                    normalizedEventId = h.normalizedEventId,
                    platformId = h.platformId,
                    categoryId = h.categoryId,
                    sourceEventId = h.sourceEventId,
                    homeTeamRaw = h.homeTeamRaw,
                    awayTeamRaw = h.awayTeamRaw,
                    homeTeamNormalized = h.homeTeamNormalized,
                    awayTeamNormalized = h.awayTeamNormalized,
                    competitionRaw = h.competitionRaw,
                    competitionNormalized = h.competitionNormalized,
                    scheduledKickoffMs = h.scheduledKickoffMs,
                    sourcePublishedMs = null, // Not invented when absent in HistoricalEventRecordEntity
                    firstObservedAtMs = h.firstObservedAtMs,
                    latestObservedAtMs = h.latestObservedAtMs,
                    dataRetrievalMs = h.archivedAtMs,
                    homeScore = h.homeScore,
                    awayScore = h.awayScore,
                    eventStatusRaw = h.eventStatusRaw,
                    eventStatusNormalized = h.eventStatusNormalized,
                    verificationStatus = h.verificationStatus,
                    observationCount = h.observationCount,
                    acquisitionMethod = h.acquisitionMethod,
                    sourceReference = h.sourceReference,
                    rawPayload = h.rawPayload,
                    sourceTable = "HISTORICAL_VAULT"
                )
            }
        } else {
            normalized.map { n ->
                CrossPlatformEventSnapshot(
                    eventId = n.normalizedEventId,
                    normalizedEventId = n.normalizedEventId,
                    platformId = n.platformId,
                    categoryId = n.categoryId,
                    sourceEventId = n.sourceEventId,
                    homeTeamRaw = n.homeTeamRaw,
                    awayTeamRaw = n.awayTeamRaw,
                    homeTeamNormalized = n.homeTeamNormalized,
                    awayTeamNormalized = n.awayTeamNormalized,
                    competitionRaw = n.competitionRaw,
                    competitionNormalized = n.competitionNormalized,
                    scheduledKickoffMs = n.scheduledKickoffMs,
                    sourcePublishedMs = null,
                    firstObservedAtMs = n.observedAtMs,
                    latestObservedAtMs = n.observedAtMs,
                    dataRetrievalMs = n.updatedAtMs,
                    homeScore = n.homeScore,
                    awayScore = n.awayScore,
                    eventStatusRaw = n.eventStatusRaw,
                    eventStatusNormalized = n.eventStatusNormalized,
                    verificationStatus = n.verificationStatus,
                    observationCount = 1,
                    acquisitionMethod = n.acquisitionMethod,
                    sourceReference = n.sourceReference,
                    rawPayload = n.rawPayload,
                    sourceTable = "NORMALIZED_EVENTS"
                )
            }
        }

        return sourceList
            .filter { platformFilter == null || it.platformId == platformFilter }
            .filter { categoryFilter == null || it.categoryId == categoryFilter }
    }

    private fun countPossibleCrossPlatformPairs(events: List<CrossPlatformEventSnapshot>): Int {
        var count = 0
        for ((_, catEvents) in events.groupBy { it.categoryId }) {
            for (i in catEvents.indices) {
                for (j in i + 1 until catEvents.size) {
                    if (catEvents[i].platformId != catEvents[j].platformId) count++
                }
            }
        }
        return count
    }
}
