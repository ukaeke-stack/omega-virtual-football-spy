package com.example.data.phase3

import com.example.data.model.DuplicateType
import com.example.data.model.EventVerificationStatus
import com.example.data.model.IdentityMatchStatus
import com.example.data.model.StandardEventStatus

/**
 * Raw event record extracted by EventIdentificationEngine from a permitted source payload
 * before normalization, deduplication, or verification. Missing attributes remain null.
 */
data class IdentifiedEvent(
    val platformId: String,
    val sourceEventId: String?,
    val eventName: String?,
    val homeTeamRaw: String,
    val awayTeamRaw: String,
    val scheduledKickoffRaw: String?,
    val observedAtMs: Long,
    val scoreRaw: String?,
    val homeScore: Int?,
    val awayScore: Int?,
    val eventStatusRaw: String?,
    val competitionRaw: String?,
    val categoryId: String?,
    val rawPayload: String,
    val acquisitionMethod: String,
    val sourceReference: String,
    val extractionIssue: String? = null
)

/**
 * Normalized event candidate retaining raw attributes alongside canonical keys and SHA-256 checksums.
 */
data class NormalizedEventCandidate(
    val platformId: String,
    val categoryId: String?,
    val sourceEventId: String?,
    val eventName: String,
    val homeTeamRaw: String,
    val awayTeamRaw: String,
    val homeTeamNormalized: String,
    val awayTeamNormalized: String,
    val competitionRaw: String?,
    val competitionNormalized: String?,
    val scheduledKickoffMs: Long?,
    val scheduledKickoffRaw: String?,
    val kickoffParseFailed: Boolean,
    val observedAtMs: Long,
    val homeScore: Int?,
    val awayScore: Int?,
    val scoreParseFailed: Boolean,
    val eventStatusRaw: String?,
    val eventStatusNormalized: StandardEventStatus,
    val acquisitionMethod: String,
    val sourceReference: String,
    val rawPayload: String,
    val normalizedPayloadJson: String,
    val rawPayloadSha256: String,
    val normalizedEventChecksum: String,
    val eventIdentityKey: String,
    val hasInvalidCategory: Boolean,
    val hasIncompleteOptionalFields: Boolean
)

data class DuplicateCheckOutcome(
    val duplicateType: DuplicateType,
    val matchedEventId: String? = null,
    val existingChecksum: String? = null,
    val reason: String = "No duplicate match found."
)

data class CrossPlatformMatchCandidate(
    val existingEventId: String,
    val existingPlatformId: String,
    val categoryId: String,
    val confidenceScore: Double,
    val matchStatus: IdentityMatchStatus,
    val evidenceJson: String,
    val summary: String
)

data class EventVerificationResult(
    val status: EventVerificationStatus,
    val reasons: List<String>,
    val isReadyForNormalizedStore: Boolean
)
