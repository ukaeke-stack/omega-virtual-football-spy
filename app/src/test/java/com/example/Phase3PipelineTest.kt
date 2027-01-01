package com.example

import android.content.Context
import androidx.room.Room
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.OmegaDatabase
import com.example.data.model.DuplicateType
import com.example.data.model.EventVerificationStatus
import com.example.data.model.IdentityMatchStatus
import com.example.data.model.StandardEventStatus
import com.example.data.model.UserRole
import com.example.data.model.VirtualCategory
import com.example.data.phase3.EventIdentificationEngine
import com.example.data.phase3.EventNormalizationEngine
import com.example.data.phase3.EventProcessingPipeline
import com.example.data.phase3.IdentifiedEvent
import com.example.data.remote.ManualImportValidator
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class Phase3PipelineTest {

    private fun newInMemoryDb(): OmegaDatabase {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.inMemoryDatabaseBuilder(context, OmegaDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        OmegaDatabase.seedDayZero(db.openHelper.writableDatabase)
        return db
    }

    @Test
    fun `identification engine extracts from API JSON, Web JSON-LD, CSV, and JSON while keeping missing fields null`() {
        val apiJson = """
            {
              "events": [
                {
                  "eventId": "api-101",
                  "homeTeam": "Man Utd",
                  "awayTeam": "Arsenal FC",
                  "homeScore": 2,
                  "awayScore": 1,
                  "eventStatus": "FT",
                  "competition": "Virtual Premier League",
                  "scheduledKickoff": "2026-04-01T14:30:00Z",
                  "categoryId": "scheduled_virtual"
                },
                {
                  "eventId": "api-102",
                  "homeTeam": "Chelsea",
                  "awayTeam": "Liverpool"
                }
              ]
            }
        """.trimIndent()
        val apiEvents = EventIdentificationEngine.identifyFromAuthorizedApiJson(
            platformId = "betking",
            rawJson = apiJson,
            sourceReference = "https://api.example.com/virtual",
            defaultCategoryId = VirtualCategory.SCHEDULED_VIRTUAL.id,
            observedAtMs = 1_775_053_800_000L
        )
        assertEquals(2, apiEvents.size)
        assertEquals("api-101", apiEvents[0].sourceEventId)
        assertEquals(2, apiEvents[0].homeScore)
        assertEquals(1, apiEvents[0].awayScore)
        assertNull(apiEvents[1].homeScore)
        assertNull(apiEvents[1].awayScore)
        assertNull(apiEvents[1].competitionRaw)
        assertNull(apiEvents[1].scheduledKickoffRaw)
        assertNull(apiEvents[1].eventStatusRaw)

        val webJsonLd = """
            {
              "sportsEvents": [
                {
                  "identifier": "web-202",
                  "name": "Real Madrid vs Barcelona",
                  "startDate": "2026-04-01T15:00:00Z",
                  "eventStatus": "https://schema.org/EventScheduled",
                  "superEvent": { "name": "Virtual La Liga" }
                }
              ]
            }
        """.trimIndent()
        val webEvents = EventIdentificationEngine.identifyFromPermittedWebPayload(
            platformId = "sportybet",
            payloadJson = webJsonLd,
            sourceReference = "https://sportybet.example.com/virtual",
            defaultCategoryId = VirtualCategory.INSTANT_VIRTUAL.id,
            observedAtMs = 1_775_055_600_000L
        )
        assertEquals(1, webEvents.size)
        assertEquals("Real Madrid", webEvents[0].homeTeamRaw)
        assertEquals("Barcelona", webEvents[0].awayTeamRaw)
        assertEquals("Virtual La Liga", webEvents[0].competitionRaw)
        assertNull(webEvents[0].homeScore)

        val csvPayload = """
            event_id,category_id,home_team,away_team,home_score,away_score,event_status,competition,scheduled_kickoff
            csv-301,efootball,Bayern Munich,Inter Milan,3,0,Completed,eFootball Champions,1775053800
        """.trimIndent()
        val previewCsv = ManualImportValidator.validateAndPreview("CSV", "import.csv", csvPayload, VirtualCategory.E_FOOTBALL.id, false)
        val csvEvents = EventIdentificationEngine.identifyFromValidatedImportRows(
            platformId = "msport",
            rows = previewCsv.validRows,
            format = "CSV",
            sourceReference = "import.csv",
            defaultCategoryId = VirtualCategory.E_FOOTBALL.id
        )
        assertEquals(1, csvEvents.size)
        assertEquals("Bayern Munich", csvEvents[0].homeTeamRaw)
        assertEquals("eFootball Champions", csvEvents[0].competitionRaw)
    }

    @Test
    fun `normalization standardizes names dates statuses scores and preserves raw payloads`() {
        val raw = IdentifiedEvent(
            platformId = "sportybet",
            sourceEventId = "src-norm-1",
            eventName = null,
            homeTeamRaw = "  Man   Utd  ",
            awayTeamRaw = "São Paulo FC",
            scheduledKickoffRaw = "2026-04-01T14:30:00Z",
            observedAtMs = 1_775_053_800_000L,
            scoreRaw = "2-1",
            homeScore = 2,
            awayScore = 1,
            eventStatusRaw = "FT",
            competitionRaw = "Virtual   Premier  League",
            categoryId = VirtualCategory.SCHEDULED_VIRTUAL.id,
            rawPayload = """{"id":"src-norm-1","home":"Man Utd","away":"São Paulo FC"}""",
            acquisitionMethod = "AUTHORIZED_API",
            sourceReference = "https://api.example.com/v1"
        )
        val norm = EventNormalizationEngine.normalize(raw)
        assertEquals("manchester united", norm.homeTeamNormalized)
        assertEquals("sao paulo", norm.awayTeamNormalized)
        assertEquals("Man Utd", norm.homeTeamRaw)
        assertEquals("São Paulo FC", norm.awayTeamRaw)
        assertEquals("virtual premier league", norm.competitionNormalized)
        assertEquals(StandardEventStatus.COMPLETED, norm.eventStatusNormalized)
        assertEquals(1_775_053_800_000L, norm.scheduledKickoffMs)
        assertEquals(64, norm.rawPayloadSha256.length)
        assertEquals(64, norm.normalizedEventChecksum.length)
        assertTrue(norm.rawPayload.contains("São Paulo FC"))
    }

    @Test
    fun `pipeline enforces strict category separation and handles duplicates and lifecycle updates`() = runBlocking {
        val db = newInMemoryDb()
        try {
            val pipeline = EventProcessingPipeline(db)
            val scheduledPayload = """
                {
                  "events": [
                    {
                      "eventId": "evt-shared-id",
                      "categoryId": "scheduled_virtual",
                      "homeTeam": "Arsenal",
                      "awayTeam": "Chelsea",
                      "eventStatus": "Scheduled",
                      "competition": "Virtual Cup",
                      "scheduledKickoff": "2026-04-01T14:00:00Z"
                    }
                  ]
                }
            """.trimIndent()

            // First ingestion -> PARTIALLY_VERIFIED because scheduled fixture has null scores
            val first = pipeline.processAcquiredPayload("sportybet", "AUTHORIZED_API", scheduledPayload, "https://api.example.com", VirtualCategory.SCHEDULED_VIRTUAL.id)
            assertEquals(1, first.recordsNormalized)
            assertEquals(1, first.recordsPartiallyVerified)

            // Same event in DIFFERENT category (instant_virtual) must stay completely separate, NOT duplicate
            val instantPayload = scheduledPayload.replace("scheduled_virtual", "instant_virtual")
            val diffCategory = pipeline.processAcquiredPayload("sportybet", "AUTHORIZED_API", instantPayload, "https://api.example.com", VirtualCategory.INSTANT_VIRTUAL.id)
            assertEquals(1, diffCategory.recordsNormalized)
            assertEquals(0, diffCategory.recordsDuplicated)
            assertEquals(1, db.normalizedEventDao().getByCategory(VirtualCategory.SCHEDULED_VIRTUAL.id).size)
            assertEquals(1, db.normalizedEventDao().getByCategory(VirtualCategory.INSTANT_VIRTUAL.id).size)

            // Identical payload re-ingested in scheduled_virtual -> EXACT_SOURCE_DUPLICATE
            val exactDup = pipeline.processAcquiredPayload("sportybet", "AUTHORIZED_API", scheduledPayload, "https://api.example.com", VirtualCategory.SCHEDULED_VIRTUAL.id)
            assertEquals(1, exactDup.recordsDuplicated)
            val dupLogs = db.duplicateDetectionRecordDao().observeRecent(10).first()
            assertEquals(DuplicateType.EXACT_SOURCE_DUPLICATE.name, dupLogs.first().duplicateType)

            // Lifecycle update (Scheduled -> Completed 2-1) -> REPEATED_OBSERVATION, promotes cleanly to VERIFIED
            val completedPayload = """
                {
                  "events": [
                    {
                      "eventId": "evt-shared-id",
                      "categoryId": "scheduled_virtual",
                      "homeTeam": "Arsenal",
                      "awayTeam": "Chelsea",
                      "homeScore": 2,
                      "awayScore": 1,
                      "eventStatus": "Completed",
                      "competition": "Virtual Cup",
                      "scheduledKickoff": "2026-04-01T14:00:00Z"
                    }
                  ]
                }
            """.trimIndent()
            val updated = pipeline.processAcquiredPayload("sportybet", "AUTHORIZED_API", completedPayload, "https://api.example.com", VirtualCategory.SCHEDULED_VIRTUAL.id)
            assertEquals(1, updated.recordsNormalized)
            assertEquals(1, updated.recordsVerified)

            val storedScheduled = db.normalizedEventDao().getByCategory(VirtualCategory.SCHEDULED_VIRTUAL.id).single()
            assertEquals(2, storedScheduled.observationCount)
            assertEquals(2, storedScheduled.homeScore)
            assertEquals(1, storedScheduled.awayScore)
            assertEquals(EventVerificationStatus.VERIFIED.name, storedScheduled.verificationStatus)
            assertTrue(db.eventVerificationRecordDao().getForEvent(storedScheduled.normalizedEventId).size >= 2)
        } finally {
            db.close()
        }
    }

    @Test
    fun `an exact duplicate of a rejected event cannot count as accepted source data`() = runBlocking {
        val db = newInMemoryDb()
        try {
            val pipeline = EventProcessingPipeline(db)
            val invalidPayload = """
                {
                  "events": [
                    {
                      "eventId": "rejected-duplicate-1",
                      "categoryId": "scheduled_virtual",
                      "homeTeam": "Arsenal",
                      "awayTeam": "Arsenal FC",
                      "homeScore": 1,
                      "awayScore": 0,
                      "eventStatus": "FT",
                      "scheduledKickoff": "2026-04-01T14:00:00Z"
                    }
                  ]
                }
            """.trimIndent()

            val first = pipeline.processAcquiredPayload(
                "sportybet", "AUTHORIZED_API", invalidPayload,
                "https://api.example.com", VirtualCategory.SCHEDULED_VIRTUAL.id
            )
            assertEquals(1, first.recordsRejected)
            assertEquals(0, first.recordsDuplicated)

            val second = pipeline.processAcquiredPayload(
                "sportybet", "AUTHORIZED_API", invalidPayload,
                "https://api.example.com", VirtualCategory.SCHEDULED_VIRTUAL.id
            )
            assertEquals(1, second.recordsRejected)
            assertEquals(0, second.recordsDuplicated)
            assertEquals(0, second.recordsVerified)
            assertEquals(0, second.recordsPartiallyVerified)
            assertEquals(0, db.historicalEventRecordDao().getTotalCount())
            assertEquals(0, db.platformDao().getById("sportybet")!!.eventsObservedCount)
        } finally {
            db.close()
        }
    }

    @Test
    fun `cross platform identity matching creates uncertain review candidates without auto merging and blocks cross category`() = runBlocking {
        val db = newInMemoryDb()
        try {
            val pipeline = EventProcessingPipeline(db)
            val sportyPayload = """
                {
                  "events": [
                    {
                      "eventId": "sb-99",
                      "categoryId": "scheduled_virtual",
                      "homeTeam": "Manchester United FC",
                      "awayTeam": "Liverpool FC",
                      "homeScore": 1,
                      "awayScore": 1,
                      "eventStatus": "FT",
                      "competition": "Virtual Premier League",
                      "scheduledKickoff": "2026-04-01T16:00:00Z"
                    }
                  ]
                }
            """.trimIndent()
            pipeline.processAcquiredPayload("sportybet", "AUTHORIZED_API", sportyPayload, "https://sb.example.com", VirtualCategory.SCHEDULED_VIRTUAL.id)

            // Cross-category on BetKing (efootball) must NOT match scheduled_virtual
            val betkingEfootball = """
                {
                  "events": [
                    {
                      "eventId": "bk-ef-99",
                      "categoryId": "efootball",
                      "homeTeam": "Man Utd",
                      "awayTeam": "Liverpool",
                      "homeScore": 1,
                      "awayScore": 1,
                      "eventStatus": "FT",
                      "competition": "Virtual Premier League",
                      "scheduledKickoff": "2026-04-01T16:00:00Z"
                    }
                  ]
                }
            """.trimIndent()
            val efResult = pipeline.processAcquiredPayload("betking", "AUTHORIZED_API", betkingEfootball, "https://bk.example.com", VirtualCategory.E_FOOTBALL.id)
            assertEquals(0, efResult.recordsRequiringReview)
            assertEquals(0, db.eventIdentityMatchDao().getUncertainCount())

            // Same category (scheduled_virtual) on BetKing -> creates UNCERTAIN_PENDING_REVIEW and keeps separate rows
            val betkingScheduled = betkingEfootball.replace("efootball", "scheduled_virtual").replace("bk-ef-99", "bk-sch-99")
            val schResult = pipeline.processAcquiredPayload("betking", "AUTHORIZED_API", betkingScheduled, "https://bk.example.com", VirtualCategory.SCHEDULED_VIRTUAL.id)
            assertEquals(1, schResult.recordsRequiringReview)
            assertEquals(2, db.normalizedEventDao().getByCategory(VirtualCategory.SCHEDULED_VIRTUAL.id).size)

            val matches = db.eventIdentityMatchDao().observeAll(10).first()
            assertEquals(1, matches.size)
            assertEquals(IdentityMatchStatus.UNCERTAIN_PENDING_REVIEW.name, matches[0].matchStatus)
            assertTrue(matches[0].confidenceScore >= 0.55)
            assertTrue(matches[0].evidenceJson.contains("homeSimilarity"))
        } finally {
            db.close()
        }
    }

    @Test
    fun `verification engine rejects invalid payloads and enforces RBAC on manual review`() = runBlocking {
        val db = newInMemoryDb()
        try {
            val pipeline = EventProcessingPipeline(db)
            val mixedPayload = """
                {
                  "events": [
                    {
                      "eventId": "bad-same-team",
                      "categoryId": "scheduled_virtual",
                      "homeTeam": "Arsenal",
                      "awayTeam": "Arsenal FC",
                      "homeScore": 1,
                      "awayScore": 0,
                      "eventStatus": "FT",
                      "scheduledKickoff": "2026-04-01T14:00:00Z"
                    },
                    {
                      "eventId": "partial-missing-score",
                      "categoryId": "scheduled_virtual",
                      "homeTeam": "Everton",
                      "awayTeam": "Fulham",
                      "eventStatus": "COMPLETED",
                      "competition": "Virtual Cup",
                      "scheduledKickoff": "2026-04-01T14:00:00Z"
                    }
                  ]
                }
            """.trimIndent()

            val res = pipeline.processAcquiredPayload("bet9ja", "AUTHORIZED_API", mixedPayload, "https://b9ja.example.com", VirtualCategory.SCHEDULED_VIRTUAL.id)
            assertEquals(1, res.recordsRejected)
            assertEquals(1, res.recordsPartiallyVerified)

            // Platform count excludes REJECTED events
            val bet9ja = db.platformDao().getById("bet9ja")!!
            assertEquals(1, bet9ja.eventsObservedCount)

            val partialEvent = db.normalizedEventDao().getByCategory(VirtualCategory.SCHEDULED_VIRTUAL.id)
                .first { it.sourceEventId == "partial-missing-score" }

            // READ_ONLY cannot override verification decisions
            val denied = pipeline.reviewNormalizedEvent(
                normalizedEventId = partialEvent.normalizedEventId,
                newStatus = EventVerificationStatus.REJECTED,
                notes = "Unauthorized attempt",
                actorUid = "uid-ro",
                actorRole = UserRole.READ_ONLY
            )
            assertTrue(denied.isFailure)
            assertTrue(denied.exceptionOrNull() is SecurityException)

            // ANALYST requires non-blank notes and logs audit entry
            val approved = pipeline.reviewNormalizedEvent(
                normalizedEventId = partialEvent.normalizedEventId,
                newStatus = EventVerificationStatus.VERIFIED,
                notes = "Verified official source confirmation without score amendment",
                actorUid = "uid-analyst",
                actorRole = UserRole.ANALYST
            ).getOrThrow()
            assertEquals(EventVerificationStatus.VERIFIED.name, approved.verificationStatus)
            val history = db.eventVerificationRecordDao().getForEvent(partialEvent.normalizedEventId)
            assertTrue(history.any { it.isManualOverride && it.reviewerRole == UserRole.ANALYST.wireValue })
        } finally {
            db.close()
        }
    }

    @Test
    fun `transactional rollback restores normalized events, verification records, history, and platform count on failure`() = runBlocking {
        val db = newInMemoryDb()
        try {
            val pipeline = EventProcessingPipeline(db)
            val event = IdentifiedEvent(
                platformId = "sportybet",
                sourceEventId = "tx-rollback-1",
                eventName = "Roma vs Lazio",
                homeTeamRaw = "Roma",
                awayTeamRaw = "Lazio",
                scheduledKickoffRaw = "2026-04-01T18:00:00Z",
                observedAtMs = 1_775_066_400_000L,
                scoreRaw = "1-0",
                homeScore = 1,
                awayScore = 0,
                eventStatusRaw = "FT",
                competitionRaw = "Virtual Serie A",
                categoryId = VirtualCategory.SCHEDULED_VIRTUAL.id,
                rawPayload = """{"id":"tx-rollback-1"}""",
                acquisitionMethod = "AUTHORIZED_API",
                sourceReference = "https://api.example.com"
            )
            var threw = false
            try {
                pipeline.processIdentifiedEvents(
                    platformId = "sportybet",
                    categoryIdHint = VirtualCategory.SCHEDULED_VIRTUAL.id,
                    acquisitionMethod = "AUTHORIZED_API",
                    sourceReference = "https://api.example.com",
                    identifiedEvents = listOf(event),
                    simulateFailureAfterFirstInsert = true
                )
            } catch (_: IllegalStateException) {
                threw = true
            }
            assertTrue(threw)
            assertEquals(0, db.normalizedEventDao().getByCategory(VirtualCategory.SCHEDULED_VIRTUAL.id).size)
            assertEquals(0, db.eventProcessingHistoryDao().getTotalCount())
            assertEquals(0, db.platformDao().getById("sportybet")!!.eventsObservedCount)
        } finally {
            db.close()
        }
    }

    @Test
    fun `migration 3 to 4 preserves v3 platforms and creates all six Phase 3 tables`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val dbName = "migration_test_v3_v4.db"
        context.deleteDatabase(dbName)

        val config = SupportSQLiteOpenHelper.Configuration.builder(context)
            .name(dbName)
            .callback(object : SupportSQLiteOpenHelper.Callback(3) {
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
                    db.execSQL(
                        "CREATE TABLE IF NOT EXISTS `virtual_categories` (`category_id` TEXT NOT NULL PRIMARY KEY, `display_name` TEXT NOT NULL, `description` TEXT NOT NULL, `created_at_ms` INTEGER NOT NULL)"
                    )
                    db.execSQL(
                        "CREATE TABLE IF NOT EXISTS `schema_migrations` (`migration_version` INTEGER NOT NULL PRIMARY KEY, `description` TEXT NOT NULL, `applied_at_ms` INTEGER NOT NULL, `checksum` TEXT NOT NULL)"
                    )
                    db.execSQL("INSERT INTO `platforms` VALUES ('sportybet', 'SportyBet', 'HTTP_REACHABLE', 'AUTHORIZED_API', 'https://example.com', 0, 'IDLE', 'HTTP_REACHABLE_DATA_UNVERIFIED', 35, 0, 'All', NULL, 1000, NULL, '', 1000, 'SPORTSBOOK_VIRTUAL_HUB', 1, 1000, 45)")
                    db.execSQL("INSERT INTO `virtual_categories` VALUES ('scheduled_virtual', 'Scheduled Virtual Football', 'Scheduled', 1000)")
                }

                override fun onUpgrade(
                    db: androidx.sqlite.db.SupportSQLiteDatabase,
                    oldVersion: Int,
                    newVersion: Int
                ) = Unit
            })
            .build()

        val helper = FrameworkSQLiteOpenHelperFactory().create(config)
        val v3Db = helper.writableDatabase
        OmegaDatabase.MIGRATION_3_4.migrate(v3Db)

        val phase3Tables = listOf(
            "normalized_events",
            "source_event_mappings",
            "event_verification_records",
            "event_identity_matches",
            "duplicate_detection_records",
            "event_processing_history"
        )
        phase3Tables.forEach { table ->
            val cursor = v3Db.query("SELECT name FROM sqlite_master WHERE type='table' AND name='$table'")
            assertTrue("Expected table $table to exist after v3->v4 migration", cursor.moveToFirst())
            cursor.close()
        }

        val platformCursor = v3Db.query("SELECT name, connection_status FROM platforms WHERE platform_id='sportybet'")
        assertTrue(platformCursor.moveToFirst())
        assertEquals("SportyBet", platformCursor.getString(0))
        assertEquals("HTTP_REACHABLE", platformCursor.getString(1))
        platformCursor.close()

        val migCursor = v3Db.query("SELECT checksum FROM schema_migrations WHERE migration_version = 4")
        assertTrue(migCursor.moveToFirst())
        assertEquals("omega-v4-phase3-normalization", migCursor.getString(0))
        migCursor.close()

        v3Db.close()
        context.deleteDatabase(dbName)
    }
}
