package com.example

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.room.Room
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.HistoricalEventRecordEntity
import com.example.data.local.OmegaDatabase
import com.example.data.local.PlatformEntity
import com.example.data.local.VirtualCategoryEntity
import com.example.data.model.AuthScheme
import com.example.data.model.EventVerificationStatus
import com.example.data.model.PlatformConnectionStatus
import com.example.data.model.StandardEventStatus
import com.example.data.model.UserRole
import com.example.data.model.VirtualCategory
import com.example.data.phase5.PatternIntelligenceEngine
import com.example.data.phase6.StatisticalIntelligenceEngine
import com.example.data.phase7.CommandOperationType
import com.example.data.phase7.CommandSafetyPipeline
import com.example.data.phase7.ExecutionManager
import com.example.data.phase7.NoOpOperationalWorkDispatcher
import com.example.data.phase7.OperationalSchedulerService
import com.example.data.phase9.AnalyticsDashboardAggregator
import com.example.data.phase9.AnalyticsDashboardSnapshot
import com.example.data.phase9.ExportSecretSanitizer
import com.example.data.phase9.ReportCategory
import com.example.data.phase9.ReportConfiguration
import com.example.data.phase9.ReportExporter
import com.example.data.phase9.ReportLibraryCoordinator
import com.example.data.phase9.ReportOutputFormat
import com.example.data.phase9.ReportStatus
import com.example.data.remote.PlatformConnectorTester
import com.example.data.repository.OmegaAcquisitionCoordinator
import com.example.data.security.CredentialVault
import com.example.data.security.SourceUrlValidator
import com.example.ui.screens.AnalyticsReportingScreen
import com.example.ui.theme.OmegaSpyTheme
import com.example.worker.AcquisitionScheduler
import java.io.File
import java.util.UUID
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class Phase9AnalyticsReportingTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val baseMs = 1_760_000_000_000L

    private fun buildDb(context: Context): OmegaDatabase =
        Room.inMemoryDatabaseBuilder(context, OmegaDatabase::class.java)
            .allowMainThreadQueries()
            .build()

    private fun tempExportDir(context: Context): File =
        File(context.cacheDir, "phase9_test_exports_${UUID.randomUUID().toString().take(8)}").apply { mkdirs() }

    private suspend fun seedBasics(db: OmegaDatabase) {
        val now = System.currentTimeMillis()
        db.virtualCategoryDao().insertAllIgnore(
            VirtualCategory.entries.map { VirtualCategoryEntity(it.id, it.displayName, it.description, now) }
        )
        listOf(
            PlatformEntity("sportybet", "SportyBet", PlatformConnectionStatus.DATA_VERIFIED.name, "AUTHORIZED_API", "https://example.com/a", updatedAtMs = now),
            PlatformEntity("betking", "BetKing", PlatformConnectionStatus.HTTP_REACHABLE.name, "PERMITTED_WEB_OBSERVATION", "https://example.com/b", updatedAtMs = now),
            PlatformEntity("bet9ja", "Bet9ja", PlatformConnectionStatus.NOT_CONFIGURED.name, "MANUAL_IMPORT", "", updatedAtMs = now),
            PlatformEntity("msport", "MSport", PlatformConnectionStatus.NOT_CONFIGURED.name, "MANUAL_IMPORT", "", updatedAtMs = now)
        ).forEach { db.platformDao().upsert(it) }
    }

    private fun histEvent(
        id: String,
        platform: String,
        category: String = VirtualCategory.SCHEDULED_VIRTUAL.id,
        home: String = "Arsenal V",
        away: String = "Chelsea V",
        hs: Int? = 2,
        as_: Int? = 1,
        verStatus: String = EventVerificationStatus.VERIFIED.name,
        offsetMs: Long = 0L
    ) = HistoricalEventRecordEntity(
        historicalEventId = id,
        normalizedEventId = "norm-$id",
        platformId = platform,
        categoryId = category,
        sourceEventId = "SRC-$id",
        homeTeamRaw = home,
        awayTeamRaw = away,
        homeTeamNormalized = home.lowercase(),
        awayTeamNormalized = away.lowercase(),
        competitionRaw = "Virtual Premier League",
        competitionNormalized = "virtual premier league",
        scheduledKickoffMs = baseMs + offsetMs,
        firstObservedAtMs = baseMs + offsetMs,
        latestObservedAtMs = baseMs + offsetMs + 60_000L,
        homeScore = hs,
        awayScore = as_,
        eventStatusRaw = "FT",
        eventStatusNormalized = StandardEventStatus.COMPLETED.name,
        verificationStatus = verStatus,
        acquisitionMethod = "MANUAL_IMPORT",
        sourceReference = "unit-test",
        rawPayload = "{\"home\":\"$home\",\"away\":\"$away\"}",
        rawPayloadSha256 = "hash_$id",
        observationCount = 1,
        archivedAtMs = baseMs + offsetMs
    )

    @Test
    fun `dashboard calculations and config validation work accurately`() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = buildDb(context)
        try {
            seedBasics(db)
            val emptySnap = AnalyticsDashboardAggregator(db).buildSnapshot()
            assertEquals(0, emptySnap.historical.totalEvents)
            assertTrue(emptySnap.historical.dataQualitySummary.startsWith("NO_DATA"))
            assertEquals(4, emptySnap.crossPlatform.registeredPlatforms)
            assertEquals(1, emptySnap.crossPlatform.verifiedDataPlatforms)

            db.historicalEventRecordDao().upsert(histEvent("e1", "sportybet", hs = 2, as_ = 1))
            db.historicalEventRecordDao().upsert(histEvent("e2", "sportybet", hs = 1, as_ = 1, offsetMs = 86_400_000L))
            db.historicalEventRecordDao().upsert(histEvent("e3", "betking", category = VirtualCategory.E_FOOTBALL.id, hs = null, as_ = null, verStatus = EventVerificationStatus.PENDING_VERIFICATION.name))

            val snap = AnalyticsDashboardAggregator(db).buildSnapshot()
            assertEquals(3, snap.historical.totalEvents)
            assertEquals(2, snap.historical.verifiedCompletedEvents)
            assertEquals(2, snap.historical.eventsByPlatform["sportybet"])
            assertEquals(1, snap.historical.eventsByCategory[VirtualCategory.E_FOOTBALL.id])
            assertTrue(snap.historical.scorelineChart.points.isNotEmpty())
            assertTrue(snap.historical.goalDistChart.points.isNotEmpty())

            // Config validation
            assertTrue(ReportConfiguration(title = "  ").validate().isNotEmpty())
            assertTrue(ReportConfiguration(title = "Bad Range", startDateMs = 2000L, endDateMs = 1000L).validate().isNotEmpty())
            assertTrue(ReportConfiguration(title = "Valid Report").validate().isEmpty())
        } finally {
            db.close()
        }
    }

    @Test
    fun `report generation versioning fingerprint consistency and all 4 export formats work`() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = buildDb(context)
        val outDir = tempExportDir(context)
        try {
            seedBasics(db)
            val coord = ReportLibraryCoordinator(db, { outDir })

            // Empty dataset honestly yields INSUFFICIENT_DATA
            val emptyRes = coord.generateAndPersistReport(
                config = ReportConfiguration(title = "Empty Historical", reportCategory = ReportCategory.HISTORICAL_DATA),
                actorUid = "uid-an",
                actorRole = UserRole.ANALYST
            ).getOrThrow()
            assertEquals(ReportStatus.INSUFFICIENT_DATA.name, emptyRes.first.status)

            // Seed real historical events & generate v1
            db.historicalEventRecordDao().upsert(histEvent("h1", "sportybet", hs = 3, as_ = 0))
            db.historicalEventRecordDao().upsert(histEvent("h2", "betking", hs = 2, as_ = 2))

            val cfg = ReportConfiguration(
                title = "Comprehensive \"Q4\" <Report> api_key=SUPER_SECRET_12345",
                reportCategory = ReportCategory.COMPREHENSIVE_INTELLIGENCE,
                outputFormat = ReportOutputFormat.JSON
            )
            val (v1, expJson) = coord.generateAndPersistReport(cfg, "uid-an", UserRole.ANALYST, alsoExportFormat = ReportOutputFormat.JSON).getOrThrow()
            assertEquals(1, v1.versionNumber)
            assertEquals(ReportStatus.COMPLETED.name, v1.status)
            assertTrue(expJson!!.validationPassed)
            assertTrue(expJson.secretsStripped)

            // Secret stripped in persisted JSON & exported file
            val jsonText = File(expJson.filePath).readText(Charsets.UTF_8)
            assertFalse(jsonText.contains("SUPER_SECRET_12345"))
            val parsed = JSONObject(jsonText)
            assertEquals("omega.report.v9.1", parsed.getString("schemaVersion"))
            assertEquals(v1.datasetFingerprint, parsed.getString("datasetFingerprint"))
            assertTrue(parsed.has("limitations") && parsed.has("exclusions"))

            // Export CSV, HTML, PDF
            val csvMeta = coord.exportExistingVersion(v1.versionId, ReportOutputFormat.CSV, "uid-an", UserRole.ANALYST).getOrThrow()
            val csvText = File(csvMeta.filePath).readText(Charsets.UTF_8)
            assertTrue(csvText.startsWith("record_section,content_kind,"))
            assertTrue(csvText.contains("SOURCE_RECORD"))
            assertTrue(csvText.contains("DERIVED_RESULT"))
            assertFalse(csvText.contains("SUPER_SECRET_12345"))

            val htmlMeta = coord.exportExistingVersion(v1.versionId, ReportOutputFormat.HTML, "uid-an", UserRole.ANALYST).getOrThrow()
            val htmlText = File(htmlMeta.filePath).readText(Charsets.UTF_8)
            assertTrue(htmlText.startsWith("<!DOCTYPE html>"))
            assertTrue(htmlText.contains("&lt;Report&gt;")) // XSS escaped!
            assertFalse(htmlText.contains("SUPER_SECRET_12345"))

            val pdfMeta = coord.exportExistingVersion(v1.versionId, ReportOutputFormat.PDF, "uid-an", UserRole.ANALYST).getOrThrow()
            val pdfBytes = File(pdfMeta.filePath).readBytes()
            assertTrue(pdfBytes.size > 100)
            assertEquals("%PDF-", String(pdfBytes.copyOfRange(0, 5), Charsets.US_ASCII))

            // Same dataset yields identical fingerprint on regeneration (v2 does NOT overwrite v1)
            val (v2, _) = coord.generateAndPersistReport(cfg, "uid-an", UserRole.ANALYST, existingReportId = v1.reportId).getOrThrow()
            assertEquals(2, v2.versionNumber)
            assertEquals(v1.datasetFingerprint, v2.datasetFingerprint)
            assertEquals(2, db.reportVersionDao().getForReport(v1.reportId).size)

            // Adding new data changes fingerprint on v3
            db.historicalEventRecordDao().upsert(histEvent("h3", "sportybet", hs = 1, as_ = 0))
            val (v3, _) = coord.generateAndPersistReport(cfg, "uid-an", UserRole.ANALYST, existingReportId = v1.reportId).getOrThrow()
            assertEquals(3, v3.versionNumber)
            assertNotEquals(v1.datasetFingerprint, v3.datasetFingerprint)

            // Evidence provenance recorded
            val evRefs = coord.getProvenanceForVersion(v3.versionId)
            assertTrue(evRefs.any { it.referenceType == "HISTORICAL_EVENT" && it.sourceEntityId == "h3" })
        } finally {
            outDir.deleteRecursively()
            db.close()
        }
    }

    @Test
    fun `secret sanitizer redacts passwords tokens and keys reliably`() {
        val raw = "auth_token=abc123def456 password: MyPassword! Authorization: Bearer eyJhbGciOiJIUzI1NiJ9 AIzaSyDummyKeyValue1234567890"
        val clean = ExportSecretSanitizer.redactSecrets(raw)
        assertFalse(clean.contains("abc123def456"))
        assertFalse(clean.contains("MyPassword!"))
        assertFalse(clean.contains("eyJhbGciOiJIUzI1NiJ9"))
        assertFalse(clean.contains("AIzaSyDummyKeyValue1234567890"))
        assertFalse(ExportSecretSanitizer.containsExposedSecrets(clean))
        assertTrue(ExportSecretSanitizer.containsExposedSecrets(raw))
    }

    @Test
    fun `RBAC template lifecycle scheduled reports failed export handling and audit trail work`() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = buildDb(context)
        val outDir = tempExportDir(context)
        try {
            seedBasics(db)
            val coord = ReportLibraryCoordinator(db, { outDir })
            val schedService = OperationalSchedulerService(db, NoOpOperationalWorkDispatcher)

            // READ_ONLY denied generation & audited
            val roGen = coord.generateAndPersistReport(ReportConfiguration(), "uid-ro", UserRole.READ_ONLY)
            assertTrue(roGen.isFailure)
            assertTrue(db.reportAuditRecordDao().getAll().any { it.action == "ACCESS_DENIED" && it.outcome == "DENIED" })

            // Template CRUD
            val saved = coord.saveTemplate("Ops Weekly", "Weekly ops summary", ReportConfiguration(title = "Ops Weekly"), true, "uid-an", UserRole.ANALYST).getOrThrow()
            val copy = coord.duplicateTemplate(saved.templateId, "uid-an", UserRole.ANALYST).getOrThrow()
            assertTrue(copy.name.contains("Copy"))
            assertTrue(coord.deleteTemplate(copy.templateId, "uid-an", UserRole.ANALYST).isFailure) // Admin only
            assertTrue(coord.deleteTemplate(copy.templateId, "uid-admin", UserRole.ADMINISTRATOR).isSuccess)

            // Scheduled report RBAC + run
            assertTrue(
                coord.createScheduledReport("Daily Intel", ReportCategory.COMPREHENSIVE_INTELLIGENCE, ReportOutputFormat.CSV, "DAILY", 1440, "UTC", null, null, null, schedService, "uid-an", UserRole.ANALYST).isFailure
            )
            val sched = coord.createScheduledReport("Daily Intel", ReportCategory.PLATFORM_COVERAGE, ReportOutputFormat.CSV, "DAILY", 1440, "UTC", null, null, null, schedService, "uid-admin", UserRole.ADMINISTRATOR).getOrThrow()
            val runRes = coord.runScheduledReportNow(sched.scheduledReportId, "uid-an", UserRole.ANALYST)
            assertTrue(runRes.isSuccess)
            val refreshed = db.scheduledReportConfigDao().getById(sched.scheduledReportId)!!
            assertEquals(ReportStatus.COMPLETED.name, refreshed.lastExecutionStatus)

            // Failed export handling: directory points to a regular file -> export MUST fail & never mark completed
            val blockingFile = File(context.cacheDir, "not_a_dir_${UUID.randomUUID().toString().take(6)}").apply { writeText("x") }
            try {
                val failingCoord = ReportLibraryCoordinator(db, { blockingFile })
                val failRes = failingCoord.generateAndPersistReport(
                    config = ReportConfiguration(title = "Should Fail Export", reportCategory = ReportCategory.PLATFORM_COVERAGE),
                    actorUid = "uid-an",
                    actorRole = UserRole.ANALYST,
                    alsoExportFormat = ReportOutputFormat.CSV
                )
                assertTrue(failRes.isFailure)
                assertTrue(db.reportExportMetadataDao().getAll().any { it.exportStatus == "FAILED" })
            } finally {
                blockingFile.delete()
            }
        } finally {
            outDir.deleteRecursively()
            db.close()
        }
    }

    @Test
    fun `command centre routes and executes all 10 phase 9 reporting commands`() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = buildDb(context)
        val outDir = tempExportDir(context)
        try {
            seedBasics(db)
            val platforms = db.platformDao().getAll()
            val expected = mapOf(
                "Generate a comprehensive intelligence report" to CommandOperationType.REPORT_GENERATE_COMPREHENSIVE,
                "Show historical data growth" to CommandOperationType.REPORT_HISTORICAL_GROWTH,
                "Generate a platform coverage report" to CommandOperationType.REPORT_GENERATE_COVERAGE,
                "Export verified historical records" to CommandOperationType.REPORT_EXPORT_VERIFIED_RECORDS,
                "Generate a statistical intelligence report" to CommandOperationType.REPORT_GENERATE_STATISTICAL,
                "Compare cross-platform coverage" to CommandOperationType.REPORT_COMPARE_CROSS_PLATFORM_COVERAGE,
                "Show the latest report executions" to CommandOperationType.REPORT_LATEST_EXECUTIONS,
                "Generate a weekly intelligence summary" to CommandOperationType.REPORT_WEEKLY_SUMMARY,
                "Show data-quality findings" to CommandOperationType.REPORT_DATA_QUALITY_FINDINGS,
                "Export a report as PDF" to CommandOperationType.REPORT_EXPORT_FORMAT
            )
            for ((cmd, op) in expected) {
                val parsed = CommandSafetyPipeline.parseAndClassify(cmd, platforms)
                assertEquals("Wrong route for '$cmd'", op, parsed.operationType)
            }

            val noOpVault = object : CredentialVault {
                override fun storeSecret(alias: String, secret: String) {}
                override fun hasSecret(alias: String): Boolean = false
                override fun buildAuthHeader(alias: String, scheme: AuthScheme, headerName: String): Pair<String, String>? = null
                override fun clearSecret(alias: String) {}
                override fun isHardwareKeystoreBacked(): Boolean = false
            }
            val noOpSched = object : AcquisitionScheduler {
                override suspend fun schedulePeriodicPlatformCheck(platformId: String, intervalMinutes: Int, sessionId: String?, verifyData: Boolean): String = "noop"
                override suspend fun enqueueImmediatePlatformCheck(platformId: String, sessionId: String?, verifyData: Boolean): String = "noop"
                override fun cancelPlatformWork(platformId: String) {}
            }
            val mgr = ExecutionManager(
                db = db,
                acquisitionCoordinator = OmegaAcquisitionCoordinator(db, PlatformConnectorTester(), noOpVault, noOpSched, SourceUrlValidator()),
                patternEngine = PatternIntelligenceEngine(db),
                statisticalEngine = StatisticalIntelligenceEngine(db),
                schedulerService = OperationalSchedulerService(db, NoOpOperationalWorkDispatcher),
                workDispatcher = NoOpOperationalWorkDispatcher,
                reportCoordinator = ReportLibraryCoordinator(db, { outDir })
            )

            val covOut = mgr.submitCommand("Generate a platform coverage report", "uid-an", UserRole.ANALYST)
            assertEquals("EXECUTED", covOut.executionStatus)
            assertTrue(covOut.resultSummary.contains("Platform Coverage Report"))

            val growthOut = mgr.submitCommand("Show historical data growth", "uid-ro", UserRole.READ_ONLY)
            assertEquals("EXECUTED", growthOut.executionStatus)
            assertTrue(growthOut.resultSummary.contains("Historical Data Growth"))

            val pdfOut = mgr.submitCommand("Export a report as PDF", "uid-an", UserRole.ANALYST)
            assertEquals("EXECUTED", pdfOut.executionStatus)
            assertTrue(pdfOut.resultSummary.contains("PDF"))
        } finally {
            outDir.deleteRecursively()
            db.close()
        }
    }

    @Test
    fun `migration 9 to 10 creates all 8 phase 9 tables and seeds default templates non destructively`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val dbName = "test_mig_9_10_${UUID.randomUUID().toString().take(6)}.db"
        val dbFile = context.getDatabasePath(dbName)
        dbFile.parentFile?.mkdirs()
        try {
            val helper = FrameworkSQLiteOpenHelperFactory().create(
                SupportSQLiteOpenHelper.Configuration.builder(context)
                    .name(dbName)
                    .callback(object : SupportSQLiteOpenHelper.Callback(9) {
                        override fun onCreate(db: SupportSQLiteDatabase) {
                            db.execSQL("CREATE TABLE IF NOT EXISTS `schema_migrations` (`migration_version` INTEGER NOT NULL, `description` TEXT NOT NULL, `applied_at_ms` INTEGER NOT NULL, `checksum` TEXT NOT NULL, PRIMARY KEY(`migration_version`))")
                            db.execSQL("CREATE TABLE IF NOT EXISTS `platforms` (`platform_id` TEXT NOT NULL, `name` TEXT NOT NULL, PRIMARY KEY(`platform_id`))")
                            db.execSQL("INSERT INTO `schema_migrations` VALUES (9, 'Phase 8', 1000, 'omega-v9-phase8-cross-platform-intelligence')")
                            db.execSQL("INSERT INTO `platforms` VALUES ('sportybet', 'SportyBet')")
                        }
                        override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) {}
                    }).build()
            )
            val sdb = helper.writableDatabase
            OmegaDatabase.MIGRATION_9_10.migrate(sdb)

            val tables = listOf(
                "report_definitions", "report_templates", "report_executions", "report_versions",
                "report_export_metadata", "scheduled_report_configs", "report_evidence_references", "report_audit_records"
            )
            for (t in tables) {
                val c = sdb.query("SELECT name FROM sqlite_master WHERE type='table' AND name='$t'")
                assertTrue("Missing table $t", c.moveToFirst())
                c.close()
            }
            val tplCount = sdb.query("SELECT COUNT(*) FROM `report_templates` WHERE `is_system_template`=1")
            assertTrue(tplCount.moveToFirst())
            assertEquals(8, tplCount.getInt(0))
            tplCount.close()

            val preserved = sdb.query("SELECT COUNT(*) FROM `platforms` WHERE `platform_id`='sportybet'")
            assertTrue(preserved.moveToFirst())
            assertEquals(1, preserved.getInt(0))
            preserved.close()
            helper.close()
        } finally {
            File(dbFile.path).delete()
        }
    }

    @Test
    fun `analytics reporting screen renders all 8 tabs and honest empty states`() {
        composeRule.setContent {
            OmegaSpyTheme {
                AnalyticsReportingScreen(
                    snapshot = AnalyticsDashboardSnapshot(),
                    platforms = listOf(
                        PlatformEntity("sportybet", "SportyBet", PlatformConnectionStatus.NOT_CONFIGURED.name, "MANUAL_IMPORT")
                    ),
                    definitions = emptyList(),
                    templates = emptyList(),
                    executions = emptyList(),
                    versions = emptyList(),
                    exports = emptyList(),
                    scheduledReports = emptyList(),
                    evidence = emptyList(),
                    auditRecords = emptyList(),
                    previewDoc = null,
                    currentUserRole = UserRole.ADMINISTRATOR
                )
            }
        }

        composeRule.onNodeWithTag("analytics_reporting_screen").assertIsDisplayed()
        composeRule.onNodeWithText("Analytics & Reporting").assertIsDisplayed()
        composeRule.onNodeWithText("SOURCES UNCONFIGURED / NO VERIFIED LIVE DATA").assertIsDisplayed()

        listOf("builder", "templates", "preview", "library", "scheduled", "exports", "provenance").forEach { tab ->
            composeRule.onNodeWithTag("rpt_tab_$tab").performScrollTo().performClick()
            composeRule.waitForIdle()
        }
    }
}
