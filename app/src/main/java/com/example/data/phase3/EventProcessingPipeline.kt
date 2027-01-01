package com.example.data.phase3

import androidx.room.withTransaction
import com.example.data.local.DuplicateDetectionRecordEntity
import com.example.data.local.EventIdentityMatchEntity
import com.example.data.local.EventProcessingHistoryEntity
import com.example.data.local.EventVerificationRecordEntity
import com.example.data.local.NormalizedEventEntity
import com.example.data.local.OmegaDatabase
import com.example.data.model.ObservationSessionStatus
import com.example.data.local.SourceEventMappingEntity
import com.example.data.local.SystemActivityEntity
import com.example.data.model.ActivitySeverity
import com.example.data.model.DuplicateType
import com.example.data.model.EventVerificationStatus
import com.example.data.model.IntegrationMethod
import com.example.data.model.UserRole
import com.example.data.model.VirtualCategory
import com.example.data.phase4.HistoricalVaultManager
import com.example.data.remote.ValidatedImportRow
import java.util.UUID
import org.json.JSONArray

class InactiveObservationSessionException(message: String) : IllegalStateException(message)

data class ProcessingPipelineResult(
    val processingId: String,
    val platformId: String,
    val outcome: String,
    val recordsReceived: Int,
    val recordsNormalized: Int,
    val recordsVerified: Int,
    val recordsPartiallyVerified: Int,
    val recordsRejected: Int,
    val recordsDuplicated: Int,
    val recordsRequiringReview: Int,
    val errorSummary: String? = null
)

/**
 * Transactional Phase 3 Event Processing Pipeline:
 * Raw Acquired Payload -> EventIdentificationEngine -> EventNormalizationEngine ->
 * DuplicateDetectionEngine -> CrossPlatformIdentityMatcher -> EventVerificationEngine -> Room v4.
 *
 * Wraps database writes and counter updates inside Room [withTransaction] so failures roll back cleanly,
 * while isolating individual malformed record errors as REJECTED without breaking valid sibling records.
 */
class EventProcessingPipeline(private val db: OmegaDatabase) {

    suspend fun processAcquiredPayload(
        platformId: String,
        acquisitionMethod: String,
        rawPayload: String,
        sourceReference: String,
        defaultCategoryId: String? = VirtualCategory.SCHEDULED_VIRTUAL.id,
        observedAtMs: Long = System.currentTimeMillis(),
        sessionId: String? = null
    ): ProcessingPipelineResult {
        val identified = when (IntegrationMethod.fromRaw(acquisitionMethod)) {
            IntegrationMethod.PERMITTED_WEB_OBSERVATION ->
                EventIdentificationEngine.identifyFromPermittedWebPayload(
                    platformId = platformId,
                    payloadJson = rawPayload,
                    sourceReference = sourceReference,
                    defaultCategoryId = defaultCategoryId,
                    observedAtMs = observedAtMs
                )
            else ->
                EventIdentificationEngine.identifyFromAuthorizedApiJson(
                    platformId = platformId,
                    rawJson = rawPayload,
                    sourceReference = sourceReference,
                    defaultCategoryId = defaultCategoryId,
                    observedAtMs = observedAtMs,
                    acquisitionMethod = acquisitionMethod
                )
        }
        return processIdentifiedEvents(
            platformId = platformId,
            categoryIdHint = defaultCategoryId,
            acquisitionMethod = acquisitionMethod,
            sourceReference = sourceReference,
            identifiedEvents = identified,
            sessionId = sessionId
        )
    }

    suspend fun processManualImportRows(
        platformId: String,
        categoryId: String,
        format: String,
        sourceLabel: String,
        rows: List<ValidatedImportRow>,
        observedAtMs: Long = System.currentTimeMillis()
    ): ProcessingPipelineResult {
        val identified = EventIdentificationEngine.identifyFromValidatedImportRows(
            platformId = platformId,
            rows = rows,
            format = format,
            sourceReference = sourceLabel,
            defaultCategoryId = categoryId,
            observedAtMs = observedAtMs
        )
        return processIdentifiedEvents(
            platformId = platformId,
            categoryIdHint = categoryId,
            acquisitionMethod = "${IntegrationMethod.MANUAL_IMPORT.id}_${format.uppercase()}",
            sourceReference = sourceLabel,
            identifiedEvents = identified
        )
    }

