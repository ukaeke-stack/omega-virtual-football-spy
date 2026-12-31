package com.example.data.phase8

import com.example.data.local.EventIdentityMatchEntity
import com.example.data.model.IdentityMatchStatus
import java.util.Locale
import kotlin.math.abs
import org.json.JSONObject

/**
 * Advanced cross-platform event correlation engine building on Phase 3 identity matching.
 *
 * Core safety guarantees:
 * 1. Strictly enforces category isolation — never matches across different VirtualCategory IDs.
 * 2. Strictly enforces platform separation — never matches an event against its own platform.
 * 3. False-positive prevention: matching team names alone, matching scores alone, or matching
 *    kickoff times alone NEVER produce EXACT_MATCH or HIGH_CONFIDENCE_CANDIDATE.
 * 4. Ambiguous-match detection: when an event has multiple plausible candidates on the same
 *    opposing platform within a close score margin, marks them as ambiguous and REQUIRES_MANUAL_REVIEW.
 * 5. Never automatically merges uncertain event identities; original platform IDs stay untouched.
 */
object CrossPlatformMatchingEngine {

    const val EXACT_ID_MIN_LENGTH = 5
    const val KICKOFF_EXACT_WINDOW_MS = 60_000L // 1 minute
    const val KICKOFF_NEAR_WINDOW_MS = 10L * 60_000L // 10 minutes
    const val KICKOFF_MAX_WINDOW_MS = 30L * 60_000L // 30 minutes
    const val AMBIGUITY_MARGIN = 0.12
    const val MIN_CANDIDATE_SCORE = 0.45

    private val genericSourceIds = setOf("1", "0", "match", "event", "game", "virtual", "na", "null", "none", "unknown", "test")

    fun evaluateAllPairs(
        events: List<CrossPlatformEventSnapshot>,
        existingPhase3Matches: List<EventIdentityMatchEntity> = emptyList()
    ): List<EvaluatedPair> {
        if (events.size < 2) return emptyList()

        val confirmedPhase3Pairs = existingPhase3Matches
            .filter { it.matchStatus == IdentityMatchStatus.CONFIRMED_MATCH.name }
            .map { Phase8Utils.pairKey(it.primaryEventId, it.candidateEventId) }
            .toSet()

        val rejectedPhase3Pairs = existingPhase3Matches
            .filter { it.matchStatus == IdentityMatchStatus.REJECTED_DIFFERENT_EVENTS.name }
            .map { Phase8Utils.pairKey(it.primaryEventId, it.candidateEventId) }
            .toSet()

        // Partition strictly by categoryId to guarantee cross-category isolation
        val byCategory = events.groupBy { it.categoryId }
        val rawResults = mutableListOf<EvaluatedPair>()

        for ((_, catEvents) in byCategory) {
            val ordered = catEvents.sortedBy { it.eventId }
            for (i in ordered.indices) {
                for (j in i + 1 until ordered.size) {
                    val a = ordered[i]
                    val b = ordered[j]
                    if (a.platformId == b.platformId) continue
                    if (a.categoryId != b.categoryId) continue

                    val normPairKey = Phase8Utils.pairKey(a.normalizedEventId, b.normalizedEventId)
                    val evPairKey = Phase8Utils.pairKey(a.eventId, b.eventId)
                    val isPhase3Confirmed = normPairKey in confirmedPhase3Pairs || evPairKey in confirmedPhase3Pairs
                    val isPhase3Rejected = normPairKey in rejectedPhase3Pairs || evPairKey in rejectedPhase3Pairs

                    val evaluated = evaluatePair(
                        eventA = a,
                        eventB = b,
                        hasVerifiedPhase3Link = isPhase3Confirmed,
                        isPhase3Rejected = isPhase3Rejected
                    ) ?: continue

                    rawResults.add(evaluated)
                }
            }
        }

        return applyAmbiguityDetection(rawResults)
            .sortedWith(compareByDescending<EvaluatedPair> { it.isAmbiguous }.thenByDescending { it.confidenceScore })
    }

