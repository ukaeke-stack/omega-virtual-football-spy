package com.example.data.remote

import com.example.data.model.ImportJobStatus
import com.example.data.model.VirtualCategory
import org.json.JSONArray
import org.json.JSONObject

data class ValidatedImportRow(
    val rowNumber: Int,
    val sourceEventId: String?,
    val categoryId: String,
    val homeTeam: String,
    val awayTeam: String,
    val homeScore: Int?,
    val awayScore: Int?,
    val eventStatus: String,
    val observedAtRaw: String,
    val competitionName: String? = null,
    val scheduledKickoffRaw: String = "",
    val rawItemJson: String = ""
) {
    fun compositeKey(): String =
        sourceEventId?.takeIf { it.isNotBlank() }
            ?: "${categoryId.lowercase()}|${homeTeam.lowercase()}|${awayTeam.lowercase()}|${observedAtRaw.lowercase()}"
}

data class ImportPreviewResult(
    val format: String,
    val sourceLabel: String,
    val status: ImportJobStatus,
    val totalRows: Int,
    val validRows: List<ValidatedImportRow>,
    val duplicateRowCount: Int,
    val duplicateFileMatched: Boolean,
    val errors: List<String>,
    val contentSha256: String,
    val previewJson: String
)

/**
 * Manual Data Import validation engine supporting CSV and JSON files/snippets.
 * Performs strict field validation, SHA-256 file duplicate checking, intra-file row duplicate detection,
 * preview generation, and detailed error reporting — without fabricating missing fields.
 */
object ManualImportValidator {

    private const val MAX_IMPORT_BYTES = 1_000_000

    fun validateAndPreview(
        format: String,
        sourceLabel: String,
        rawContent: String,
        defaultCategoryId: String,
        alreadyImportedSameHash: Boolean
    ): ImportPreviewResult {
        val cleanFormat = format.trim().uppercase()
        val cleanLabel = sourceLabel.trim().ifBlank { "manual_import.${cleanFormat.lowercase()}" }
        val trimmed = rawContent.trim()
        val contentHash = sha256Hex(trimmed)

        if (trimmed.isEmpty()) {
            return ImportPreviewResult(
                format = cleanFormat,
                sourceLabel = cleanLabel,
                status = ImportJobStatus.FAILED,
                totalRows = 0,
                validRows = emptyList(),
                duplicateRowCount = 0,
                duplicateFileMatched = alreadyImportedSameHash,
                errors = listOf("Import payload is empty."),
                contentSha256 = contentHash,
                previewJson = "[]"
            )
        }
        if (trimmed.toByteArray(Charsets.UTF_8).size > MAX_IMPORT_BYTES) {
            return ImportPreviewResult(
                format = cleanFormat,
                sourceLabel = cleanLabel,
                status = ImportJobStatus.FAILED,
                totalRows = 0,
                validRows = emptyList(),
                duplicateRowCount = 0,
                duplicateFileMatched = alreadyImportedSameHash,
                errors = listOf("Import exceeds 1 MB Phase 2 safety limit."),
                contentSha256 = contentHash,
                previewJson = "[]"
            )
        }

        val parsed = when (cleanFormat) {
            "CSV" -> parseCsv(trimmed, defaultCategoryId)
            "JSON" -> parseJson(trimmed, defaultCategoryId)
            else -> return ImportPreviewResult(
                format = cleanFormat,
                sourceLabel = cleanLabel,
                status = ImportJobStatus.FAILED,
                totalRows = 0,
                validRows = emptyList(),
                duplicateRowCount = 0,
                duplicateFileMatched = alreadyImportedSameHash,
                errors = listOf("Unsupported format '$format'. Use CSV or JSON."),
                contentSha256 = contentHash,
                previewJson = "[]"
            )
        }

        val errors = parsed.errors.toMutableList()
        if (alreadyImportedSameHash) {
            errors.add(0, "Duplicate file detected: identical SHA-256 ($contentHash) was already imported for this platform.")
        }

        val seenKeys = LinkedHashSet<String>()
        val uniqueValidRows = mutableListOf<ValidatedImportRow>()
        var dupCount = 0
        for (row in parsed.validRows) {
            val key = row.compositeKey()
            if (!seenKeys.add(key)) {
                dupCount++
                errors.add("Row ${row.rowNumber}: duplicate event key '$key' skipped.")
            } else {
                uniqueValidRows.add(row)
            }
        }

        val status = when {
            alreadyImportedSameHash || uniqueValidRows.isEmpty() -> ImportJobStatus.FAILED
            errors.isNotEmpty() -> ImportJobStatus.PARTIAL
            else -> ImportJobStatus.VALIDATED_PREVIEW
        }

        val previewArray = JSONArray()
        uniqueValidRows.take(5).forEach { r ->
            previewArray.put(
                JSONObject().apply {
                    put("row", r.rowNumber)
                    put("category", r.categoryId)
                    put("homeTeam", r.homeTeam)
                    put("awayTeam", r.awayTeam)
                    put("score", "${r.homeScore ?: "-"}-${r.awayScore ?: "-"}")
                    put("status", r.eventStatus)
                }
            )
        }

        return ImportPreviewResult(
            format = cleanFormat,
            sourceLabel = cleanLabel,
            status = status,
            totalRows = parsed.totalRows,
            validRows = uniqueValidRows,
            duplicateRowCount = dupCount,
            duplicateFileMatched = alreadyImportedSameHash,
            errors = errors,
            contentSha256 = contentHash,
            previewJson = previewArray.toString()
        )
    }