    suspend fun processIdentifiedEvents(
        platformId: String,
        categoryIdHint: String?,
        acquisitionMethod: String,
        sourceReference: String,
        identifiedEvents: List<IdentifiedEvent>,
        simulateFailureAfterFirstInsert: Boolean = false,
        sessionId: String? = null
    ): ProcessingPipelineResult {
        val startedAt = System.currentTimeMillis()
        val processingId = "proc-${UUID.randomUUID().toString().take(10)}"

        return db.withTransaction {
            // A session-scoped acquisition is valid only while its session is ACTIVE.
            // Check inside the same transaction as event + vault writes so cancellation
            // and persistence have a deterministic database ordering.
            if (sessionId != null) {
                val session = db.observationSessionDao().getById(sessionId)
                if (session == null ||
                    session.platformId != platformId ||
                    session.categoryId != categoryIdHint ||
                    session.sessionStatus != ObservationSessionStatus.ACTIVE.name
                ) {
                    throw InactiveObservationSessionException(
                        "Observation session $sessionId is missing, belongs to another platform, or is not ACTIVE."
                    )
                }
            }
            val knownPlatforms = db.platformDao().getAll().associateBy { it.platformId }
            val categoryEventsCache = mutableMapOf<String, MutableList<NormalizedEventEntity>>()

            var receivedCount = identifiedEvents.size
            var normalizedCount = 0
            var verifiedCount = 0
            var partiallyVerifiedCount = 0
            var rejectedCount = 0
            var duplicatedCount = 0
            var requiresReviewCount = 0
            val errors = mutableListOf<String>()

            for ((index, rawEvent) in identifiedEvents.withIndex()) {
                val now = System.currentTimeMillis()
                try {
                    val candidate = EventNormalizationEngine.normalize(rawEvent)
                    val categoryId = candidate.categoryId
                    if (!knownPlatforms.containsKey(candidate.platformId) ||
                        candidate.hasInvalidCategory ||
                        categoryId == null
                    ) {
                        rejectedCount++
                        errors.add("Item ${index + 1}: unknown platform '${candidate.platformId}' or invalid category '${candidate.categoryId}'.")
                        continue
                    }

                    val categoryList = categoryEventsCache.getOrPut(categoryId) {
                        db.normalizedEventDao().getByCategory(categoryId).toMutableList()
                    }

                    val dupOutcome = DuplicateDetectionEngine.check(candidate, categoryList)
                    val crossMatches = if (dupOutcome.duplicateType == DuplicateType.NONE) {
                        CrossPlatformIdentityMatcher.findCandidateMatches(
                            candidate = candidate,
                            candidateEventId = "pending",
                            otherPlatformEventsInSameCategory = categoryList
                        )
                    } else {
                        emptyList()
                    }

                    val verification = EventVerificationEngine.verify(
                        candidate = candidate,
                        knownPlatformIds = knownPlatforms.keys,
                        duplicateOutcome = dupOutcome,
                        crossPlatformMatches = crossMatches
                    )

                    when (dupOutcome.duplicateType) {
                        DuplicateType.EXACT_SOURCE_DUPLICATE,
                        DuplicateType.CONTENT_DUPLICATE -> {
                            val existingId = dupOutcome.matchedEventId!!
                            val existing = categoryList.firstOrNull { it.normalizedEventId == existingId }
                                ?: db.normalizedEventDao().getById(existingId)

                            // A byte-for-byte duplicate is not proof of valid data by itself.
                            // Only an existing event that already passed verification can
                            // contribute to a successful source retrieval. Rejected or
                            // review-pending rows must never promote a connector to DATA_VERIFIED.
                            when {
                                verification.status == EventVerificationStatus.REJECTED -> rejectedCount++
                                existing?.verificationStatus == EventVerificationStatus.VERIFIED.name ||
                                    existing?.verificationStatus == EventVerificationStatus.PARTIALLY_VERIFIED.name -> duplicatedCount++
                                existing?.verificationStatus == EventVerificationStatus.REQUIRES_REVIEW.name -> requiresReviewCount++
                                else -> rejectedCount++
                            }

                            db.duplicateDetectionRecordDao().insert(
                                DuplicateDetectionRecordEntity(
                                    duplicateId = "dup-${UUID.randomUUID().toString().take(10)}",
                                    existingEventId = existingId,
                                    incomingPlatformId = candidate.platformId,
                                    incomingCategoryId = categoryId,
                                    incomingSourceEventId = candidate.sourceEventId,
                                    duplicateType = dupOutcome.duplicateType.name,
                                    incomingChecksum = candidate.normalizedEventChecksum,
                                    existingChecksum = dupOutcome.existingChecksum ?: "",
                                    resolutionNote = dupOutcome.reason,
                                    rawPayload = candidate.rawPayload,
                                    detectedAtMs = now
                                )
                            )
                        }

                        DuplicateType.REPEATED_OBSERVATION -> {
                            val existingId = dupOutcome.matchedEventId!!
                            val existing = categoryList.firstOrNull { it.normalizedEventId == existingId }
                                ?: db.normalizedEventDao().getById(existingId)
                            if (existing != null) {
                                val nextStatus = verification.status.name
                                val updatedEntity = existing.copy(
                                    competitionRaw = candidate.competitionRaw ?: existing.competitionRaw,
                                    competitionNormalized = candidate.competitionNormalized ?: existing.competitionNormalized,
                                    scheduledKickoffMs = candidate.scheduledKickoffMs ?: existing.scheduledKickoffMs,
                                    homeScore = candidate.homeScore ?: existing.homeScore,
                                    awayScore = candidate.awayScore ?: existing.awayScore,
                                    eventStatusRaw = candidate.eventStatusRaw ?: existing.eventStatusRaw,
                                    eventStatusNormalized = candidate.eventStatusNormalized.name,
                                    normalizedPayload = candidate.normalizedPayloadJson,
                                    // The current normalized row must describe the latest source
                                    // observation. HistoricalVault archives this entity immediately
                                    // below, so retaining the previous raw payload/reference here
                                    // would create a false provenance record for the new observation.
                                    rawPayload = candidate.rawPayload,
                                    rawPayloadSha256 = candidate.rawPayloadSha256,
                                    sourceReference = candidate.sourceReference,
                                    acquisitionMethod = candidate.acquisitionMethod,
                                    normalizedEventChecksum = candidate.normalizedEventChecksum,
                                    verificationStatus = nextStatus,
                                    duplicateStatus = DuplicateType.REPEATED_OBSERVATION.name,
                                    observationCount = existing.observationCount + 1,
                                    latestObservationAtMs = maxOf(existing.latestObservationAtMs, candidate.observedAtMs),
                                    updatedAtMs = now
                                )
                                db.normalizedEventDao().upsert(updatedEntity)
                                HistoricalVaultManager.archiveNormalizedEvent(db, updatedEntity, sessionId)
                                val idx = categoryList.indexOfFirst { it.normalizedEventId == existingId }
                                if (idx >= 0) categoryList[idx] = updatedEntity

                                db.sourceEventMappingDao().upsert(
                                    SourceEventMappingEntity(
                                        mappingId = "map-${UUID.randomUUID().toString().take(10)}",
                                        normalizedEventId = existingId,
                                        platformId = candidate.platformId,
                                        categoryId = categoryId,
                                        sourceEventId = candidate.sourceEventId,
                                        acquisitionMethod = candidate.acquisitionMethod,
                                        sourceReference = candidate.sourceReference,
                                        firstSeenAtMs = existing.createdAtMs,
                                        lastSeenAtMs = now,
                                        rawPayloadSha256 = candidate.rawPayloadSha256
                                    )
                                )
                                db.duplicateDetectionRecordDao().insert(
                                    DuplicateDetectionRecordEntity(
                                        duplicateId = "dup-${UUID.randomUUID().toString().take(10)}",
                                        existingEventId = existingId,
                                        incomingPlatformId = candidate.platformId,
                                        incomingCategoryId = categoryId,
                                        incomingSourceEventId = candidate.sourceEventId,
                                        duplicateType = DuplicateType.REPEATED_OBSERVATION.name,
                                        incomingChecksum = candidate.normalizedEventChecksum,
                                        existingChecksum = existing.normalizedEventChecksum,
                                        resolutionNote = dupOutcome.reason,
                                        rawPayload = candidate.rawPayload,
                                        detectedAtMs = now
                                    )
                                )
                                db.eventVerificationRecordDao().insert(
                                    EventVerificationRecordEntity(
                                        verificationId = "ver-${UUID.randomUUID().toString().take(10)}",
                                        normalizedEventId = existingId,
                                        previousStatus = existing.verificationStatus,
                                        resultingStatus = nextStatus,
                                        reasonsJson = JSONArray(verification.reasons).toString(),
                                        verifiedAtMs = now
                                    )
                                )
                                normalizedCount++
                                when (verification.status) {
                                    EventVerificationStatus.VERIFIED -> verifiedCount++
                                    EventVerificationStatus.PARTIALLY_VERIFIED -> partiallyVerifiedCount++
                                    EventVerificationStatus.REQUIRES_REVIEW -> requiresReviewCount++
                                    EventVerificationStatus.REJECTED -> rejectedCount++
                                    else -> Unit
                                }
                            }
                        }

                        DuplicateType.NONE -> {
                            val newEventId = "evt-${UUID.randomUUID().toString().take(12)}"
                            val entity = NormalizedEventEntity(
                                normalizedEventId = newEventId,
                                platformId = candidate.platformId,
                                categoryId = categoryId,
                                sourceEventId = candidate.sourceEventId,
                                eventName = candidate.eventName,
                                homeTeamRaw = candidate.homeTeamRaw,
                                awayTeamRaw = candidate.awayTeamRaw,
                                homeTeamNormalized = candidate.homeTeamNormalized,
                                awayTeamNormalized = candidate.awayTeamNormalized,
                                competitionRaw = candidate.competitionRaw,
                                competitionNormalized = candidate.competitionNormalized,
                                scheduledKickoffMs = candidate.scheduledKickoffMs,
                                observedAtMs = candidate.observedAtMs,
                                homeScore = candidate.homeScore,
                                awayScore = candidate.awayScore,
                                eventStatusRaw = candidate.eventStatusRaw,
                                eventStatusNormalized = candidate.eventStatusNormalized.name,
                                acquisitionMethod = candidate.acquisitionMethod,
                                sourceReference = candidate.sourceReference,
                                rawPayload = candidate.rawPayload,
                                normalizedPayload = candidate.normalizedPayloadJson,
                                rawPayloadSha256 = candidate.rawPayloadSha256,
                                normalizedEventChecksum = candidate.normalizedEventChecksum,
                                eventIdentityKey = candidate.eventIdentityKey,
                                verificationStatus = verification.status.name,
                                duplicateStatus = DuplicateType.NONE.name,
                                observationCount = 1,
                                latestObservationAtMs = candidate.observedAtMs,
                                createdAtMs = now,
                                updatedAtMs = now
                            )
                            db.normalizedEventDao().upsert(entity)
                            if (verification.status != EventVerificationStatus.REJECTED) {
                                HistoricalVaultManager.archiveNormalizedEvent(db, entity, sessionId)
                            }
                            categoryList.add(entity)

                            db.eventVerificationRecordDao().insert(
                                EventVerificationRecordEntity(
                                    verificationId = "ver-${UUID.randomUUID().toString().take(10)}",
                                    normalizedEventId = newEventId,
                                    previousStatus = null,
                                    resultingStatus = verification.status.name,
                                    reasonsJson = JSONArray(verification.reasons).toString(),
                                    verifiedAtMs = now
                                )
                            )

                            if (verification.status != EventVerificationStatus.REJECTED) {
                                db.sourceEventMappingDao().upsert(
                                    SourceEventMappingEntity(
                                        mappingId = "map-${UUID.randomUUID().toString().take(10)}",
                                        normalizedEventId = newEventId,
                                        platformId = candidate.platformId,
                                        categoryId = categoryId,
                                        sourceEventId = candidate.sourceEventId,
                                        acquisitionMethod = candidate.acquisitionMethod,
                                        sourceReference = candidate.sourceReference,
                                        firstSeenAtMs = now,
                                        lastSeenAtMs = now,
                                        rawPayloadSha256 = candidate.rawPayloadSha256
                                    )
                                )

                                crossMatches.forEach { match ->
                                    db.eventIdentityMatchDao().upsert(
                                        EventIdentityMatchEntity(
                                            matchId = "match-${UUID.randomUUID().toString().take(10)}",
                                            primaryEventId = match.existingEventId,
                                            candidateEventId = newEventId,
                                            categoryId = categoryId,
                                            confidenceScore = match.confidenceScore,
                                            matchStatus = match.matchStatus.name,
                                            evidenceJson = match.evidenceJson,
                                            createdAtMs = now
                                        )
                                    )
                                }
                            }

                            normalizedCount++
                            when (verification.status) {
                                EventVerificationStatus.VERIFIED -> verifiedCount++
                                EventVerificationStatus.PARTIALLY_VERIFIED -> partiallyVerifiedCount++
                                EventVerificationStatus.REQUIRES_REVIEW -> requiresReviewCount++
                                EventVerificationStatus.REJECTED -> {
                                    rejectedCount++
                                    errors.add("Item ${index + 1}: ${verification.reasons.joinToString("; ")}")
                                }
                                else -> Unit
                            }
                        }
                    }

                    if (simulateFailureAfterFirstInsert && index == 0) {
                        throw IllegalStateException("Simulated database failure mid-transaction for rollback verification.")
                    }
                } catch (e: IllegalArgumentException) {
                    // Only classify input/normalization argument failures as rejected records.
                    // Room/SQLite and other persistence failures must escape this loop so
                    // withTransaction rolls back the entire processing batch.
                    rejectedCount++
                    errors.add("Item ${index + 1}: ${e.localizedMessage ?: "Invalid event data"}")
                }
            }

            val completedAt = System.currentTimeMillis()
            val outcome = when {
                receivedCount == 0 -> "NO_EVENTS_IDENTIFIED"
                rejectedCount == receivedCount -> "ALL_REJECTED"
                rejectedCount > 0 || requiresReviewCount > 0 -> "COMPLETED_WITH_FLAGS"
                else -> "SUCCEEDED"
            }
            val errorSummary = errors.takeIf { it.isNotEmpty() }?.joinToString(" | ")?.take(1500)

            // Update platform events_observed_count atomically inside the same transaction
            val targetPlatform = db.platformDao().getById(platformId)
            if (targetPlatform != null) {
                val activeCount = db.normalizedEventDao().countNonRejectedForPlatform(platformId)
                db.platformDao().upsert(
                    targetPlatform.copy(
                        eventsObservedCount = activeCount,
                        updatedAtMs = completedAt
                    )
                )
            }

            db.eventProcessingHistoryDao().insert(
                EventProcessingHistoryEntity(
                    processingId = processingId,
                    platformId = platformId,
                    categoryId = categoryIdHint,
                    acquisitionMethod = acquisitionMethod,
                    sourceReference = sourceReference.take(300),
                    startedAtMs = startedAt,
                    completedAtMs = completedAt,
                    outcome = outcome,
                    recordsReceived = receivedCount,
                    recordsNormalized = normalizedCount,
                    recordsVerified = verifiedCount,
                    recordsPartiallyVerified = partiallyVerifiedCount,
                    recordsRejected = rejectedCount,
                    recordsDuplicated = duplicatedCount,
                    recordsRequiringReview = requiresReviewCount,
                    errorSummary = errorSummary
                )
            )

            db.systemActivityDao().insert(
                SystemActivityEntity(
                    activityId = "act-${UUID.randomUUID().toString().take(8)}",
                    activityType = "PHASE3_EVENT_PROCESSING",
                    platformId = platformId,
                    categoryId = categoryIdHint,
                    summary = "Normalized $normalizedCount/$receivedCount event(s) on $platformId: $verifiedCount verified, $partiallyVerifiedCount partial, $duplicatedCount duplicate, $requiresReviewCount review, $rejectedCount rejected.",
                    severity = if (rejectedCount > 0) ActivitySeverity.WARNING.name else ActivitySeverity.SUCCESS.name,
                    createdAtMs = completedAt
                )
            )

            ProcessingPipelineResult(
                processingId = processingId,
                platformId = platformId,
                outcome = outcome,
                recordsReceived = receivedCount,
                recordsNormalized = normalizedCount,
                recordsVerified = verifiedCount,
                recordsPartiallyVerified = partiallyVerifiedCount,
                recordsRejected = rejectedCount,
                recordsDuplicated = duplicatedCount,
                recordsRequiringReview = requiresReviewCount,
                errorSummary = errorSummary
            )
        }
    }

