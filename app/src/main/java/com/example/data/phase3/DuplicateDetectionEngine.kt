package com.example.data.phase3

import com.example.data.local.NormalizedEventEntity
import com.example.data.model.DuplicateType

/**
 * Classifies incoming normalized candidates strictly within the same platform/category boundary
 * into:
 * - EXACT_SOURCE_DUPLICATE: Same platform + sourceEventId + categoryId with unchanged checksum
 * - CONTENT_DUPLICATE: Same categoryId + normalizedEventChecksum (identical content already stored)
 * - REPEATED_OBSERVATION: Same platform + categoryId + (sourceEventId or identityKey) observed again with updated status/score/time
 * - NONE: New distinct event candidate
 */
object DuplicateDetectionEngine {

    fun check(
        candidate: NormalizedEventCandidate,
        existingInCategory: List<NormalizedEventEntity>
    ): DuplicateCheckOutcome {
        val categoryId = candidate.categoryId ?: return DuplicateCheckOutcome(DuplicateType.NONE)

        // Strict category isolation: filter to matching categoryId only
        val sameCategory = existingInCategory.filter { it.categoryId == categoryId }
        if (sameCategory.isEmpty()) return DuplicateCheckOutcome(DuplicateType.NONE)

        // 1. Check same platform + non-blank sourceEventId
        val srcId = candidate.sourceEventId
        if (!srcId.isNullOrBlank()) {
            val sameSource = sameCategory.firstOrNull {
                it.platformId == candidate.platformId && it.sourceEventId == srcId
            }
            if (sameSource != null) {
                return if (sameSource.normalizedEventChecksum == candidate.normalizedEventChecksum) {
                    DuplicateCheckOutcome(
                        duplicateType = DuplicateType.EXACT_SOURCE_DUPLICATE,
                        matchedEventId = sameSource.normalizedEventId,
                        existingChecksum = sameSource.normalizedEventChecksum,
                        reason = "Exact source duplicate: platform=${candidate.platformId}, sourceEventId=$srcId, checksum unchanged."
                    )
                } else {
                    DuplicateCheckOutcome(
                        duplicateType = DuplicateType.REPEATED_OBSERVATION,
                        matchedEventId = sameSource.normalizedEventId,
                        existingChecksum = sameSource.normalizedEventChecksum,
                        reason = "Repeated observation of sourceEventId=$srcId with updated state/score (${sameSource.eventStatusNormalized} -> ${candidate.eventStatusNormalized.name})."
                    )
                }
            }
        }

        // 2. Check exact content duplicate within same category & platform (or identical payload checksum on same platform)
        val samePlatformContent = sameCategory.firstOrNull {
            it.platformId == candidate.platformId &&
                it.normalizedEventChecksum == candidate.normalizedEventChecksum
        }
        if (samePlatformContent != null) {
            return DuplicateCheckOutcome(
                duplicateType = DuplicateType.CONTENT_DUPLICATE,
                matchedEventId = samePlatformContent.normalizedEventId,
                existingChecksum = samePlatformContent.normalizedEventChecksum,
                reason = "Content duplicate: identical normalized checksum on ${candidate.platformId} (${candidate.homeTeamRaw} vs ${candidate.awayTeamRaw})."
            )
        }

        // 3. Check repeated observation by normalized identity key on same platform (e.g., missing sourceEventId)
        val samePlatformIdentity = sameCategory.firstOrNull {
            it.platformId == candidate.platformId &&
                it.eventIdentityKey == candidate.eventIdentityKey
        }
        if (samePlatformIdentity != null) {
            return if (samePlatformIdentity.normalizedEventChecksum == candidate.normalizedEventChecksum) {
                DuplicateCheckOutcome(
                    duplicateType = DuplicateType.CONTENT_DUPLICATE,
                    matchedEventId = samePlatformIdentity.normalizedEventId,
                    existingChecksum = samePlatformIdentity.normalizedEventChecksum,
                    reason = "Content duplicate matched by identity key on ${candidate.platformId}."
                )
            } else {
                DuplicateCheckOutcome(
                    duplicateType = DuplicateType.REPEATED_OBSERVATION,
                    matchedEventId = samePlatformIdentity.normalizedEventId,
                    existingChecksum = samePlatformIdentity.normalizedEventChecksum,
                    reason = "Repeated observation for ${candidate.homeTeamRaw} vs ${candidate.awayTeamRaw} with updated score/status."
                )
            }
        }

        return DuplicateCheckOutcome(DuplicateType.NONE)
    }
}