    private data class RawParseOutcome(
        val totalRows: Int,
        val validRows: List<ValidatedImportRow>,
        val errors: List<String>
    )

    private fun parseCsv(raw: String, defaultCategoryId: String): RawParseOutcome {
        val lines = raw.lineSequence().map { it.trim() }.filter { it.isNotEmpty() }.toList()
        if (lines.size < 2) {
            return RawParseOutcome(0, emptyList(), listOf("CSV requires a header row and at least 1 data row."))
        }
        val headers = splitCsvLine(lines.first()).map { it.trim().lowercase() }
        val homeIdx = headers.indexOfFirst { it in listOf("home_team", "hometeam", "home") }
        val awayIdx = headers.indexOfFirst { it in listOf("away_team", "awayteam", "away") }
        if (homeIdx < 0 || awayIdx < 0) {
            return RawParseOutcome(
                lines.size - 1,
                emptyList(),
                listOf("CSV header missing required 'home_team' and 'away_team' columns.")
            )
        }

        val catIdx = headers.indexOfFirst { it in listOf("category", "category_id") }
        val idIdx = headers.indexOfFirst { it in listOf("source_event_id", "event_id", "id") }
        val compIdx = headers.indexOfFirst { it in listOf("competition", "competition_name", "league", "tournament") }
        val homeScoreIdx = headers.indexOfFirst { it in listOf("home_score", "homescore") }
        val awayScoreIdx = headers.indexOfFirst { it in listOf("away_score", "awayscore") }
        val statusIdx = headers.indexOfFirst { it in listOf("event_status", "status") }
        val timeIdx = headers.indexOfFirst { it in listOf("observed_at", "timestamp") }
        val kickoffIdx = headers.indexOfFirst { it in listOf("scheduled_kickoff", "kickoff_time", "start_time", "commence_time") }

        val valid = mutableListOf<ValidatedImportRow>()
        val errors = mutableListOf<String>()

        for (lineIndex in 1 until lines.size) {
            val rowNum = lineIndex + 1
            val cols = splitCsvLine(lines[lineIndex])
            val home = cols.getOrNull(homeIdx)?.trim().orEmpty()
            val away = cols.getOrNull(awayIdx)?.trim().orEmpty()
            if (home.isEmpty() || away.isEmpty()) {
                errors.add("Row $rowNum: missing home_team or away_team.")
                continue
            }
            if (home.equals(away, ignoreCase = true)) {
                errors.add("Row $rowNum: home_team and away_team cannot be identical ('$home').")
                continue
            }

            val rawCategory = if (catIdx >= 0) cols.getOrNull(catIdx)?.trim().orEmpty() else defaultCategoryId
            val resolvedCat = VirtualCategory.fromId(rawCategory.ifBlank { defaultCategoryId })?.id
            if (resolvedCat == null) {
                errors.add("Row $rowNum: invalid virtual football category '$rawCategory'.")
                continue
            }

            val hsRaw = if (homeScoreIdx >= 0) cols.getOrNull(homeScoreIdx)?.trim().orEmpty() else ""
            val asRaw = if (awayScoreIdx >= 0) cols.getOrNull(awayScoreIdx)?.trim().orEmpty() else ""
            val hs = if (hsRaw.isEmpty()) null else hsRaw.toIntOrNull()?.takeIf { it >= 0 }
            val aws = if (asRaw.isEmpty()) null else asRaw.toIntOrNull()?.takeIf { it >= 0 }
            if ((hsRaw.isNotEmpty() && hs == null) || (asRaw.isNotEmpty() && aws == null)) {
                errors.add("Row $rowNum: invalid non-negative integer score ('$hsRaw' - '$asRaw').")
                continue
            }

            val obsRaw = if (timeIdx >= 0) cols.getOrNull(timeIdx)?.trim().orEmpty()
            else if (kickoffIdx >= 0) cols.getOrNull(kickoffIdx)?.trim().orEmpty()
            else ""
            val kickoffRaw = if (kickoffIdx >= 0) cols.getOrNull(kickoffIdx)?.trim().orEmpty() else ""
            val compRaw = if (compIdx >= 0) cols.getOrNull(compIdx)?.trim()?.takeIf { it.isNotBlank() } else null

            valid.add(
                ValidatedImportRow(
                    rowNumber = rowNum,
                    sourceEventId = if (idIdx >= 0) cols.getOrNull(idIdx)?.trim()?.takeIf { it.isNotBlank() } else null,
                    categoryId = resolvedCat,
                    homeTeam = home,
                    awayTeam = away,
                    homeScore = hs,
                    awayScore = aws,
                    eventStatus = if (statusIdx >= 0) cols.getOrNull(statusIdx)?.trim()?.ifBlank { "UNKNOWN" } ?: "UNKNOWN" else "UNKNOWN",
                    observedAtRaw = obsRaw,
                    competitionName = compRaw,
                    scheduledKickoffRaw = kickoffRaw,
                    rawItemJson = JSONObject().apply {
                        headers.forEachIndexed { idx, h ->
                            put(h, cols.getOrNull(idx)?.trim().orEmpty())
                        }
                    }.toString()
                )
            )
        }

        return RawParseOutcome(lines.size - 1, valid, errors)
    }

