package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.PlatformEntity
import com.example.data.local.SourceConfigEntity
import com.example.data.model.AuthScheme
import com.example.data.model.ImportJobStatus
import com.example.data.model.IntegrationMethod
import com.example.data.model.PlatformConnectionStatus
import com.example.data.model.VirtualCategory
import com.example.data.remote.ManualImportValidator
import com.example.data.remote.PermittedWebObservationConnector
import com.example.data.remote.PlatformConnectorTester
import com.example.data.security.OmegaCredentialVault
import com.example.data.security.SourceUrlValidator
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.InetAddress
import java.net.ServerSocket
import java.nio.charset.StandardCharsets
import java.util.concurrent.TimeUnit
import kotlin.concurrent.thread
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class PlatformConnectorTesterTest {

    private val tester = PlatformConnectorTester(
        client = OkHttpClient.Builder()
            .connectTimeout(2, TimeUnit.SECONDS)
            .readTimeout(2, TimeUnit.SECONDS)
            .followRedirects(false)
            .build(),
        urlValidator = SourceUrlValidator(allowLoopbackForTests = true)
    )

    @Test
    fun `bounded HTTP body reader rejects truncation beyond byte limit`() {
        val exactLimit = okhttp3.ResponseBody.create(null, "12345")
        assertEquals("12345", com.example.data.remote.readBoundedBodyString(exactLimit, maxBytes = 5))

        val oversized = okhttp3.ResponseBody.create(null, "123456")
        var rejected = false
        try {
            com.example.data.remote.readBoundedBodyString(oversized, maxBytes = 5)
        } catch (error: java.io.IOException) {
            rejected = error.message.orEmpty().contains("safety limit")
        }
        assertTrue("Oversized response must be rejected, not silently truncated", rejected)
    }

    @Test
    fun `blank endpoint returns NOT_CONFIGURED with false reachability and data flags`() = runBlocking {
        val outcome = tester.testEndpoint("SportyBet", "   ")
        assertEquals(PlatformConnectionStatus.NOT_CONFIGURED, outcome.status)
        assertFalse(outcome.httpReachable)
        assertFalse(outcome.dataIntegrationVerified)
    }

    @Test
    fun `unsupported scheme returns ERROR and never marks verified`() = runBlocking {
        val outcome = tester.testEndpoint("BetKing", "ftp://example.invalid/feed")
        assertEquals(PlatformConnectionStatus.ERROR, outcome.status)
        assertFalse(outcome.httpReachable)
        assertFalse(outcome.dataIntegrationVerified)
    }

    @Test
    fun `http 200 reachability probe returns HTTP_REACHABLE and never DATA_VERIFIED`() = runBlocking {
        withLocalHttpServer(listOf("HTTP/1.1 200 OK\r\nContent-Type: text/html\r\nContent-Length: 0\r\n\r\n")) { url ->
            val outcome = tester.testEndpoint("SportyBet", url)
            assertNotEquals(PlatformConnectionStatus.DATA_VERIFIED, outcome.status)
            assertEquals(PlatformConnectionStatus.HTTP_REACHABLE, outcome.status)
            assertTrue(outcome.httpReachable)
            assertFalse(outcome.dataIntegrationVerified)
            assertEquals(200, outcome.httpCode)
            assertTrue(outcome.message.contains("not yet verified", ignoreCase = true))
        }
    }

    @Test
    fun `http 405 on HEAD falls back to GET 200 and still returns HTTP_REACHABLE`() = runBlocking {
        withLocalHttpServer(
            listOf(
                "HTTP/1.1 405 Method Not Allowed\r\nContent-Length: 0\r\n\r\n",
                "HTTP/1.1 200 OK\r\nContent-Type: application/json\r\nContent-Length: 2\r\n\r\n{}"
            )
        ) { url ->
            val outcome = tester.testEndpoint("Bet9ja", url)
            assertEquals(PlatformConnectionStatus.HTTP_REACHABLE, outcome.status)
            assertTrue(outcome.httpReachable)
            assertFalse(outcome.dataIntegrationVerified)
            assertEquals(200, outcome.httpCode)
        }
    }

    @Test
    fun `permitted web HEAD fallback preserves authentication and temporary failure statuses`() = runBlocking {
        val platform = PlatformEntity(
            "web_fallback",
            "Example",
            PlatformConnectionStatus.DISCONNECTED.name,
            IntegrationMethod.PERMITTED_WEB_OBSERVATION.id
        )
        val config = SourceConfigEntity(
            platformId = "web_fallback",
            integrationMethod = IntegrationMethod.PERMITTED_WEB_OBSERVATION.id,
            websiteUrl = "http://127.0.0.1/",
            allowWebObservation = true
        )

        withLocalHttpServer(
            listOf(
                "HTTP/1.1 405 Method Not Allowed\r\nContent-Length: 0\r\n\r\n",
                "HTTP/1.1 401 Unauthorized\r\nContent-Length: 0\r\n\r\n"
            )
        ) { url ->
            val outcome = tester.executeAcquisitionCheck(
                platform,
                config.copy(websiteUrl = url),
                verifyData = true,
                authHeader = null,
                previousContentHash = null
            )
            assertEquals(PlatformConnectionStatus.AUTHENTICATION_REQUIRED, outcome.resultingStatus)
            assertEquals(401, outcome.httpCode)
            assertTrue(outcome.websiteReachable)
            assertFalse(outcome.relevantDataRetrieved)
        }

        withLocalHttpServer(
            listOf(
                "HTTP/1.1 405 Method Not Allowed\r\nContent-Length: 0\r\n\r\n",
                "HTTP/1.1 429 Too Many Requests\r\nContent-Length: 0\r\n\r\n"
            )
        ) { url ->
            val outcome = tester.executeAcquisitionCheck(
                platform,
                config.copy(websiteUrl = url),
                verifyData = true,
                authHeader = null,
                previousContentHash = null
            )
            assertEquals(PlatformConnectionStatus.TEMPORARILY_UNAVAILABLE, outcome.resultingStatus)
            assertEquals(429, outcome.httpCode)
        }
    }

    @Test
    fun `http 401 returns AUTHENTICATION_REQUIRED`() = runBlocking {
        withLocalHttpServer(listOf("HTTP/1.1 401 Unauthorized\r\nContent-Length: 0\r\n\r\n")) { url ->
            val outcome = tester.testEndpoint("MSport", url)
            assertEquals(PlatformConnectionStatus.AUTHENTICATION_REQUIRED, outcome.status)
            assertTrue(outcome.httpReachable)
            assertFalse(outcome.dataIntegrationVerified)
        }
    }

    @Test
    fun `http 403 returns ACCESS_RESTRICTED`() = runBlocking {
        withLocalHttpServer(listOf("HTTP/1.1 403 Forbidden\r\nContent-Length: 0\r\n\r\n")) { url ->
            val outcome = tester.testEndpoint("BetKing", url)
            assertEquals(PlatformConnectionStatus.ACCESS_RESTRICTED, outcome.status)
            assertTrue(outcome.httpReachable)
            assertFalse(outcome.dataIntegrationVerified)
        }
    }

    @Test
    fun `http 503 returns TEMPORARILY_UNAVAILABLE`() = runBlocking {
        withLocalHttpServer(listOf("HTTP/1.1 503 Service Unavailable\r\nContent-Length: 0\r\n\r\n")) { url ->
            val outcome = tester.testEndpoint("SportyBet", url)
            assertEquals(PlatformConnectionStatus.TEMPORARILY_UNAVAILABLE, outcome.status)
            assertTrue(outcome.httpReachable)
            assertFalse(outcome.dataIntegrationVerified)
        }
    }

    @Test
    fun `authorized api returns DATA_VERIFIED only when valid virtual football JSON is returned`() = runBlocking {
        val validJson = """{"events":[{"eventId":"vf-101","homeTeam":"London Blue","awayTeam":"Manchester Red","homeScore":2,"awayScore":1}]}"""
        val response = "HTTP/1.1 200 OK\r\nContent-Type: application/json\r\nContent-Length: ${validJson.length}\r\n\r\n$validJson"

        withLocalHttpServer(listOf(response)) { url ->
            val platform = PlatformEntity("sportybet", "SportyBet", PlatformConnectionStatus.DISCONNECTED.name, IntegrationMethod.AUTHORIZED_API.id, endpointUrl = url)
            val config = SourceConfigEntity(
                platformId = "sportybet",
                integrationMethod = IntegrationMethod.AUTHORIZED_API.id,
                apiEndpointUrl = url,
                authScheme = AuthScheme.BEARER_TOKEN.id
            )
            val res = tester.executeAcquisitionCheck(
                platform = platform,
                config = config,
                verifyData = true,
                authHeader = "Authorization" to "Bearer secret-token",
                previousContentHash = null
            )
            assertEquals(PlatformConnectionStatus.DATA_VERIFIED, res.resultingStatus)
            assertTrue(res.endpointReachable)
            assertTrue(res.authSucceeded)
            assertTrue(res.relevantDataRetrieved)
            assertTrue(res.validationPassed)
            assertEquals(1, res.extractedItemCount)
            assertNotNull(res.contentHash)
        }
    }

    @Test
    fun `authorized api returns HTTP_REACHABLE instead of DATA_VERIFIED when body is HTML or empty json`() = runBlocking {
        val htmlBody = "<html><body><h1>Bookmaker Lobby</h1></body></html>"
        val emptyJson = """{"events":[]}"""
        val r1 = "HTTP/1.1 200 OK\r\nContent-Type: text/html\r\nContent-Length: ${htmlBody.length}\r\n\r\n$htmlBody"
        val r2 = "HTTP/1.1 200 OK\r\nContent-Type: application/json\r\nContent-Length: ${emptyJson.length}\r\n\r\n$emptyJson"

        withLocalHttpServer(listOf(r1, r2)) { url ->
            val platform = PlatformEntity("bet9ja", "Bet9ja", PlatformConnectionStatus.DISCONNECTED.name, IntegrationMethod.AUTHORIZED_API.id, endpointUrl = url)
            val config = SourceConfigEntity(
                platformId = "bet9ja",
                integrationMethod = IntegrationMethod.AUTHORIZED_API.id,
                apiEndpointUrl = url
            )

            val htmlOutcome = tester.executeAcquisitionCheck(platform, config, verifyData = true, authHeader = null, previousContentHash = null)
            assertEquals(PlatformConnectionStatus.HTTP_REACHABLE, htmlOutcome.resultingStatus)
            assertFalse(htmlOutcome.validationPassed)

            val emptyOutcome = tester.executeAcquisitionCheck(platform, config, verifyData = true, authHeader = null, previousContentHash = null)
            assertEquals(PlatformConnectionStatus.HTTP_REACHABLE, emptyOutcome.resultingStatus)
            assertFalse(emptyOutcome.validationPassed)
        }
    }

    @Test
    fun `authorized api enforces missing vault auth credentials and rate limit budget`() = runBlocking {
        val platform = PlatformEntity("betking_rl", "BetKing", PlatformConnectionStatus.DISCONNECTED.name, IntegrationMethod.AUTHORIZED_API.id)
        val authConfig = SourceConfigEntity(
            platformId = "betking_rl",
            integrationMethod = IntegrationMethod.AUTHORIZED_API.id,
            apiEndpointUrl = "https://api.example.com/virtual",
            authScheme = AuthScheme.BEARER_TOKEN.id,
            rateLimitRpm = 1
        )
        val missingAuth = tester.executeAcquisitionCheck(platform, authConfig, verifyData = true, authHeader = null, previousContentHash = null)
        assertEquals(PlatformConnectionStatus.AUTHENTICATION_REQUIRED, missingAuth.resultingStatus)

        val limitedConfig = authConfig.copy(authScheme = AuthScheme.NONE.id, rateLimitRpm = 1)
        // First request hits 429 from local server; second immediate request triggers client rate-limit budget
        withLocalHttpServer(listOf("HTTP/1.1 429 Too Many Requests\r\nRetry-After: 30\r\nContent-Length: 0\r\n\r\n")) { url ->
            val first = tester.executeAcquisitionCheck(platform, limitedConfig.copy(apiEndpointUrl = url), verifyData = true, authHeader = null, previousContentHash = null)
            assertEquals(PlatformConnectionStatus.TEMPORARILY_UNAVAILABLE, first.resultingStatus)
            assertEquals(429, first.httpCode)
            assertEquals(30L, first.retryAfterSeconds)

            val second = tester.executeAcquisitionCheck(platform, limitedConfig.copy(apiEndpointUrl = url), verifyData = true, authHeader = null, previousContentHash = null)
            assertEquals(PlatformConnectionStatus.TEMPORARILY_UNAVAILABLE, second.resultingStatus)
            assertEquals("Client-side rate limit guard triggered", second.failureReason)
        }
    }

    @Test
    fun `explicit virtual event data attributes are extracted without guessing ordinary fixtures`() {
        val html = """
            <html><body>
              <article data-omega-virtual-event="true"
                data-event-id="vf-2026-01"
                data-home-team="London Blue"
                data-away-team="Manchester Red"
                data-start-time="2026-12-31T18:00:00Z"
                data-home-score="2"
                data-away-score="1"></article>
            </body></html>
        """.trimIndent()
        val result = PermittedWebObservationConnector().evaluatePermittedHtml(
            platformName = "Example",
            httpCode = 200,
            latencyMs = 12,
            html = html,
            previousContentHash = null,
            sourceUrl = "https://example.org/virtual"
        )
        assertEquals(PlatformConnectionStatus.DATA_VERIFIED, result.resultingStatus)
        assertEquals(1, result.extractedItemCount)
        assertTrue(result.rawPayload.orEmpty().contains("London Blue"))
        assertTrue(result.rawPayload.orEmpty().contains("Manchester Red"))
        assertTrue(result.rawPayload.orEmpty().contains("2026-12-31T18:00:00Z"))
    }

    @Test
    fun `generic real-world SportsEvent metadata is not marked as virtual data`() {
        val html = """
            <script type="application/ld+json">
            {"@type":"SportsEvent","name":"Madrid vs Munich","homeTeam":"Madrid","awayTeam":"Munich"}
            </script>
        """.trimIndent()
        val result = PermittedWebObservationConnector().evaluatePermittedHtml(
            platformName = "Example",
            httpCode = 200,
            latencyMs = 10,
            html = html,
            previousContentHash = null,
            sourceUrl = "https://example.org/events"
        )
        assertEquals(PlatformConnectionStatus.HTTP_REACHABLE, result.resultingStatus)
        assertFalse(result.relevantDataRetrieved)
        assertEquals(0, result.extractedItemCount)
    }

    @Test
    fun `virtual JSON-LD requires two distinct identifiable teams and deduplication preserves separate no-kickoff events`() {
        val html = """
            <script type="application/ld+json">
            [
              {
                "@type":"SportsEvent",
                "identifier":"virtual-1",
                "name":"Virtual Football: Madrid White vs Munich Red",
                "eventType":"virtual football"
              },
              {
                "@type":"SportsEvent",
                "identifier":"virtual-2",
                "name":"Virtual Football: Madrid White vs Munich Red",
                "eventType":"virtual football"
              },
              {
                "@type":"SportsEvent",
                "name":"Virtual Football:  vs ",
                "eventType":"virtual football",
                "homeTeam":"",
                "awayTeam":""
              },
              {
                "@type":"SportsEvent",
                "name":"Virtual Football: Madrid White vs Madrid White",
                "eventType":"virtual football",
                "homeTeam":"Madrid White",
                "awayTeam":"Madrid White"
              }
            ]
            </script>
        """.trimIndent()
        val result = PermittedWebObservationConnector().evaluatePermittedHtml(
            platformName = "Example",
            httpCode = 200,
            latencyMs = 9,
            html = html,
            previousContentHash = null,
            sourceUrl = "https://example.org/virtual"
        )
        assertEquals(PlatformConnectionStatus.DATA_VERIFIED, result.resultingStatus)
        assertEquals("Only two valid distinct events should survive extraction", 2, result.extractedItemCount)
        assertTrue(result.rawPayload.orEmpty().contains("virtual-1"))
        assertTrue(result.rawPayload.orEmpty().contains("virtual-2"))
    }

    @Test
    fun `permitted web connector extracts SportsEvent JSON-LD, hashes content, and respects CAPTCHA`() = runBlocking {
        val jsonLdHtml = """
            <html><head><script type="application/ld+json">
            {"@type":"SportsEvent","name":"Virtual Football: Madrid White vs Munich Red","eventType":"virtual football","homeTeam":"Madrid White","awayTeam":"Munich Red"}
            </script></head><body>Virtual Match</body></html>
        """.trimIndent()
        val captchaHtml = """<html><body><div id="cf-chl-widget">Please verify captcha challenge-platform</div></body></html>"""
        val spaHtml = """<html><body><div id="root"></div></body></html>"""

        val r1 = "HTTP/1.1 200 OK\r\nContent-Type: text/html\r\nContent-Length: ${jsonLdHtml.length}\r\n\r\n$jsonLdHtml"
        val r2 = "HTTP/1.1 200 OK\r\nContent-Type: text/html\r\nContent-Length: ${spaHtml.length}\r\n\r\n$spaHtml"
        val r3 = "HTTP/1.1 200 OK\r\nContent-Type: text/html\r\nContent-Length: ${captchaHtml.length}\r\n\r\n$captchaHtml"

        withLocalHttpServer(listOf(r1, r2, r3)) { url ->
            val platform = PlatformEntity("msport_web", "MSport", PlatformConnectionStatus.DISCONNECTED.name, IntegrationMethod.PERMITTED_WEB_OBSERVATION.id)
            val cfg = SourceConfigEntity(
                platformId = "msport_web",
                integrationMethod = IntegrationMethod.PERMITTED_WEB_OBSERVATION.id,
                websiteUrl = url,
                allowWebObservation = true
            )

            val verified = tester.executeAcquisitionCheck(platform, cfg, verifyData = true, authHeader = null, previousContentHash = null)
            assertEquals(PlatformConnectionStatus.DATA_VERIFIED, verified.resultingStatus)
            assertEquals(1, verified.extractedItemCount)
            assertTrue(verified.websiteReachable)
            assertFalse(verified.endpointReachable)
            assertFalse(verified.authSucceeded)
            assertNotNull(verified.contentHash)

            val spa = tester.executeAcquisitionCheck(platform, cfg, verifyData = true, authHeader = null, previousContentHash = verified.contentHash)
            assertEquals(PlatformConnectionStatus.HTTP_REACHABLE, spa.resultingStatus)
            assertTrue(spa.sourceChanged)
            assertFalse(spa.validationPassed)

            val blocked = tester.executeAcquisitionCheck(platform, cfg, verifyData = true, authHeader = null, previousContentHash = null)
            assertEquals(PlatformConnectionStatus.ACCESS_RESTRICTED, blocked.resultingStatus)
            assertTrue(blocked.failureReason?.contains("CAPTCHA", ignoreCase = true) == true)
        }
    }

    @Test
    fun `strict SourceUrlValidator rejects SSRF, private IPs, embedded credentials, and non-HTTP schemes`() {
        val strict = SourceUrlValidator(allowLoopbackForTests = false)
        assertFalse(strict.validateRequired("http://127.0.0.1:8080/feed").isValid)
        assertFalse(strict.validateRequired("http://169.254.169.254/latest/meta-data").isValid)
        assertFalse(strict.validateRequired("http://10.0.0.1/internal").isValid)
        assertFalse(strict.validateRequired("https://user:pass@api.example.com/feed").isValid)
        assertFalse(strict.validateRequired("ftp://files.example.com/feed.csv").isValid)
        assertTrue(strict.validateRequired("https://api.example.com/virtual/events").isValid)
    }

    @Test
    fun `OmegaCredentialVault encrypts, builds headers across instances, clears, and redacts logs`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val vault1 = OmegaCredentialVault.forTests(context)
        vault1.storeSecret("cred_sportybet", "super-secret-omega-token")
        assertTrue(vault1.hasSecret("cred_sportybet"))

        val vault2 = OmegaCredentialVault.forTests(context)
        val bearer = vault2.buildAuthHeader("cred_sportybet", AuthScheme.BEARER_TOKEN, "")
        assertEquals("Authorization" to "Bearer super-secret-omega-token", bearer)

        val apiKey = vault2.buildAuthHeader("cred_sportybet", AuthScheme.API_KEY_HEADER, "X-Omega-Key")
        assertEquals("X-Omega-Key" to "super-secret-omega-token", apiKey)

        vault2.clearSecret("cred_sportybet")
        assertFalse(vault1.hasSecret("cred_sportybet"))
        assertNull(vault1.buildAuthHeader("cred_sportybet", AuthScheme.BEARER_TOKEN, ""))

        val redacted = OmegaCredentialVault.redactForLogs("Failed auth Bearer abc.def.ghi and api_key=xyz123")
        assertFalse(redacted.contains("abc.def.ghi"))
        assertFalse(redacted.contains("xyz123"))
        assertTrue(redacted.contains("[REDACTED]"))
    }

    @Test
    fun `ManualImportValidator validates CSV and JSON, skips intra-file duplicates, and flags duplicate SHA256 files`() {
        val csv = """
            source_event_id,category_id,home_team,away_team,home_score,away_score,event_status,observed_at
            sp-1,scheduled_virtual,London Blue,Manchester Red,2,1,COMPLETED,2026-12-30T10:00:00Z
            sp-1,scheduled_virtual,London Blue,Manchester Red,2,1,COMPLETED,2026-12-30T10:00:00Z
            sp-2,instant_virtual,Arsenal V,Arsenal V,1,0,COMPLETED,2026-12-30T10:05:00Z
        """.trimIndent()

        val preview = ManualImportValidator.validateAndPreview(
            format = "CSV",
            sourceLabel = "sample.csv",
            rawContent = csv,
            defaultCategoryId = VirtualCategory.SCHEDULED_VIRTUAL.id,
            alreadyImportedSameHash = false
        )
        assertEquals(ImportJobStatus.PARTIAL, preview.status)
        assertEquals(3, preview.totalRows)
        assertEquals(1, preview.validRows.size)
        assertEquals(1, preview.duplicateRowCount)
        assertTrue(preview.errors.any { it.contains("identical", ignoreCase = true) })

        val dupFile = ManualImportValidator.validateAndPreview(
            format = "JSON",
            sourceLabel = "clean.json",
            rawContent = """[{"eventId":"j-1","homeTeam":"Madrid","awayTeam":"Barcelona","homeScore":3,"awayScore":2}]""",
            defaultCategoryId = VirtualCategory.E_FOOTBALL.id,
            alreadyImportedSameHash = true
        )
        assertEquals(ImportJobStatus.FAILED, dupFile.status)
        assertTrue(dupFile.duplicateFileMatched)
    }

    private suspend fun withLocalHttpServer(responses: List<String>, block: suspend (String) -> Unit) {
        val server = ServerSocket(0, 5, InetAddress.getByName("127.0.0.1"))
        val worker = thread(start = true) {
            responses.forEach { rawResponse ->
                try {
                    server.accept().use { socket ->
                        val reader = BufferedReader(InputStreamReader(socket.getInputStream(), StandardCharsets.US_ASCII))
                        while (true) {
                            val line = reader.readLine() ?: break
                            if (line.isEmpty()) break
                        }
                        socket.getOutputStream().write(rawResponse.toByteArray(StandardCharsets.US_ASCII))
                        socket.getOutputStream().flush()
                    }
                } catch (_: Exception) {
                }
            }
        }
        try {
            block("http://127.0.0.1:${server.localPort}/probe")
        } finally {
            server.close()
            worker.join(2000)
        }
    }
}
