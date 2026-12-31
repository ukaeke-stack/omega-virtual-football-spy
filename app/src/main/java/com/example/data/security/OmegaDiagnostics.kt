package com.example.data.security

import com.example.data.local.OmegaDatabase
import com.example.data.model.PlatformConnectionStatus
import com.example.data.phase7.JobStatus
import java.io.IOException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.util.UUID
import javax.net.ssl.SSLException
import kotlin.coroutines.cancellation.CancellationException
import kotlin.math.min
import kotlin.random.Random
import kotlinx.coroutines.delay
import org.json.JSONObject

enum class OmegaErrorCategory {
    AUTHENTICATION,
    AUTHORIZATION,
    NETWORK_TRANSIENT,
    NETWORK_DNS,
    TLS_SECURITY,
    SSRF_BLOCKED,
    RATE_LIMITED,
    DATABASE_INTEGRITY,
    STORAGE_IO,
    VALIDATION,
    TIMEOUT,
    CANCELLED,
    UNKNOWN
}

data class StructuredErrorReport(
    val correlationId: String,
    val category: OmegaErrorCategory,
    val operation: String,
    val userSafeMessage: String,
    val adminDiagnostic: String,
    val retryable: Boolean,
    val timestampMs: Long = System.currentTimeMillis()
) {
    fun toJsonString(): String = JSONObject().apply {
        put("correlationId", correlationId)
        put("category", category.name)
        put("operation", OmegaCredentialVault.redactForLogs(operation))
        put("userMessage", userSafeMessage)
        put("adminDiagnostic", OmegaCredentialVault.redactForLogs(adminDiagnostic))
        put("retryable", retryable)
        put("timestampMs", timestampMs)
    }.toString()
}

object OmegaDiagnostics {

    fun newCorrelationId(prefix: String = "op"): String =
        "${prefix}-${UUID.randomUUID().toString().take(12)}"

    fun classifyError(
        error: Throwable,
        operation: String,
        correlationId: String = newCorrelationId()
    ): StructuredErrorReport {
        val redactedMsg = OmegaCredentialVault.redactForLogs(error.localizedMessage ?: error.javaClass.simpleName)
        return when (error) {
            is CancellationException -> StructuredErrorReport(
                correlationId = correlationId,
                category = OmegaErrorCategory.CANCELLED,
                operation = operation,
                userSafeMessage = "Operation was cancelled.",
                adminDiagnostic = "Cancelled during $operation ($redactedMsg)",
                retryable = false
            )
            is SecurityException -> StructuredErrorReport(
                correlationId = correlationId,
                category = OmegaErrorCategory.AUTHORIZATION,
                operation = operation,
                userSafeMessage = "You do not have permission to perform this action.",
                adminDiagnostic = "${error.javaClass.simpleName}: $redactedMsg",
                retryable = false
            )
            is SSLException -> StructuredErrorReport(
                correlationId = correlationId,
                category = OmegaErrorCategory.TLS_SECURITY,
                operation = operation,
                userSafeMessage = "Secure connection verification failed.",
                adminDiagnostic = "TLS/SSL failure in $operation: $redactedMsg",
                retryable = false
            )
            is UnknownHostException -> StructuredErrorReport(
                correlationId = correlationId,
                category = OmegaErrorCategory.NETWORK_DNS,
                operation = operation,
                userSafeMessage = "Unable to reach the remote host. Check your connection and endpoint URL.",
                adminDiagnostic = "DNS failure in $operation: $redactedMsg",
                retryable = true
            )
            is SocketTimeoutException -> StructuredErrorReport(
                correlationId = correlationId,
                category = OmegaErrorCategory.TIMEOUT,
                operation = operation,
                userSafeMessage = "The operation timed out. Please try again.",
                adminDiagnostic = "SocketTimeout in $operation: $redactedMsg",
                retryable = true
            )
            is IOException -> StructuredErrorReport(
                correlationId = correlationId,
                category = OmegaErrorCategory.NETWORK_TRANSIENT,
                operation = operation,
                userSafeMessage = "A network or storage error occurred.",
                adminDiagnostic = "IOException in $operation: $redactedMsg",
                retryable = true
            )
            is IllegalArgumentException -> StructuredErrorReport(
                correlationId = correlationId,
                category = OmegaErrorCategory.VALIDATION,
                operation = operation,
                userSafeMessage = redactedMsg.ifBlank { "Invalid input provided." },
                adminDiagnostic = "Validation error in $operation: $redactedMsg",
                retryable = false
            )
            else -> {
                val lower = redactedMsg.lowercase()
                val cat = when {
                    lower.contains("ssrf") || lower.contains("loopback") || lower.contains("private network") -> OmegaErrorCategory.SSRF_BLOCKED
                    lower.contains("rate limit") || lower.contains("429") -> OmegaErrorCategory.RATE_LIMITED
                    lower.contains("sqlite") || lower.contains("foreign key") || lower.contains("constraint") -> OmegaErrorCategory.DATABASE_INTEGRITY
                    lower.contains("auth") || lower.contains("token") || lower.contains("sign-in") -> OmegaErrorCategory.AUTHENTICATION
                    else -> OmegaErrorCategory.UNKNOWN
                }
                val safeUser = when (cat) {
                    OmegaErrorCategory.SSRF_BLOCKED -> "Blocked unsafe or internal network address."
                    OmegaErrorCategory.RATE_LIMITED -> "Rate limit reached. Please wait before retrying."
                    OmegaErrorCategory.DATABASE_INTEGRITY -> "Data integrity constraint prevented this change."
                    OmegaErrorCategory.AUTHENTICATION -> "Authentication failed or session expired."
                    else -> "An unexpected error occurred (ref: $correlationId)."
                }
                StructuredErrorReport(
                    correlationId = correlationId,
                    category = cat,
                    operation = operation,
                    userSafeMessage = safeUser,
                    adminDiagnostic = "${error.javaClass.simpleName}: $redactedMsg",
                    retryable = cat == OmegaErrorCategory.RATE_LIMITED
                )
            }
        }
    }
}

