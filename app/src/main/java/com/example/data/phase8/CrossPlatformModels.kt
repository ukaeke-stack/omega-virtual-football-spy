package com.example.data.phase8

import java.security.MessageDigest
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

enum class CrossPlatformMatchClassification(val label: String, val isVerifiedRelation: Boolean) {
    EXACT_MATCH("Exact Match", false), // Becomes approved link only after governance approval / verified source ID policy
    HIGH_CONFIDENCE_CANDIDATE("High Confidence", false),
    MODERATE_CONFIDENCE_CANDIDATE("Moderate Confidence", false),
    LOW_CONFIDENCE_CANDIDATE("Low Confidence", false),
    UNMATCHED("Unmatched", false),
    REQUIRES_MANUAL_REVIEW("Requires Manual Review", false),
    REJECTED_MATCH("Rejected Match", false);

    companion object {
        fun fromRaw(raw: String?): CrossPlatformMatchClassification =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: REQUIRES_MANUAL_REVIEW
    }
}

enum class MatchReviewStatus(val label: String) {
    PENDING_REVIEW("Pending Review"),
    APPROVED("Approved"),
    REJECTED("Rejected"),
    FURTHER_REVIEW_REQUESTED("Further Review"),
    REVOKED_CORRECTED("Revoked / Corrected");

    companion object {
        fun fromRaw(raw: String?): MatchReviewStatus =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: PENDING_REVIEW
    }
}

enum class ReviewDecisionAction(val label: String) {
    APPROVE("Approve Match"),
    REJECT("Reject Match"),
    REQUEST_FURTHER_REVIEW("Request Further Review"),
    CORRECT_REVOKE("Revoke / Correct Identity");

    companion object {
        fun fromRaw(raw: String?): ReviewDecisionAction =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: REQUEST_FURTHER_REVIEW
    }
}

enum class DiscrepancyType(val label: String) {
    SCORE_DISCREPANCY("Score Discrepancy"),
    FINAL_SCORE_DISCREPANCY("Final Score Discrepancy"),
    TEAM_NAME_DISCREPANCY("Team Name Discrepancy"),
    TIMESTAMP_DISCREPANCY("Timestamp Discrepancy"),
    LIFECYCLE_DISCREPANCY("Lifecycle Discrepancy"),
    MISSING_RECORD("Missing Record"),
    CONFLICTING_OBSERVATION("Conflicting Observation"),
    DELAYED_OBSERVATION("Delayed Observation");

    companion object {
        fun fromRaw(raw: String?): DiscrepancyType =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: CONFLICTING_OBSERVATION
    }
}

enum class DiscrepancySeverity(val label: String) {
    LOW("Low"),
    MEDIUM("Medium"),
    HIGH("High"),
    CRITICAL("Critical");

    companion object {
        fun fromRaw(raw: String?): DiscrepancySeverity =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: MEDIUM
    }
}

enum class PlatformCoverageTier(val label: String) {
    NO_DATA("No Data"),
    INSUFFICIENT_EVIDENCE("Insufficient Evidence"),
    LIMITED_COVERAGE("Limited Coverage"),
    MODERATE_COVERAGE("Moderate Coverage"),
    STRONG_COVERAGE("Strong Coverage");

    companion object {
        fun fromRaw(raw: String?): PlatformCoverageTier =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: NO_DATA
    }
}

enum class TimestampSemanticType(val label: String) {
    EVENT_TIME("Event Time (Scheduled Kickoff)"),
    SOURCE_PUBLISHED_TIME("Source Published Time"),
    FIRST_OBSERVED_TIME("First Observed Time"),
    LAST_OBSERVED_TIME("Last Observed Time"),
    DATA_RETRIEVAL_TIME("Data Retrieval Time")
}

data class CrossPlatformEventSnapshot(
    val eventId: String,
    val normalizedEventId: String,
    val platformId: String,
    val categoryId: String,
    val sourceEventId: String?,
    val homeTeamRaw: String,
    val awayTeamRaw: String,
    val homeTeamNormalized: String,
    val awayTeamNormalized: String,
    val competitionRaw: String?,
    val competitionNormalized: String?,
    val scheduledKickoffMs: Long?, // EVENT_TIME (nullable — never invented)
    val sourcePublishedMs: Long?,  // SOURCE_PUBLISHED_TIME (nullable — never invented)
    val firstObservedAtMs: Long,   // FIRST_OBSERVED_TIME
    val latestObservedAtMs: Long,  // LAST_OBSERVED_TIME
    val dataRetrievalMs: Long?,    // DATA_RETRIEVAL_TIME
    val homeScore: Int?,
    val awayScore: Int?,
    val eventStatusRaw: String?,
    val eventStatusNormalized: String,
    val verificationStatus: String,
    val observationCount: Int,
    val acquisitionMethod: String,
    val sourceReference: String,
    val rawPayload: String,
    val sequenceHint: String? = null,
    val sourceTable: String = "HISTORICAL_VAULT"
) {
    val displayLabel: String
        get() = "$homeTeamRaw vs $awayTeamRaw"

    val scoreText: String
        get() = if (homeScore != null && awayScore != null) "$homeScore-$awayScore" else "N/A"
}

