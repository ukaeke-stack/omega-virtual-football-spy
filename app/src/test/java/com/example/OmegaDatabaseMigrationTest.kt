package com.example

import android.content.Context
import android.os.Looper
import android.database.sqlite.SQLiteConstraintException
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.room.Room
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.AppSettingEntity
import com.example.data.local.AuditTrailEntity
import com.example.data.local.CommandLogEntity
import com.example.data.local.OmegaDatabase
import com.example.data.local.PlatformEntity
import com.example.data.model.ImportJobStatus
import com.example.data.model.IntegrationMethod
import com.example.data.model.ObservationSessionStatus
import com.example.data.model.PlatformConnectionStatus
import com.example.data.model.UserRole
import com.example.data.model.VirtualCategory
import com.example.data.remote.OperationType
import com.example.data.remote.PlatformConnectorTester
import com.example.data.remote.handleFirestoreError
import com.example.data.repository.OmegaAcquisitionCoordinator
import com.example.data.repository.OmegaRepository
import com.example.data.security.OmegaCredentialVault
import com.example.data.security.SourceUrlValidator
import com.example.ui.theme.OmegaSpyTheme
import com.example.worker.AcquisitionScheduler
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class OmegaDatabaseMigrationTest {

    @Before
    fun resetDatabase() {
        OmegaDatabase.resetForTests(ApplicationProvider.getApplicationContext())
        // Drain Room multi-instance invalidation service callbacks after closing the prior test database.
        Shadows.shadowOf(Looper.getMainLooper()).idle()
    }

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun `day zero database seeds four platforms three categories four source_configs and zero observations`() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.inMemoryDatabaseBuilder(context, OmegaDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        try {
            val obsCount = db.observationRecordDao().getTotalCount()
            assertEquals(0, obsCount)

            val fileDb = OmegaDatabase.getInstance(context)
            val platforms = fileDb.platformDao().getAll()
            assertEquals(4, platforms.size)
            assertTrue(platforms.all { it.connectionStatus == PlatformConnectionStatus.NOT_CONFIGURED.name })
            assertEquals(listOf("Bet9ja", "BetKing", "MSport", "SportyBet"), platforms.map { it.name })

            val sourceConfigs = fileDb.sourceConfigDao().observeAll().first()
            assertEquals(4, sourceConfigs.size)

            val categories = fileDb.virtualCategoryDao().observeAll().first()
            assertEquals(3, categories.size)

            val migrations = fileDb.schemaMigrationDao().getAll()
            assertTrue(migrations.any { it.migrationVersion == 2 })
            assertTrue(migrations.any { it.migrationVersion == 3 })
            assertTrue(migrations.any { it.migrationVersion == 4 })
            assertTrue(migrations.any { it.migrationVersion == 5 })
            assertTrue(migrations.any { it.migrationVersion == 6 })
            assertTrue(migrations.any { it.migrationVersion == 7 })
            assertTrue(migrations.any { it.migrationVersion == 8 })
            assertTrue(migrations.any { it.migrationVersion == 9 })
            assertTrue(migrations.any { it.migrationVersion == 10 })
            assertTrue(migrations.any { it.migrationVersion == 11 })
            assertTrue(migrations.any { it.migrationVersion == 12 })
        } finally {
            db.close()
        }
    }

    @Test
    fun `migration 1 to 2 creates audit_trail and schema_migrations tables on existing v1 sqlite db`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val dbName = "migration_test_v1_v2.db"
        context.deleteDatabase(dbName)

        val config = SupportSQLiteOpenHelper.Configuration.builder(context)
            .name(dbName)
            .callback(object : SupportSQLiteOpenHelper.Callback(1) {
                override fun onCreate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
                    db.execSQL("CREATE TABLE IF NOT EXISTS `platforms` (`platform_id` TEXT NOT NULL PRIMARY KEY, `name` TEXT NOT NULL)")
                }

                override fun onUpgrade(
                    db: androidx.sqlite.db.SupportSQLiteDatabase,
                    oldVersion: Int,
                    newVersion: Int
                ) = Unit
            })
            .build()

        val helper = FrameworkSQLiteOpenHelperFactory().create(config)
        val v1Db = helper.writableDatabase
        OmegaDatabase.MIGRATION_1_2.migrate(v1Db)

        val auditCursor = v1Db.query("SELECT name FROM sqlite_master WHERE type='table' AND name='audit_trail'")
        assertTrue(auditCursor.moveToFirst())
        auditCursor.close()

        val migrationCursor = v1Db.query("SELECT migration_version, checksum FROM schema_migrations WHERE migration_version = 2")
        assertTrue(migrationCursor.moveToFirst())
        assertEquals(2, migrationCursor.getInt(0))
        assertEquals("omega-v2-audit-registry", migrationCursor.getString(1))
        migrationCursor.close()

        v1Db.close()
        context.deleteDatabase(dbName)
    }

    @Test
    fun `migration 2 to 3 preserves platforms normalizes legacy statuses and creates all six Phase 2 tables`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val dbName = "migration_test_v2_v3.db"
        context.deleteDatabase(dbName)

        val config = SupportSQLiteOpenHelper.Configuration.builder(context)
            .name(dbName)
            .callback(object : SupportSQLiteOpenHelper.Callback(2) {
                override fun onCreate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
                    db.execSQL(
                        """
                        CREATE TABLE IF NOT EXISTS `platforms` (
                            `platform_id` TEXT NOT NULL PRIMARY KEY,
                            `name` TEXT NOT NULL,
                            `connection_status` TEXT NOT NULL,
                            `integration_type` TEXT NOT NULL,
                            `endpoint_url` TEXT NOT NULL,
                            `monitoring_enabled` INTEGER NOT NULL,
                            `monitoring_status` TEXT NOT NULL,
                            `data_availability` TEXT NOT NULL,
                            `data_quality_score` INTEGER NOT NULL,
                            `events_observed_count` INTEGER NOT NULL,
                            `category_coverage` TEXT NOT NULL,
                            `last_successful_observation_ms` INTEGER,
                            `last_attempted_observation_ms` INTEGER,
                            `latest_error` TEXT,
                            `error_history` TEXT NOT NULL,
                            `updated_at_ms` INTEGER NOT NULL
                        )
                        """.trimIndent()
                    )
                    db.execSQL(
                        "CREATE TABLE IF NOT EXISTS `virtual_categories` (`category_id` TEXT NOT NULL PRIMARY KEY, `display_name` TEXT NOT NULL, `description` TEXT NOT NULL, `created_at_ms` INTEGER NOT NULL)"
                    )
                    db.execSQL(
                        "CREATE TABLE IF NOT EXISTS `schema_migrations` (`migration_version` INTEGER NOT NULL PRIMARY KEY, `description` TEXT NOT NULL, `applied_at_ms` INTEGER NOT NULL, `checksum` TEXT NOT NULL)"
                    )
                    db.execSQL(
                        "INSERT INTO `platforms` VALUES ('sportybet', 'SportyBet', 'UNVERIFIED', 'AUTHORIZED_FEED', 'https://example.com', 0, 'IDLE', 'HTTP_REACHABLE_DATA_UNVERIFIED', 0, 0, 'All', NULL, NULL, NULL, '', 1000)"
                    )
                    db.execSQL(
                        "INSERT INTO `platforms` VALUES ('betking', 'BetKing', 'CONNECTED', 'MANUAL', '', 0, 'IDLE', 'VERIFIED', 100, 0, 'All', 1000, 1000, NULL, '', 1000)"
                    )
                }

                override fun onUpgrade(
                    db: androidx.sqlite.db.SupportSQLiteDatabase,
                    oldVersion: Int,
                    newVersion: Int
                ) = Unit
            })
            .build()

        val helper = FrameworkSQLiteOpenHelperFactory().create(config)
        val v2Db = helper.writableDatabase
        OmegaDatabase.MIGRATION_2_3.migrate(v2Db)

        val phase2Tables = listOf(
            "source_configs",
            "connection_test_history",
            "observation_sessions",
            "acquisition_task_history",
            "source_diagnostics",
            "import_jobs"
        )
        phase2Tables.forEach { table ->
            val cursor = v2Db.query("SELECT name FROM sqlite_master WHERE type='table' AND name='$table'")
            assertTrue("Expected table $table to exist after v2->v3 migration", cursor.moveToFirst())
            cursor.close()
        }

        val sportyCursor = v2Db.query("SELECT connection_status, is_enabled, platform_category FROM platforms WHERE platform_id='sportybet'")
        assertTrue(sportyCursor.moveToFirst())
        assertEquals("HTTP_REACHABLE", sportyCursor.getString(0))
        assertEquals(1, sportyCursor.getInt(1))
        assertEquals("SPORTSBOOK_VIRTUAL_HUB", sportyCursor.getString(2))
        sportyCursor.close()

        val betkingCursor = v2Db.query("SELECT connection_status FROM platforms WHERE platform_id='betking'")
        assertTrue(betkingCursor.moveToFirst())
        assertEquals("DATA_VERIFIED", betkingCursor.getString(0))
        betkingCursor.close()

        val cfgCursor = v2Db.query("SELECT COUNT(*) FROM source_configs")
        assertTrue(cfgCursor.moveToFirst())
        assertEquals(2, cfgCursor.getInt(0))
        cfgCursor.close()

        val migCursor = v2Db.query("SELECT checksum FROM schema_migrations WHERE migration_version = 3")
        assertTrue(migCursor.moveToFirst())
        assertEquals("omega-v3-phase2-acquisition", migCursor.getString(0))
        migCursor.close()

        v2Db.close()
        context.deleteDatabase(dbName)
    }

    @Test
    fun `room daos persist settings commands platforms and enforce append only audit_trail`() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.inMemoryDatabaseBuilder(context, OmegaDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        try {
            db.platformDao().upsert(
                PlatformEntity(
                    platformId = "custom_source",
                    name = "Authorized Source",
                    connectionStatus = PlatformConnectionStatus.HTTP_REACHABLE.name,
                    integrationType = IntegrationMethod.AUTHORIZED_API.id,
                    dataAvailability = "HTTP_REACHABLE_DATA_UNVERIFIED"
                )
            )
            assertEquals(
                PlatformConnectionStatus.HTTP_REACHABLE.name,
                db.platformDao().getById("custom_source")?.connectionStatus
            )

            db.appSettingDao().upsert(
                AppSettingEntity(
                    settingKey = "general.timezone",
                    settingValue = "Africa/Lagos",
                    section = "GENERAL",
                    updatedAtMs = 1234L
                )
            )
            assertEquals("Africa/Lagos", db.appSettingDao().getAll().first().settingValue)

            db.commandLogDao().insert(
                CommandLogEntity(
                    commandId = "cmd-1",
                    userId = "user-1",
                    rawCommand = "Show system status",
                    interpretedIntent = "INSPECT_SYSTEM_STATUS",
                    targetPlatform = "ALL",
                    targetCategory = "ALL",
                    targetTimeframe = "TODAY",
                    executionStatus = "EXECUTED",
                    resultSummary = "OK",
                    limitations = "",
                    evidenceRefs = "room:v3",
                    executedAtMs = 1234L
                )
            )
            assertEquals(1, db.commandLogDao().getRecentForUser("user-1").size)

            val audit = AuditTrailEntity(
                auditId = "audit-immutable-1",
                actorUid = "user-1",
                actorRole = UserRole.READ_ONLY.wireValue,
                action = "TEST_ACTION",
                targetType = "SYSTEM",
                targetId = "omega",
                outcome = "SUCCESS",
                details = "Immutable audit entry",
                createdAtMs = 1234L
            )
            db.auditTrailDao().append(audit)
            var duplicateRejected = false
            try {
                db.auditTrailDao().append(audit)
            } catch (_: SQLiteConstraintException) {
                duplicateRejected = true
            }
            assertTrue("Duplicate audit_id must be rejected by OnConflictStrategy.ABORT", duplicateRejected)
        } finally {
            db.close()
        }
    }

    @Test
    fun `coordinator manages observation session lifecycle manual import staging and RBAC enforcement`() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = OmegaDatabase.getInstance(context)
        val scheduledIds = mutableListOf<String>()
        val cancelledIds = mutableListOf<String>()

        val fakeScheduler = object : AcquisitionScheduler {
            override suspend fun schedulePeriodicPlatformCheck(platformId: String, intervalMinutes: Int, sessionId: String?, verifyData: Boolean): String {
                scheduledIds.add("P:$platformId")
                return "work-periodic-$platformId"
            }

            override suspend fun enqueueImmediatePlatformCheck(platformId: String, sessionId: String?, verifyData: Boolean): String {
                scheduledIds.add("O:$platformId")
                return "work-once-$platformId"
            }

            override fun cancelPlatformWork(platformId: String) {
                cancelledIds.add(platformId)
            }
        }

        val coordinator = OmegaAcquisitionCoordinator(
            localDb = db,
            connectorTester = PlatformConnectorTester(urlValidator = SourceUrlValidator(allowLoopbackForTests = true)),
            credentialVault = OmegaCredentialVault.forTests(context),
            scheduler = fakeScheduler,
            urlValidator = SourceUrlValidator(allowLoopbackForTests = true)
        )

        val noopAudit: suspend (String, String, String, String, String) -> Unit = { _, _, _, _, _ -> }

        // READ_ONLY must be rejected from starting observation sessions or committing imports
        val deniedSession = coordinator.startSession("sportybet", VirtualCategory.SCHEDULED_VIRTUAL.id, true, UserRole.READ_ONLY, noopAudit)
        assertTrue(deniedSession.isFailure)
        assertTrue(deniedSession.exceptionOrNull() is SecurityException)

        val deniedImport = coordinator.commitManualImport(
            platformId = "sportybet",
            categoryId = VirtualCategory.SCHEDULED_VIRTUAL.id,
            format = "CSV",
            sourceLabel = "denied.csv",
            rawContent = "home_team,away_team\nA,B",
            actorUid = "uid-ro",
            actorRole = UserRole.READ_ONLY,
            auditCallback = noopAudit
        )
        assertTrue(deniedImport.isFailure)

        // Analyst can start -> pause -> resume -> stop session cleanly
        val started = coordinator.startSession("sportybet", VirtualCategory.SCHEDULED_VIRTUAL.id, true, UserRole.ANALYST, noopAudit).getOrThrow()
        assertEquals(ObservationSessionStatus.ACTIVE.name, started.sessionStatus)
        assertTrue(scheduledIds.contains("P:sportybet"))

        val paused = coordinator.pauseSession(started.sessionId, UserRole.ANALYST, noopAudit).getOrThrow()
        assertEquals(ObservationSessionStatus.PAUSED.name, paused.sessionStatus)

        val resumed = coordinator.resumeSession(started.sessionId, UserRole.ANALYST, noopAudit).getOrThrow()
        assertEquals(ObservationSessionStatus.ACTIVE.name, resumed.sessionStatus)

        val stopped = coordinator.stopSession(started.sessionId, UserRole.ANALYST, noopAudit).getOrThrow()
        assertEquals(ObservationSessionStatus.COMPLETED.name, stopped.sessionStatus)
        assertTrue(cancelledIds.contains("sportybet"))

        // Manual import validates and stages into import_jobs while preserving Day Zero observation_records = 0
        val csvPayload = """
            event_id,category_id,home_team,away_team,home_score,away_score
            imp-test-1,scheduled_virtual,Chelsea V,Arsenal V,1,1
        """.trimIndent()
        val committed = coordinator.commitManualImport(
            platformId = "betking",
            categoryId = VirtualCategory.SCHEDULED_VIRTUAL.id,
            format = "CSV",
            sourceLabel = "unit_import.csv",
            rawContent = csvPayload,
            actorUid = "uid-analyst",
            actorRole = UserRole.ANALYST,
            auditCallback = noopAudit
        ).getOrThrow()
        assertEquals(ImportJobStatus.COMPLETED.name, committed.jobStatus)
        assertEquals(1, committed.validRows)
        assertEquals(0, db.observationRecordDao().getTotalCount())

        // Identical file re-import must be blocked as duplicate SHA-256
        val duplicateAttempt = coordinator.commitManualImport(
            platformId = "betking",
            categoryId = VirtualCategory.SCHEDULED_VIRTUAL.id,
            format = "CSV",
            sourceLabel = "unit_import_dup.csv",
            rawContent = csvPayload,
            actorUid = "uid-analyst",
            actorRole = UserRole.ANALYST,
            auditCallback = noopAudit
        )
        assertTrue(duplicateAttempt.isFailure)
    }

    @Test
    fun `manual import rolls back job events platform status and diagnostics on late persistence failure`() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = OmegaDatabase.getInstance(context)
        val platform = db.platformDao().getById("betking") ?: error("Seed platform missing")
        val beforeJobs = db.openHelper.readableDatabase.query("SELECT COUNT(*) FROM import_jobs").use { c -> c.moveToFirst(); c.getInt(0) }
        val beforeEvents = db.openHelper.readableDatabase.query("SELECT COUNT(*) FROM normalized_events").use { c -> c.moveToFirst(); c.getInt(0) }
        val beforeDiagnostics = db.openHelper.readableDatabase.query("SELECT COUNT(*) FROM source_diagnostics").use { c -> c.moveToFirst(); c.getInt(0) }
        val payload = """
            event_id,category_id,home_team,away_team,home_score,away_score
            rollback-${System.nanoTime()},scheduled_virtual,Ajax V,Porto V,2,1
        """.trimIndent()
        db.openHelper.writableDatabase.execSQL(
            "CREATE TRIGGER IF NOT EXISTS fail_manual_import_diagnostic BEFORE INSERT ON source_diagnostics " +
                "WHEN NEW.diagnostic_type LIKE 'MANUAL_IMPORT_%' BEGIN SELECT RAISE(ABORT, 'forced import diagnostic failure'); END"
        )
        try {
            val coordinator = OmegaAcquisitionCoordinator(
                localDb = db,
                connectorTester = PlatformConnectorTester(urlValidator = SourceUrlValidator(allowLoopbackForTests = true)),
                credentialVault = OmegaCredentialVault.forTests(context),
                scheduler = object : AcquisitionScheduler {
                    override suspend fun schedulePeriodicPlatformCheck(platformId: String, intervalMinutes: Int, sessionId: String?, verifyData: Boolean) = "noop"
                    override suspend fun enqueueImmediatePlatformCheck(platformId: String, sessionId: String?, verifyData: Boolean) = "noop"
                    override fun cancelPlatformWork(platformId: String) {}
                },
                urlValidator = SourceUrlValidator(allowLoopbackForTests = true)
            )
            var forcedFailure: Throwable? = null
            try {
                coordinator.commitManualImport(
                    platformId = "betking",
                    categoryId = VirtualCategory.SCHEDULED_VIRTUAL.id,
                    format = "CSV",
                    sourceLabel = "rollback_test.csv",
                    rawContent = payload,
                    actorUid = "uid-analyst",
                    actorRole = UserRole.ANALYST,
                    auditCallback = { _, _, _, _, _ -> }
                )
            } catch (error: Throwable) {
                forcedFailure = error
            }
            assertTrue(
                "A forced late write failure must escape the transaction",
                forcedFailure is SQLiteConstraintException ||
                    forcedFailure?.cause is SQLiteConstraintException
            )
            assertEquals(beforeJobs, db.openHelper.readableDatabase.query("SELECT COUNT(*) FROM import_jobs").use { c -> c.moveToFirst(); c.getInt(0) })
            assertEquals(beforeEvents, db.openHelper.readableDatabase.query("SELECT COUNT(*) FROM normalized_events").use { c -> c.moveToFirst(); c.getInt(0) })
            assertEquals(beforeDiagnostics, db.openHelper.readableDatabase.query("SELECT COUNT(*) FROM source_diagnostics").use { c -> c.moveToFirst(); c.getInt(0) })
            assertEquals(platform, db.platformDao().getById("betking"))
        } finally {
            db.openHelper.writableDatabase.execSQL("DROP TRIGGER IF EXISTS fail_manual_import_diagnostic")
        }
    }

    @Test
    fun `firebase config and firestore instance initialize and require authenticated session`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val dbId = context.getString(R.string.firestore_database_id)
        assertTrue("Configured Firestore database ID must not be blank", dbId.isNotBlank())

        val app = FirebaseApp.getApps(context).firstOrNull() ?: FirebaseApp.initializeApp(context)
        assertNotNull("FirebaseApp must initialize from google-services resources", app)

        val auth = FirebaseAuth.getInstance(app!!)
        auth.signOut()
        assertNull("Unauthenticated session must start signed out", auth.currentUser)

        val firestore = FirebaseFirestore.getInstance(app, dbId)
        assertNotNull("Named Firestore instance must resolve", firestore)

        val repo = OmegaRepository(
            localDb = OmegaDatabase.getInstance(context),
            firestore = firestore,
            auth = auth
        )
        runBlocking {
            val unauthCommand = repo.executeCommand("Show system status", UserRole.READ_ONLY)
            assertTrue("Unauthenticated repository write must fail closed", unauthCommand.isFailure)
        }

        val webClientId = context.getString(R.string.default_web_client_id)
        assertTrue("default_web_client_id must be generated by google-services", webClientId.isNotBlank())

        val jsonDiag = handleFirestoreError(
            RuntimeException("PERMISSION_DENIED: missing auth"),
            OperationType.WRITE,
            "users/test/settings/general.timezone"
        )
        assertTrue(jsonDiag.contains("PERMISSION_DENIED: missing auth"))
        assertTrue(jsonDiag.contains("\"operationType\":\"write\""))
        assertTrue(jsonDiag.contains("users\\/test\\/settings\\/general.timezone") || jsonDiag.contains("users/test/settings/general.timezone"))
    }

    @Test
    fun `app entry gates unauthenticated user behind AuthScreen`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val app = FirebaseApp.getApps(context).firstOrNull() ?: FirebaseApp.initializeApp(context)
        FirebaseAuth.getInstance(app!!).signOut()

        composeRule.setContent {
            OmegaSpyTheme {
                OmegaAppEntry()
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("google_sign_in_button").assertIsDisplayed()
    }
}