    fun evaluatePair(
        eventA: CrossPlatformEventSnapshot,
        eventB: CrossPlatformEventSnapshot,
        hasVerifiedPhase3Link: Boolean = false,
        isPhase3Rejected: Boolean = false
    ): EvaluatedPair? {
        if (eventA.platformId == eventB.platformId) return null
        if (eventA.categoryId != eventB.categoryId) return null

        val pKey = Phase8Utils.pairKey(eventA.eventId, eventB.eventId)
        val evidence = mutableListOf<EvidenceComponent>()

        if (isPhase3Rejected) {
            evidence.add(
                EvidenceComponent(
                    evidenceType = "EXISTING_PHASE3_LINK",
                    valueA = eventA.eventId,
                    valueB = eventB.eventId,
                    weightApplied = 0.0,
                    contribution = 0.0,
                    isSupporting = false,
                    notes = "Previously marked REJECTED_DIFFERENT_EVENTS in Phase 3 verification."
                )
            )
            return EvaluatedPair(
                eventA = eventA,
                eventB = eventB,
                pairKey = pKey,
                confidenceScore = 0.0,
                classification = CrossPlatformMatchClassification.REJECTED_MATCH,
                evidence = evidence,
                scoreBreakdownJson = buildBreakdownJson(0.0, evidence, CrossPlatformMatchClassification.REJECTED_MATCH),
                evidenceSummary = "Rejected based on existing Phase 3 verification decision."
            )
        }

        var score = 0.0
        var strongIndependentSignals = 0

        // 1. Exact platform-specific source event identifier matching (deterministic only when teams do not conflict)
        val idA = eventA.sourceEventId?.trim()?.lowercase(Locale.US)?.takeIf { it.length >= EXACT_ID_MIN_LENGTH && it !in genericSourceIds }
        val idB = eventB.sourceEventId?.trim()?.lowercase(Locale.US)?.takeIf { it.length >= EXACT_ID_MIN_LENGTH && it !in genericSourceIds }
        val exactIdMatched = idA != null && idB != null && idA == idB
        if (exactIdMatched) {
            strongIndependentSignals++
            score += 0.40
            evidence.add(
                EvidenceComponent(
                    evidenceType = "EXACT_SOURCE_ID",
                    valueA = eventA.sourceEventId ?: "",
                    valueB = eventB.sourceEventId ?: "",
                    weightApplied = 0.40,
                    contribution = 0.40,
                    isSupporting = true,
                    notes = "Non-trivial platform source event IDs match exactly."
                )
            )
        }

        // 2. Existing verified Phase 3 relationship
        if (hasVerifiedPhase3Link) {
            strongIndependentSignals++
            score += 0.35
            evidence.add(
                EvidenceComponent(
                    evidenceType = "EXISTING_PHASE3_LINK",
                    valueA = eventA.normalizedEventId,
                    valueB = eventB.normalizedEventId,
                    weightApplied = 0.35,
                    contribution = 0.35,
                    isSupporting = true,
                    notes = "Existing Phase 3 confirmed match link."
                )
            )
        }

        // 3. Home & Away team similarity (normalized names)
        val homeSim = tokenAndCharSimilarity(eventA.homeTeamNormalized, eventB.homeTeamNormalized)
        val awaySim = tokenAndCharSimilarity(eventA.awayTeamNormalized, eventB.awayTeamNormalized)
        val teamsAligned = homeSim >= 0.75 && awaySim >= 0.75
        val teamsSwapped = tokenAndCharSimilarity(eventA.homeTeamNormalized, eventB.awayTeamNormalized) >= 0.80 &&
            tokenAndCharSimilarity(eventA.awayTeamNormalized, eventB.homeTeamNormalized) >= 0.80

        if (homeSim > 0.0) {
            val contrib = homeSim * 0.18
            score += contrib
            evidence.add(
                EvidenceComponent(
                    evidenceType = "HOME_TEAM",
                    valueA = eventA.homeTeamRaw,
                    valueB = eventB.homeTeamRaw,
                    weightApplied = 0.18,
                    contribution = round3(contrib),
                    isSupporting = homeSim >= 0.65,
                    notes = "Normalized similarity=${"%.2f".format(Locale.US, homeSim)}."
                )
            )
        }
        if (awaySim > 0.0) {
            val contrib = awaySim * 0.18
            score += contrib
            evidence.add(
                EvidenceComponent(
                    evidenceType = "AWAY_TEAM",
                    valueA = eventA.awayTeamRaw,
                    valueB = eventB.awayTeamRaw,
                    weightApplied = 0.18,
                    contribution = round3(contrib),
                    isSupporting = awaySim >= 0.65,
                    notes = "Normalized similarity=${"%.2f".format(Locale.US, awaySim)}."
                )
            )
        }
        if (teamsAligned) {
            strongIndependentSignals++
        } else if (teamsSwapped) {
            evidence.add(
                EvidenceComponent(
                    evidenceType = "CONFLICT_WARNING",
                    valueA = eventA.displayLabel,
                    valueB = eventB.displayLabel,
                    weightApplied = 0.0,
                    contribution = 0.0,
                    isSupporting = false,
                    notes = "Home and away teams appear reversed across platforms — manual review required."
                )
            )
        } else if (exactIdMatched) {
            // Exact ID match with conflicting team names is suspicious — penalize & force manual review
            score -= 0.30
            evidence.add(
                EvidenceComponent(
                    evidenceType = "CONFLICT_WARNING",
                    valueA = eventA.displayLabel,
                    valueB = eventB.displayLabel,
                    weightApplied = 0.30,
                    contribution = -0.30,
                    isSupporting = false,
                    notes = "Source IDs match, but team names diverge substantially."
                )
            )
        }

        // 4. Event time (scheduled kickoff) proximity — strictly EVENT_TIME, NEVER observation time
        val eventTimeDeltaMs = if (eventA.scheduledKickoffMs != null && eventB.scheduledKickoffMs != null) {
            abs(eventA.scheduledKickoffMs - eventB.scheduledKickoffMs)
        } else null

        if (eventTimeDeltaMs != null) {
            when {
                eventTimeDeltaMs <= KICKOFF_EXACT_WINDOW_MS -> {
                    strongIndependentSignals++
                    score += 0.22
                    evidence.add(
                        EvidenceComponent(
                            evidenceType = "EVENT_TIME_PROXIMITY",
                            valueA = Phase8Utils.formatUtcOrUnknown(eventA.scheduledKickoffMs),
                            valueB = Phase8Utils.formatUtcOrUnknown(eventB.scheduledKickoffMs),
                            weightApplied = 0.22,
                            contribution = 0.22,
                            isSupporting = true,
                            notes = "Scheduled event times within 1 minute (delta=${Phase8Utils.formatDeltaMs(eventTimeDeltaMs)})."
                        )
                    )
                }
                eventTimeDeltaMs <= KICKOFF_NEAR_WINDOW_MS -> {
                    strongIndependentSignals++
                    score += 0.14
                    evidence.add(
                        EvidenceComponent(
                            evidenceType = "EVENT_TIME_PROXIMITY",
                            valueA = Phase8Utils.formatUtcOrUnknown(eventA.scheduledKickoffMs),
                            valueB = Phase8Utils.formatUtcOrUnknown(eventB.scheduledKickoffMs),
                            weightApplied = 0.14,
                            contribution = 0.14,
                            isSupporting = true,
                            notes = "Scheduled event times within 10 minutes (delta=${Phase8Utils.formatDeltaMs(eventTimeDeltaMs)})."
                        )
                    )
                }
                eventTimeDeltaMs <= KICKOFF_MAX_WINDOW_MS -> {
                    score += 0.05
                    evidence.add(
                        EvidenceComponent(
                            evidenceType = "EVENT_TIME_PROXIMITY",
                            valueA = Phase8Utils.formatUtcOrUnknown(eventA.scheduledKickoffMs),
                            valueB = Phase8Utils.formatUtcOrUnknown(eventB.scheduledKickoffMs),
                            weightApplied = 0.05,
                            contribution = 0.05,
                            isSupporting = true,
                            notes = "Scheduled event times within 30 minutes (weak proximity)."
                        )
                    )
                }
                else -> {
                    score -= 0.25
                    evidence.add(
                        EvidenceComponent(
                            evidenceType = "CONFLICT_WARNING",
                            valueA = Phase8Utils.formatUtcOrUnknown(eventA.scheduledKickoffMs),
                            valueB = Phase8Utils.formatUtcOrUnknown(eventB.scheduledKickoffMs),
                            weightApplied = 0.25,
                            contribution = -0.25,
                            isSupporting = false,
                            notes = "Scheduled event times diverge by ${Phase8Utils.formatDeltaMs(eventTimeDeltaMs)}."
                        )
                    )
                }
            }
        } else {
            evidence.add(
                EvidenceComponent(
                    evidenceType = "EVENT_TIME_PROXIMITY",
                    valueA = Phase8Utils.formatUtcOrUnknown(eventA.scheduledKickoffMs),
                    valueB = Phase8Utils.formatUtcOrUnknown(eventB.scheduledKickoffMs),
                    weightApplied = 0.0,
                    contribution = 0.0,
                    isSupporting = false,
                    notes = "EVENT_TIME missing on one or both sides — observation time is NOT substituted."
                )
            )
        }

        // 5. Competition / virtual league similarity
        if (!eventA.competitionNormalized.isNullOrBlank() && !eventB.competitionNormalized.isNullOrBlank()) {
            val compSim = tokenAndCharSimilarity(eventA.competitionNormalized, eventB.competitionNormalized)
            if (compSim >= 0.7) {
                score += 0.09 * compSim
                evidence.add(
                    EvidenceComponent(
                        evidenceType = "COMPETITION",
                        valueA = eventA.competitionRaw ?: eventA.competitionNormalized,
                        valueB = eventB.competitionRaw ?: eventB.competitionNormalized,
                        weightApplied = 0.09,
                        contribution = round3(0.09 * compSim),
                        isSupporting = true,
                        notes = "Competition/league similarity=${"%.2f".format(Locale.US, compSim)}."
                    )
                )
            }
        }

        // 6. Sequence / ordering hint match (when present)
        if (!eventA.sequenceHint.isNullOrBlank() && !eventB.sequenceHint.isNullOrBlank()) {
            val sameSeq = eventA.sequenceHint.equals(eventB.sequenceHint, ignoreCase = true)
            if (sameSeq) {
                score += 0.06
                evidence.add(
                    EvidenceComponent(
                        evidenceType = "SEQUENCE",
                        valueA = eventA.sequenceHint,
                        valueB = eventB.sequenceHint,
                        weightApplied = 0.06,
                        contribution = 0.06,
                        isSupporting = true,
                        notes = "Round/sequence identifiers align."
                    )
                )
            }
        }

        // 7. Score alignment (supporting signal ONLY — never sufficient by itself)
        if (eventA.homeScore != null && eventA.awayScore != null && eventB.homeScore != null && eventB.awayScore != null) {
            if (eventA.homeScore == eventB.homeScore && eventA.awayScore == eventB.awayScore) {
                score += 0.05
                evidence.add(
                    EvidenceComponent(
                        evidenceType = "SCORE_ALIGNMENT",
                        valueA = eventA.scoreText,
                        valueB = eventB.scoreText,
                        weightApplied = 0.05,
                        contribution = 0.05,
                        isSupporting = true,
                        notes = "Scores agree (supporting signal only; never proves identity alone)."
                    )
                )
            } else {
                score -= 0.08
                evidence.add(
                    EvidenceComponent(
                        evidenceType = "CONFLICT_WARNING",
                        valueA = eventA.scoreText,
                        valueB = eventB.scoreText,
                        weightApplied = 0.08,
                        contribution = -0.08,
                        isSupporting = false,
                        notes = "Scores disagree (${eventA.scoreText} vs ${eventB.scoreText}) — preserved as discrepancy if matched."
                    )
                )
            }
        }

        // 8. Lifecycle status alignment
        if (eventA.eventStatusNormalized != "UNKNOWN" && eventB.eventStatusNormalized != "UNKNOWN") {
            val sameState = eventA.eventStatusNormalized.equals(eventB.eventStatusNormalized, ignoreCase = true)
            if (sameState) {
                score += 0.03
                evidence.add(
                    EvidenceComponent(
                        evidenceType = "STATUS_ALIGNMENT",
                        valueA = eventA.eventStatusNormalized,
                        valueB = eventB.eventStatusNormalized,
                        weightApplied = 0.03,
                        contribution = 0.03,
                        isSupporting = true,
                        notes = "Normalized lifecycle states match."
                    )
                )
            }
        }

        // 9. Source metadata / provenance verification note
        if (eventA.verificationStatus == "VERIFIED" && eventB.verificationStatus == "VERIFIED") {
            score += 0.02
            evidence.add(
                EvidenceComponent(
                    evidenceType = "SOURCE_METADATA",
                    valueA = "${eventA.acquisitionMethod}/${eventA.verificationStatus}",
                    valueB = "${eventB.acquisitionMethod}/${eventB.verificationStatus}",
                    weightApplied = 0.02,
                    contribution = 0.02,
                    isSupporting = true,
                    notes = "Both records verified under Phase 3 pipeline."
                )
            )
        }

        val bounded = round3(score.coerceIn(0.0, 1.0))

        // Hard false-positive prevention guard:
        // Reject pairs that rely on a single superficial signal (team names alone, scores alone, kickoff alone)
        if (!exactIdMatched && !hasVerifiedPhase3Link && !teamsAligned) {
            if (bounded < MIN_CANDIDATE_SCORE && !teamsSwapped) return null
        }

        // Cap confidence when only ONE independent signal exists (e.g., team names only without event time or ID)
        val effectiveScore = when {
            strongIndependentSignals <= 1 && !exactIdMatched && !hasVerifiedPhase3Link ->
                bounded.coerceAtMost(0.58)
            else -> bounded
        }

        if (effectiveScore < MIN_CANDIDATE_SCORE && !exactIdMatched && !hasVerifiedPhase3Link) {
            return null
        }

        val hasConflictWarning = evidence.any { it.evidenceType == "CONFLICT_WARNING" && it.contribution <= -0.25 }
        val classification = when {
            hasConflictWarning || teamsSwapped -> CrossPlatformMatchClassification.REQUIRES_MANUAL_REVIEW
            (exactIdMatched && teamsAligned) && (eventTimeDeltaMs == null || eventTimeDeltaMs <= KICKOFF_EXACT_WINDOW_MS) ->
                CrossPlatformMatchClassification.EXACT_MATCH
            hasVerifiedPhase3Link && teamsAligned ->
                CrossPlatformMatchClassification.EXACT_MATCH
            effectiveScore >= 0.78 && strongIndependentSignals >= 2 ->
                CrossPlatformMatchClassification.HIGH_CONFIDENCE_CANDIDATE
            effectiveScore >= 0.60 && strongIndependentSignals >= 2 ->
                CrossPlatformMatchClassification.MODERATE_CONFIDENCE_CANDIDATE
            effectiveScore >= MIN_CANDIDATE_SCORE && strongIndependentSignals >= 1 ->
                CrossPlatformMatchClassification.LOW_CONFIDENCE_CANDIDATE
            else -> CrossPlatformMatchClassification.UNMATCHED
        }

        if (classification == CrossPlatformMatchClassification.UNMATCHED) return null

        val summary = "${eventA.platformId} '${eventA.displayLabel}' ↔ ${eventB.platformId} '${eventB.displayLabel}' " +
            "[${classification.name}, score=${"%.2f".format(Locale.US, effectiveScore)}, signals=$strongIndependentSignals]"

        return EvaluatedPair(
            eventA = eventA,
            eventB = eventB,
            pairKey = pKey,
            confidenceScore = effectiveScore,
            classification = classification,
            evidence = evidence,
            scoreBreakdownJson = buildBreakdownJson(effectiveScore, evidence, classification),
            evidenceSummary = summary
        )
    }