    suspend fun reviewNormalizedEvent(
        normalizedEventId: String,
        newStatus: EventVerificationStatus,
        notes: String,
        actorUid: String,
        actorRole: UserRole
    ): Result<NormalizedEventEntity> {
        if (!actorRole.canOperateObservations()) {
            return Result.failure(SecurityException("Permission denied: Analyst or Administrator role required to modify verification decisions."))
        }
        val cleanNotes = notes.trim()
        if (cleanNotes.isBlank()) {
            return Result.failure(IllegalArgumentException("Verification audit notes are required for manual review decisions."))
        }

        return db.withTransaction {
            val existing = db.normalizedEventDao().getById(normalizedEventId)
                ?: return@withTransaction Result.failure(IllegalArgumentException("Normalized event '$normalizedEventId' not found."))

            // Prevent silently marking structurally incomplete events VERIFIED without evidence override check
            if (newStatus == EventVerificationStatus.VERIFIED &&
                (existing.homeTeamNormalized.isBlank() || existing.awayTeamNormalized.isBlank() || existing.rawPayload.isBlank())
            ) {
                return@withTransaction Result.failure(
                    IllegalStateException("Cannot mark event VERIFIED when required identity teams or raw source payload are missing.")
                )
            }

            val now = System.currentTimeMillis()
            val updated = existing.copy(
                verificationStatus = newStatus.name,
                updatedAtMs = now
            )
            db.normalizedEventDao().upsert(updated)
            HistoricalVaultManager.archiveNormalizedEvent(db, updated)
            db.eventVerificationRecordDao().insert(
                EventVerificationRecordEntity(
                    verificationId = "ver-${UUID.randomUUID().toString().take(10)}",
                    normalizedEventId = normalizedEventId,
                    previousStatus = existing.verificationStatus,
                    resultingStatus = newStatus.name,
                    reasonsJson = JSONArray(listOf("Manual review by ${actorRole.label}: $cleanNotes")).toString(),
                    reviewedByUid = actorUid,
                    reviewerRole = actorRole.wireValue,
                    isManualOverride = true,
                    notes = cleanNotes,
                    verifiedAtMs = now
                )
            )
            db.platformDao().getById(existing.platformId)?.let { p ->
                val activeCount = db.normalizedEventDao().countNonRejectedForPlatform(p.platformId)
                db.platformDao().upsert(p.copy(eventsObservedCount = activeCount, updatedAtMs = now))
            }
            Result.success(updated)
        }
    }

