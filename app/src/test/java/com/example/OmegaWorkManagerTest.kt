package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.work.ListenableWorker
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.testing.TestListenableWorkerBuilder
import androidx.work.testing.WorkManagerTestInitHelper
import androidx.work.workDataOf
import com.example.data.local.AcquisitionTaskHistoryEntity
import com.example.data.local.ObservationSessionEntity
import com.example.data.local.OmegaDatabase
import com.example.data.local.SourceConfigEntity
import com.example.data.model.AcquisitionTaskStatus
import com.example.data.model.IntegrationMethod
import com.example.data.model.ObservationSessionStatus
import com.example.data.model.PlatformConnectionStatus
import com.example.data.model.VirtualCategory
import com.example.data.remote.PlatformConnectorTester
import com.example.data.security.SourceUrlValidator
import com.example.worker.OmegaConnectionCheckWorker
import com.example.worker.OmegaWorkScheduler
import com.example.worker.OmegaTaskHistoryRecoveryWorker
import com.example.worker.reconcilePendingAcquisitionTasks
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
import org.junit.BeforeClass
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
        OmegaDatabase.resetForTests(context)
    }

    companion object {
        @JvmStatic
        @BeforeClass
        fun initializeWorkManagerOnce() {
            WorkManagerTestInitHelper.initializeTestWorkManager(
                ApplicationProvider.getApplicationContext()
            )
        }
    }

    @Test
    fun `pending task history row is reused for retries and completed periodic runs start a new row`() = runBlocking {
        val db = OmegaDatabase.getInstance(context)
        val dao = db.acquisitionTaskHistoryDao()
        val workId = "periodic-work-request-test"
        val first = AcquisitionTaskHistoryEntity(
            taskId = "task-periodic-first",
            workRequestId = workId,
            uniqueWorkName = "omega_periodic_sportybet",
            platformId = "sportybet",
            sessionId = "session-history-test",
            triggerType = "PERIODIC",
            taskStatus = AcquisitionTaskStatus.ENQUEUED.name,
            attemptCount = 0,
            executionSummary = "Enqueued",
            scheduledAtMs = 100L
        )
        dao.upsert(first)

        val pending = dao.getPendingForWorkRequest(workId)
        assertEquals(first.taskId, pending?.taskId)
        dao.upsert(
            pending!!.copy(
                taskStatus = AcquisitionTaskStatus.RETRY_SCHEDULED.name,
                attemptCount = 1,
                executionSummary = "Retry scheduled",
                scheduledAtMs = 100L,
                completedAtMs = null
            )
        )

        val retryRow = dao.getPendingForWorkRequest(workId)
        assertEquals(first.taskId, retryRow?.taskId)
        assertEquals(1, retryRow?.attemptCount)
        assertEquals("Retry must preserve the original scheduling timestamp.", 100L, retryRow?.scheduledAtMs)
        assertEquals(1, dao.getForWorkRequest(workId).size)

        dao.upsert(
            retryRow!!.copy(
                taskStatus = AcquisitionTaskStatus.SUCCEEDED.name,
                completedAtMs = 200L
            )
        )
        assertEquals(null, dao.getPendingForWorkRequest(workId))

        val nextPeriodicExecution = first.copy(
            taskId = "task-periodic-second",
            taskStatus = AcquisitionTaskStatus.RUNNING.name,
            attemptCount = 1,
            executionSummary = "Next periodic execution",
            scheduledAtMs = 300L
        )
        dao.upsert(nextPeriodicExecution)
        assertEquals(nextPeriodicExecution.taskId, dao.getPendingForWorkRequest(workId)?.taskId)
        assertEquals(2, dao.getForWorkRequest(workId).size)
    }

    @Test
    fun `task history reconciliation preserves active work and closes cancelled orphan rows`() = runBlocking {
        val db = OmegaDatabase.getInstance(context)
        val wm = WorkManager.getInstance(context)
        val request = OneTimeWorkRequestBuilder<OmegaConnectionCheckWorker>()
            .setInitialDelay(1, TimeUnit.DAYS)
            .build()
        wm.enqueue(request).result.get()

        val dao = db.acquisitionTaskHistoryDao()
        val task = AcquisitionTaskHistoryEntity(
            taskId = "task-reconcile-cancelled",
            workRequestId = request.id.toString(),
            uniqueWorkName = "omega_once_reconcile_test",
            platformId = "sportybet",
            triggerType = "ONE_TIME",
            taskStatus = AcquisitionTaskStatus.RUNNING.name,
            attemptCount = 1,
            executionSummary = "Worker process stopped unexpectedly.",
            scheduledAtMs = 100L
        )
        dao.upsert(task)
        val legacyDuplicate = task.copy(
            taskId = "task-reconcile-legacy-duplicate",
            taskStatus = AcquisitionTaskStatus.RETRY_SCHEDULED.name,
            scheduledAtMs = 50L,
            executionSummary = "Legacy duplicate retry row."
        )
        dao.upsert(legacyDuplicate)

        assertEquals(2, reconcilePendingAcquisitionTasks(db, wm, 200L))
        val rowsAfterFirstRecovery = dao.getForWorkRequest(request.id.toString())
        assertEquals(2, rowsAfterFirstRecovery.size)
        val enqueued = rowsAfterFirstRecovery.single { it.taskId == task.taskId }
        assertEquals("Active ENQUEUED work must remain pending.", null, enqueued.completedAtMs)
        assertEquals(AcquisitionTaskStatus.ENQUEUED.name, enqueued.taskStatus)
        val duplicate = rowsAfterFirstRecovery.single { it.taskId == legacyDuplicate.taskId }
        assertEquals(AcquisitionTaskStatus.CANCELLED.name, duplicate.taskStatus)
        assertEquals(200L, duplicate.completedAtMs)

        // Repeating recovery without a WorkManager state change is idempotent.
        assertEquals(0, reconcilePendingAcquisitionTasks(db, wm, 250L))

        wm.cancelWorkById(request.id).result.get()
        assertEquals(1, reconcilePendingAcquisitionTasks(db, wm, 300L))
        val recoveredRows = dao.getForWorkRequest(request.id.toString())
        assertEquals("Recovery must retain the superseded duplicate as immutable history.", 2, recoveredRows.size)
        val recovered = recoveredRows.single { it.taskId == task.taskId }
        assertEquals(AcquisitionTaskStatus.CANCELLED.name, recovered.taskStatus)
        assertEquals(300L, recovered.completedAtMs)
        assertEquals(null, dao.getPendingForWorkRequest(request.id.toString()))
        assertEquals(0, reconcilePendingAcquisitionTasks(db, wm, 400L))
    }

    @Test
    fun `missing WorkManager history is preserved for manual inspection`() = runBlocking {
        val db = OmegaDatabase.getInstance(context)
        val dao = db.acquisitionTaskHistoryDao()
        val orphan = AcquisitionTaskHistoryEntity(
            taskId = "task-pruned-work-info",
            workRequestId = java.util.UUID.randomUUID().toString(),
            uniqueWorkName = "omega_once_pruned",
            platformId = "sportybet",
            triggerType = "ONE_TIME",
            taskStatus = AcquisitionTaskStatus.RUNNING.name,
            attemptCount = 1,
            executionSummary = "Awaiting recovery.",
            scheduledAtMs = 100L
        )
        dao.upsert(orphan)

        assertEquals(0, reconcilePendingAcquisitionTasks(db, WorkManager.getInstance(context), 500L))
        val preserved = dao.getForWorkRequest(orphan.workRequestId).single()
        assertEquals(AcquisitionTaskStatus.RUNNING.name, preserved.taskStatus)
        assertEquals(null, preserved.completedAtMs)
    }

    @Test
    fun `scheduler prevents duplicate periodic and one-time work and cancels cleanly`() = runBlocking {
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
    fun `startup recovery worker reconciles cancelled WorkManager task history`() = runBlocking {
        val db = OmegaDatabase.getInstance(context)
        val wm = WorkManager.getInstance(context)
        val request = OneTimeWorkRequestBuilder<OmegaConnectionCheckWorker>()
            .setInitialDelay(1, TimeUnit.DAYS)
            .build()
        wm.enqueue(request).result.get()
        db.acquisitionTaskHistoryDao().upsert(
            AcquisitionTaskHistoryEntity(
                taskId = "task-startup-recovery",
                workRequestId = request.id.toString(),
                uniqueWorkName = "omega_once_startup_recovery",
                platformId = "sportybet",
                triggerType = "ONE_TIME",
                taskStatus = AcquisitionTaskStatus.RUNNING.name,
                attemptCount = 1,
                executionSummary = "Unfinished before app restart.",
                scheduledAtMs = 100L
            )
        )
        wm.cancelWorkById(request.id).result.get()

        val recovery = TestListenableWorkerBuilder<OmegaTaskHistoryRecoveryWorker>(context).build()
        assertEquals(ListenableWorker.Result.success(), recovery.doWork())
        val recovered = db.acquisitionTaskHistoryDao().getForWorkRequest(request.id.toString()).single()
        assertEquals(AcquisitionTaskStatus.CANCELLED.name, recovered.taskStatus)
        assertTrue(recovered.completedAtMs != null)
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
    fun `worker rolls back event and status writes when post-acquisition audit persistence fails`() = runBlocking {
        val db = OmegaDatabase.getInstance(context)
        val platform = db.platformDao().getById("sportybet")!!
        val originalStatus = platform.connectionStatus
        val originalLastAttempt = platform.lastAttemptedObservationMs
        val beforeCursor = db.openHelper.readableDatabase.query(
            "SELECT COUNT(*) FROM connection_test_history WHERE platform_id = 'sportybet'"
        )
        val beforeConnectionRows = beforeCursor.use { if (it.moveToFirst()) it.getInt(0) else -1 }
        val payload = """{"events":[{"eventId":"atomic-worker-1","homeTeam":"City Blue","awayTeam":"United Red","homeScore":2,"awayScore":1}]}"""
        val response = "HTTP/1.1 200 OK\r\nContent-Type: application/json\r\nContent-Length: ${payload.length}\r\n\r\n$payload"

        OmegaConnectionCheckWorker.connectorTesterOverride = PlatformConnectorTester(
            client = OkHttpClient.Builder()
                .connectTimeout(2, TimeUnit.SECONDS)
                .readTimeout(2, TimeUnit.SECONDS)
                .build(),
            urlValidator = SourceUrlValidator(allowLoopbackForTests = true)
        )

        try {
            withLocalHttpServer(listOf(response)) { url ->
                db.platformDao().upsert(
                    platform.copy(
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
                        retryLimit = 0
                    )
                )
                val sessionId = "sess-atomic-worker-test"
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

                db.openHelper.writableDatabase.execSQL(
                    "CREATE TRIGGER fail_worker_activity BEFORE INSERT ON system_activities " +
                        "BEGIN SELECT RAISE(ABORT, 'forced worker audit persistence failure'); END"
                )

                val worker = TestListenableWorkerBuilder<OmegaConnectionCheckWorker>(context)
                    .setInputData(
                        workDataOf(
                            OmegaConnectionCheckWorker.KEY_PLATFORM_ID to "sportybet",
                            OmegaConnectionCheckWorker.KEY_SESSION_ID to sessionId,
                            OmegaConnectionCheckWorker.KEY_TRIGGER_TYPE to "ONE_TIME",
                            OmegaConnectionCheckWorker.KEY_VERIFY_DATA to true,
                            OmegaConnectionCheckWorker.KEY_UNIQUE_WORK_NAME to "omega_once_atomic_test"
                        )
                    )
                    .build()

                var failed = false
                try {
                    worker.doWork()
                } catch (expected: Exception) {
                    failed = expected.message.orEmpty().contains("forced worker audit persistence failure") ||
                        expected.cause?.message.orEmpty().contains("forced worker audit persistence failure")
                }
                assertEquals("Injected audit write failure must escape the worker.", true, failed)

                val cursor = db.openHelper.readableDatabase.query(
                    "SELECT COUNT(*) FROM connection_test_history WHERE platform_id = 'sportybet'"
                )
                val connectionRows = cursor.use { if (it.moveToFirst()) it.getInt(0) else -1 }
                assertEquals("Connection history must roll back with the failed transaction.", beforeConnectionRows, connectionRows)

                val normalizedCursor = db.openHelper.readableDatabase.query(
                    "SELECT COUNT(*) FROM normalized_events WHERE source_event_id = 'atomic-worker-1'"
                )
                val normalizedRows = normalizedCursor.use { if (it.moveToFirst()) it.getInt(0) else -1 }
                assertEquals("Phase 3 event writes must roll back with the worker outcome.", 0, normalizedRows)

                val afterPlatform = db.platformDao().getById("sportybet")!!
                assertEquals(originalStatus, afterPlatform.connectionStatus)
                assertEquals(originalLastAttempt, afterPlatform.lastAttemptedObservationMs)

                val afterSession = db.observationSessionDao().getById(sessionId)!!
                assertEquals(0, afterSession.checksExecuted)
                assertEquals(0, afterSession.verifiedRetrievals)
            }
        } finally {
            db.openHelper.writableDatabase.execSQL("DROP TRIGGER IF EXISTS fail_worker_activity")
            OmegaConnectionCheckWorker.connectorTesterOverride = null
        }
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