    private fun parseJson(raw: String, defaultCategoryId: String): RawParseOutcome {
        val array: JSONArray = try {
            when {
                raw.startsWith("[") -> JSONArray(raw)
                raw.startsWith("{") -> {
                    val obj = JSONObject(raw)
                    obj.optJSONArray("events")
                        ?: obj.optJSONArray("matches")
                        ?: obj.optJSONArray("fixtures")
                        ?: obj.optJSONArray("records")
                        ?: return RawParseOutcome(0, emptyList(), listOf("JSON object must contain 'events', 'matches', 'fixtures', or 'records' array."))
                }
                else -> return RawParseOutcome(0, emptyList(), listOf("JSON must start with '[' or '{'."))
            }
        } catch (e: Exception) {
            return RawParseOutcome(0, emptyList(), listOf("Invalid JSON syntax: ${e.localizedMessage}"))
        }

        if (array.length() == 0) {
            return RawParseOutcome(0, emptyList(), listOf("JSON array contains 0 event objects."))
        }

        val valid = mutableListOf<ValidatedImportRow>()
        val errors = mutableListOf<String>()

        for (i in 0 until array.length()) {
            val rowNum = i + 1
            val obj = array.optJSONObject(i)
            if (obj == null) {
                errors.add("Item $rowNum: expected JSON object.")
                continue
            }
            val home = obj.optString("homeTeam").ifBlank { obj.optString("home_team") }.ifBlank { obj.optString("home") }.trim()
            val away = obj.optString("awayTeam").ifBlank { obj.optString("away_team") }.ifBlank { obj.optString("away") }.trim()
            if (home.isEmpty() || away.isEmpty()) {
                errors.add("Item $rowNum: missing homeTeam or awayTeam.")
                continue
            }
            if (home.equals(away, ignoreCase = true)) {
                errors.add("Item $rowNum: homeTeam and awayTeam cannot be identical.")
                continue
            }

            val rawCategory = obj.optString("categoryId").ifBlank { obj.optString("category") }.ifBlank { defaultCategoryId }
            val resolvedCat = VirtualCategory.fromId(rawCategory)?.id
            if (resolvedCat == null) {
                errors.add("Item $rowNum: unrecognized virtual category '$rawCategory'.")
                continue
            }

            val hs = extractNullableNonNegInt(obj, "homeScore", "home_score")
            val aws = extractNullableNonNegInt(obj, "awayScore", "away_score")
            if (hs.second || aws.second) {
                errors.add("Item $rowNum: score must be a non-negative integer when provided.")
                continue
            }

            val comp = obj.optString("competition").ifBlank {
                obj.optString("competitionName").ifBlank {
                    obj.optString("league").ifBlank { obj.optString("tournament") }
                }
            }.trim().takeIf { it.isNotBlank() }
            val kickoffRaw = obj.optString("scheduledKickoff")
                .ifBlank { obj.optString("scheduled_kickoff") }
                .ifBlank { obj.optString("kickoffTime") }
                .ifBlank { obj.optString("startDate") }
                .ifBlank { obj.optString("commenceTime") }
                .trim()
            val obsRaw = obj.optString("observedAt")
                .ifBlank { obj.optString("observed_at") }
                .ifBlank { kickoffRaw }
                .trim()

            valid.add(
                ValidatedImportRow(
                    rowNumber = rowNum,
                    sourceEventId = obj.optString("sourceEventId").ifBlank { obj.optString("eventId") }.ifBlank { obj.optString("id") }.takeIf { it.isNotBlank() },
                    categoryId = resolvedCat,
                    homeTeam = home,
                    awayTeam = away,
                    homeScore = hs.first,
                    awayScore = aws.first,
                    eventStatus = obj.optString("eventStatus").ifBlank { obj.optString("status") }.ifBlank { "UNKNOWN" },
                    observedAtRaw = obsRaw,
                    competitionName = comp,
                    scheduledKickoffRaw = kickoffRaw,
                    rawItemJson = obj.toString()
                )
            )
        }

        return RawParseOutcome(array.length(), valid, errors)
    }

    private fun extractNullableNonNegInt(obj: JSONObject, vararg keys: String): Pair<Int?, Boolean> {
        for (k in keys) {
            if (!obj.has(k) || obj.isNull(k)) continue
            val raw = obj.opt(k)
            return when (raw) {
                is Number -> {
                    val v = raw.toInt()
                    if (v >= 0) v to false else null to true
                }
                is String -> {
                    val s = raw.trim()
                    if (s.isEmpty()) null to false
                    else {
                        val v = s.toIntOrNull()
                        if (v != null && v >= 0) v to false else null to true
                    }
                }
                else -> null to true
            }
        }
        return null to false
    }

    private fun splitCsvLine(line: String): List<String> {
        val result = mutableListOf<String>()
        val sb = StringBuilder()
        var inQuotes = false
        for (ch in line) {
            when {
                ch == '"' -> inQuotes = !inQuotes
                ch == ',' && !inQuotes -> {
                    result.add(sb.toString())
                    sb.clear()
                }
                else -> sb.append(ch)
            }
        }
        result.add(sb.toString())
        return result
    }
}