/**
 * Bounded exponential backoff with jitter respecting coroutine cancellation and optional Retry-After.
 */
object NetworkRetryPolicy {
    fun computeBackoffDelayMs(
        attemptIndex: Int,
        baseDelayMs: Long = 250L,
        maxDelayMs: Long = 5_000L,
        retryAfterSeconds: Long? = null,
        jitterRatio: Double = 0.25,
        randomFactor: Double = Random.nextDouble()
    ): Long {
        if (retryAfterSeconds != null && retryAfterSeconds > 0L) {
            return (retryAfterSeconds * 1_000L).coerceIn(baseDelayMs, maxDelayMs)
        }
        val exp = baseDelayMs * (1L shl attemptIndex.coerceIn(0, 6))
        val capped = min(exp, maxDelayMs)
        val jitterSpread = (capped * jitterRatio).toLong()
        val jitterOffset = if (jitterSpread > 0L) ((randomFactor - 0.5) * 2.0 * jitterSpread).toLong() else 0L
        return (capped + jitterOffset).coerceIn(1L, maxDelayMs)
    }

    suspend fun <T> executeWithRetry(
        maxAttempts: Int = 3,
        baseDelayMs: Long = 250L,
        maxDelayMs: Long = 5_000L,
        shouldRetry: (T) -> Boolean,
        retryAfterExtractor: (T) -> Long? = { null },
        block: suspend (attempt: Int) -> T
    ): T {
        val safeMax = maxAttempts.coerceIn(1, 5)
        var attempt = 0
        while (true) {
            val result = block(attempt)
            if (attempt >= safeMax - 1 || !shouldRetry(result)) {
                return result
            }
            val delayMs = computeBackoffDelayMs(
                attemptIndex = attempt,
                baseDelayMs = baseDelayMs,
                maxDelayMs = maxDelayMs,
                retryAfterSeconds = retryAfterExtractor(result)
            )
            delay(delayMs)
            attempt++
        }
    }
}