data class EvidenceComponent(
    val evidenceType: String,
    val valueA: String,
    val valueB: String,
    val weightApplied: Double,
    val contribution: Double,
    val isSupporting: Boolean,
    val notes: String
)

data class EvaluatedPair(
    val eventA: CrossPlatformEventSnapshot,
    val eventB: CrossPlatformEventSnapshot,
    val pairKey: String,
    val confidenceScore: Double,
    val classification: CrossPlatformMatchClassification,
    val isAmbiguous: Boolean = false,
    val ambiguityNotes: String? = null,
    val evidence: List<EvidenceComponent>,
    val scoreBreakdownJson: String,
    val evidenceSummary: String
)

data class CrossPlatformPatternFinding(
    val id: String,
    val title: String,
    val scopeLabel: String,
    val categoryId: String,
    val platformsInvolved: List<String>,
    val status: String, // COMPARABLE, INSUFFICIENT_DATA, PLATFORM_SPECIFIC
    val metricSummary: String,
    val detail: String,
    val limitation: String
)

data class NetworkNode(
    val platformId: String,
    val platformName: String,
    val coverageTier: PlatformCoverageTier,
    val totalEvents: Int,
    val verifiedEvents: Int,
    val isDataVerified: Boolean,
    val isHttpReachable: Boolean
)

data class NetworkEdge(
    val edgeId: String,
    val platformAId: String,
    val platformBId: String,
    val categoryId: String,
    val approvedCount: Int,
    val candidateCount: Int,
    val discrepancyCount: Int,
    val averageConfidence: Double,
    val isVerifiedConnection: Boolean
)

data class NetworkGraphSnapshot(
    val nodes: List<NetworkNode>,
    val edges: List<NetworkEdge>,
    val totalApprovedLinks: Int,
    val totalPendingCandidates: Int,
    val totalDiscrepancies: Int
)

data class CrossPlatformOverviewMetrics(
    val registeredPlatforms: Int = 0,
    val configuredPlatforms: Int = 0,
    val dataVerifiedPlatforms: Int = 0,
    val totalHistoricalEvents: Int = 0,
    val totalCandidates: Int = 0,
    val unresolvedCandidates: Int = 0,
    val approvedIdentities: Int = 0,
    val totalDiscrepancies: Int = 0,
    val scoreConflicts: Int = 0,
    val syncMeasurements: Int = 0,
    val reportsGenerated: Int = 0
)

internal object Phase8Utils {
    fun pairKey(eventIdA: String, eventIdB: String): String =
        if (eventIdA <= eventIdB) "$eventIdA|$eventIdB" else "$eventIdB|$eventIdA"

    fun sha256(input: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(input.toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }
    }

    fun formatUtcOrUnknown(ms: Long?): String {
        if (ms == null || ms <= 0L) return "Unknown"
        val fmt = SimpleDateFormat("yyyy-MM-dd HH:mm:ss 'UTC'", Locale.US)
        fmt.timeZone = TimeZone.getTimeZone("UTC")
        return fmt.format(Date(ms))
    }

    fun formatDeltaMs(deltaMs: Long?): String {
        if (deltaMs == null) return "Unknown"
        val absMs = kotlin.math.abs(deltaMs)
        val sign = when {
            deltaMs > 0L -> "+"
            deltaMs < 0L -> "-"
            else -> ""
        }
        return when {
            absMs < 1_000L -> "${sign}${absMs}ms"
            absMs < 60_000L -> "$sign${"%.1f".format(Locale.US, absMs / 1_000.0)}s"
            absMs < 3_600_000L -> "$sign${"%.1f".format(Locale.US, absMs / 60_000.0)}m"
            else -> "$sign${"%.2f".format(Locale.US, absMs / 3_600_000.0)}h"
        }
    }

    fun csvEscape(value: String?): String {
        if (value == null) return ""
        val needsQuotes = value.contains(',') || value.contains('"') || value.contains('\n') || value.contains('\r')
        return if (needsQuotes) "\"${value.replace("\"", "\"\"")}\"" else value
    }

    fun pctOrUnknown(value: Double?): String =
        if (value == null) "N/A" else "${"%.1f".format(Locale.US, value * 100.0)}%"
}
