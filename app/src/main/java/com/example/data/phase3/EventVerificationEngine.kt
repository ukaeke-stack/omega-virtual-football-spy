package com.example.data.phase3

import com.example.data.model.DuplicateType
import com.example.data.model.EventVerificationStatus
import com.example.data.model.StandardEventStatus

/**
 * Validates normalized events against strict verification rules:
 * - Required identity fields (home, away, distinct teams, platform, valid category)
 * - Category consistency
 * - Score validity & status-score consistency (COMPLETED without score cannot be VERIFIED)
 * - Date/time validity
 * - Source provenance (acquisitionMethod, sourceReference, rawPayload, SHA-256)
 * - Duplicate & cross-platform identity uncertainty checks
 *
 * Strictly prevents incomplete, malformed, duplicate, or uncertain-match records from being marked VERIFIED.
 */
object EventVerificationEngine {

    fun verify(
        candidate: NormalizedEventCandidate,
        knownPlatformIds: Set<String>,
        duplicateOutcome: DuplicateCheckOutcome,
        crossPlatformMatches: List<CrossPlatformMatchCandidate>
    ): EventVerificationResult {
        val criticalFailures = mutableListOf<String>()
        val warnings = mutableListOf<String>()

        // 1. Platform & Category consistency
        if (!knownPlatformIds.contains(candidate.platformId)) {
            criticalFailures.add("Unknown source platform '${candidate.platformId}'.")
        }
        if (candidate.hasInvalidCategory || candidate.categoryId.isNullOrBlank()) {
            criticalFailures.add("Invalid or missing virtual football category '${candidate.categoryId}'.")
        }

        // 2. Team presence & validity
        if (candidate.homeTeamRaw.isBlank() || candidate.homeTeamNormalized.isBlank()) {
            criticalFailures.add("Missing home team participant.")
        }
        if (candidate.awayTeamRaw.isBlank() || candidate.awayTeamNormalized.isBlank()) {
            criticalFailures.add("Missing away team participant.")
        }
        if (candidate.homeTeamNormalized.isNotBlank() &&
            candidate.homeTeamNormalized == candidate.awayTeamNormalized
        ) {
            criticalFailures.add("Home and away teams cannot resolve to the same participant ('${candidate.homeTeamRaw}').")
        }

        // 3. Date & Time validity
        if (candidate.observedAtMs <= 0L) {
            criticalFailures.add("Invalid or non-positive observation timestamp.")
        }
        if (candidate.kickoffParseFailed) {
            criticalFailures.add("Unparseable scheduled kickoff timestamp '${candidate.scheduledKickoffRaw}'.")
        }

        // 4. Score validity
        if (candidate.scoreParseFailed) {
            criticalFailures.add("Invalid or asymmetric score payload (homeScore=${candidate.homeScore}, awayScore=${candidate.awayScore}).")
        }

        // 5. Provenance & payload integrity
        if (candidate.rawPayload.isBlank() || candidate.rawPayloadSha256.length != 64) {
            criticalFailures.add("Missing original source payload or invalid SHA-256 provenance digest.")
        }
        if (candidate.acquisitionMethod.isBlank() || candidate.sourceReference.isBlank()) {
            criticalFailures.add("Missing acquisition method or source reference.")
        }

        if (criticalFailures.isNotEmpty()) {
            return EventVerificationResult(
                status = EventVerificationStatus.REJECTED,
                reasons = criticalFailures,
                isReadyForNormalizedStore = false
            )
        }

        // 6. Duplicate handling
        if (duplicateOutcome.duplicateType == DuplicateType.EXACT_SOURCE_DUPLICATE ||
            duplicateOutcome.duplicateType == DuplicateType.CONTENT_DUPLICATE
        ) {
            return EventVerificationResult(
                status = EventVerificationStatus.DUPLICATE,
                reasons = listOf(duplicateOutcome.reason),
                isReadyForNormalizedStore = false
            )
        }

        // 7. Uncertain cross-platform identity match requires analyst review
        if (crossPlatformMatches.isNotEmpty()) {
            val matchSummary = crossPlatformMatches.joinToString("; ") { it.summary }
            return EventVerificationResult(
                status = EventVerificationStatus.REQUIRES_REVIEW,
                reasons = listOf("Uncertain cross-platform identity match requires review: $matchSummary"),
                isReadyForNormalizedStore = true
            )
        }

        // 8. Status & score completeness checks (never mark incomplete/ambiguous events VERIFIED)
        if (candidate.eventStatusNormalized == StandardEventStatus.COMPLETED &&
            (candidate.homeScore == null || candidate.awayScore == null)
        ) {
            warnings.add("Event status is COMPLETED but score is missing.")
        }
        if (candidate.sourceEventId.isNullOrBlank()) {
            warnings.add("Missing platform source_event_id; tracked by normalized identity key.")
        }
        if (candidate.competitionNormalized.isNullOrBlank()) {
            warnings.add("Competition/league name missing in source payload.")
        }
        if (candidate.scheduledKickoffMs == null) {
            warnings.add("Scheduled kickoff time unavailable in source payload.")
        }
        if (candidate.eventStatusNormalized == StandardEventStatus.UNKNOWN) {
            warnings.add("Event status missing or unrecognized in source payload (preserved as UNKNOWN).")
        }
        if (candidate.homeScore == null || candidate.awayScore == null) {
            warnings.add("Current/final score unavailable in source payload (preserved as null).")
        }

        return if (warnings.isEmpty()) {
            EventVerificationResult(
                status = EventVerificationStatus.VERIFIED,
                reasons = listOf("All required identity, category, score, timestamp, and provenance checks passed."),
                isReadyForNormalizedStore = true
            )
        } else {
            EventVerificationResult(
                status = EventVerificationStatus.PARTIALLY_VERIFIED,
                reasons = warnings,
                isReadyForNormalizedStore = true
            )
        }
    }
}
