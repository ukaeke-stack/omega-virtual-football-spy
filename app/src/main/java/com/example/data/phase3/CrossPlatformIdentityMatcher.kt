package com.example.data.phase3

import com.example.data.local.NormalizedEventEntity
import com.example.data.model.IdentityMatchStatus
import kotlin.math.abs
import org.json.JSONArray
import org.json.JSONObject

/**
 * Evaluates whether a newly normalized event on Platform A corresponds to an existing event
 * on Platform B strictly within the SAME VirtualCategory.
 *
 * Cross-category matching is strictly prohibited.
 * Uncertain cross-platform matches are ALWAYS recorded with UNCERTAIN_PENDING_REVIEW and NEVER auto-merged.
 */
object CrossPlatformIdentityMatcher {

    private const val MIN_CANDIDATE_THRESHOLD = 0.55
    private const val KICKOFF_WINDOW_MS = 15L * 60_000L

    fun findCandidateMatches(
        candidate: NormalizedEventCandidate,
        candidateEventId: String,
        otherPlatformEventsInSameCategory: List<NormalizedEventEntity>
    ): List<CrossPlatformMatchCandidate> {
        val categoryId = candidate.categoryId ?: return emptyList()
        if (candidate.homeTeamNormalized.isBlank() || candidate.awayTeamNormalized.isBlank()) {
            return emptyList()
        }

        val matches = mutableListOf<CrossPlatformMatchCandidate>()
        for (other in otherPlatformEventsInSameCategory) {
            // Hard guard: never mix platforms as same source, and never cross virtual categories
            if (other.platformId == candidate.platformId) continue
            if (other.categoryId != categoryId) continue

            val evaluation = scorePair(candidate, other)
            if (evaluation != null && evaluation.confidenceScore >= MIN_CANDIDATE_THRESHOLD) {
                matches.add(
                    CrossPlatformMatchCandidate(
                        existingEventId = other.normalizedEventId,
                        existingPlatformId = other.platformId,
                        categoryId = categoryId,
                        confidenceScore = evaluation.confidenceScore,
                        matchStatus = IdentityMatchStatus.UNCERTAIN_PENDING_REVIEW,
                        evidenceJson = evaluation.evidenceJson,
                        summary = "${candidate.platformId} '${candidate.eventName}' vs ${other.platformId} '${other.eventName}' (score=${"%.2f".format(evaluation.confidenceScore)})"
                    )
                )
            }
        }
        return matches.sortedByDescending { it.confidenceScore }
    }

    private data class ScoredPair(
        val confidenceScore: Double,
        val evidenceJson: String
    )

    private fun scorePair(
        candidate: NormalizedEventCandidate,
        other: NormalizedEventEntity
    ): ScoredPair? {
        val homeSim = tokenSimilarity(candidate.homeTeamNormalized, other.homeTeamNormalized)
        val awaySim = tokenSimilarity(candidate.awayTeamNormalized, other.awayTeamNormalized)

        // Require substantial home and away participant correspondence
        if (homeSim < 0.5 || awaySim < 0.5) return null

        var score = 0.0
        val matchedFields = mutableListOf<String>()

        score += homeSim * 0.35
        score += awaySim * 0.35
        if (homeSim >= 0.85) matchedFields.add("homeTeam")
        if (awaySim >= 0.85) matchedFields.add("awayTeam")

        // Kickoff proximity evidence
        val kickoffDeltaMs = if (candidate.scheduledKickoffMs != null && other.scheduledKickoffMs != null) {
            abs(candidate.scheduledKickoffMs - other.scheduledKickoffMs)
        } else {
            null
        }
        when {
            kickoffDeltaMs == null -> Unit
            kickoffDeltaMs <= 60_000L -> {
                score += 0.15
                matchedFields.add("exactKickoffMinute")
            }
            kickoffDeltaMs <= KICKOFF_WINDOW_MS -> {
                score += 0.10
                matchedFields.add("kickoffProximity")
            }
            else -> {
                // Far apart scheduled kickoffs are unlikely the same virtual event
                score -= 0.25
            }
        }

        // Competition similarity evidence
        if (!candidate.competitionNormalized.isNullOrBlank() && !other.competitionNormalized.isNullOrBlank()) {
            val compSim = tokenSimilarity(candidate.competitionNormalized, other.competitionNormalized)
            if (compSim >= 0.6) {
                score += 0.10 * compSim
                matchedFields.add("competition")
            }
        }

        // Score agreement when both sides have scores
        if (candidate.homeScore != null && candidate.awayScore != null &&
            other.homeScore != null && other.awayScore != null
        ) {
            if (candidate.homeScore == other.homeScore && candidate.awayScore == other.awayScore) {
                score += 0.05
                matchedFields.add("score")
            } else {
                score -= 0.15
            }
        }

        val clamped = score.coerceIn(0.0, 0.99)
        if (clamped < MIN_CANDIDATE_THRESHOLD) return null

        val evidence = JSONObject().apply {
            put("homeSimilarity", "%.3f".format(homeSim))
            put("awaySimilarity", "%.3f".format(awaySim))
            put("kickoffDeltaMs", kickoffDeltaMs ?: JSONObject.NULL)
            put("matchedFields", JSONArray(matchedFields))
            put("platforms", JSONArray(listOf(candidate.platformId, other.platformId)))
            put("categoryId", candidate.categoryId)
        }.toString()

        return ScoredPair(clamped, evidence)
    }

    private fun tokenSimilarity(a: String, b: String): Double {
        if (a.isBlank() || b.isBlank()) return 0.0
        if (a == b) return 1.0
        val setA = a.split(" ").filter { it.isNotBlank() }.toSet()
        val setB = b.split(" ").filter { it.isNotBlank() }.toSet()
        if (setA.isEmpty() || setB.isEmpty()) return 0.0
        val intersection = setA.intersect(setB).size.toDouble()
        val union = setA.union(setB).size.toDouble()
        return if (union == 0.0) 0.0 else intersection / union
    }
}
