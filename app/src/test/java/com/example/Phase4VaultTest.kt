package com.example

import android.content.Context
import androidx.room.Room
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.OmegaDatabase
import com.example.data.local.ObservationSessionEntity
import com.example.data.model.UserRole
import com.example.data.model.VirtualCategory
import com.example.data.phase3.EventProcessingPipeline
import com.example.data.phase3.InactiveObservationSessionException
import com.example.data.phase4.HistoricalVaultManager
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class Phase4VaultTest {

    private fun newInMemoryDb(): OmegaDatabase {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.inMemoryDatabaseBuilder(context, OmegaDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        OmegaDatabase.seedDayZero(db.openHelper.writableDatabase)
        return db
    }


    @Test
    fun `cancelled session cannot commit acquired events or vault observations`() = runBlocking {
        val db = newInMemoryDb()
        try {
            db.observationSessionDao().upsert(
                ObservationSessionEntity(
                    sessionId = "cancelled-session-test",
                    platformId = "sportybet",
                    categoryId = VirtualCategory.SCHEDULED_VIRTUAL.id,
                    observationMethod = "AUTHORIZED_API",
                    startedAtMs = System.currentTimeMillis(),
                    sessionStatus = "CANCELLED",
                    lastActivity = "CANCELLED"
                )
            )
            val payload = """
                {
                  "events": [{
                    "eventId": "cancelled-session-event",
                    "categoryId": "scheduled_virtual",
                    "homeTeam": "North City",
                    "awayTeam": "South United",
                    "homeScore": 1,
                    "awayScore": 0,
                    "eventStatus": "FT",
                    "scheduledKickoff": "2026-04-03T15:00:00Z"
                  }]
                }
            """.trimIndent()

            val failure = runCatching {
                EventProcessingPipeline(db).processAcquiredPayload(
                    "sportybet", "AUTHORIZED_API", payload, "https://api.example.com",
                    VirtualCategory.SCHEDULED_VIRTUAL.id, sessionId = "cancelled-session-test"
                )
            }.exceptionOrNull()

            assertTrue("Inactive session must be rejected", failure is InactiveObservationSessionException)
            assertTrue(db.normalizedEventDao().getByCategory(VirtualCategory.SCHEDULED_VIRTUAL.id).isEmpty())
            assertTrue(db.historicalObservationDao().getAllChronological().isEmpty())
        } finally {
            db.close()
        }
    }

    @Test
    fun `pipeline automatically archives verified events and separate chronological observations into historical vault`() = runBlocking {
        val db = newInMemoryDb()
        try {
            db.observationSessionDao().upsert(
                ObservationSessionEntity(
                    sessionId = "session-vault-test",
                    platformId = "sportybet",
                    categoryId = VirtualCategory.SCHEDULED_VIRTUAL.id,
                    observationMethod = "AUTHORIZED_API",
                    startedAtMs = System.currentTimeMillis(),
                    sessionStatus = "ACTIVE",
                    lastActivity = "TEST"
                )
            )
            val pipeline = EventProcessingPipeline(db)
            val payload1 = """
                {
                  "events": [
                    {
                      "eventId": "vault-evt-1",
                      "categoryId": "scheduled_virtual",
                      "homeTeam": "Real Madrid",
                      "awayTeam": "Barcelona",
                      "homeScore": 0,
                      "awayScore": 0,
                      "eventStatus": "Live",
                      "competition": "El Clasico",
                      "scheduledKickoff": "2026-04-01T20:00:00Z"
                    }
                  ]
                }
            """.trimIndent()

            pipeline.processAcquiredPayload("sportybet", "AUTHORIZED_API", payload1, "https://api.example.com", VirtualCategory.SCHEDULED_VIRTUAL.id, sessionId = "session-vault-test")
            val histEvents = db.historicalEventRecordDao().observeRecent(10).first()
            assertEquals(1, histEvents.size)
            assertEquals("Real Madrid", histEvents[0].homeTeamRaw)
            assertEquals(0, histEvents[0].homeScore)
            assertEquals(1, histEvents[0].observationCount)

            // Simulate a stale denormalized counter: sequence allocation must use
            // persisted observations, not this cached aggregate field.
            db.historicalEventRecordDao().upsert(histEvents[0].copy(observationCount = 0))

            // Subsequent observation with score change (1-0) and FT status
            val payload2 = """
                {
                  "events": [
                    {
                      "eventId": "vault-evt-1",
                      "categoryId": "scheduled_virtual",
                      "homeTeam": "Real Madrid",
                      "awayTeam": "Barcelona",
                      "homeScore": 1,
                      "awayScore": 0,
                      "eventStatus": "FT",
                      "competition": "El Clasico",
                      "scheduledKickoff": "2026-04-01T20:00:00Z"
                    }
                  ]
                }
            """.trimIndent()
            pipeline.processAcquiredPayload("sportybet", "AUTHORIZED_API", payload2, "https://api.example.com/v2", VirtualCategory.SCHEDULED_VIRTUAL.id, sessionId = "session-vault-test")

            val updatedHist = db.historicalEventRecordDao().observeRecent(10).first().single()
            assertEquals(2, updatedHist.observationCount)
            assertEquals(1, updatedHist.homeScore)

            val observations = db.historicalObservationDao().getForEvent(updatedHist.historicalEventId)
            assertEquals(2, observations.size)
            assertTrue("Each observation must retain the acquisition session", observations.all { it.sessionId == "session-vault-test" })
            assertEquals(0, observations[0].homeScore)
            assertEquals(1, observations[1].homeScore)
            assertEquals("https://api.example.com/v2", observations[1].sourceReference)
            assertTrue("Latest observation must retain its own raw payload", observations[1].rawPayload.contains("\"homeScore\":1"))
            assertTrue("Latest observation must retain its own payload hash", observations[1].payloadSha256 != observations[0].payloadSha256)
            assertTrue(observations[1].observedAtMs >= observations[0].observedAtMs)
        } finally {
            db.close()
        }
    }

    @Test
    fun `integrity check detects duplicate observation sequence numbers`() = runBlocking {
        val db = newInMemoryDb()
        try {
            val payload = """
                {
                  "events": [
                    {
                      "eventId": "integrity-sequence-evt",
                      "categoryId": "scheduled_virtual",
                      "homeTeam": "North City",
                      "awayTeam": "South United",
                      "homeScore": 1,
                      "awayScore": 0,
                      "eventStatus": "Live",
                      "scheduledKickoff": "2026-04-03T15:00:00Z"
                    }
                  ]
                }
            """.trimIndent()
            EventProcessingPipeline(db).processAcquiredPayload(
                "sportybet", "AUTHORIZED_API", payload, "https://api.example.com",
                VirtualCategory.SCHEDULED_VIRTUAL.id
            )
            val original = db.historicalObservationDao().getAllChronological().single()
            db.historicalObservationDao().insert(
                original.copy(
                    observationId = "obs-intentional-duplicate-sequence",
                    recordedAtMs = original.recordedAtMs + 1
                )
            )

            val report = HistoricalVaultManager.runIntegrityCheck(db)
            assertEquals("WARNING", report.status)
            assertTrue("Duplicate sequence must be counted as a chronology anomaly", report.chronologicalAnomalyCount > 0)
        } finally {
            db.close()
        }
    }

    @Test
    fun `corrections enforce RBAC and preserve audit trail without overwriting vault records`() = runBlocking {
        val db = newInMemoryDb()
        try {
            val pipeline = EventProcessingPipeline(db)
            val payload = """
                {
                  "events": [
                    {
                      "eventId": "corr-evt-1",
                      "categoryId": "scheduled_virtual",
                      "homeTeam": "Arsenal",
                      "awayTeam": "Chelsea",
                      "homeScore": 2,
                      "awayScore": 1,
                      "eventStatus": "FT",
                      "scheduledKickoff": "2026-04-01T15:00:00Z"
                    }
                  ]
                }
            """.trimIndent()
            pipeline.processAcquiredPayload("betking", "AUTHORIZED_API", payload, "https://bk.example.com", VirtualCategory.SCHEDULED_VIRTUAL.id)
            val histEvent = db.historicalEventRecordDao().observeRecent(10).first().single()

            // READ_ONLY user attempted correction -> denied
            val denied = HistoricalVaultManager.performCorrection(
                db = db,
                historicalEventId = histEvent.historicalEventId,
                fieldName = "status",
                originalValue = "FT",
                correctedValue = "AET",
                reason = "Unauthorized correction attempt",
                actorUid = "uid-ro",
                actorRole = UserRole.READ_ONLY
            )
            assertTrue(denied.isFailure)
            assertTrue(denied.exceptionOrNull() is SecurityException)

            // ANALYST user performs correction -> succeeds with audit log
            val approved = HistoricalVaultManager.performCorrection(
                db = db,
                historicalEventId = histEvent.historicalEventId,
                fieldName = "status",
                originalValue = "FT",
                correctedValue = "COMPLETED",
                reason = "Official league correction bulletin #402",
                actorUid = "uid-analyst",
                actorRole = UserRole.ANALYST
            ).getOrThrow()
            assertEquals("COMPLETED", approved.correctedValue)

            val auditLogs = db.auditTrailDao().observeRecent(10).first()
            assertTrue(auditLogs.any { it.action == "HISTORICAL_CORRECTION" && it.details.contains("bulletin #402") })
        } finally {
            db.close()
        }
    }

    @Test
    fun `integrity check and export generation complete successfully`() = runBlocking {
        val db = newInMemoryDb()
        try {
            val report = HistoricalVaultManager.runIntegrityCheck(db)
            assertEquals("PASSED", report.status)

            val exportJob = HistoricalVaultManager.exportHistoricalData(
                db = db,
                format = "JSON",
                filterPlatform = null,
                filterCategory = null,
                startDateMs = null,
                endDateMs = null
            )
            assertEquals("COMPLETED", exportJob.jobStatus)
            assertEquals("JSON", exportJob.exportFormat)
        } finally {
            db.close()
        }
    }

    @Test
    fun `migration 4 to 5 preserves v4 records and creates Phase 4 historical vault tables`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val dbName = "migration_test_v4_v5.db"
        context.deleteDatabase(dbName)

        val config = SupportSQLiteOpenHelper.Configuration.builder(context)
            .name(dbName)
            .callback(object : SupportSQLiteOpenHelper.Callback(4) {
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
                            `updated_at_ms` INTEGER NOT NULL,
                            `platform_category` TEXT NOT NULL,
                            `is_enabled` INTEGER NOT NULL,
                            `last_reachability_check_ms` INTEGER,
                            `reliability_score` INTEGER NOT NULL
                        )
                        """.trimIndent()
                    )
                    db.execSQL("CREATE TABLE IF NOT EXISTS `virtual_categories` (`category_id` TEXT NOT NULL PRIMARY KEY, `display_name` TEXT NOT NULL, `description` TEXT NOT NULL, `created_at_ms` INTEGER NOT NULL)")
                    db.execSQL("CREATE TABLE IF NOT EXISTS `schema_migrations` (`migration_version` INTEGER NOT NULL PRIMARY KEY, `description` TEXT NOT NULL, `applied_at_ms` INTEGER NOT NULL, `checksum` TEXT NOT NULL)")
                    db.execSQL("INSERT INTO `platforms` VALUES ('sportybet', 'SportyBet', 'HTTP_REACHABLE', 'AUTHORIZED_API', 'https://example.com', 0, 'IDLE', 'HTTP_REACHABLE_DATA_UNVERIFIED', 35, 0, 'All', NULL, 1000, NULL, '', 1000, 'SPORTSBOOK_VIRTUAL_HUB', 1, 1000, 45)")
                    db.execSQL("INSERT INTO `virtual_categories` VALUES ('scheduled_virtual', 'Scheduled Virtual Football', 'Scheduled', 1000)")
                }
                override fun onUpgrade(db: androidx.sqlite.db.SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
            })
            .build()

        val helper = FrameworkSQLiteOpenHelperFactory().create(config)
        val v4Db = helper.writableDatabase
        OmegaDatabase.MIGRATION_4_5.migrate(v4Db)

        val phase4Tables = listOf(
            "historical_event_records",
            "historical_observations",
            "historical_corrections",
            "historical_source_references",
            "historical_integrity_reports",
            "historical_export_jobs"
        )
        phase4Tables.forEach { table ->
            val cursor = v4Db.query("SELECT name FROM sqlite_master WHERE type='table' AND name='$table'")
            assertTrue("Expected Phase 4 table $table to exist after v4->v5 migration", cursor.moveToFirst())
            cursor.close()
        }

        val migCursor = v4Db.query("SELECT checksum FROM schema_migrations WHERE migration_version = 5")
        assertTrue(migCursor.moveToFirst())
        assertEquals("omega-v5-phase4-historical-vault", migCursor.getString(0))
        migCursor.close()

        v4Db.close()
        context.deleteDatabase(dbName)
    }

    @Test
    fun `corrections reject invalid status values and never spoof originalValue when stored score is null`() = runBlocking {
        val db = newInMemoryDb()
        try {
            val pipeline = EventProcessingPipeline(db)
            val payload = """
                {
                  "events": [
                    {
                      "eventId": "null-score-evt-1",
                      "categoryId": "scheduled_virtual",
                      "homeTeam": "Liverpool",
                      "awayTeam": "Everton",
                      "eventStatus": "Scheduled",
                      "scheduledKickoff": "2026-04-02T15:00:00Z"
                    }
                  ]
                }
            """.trimIndent()
            pipeline.processAcquiredPayload("sportybet", "AUTHORIZED_API", payload, "https://sb.example.com", VirtualCategory.SCHEDULED_VIRTUAL.id)
            val histEvent = db.historicalEventRecordDao().observeRecent(10).first().single()

            val invalidStatus = HistoricalVaultManager.performCorrection(
                db = db,
                historicalEventId = histEvent.historicalEventId,
                fieldName = "status",
                originalValue = "SCHEDULED",
                correctedValue = "BOGUS_STATUS",
                reason = "Invalid status attempt",
                actorUid = "uid-analyst",
                actorRole = UserRole.ANALYST
            )
            assertTrue(invalidStatus.isFailure)
            assertTrue(invalidStatus.exceptionOrNull() is IllegalArgumentException)

            val nullScoreFix = HistoricalVaultManager.performCorrection(
                db = db,
                historicalEventId = histEvent.historicalEventId,
                fieldName = "homeScore",
                originalValue = "99", // caller spoof attempt must be ignored
                correctedValue = "2",
                reason = "Official score entry",
                actorUid = "uid-analyst",
                actorRole = UserRole.ANALYST
            ).getOrThrow()
            assertEquals("NULL", nullScoreFix.originalValue)
            assertEquals("2", nullScoreFix.correctedValue)
        } finally {
            db.close()
        }
    }

    @Test
    fun `migration 11 to 12 enforces ON DELETE RESTRICT on vault child tables and preserves rows`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val dbName = "migration_test_v11_v12.db"
        context.deleteDatabase(dbName)

        val config = SupportSQLiteOpenHelper.Configuration.builder(context)
            .name(dbName)
            .callback(object : SupportSQLiteOpenHelper.Callback(11) {
                override fun onCreate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
                    db.execSQL("CREATE TABLE IF NOT EXISTS `platforms` (`platform_id` TEXT NOT NULL PRIMARY KEY, `name` TEXT NOT NULL)")
                    db.execSQL("CREATE TABLE IF NOT EXISTS `virtual_categories` (`category_id` TEXT NOT NULL PRIMARY KEY, `display_name` TEXT NOT NULL)")
                    db.execSQL("CREATE TABLE IF NOT EXISTS `schema_migrations` (`migration_version` INTEGER NOT NULL PRIMARY KEY, `description` TEXT NOT NULL, `applied_at_ms` INTEGER NOT NULL, `checksum` TEXT NOT NULL)")
                    db.execSQL(
                        """
                        CREATE TABLE IF NOT EXISTS `historical_event_records` (
                            `historical_event_id` TEXT NOT NULL PRIMARY KEY,
                            `normalized_event_id` TEXT NOT NULL,
                            `platform_id` TEXT NOT NULL,
                            `category_id` TEXT NOT NULL
                        )
                        """.trimIndent()
                    )
                    db.execSQL(
                        """
                        CREATE TABLE IF NOT EXISTS `historical_observations` (
                            `observation_id` TEXT NOT NULL PRIMARY KEY,
                            `historical_event_id` TEXT NOT NULL,
                            `platform_id` TEXT NOT NULL,
                            `session_id` TEXT,
                            `observation_sequence` INTEGER NOT NULL,
                            `observed_at_ms` INTEGER NOT NULL,
                            `home_score` INTEGER,
                            `away_score` INTEGER,
                            `event_status_raw` TEXT,
                            `event_status_normalized` TEXT NOT NULL,
                            `verification_status` TEXT NOT NULL,
                            `source_reference` TEXT NOT NULL,
                            `raw_payload` TEXT NOT NULL,
                            `payload_sha256` TEXT NOT NULL,
                            `recorded_at_ms` INTEGER NOT NULL,
                            FOREIGN KEY(`historical_event_id`) REFERENCES `historical_event_records`(`historical_event_id`) ON UPDATE NO ACTION ON DELETE CASCADE,
                            FOREIGN KEY(`platform_id`) REFERENCES `platforms`(`platform_id`) ON UPDATE NO ACTION ON DELETE RESTRICT
                        )
                        """.trimIndent()
                    )
                    db.execSQL(
                        """
                        CREATE TABLE IF NOT EXISTS `historical_corrections` (
                            `correction_id` TEXT NOT NULL PRIMARY KEY,
                            `historical_event_id` TEXT NOT NULL,
                            `field_name` TEXT NOT NULL,
                            `original_value` TEXT NOT NULL,
                            `corrected_value` TEXT NOT NULL,
                            `correction_reason` TEXT NOT NULL,
                            `responsible_uid` TEXT NOT NULL,
                            `responsible_role` TEXT NOT NULL,
                            `corrected_at_ms` INTEGER NOT NULL,
                            FOREIGN KEY(`historical_event_id`) REFERENCES `historical_event_records`(`historical_event_id`) ON UPDATE NO ACTION ON DELETE CASCADE
                        )
                        """.trimIndent()
                    )
                    db.execSQL(
                        """
                        CREATE TABLE IF NOT EXISTS `historical_source_references` (
                            `source_ref_id` TEXT NOT NULL PRIMARY KEY,
                            `historical_event_id` TEXT NOT NULL,
                            `platform_id` TEXT NOT NULL,
                            `source_event_id` TEXT,
                            `acquisition_method` TEXT NOT NULL,
                            `source_reference` TEXT NOT NULL,
                            `first_seen_at_ms` INTEGER NOT NULL,
                            `last_seen_at_ms` INTEGER NOT NULL,
                            `payload_sha256` TEXT NOT NULL,
                            FOREIGN KEY(`historical_event_id`) REFERENCES `historical_event_records`(`historical_event_id`) ON UPDATE NO ACTION ON DELETE CASCADE,
                            FOREIGN KEY(`platform_id`) REFERENCES `platforms`(`platform_id`) ON UPDATE NO ACTION ON DELETE RESTRICT
                        )
                        """.trimIndent()
                    )
                    db.execSQL("INSERT INTO `platforms` VALUES ('sportybet', 'SportyBet')")
                    db.execSQL("INSERT INTO `virtual_categories` VALUES ('scheduled_virtual', 'Scheduled Virtual')")
                    db.execSQL("INSERT INTO `historical_event_records` VALUES ('he-1', 'ne-1', 'sportybet', 'scheduled_virtual')")
                    db.execSQL("INSERT INTO `historical_observations` VALUES ('ho-1', 'he-1', 'sportybet', NULL, 1, 1000, 1, 0, 'FT', 'COMPLETED', 'VERIFIED', 'ref', '{}', 'hash', 1000)")
                    db.execSQL("INSERT INTO `historical_corrections` VALUES ('hc-1', 'he-1', 'status', 'LIVE', 'COMPLETED', 'Finalized', 'uid-1', 'ANALYST', 1000)")
                    db.execSQL("INSERT INTO `historical_source_references` VALUES ('hs-1', 'he-1', 'sportybet', 'se-1', 'AUTHORIZED_API', 'ref', 1000, 1000, 'hash')")
                }
                override fun onUpgrade(db: androidx.sqlite.db.SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
            }).build()

        val v11Db = FrameworkSQLiteOpenHelperFactory().create(config).writableDatabase
        OmegaDatabase.MIGRATION_11_12.migrate(v11Db)
        v11Db.execSQL("PRAGMA foreign_keys = ON")

        // Preserved rows check
        v11Db.query("SELECT COUNT(*) FROM historical_observations").use { c ->
            assertTrue(c.moveToFirst())
            assertEquals(1, c.getInt(0))
        }
        v11Db.query("SELECT COUNT(*) FROM historical_corrections").use { c ->
            assertTrue(c.moveToFirst())
            assertEquals(1, c.getInt(0))
        }
        v11Db.query("SELECT COUNT(*) FROM historical_source_references").use { c ->
            assertTrue(c.moveToFirst())
            assertEquals(1, c.getInt(0))
        }

        // Deleting parent event must fail with SQLiteConstraintException (RESTRICT, not CASCADE)
        var restrictEnforced = false
        try {
            v11Db.execSQL("DELETE FROM historical_event_records WHERE historical_event_id = 'he-1'")
        } catch (_: android.database.sqlite.SQLiteConstraintException) {
            restrictEnforced = true
        }
        assertTrue("Expected ON DELETE RESTRICT to block parent delete", restrictEnforced)

        v11Db.query("SELECT checksum FROM schema_migrations WHERE migration_version = 12").use { c ->
            assertTrue(c.moveToFirst())
            assertEquals("omega-v12-vault-restrict", c.getString(0))
        }

        v11Db.close()
        context.deleteDatabase(dbName)
    }
}
