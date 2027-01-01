package com.example

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.EventDiscrepancyRecordEntity
import com.example.data.local.HistoricalEventRecordEntity
import com.example.data.local.HistoricalObservationEntity
import com.example.data.local.JobExecutionEntity
import com.example.data.local.ModelVersionEntity
import com.example.data.local.OmegaDatabase
import com.example.data.local.PlatformEntity
import com.example.data.local.VirtualCategoryEntity
import com.example.data.model.AuthScheme
import com.example.data.model.EventVerificationStatus
import com.example.data.model.PlatformConnectionStatus
import com.example.data.model.StandardEventStatus
import com.example.data.model.UserRole
import com.example.data.model.VirtualCategory
import com.example.data.phase10.ModelGovernanceCoordinator
import com.example.data.phase10.Phase10Utils
import com.example.data.phase4.HistoricalVaultManager
import com.example.data.phase7.JobStatus
import com.example.data.phase7.NoOpOperationalWorkDispatcher
import com.example.data.phase7.OperationalSchedulerService
import com.example.data.phase9.ExportSecretSanitizer
import com.example.data.remote.AuthFailureRateLimiter
import com.example.data.remote.maskEmail
import com.example.data.remote.readBoundedBodyString
import com.example.data.repository.OmegaRepository
import com.example.data.security.NetworkRetryPolicy
import com.example.data.security.OmegaCredentialVault
import com.example.data.security.OmegaDiagnostics
import com.example.data.security.OmegaErrorCategory
import com.example.data.security.OmegaSystemHealthChecker
import com.example.data.security.SourceUrlValidator
import com.example.worker.PatternAnalysisWorker
import java.io.File
import java.net.SocketTimeoutException
import java.util.UUID
import javax.net.ssl.SSLException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.runBlocking
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class Phase11SecurityReliabilityTest {

    private fun buildDb(context: Context): OmegaDatabase =
        Room.inMemoryDatabaseBuilder(context, OmegaDatabase::class.java)
            .allowMainThreadQueries()
            .build()

    @Test
    fun `source URL validation rejects internal destinations and guarded DNS blocks loopback`() {
        val validator = SourceUrlValidator()
        assertFalse(validator.validateRequired("https://127.0.0.1/private").isValid)
        assertFalse(validator.validateRequired("https://10.20.30.40/api").isValid)
        assertFalse(validator.validateRequired("https://192.0.2.10/api").isValid)
        assertFalse(validator.validateRequired("http://example.com/api").isValid)

        var blockedLocalhost = false
        try {
            validator.safeDns().lookup("localhost")
        } catch (_: java.net.UnknownHostException) {
            blockedLocalhost = true
        }
        assertTrue("OkHttp DNS policy must reject loopback answers", blockedLocalhost)

        val mixedDns = object : okhttp3.Dns {
            override fun lookup(hostname: String): List<java.net.InetAddress> = listOf(
                java.net.InetAddress.getByName("93.184.216.34"),
                java.net.InetAddress.getByName("127.0.0.1")
            )
        }
        var blockedMixedAnswer = false
        try {
            validator.safeDns(mixedDns).lookup("mixed.example")
        } catch (_: java.net.UnknownHostException) {
            blockedMixedAnswer = true
        }
        assertTrue("Mixed public/private DNS answers must be rejected", blockedMixedAnswer)

        assertFalse("Carrier-grade NAT literal must be rejected", validator.validateRequired("https://100.64.0.1/feed").isValid)
        assertFalse("IETF special-purpose IPv4 block must be rejected", validator.validateRequired("https://192.0.1.1/feed").isValid)
        val specialRangeDns = object : okhttp3.Dns {
            override fun lookup(hostname: String): List<java.net.InetAddress> =
                listOf(java.net.InetAddress.getByName("100.64.0.1"))
        }
        var blockedSpecialRange = false
        try {
            validator.safeDns(specialRangeDns).lookup("special-range.example")
        } catch (_: java.net.UnknownHostException) {
            blockedSpecialRange = true
        }
        assertTrue("DNS policy must reject carrier-grade NAT answers", blockedSpecialRange)
    }

    private suspend fun seedBasics(db: OmegaDatabase) {
        val now = System.currentTimeMillis()
        db.virtualCategoryDao().insertAllIgnore(
            VirtualCategory.entries.map { VirtualCategoryEntity(it.id, it.displayName, it.description, now) }
        )
        db.platformDao().upsert(
            PlatformEntity("sportybet", "SportyBet", PlatformConnectionStatus.NOT_CONFIGURED.name, "MANUAL_IMPORT", "", updatedAtMs = now)
        )
        db.platformDao().upsert(
            PlatformEntity("betking", "BetKing", PlatformConnectionStatus.NOT_CONFIGURED.name, "MANUAL_IMPORT", "", updatedAtMs = now)
        )
    }

    @Test
    fun `rbac policy blocks privilege escalation self modification and bootstrap super admin demotion`() {
        assertNotNull(
            OmegaRepository.validateRoleChangeAuthorization("u1", UserRole.READ_ONLY, "u2", "b@example.com", UserRole.READ_ONLY, UserRole.ANALYST)
        )
        assertNotNull(
            OmegaRepository.validateRoleChangeAuthorization("u1", UserRole.ANALYST, "u2", "b@example.com", UserRole.READ_ONLY, UserRole.ADMINISTRATOR)
        )
        // Self modification blocked
        assertNotNull(
            OmegaRepository.validateRoleChangeAuthorization("u1", UserRole.ADMINISTRATOR, "u1", "a@example.com", UserRole.ADMINISTRATOR, UserRole.SUPER_ADMINISTRATOR)
        )
        // Bootstrap super admin cannot be demoted even by super admin
        assertNotNull(
            OmegaRepository.validateRoleChangeAuthorization(
                "other_sup",
                UserRole.SUPER_ADMINISTRATOR,
                "boot",
                OmegaRepository.BOOTSTRAP_SUPER_ADMIN_EMAIL,
                UserRole.SUPER_ADMINISTRATOR,
                UserRole.ADMINISTRATOR
            )
        )
        // Admin cannot modify another Admin or promote to Admin
        assertNotNull(
            OmegaRepository.validateRoleChangeAuthorization("a1", UserRole.ADMINISTRATOR, "a2", "a2@example.com", UserRole.ADMINISTRATOR, UserRole.ANALYST)
        )
        assertNotNull(
            OmegaRepository.validateRoleChangeAuthorization("a1", UserRole.ADMINISTRATOR, "u2", "u2@example.com", UserRole.ANALYST, UserRole.ADMINISTRATOR)
        )
        // Admin CAN adjust READ_ONLY <-> ANALYST
        assertNull(
            OmegaRepository.validateRoleChangeAuthorization("a1", UserRole.ADMINISTRATOR, "u2", "u2@example.com", UserRole.READ_ONLY, UserRole.ANALYST)
        )
        // Super Admin CAN promote ANALYST -> ADMINISTRATOR
        assertNull(
            OmegaRepository.validateRoleChangeAuthorization("s1", UserRole.SUPER_ADMINISTRATOR, "u2", "u2@example.com", UserRole.ANALYST, UserRole.ADMINISTRATOR)
        )
    }

    @Test
    fun `auth failure rate limiter locks out after repeated failures and resets cleanly`() {
        AuthFailureRateLimiter.reset()
        val t0 = 1_000_000L
        repeat(4) { i ->
            assertFalse(AuthFailureRateLimiter.recordFailure(t0 + i * 1000L))
            assertFalse(AuthFailureRateLimiter.isRateLimited(t0 + i * 1000L))
        }
        assertTrue(AuthFailureRateLimiter.recordFailure(t0 + 5000L))
        assertTrue(AuthFailureRateLimiter.isRateLimited(t0 + 10_000L))
        assertFalse(AuthFailureRateLimiter.isRateLimited(t0 + 70_000L))
        AuthFailureRateLimiter.reset()
        assertFalse(AuthFailureRateLimiter.isRateLimited(t0 + 10_000L))
    }

    @Test
    fun `credential vault encrypts clears all secrets and redacts jwt cookies and api keys`() {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        val vault = OmegaCredentialVault.forTests(ctx)
        vault.storeSecret("cred_alpha", "tok_secret_value_123")
        vault.storeSecret("cred_beta", "key_secret_value_456")
        assertTrue(vault.hasSecret("cred_alpha"))
        assertTrue(vault.hasSecret("cred_beta"))
        assertEquals("Authorization" to "Bearer tok_secret_value_123", vault.buildAuthHeader("cred_alpha", AuthScheme.BEARER_TOKEN, ""))

        vault.clearAllSecrets()
        assertFalse(vault.hasSecret("cred_alpha"))
        assertFalse(vault.hasSecret("cred_beta"))

        val fakeJwt = "eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9.eyJzdWIiOiIxMjM0NTY3ODkwIn0.dozjgNryP4J3jVmNHl0w5N_XgL0n3I9PlFUP0THsR8U"
        val raw = "Authorization: Bearer super_secret_999 cookie=sid_abcdef x-api-key:AIzaSyDummySecretKey123456789012345 jwt=$fakeJwt {\"password\":\"p@ss123\"}"
        val redacted = OmegaCredentialVault.redactForLogs(raw)
        assertFalse(redacted.contains("super_secret_999"))
        assertFalse(redacted.contains("sid_abcdef"))
        assertFalse(redacted.contains("AIzaSyDummySecretKey"))
        assertFalse(redacted.contains(fakeJwt))
        assertFalse(redacted.contains("p@ss123"))

        assertEquals("u***@gmail.com", maskEmail("ukaeke@gmail.com"))
    }

    @Test
    fun `strict SSRF validator blocks private ranges cgnat ipv6 decimal ip and cleartext http`() {
        val strict = SourceUrlValidator(allowLoopbackForTests = false)
        assertFalse(strict.validateRequired("http://api.example.com/feed").isValid)
        assertFalse(strict.validateRequired("https://100.64.0.1/internal").isValid)
        assertFalse(strict.validateRequired("https://224.0.0.1/multicast").isValid)
        assertFalse(strict.validateRequired("https://[fc00::1]/ula").isValid)
        assertFalse(strict.validateRequired("https://[fe80::1]/linklocal").isValid)
        assertFalse(strict.validateRequired("https://[::ffff:127.0.0.1]/mapped").isValid)
        assertFalse(strict.validateRequired("https://[::ffff:192.0.2.1]/mapped-documentation").isValid)
        assertFalse(strict.validateRequired("https://[2001:1::1]/ietf-special").isValid)
        assertFalse(strict.validateRequired("https://[2002::1]/six-to-four").isValid)
        assertTrue(strict.validateRequired("https://[2001:4860:4860::8888]/global").isValid)
        assertFalse(strict.validateRequired("https://2130706433/decimal").isValid)
        assertFalse(strict.validateRequired("https://metadata.google.internal/computeMetadata/v1/").isValid)
        assertFalse(strict.validateRequired("https://user:pass@api.example.com/feed").isValid)
        assertTrue(strict.validateRequired("https://api.example.com/v1/virtual").isValid)
    }

    @Test
    fun `export sanitizer neutralizes csv formula injection and redacts jwt and cookies`() {
        assertEquals("'=cmd|' /C calc'!A0", ExportSecretSanitizer.neutralizeCsvFormula("=cmd|' /C calc'!A0"))
        assertEquals("'+1+1", ExportSecretSanitizer.neutralizeCsvFormula("+1+1"))
        assertEquals("'@SUM(A1:A2)", ExportSecretSanitizer.neutralizeCsvFormula("@SUM(A1:A2)"))
        assertEquals("-2.5", ExportSecretSanitizer.neutralizeCsvFormula("-2.5"))
        assertEquals("'-cmd", ExportSecretSanitizer.neutralizeCsvFormula("-cmd"))

        val fakeJwt = "eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9.eyJzdWIiOiIxMjM0NTY3ODkwIn0.dozjgNryP4J3jVmNHl0w5N_XgL0n3I9PlFUP0THsR8U"
        val escaped = ExportSecretSanitizer.escapeCsv("=SUM(1,1), cookie=abc123 $fakeJwt")
        assertTrue(escaped.startsWith("\"'="))
        assertFalse(escaped.contains("abc123"))
        assertFalse(escaped.contains(fakeJwt))
    }

    @Test
    fun `historical corrections enforce authoritative original values transactions and validation`() = runBlocking {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        val db = buildDb(ctx)
        try {
            seedBasics(db)
            val now = System.currentTimeMillis()
            db.historicalEventRecordDao().upsert(
                HistoricalEventRecordEntity(
                    historicalEventId = "h-1",
                    normalizedEventId = "n-1",
                    platformId = "sportybet",
                    categoryId = VirtualCategory.SCHEDULED_VIRTUAL.id,
                    sourceEventId = "s-1",
                    homeTeamRaw = "Arsenal",
                    awayTeamRaw = "Chelsea",
                    homeTeamNormalized = "arsenal",
                    awayTeamNormalized = "chelsea",
                    competitionRaw = "V-League",
                    competitionNormalized = "v-league",
                    scheduledKickoffMs = now,
                    firstObservedAtMs = now,
                    latestObservedAtMs = now,
                    homeScore = 2,
                    awayScore = 1,
                    eventStatusRaw = "COMPLETED",
                    eventStatusNormalized = StandardEventStatus.COMPLETED.name,
                    verificationStatus = EventVerificationStatus.VERIFIED.name,
                    acquisitionMethod = "MANUAL_IMPORT",
                    sourceReference = "test_import",
                    rawPayload = "{}",
                    rawPayloadSha256 = "abc",
                    observationCount = 1,
                    archivedAtMs = now
                )
            )
            // Negative score rejected
            val neg = HistoricalVaultManager.performCorrection(db, "h-1", "homeScore", "2", "-3", "bad", "u1", UserRole.ANALYST)
            assertTrue(neg.isFailure)
            // Unsupported field rejected
            val badField = HistoricalVaultManager.performCorrection(db, "h-1", "unknown_col", "x", "y", "bad", "u1", UserRole.ANALYST)
            assertTrue(badField.isFailure)
            // Spoofed original value is overridden with authoritative DB value ("2")
            val ok = HistoricalVaultManager.performCorrection(db, "h-1", "homeScore", "999_SPOOF", "3", "Official score revision", "u1", UserRole.ANALYST).getOrThrow()
            assertEquals("2", ok.originalValue)
            assertEquals("3", ok.correctedValue)
            assertEquals(3, db.historicalEventRecordDao().getById("h-1")?.homeScore)
        } finally {
            db.close()
        }
    }

    @Test
    fun `artifact integrity rejects prefix sibling directory path traversal`() = runBlocking {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        val db = buildDb(ctx)
        val baseDir = File(ctx.cacheDir, "omega_models_safe_${UUID.randomUUID().toString().take(6)}").apply { mkdirs() }
        val evilDir = File(ctx.cacheDir, "${baseDir.name}_evil").apply { mkdirs() }
        try {
            val payload = "{\"model\":\"test\"}"
            val evilFile = File(evilDir, "fake.json").apply { writeText(payload) }
            val coord = ModelGovernanceCoordinator(db, { baseDir })
            val version = ModelVersionEntity(
                versionId = "v-evil",
                modelId = "m-1",
                modelName = "Test Model",
                versionNumber = 1,
                algorithmId = "poisson_baseline",
                modelFamily = "POISSON",
                lifecycleStatus = "TRAINED",
                configJson = "{}",
                featureDefinitionsJson = "[]",
                datasetSnapshotId = "ds-1",
                datasetFingerprint = "fp",
                categoryScope = "SCHEDULED_VIRTUAL",
                platformScope = "ALL",
                isSyntheticOnly = false,
                artifactStorageRef = evilFile.absolutePath,
                artifactSha256 = Phase10Utils.sha256(payload),
                trainedByUid = "u1",
                trainedByRole = "MODEL_ADMIN",
                createdAtMs = 1L
            )
            assertFalse("Sibling prefix path must be rejected", coord.verifyArtifactIntegrity(version))
        } finally {
            baseDir.deleteRecursively()
            evilDir.deleteRecursively()
            db.close()
        }
    }

    @Test
    fun `bounded response reader and jittered retry policy behave safely`() = runBlocking {
        val exactLimit = "A".repeat(4096).toResponseBody("text/plain".toMediaType())
        assertEquals(4096, readBoundedBodyString(exactLimit, maxBytes = 4096).length)

        val oversized = "A".repeat(4097).toResponseBody("text/plain".toMediaType())
        var rejectedOversizedBody = false
        try {
            readBoundedBodyString(oversized, maxBytes = 4096)
        } catch (e: java.io.IOException) {
            rejectedOversizedBody = e.message?.contains("safety limit") == true
        }
        assertTrue("Oversized HTTP responses must be rejected, not truncated", rejectedOversizedBody)

        var attempts = 0
        val res = NetworkRetryPolicy.executeWithRetry(
            maxAttempts = 3,
            baseDelayMs = 1L,
            maxDelayMs = 10L,
            shouldRetry = { it != "OK" }
        ) { attempt ->
            attempts++
            if (attempt < 2) "RETRY" else "OK"
        }
        assertEquals("OK", res)
        assertEquals(3, attempts)

        val retryAfterDelay = NetworkRetryPolicy.computeBackoffDelayMs(0, baseDelayMs = 100L, maxDelayMs = 5000L, retryAfterSeconds = 2L)
        assertEquals(2000L, retryAfterDelay)

        assertEquals(3, PatternAnalysisWorker.MAX_RETRIES)
    }

    @Test
    fun `stale job recovery batched integrity check pagination and health checker work on large dataset`() = runBlocking {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        val db = buildDb(ctx)
        try {
            seedBasics(db)
            val now = System.currentTimeMillis()
            // Insert 620 events (spans 2 pages of 500)
            (0 until 620).forEach { i ->
                db.historicalEventRecordDao().upsert(
                    HistoricalEventRecordEntity(
                        historicalEventId = "ev-$i",
                        normalizedEventId = "n-$i",
                        platformId = if (i % 2 == 0) "sportybet" else "betking",
                        categoryId = VirtualCategory.SCHEDULED_VIRTUAL.id,
                        sourceEventId = "s-$i",
                        homeTeamRaw = "=SUM(A1)",
                        awayTeamRaw = "Away $i",
                        homeTeamNormalized = "=SUM(A1)",
                        awayTeamNormalized = "away_$i",
                        competitionRaw = "V-League",
                        competitionNormalized = "v-league",
                        scheduledKickoffMs = now - i * 1000L,
                        firstObservedAtMs = now - i * 1000L,
                        latestObservedAtMs = now - i * 1000L,
                        homeScore = 1,
                        awayScore = 0,
                        eventStatusRaw = "COMPLETED",
                        eventStatusNormalized = StandardEventStatus.COMPLETED.name,
                        verificationStatus = EventVerificationStatus.VERIFIED.name,
                        acquisitionMethod = "MANUAL_IMPORT",
                        sourceReference = "perf_test",
                        rawPayload = "{}",
                        rawPayloadSha256 = "sha_$i",
                        observationCount = 1,
                        archivedAtMs = now
                    )
                )
                db.historicalObservationDao().insert(
                    HistoricalObservationEntity(
                        observationId = "obs-$i",
                        historicalEventId = "ev-$i",
                        platformId = if (i % 2 == 0) "sportybet" else "betking",
                        sessionId = null,
                        observationSequence = 1,
                        observedAtMs = now - i * 1000L,
                        homeScore = 1,
                        awayScore = 0,
                        eventStatusRaw = "COMPLETED",
                        eventStatusNormalized = StandardEventStatus.COMPLETED.name,
                        verificationStatus = EventVerificationStatus.VERIFIED.name,
                        sourceReference = "perf_test",
                        rawPayload = "{}",
                        payloadSha256 = "sha_$i",
                        recordedAtMs = now
                    )
                )
            }
            // Add one unresolved discrepancy
            db.eventDiscrepancyRecordDao().insertAll(
                listOf(
                    EventDiscrepancyRecordEntity(
                        discrepancyId = "d-1",
                        executionId = "e-1",
                        candidateId = null,
                        identityId = "id-1",
                        categoryId = VirtualCategory.SCHEDULED_VIRTUAL.id,
                        discrepancyType = "SCORE_DISCREPANCY",
                        severity = "HIGH",
                        platformAId = "sportybet",
                        platformBId = "betking",
                        eventAId = "ev-0",
                        eventBId = "ev-1",
                        fieldName = "score",
                        valueA = "1-0",
                        valueB = "2-0",
                        observedAMs = now,
                        observedBMs = now,
                        deltaMs = 0L,
                        evidenceSummary = "conflict",
                        isResolved = false,
                        detectedAtMs = now
                    )
                )
            )
            // Batched integrity check detects the real conflict and 0 missing observations
            val integrity = HistoricalVaultManager.runIntegrityCheck(db)
            assertEquals(620, integrity.totalRecordsChecked)
            assertEquals(0, integrity.missingObservationsCount)
            assertEquals(1, integrity.conflictingSourceCount)
            assertEquals("WARNING", integrity.status)

            // Filtered paginated export works across pages and neutralizes CSV formula injection
            val exportJob = HistoricalVaultManager.exportHistoricalData(db, "CSV", "sportybet", null, null, null)
            assertEquals(310, exportJob.recordsExported)
            assertTrue(exportJob.filePathOrSummary.contains("'=SUM(A1)"))

            // Insert a stale RUNNING job and recover it
            db.jobExecutionDao().insert(
                JobExecutionEntity(
                    jobId = "stale-1",
                    scheduleId = null,
                    workRequestId = "w-1",
                    uniqueWorkName = "u-1",
                    originalCommand = "test",
                    normalizedCommand = "test",
                    responsibleUid = "u1",
                    responsibleRole = UserRole.ANALYST.wireValue,
                    operationType = "RUN_PATTERN_ANALYSIS",
                    riskLevel = "LOW",
                    paramsJson = "{}",
                    targetPlatform = "ALL",
                    targetCategory = "ALL",
                    dedupKey = "dedup-stale",
                    currentStatus = JobStatus.RUNNING.name,
                    progressPercent = 30,
                    progressLabel = "Running",
                    retryCount = 0,
                    maxRetries = 2,
                    auditRef = "aud-1",
                    createdAtMs = now - 3_600_000L,
                    updatedAtMs = now - 3_600_000L
                )
            )
            val preHealth = OmegaSystemHealthChecker.inspect(db)
            assertEquals(1, preHealth.staleRunningJobsCount)
            assertEquals("DEGRADED", preHealth.overallStatus)

            val recovered = OperationalSchedulerService(db, NoOpOperationalWorkDispatcher).recoverStaleRunningJobs(30 * 60_000L)
            assertEquals(1, recovered)
            assertEquals(JobStatus.FAILED.name, db.jobExecutionDao().getById("stale-1")?.currentStatus)

            val postHealth = OmegaSystemHealthChecker.inspect(db)
            assertEquals("ok", postHealth.databaseQuickCheck.lowercase())
            assertEquals(0, postHealth.foreignKeyViolations)
            assertEquals(0, postHealth.staleRunningJobsCount)
            assertEquals("HEALTHY", postHealth.overallStatus)
        } finally {
            db.close()
        }
    }

    @Test
    fun `diagnostics classifies errors safely with correlation ids and redacts secrets`() {
        val tls = OmegaDiagnostics.classifyError(SSLException("bad cert Bearer secretToken123"), "probe")
        assertEquals(OmegaErrorCategory.TLS_SECURITY, tls.category)
        assertFalse(tls.retryable)
        assertFalse(tls.adminDiagnostic.contains("secretToken123"))

        val timeout = OmegaDiagnostics.classifyError(SocketTimeoutException("timeout"), "fetch")
        assertEquals(OmegaErrorCategory.TIMEOUT, timeout.category)
        assertTrue(timeout.retryable)

        val cancelled = OmegaDiagnostics.classifyError(CancellationException("stop"), "worker")
        assertEquals(OmegaErrorCategory.CANCELLED, cancelled.category)
        assertFalse(cancelled.retryable)
    }
}
