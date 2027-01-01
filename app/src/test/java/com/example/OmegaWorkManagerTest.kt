package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.work.ListenableWorker
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.testing.TestListenableWorkerBuilder
import androidx.work.testing.WorkManagerTestInitHelper
import androidx.work.workDataOf
import com.example.data.local.ObservationSessionEntity
import com.example.data.local.OmegaDatabase
import com.example.data.local.SourceConfigEntity
import com.example.data.model.IntegrationMethod
import com.example.data.model.ObservationSessionStatus
import com.example.data.model.PlatformConnectionStatus
import com.example.data.model.VirtualCategory
import com.example.data.remote.PlatformConnectorTester
import com.example.data.security.SourceUrlValidator
import com.example.worker.OmegaConnectionCheckWorker
import com.example.worker.OmegaWorkScheduler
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
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class OmegaWorkManagerTest {

    private lateinit var context: Context

    @Before
    fun setup() {
        context = ApplicationProvider.getApplicationContext()
        WorkManagerTestInitHelper.initializeTestWorkManager(context)
    }

    @Test
    fun `scheduler prevents duplicate periodic and one-time work and cancels cleanly`() {
        val scheduler = OmegaWorkScheduler(context)
        val wm = WorkManager.getInstance(context)

        val periodicId1 = scheduler.schedulePeriodicPlatformCheck("sportybet", 30, "sess-1", true)
        val periodicId2 = scheduler.schedulePeriodicPlatformCheck("sportybet", 30, "sess-1", true)
        assertTrue(periodicId1.isNotBlank() && periodicId2.isNotBlank())

        val periodicInfos = wm.getWorkInfosForUniqueWork(OmegaWorkScheduler.periodicWorkName("sportybet")).get()
        assertEquals(1, periodicInfos.size)
        assertEquals(WorkInfo.State.ENQUEUED, periodicInfos.first().state)

        scheduler.enqueueImmediatePlatformCheck("sportybet", "sess-1", true)
        scheduler.enqueueImmediatePlatformCheck("sportybet", "sess-1", true)
        val onceInfos = wm.getWorkInfosForUniqueWork(OmegaWorkScheduler.oneTimeWorkName("sportybet")).get()
        assertEquals(1, onceInfos.size)

        scheduler.cancelPlatformWork("sportybet")
        val afterCancel = wm.getWorkInfosForUniqueWork(OmegaWorkScheduler.periodicWorkName("sportybet")).get()
        assertEquals(WorkInfo.State.CANCELLED, afterCancel.first().state)
    }

    @Test
    fun `worker cancels stale work when its observation session no longer exists`() = runBlocking {
        val db = OmegaDatabase.getInstance(context)
        val platform = db.platformDao().getById("sportybet")!!
        val markerTime = System.currentTimeMillis()
        db.platformDao().upsert(
            platform.copy(
                isEnabled = true,
                lastAttemptedObservationMs = markerTime,
                endpointUrl = "http://127.0.0.1:1/unreachable"
            )
        )

        val input = workDataOf(
            OmegaConnectionCheckWorker.KEY_PLATFORM_ID to "sportybet",
            OmegaConnectionCheckWorker.KEY_SESSION_ID to "sess-deleted-before-run",
            OmegaConnectionCheckWorker.KEY_TRIGGER_TYPE to "PERIODIC",
            OmegaConnectionCheckWorker.KEY_VERIFY_DATA to true,
            OmegaConnectionCheckWorker.KEY_UNIQUE_WORK_NAME to "omega_periodic_sportybet"
        )
        val worker = TestListenableWorkerBuilder<OmegaConnectionCheckWorker>(context)
            .setInputData(input)
            .build()

        assertEquals(ListenableWorker.Result.success(), worker.doWork())
        val after = db.platformDao().getById("sportybet")!!
        assertEquals("A stale worker must not start an unscoped connection check", markerTime, after.lastAttemptedObservationMs)
    }

    @Test
    fun `worker executes authorized data check updates active session and retries transient failures`() = runBlocking {
        val db = OmegaDatabase.getInstance(context)
        val validJson = """{"events":[{"eventId":"wk-1","homeTeam":"City Blue","awayTeam":"United Red","homeScore":3,"awayScore":0}]}"""
        val okResp = "HTTP/1.1 200 OK\r\nContent-Type: application/json\r\nContent-Length: ${validJson.length}\r\n\r\n$validJson"
        val invalidJson = """{"events":[{"eventId":"wk-invalid-1","categoryId":"not_a_virtual_category","homeTeam":"City Blue","awayTeam":"United Red","homeScore":1,"awayScore":0}]}"""
        val invalidResp = "HTTP/1.1 200 OK\r\nContent-Type: application/json\r\nContent-Length: ${invalidJson.length}\r\n\r\n$invalidJson"
        val transientResp = "HTTP/1.1 503 Service Unavailable\r\nContent-Length: 0\r\n\r\n"

        OmegaConnectionCheckWorker.connectorTesterOverride = PlatformConnectorTester(
            client = OkHttpClient.Builder()
                .connectTimeout(2, TimeUnit.SECONDS)
                .readTimeout(2, TimeUnit.SECONDS)
                .build(),
            urlValidator = SourceUrlValidator(allowLoopbackForTests = true)
        )

        try {
            withLocalHttpServer(listOf(okResp, invalidResp, transientResp, transientResp)) { url ->
                val sporty = db.platformDao().getById("sportybet")!!
                db.platformDao().upsert(
                    sporty.copy(
                        isEnabled = true,
                        integrationType = IntegrationMethod.AUTHORIZED_API.id,
                        endpointUrl = url
                    )
                )
                db.sourceConfigDao().upsert(
                    SourceConfigEntity(
                        platformId = "sportybet",
                        integrationMethod = IntegrationMethod.AUTHORIZED_API.id,
                        apiEndpointUrl = url,
                        retryLimit = 2
                    )
                )
                val sessionId = "sess-worker-test"
                db.observationSessionDao().upsert(
                    ObservationSessionEntity(
                        sessionId = sessionId,
                        platformId = "sportybet",
                        categoryId = VirtualCategory.SCHEDULED_VIRTUAL.id,
                        observationMethod = IntegrationMethod.AUTHORIZED_API.id,
                        startedAtMs = System.currentTimeMillis(),
                        sessionStatus = ObservationSessionStatus.ACTIVE.name,
                        lastActivity = "Started"
                    )
                )

                val input = workDataOf(
                    OmegaConnectionCheckWorker.KEY_PLATFORM_ID to "sportybet",
                    OmegaConnectionCheckWorker.KEY_SESSION_ID to sessionId,
                    OmegaConnectionCheckWorker.KEY_TRIGGER_TYPE to "ONE_TIME",
                    OmegaConnectionCheckWorker.KEY_VERIFY_DATA to true,
                    OmegaConnectionCheckWorker.KEY_UNIQUE_WORK_NAME to "omega_once_sportybet"
                )

                // 1. Successful verified payload run
                val successWorker = TestListenableWorkerBuilder<OmegaConnectionCheckWorker>(context)
                    .setInputData(input)
                    .build()
                val res1 = successWorker.doWork()
                assertEquals(ListenableWorker.Result.success(), res1)

                val updatedPlatform = db.platformDao().getById("sportybet")!!
                assertEquals(PlatformConnectionStatus.DATA_VERIFIED.name, updatedPlatform.connectionStatus)

                val updatedSession = db.observationSessionDao().getById(sessionId)!!
                assertEquals(1, updatedSession.checksExecuted)
                assertEquals(1, updatedSession.verifiedRetrievals)

                // 2. HTTP-valid JSON with unusable event fields must not be published
                // as DATA_VERIFIED after Phase 3 rejects the record.
                val invalidWorker = TestListenableWorkerBuilder<OmegaConnectionCheckWorker>(context)
                    .setInputData(input)
                    .build()
                assertEquals(ListenableWorker.Result.success(), invalidWorker.doWork())
                val downgradedPlatform = db.platformDao().getById("sportybet")!!
                assertEquals(PlatformConnectionStatus.HTTP_REACHABLE.name, downgradedPlatform.connectionStatus)
                val afterInvalidSession = db.observationSessionDao().getById(sessionId)!!
                assertEquals(1, afterInvalidSession.verifiedRetrievals)

                // 3. Paused session skips execution cleanly without hitting network
                db.observationSessionDao().upsert(updatedSession.copy(sessionStatus = ObservationSessionStatus.PAUSED.name))
                val pausedWorker = TestListenableWorkerBuilder<OmegaConnectionCheckWorker>(context)
                    .setInputData(input)
                    .build()
                assertEquals(ListenableWorker.Result.success(), pausedWorker.doWork())

                // 4. Re-activate session and trigger HTTP 503 -> Result.retry() when runAttemptCount < retryLimit
                db.observationSessionDao().upsert(updatedSession.copy(sessionStatus = ObservationSessionStatus.ACTIVE.name))
                val retryWorker = TestListenableWorkerBuilder<OmegaConnectionCheckWorker>(context)
                    .setInputData(input)
                    .setRunAttemptCount(0)
                    .build()
                assertEquals(ListenableWorker.Result.retry(), retryWorker.doWork())

                // 5. Exhaust retries (runAttemptCount == retryLimit) -> Result.failure()
                val failWorker = TestListenableWorkerBuilder<OmegaConnectionCheckWorker>(context)
                    .setInputData(input)
                    .setRunAttemptCount(2)
                    .build()
                assertEquals(ListenableWorker.Result.failure(), failWorker.doWork())
            }
        } finally {
            OmegaConnectionCheckWorker.connectorTesterOverride = null
        }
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
            block("http://127.0.0.1:${server.localPort}/worker-probe")
        } finally {
            server.close()
            worker.join(2000)
        }
    }
}
