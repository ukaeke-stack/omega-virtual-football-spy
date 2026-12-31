package com.example.data.remote

import com.example.data.local.PlatformEntity
import com.example.data.local.SourceConfigEntity
import com.example.data.model.AuthScheme
import com.example.data.model.IntegrationMethod
import com.example.data.model.PlatformConnectionStatus
import com.example.data.security.OmegaCredentialVault
import com.example.data.security.SourceUrlValidator
import java.io.IOException
import java.net.Proxy
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import javax.net.ssl.SSLException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject

class AuthorizedApiConnector(
    private val baseClient: OkHttpClient = OkHttpClient.Builder()
        .followRedirects(false)
        .build(),
    private val urlValidator: SourceUrlValidator = SourceUrlValidator()
) : PlatformConnector {

    private val safeBaseClient = baseClient.newBuilder()
        .proxy(Proxy.NO_PROXY)
        .dns(urlValidator.safeDns(baseClient.dns))
        .build()

    override val supportedMethods: List<IntegrationMethod> = listOf(
        IntegrationMethod.AUTHORIZED_API,
        IntegrationMethod.CUSTOM_PERMITTED_SOURCE
    )

    private val requestWindow = ConcurrentHashMap<String, MutableList<Long>>()
    private val inFlightPlatforms = ConcurrentHashMap.newKeySet<String>()

    override suspend fun executeCheck(
        platform: PlatformEntity,
        config: SourceConfigEntity,
        verifyData: Boolean,
        authHeader: Pair<String, String>?,
        previousContentHash: String?
    ): AcquisitionCheckResult = withContext(Dispatchers.IO) {
        val targetUrl = config.apiEndpointUrl.trim().ifBlank { platform.endpointUrl.trim() }
        val validation = urlValidator.validateOptional(targetUrl)
        if (!validation.isValid) {
            return@withContext AcquisitionCheckResult(
                resultingStatus = PlatformConnectionStatus.ERROR,
                websiteReachable = false,
                endpointReachable = false,
                authSucceeded = false,
                relevantDataRetrieved = false,
                validationPassed = false,
                message = validation.errorReason ?: "Invalid API endpoint URL.",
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
                message = "${platform.name} has no authorized API endpoint configured.",
                failureReason = "Endpoint URL not configured"
            )
        }

        val scheme = AuthScheme.fromRaw(config.authScheme)
        if (verifyData && scheme != AuthScheme.NONE && authHeader == null) {
            return@withContext AcquisitionCheckResult(
                resultingStatus = PlatformConnectionStatus.AUTHENTICATION_REQUIRED,
                websiteReachable = false,
                endpointReachable = false,
                authSucceeded = false,
                relevantDataRetrieved = false,
                validationPassed = false,
                message = "${platform.name} requires ${scheme.label} credentials in the Credential Vault before authorized API retrieval.",
                failureReason = "Missing credentials for ${scheme.id}"
            )
        }

        // Check client-side rate limit budget
        if (!checkAndRecordRateLimit(platform.platformId, config.rateLimitRpm.coerceIn(1, 120))) {
            return@withContext AcquisitionCheckResult(
                resultingStatus = PlatformConnectionStatus.TEMPORARILY_UNAVAILABLE,
                websiteReachable = false,
                endpointReachable = false,
                authSucceeded = false,
                relevantDataRetrieved = false,
                validationPassed = false,
                message = "${platform.name} rate limit budget (${config.rateLimitRpm} req/min) reached; backoff active.",
                failureReason = "Client-side rate limit guard triggered"
            )
        }

        val websiteReachable = if (config.websiteUrl.isNotBlank() && urlValidator.validateOptional(config.websiteUrl).isValid) {
            probeWebsiteHead(config.websiteUrl.trim(), config.connectTimeoutSec)
        } else {
            false
        }

        val timeoutSec = config.connectTimeoutSec.coerceIn(3, 30).toLong()
        val client = safeBaseClient.newBuilder()
            .connectTimeout(timeoutSec, TimeUnit.SECONDS)
            .readTimeout(timeoutSec, TimeUnit.SECONDS)
            .build()

        // Prevent duplicate concurrent requests to the same platform
        if (!inFlightPlatforms.add(platform.platformId)) {
            return@withContext AcquisitionCheckResult(
                resultingStatus = PlatformConnectionStatus.TEMPORARILY_UNAVAILABLE,
                websiteReachable = websiteReachable,
                endpointReachable = false,
                authSucceeded = false,
                relevantDataRetrieved = false,
                validationPassed = false,
                message = "${platform.name} already has an active request in flight; skipped duplicate call.",
                failureReason = "Duplicate concurrent request prevented"
            )
        }

        val expTag = if (config.experimentalEndpoint) "[Experimental/Unverified Endpoint] " else ""
        val startNs = System.nanoTime()

        try {
            val reqBuilder = Request.Builder()
                .url(validation.normalizedUrl)
                .header("User-Agent", "OmegaVFS-AuthorizedClient/2.0")
                .header("Accept", "application/json, text/plain;q=0.5")

            if (verifyData) {
                reqBuilder.get()
                if (authHeader != null) {
                    reqBuilder.header(authHeader.first, authHeader.second)
                }
            } else {
                reqBuilder.head()
            }

            client.newCall(reqBuilder.build()).execute().use { response ->
                val latency = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - startNs)
                val code = response.code
                val rateRemaining = response.header("X-RateLimit-Remaining")
                val retryAfter = response.header("Retry-After")?.toLongOrNull()

                if (!verifyData && code == 405) {
                    return@withContext fallbackReachabilityGet(
                        client = client,
                        url = validation.normalizedUrl,
                        platformName = platform.name,
                        websiteReachable = websiteReachable,
                        expTag = expTag
                    )
                }

                when (code) {
                    401 -> AcquisitionCheckResult(
                        resultingStatus = PlatformConnectionStatus.AUTHENTICATION_REQUIRED,
                        websiteReachable = websiteReachable,
                        endpointReachable = true,
                        authSucceeded = false,
                        relevantDataRetrieved = false,
                        validationPassed = false,
                        httpCode = code,
                        latencyMs = latency,
                        rateLimitRemaining = rateRemaining,
                        message = "$expTag${platform.name} endpoint HTTP 401: authentication required or token rejected.",
                        failureReason = "HTTP 401 Unauthorized"
                    )
                    403 -> AcquisitionCheckResult(
                        resultingStatus = PlatformConnectionStatus.ACCESS_RESTRICTED,
                        websiteReachable = websiteReachable,
                        endpointReachable = true,
                        authSucceeded = false,
                        relevantDataRetrieved = false,
                        validationPassed = false,
                        httpCode = code,
                        latencyMs = latency,
                        message = "$expTag${platform.name} endpoint HTTP 403: access restricted (anti-bot/ACL respected).",
                        failureReason = "HTTP 403 Forbidden"
                    )
                    429 -> AcquisitionCheckResult(
                        resultingStatus = PlatformConnectionStatus.TEMPORARILY_UNAVAILABLE,
                        websiteReachable = websiteReachable,
                        endpointReachable = true,
                        authSucceeded = true,
                        relevantDataRetrieved = false,
                        validationPassed = false,
                        httpCode = code,
                        latencyMs = latency,
                        rateLimitRemaining = rateRemaining,
                        retryAfterSeconds = retryAfter,
                        message = "$expTag${platform.name} rate limited (HTTP 429${retryAfter?.let { ", Retry-After ${it}s" } ?: ""}).",
                        failureReason = "HTTP 429 Rate Limited"
                    )
                    in 500..599 -> AcquisitionCheckResult(
                        resultingStatus = PlatformConnectionStatus.TEMPORARILY_UNAVAILABLE,
                        websiteReachable = websiteReachable,
                        endpointReachable = true,
                        authSucceeded = false,
                        relevantDataRetrieved = false,
                        validationPassed = false,
                        httpCode = code,
                        latencyMs = latency,
                        retryAfterSeconds = retryAfter,
                        message = "$expTag${platform.name} upstream service unavailable (HTTP $code).",
                        failureReason = "HTTP $code Server Error"
                    )
                    in 200..299 -> {
                        if (!verifyData) {
                            AcquisitionCheckResult(
                                resultingStatus = PlatformConnectionStatus.HTTP_REACHABLE,
                                websiteReachable = websiteReachable,
                                endpointReachable = true,
                                authSucceeded = false,
                                relevantDataRetrieved = false,
                                validationPassed = false,
                                httpCode = code,
                                latencyMs = latency,
                                rateLimitRemaining = rateRemaining,
                                message = "$expTag${platform.name} HTTP $code reachable (${latency}ms). Data retrieval not yet verified."
                            )
                        } else {
                            val body = readBoundedBodyString(response.body)
                            val contentType = response.header("Content-Type").orEmpty()
                            val eval = validateVirtualFootballJson(body, contentType)
                            val hash = if (body.isNotBlank()) sha256Hex(body) else null
                            val changed = hash != null && previousContentHash != null && hash != previousContentHash

                            if (eval.isValid) {
                                AcquisitionCheckResult(
                                    resultingStatus = PlatformConnectionStatus.DATA_VERIFIED,
                                    websiteReachable = websiteReachable,
                                    endpointReachable = true,
                                    authSucceeded = true,
                                    relevantDataRetrieved = true,
                                    validationPassed = true,
                                    httpCode = code,
                                    latencyMs = latency,
                                    contentHash = hash,
                                    sourceChanged = changed,
                                    extractedItemCount = eval.itemCount,
                                    rateLimitRemaining = rateRemaining,
                                    message = "$expTag${platform.name} DATA VERIFIED: retrieved & validated ${eval.itemCount} virtual football item(s) (${latency}ms).",
                                    rawPayload = body.take(250_000),
                                    sourceReference = validation.normalizedUrl
                                )
                            } else {
                                AcquisitionCheckResult(
                                    resultingStatus = PlatformConnectionStatus.HTTP_REACHABLE,
                                    websiteReachable = websiteReachable,
                                    endpointReachable = true,
                                    authSucceeded = true,
                                    relevantDataRetrieved = eval.hasRelevantKeys,
                                    validationPassed = false,
                                    httpCode = code,
                                    latencyMs = latency,
                                    contentHash = hash,
                                    sourceChanged = changed,
                                    extractedItemCount = 0,
                                    rateLimitRemaining = rateRemaining,
                                    message = "$expTag${platform.name} HTTP $code reachable, NOT DATA_VERIFIED: ${eval.reason}",
                                    failureReason = eval.reason
                                )
                            }
                        }
                    }
                    else -> AcquisitionCheckResult(
                        resultingStatus = PlatformConnectionStatus.ERROR,
                        websiteReachable = websiteReachable,
                        endpointReachable = false,
                        authSucceeded = false,
                        relevantDataRetrieved = false,
                        validationPassed = false,
                        httpCode = code,
                        latencyMs = latency,
                        message = "$expTag${platform.name} returned unexpected HTTP $code.",
                        failureReason = "Unexpected HTTP $code"
                    )
                }
            }
        } catch (_: UnknownHostException) {
            AcquisitionCheckResult(
                resultingStatus = PlatformConnectionStatus.DISCONNECTED,
                websiteReachable = websiteReachable,
                endpointReachable = false,
                authSucceeded = false,
                relevantDataRetrieved = false,
                validationPassed = false,
                message = "DNS resolution failed for ${platform.name} endpoint.",
                failureReason = "UnknownHostException"
            )
        } catch (_: SocketTimeoutException) {
            AcquisitionCheckResult(
                resultingStatus = PlatformConnectionStatus.TEMPORARILY_UNAVAILABLE,
                websiteReachable = websiteReachable,
                endpointReachable = false,
                authSucceeded = false,
                relevantDataRetrieved = false,
                validationPassed = false,
                message = "Network timeout (${timeoutSec}s) connecting to ${platform.name}.",
                failureReason = "SocketTimeoutException"
            )
        } catch (e: SSLException) {
            AcquisitionCheckResult(
                resultingStatus = PlatformConnectionStatus.ERROR,
                websiteReachable = websiteReachable,
                endpointReachable = false,
                authSucceeded = false,
                relevantDataRetrieved = false,
                validationPassed = false,
                message = "TLS/SSL verification error: ${OmegaCredentialVault.redactForLogs(e.localizedMessage)}",
                failureReason = "SSLException"
            )
        } catch (e: IOException) {
            AcquisitionCheckResult(
                resultingStatus = PlatformConnectionStatus.ERROR,
                websiteReachable = websiteReachable,
                endpointReachable = false,
                authSucceeded = false,
                relevantDataRetrieved = false,
                validationPassed = false,
                message = "Network I/O error: ${OmegaCredentialVault.redactForLogs(e.localizedMessage)}",
                failureReason = "IOException"
            )
        } finally {
            inFlightPlatforms.remove(platform.platformId)
        }
    }

    private fun fallbackReachabilityGet(
        client: OkHttpClient,
        url: String,
        platformName: String,
        websiteReachable: Boolean,
        expTag: String
    ): AcquisitionCheckResult {
        val startNs = System.nanoTime()
        return try {
            val req = Request.Builder()
                .url(url)
                .get()
                .header("User-Agent", "OmegaVFS-ReachabilityProbe/2.0")
                .build()
            client.newCall(req).execute().use { resp ->
                val latency = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - startNs)
                val code = resp.code
                when (code) {
                    in 200..299 -> AcquisitionCheckResult(
                        resultingStatus = PlatformConnectionStatus.HTTP_REACHABLE,
                        websiteReachable = websiteReachable,
                        endpointReachable = true,
                        authSucceeded = false,
                        relevantDataRetrieved = false,
                        validationPassed = false,
                        httpCode = code,
                        latencyMs = latency,
                        message = "$expTag$platformName HTTP $code reachable via GET probe (${latency}ms). Data retrieval not yet verified."
                    )
                    401 -> AcquisitionCheckResult(
                        resultingStatus = PlatformConnectionStatus.AUTHENTICATION_REQUIRED,
                        websiteReachable = websiteReachable,
                        endpointReachable = true,
                        authSucceeded = false,
                        relevantDataRetrieved = false,
                        validationPassed = false,
                        httpCode = code,
                        latencyMs = latency,
                        message = "$expTag$platformName returned HTTP 401.",
                        failureReason = "HTTP 401"
                    )
                    403 -> AcquisitionCheckResult(
                        resultingStatus = PlatformConnectionStatus.ACCESS_RESTRICTED,
                        websiteReachable = websiteReachable,
                        endpointReachable = true,
                        authSucceeded = false,
                        relevantDataRetrieved = false,
                        validationPassed = false,
                        httpCode = code,
                        latencyMs = latency,
                        message = "$expTag$platformName returned HTTP 403 access restricted.",
                        failureReason = "HTTP 403"
                    )
                    else -> AcquisitionCheckResult(
                        resultingStatus = PlatformConnectionStatus.ERROR,
                        websiteReachable = websiteReachable,
                        endpointReachable = false,
                        authSucceeded = false,
                        relevantDataRetrieved = false,
                        validationPassed = false,
                        httpCode = code,
                        latencyMs = latency,
                        message = "$expTag$platformName GET probe returned HTTP $code.",
                        failureReason = "HTTP $code"
                    )
                }
            }
        } catch (e: IOException) {
            AcquisitionCheckResult(
                resultingStatus = PlatformConnectionStatus.ERROR,
                websiteReachable = websiteReachable,
                endpointReachable = false,
                authSucceeded = false,
                relevantDataRetrieved = false,
                validationPassed = false,
                message = "GET reachability probe failed: ${OmegaCredentialVault.redactForLogs(e.localizedMessage)}",
                failureReason = "IOException"
            )
        }
    }

    private fun probeWebsiteHead(url: String, timeoutSec: Int): Boolean {
        return try {
            val c = safeBaseClient.newBuilder()
                .connectTimeout(timeoutSec.coerceIn(3, 15).toLong(), TimeUnit.SECONDS)
                .readTimeout(timeoutSec.coerceIn(3, 15).toLong(), TimeUnit.SECONDS)
                .build()
            c.newCall(
                Request.Builder()
                    .url(url)
                    .head()
                    .header("User-Agent", "OmegaVFS-ReachabilityProbe/2.0")
                    .build()
            ).execute().use { it.code in 200..399 }
        } catch (_: Exception) {
            false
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

    internal data class JsonValidationResult(
        val isValid: Boolean,
        val hasRelevantKeys: Boolean,
        val itemCount: Int,
        val reason: String
    )

    internal fun validateVirtualFootballJson(body: String, contentType: String): JsonValidationResult {
        val trimmed = body.trim()
        if (trimmed.isEmpty()) {
            return JsonValidationResult(false, false, 0, "Empty response body; no virtual football payload returned.")
        }
        if (trimmed.startsWith("<")) {
            return JsonValidationResult(false, false, 0, "Endpoint returned HTML ($contentType) rather than structured JSON API data.")
        }

        val items: JSONArray? = try {
            when {
                trimmed.startsWith("[") -> JSONArray(trimmed)
                trimmed.startsWith("{") -> {
                    val obj = JSONObject(trimmed)
                    val candidateKeys = listOf("events", "matches", "fixtures", "virtualEvents", "competitions", "data", "items", "records")
                    candidateKeys.firstNotNullOfOrNull { key ->
                        val v = obj.opt(key)
                        when (v) {
                            is JSONArray -> v
                            is JSONObject -> v.optJSONArray("events") ?: v.optJSONArray("matches") ?: v.optJSONArray("fixtures")
                            else -> null
                        }
                    }
                }
                else -> null
            }
        } catch (e: Exception) {
            return JsonValidationResult(false, false, 0, "Malformed JSON payload: ${e.localizedMessage}")
        }

        if (items == null) {
            return JsonValidationResult(false, false, 0, "JSON structure does not contain recognized virtual football collection arrays.")
        }
        if (items.length() == 0) {
            return JsonValidationResult(false, true, 0, "Payload parsed as empty collection (0 virtual football records returned).")
        }

        var validRows = 0
        for (i in 0 until items.length()) {
            val row = items.optJSONObject(i) ?: continue
            val hasTeams = (row.has("homeTeam") || row.has("home_team") || row.has("home")) &&
                (row.has("awayTeam") || row.has("away_team") || row.has("away"))
            val hasEventIdentity = row.has("eventId") || row.has("event_id") || row.has("id") ||
                row.has("matchId") || row.has("fixtureId") || row.has("competition") || row.has("league")
            if (hasTeams || (hasEventIdentity && (row.has("title") || row.has("name") || row.has("teams")))) {
                validRows++
            }
        }

        return if (validRows > 0) {
            JsonValidationResult(true, true, validRows, "Validated $validRows structured event record(s).")
        } else {
            JsonValidationResult(
                false,
                false,
                0,
                "JSON array lacked recognizable virtual football team/match fields (homeTeam/awayTeam or event identity)."
            )
        }
    }
}