data class SystemHealthSnapshot(
    val overallStatus: String, // HEALTHY, DEGRADED, CRITICAL
    val databaseQuickCheck: String,
    val foreignKeyViolations: Int,
    val schemaVersion: Int,
    val journalMode: String,
    val historicalEventsCount: Int,
    val staleRunningJobsCount: Int,
    val configuredPlatformsCount: Int,
    val notConfiguredPlatformsCount: Int,
    val dataVerifiedPlatformsCount: Int,
    val modelVersionsCount: Int,
    val hardwareKeystoreBacked: Boolean,
    val diagnosticsNotes: List<String>,
    val checkedAtMs: Long = System.currentTimeMillis()
)

object OmegaSystemHealthChecker {

    suspend fun inspect(
        db: OmegaDatabase,
        credentialVault: CredentialVault? = null,
        staleThresholdMs: Long = 30 * 60_000L
    ): SystemHealthSnapshot {
        val now = System.currentTimeMillis()
        val notes = mutableListOf<String>()

        var quickCheck = "UNKNOWN"
        var fkViolations = 0
        var journalMode = "UNKNOWN"
        try {
            val sqlDb = db.openHelper.readableDatabase
            sqlDb.query("PRAGMA quick_check").use { c ->
                quickCheck = if (c.moveToFirst()) c.getString(0) else "EMPTY"
            }
            sqlDb.query("PRAGMA foreign_key_check").use { c ->
                while (c.moveToNext()) fkViolations++
            }
            sqlDb.query("PRAGMA journal_mode").use { c ->
                journalMode = if (c.moveToFirst()) c.getString(0).uppercase() else "UNKNOWN"
            }
        } catch (e: Exception) {
            quickCheck = "ERROR: ${OmegaCredentialVault.redactForLogs(e.localizedMessage)}"
            notes.add("Database pragma check failed.")
        }

        val histCount = db.historicalEventRecordDao().getTotalCount()
        val staleRunning = db.jobExecutionDao().getStaleActiveJobs(now - staleThresholdMs)
            .count { it.currentStatus == JobStatus.RUNNING.name }

        val platforms = db.platformDao().getAll()
        val notConfigured = platforms.count { PlatformConnectionStatus.fromRaw(it.connectionStatus) == PlatformConnectionStatus.NOT_CONFIGURED }
        val dataVerified = platforms.count { PlatformConnectionStatus.fromRaw(it.connectionStatus) == PlatformConnectionStatus.DATA_VERIFIED }
        val configured = platforms.size - notConfigured

        val modelVersions = db.modelVersionDao().getAll().size
        val hwKeystore = credentialVault?.isHardwareKeystoreBacked() ?: false

        if (histCount == 0) notes.add("Historical Vault is empty (no verified observations stored yet).")
        if (notConfigured == platforms.size && platforms.isNotEmpty()) notes.add("All ${platforms.size} platform sources are NOT_CONFIGURED.")
        if (staleRunning > 0) notes.add("$staleRunning background job(s) appear stale in RUNNING state.")
        if (fkViolations > 0) notes.add("$fkViolations foreign-key integrity violation(s) detected.")
        if (credentialVault != null && !hwKeystore) notes.add("Credential Vault does not report hardware-backed Android Keystore protection; production writes fail closed if Android Keystore is unavailable.")

        val status = when {
            !quickCheck.equals("ok", ignoreCase = true) || fkViolations > 0 -> "CRITICAL"
            staleRunning > 0 -> "DEGRADED"
            else -> "HEALTHY"
        }

        return SystemHealthSnapshot(
            overallStatus = status,
            databaseQuickCheck = quickCheck,
            foreignKeyViolations = fkViolations,
            schemaVersion = OmegaDatabase.CURRENT_SCHEMA_VERSION,
            journalMode = journalMode,
            historicalEventsCount = histCount,
            staleRunningJobsCount = staleRunning,
            configuredPlatformsCount = configured,
            notConfiguredPlatformsCount = notConfigured,
            dataVerifiedPlatformsCount = dataVerified,
            modelVersionsCount = modelVersions,
            hardwareKeystoreBacked = hwKeystore,
            diagnosticsNotes = notes,
            checkedAtMs = now
        )
    }
}
