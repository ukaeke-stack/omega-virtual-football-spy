package com.example.data.phase3

import com.example.data.model.IntegrationMethod
import com.example.data.model.VirtualCategory
import com.example.data.remote.ManualImportValidator
import com.example.data.remote.ValidatedImportRow
import org.json.JSONArray
import org.json.JSONObject

/**
 * Extracts raw virtual football event attributes from permitted sources:
 * - Authorized API JSON payloads
 * - Permitted website observation JSON-LD payloads
 * - Validated manual CSV imports
 * - Validated manual JSON imports
 *
 * Strictly preserves missing attributes as null without fabricating scores, competitions, or kickoff times.
 */
object EventIdentificationEngine {

    fun identifyFromAuthorizedApiJson(
        platformId: String,
        rawJson: String,
        sourceReference: String,
        defaultCategoryId: String?,
        observedAtMs: Long = System.currentTimeMillis(),
        acquisitionMethod: String = IntegrationMethod.AUTHORIZED_API.id
    ): List<IdentifiedEvent> {
        val trimmed = rawJson.trim()
        if (trimmed.isEmpty()) return emptyList()

        val items: JSONArray = try {
            when {
                trimmed.startsWith("[") -> JSONArray(trimmed)
                trimmed.startsWith("{") -> {
                    val obj = JSONObject(trimmed)
                    val candidateKeys = listOf(
                        "events", "matches", "fixtures", "virtualEvents",
                        "competitions", "data", "items", "records"
                    )
                    candidateKeys.firstNotNullOfOrNull { key ->
                        val v = obj.opt(key)
                        when (v) {
                            is JSONArray -> v
                            is JSONObject -> v.optJSONArray("events")
                                ?: v.optJSONArray("matches")
                                ?: v.optJSONArray("fixtures")
                            else -> null
                        }
                    } ?: JSONArray()
                }
                else -> return emptyList()
            }
        } catch (_: Exception) {
            return emptyList()
        }

        val results = mutableListOf<IdentifiedEvent>()
        for (i in 0 until items.length()) {
            val obj = items.optJSONObject(i) ?: continue
            results.add(
                extractFromJsonObject(
                    obj = obj,
                    platformId = platformId,
                    defaultCategoryId = defaultCategoryId,
                    observedAtMs = observedAtMs,
                    acquisitionMethod = acquisitionMethod,
                    sourceReference = sourceReference
                )
            )
        }
        return results
    }

    fun identifyFromPermittedWebPayload(
        platformId: String,
        payloadJson: String,
        sourceReference: String,
        defaultCategoryId: String?,
        observedAtMs: Long = System.currentTimeMillis()
    ): List<IdentifiedEvent> {
        val trimmed = payloadJson.trim()
        if (trimmed.isEmpty()) return emptyList()

        val array = try {
            when {
                trimmed.startsWith("{") -> {
                    val obj = JSONObject(trimmed)
                    obj.optJSONArray("sportsEvents")
                        ?: obj.optJSONArray("@graph")
                        ?: JSONArray().put(obj)
                }
                trimmed.startsWith("[") -> JSONArray(trimmed)
                else -> return emptyList()
            }
        } catch (_: Exception) {
            return emptyList()
        }

        val results = mutableListOf<IdentifiedEvent>()
        for (i in 0 until array.length()) {
            val obj = array.optJSONObject(i) ?: continue
            results.add(
                extractFromSportsEventJsonLd(
                    obj = obj,
                    platformId = platformId,
                    defaultCategoryId = defaultCategoryId,
                    observedAtMs = observedAtMs,
                    sourceReference = sourceReference
                )
            )
        }
        return results
    }

