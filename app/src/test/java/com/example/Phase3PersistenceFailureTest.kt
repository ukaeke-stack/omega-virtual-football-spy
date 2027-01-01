package com.example

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.OmegaDatabase
import com.example.data.model.VirtualCategory
import com.example.data.phase3.EventProcessingPipeline
import com.example.data.phase3.IdentifiedEvent
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class Phase3PersistenceFailureTest {

    @Test
    fun `sqlite persistence failure escapes item handling and rolls back the batch`() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.inMemoryDatabaseBuilder(context, OmegaDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        try {
            OmegaDatabase.seedDayZero(db.openHelper.writableDatabase)
            db.openHelper.writableDatabase.execSQL(
                """
                CREATE TRIGGER fail_normalized_event_insert
                BEFORE INSERT ON normalized_events
                BEGIN
                    SELECT RAISE(ABORT, 'forced persistence failure');
                END
                """.trimIndent()
            )

            val event = IdentifiedEvent(
                platformId = "sportybet",
                sourceEventId = "persistence-failure-1",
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
                rawPayload = """{"id":"persistence-failure-1"}""",
                acquisitionMethod = "AUTHORIZED_API",
                sourceReference = "https://api.example.com"
            )

            var failure: Throwable? = null
            try {
                EventProcessingPipeline(db).processIdentifiedEvents(
                    platformId = "sportybet",
                    categoryIdHint = VirtualCategory.SCHEDULED_VIRTUAL.id,
                    acquisitionMethod = "AUTHORIZED_API",
                    sourceReference = "https://api.example.com",
                    identifiedEvents = listOf(event)
                )
            } catch (t: Throwable) {
                failure = t
            }

            assertNotNull("SQLite write failure must escape the item-level rejection handler", failure)
            assertTrue("Expected the forced SQLite failure, got: $failure", failure?.message?.contains("forced persistence failure") == true)
            assertEquals(0, db.normalizedEventDao().getByCategory(VirtualCategory.SCHEDULED_VIRTUAL.id).size)
            assertEquals(0, db.eventProcessingHistoryDao().getTotalCount())
            assertEquals(0, db.platformDao().getById("sportybet")!!.eventsObservedCount)
        } finally {
            db.close()
        }
    }
}
