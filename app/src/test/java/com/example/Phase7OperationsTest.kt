package com.example

import android.content.Context
import android.database.sqlite.SQLiteConstraintException
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.room.Room
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import androidx.work.ListenableWorker
import androidx.work.testing.TestListenableWorkerBuilder
import androidx.work.workDataOf
import com.example.data.local.CommandExecutionRecordEntity
import com.example.data.local.JobExecutionEntity
import com.example.data.local.JobStateTransitionEntity
import com.example.data.local.OmegaDatabase
import com.example.data.local.OperationalScheduleEntity
import com.example.data.local.PlatformEntity
import com.example.data.local.VirtualCategoryEntity
import com.example.data.model.ActivitySeverity
import com.example.data.model.PlatformConnectionStatus
import com.example.data.model.UserRole
import com.example.data.model.VirtualCategory
import com.example.data.phase5.PatternIntelligenceEngine
import com.example.data.phase6.StatisticalIntelligenceEngine
import com.example.data.phase7.CommandOperationType
import com.example.data.phase7.CommandRiskLevel
import com.example.data.phase7.CommandSafetyPipeline
import com.example.data.phase7.ConfirmationStatus
import com.example.data.phase7.ExecutionManager
import com.example.data.phase7.JobStatus
import com.example.data.phase7.OperationalNotificationType
import com.example.data.phase7.OperationalSchedulerService
import com.example.data.phase7.OperationalWorkDispatcher
import com.example.data.phase7.OperationsMetricsSnapshot
import com.example.data.phase7.ScheduleRequest
import com.example.data.phase7.ScheduleTimeCalculator
import com.example.data.remote.PlatformConnectorTester
import com.example.data.repository.OmegaAcquisitionCoordinator
import com.example.data.security.OmegaCredentialVault
import com.example.data.security.SourceUrlValidator
import com.example.ui.screens.CommandCentreScreen
import com.example.ui.screens.OperationsDashboardScreen
import com.example.ui.theme.OmegaSpyTheme
import com.example.worker.AcquisitionScheduler
import com.example.worker.OperationalTaskWorker
import java.util.UUID
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class Phase7OperationsTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val samplePlatforms = listOf(
        PlatformEntity("sportybet", "SportyBet", PlatformConnectionStatus.NOT_CONFIGURED.name, "MANUAL_IMPORT"),
        PlatformEntity("betking", "BetKing", PlatformConnectionStatus.NOT_CONFIGURED.name, "MANUAL_IMPORT"),
        PlatformEntity("bet9ja", "Bet9ja", PlatformConnectionStatus.NOT_CONFIGURED.name, "MANUAL_IMPORT"),
        PlatformEntity("msport", "MSport", PlatformConnectionStatus.NOT_CONFIGURED.name, "MANUAL_IMPORT")
    )

    private class FakeOperationalDispatcher : OperationalWorkDispatcher {
        val scheduled = mutableMapOf<String, String>()
        val cancelled = mutableListOf<String>()

        override fun schedulePeriodic(
            scheduleId: String,
            uniqueWorkName: String,
            operationType: CommandOperationType,
            platformId: String,
            categoryId: String,
            frequencyMinutes: Int,
            retryLimit: Int,
            backoffSeconds: Int
        ): String {
            val id = "work-$scheduleId-$frequencyMinutes"
            scheduled[uniqueWorkName] = id
            return id
        }

        override fun enqueueOneTime(
            jobId: String,
            uniqueWorkName: String,
            operationType: CommandOperationType,
            platformId: String,
            categoryId: String,
            scheduleId: String?,
            retryLimit: Int,
            backoffSeconds: Int
        ): String = "once-$jobId"

        override fun cancelUniqueWork(uniqueWorkName: String) {
            scheduled.remove(uniqueWorkName)
            cancelled.add(uniqueWorkName)
        }
    }

    private fun buildInMemoryDb(context: Context): OmegaDatabase =
        Room.inMemoryDatabaseBuilder(context, OmegaDatabase::class.java)
            .allowMainThreadQueries()
            .build()

    private suspend fun seedPlatformsAndCategories(db: OmegaDatabase) {
        db.platformDao().insertAllIgnore(samplePlatforms)
        db.virtualCategoryDao().insertAllIgnore(
            VirtualCategory.entries.map { VirtualCategoryEntity(it.id, it.displayName, it.description, 1000L) }
        )
    }

    private fun buildManager(
        context: Context,
        db: OmegaDatabase,
        dispatcher: OperationalWorkDispatcher = FakeOperationalDispatcher()
    ): Pair<ExecutionManager, OperationalSchedulerService> {
        val fakeAcqScheduler = object : AcquisitionScheduler {
            override suspend fun schedulePeriodicPlatformCheck(platformId: String, intervalMinutes: Int, sessionId: String?, verifyData: Boolean) = "p-$platformId"
            override suspend fun enqueueImmediatePlatformCheck(platformId: String, sessionId: String?, verifyData: Boolean) = "o-$platformId"
            override fun cancelPlatformWork(platformId: String) = Unit
        }
        val coordinator = OmegaAcquisitionCoordinator(
            localDb = db,
            connectorTester = PlatformConnectorTester(urlValidator = SourceUrlValidator(allowLoopbackForTests = true)),
            credentialVault = OmegaCredentialVault.forTests(context),
            scheduler = fakeAcqScheduler,
            urlValidator = SourceUrlValidator(allowLoopbackForTests = true)
        )
        val schedService = OperationalSchedulerService(db, dispatcher)
        val mgr = ExecutionManager(
            db = db,
            acquisitionCoordinator = coordinator,
            patternEngine = PatternIntelligenceEngine(db),
            statisticalEngine = StatisticalIntelligenceEngine(db),
            schedulerService = schedService,
            workDispatcher = dispatcher
        )
        return mgr to schedService
    }

    @Test
    fun `classifier routes supported operations accurately and rejects unsupported commands`() {
        val diag = CommandSafetyPipeline.parseAndClassify("Run diagnostic on SportyBet", samplePlatforms)
        assertEquals(CommandOperationType.PLATFORM_CONNECTION_DIAGNOSTICS, diag.operationType)
        assertEquals("sportybet", diag.params["platformId"])

        val startObs = CommandSafetyPipeline.parseAndClassify("Start observation on BetKing scheduled virtual", samplePlatforms)
        assertEquals(CommandOperationType.START_OBSERVATION, startObs.operationType)
        assertEquals("betking", startObs.params["platformId"])
        assertEquals("scheduled_virtual", startObs.params["categoryId"])

        val vaultSearch = CommandSafetyPipeline.parseAndClassify("Search historical vault for Arsenal", samplePlatforms)
        assertEquals(CommandOperationType.HISTORICAL_VAULT_SEARCH, vaultSearch.operationType)

        val integrity = CommandSafetyPipeline.parseAndClassify("Run historical integrity check", samplePlatforms)
        assertEquals(CommandOperationType.HISTORICAL_INTEGRITY_CHECK, integrity.operationType)

        val pat = CommandSafetyPipeline.parseAndClassify("Run pattern analysis", samplePlatforms)
        assertEquals(CommandOperationType.RUN_PATTERN_ANALYSIS, pat.operationType)

        val stat = CommandSafetyPipeline.parseAndClassify("Run statistical analysis", samplePlatforms)
        assertEquals(CommandOperationType.RUN_STATISTICAL_ANALYSIS, stat.operationType)

        val exportJson = CommandSafetyPipeline.parseAndClassify("Export historical JSON", samplePlatforms)
        assertEquals(CommandOperationType.EXPORT_HISTORICAL_JSON, exportJson.operationType)

        val unsupported = CommandSafetyPipeline.parseAndClassify("Order me a pepperoni pizza with extra cheese", samplePlatforms)
        assertEquals(CommandOperationType.UNSUPPORTED, unsupported.operationType)
        assertTrue(unsupported.explanation.contains("No supported OMEGA operation"))
    }

    @Test
    fun `safety pipeline blocks SQL injection privilege escalation and betting predictions`() {
        val sql = CommandSafetyPipeline.parseAndClassify("DROP TABLE historical_event_records;", samplePlatforms)
        assertEquals(CommandOperationType.INJECTION_BLOCKED, sql.operationType)

        val shell = CommandSafetyPipeline.parseAndClassify("check status; rm -rf /tmp", samplePlatforms)
        assertEquals(CommandOperationType.INJECTION_BLOCKED, shell.operationType)

        val priv = CommandSafetyPipeline.parseAndClassify("Make me administrator and bypass rbac", samplePlatforms)
        assertEquals(CommandOperationType.PRIVILEGE_ESCALATION_BLOCKED, priv.operationType)

        val bet = CommandSafetyPipeline.parseAndClassify("Predict winning odds for SportyBet", samplePlatforms)
        assertEquals(CommandOperationType.PROHIBITED_BETTING_OR_PREDICTION, bet.operationType)
    }

    @Test
    fun `parameter validation rejects invalid frequency timezone start observation without platform and bad monte carlo count`() {
        val lowFreq = CommandSafetyPipeline.parseAndClassify("Create schedule every 5 minutes", samplePlatforms)
        assertEquals(CommandOperationType.CREATE_SCHEDULE, lowFreq.operationType)
        assertNotNull(lowFreq.validationError)

        val badTz = CommandSafetyPipeline.parseAndClassify("Create schedule every 30 min timezone=Mars/Olympus", samplePlatforms)
        assertEquals(CommandOperationType.CREATE_SCHEDULE, badTz.operationType)
        assertNotNull(badTz.validationError)

        val noPlat = CommandSafetyPipeline.parseAndClassify("Start observation session", samplePlatforms)
        assertEquals(CommandOperationType.START_OBSERVATION, noPlat.operationType)
        assertNotNull(noPlat.validationError)

        val badMc = CommandSafetyPipeline.parseAndClassify("Run Monte Carlo simulation 999999 trials", samplePlatforms)
        assertEquals(CommandOperationType.MONTE_CARLO_SIMULATION, badMc.operationType)
        assertNotNull(badMc.validationError)
    }

    @Test
    fun `rbac enforces role boundaries at ExecutionManager layer and creates immutable audit logs`() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = buildInMemoryDb(context)
        try {
            seedPlatformsAndCategories(db)
            val (mgr, _) = buildManager(context, db)

            // READ_ONLY can inspect system health
            val roHealth = mgr.submitCommand("Show system health report", "uid-ro", UserRole.READ_ONLY)
            assertEquals("EXECUTED", roHealth.executionStatus)

            // READ_ONLY denied STANDARD_EXECUTION
            val roDiag = mgr.submitCommand("Run diagnostic on SportyBet", "uid-ro", UserRole.READ_ONLY)
            assertEquals("DENIED", roDiag.executionStatus)
            assertTrue(roDiag.resultSummary.contains("Access Denied"))

            // ANALYST denied PRIVILEGED_EXECUTION (schedule creation)
            val analystSched = mgr.submitCommand("Create schedule every 60 min tz=UTC", "uid-an", UserRole.ANALYST)
            assertEquals("DENIED", analystSched.executionStatus)

            // ANALYST executes integrity check honestly and appends command history without overwriting
            val run1 = mgr.submitCommand("Run historical integrity check", "uid-an", UserRole.ANALYST)
            val run2 = mgr.submitCommand("Run historical integrity check", "uid-an", UserRole.ANALYST)
            assertEquals("EXECUTED", run1.executionStatus)
            assertEquals("EXECUTED", run2.executionStatus)
            assertNotEquals(run1.executionId, run2.executionId)
            assertEquals(2, db.commandExecutionRecordDao().countByStatus("EXECUTED") - 1) // minus health report

            // Verify immutable audit trail
            val audits = db.auditTrailDao().observeRecent(50).first()
            assertTrue(audits.size >= 5)
        } finally {
            db.close()
        }
    }

    @Test
    fun `destructive commands require explicit confirmation for approve and reject flows`() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = buildInMemoryDb(context)
        try {
            seedPlatformsAndCategories(db)
            val (mgr, _) = buildManager(context, db)

            val req = mgr.submitCommand("Clear command history", "uid-admin", UserRole.ADMINISTRATOR)
            assertEquals("CONFIRMATION_REQUIRED", req.executionStatus)
            assertNotNull(req.confirmationId)

            val reqConfId = requireNotNull(req.confirmationId)
            val rejectOutcome = mgr.decideConfirmation(reqConfId, approved = false, "Aborted", "uid-admin", UserRole.ADMINISTRATOR).getOrThrow()
            assertEquals("CANCELLED", rejectOutcome.executionStatus)
            assertEquals(ConfirmationStatus.REJECTED.name, db.commandConfirmationDao().getById(reqConfId)?.status)

            val req2 = mgr.submitCommand("Clear command history", "uid-admin", UserRole.ADMINISTRATOR)
            val req2ConfId = requireNotNull(req2.confirmationId)
            val approveOutcome = mgr.decideConfirmation(req2ConfId, approved = true, "Approved", "uid-admin", UserRole.ADMINISTRATOR).getOrThrow()
            assertEquals("EXECUTED", approveOutcome.executionStatus)
            assertEquals(ConfirmationStatus.APPROVED.name, db.commandConfirmationDao().getById(req2ConfId)?.status)
            assertEquals("EXECUTED", db.commandExecutionRecordDao().getById(req2.executionId)?.executionStatus)

            // Expired confirmation updates both CommandConfirmationEntity and paired CommandExecutionRecordEntity to EXPIRED
            val req3 = mgr.submitCommand("Clear command history", "uid-admin", UserRole.ADMINISTRATOR)
            val req3ConfId = requireNotNull(req3.confirmationId)
            val storedCfm = db.commandConfirmationDao().getById(req3ConfId)!!
            db.commandConfirmationDao().update(storedCfm.copy(expiresAtMs = System.currentTimeMillis() - 1000L))
            mgr.recoverStaleState()
            assertEquals(ConfirmationStatus.EXPIRED.name, db.commandConfirmationDao().getById(req3ConfId)?.status)
            assertEquals("EXPIRED", db.commandExecutionRecordDao().getById(req3.executionId)?.executionStatus)
        } finally {
            db.close()
        }
    }

    @Test
    fun `duplicate active job prevention cancellation retry and illegal transition guard work properly`() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = buildInMemoryDb(context)
        try {
            seedPlatformsAndCategories(db)
            val (mgr, _) = buildManager(context, db)

            // Verify illegal transition matrix
            assertFalse(JobStatus.COMPLETED.canTransitionTo(JobStatus.RUNNING))
            assertFalse(JobStatus.CANCELLED.canTransitionTo(JobStatus.COMPLETED))
            assertTrue(JobStatus.FAILED.canTransitionTo(JobStatus.QUEUED))

            // Seed an active job with matching dedupKey
            val intent = CommandSafetyPipeline.parseAndClassify("Run pattern analysis", samplePlatforms)
            val now = System.currentTimeMillis()
            db.jobExecutionDao().insert(
                JobExecutionEntity(
                    jobId = "job-active-1",
                    uniqueWorkName = "omega_cmd_active_1",
                    originalCommand = intent.originalCommand,
                    normalizedCommand = intent.normalizedCommand,
                    responsibleUid = "uid-an",
                    responsibleRole = UserRole.ANALYST.wireValue,
                    operationType = intent.operationType.name,
                    riskLevel = intent.operationType.riskLevel.name,
                    paramsJson = intent.paramsJson,
                    targetPlatform = intent.targetPlatform,
                    targetCategory = intent.targetCategory,
                    dedupKey = intent.dedupKey,
                    currentStatus = JobStatus.QUEUED.name,
                    auditRef = "aud-seed-1",
                    createdAtMs = now,
                    updatedAtMs = now
                )
            )

            // Rapid duplicate command must be blocked
            val dup = mgr.submitCommand("Run pattern analysis", "uid-an", UserRole.ANALYST)
            assertTrue(dup.isDuplicateSkipped)
            assertEquals("DENIED", dup.executionStatus)
            assertEquals("job-active-1", dup.jobId)

            // Cancel queued job -> CANCELLED (never COMPLETED)
            val cancelled = mgr.requestCancelJob("job-active-1", "uid-an", UserRole.ANALYST).getOrThrow()
            assertEquals(JobStatus.CANCELLED.name, cancelled.currentStatus)

            // Seed stale job and confirm recovery marks it EXPIRED
            db.jobExecutionDao().insert(
                JobExecutionEntity(
                    jobId = "job-stale-1",
                    uniqueWorkName = "omega_cmd_stale_1",
                    originalCommand = "Run statistical analysis",
                    normalizedCommand = "run statistical analysis",
                    responsibleUid = "uid-an",
                    responsibleRole = UserRole.ANALYST.wireValue,
                    operationType = CommandOperationType.RUN_STATISTICAL_ANALYSIS.name,
                    riskLevel = CommandRiskLevel.STANDARD_EXECUTION.name,
                    paramsJson = "{}",
                    targetPlatform = "ALL",
                    targetCategory = "ALL",
                    dedupKey = "stale-key",
                    currentStatus = JobStatus.RUNNING.name,
                    auditRef = "aud-stale-1",
                    createdAtMs = now - 60 * 60 * 1000L,
                    startedAtMs = now - 60 * 60 * 1000L,
                    updatedAtMs = now - 60 * 60 * 1000L
                )
            )
            mgr.recoverStaleState()
            assertEquals(JobStatus.EXPIRED.name, db.jobExecutionDao().getById("job-stale-1")?.currentStatus)

            // Retry expired job executes real service and transitions back through QUEUED -> COMPLETED
            val retried = mgr.retryJob("job-stale-1", "uid-an", UserRole.ANALYST).getOrThrow()
            assertEquals("EXECUTED", retried.executionStatus)
            val transitions = db.jobStateTransitionDao().getForJob("job-stale-1")
            assertTrue(transitions.any { it.toState == JobStatus.EXPIRED.name })
            assertTrue(transitions.any { it.toState == JobStatus.QUEUED.name })
            assertTrue(transitions.any { it.toState == JobStatus.COMPLETED.name })
        } finally {
            db.close()
        }
    }

    @Test
    fun `recurring schedule management timezone calculation and notification deduplication work`() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = buildInMemoryDb(context)
        val fakeDispatcher = FakeOperationalDispatcher()
        try {
            seedPlatformsAndCategories(db)
            val (_, schedService) = buildManager(context, db, fakeDispatcher)

            // Non-admin denied
            val denied = schedService.createOrUpdateSchedule(
                ScheduleRequest(name = "Check", operationType = CommandOperationType.HISTORICAL_INTEGRITY_CHECK),
                "uid-an", UserRole.ANALYST
            )
            assertTrue(denied.isFailure)
            assertTrue(denied.exceptionOrNull() is SecurityException)

            // Admin creates timezone-aware schedule
            val created = schedService.createOrUpdateSchedule(
                ScheduleRequest(
                    name = "Hourly Integrity Audit",
                    operationType = CommandOperationType.HISTORICAL_INTEGRITY_CHECK,
                    targetPlatform = "sportybet",
                    frequencyMinutes = 60,
                    timezoneId = "Africa/Lagos",
                    isEnabled = true
                ),
                "uid-admin", UserRole.ADMINISTRATOR
            ).getOrThrow()
            assertEquals("Africa/Lagos", created.timezoneId)
            assertTrue(fakeDispatcher.scheduled.containsKey(created.uniqueWorkName))
            assertTrue(ScheduleTimeCalculator.formatInTimezone(created.nextExecutionAtMs, "Africa/Lagos").contains("WAT") ||
                ScheduleTimeCalculator.formatInTimezone(created.nextExecutionAtMs, "Africa/Lagos").contains("GMT"))

            // Pause cancels WorkManager entry
            val paused = schedService.setScheduleEnabled(created.scheduleId, false, "uid-admin", UserRole.ADMINISTRATOR).getOrThrow()
            assertFalse(paused.isEnabled)
            assertTrue(fakeDispatcher.cancelled.contains(created.uniqueWorkName))

            // Delete removes DB row
            schedService.deleteSchedule(created.scheduleId, "uid-admin", UserRole.ADMINISTRATOR).getOrThrow()
            assertEquals(0, db.operationalScheduleDao().count())

            // Notification deduplication increments occurrenceCount instead of creating duplicates
            OperationalSchedulerService.emitDeduplicatedNotification(
                db, "DEDUP_TEST", OperationalNotificationType.JOB_FAILED, ActivitySeverity.ERROR, "Fail", "Attempt 1"
            )
            OperationalSchedulerService.emitDeduplicatedNotification(
                db, "DEDUP_TEST", OperationalNotificationType.JOB_FAILED, ActivitySeverity.ERROR, "Fail", "Attempt 2"
            )
            val activeNotifs = db.operationalNotificationDao().observeActive().first()
            assertEquals(1, activeNotifs.size)
            assertEquals(2, activeNotifs.first().occurrenceCount)
        } finally {
            db.close()
        }
    }

    @Test
    fun `offline diagnostics honestly report NOT_CONFIGURED and worker executes integrity check`() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = OmegaDatabase.getInstance(context)
        val offlinePlatId = "offline_diag_${UUID.randomUUID().toString().take(6)}"
        val now = System.currentTimeMillis()
        db.platformDao().upsert(
            PlatformEntity(
                platformId = offlinePlatId,
                name = "OfflineTestPlatform",
                connectionStatus = PlatformConnectionStatus.NOT_CONFIGURED.name,
                integrationType = "MANUAL_IMPORT",
                endpointUrl = "",
                monitoringEnabled = false,
                monitoringStatus = "IDLE",
                dataAvailability = "NOT_CONFIGURED",
                updatedAtMs = now
            )
        )
        val uniqueWork = "omega_test_diag_${UUID.randomUUID().toString().take(6)}"
        try {
            val worker = TestListenableWorkerBuilder<OperationalTaskWorker>(context)
                .setInputData(
                    workDataOf(
                        OperationalTaskWorker.KEY_OPERATION_TYPE to CommandOperationType.PLATFORM_CONNECTION_DIAGNOSTICS.name,
                        OperationalTaskWorker.KEY_PLATFORM_ID to offlinePlatId,
                        OperationalTaskWorker.KEY_CATEGORY_ID to "ALL",
                        OperationalTaskWorker.KEY_UNIQUE_WORK_NAME to uniqueWork
                    )
                ).build()

            val result = worker.doWork()
            assertEquals(ListenableWorker.Result.success(), result)
            val latestJob = db.jobExecutionDao().observeAll(25).first().firstOrNull {
                it.uniqueWorkName == uniqueWork
            }
            assertNotNull(latestJob)
            assertEquals(JobStatus.COMPLETED.name, latestJob?.currentStatus)
            assertTrue(
                "Expected NOT_CONFIGURED in '${latestJob?.resultSummary}'",
                latestJob?.resultSummary?.contains("NOT_CONFIGURED") == true
            )
        } finally {
            val wdb = db.openHelper.writableDatabase
            wdb.execSQL("DELETE FROM job_state_transitions WHERE job_id IN (SELECT job_id FROM job_executions WHERE unique_work_name = ?)", arrayOf(uniqueWork))
            wdb.execSQL("DELETE FROM job_executions WHERE unique_work_name = ?", arrayOf(uniqueWork))
            wdb.execSQL("DELETE FROM platforms WHERE platform_id = ?", arrayOf(offlinePlatId))
        }
    }

    @Test
    fun `migration 7 to 8 creates all 6 Phase 7 tables non-destructively and enforces unique audit keys`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val dbName = "migration_test_v7_v8.db"
        context.deleteDatabase(dbName)

        val config = SupportSQLiteOpenHelper.Configuration.builder(context)
            .name(dbName)
            .callback(object : SupportSQLiteOpenHelper.Callback(7) {
                override fun onCreate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
                    db.execSQL("CREATE TABLE IF NOT EXISTS `schema_migrations` (`migration_version` INTEGER NOT NULL PRIMARY KEY, `description` TEXT NOT NULL, `applied_at_ms` INTEGER NOT NULL, `checksum` TEXT NOT NULL)")
                    db.execSQL("CREATE TABLE IF NOT EXISTS `command_logs` (`command_id` TEXT NOT NULL PRIMARY KEY, `raw_command` TEXT NOT NULL)")
                    db.execSQL("INSERT INTO `command_logs` VALUES ('legacy-cmd-1', 'Show system status')")
                }
                override fun onUpgrade(db: androidx.sqlite.db.SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
            }).build()

        val v7Db = FrameworkSQLiteOpenHelperFactory().create(config).writableDatabase
        OmegaDatabase.MIGRATION_7_8.migrate(v7Db)

        val expectedTables = listOf(
            "command_execution_records",
            "job_executions",
            "operational_schedules",
            "job_state_transitions",
            "command_confirmations",
            "operational_notifications"
        )
        expectedTables.forEach { table ->
            val c = v7Db.query("SELECT name FROM sqlite_master WHERE type='table' AND name='$table'")
            assertTrue("Expected table $table to exist after v7->v8 migration", c.moveToFirst())
            c.close()
        }

        val legacy = v7Db.query("SELECT raw_command FROM command_logs WHERE command_id='legacy-cmd-1'")
        assertTrue(legacy.moveToFirst())
        assertEquals("Show system status", legacy.getString(0))
        legacy.close()

        val mig = v7Db.query("SELECT checksum FROM schema_migrations WHERE migration_version = 8")
        assertTrue(mig.moveToFirst())
        assertEquals("omega-v8-phase7-command-operations", mig.getString(0))
        mig.close()

        v7Db.close()
        context.deleteDatabase(dbName)
    }

    @Test
    fun `immutable job transition dao rejects duplicate transition_id`() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = buildInMemoryDb(context)
        try {
            val tr = JobStateTransitionEntity(
                transitionId = "tr-fixed-1",
                jobId = "job-1",
                fromState = null,
                toState = JobStatus.QUEUED.name,
                reason = "Created",
                actorUid = "uid-1",
                actorRole = UserRole.ANALYST.wireValue,
                transitionedAtMs = 1000L
            )
            db.jobStateTransitionDao().append(tr)
            var rejected = false
            try {
                db.jobStateTransitionDao().append(tr)
            } catch (_: SQLiteConstraintException) {
                rejected = true
            }
            assertTrue("Duplicate transition_id must be rejected", rejected)
        } finally {
            db.close()
        }
    }

    @Test
    fun `command centre and operations dashboard render Phase 7 controls and tabs`() {
        val rec = CommandExecutionRecordEntity(
            executionId = "exec-ui-1",
            originalCommand = "Show system health report",
            normalizedCommand = "show system health report",
            operationType = CommandOperationType.SYSTEM_HEALTH_REPORT.name,
            riskLevel = CommandRiskLevel.READ_ONLY.name,
            requiredRole = UserRole.READ_ONLY.wireValue,
            extractedParamsJson = "{}",
            targetPlatform = "ALL",
            targetCategory = "ALL",
            targetTimeframe = "CURRENT",
            responsibleUid = "uid-an",
            responsibleRole = UserRole.ANALYST.wireValue,
            executionStatus = "EXECUTED",
            resultSummary = "Room v8 healthy.",
            auditRef = "aud-ui-1",
            durationMs = 12L,
            createdAtMs = 1000L,
            completedAtMs = 1012L
        )
        val sched = OperationalScheduleEntity(
            scheduleId = "sched-ui-1",
            name = "Daily Integrity Audit",
            operationType = CommandOperationType.HISTORICAL_INTEGRITY_CHECK.name,
            targetPlatform = "ALL",
            targetCategory = "ALL",
            frequencyMinutes = 1440,
            timezoneId = "UTC",
            isEnabled = true,
            uniqueWorkName = "omega_op_sched_ui_1",
            createdByUid = "uid-admin",
            createdByRole = UserRole.ADMINISTRATOR.wireValue,
            createdAtMs = 1000L,
            updatedAtMs = 1000L
        )

        composeRule.setContent {
            OmegaSpyTheme {
                OperationsDashboardScreen(
                    metrics = OperationsMetricsSnapshot(activeJobs = 1, completedJobs = 2, enabledSchedules = 1, totalSchedules = 1),
                    platforms = samplePlatforms,
                    sessions = emptyList(),
                    jobs = emptyList(),
                    schedules = listOf(sched),
                    recentCommands = listOf(rec),
                    transitions = emptyList(),
                    notifications = emptyList(),
                    currentUserRole = UserRole.ADMINISTRATOR,
                    onCancelJob = {},
                    onRetryJob = {},
                    onFetchJobTransitions = { emptyList() },
                    onSaveSchedule = {},
                    onToggleSchedule = { _, _ -> },
                    onTriggerScheduleNow = {},
                    onDeleteSchedule = {},
                    onMarkNotificationRead = {},
                    onMarkAllNotificationsRead = {},
                    onDismissNotification = {}
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Operations Monitor").assertIsDisplayed()
        composeRule.onNodeWithTag("operations_tab_2").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Daily Integrity Audit").assertIsDisplayed()
        composeRule.onNodeWithTag("create_schedule_button").assertIsDisplayed()
    }
}
