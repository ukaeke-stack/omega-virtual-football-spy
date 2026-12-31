package com.example.data.phase3

import com.example.data.model.StandardEventStatus
import com.example.data.model.VirtualCategory
import java.security.MessageDigest
import java.text.Normalizer
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone
import org.json.JSONObject

/**
 * Normalizes raw IdentifiedEvent records into canonical team names, competition names,
 * timestamps, nullable scores, StandardEventStatus, deterministic SHA-256 checksums,
 * and normalized identity keys — while preserving all raw fields and missing values intact.
 */
object EventNormalizationEngine {

    private val isoFormats = listOf(
        "yyyy-MM-dd'T'HH:mm:ss.SSS'Z'",
        "yyyy-MM-dd'T'HH:mm:ss'Z'",
        "yyyy-MM-dd'T'HH:mm:ssXXX",
        "yyyy-MM-dd'T'HH:mm:ss",
        "yyyy-MM-dd HH:mm:ss",
        "yyyy-MM-dd HH:mm",
        "yyyy-MM-dd"
    )

    fun normalize(raw: IdentifiedEvent): NormalizedEventCandidate {
        val homeRawClean = collapseWhitespace(raw.homeTeamRaw)
        val awayRawClean = collapseWhitespace(raw.awayTeamRaw)
        val homeNormalized = normalizeTeamName(homeRawClean)
        val awayNormalized = normalizeTeamName(awayRawClean)
        val compRawClean = raw.competitionRaw?.let { collapseWhitespace(it) }?.takeIf { it.isNotBlank() }
        val compNormalized = compRawClean?.let { normalizeGenericText(it) }

        val validCategory = VirtualCategory.fromId(raw.categoryId)?.id
        val invalidCategory = validCategory == null

        val kickoffRawClean = raw.scheduledKickoffRaw?.trim()?.takeIf { it.isNotBlank() }
        val kickoffMs = parseTimestampMillis(kickoffRawClean)
        val kickoffParseFailed = kickoffRawClean != null && kickoffMs == null

        val scoreParseFailed = (raw.homeScore != null && raw.homeScore < 0) ||
            (raw.awayScore != null && raw.awayScore < 0) ||
            ((raw.homeScore == null) != (raw.awayScore == null)) ||
            (!raw.scoreRaw.isNullOrBlank() && (raw.homeScore == null || raw.awayScore == null))

        val safeHomeScore = raw.homeScore?.takeIf { it >= 0 }
        val safeAwayScore = raw.awayScore?.takeIf { it >= 0 }
        val stdStatus = StandardEventStatus.fromRaw(raw.eventStatusRaw)

        val eventName = raw.eventName?.let { collapseWhitespace(it) }
            ?.takeIf { it.isNotBlank() }
            ?: if (homeRawClean.isNotBlank() && awayRawClean.isNotBlank()) {
                "$homeRawClean vs $awayRawClean"
            } else {
                "Unnamed Virtual Event"
            }

        // Kickoff bucket rounded to minute for checksum/identity stability across platforms
        val kickoffBucket = kickoffMs?.let { (it / 60_000L).toString() } ?: "no_kickoff"
        val dayBucket = (raw.observedAtMs / 86_400_000L).toString()
        val timeBucketForIdentity = kickoffMs?.let { (it / 60_000L).toString() } ?: "day_$dayBucket"

        val identityKey = listOf(
            validCategory ?: (raw.categoryId ?: "unknown_category"),
            homeNormalized.ifBlank { "missing_home" },
            awayNormalized.ifBlank { "missing_away" },
            timeBucketForIdentity
        ).joinToString("|")

        val checksumSeed = listOf(
            validCategory ?: (raw.categoryId ?: "unknown_category"),
            compNormalized ?: "",
            homeNormalized,
            awayNormalized,
            kickoffBucket,
            safeHomeScore?.toString() ?: "null",
            safeAwayScore?.toString() ?: "null",
            stdStatus.name
        ).joinToString("|")
        val normalizedChecksum = sha256(checksumSeed)
        val rawSha = sha256(raw.rawPayload)

        val normalizedJson = JSONObject().apply {
            put("platformId", raw.platformId)
            put("categoryId", validCategory ?: JSONObject.NULL)
            put("sourceEventId", raw.sourceEventId ?: JSONObject.NULL)
            put("eventName", eventName)
            put("homeTeam", homeNormalized)
            put("awayTeam", awayNormalized)
            put("competition", compNormalized ?: JSONObject.NULL)
            put("scheduledKickoffMs", kickoffMs ?: JSONObject.NULL)
            put("observedAtMs", raw.observedAtMs)
            put("homeScore", safeHomeScore ?: JSONObject.NULL)
            put("awayScore", safeAwayScore ?: JSONObject.NULL)
            put("standardStatus", stdStatus.name)
            put("acquisitionMethod", raw.acquisitionMethod)
            put("sourceReference", raw.sourceReference)
            put("normalizedChecksum", normalizedChecksum)
            put("identityKey", identityKey)
        }.toString()

        val incompleteOptional = compNormalized == null ||
            kickoffMs == null ||
            safeHomeScore == null ||
            safeAwayScore == null ||
            stdStatus == StandardEventStatus.UNKNOWN

        return NormalizedEventCandidate(
            platformId = raw.platformId,
            categoryId = validCategory ?: raw.categoryId,
            sourceEventId = raw.sourceEventId?.trim()?.takeIf { it.isNotBlank() },
            eventName = eventName,
            homeTeamRaw = homeRawClean,
            awayTeamRaw = awayRawClean,
            homeTeamNormalized = homeNormalized,
            awayTeamNormalized = awayNormalized,
            competitionRaw = compRawClean,
            competitionNormalized = compNormalized,
            scheduledKickoffMs = kickoffMs,
            scheduledKickoffRaw = kickoffRawClean,
            kickoffParseFailed = kickoffParseFailed,
            observedAtMs = raw.observedAtMs,
            homeScore = safeHomeScore,
            awayScore = safeAwayScore,
            scoreParseFailed = scoreParseFailed,
            eventStatusRaw = raw.eventStatusRaw?.trim()?.takeIf { it.isNotBlank() },
            eventStatusNormalized = stdStatus,
            acquisitionMethod = raw.acquisitionMethod,
            sourceReference = raw.sourceReference,
            rawPayload = raw.rawPayload,
            normalizedPayloadJson = normalizedJson,
            rawPayloadSha256 = rawSha,
            normalizedEventChecksum = normalizedChecksum,
            eventIdentityKey = identityKey,
            hasInvalidCategory = invalidCategory,
            hasIncompleteOptionalFields = incompleteOptional
        )
    }