    suspend fun reviewIdentityMatch(
        matchId: String,
        confirmed: Boolean,
        notes: String,
        actorUid: String,
        actorRole: UserRole
    ): Result<EventIdentityMatchEntity> {
        if (!actorRole.canOperateObservations()) {
            return Result.failure(SecurityException("Permission denied: Analyst or Administrator role required to resolve cross-platform identity matches."))
        }
        val cleanNotes = notes.trim().ifBlank {
            if (confirmed) "Confirmed cross-platform equivalence by analyst." else "Confirmed different events across platforms."
        }
        return db.withTransaction {
            val match = db.eventIdentityMatchDao().getById(matchId)
                ?: return@withTransaction Result.failure(IllegalArgumentException("Identity match '$matchId' not found."))
            val now = System.currentTimeMillis()
            val nextStatus = if (confirmed) {
                com.example.data.model.IdentityMatchStatus.CONFIRMED_MATCH
            } else {
                com.example.data.model.IdentityMatchStatus.REJECTED_DIFFERENT_EVENTS
            }
            val updated = match.copy(
                matchStatus = nextStatus.name,
                reviewedByUid = actorUid,
                reviewNotes = cleanNotes,
                reviewedAtMs = now
            )
            db.eventIdentityMatchDao().upsert(updated)

            // If candidate event was waiting in REQUIRES_REVIEW and has no other uncertain matches, transition cleanly
            val candidateEvent = db.normalizedEventDao().getById(match.candidateEventId)
            if (candidateEvent != null && candidateEvent.verificationStatus == EventVerificationStatus.REQUIRES_REVIEW.name) {
                val remainingUncertain = db.eventIdentityMatchDao().getForEvent(candidateEvent.normalizedEventId)
                    .any { it.matchId != matchId && it.matchStatus == com.example.data.model.IdentityMatchStatus.UNCERTAIN_PENDING_REVIEW.name }
                if (!remainingUncertain) {
                    val hasMissingOptional = candidateEvent.competitionNormalized.isNullOrBlank() ||
                        candidateEvent.scheduledKickoffMs == null ||
                        candidateEvent.homeScore == null ||
                        candidateEvent.awayScore == null ||
                        candidateEvent.eventStatusNormalized == com.example.data.model.StandardEventStatus.UNKNOWN.name
                    val nextVerStatus = if (hasMissingOptional) EventVerificationStatus.PARTIALLY_VERIFIED else EventVerificationStatus.VERIFIED
                    val reviewedCandidate = candidateEvent.copy(
                        verificationStatus = nextVerStatus.name,
                        updatedAtMs = now
                    )
                    db.normalizedEventDao().upsert(reviewedCandidate)
                    // Keep the append-only historical vault aligned with this
                    // verification transition, not only the mutable current row.
                    HistoricalVaultManager.archiveNormalizedEvent(db, reviewedCandidate)
                    db.eventVerificationRecordDao().insert(
                        EventVerificationRecordEntity(
                            verificationId = "ver-${UUID.randomUUID().toString().take(10)}",
                            normalizedEventId = candidateEvent.normalizedEventId,
                            previousStatus = candidateEvent.verificationStatus,
                            resultingStatus = nextVerStatus.name,
                            reasonsJson = JSONArray(listOf("Cross-platform identity match $matchId resolved as ${nextStatus.label}: $cleanNotes")).toString(),
                            reviewedByUid = actorUid,
                            reviewerRole = actorRole.wireValue,
                            isManualOverride = true,
                            notes = cleanNotes,
                            verifiedAtMs = now
                        )
                    )
                }
            }
            Result.success(updated)
        }
    }
}
