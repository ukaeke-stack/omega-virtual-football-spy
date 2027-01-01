package com.example

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.OmegaDatabase
import com.example.data.model.EventVerificationStatus
import com.example.data.model.IdentityMatchStatus
import com.example.data.model.UserRole
import com.example.data.model.VirtualCategory
import com.example.data.phase3.EventProcessingPipeline
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class Phase3IdentityReviewHistoryTest {

    @Test
    fun `resolving final uncertain identity match archives verification transition`() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.inMemoryDatabaseBuilder(context, OmegaDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        try {
            OmegaDatabase.seedDayZero(db.openHelper.writableDatabase)
            val pipeline = EventProcessingPipeline(db)
            val sportyBetPayload = """
                {
                  "events": [{
                    "eventId": "sb-review-001",
                    "categoryId": "scheduled_virtual",
                    "homeTeam": "Manchester United FC",
                    "awayTeam": "Liverpool FC",
                    "homeScore": 2,
                    "awayScore": 1,
                    "eventStatus": "FT",
                    "competition": "Virtual Premier League",
                    "scheduledKickoff": "2026-04-01T16:00:00Z"
                  }]
                }
            """.trimIndent()
            pipeline.processAcquiredPayload(
                "sportybet", "AUTHORIZED_API", sportyBetPayload,
                "https://sb.example.com", VirtualCategory.SCHEDULED_VIRTUAL.id
            )

            val betKingPayload = """
                {
                  "events": [{
                    "eventId": "bk-review-001",
                    "categoryId": "scheduled_virtual",
                    "homeTeam": "Man Utd",
                    "awayTeam": "Liverpool",
                    "homeScore": 2,
                    "awayScore": 1,
                    "eventStatus": "FT",
                    "competition": "Virtual Premier League",
                    "scheduledKickoff": "2026-04-01T16:00:00Z"
                  }]
                }
            """.trimIndent()
            val result = pipeline.processAcquiredPayload(
                "betking", "AUTHORIZED_API", betKingPayload,
                "https://bk.example.com", VirtualCategory.SCHEDULED_VIRTUAL.id
            )
            assertEquals(1, result.recordsRequiringReview)

            val match = db.eventIdentityMatchDao().observeAll(10).first().single()
            assertEquals(IdentityMatchStatus.UNCERTAIN_PENDING_REVIEW.name, match.matchStatus)
            val candidate = db.normalizedEventDao().getById(match.candidateEventId)!!
            assertEquals(EventVerificationStatus.REQUIRES_REVIEW.name, candidate.verificationStatus)

            val historyBefore = db.historicalEventRecordDao().getByNormalizedId(candidate.normalizedEventId)!!
            val observationsBefore = db.historicalObservationDao().getForEvent(historyBefore.historicalEventId)
            assertEquals(1, observationsBefore.size)

            val reviewed = pipeline.reviewIdentityMatch(
                matchId = match.matchId,
                confirmed = true,
                notes = "Reviewed source event identifiers and kickoff evidence.",
                actorUid = "uid-analyst",
                actorRole = UserRole.ANALYST
            ).getOrThrow()

            assertEquals(IdentityMatchStatus.CONFIRMED_MATCH.name, reviewed.matchStatus)
            val currentCandidate = db.normalizedEventDao().getById(candidate.normalizedEventId)!!
            assertEquals(EventVerificationStatus.VERIFIED.name, currentCandidate.verificationStatus)

            val historyAfter = db.historicalEventRecordDao().getByNormalizedId(candidate.normalizedEventId)!!
            assertEquals(EventVerificationStatus.VERIFIED.name, historyAfter.verificationStatus)
            assertEquals(2, historyAfter.observationCount)
            val observationsAfter = db.historicalObservationDao().getForEvent(historyAfter.historicalEventId)
            assertEquals(2, observationsAfter.size)
            assertEquals(EventVerificationStatus.REQUIRES_REVIEW.name, observationsAfter.first().verificationStatus)
            assertEquals(EventVerificationStatus.VERIFIED.name, observationsAfter.last().verificationStatus)

            val verificationRecords = db.eventVerificationRecordDao().getForEvent(candidate.normalizedEventId)
            assertTrue(verificationRecords.any {
                it.previousStatus == EventVerificationStatus.REQUIRES_REVIEW.name &&
                    it.resultingStatus == EventVerificationStatus.VERIFIED.name &&
                    it.isManualOverride
            })
        } finally {
            db.close()
        }
    }
}