    fun normalizeTeamName(raw: String): String {
        val base = normalizeGenericText(raw)
        if (base.isEmpty()) return ""
        val tokens = base.split(" ").filter { it.isNotBlank() }.toMutableList()
        // Conservative trailing/prefix club suffix normalization only
        if (tokens.size > 1 && tokens.last() in setOf("fc", "cf", "afc", "sc")) {
            tokens.removeAt(tokens.lastIndex)
        }
        val joined = tokens.joinToString(" ")
        return when (joined) {
            "man utd", "man united" -> "manchester united"
            "man city" -> "manchester city"
            else -> joined
        }
    }

    fun normalizeGenericText(raw: String): String {
        val decomposed = Normalizer.normalize(raw.trim(), Normalizer.Form.NFD)
        val withoutDiacritics = decomposed.replace(Regex("\\p{InCombiningDiacriticalMarks}+"), "")
        return withoutDiacritics
            .lowercase(Locale.US)
            .replace(Regex("[^a-z0-9\\s]"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
    }

    fun parseTimestampMillis(raw: String?): Long? {
        val clean = raw?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        // Numeric epoch seconds or milliseconds
        clean.toLongOrNull()?.let { numeric ->
            return when {
                numeric in 1_000_000_000L..9_999_999_999L -> numeric * 1000L
                numeric in 1_000_000_000_000L..9_999_999_999_999L -> numeric
                else -> null
            }
        }
        for (pattern in isoFormats) {
            try {
                val sdf = SimpleDateFormat(pattern, Locale.US).apply {
                    isLenient = false
                    timeZone = TimeZone.getTimeZone("UTC")
                }
                val parsed = sdf.parse(clean)
                if (parsed != null) return parsed.time
            } catch (_: Exception) {
                // Try next pattern
            }
        }
        return null
    }

    private fun collapseWhitespace(raw: String): String =
        raw.trim().replace(Regex("\\s+"), " ")

    fun sha256(input: String): String {
        val bytes = MessageDigest.getInstance("SHA-256").digest(input.toByteArray(Charsets.UTF_8))
        return bytes.joinToString("") { "%02x".format(it) }
    }
}