    fun identifyFromValidatedImportRows(
        platformId: String,
        rows: List<ValidatedImportRow>,
        format: String,
        sourceReference: String,
        defaultCategoryId: String?,
        observedAtMs: Long = System.currentTimeMillis()
    ): List<IdentifiedEvent> {
        val method = "${IntegrationMethod.MANUAL_IMPORT.id}_${format.uppercase()}"
        return rows.map { row ->
            val rawPayload = row.rawItemJson.ifBlank {
                JSONObject().apply {
                    put("row", row.rowNumber)
                    put("sourceEventId", row.sourceEventId)
                    put("categoryId", row.categoryId)
                    put("homeTeam", row.homeTeam)
                    put("awayTeam", row.awayTeam)
                    put("homeScore", row.homeScore)
                    put("awayScore", row.awayScore)
                    put("eventStatus", row.eventStatus)
                    put("observedAtRaw", row.observedAtRaw)
                    put("scheduledKickoffRaw", row.scheduledKickoffRaw)
                    put("competitionName", row.competitionName)
                }.toString()
            }
            val parsedObsTime = EventNormalizationEngine.parseTimestampMillis(row.observedAtRaw)
                ?: observedAtMs
            val scoreStr = if (row.homeScore != null && row.awayScore != null) {
                "${row.homeScore}-${row.awayScore}"
            } else {
                null
            }
            IdentifiedEvent(
                platformId = platformId,
                sourceEventId = row.sourceEventId?.takeIf { it.isNotBlank() },
                eventName = "${row.homeTeam} vs ${row.awayTeam}",
                homeTeamRaw = row.homeTeam,
                awayTeamRaw = row.awayTeam,
                scheduledKickoffRaw = row.scheduledKickoffRaw.ifBlank { null },
                observedAtMs = parsedObsTime,
                scoreRaw = scoreStr,
                homeScore = row.homeScore,
                awayScore = row.awayScore,
                eventStatusRaw = row.eventStatus.takeIf { it.isNotBlank() && !it.equals("UNKNOWN", true) },
                competitionRaw = row.competitionName?.takeIf { it.isNotBlank() },
                categoryId = row.categoryId.ifBlank { defaultCategoryId },
                rawPayload = rawPayload,
                acquisitionMethod = method,
                sourceReference = sourceReference
            )
        }
    }

    fun identifyFromManualContent(
        platformId: String,
        format: String,
        sourceLabel: String,
        rawContent: String,
        defaultCategoryId: String,
        observedAtMs: Long = System.currentTimeMillis()
    ): List<IdentifiedEvent> {
        val preview = ManualImportValidator.validateAndPreview(
            format = format,
            sourceLabel = sourceLabel,
            rawContent = rawContent,
            defaultCategoryId = defaultCategoryId,
            alreadyImportedSameHash = false
        )
        return identifyFromValidatedImportRows(
            platformId = platformId,
            rows = preview.validRows,
            format = format,
            sourceReference = sourceLabel,
            defaultCategoryId = defaultCategoryId,
            observedAtMs = observedAtMs
        )
    }

