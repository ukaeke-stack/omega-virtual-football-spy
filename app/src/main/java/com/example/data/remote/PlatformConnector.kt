package com.example.data.remote

import com.example.data.local.PlatformEntity
import com.example.data.local.SourceConfigEntity
import com.example.data.model.IntegrationMethod
import com.example.data.model.PlatformConnectionStatus
import java.security.MessageDigest

data class AcquisitionCheckResult(
    val resultingStatus: PlatformConnectionStatus,
    val websiteReachable: Boolean,
    val endpointReachable: Boolean,
    val authSucceeded: Boolean,
    val relevantDataRetrieved: Boolean,
    val validationPassed: Boolean,
    val httpCode: Int? = null,
    val latencyMs: Long? = null,
    val contentHash: String? = null,
    val sourceChanged: Boolean = false,
    val extractedItemCount: Int = 0,
    val rateLimitRemaining: String? = null,
    val retryAfterSeconds: Long? = null,
    val message: String,
    val failureReason: String? = null,
    val rawPayload: String? = null,
    val sourceReference: String? = null
)

interface PlatformConnector {
    val supportedMethods: List<IntegrationMethod>

    suspend fun executeCheck(
        platform: PlatformEntity,
        config: SourceConfigEntity,
        verifyData: Boolean,
        authHeader: Pair<String, String>? = null,
        previousContentHash: String? = null
    ): AcquisitionCheckResult
}

internal const val MAX_HTTP_RESPONSE_BYTES = 2_000_000 // 2 MB cap

internal fun readBoundedBodyString(body: okhttp3.ResponseBody?, maxBytes: Int = MAX_HTTP_RESPONSE_BYTES): String {
    if (body == null) return ""
    require(maxBytes > 0) { "Response byte limit must be positive." }

    // Read one byte beyond the accepted limit so oversized responses are rejected,
    // not silently truncated and then accidentally treated as complete verified data.
    val source = body.byteStream()
    val buffer = ByteArray(8192)
    val out = java.io.ByteArrayOutputStream(minOf(maxBytes, buffer.size))
    var total = 0
    while (total <= maxBytes) {
        val remainingWithProbe = maxBytes.toLong() + 1L - total
        val toRead = minOf(buffer.size.toLong(), remainingWithProbe).toInt()
        val read = source.read(buffer, 0, toRead)
        if (read == -1) break
        if (read == 0) continue
        total += read
        if (total > maxBytes) {
            throw java.io.IOException("HTTP response body exceeds the configured $maxBytes-byte safety limit.")
        }
        out.write(buffer, 0, read)
    }
    return out.toString(Charsets.UTF_8.name())
}

internal fun sha256Hex(input: String): String {
    val digest = MessageDigest.getInstance("SHA-256").digest(input.toByteArray(Charsets.UTF_8))
    return digest.joinToString("") { "%02x".format(it) }
}