    private fun applyAmbiguityDetection(pairs: List<EvaluatedPair>): List<EvaluatedPair> {
        if (pairs.size < 2) return pairs

        val ambiguousKeys = mutableMapOf<String, String>()

        // Group by (sourceEventId, targetPlatformId) to detect 1-to-many collisions
        val edgesByEventAndTarget = mutableMapOf<Pair<String, String>, MutableList<EvaluatedPair>>()
        for (p in pairs) {
            if (p.classification == CrossPlatformMatchClassification.REJECTED_MATCH) continue
            edgesByEventAndTarget.getOrPut(p.eventA.eventId to p.eventB.platformId) { mutableListOf() }.add(p)
            edgesByEventAndTarget.getOrPut(p.eventB.eventId to p.eventA.platformId) { mutableListOf() }.add(p)
        }

        for ((key, candidates) in edgesByEventAndTarget) {
            if (candidates.size < 2) continue
            val sorted = candidates.sortedByDescending { it.confidenceScore }
            val topScore = sorted[0].confidenceScore
            val competing = sorted.filter { topScore - it.confidenceScore <= AMBIGUITY_MARGIN && it.confidenceScore >= MIN_CANDIDATE_SCORE }
            if (competing.size >= 2) {
                val note = "Ambiguous: event ${key.first} has ${competing.size} competing matches on ${key.second} within ${"%.2f".format(Locale.US, AMBIGUITY_MARGIN)} confidence margin."
                competing.forEach { ambiguousKeys[it.pairKey] = note }
            }
        }

        return pairs.map { p ->
            val note = ambiguousKeys[p.pairKey]
            if (note != null) {
                p.copy(
                    isAmbiguous = true,
                    ambiguityNotes = note,
                    classification = CrossPlatformMatchClassification.REQUIRES_MANUAL_REVIEW
                )
            } else {
                p
            }
        }
    }