    private fun extractFromJsonObject(
        obj: JSONObject,
        platformId: String,
        defaultCategoryId: String?,
        observedAtMs: Long,
        acquisitionMethod: String,
        sourceReference: String
    ): IdentifiedEvent {
        val rawHome = firstNonBlankString(obj, "homeTeam", "home_team", "home")
            ?: extractNestedTeamName(obj.optJSONObject("homeTeam") ?: obj.optJSONObject("home"))
            ?: splitTeamsFromName(firstNonBlankString(obj, "name", "title", "eventName", "event_name"))?.first
            ?: ""
        val rawAway = firstNonBlankString(obj, "awayTeam", "away_team", "away")
            ?: extractNestedTeamName(obj.optJSONObject("awayTeam") ?: obj.optJSONObject("away"))
            ?: splitTeamsFromName(firstNonBlankString(obj, "name", "title", "eventName", "event_name"))?.second
            ?: ""

        val eventName = firstNonBlankString(obj, "eventName", "event_name", "name", "title")
            ?: if (rawHome.isNotBlank() && rawAway.isNotBlank()) "$rawHome vs $rawAway" else null

        val sourceEventId = firstNonBlankString(obj, "sourceEventId", "source_event_id", "eventId", "event_id", "matchId", "match_id", "fixtureId", "id")

        val categoryRaw = firstNonBlankString(obj, "categoryId", "category_id", "virtualCategory", "virtual_category", "category")
        val resolvedCategory = resolveCategoryStrict(categoryRaw, defaultCategoryId)

        val competitionRaw = firstNonBlankString(obj, "competition", "competitionName", "competition_name", "league", "tournament")
            ?: extractNestedTeamName(obj.optJSONObject("competition") ?: obj.optJSONObject("league"))

        val kickoffRaw = firstNonBlankString(
            obj,
            "scheduledKickoff", "scheduled_kickoff", "kickoffTime", "kickoff_time",
            "startTime", "start_time", "startDate", "commenceTime", "commence_time"
        )
        val observedRaw = firstNonBlankString(obj, "observedAt", "observed_at", "timestamp", "fetchedAt")
        val resolvedObservedAt = EventNormalizationEngine.parseTimestampMillis(observedRaw) ?: observedAtMs

        val (hs, aws, scoreStr) = extractScores(obj)
        val statusRaw = firstNonBlankString(obj, "eventStatus", "event_status", "status", "state")

        return IdentifiedEvent(
            platformId = platformId,
            sourceEventId = sourceEventId,
            eventName = eventName,
            homeTeamRaw = rawHome,
            awayTeamRaw = rawAway,
            scheduledKickoffRaw = kickoffRaw,
            observedAtMs = resolvedObservedAt,
            scoreRaw = scoreStr,
            homeScore = hs,
            awayScore = aws,
            eventStatusRaw = statusRaw,
            competitionRaw = competitionRaw,
            categoryId = resolvedCategory,
            rawPayload = obj.toString(),
            acquisitionMethod = acquisitionMethod,
            sourceReference = sourceReference
        )
    }

    private fun extractFromSportsEventJsonLd(
        obj: JSONObject,
        platformId: String,
        defaultCategoryId: String?,
        observedAtMs: Long,
        sourceReference: String
    ): IdentifiedEvent {
        val rawName = firstNonBlankString(obj, "name", "headline")
        val homeObj = obj.opt("homeTeam")
        val awayObj = obj.opt("awayTeam")
        val rawHome = when (homeObj) {
            is JSONObject -> homeObj.optString("name").trim()
            is String -> homeObj.trim()
            else -> splitTeamsFromName(rawName)?.first.orEmpty()
        }
        val rawAway = when (awayObj) {
            is JSONObject -> awayObj.optString("name").trim()
            is String -> awayObj.trim()
            else -> splitTeamsFromName(rawName)?.second.orEmpty()
        }

        val compObj = obj.opt("superEvent") ?: obj.opt("league") ?: obj.opt("competition")
        val competitionRaw = when (compObj) {
            is JSONObject -> compObj.optString("name").trim().takeIf { it.isNotBlank() }
            is String -> compObj.trim().takeIf { it.isNotBlank() }
            else -> null
        }

        val categoryRaw = firstNonBlankString(obj, "categoryId", "category", "additionalType")
        val resolvedCategory = resolveCategoryStrict(categoryRaw, defaultCategoryId)
        val (hs, aws, scoreStr) = extractScores(obj)
        val sourceId = firstNonBlankString(obj, "identifier", "@id", "eventId", "id")
        val kickoffRaw = firstNonBlankString(obj, "startDate", "scheduledKickoff", "kickoffTime")
        val statusRaw = firstNonBlankString(obj, "eventStatus", "status")
            ?.removePrefix("https://schema.org/")
            ?.removePrefix("http://schema.org/")

        return IdentifiedEvent(
            platformId = platformId,
            sourceEventId = sourceId,
            eventName = rawName ?: if (rawHome.isNotBlank() && rawAway.isNotBlank()) "$rawHome vs $rawAway" else null,
            homeTeamRaw = rawHome,
            awayTeamRaw = rawAway,
            scheduledKickoffRaw = kickoffRaw,
            observedAtMs = observedAtMs,
            scoreRaw = scoreStr,
            homeScore = hs,
            awayScore = aws,
            eventStatusRaw = statusRaw,
            competitionRaw = competitionRaw,
            categoryId = resolvedCategory,
            rawPayload = obj.toString(),
            acquisitionMethod = IntegrationMethod.PERMITTED_WEB_OBSERVATION.id,
            sourceReference = sourceReference
        )
    }

