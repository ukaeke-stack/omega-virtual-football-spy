package com.example.data.remote

import com.example.data.local.PlatformEntity
import com.example.data.local.SourceConfigEntity
import com.example.data.model.IntegrationMethod
import com.example.data.model.PlatformConnectionStatus
import com.example.data.security.OmegaCredentialVault
import com.example.data.security.SourceUrlValidator
import java.io.IOException
import java.net.Proxy
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.util.concurrent.TimeUnit
import javax.net.ssl.SSLException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject

/**
 * Permitted website observer for publicly accessible pages.
 * Strictly respects HTTP 401/403 access controls and anti-bot protections without bypassing them.
 * Distinguishes ordinary HTML page reachability (HTTP_REACHABLE) from structured SportsEvent / match extraction (DATA_VERIFIED).
 */
class PermittedWebObservationConnector(
    private val baseClient: OkHttpClient = OkHttpClient.Builder()
        .followRedirects(false)
        .build(),
    private val urlValidator: SourceUrlValidator = SourceUrlValidator()
) : PlatformConnector {

    private val safeBaseClient = baseClient.newBuilder()
        .proxy(Proxy.NO_PROXY)
        .dns(urlValidator.safeDns(baseClient.dns))
        .build()

    private val requestWindow = java.util.concurrent.ConcurrentHashMap<String, MutableList<Long>>()

    override val supportedMethods: List<IntegrationMethod> = listOf(
        IntegrationMethod.PERMITTED_WEB_OBSERVATION
    )

    override suspend fun executeCheck(
        platform: PlatformEntity,
        config: SourceConfigEntity,
        verifyData: Boolean,
        authHeader: Pair<String, String>?,
        previousContentHash: String?
    ): AcquisitionCheckResult = withContext(Dispatchers.IO) {
        val targetUrl = config.websiteUrl.trim().ifBlank { platform.endpointUrl.trim() }
        val validation = urlValidator.validateOptional(targetUrl)
        if (!validation.isValid) {
            return@withContext AcquisitionCheckResult(
                resultingStatus = PlatformConnectionStatus.ERROR,
                websiteReachable = false,
                endpointReachable = false,
                authSucceeded = false,
                relevantDataRetrieved = false,
                validationPassed = false,
                message = validation.errorReason ?: "Invalid website URL.",
                failureReason = validation.errorReason
            )
        }
        if (validation.normalizedUrl.isEmpty()) {
            return@withContext AcquisitionCheckResult(
                resultingStatus = PlatformConnectionStatus.NOT_CONFIGURED,
                websiteReachable = false,
                endpointReachable = false,
                authSucceeded = false,
                relevantDataRetrieved = false,
                validationPassed = false,
                message = "${platform.name} has no public website URL configured for observation.",
                failureReason = "Website URL not configured"
            )
        }

        if (verifyData && !config.allowWebObservation) {
            return@withContext AcquisitionCheckResult(
                resultingStatus = PlatformConnectionStatus.HTTP_REACHABLE,
                websiteReachable = false,
                endpointReachable = false,
                authSucceeded = false,
                relevantDataRetrieved = false,
                validationPassed = false,
                message = "Permitted website extraction is disabled in source configuration for ${platform.name}.",
                failureReason = "allowWebObservation=false"
            )
        }

        if (!checkAndRecordRateLimit(platform.platformId, config.rateLimitRpm.coerceIn(1, 60))) {
            return@withContext AcquisitionCheckResult(
                resultingStatus = PlatformConnectionStatus.TEMPORARILY_UNAVAILABLE,
                websiteReachable = false,
                endpointReachable = false,
                authSucceeded = false,
                relevantDataRetrieved = false,
                validationPassed = false,
                message = "${platform.name} web observation rate limit (${config.rateLimitRpm} req/min) reached; backoff active.",
                failureReason = "Client-side rate limit guard triggered"
            )
        }

        val timeoutSec = config.connectTimeoutSec.coerceIn(3, 30).toLong()
        val client = safeBaseClient.newBuilder()
            .connectTimeout(timeoutSec, TimeUnit.SECONDS)
            .readTimeout(timeoutSec, TimeUnit.SECONDS)
            .build()

        val startNs = System.nanoTime()
        try {
            val request = Request.Builder()
                .url(validation.normalizedUrl)
                .apply { if (verifyData) get() else head() }
                .header("User-Agent", "OmegaVFS-PermittedObserver/2.0")
                .build()

            client.newCall(request).execute().use { response ->
                val latency = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - startNs)
                val code = response.code
                when (code) {
                    401 -> AcquisitionCheckResult(
                        resultingStatus = PlatformConnectionStatus.AUTHENTICATION_REQUIRED,
                        websiteReachable = true,
                        endpointReachable = true,
                        authSucceeded = false,
                        relevantDataRetrieved = false,
                        validationPassed = false,
                        httpCode = code,
                        latencyMs = latency,
                        message = "${platform.name} public page requires login (HTTP 401); OMEGA never bypasses authentication.",
                        failureReason = "HTTP 401 Unauthorized"
                    )
                    403 -> AcquisitionCheckResult(
                        resultingStatus = PlatformConnectionStatus.ACCESS_RESTRICTED,
                        websiteReachable = true,
                        endpointReachable = true,
                        authSucceeded = false,
                        relevantDataRetrieved = false,
                        validationPassed = false,
                        httpCode = code,
                        latencyMs = latency,
                        message = "${platform.name} returned HTTP 403 (access/anti-bot control respected and never bypassed).",
                        failureReason = "HTTP 403 Access Restricted"
                    )
                    429, in 500..599 -> AcquisitionCheckResult(
                        resultingStatus = PlatformConnectionStatus.TEMPORARILY_UNAVAILABLE,
                        websiteReachable = true,
                        endpointReachable = true,
                        authSucceeded = false,
                        relevantDataRetrieved = false,
                        validationPassed = false,
                        httpCode = code,
                        latencyMs = latency,
                        message = "${platform.name} website temporarily unavailable (HTTP $code).",
                        failureReason = "HTTP $code"
                    )
                    405 -> {
                        // Retry with GET strictly for reachability/extraction check
                        executeGetObservation(client, validation.normalizedUrl, platform.name, verifyData, previousContentHash)
                    }
                    in 200..299 -> {
                        if (!verifyData) {
                            AcquisitionCheckResult(
                                resultingStatus = PlatformConnectionStatus.HTTP_REACHABLE,
                                websiteReachable = true,
                                endpointReachable = false,
                                authSucceeded = false,
                                relevantDataRetrieved = false,
                                validationPassed = false,
                                httpCode = code,
                                latencyMs = latency,
                                message = "${platform.name} website HTTP $code reachable (${latency}ms). Structured virtual football data not extracted."
                            )
                        } else {
                            val html = readBoundedBodyString(response.body)
                            evaluatePermittedHtml(platform.name, code, latency, html, previousContentHash, validation.normalizedUrl)
                        }
                    }
                    else -> AcquisitionCheckResult(
                        resultingStatus = PlatformConnectionStatus.ERROR,
                        websiteReachable = false,
                        endpointReachable = false,
                        authSucceeded = false,
                        relevantDataRetrieved = false,
                        validationPassed = false,
                        httpCode = code,
                        latencyMs = latency,
                        message = "${platform.name} website probe returned HTTP $code.",
                        failureReason = "HTTP $code"
                    )
                }
            }
        } catch (_: UnknownHostException) {
            AcquisitionCheckResult(
                resultingStatus = PlatformConnectionStatus.DISCONNECTED,
                websiteReachable = false,
                endpointReachable = false,
                authSucceeded = false,
                relevantDataRetrieved = false,
                validationPassed = false,
                message = "DNS resolution failed for ${platform.name} website.",
                failureReason = "UnknownHostException"
            )
        } catch (_: SocketTimeoutException) {
            AcquisitionCheckResult(
                resultingStatus = PlatformConnectionStatus.TEMPORARILY_UNAVAILABLE,
                websiteReachable = false,
                endpointReachable = false,
                authSucceeded = false,
                relevantDataRetrieved = false,
                validationPassed = false,
                message = "Website request timed out (${timeoutSec}s) for ${platform.name}.",
                failureReason = "SocketTimeoutException"
            )
        } catch (e: SSLException) {
            AcquisitionCheckResult(
                resultingStatus = PlatformConnectionStatus.ERROR,
                websiteReachable = false,
                endpointReachable = false,
                authSucceeded = false,
                relevantDataRetrieved = false,
                validationPassed = false,
                message = "TLS/SSL failure probing ${platform.name}: ${OmegaCredentialVault.redactForLogs(e.localizedMessage)}",
                failureReason = "SSLException"
            )
        } catch (e: IOException) {
            AcquisitionCheckResult(
                resultingStatus = PlatformConnectionStatus.ERROR,
                websiteReachable = false,
                endpointReachable = false,
                authSucceeded = false,
                relevantDataRetrieved = false,
                validationPassed = false,
                message = "Network error probing ${platform.name}: ${OmegaCredentialVault.redactForLogs(e.localizedMessage)}",
                failureReason = "IOException"
            )
        }
    }

    private fun executeGetObservation(
        client: OkHttpClient,
        url: String,
        platformName: String,
        verifyData: Boolean,
        previousContentHash: String?
    ): AcquisitionCheckResult {
        val startNs = System.nanoTime()
        val req = Request.Builder()
            .url(url)
            .get()
            .header("User-Agent", "OmegaVFS-PermittedObserver/2.0")
            .build()
        client.newCall(req).execute().use { resp ->
            val latency = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - startNs)
            val code = resp.code
            if (code !in 200..299) {
                val status = when {
                    code == 401 -> PlatformConnectionStatus.AUTHENTICATION_REQUIRED
                    code == 403 -> PlatformConnectionStatus.ACCESS_RESTRICTED
                    code == 429 || code in 500..599 -> PlatformConnectionStatus.TEMPORARILY_UNAVAILABLE
                    else -> PlatformConnectionStatus.ERROR
                }
                return AcquisitionCheckResult(
                    resultingStatus = status,
                    websiteReachable = code in 200..599,
                    endpointReachable = false,
                    authSucceeded = false,
                    relevantDataRetrieved = false,
                    validationPassed = false,
                    httpCode = code,
                    latencyMs = latency,
                    message = when (status) {
                        PlatformConnectionStatus.AUTHENTICATION_REQUIRED ->
                            "$platformName GET observation requires authentication (HTTP 401); no login bypass was attempted."
                        PlatformConnectionStatus.ACCESS_RESTRICTED ->
                            "$platformName GET observation was access-restricted (HTTP 403); restriction respected."
                        PlatformConnectionStatus.TEMPORARILY_UNAVAILABLE ->
                            "$platformName GET observation is temporarily unavailable (HTTP $code)."
                        else -> "$platformName GET observation returned HTTP $code."
                    },
                    failureReason = "HTTP $code"
                )
            }
            if (!verifyData) {
                return AcquisitionCheckResult(
                    resultingStatus = PlatformConnectionStatus.HTTP_REACHABLE,
                    websiteReachable = true,
                    endpointReachable = false,
                    authSucceeded = false,
                    relevantDataRetrieved = false,
                    validationPassed = false,
                    httpCode = code,
                    latencyMs = latency,
                    message = "$platformName website HTTP $code reachable (${latency}ms)."
                )
            }
            val html = readBoundedBodyString(resp.body)
            return evaluatePermittedHtml(platformName, code, latency, html, previousContentHash, url)
        }
    }

    private fun checkAndRecordRateLimit(platformId: String, maxRpm: Int): Boolean {
        val now = System.currentTimeMillis()
        val list = requestWindow.getOrPut(platformId) { mutableListOf() }
        synchronized(list) {
            list.removeAll { now - it > 60_000L }
            if (list.size >= maxRpm) return false
            list.add(now)
            return true
        }
    }

    internal fun evaluatePermittedHtml(
        platformName: String,
        httpCode: Int,
        latencyMs: Long,
        html: String,
        previousContentHash: String?,
        sourceUrl: String? = null
    ): AcquisitionCheckResult {
        if (html.isBlank()) {
            return AcquisitionCheckResult(
                resultingStatus = PlatformConnectionStatus.HTTP_REACHABLE,
                websiteReachable = true,
                endpointReachable = false,
                authSucceeded = false,
                relevantDataRetrieved = false,
                validationPassed = false,
                httpCode = httpCode,
                latencyMs = latencyMs,
                message = "$platformName returned HTTP $httpCode with empty body (no structured match data)."
            )
        }

        // Detect CAPTCHA / JS challenge pages explicitly and report honestly
        val lower = html.lowercase()
        if (lower.contains("cf-chl") || lower.contains("captcha") || lower.contains("challenge-platform")) {
            return AcquisitionCheckResult(
                resultingStatus = PlatformConnectionStatus.ACCESS_RESTRICTED,
                websiteReachable = true,
                endpointReachable = false,
                authSucceeded = false,
                relevantDataRetrieved = false,
                validationPassed = false,
                httpCode = httpCode,
                latencyMs = latencyMs,
                message = "$platformName presents an interactive CAPTCHA/anti-bot gate; OMEGA strictly never bypasses security controls.",
                failureReason = "CAPTCHA/Anti-bot challenge detected"
            )
        }

        // Normalized structural fingerprint for source-change detection
        val normalizedStructure = html.replace(Regex("""\s+"""), " ")
        val hash = sha256Hex(normalizedStructure)
        val changed = previousContentHash != null && previousContentHash != hash

        // Check permitted JSON-LD <script type="application/ld+json"> SportsEvent blocks or explicit data-omega-virtual blocks
        val jsonLdRegex = Regex("""<script[^>]*type=["']application/ld\+json["'][^>]*>(.*?)</script>""", setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE))
        val extractedObjects = JSONArray()
        jsonLdRegex.findAll(html).forEach { match ->
            val block = match.groupValues.getOrNull(1)?.trim().orEmpty()
            collectSportsEventsFromJsonLd(block, extractedObjects)
        }

        // Explicitly marked public-page event cards are a second supported format.
        // We do not infer virtual events from arbitrary team names or page text.
        collectExplicitlyMarkedVirtualCards(html, extractedObjects)
        val deduplicatedObjects = deduplicateEvents(extractedObjects)

        val extractedMatches = deduplicatedObjects.length()

        return if (extractedMatches > 0) {
            AcquisitionCheckResult(
                resultingStatus = PlatformConnectionStatus.DATA_VERIFIED,
                websiteReachable = true,
                endpointReachable = false,
                authSucceeded = false,
                relevantDataRetrieved = true,
                validationPassed = true,
                httpCode = httpCode,
                latencyMs = latencyMs,
                contentHash = hash,
                sourceChanged = changed,
                extractedItemCount = extractedMatches,
                message = "$platformName DATA VERIFIED: extracted $extractedMatches permitted structured SportsEvent record(s)${if (changed) " [Source changed]" else ""}.",
                rawPayload = JSONObject().put("sportsEvents", deduplicatedObjects).toString(),
                sourceReference = sourceUrl
            )
        } else {
            AcquisitionCheckResult(
                resultingStatus = PlatformConnectionStatus.HTTP_REACHABLE,
                websiteReachable = true,
                endpointReachable = false,
                authSucceeded = false,
                relevantDataRetrieved = false,
                validationPassed = false,
                httpCode = httpCode,
                latencyMs = latencyMs,
                contentHash = hash,
                sourceChanged = changed,
                extractedItemCount = 0,
                message = "$platformName page is HTTP_REACHABLE (HTTP $httpCode, ${latencyMs}ms${if (changed) ", content hash changed" else ""}), but contains no permitted structured virtual football feed (client-rendered SPA or unsupported markup).",
                failureReason = "No structured SportsEvent payload exposed in public HTML",
                sourceReference = sourceUrl
            )
        }
    }

    private fun deduplicateEvents(input: JSONArray): JSONArray {
        val output = JSONArray()
        val seen = HashSet<String>()
        for (i in 0 until input.length()) {
            val event = input.optJSONObject(i) ?: continue
            val sourceId = listOf("identifier", "@id", "eventId", "id")
                .firstNotNullOfOrNull { key ->
                    event.optString(key).trim().takeIf { it.isNotBlank() && it != "null" }
                }
            val home = extractTeamName(event.opt("homeTeam"))
            val away = extractTeamName(event.opt("awayTeam"))
            val kickoff = event.optString("startDate").trim()
            val competition = event.optString("superEvent").trim()
            // Without a source ID, only deduplicate when a kickoff is present.
            // Same teams can play repeatedly in virtual formats; team names alone
            // are not a safe event identity.
            val identity = sourceId ?: if (home.isNotBlank() && away.isNotBlank() && kickoff.isNotBlank()) {
                listOf(home, away, kickoff, competition).joinToString("|").lowercase()
            } else {
                null
            }
            if (identity == null || seen.add(identity)) output.put(event)
        }
        return output
    }

    private fun extractTeamName(value: Any?): String = when (value) {
        is JSONObject -> value.optString("name").trim()
        is String -> value.trim()
        else -> ""
    }

    private fun collectSportsEventsFromJsonLd(rawJson: String, target: JSONArray) {
        if (rawJson.isBlank()) return
        try {
            when {
                rawJson.startsWith("[") -> collectEventsInArray(JSONArray(rawJson), target)
                rawJson.startsWith("{") -> collectSportsEventObject(JSONObject(rawJson), target)
            }
        } catch (_: Exception) {
            // Ignore malformed JSON-LD block; never promote malformed content to verified data.
        }
    }

    private fun collectSportsEventObject(obj: JSONObject, target: JSONArray) {
        val graph = obj.optJSONArray("@graph")
        if (graph != null) {
            collectEventsInArray(graph, target)
        } else if (isValidSportsEvent(obj)) {
            target.put(obj)
        }
    }

    private fun collectEventsInArray(array: JSONArray, target: JSONArray) {
        for (i in 0 until array.length()) {
            when (val item = array.opt(i)) {
                is JSONObject -> collectSportsEventObject(item, target)
                is JSONArray -> collectEventsInArray(item, target)
            }
        }
    }

    private fun collectExplicitlyMarkedVirtualCards(html: String, target: JSONArray) {
        val openingTag = Regex("""<([a-z][a-z0-9:-]*)\b[^>]*data-omega-virtual-event\s*=\s*["'](?:true|1)["'][^>]*>""", RegexOption.IGNORE_CASE)
        val attribute = Regex("""([a-zA-Z_:][a-zA-Z0-9:._-]*)\s*=\s*["']([^"']*)["']""")
        openingTag.findAll(html).forEach { match ->
            val attrs = attribute.findAll(match.value).associate {
                it.groupValues[1].lowercase() to decodeHtmlAttribute(it.groupValues[2])
            }
            val home = attrs["data-home-team"]?.trim().orEmpty()
            val away = attrs["data-away-team"]?.trim().orEmpty()
            if (home.isBlank() || away.isBlank()) return@forEach
            val event = JSONObject()
                .put("@type", "SportsEvent")
                .put("eventType", "virtual football")
                .put("name", "Virtual Football: $home vs $away")
                .put("homeTeam", home)
                .put("awayTeam", away)
            attrs["data-event-id"]?.takeIf { it.isNotBlank() }?.let { event.put("identifier", it) }
            attrs["data-start-time"]?.takeIf { it.isNotBlank() }?.let { event.put("startDate", it) }
            attrs["data-home-score"]?.toIntOrNull()?.let { event.put("homeScore", it) }
            attrs["data-away-score"]?.toIntOrNull()?.let { event.put("awayScore", it) }
            target.put(event)
        }
    }

    private fun decodeHtmlAttribute(value: String): String = value
        .replace("&amp;", "&", ignoreCase = true)
        .replace("&quot;", "\"")
        .replace("&#39;", "'")
        .replace("&lt;", "<")
        .replace("&gt;", ">")

    private fun isValidSportsEvent(obj: JSONObject): Boolean {
        val typeValue = obj.opt("@type")
        val typeMatches = when (typeValue) {
            is JSONArray -> (0 until typeValue.length()).any { typeValue.optString(it).equals("SportsEvent", true) }
            else -> typeValue?.toString()?.equals("SportsEvent", true) == true
        }
        if (!typeMatches) return false

        // Generic SportsEvent JSON-LD also describes ordinary real-world fixtures.
        // Only accept explicit virtual/eFootball evidence; otherwise report HTTP_REACHABLE.
        val virtualEvidence = listOf(
            "name", "description", "sport", "category", "eventType",
            "keywords", "additionalType"
        ).joinToString(" ") { obj.optString(it) }.lowercase()
        val isExplicitlyVirtual = Regex(
            """\bvirtual\s+(football|soccer)\b|\be-?football\b|\bsimulated\s+(football|soccer)\b"""
        ).containsMatchIn(virtualEvidence)
        if (!isExplicitlyVirtual) return false

        val homeFromObject = extractTeamName(obj.opt("homeTeam"))
        val awayFromObject = extractTeamName(obj.opt("awayTeam"))
        val nameWithoutVirtualPrefix = obj.optString("name").replace(
            Regex("""^\s*(?:virtual\s+(?:football|soccer)|e-?football|simulated\s+(?:football|soccer))\s*[:\-–]\s*""", RegexOption.IGNORE_CASE),
            ""
        )
        val nameMatch = Regex("""^\s*(.+?)\s+(?:vs?\.?|v)\s+(.+?)\s*$""", RegexOption.IGNORE_CASE)
            .find(nameWithoutVirtualPrefix)
        val home = homeFromObject.ifBlank { nameMatch?.groupValues?.getOrNull(1).orEmpty().trim() }
        val away = awayFromObject.ifBlank { nameMatch?.groupValues?.getOrNull(2).orEmpty().trim() }
        val normalizedHome = home.lowercase().replace(Regex("""[^a-z0-9]"""), "")
        val normalizedAway = away.lowercase().replace(Regex("""[^a-z0-9]"""), "")
        // Presence of empty JSON-LD properties is not proof of a real event.
        // Both distinct teams must be identifiable before the page is DATA_VERIFIED.
        if (home.isBlank() || away.isBlank() ||
            normalizedHome.isBlank() || normalizedAway.isBlank() ||
            normalizedHome == normalizedAway
        ) return false

        // Normalize the derived team names into explicit fields for Phase 3 extraction;
        // otherwise the "Virtual Football:" prefix could be mistaken for a team name.
        if (homeFromObject.isBlank()) obj.put("homeTeam", home)
        if (awayFromObject.isBlank()) obj.put("awayTeam", away)
        return true
    }
}