    private fun tokenAndCharSimilarity(a: String, b: String): Double {
        val na = a.trim().lowercase(Locale.US).replace(Regex("[^a-z0-9\\s]"), "").replace(Regex("\\s+"), " ")
        val nb = b.trim().lowercase(Locale.US).replace(Regex("[^a-z0-9\\s]"), "").replace(Regex("\\s+"), " ")
        if (na.isBlank() || nb.isBlank()) return 0.0
        if (na == nb) return 1.0

        val setA = na.split(" ").filter { it.isNotBlank() }.toSet()
        val setB = nb.split(" ").filter { it.isNotBlank() }.toSet()
        val jaccard = if (setA.isEmpty() || setB.isEmpty()) 0.0
        else setA.intersect(setB).size.toDouble() / setA.union(setB).size.toDouble()

        val dist = levenshtein(na, nb)
        val maxLen = maxOf(na.length, nb.length).toDouble()
        val levSim = if (maxLen == 0.0) 1.0 else (1.0 - dist / maxLen).coerceIn(0.0, 1.0)

        return (0.55 * jaccard + 0.45 * levSim).coerceIn(0.0, 1.0)
    }

    private fun levenshtein(s: String, t: String): Int {
        if (s == t) return 0
        if (s.isEmpty()) return t.length
        if (t.isEmpty()) return s.length
        var prev = IntArray(t.length + 1) { it }
        var curr = IntArray(t.length + 1)
        for (i in s.indices) {
            curr[0] = i + 1
            for (j in t.indices) {
                val cost = if (s[i] == t[j]) 0 else 1
                curr[j + 1] = minOf(curr[j] + 1, prev[j + 1] + 1, prev[j] + cost)
            }
            val tmp = prev
            prev = curr
            curr = tmp
        }
        return prev[t.length]
    }

    private fun buildBreakdownJson(
        score: Double,
        evidence: List<EvidenceComponent>,
        classification: CrossPlatformMatchClassification
    ): String {
        val obj = JSONObject()
        obj.put("confidenceScore", round3(score))
        obj.put("classification", classification.name)
        val weights = JSONObject()
        for (ev in evidence) {
            weights.put(ev.evidenceType, round3(ev.contribution))
        }
        obj.put("contributions", weights)
        return obj.toString()
    }

    private fun round3(value: Double): Double =
        if (value.isNaN() || value.isInfinite()) 0.0 else kotlin.math.round(value * 1000.0) / 1000.0
}