    private fun resolveCategoryStrict(rawCategory: String?, fallbackCategoryId: String?): String? {
        if (!rawCategory.isNullOrBlank()) {
            val cleaned = rawCategory.trim().lowercase().replace("-", "_").replace(" ", "_")
            return when (cleaned) {
                "scheduled", "scheduled_virtual", "scheduled_virtual_football" -> VirtualCategory.SCHEDULED_VIRTUAL.id
                "instant", "instant_virtual", "instant_virtual_football" -> VirtualCategory.INSTANT_VIRTUAL.id
                "efootball", "e_football", "electronic_football" -> VirtualCategory.E_FOOTBALL.id
                else -> VirtualCategory.fromId(rawCategory)?.id ?: rawCategory.trim()
            }
        }
        return fallbackCategoryId?.let { VirtualCategory.fromId(it)?.id ?: it }
    }

    private fun extractScores(obj: JSONObject): Triple<Int?, Int?, String?> {
        val hs = parseIntField(obj, "homeScore", "home_score")
        val aws = parseIntField(obj, "awayScore", "away_score")
        if (hs != null || aws != null) {
            val str = if (hs != null && aws != null) "$hs-$aws" else null
            return Triple(hs, aws, str)
        }
        val scoreObj = obj.optJSONObject("score")
        if (scoreObj != null) {
            val sh = parseIntField(scoreObj, "home", "homeScore")
            val sa = parseIntField(scoreObj, "away", "awayScore")
            if (sh != null || sa != null) {
                return Triple(sh, sa, if (sh != null && sa != null) "$sh-$sa" else null)
            }
        }
        val scoreStr = firstNonBlankString(obj, "score", "result", "currentScore")
        if (scoreStr != null) {
            val match = Regex("""^(\d{1,3})\s*[:\-]\s*(\d{1,3})$""").find(scoreStr.trim())
            if (match != null) {
                val h = match.groupValues[1].toIntOrNull()
                val a = match.groupValues[2].toIntOrNull()
                return Triple(h, a, scoreStr.trim())
            }
            return Triple(null, null, scoreStr.trim())
        }
        return Triple(null, null, null)
    }

    private fun parseIntField(obj: JSONObject, vararg keys: String): Int? {
        for (k in keys) {
            if (!obj.has(k) || obj.isNull(k)) continue
            val v = obj.opt(k)
            when (v) {
                is Number -> return v.toInt()
                is String -> v.trim().takeIf { it.isNotEmpty() }?.toIntOrNull()?.let { return it }
            }
        }
        return null
    }

    private fun extractNestedTeamName(obj: JSONObject?): String? {
        if (obj == null) return null
        return firstNonBlankString(obj, "name", "teamName", "shortName", "title")
    }

    private fun splitTeamsFromName(name: String?): Pair<String, String>? {
        if (name.isNullOrBlank()) return null
        val match = Regex("""(.+?)\s+(?:vs\.?|v\.?|-)\s+(.+)""", RegexOption.IGNORE_CASE).find(name.trim())
            ?: return null
        val home = match.groupValues[1].trim()
        val away = match.groupValues[2].trim()
        return if (home.isNotEmpty() && away.isNotEmpty()) home to away else null
    }

    private fun firstNonBlankString(obj: JSONObject, vararg keys: String): String? {
        for (k in keys) {
            if (!obj.has(k) || obj.isNull(k)) continue
            val raw = obj.opt(k)
            if (raw is JSONObject || raw is JSONArray) continue
            val s = raw?.toString()?.trim().orEmpty()
            if (s.isNotEmpty() && !s.equals("null", ignoreCase = true)) {
                return s
            }
        }
        return null
    }
}
