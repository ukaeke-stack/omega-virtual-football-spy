package com.example

import com.example.data.domain.OmegaCommandProcessor
import com.example.data.local.PlatformEntity
import com.example.data.model.CommandExecutionStatus
import com.example.data.model.PlatformConnectionStatus
import com.example.data.model.VirtualCategory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class OmegaCommandProcessorTest {

    private val samplePlatforms = listOf(
        PlatformEntity("sportybet", "SportyBet", PlatformConnectionStatus.NOT_CONFIGURED.name, "MANUAL"),
        PlatformEntity("betking", "BetKing", PlatformConnectionStatus.NOT_CONFIGURED.name, "MANUAL"),
        PlatformEntity("bet9ja", "Bet9ja", PlatformConnectionStatus.NOT_CONFIGURED.name, "MANUAL"),
        PlatformEntity("msport", "MSport", PlatformConnectionStatus.NOT_CONFIGURED.name, "MANUAL")
    )

    @Test
    fun `empty command is rejected as INVALID`() {
        val result = OmegaCommandProcessor.evaluate(
            rawInput = "   ",
            platforms = samplePlatforms,
            totalObservations = 0,
            todayObservations = 0,
            recentErrorsCount = 0,
            recentActivities = emptyList(),
            previousCommandsCount = 0
        )
        assertEquals(CommandExecutionStatus.INVALID, result.executionStatus)
        assertEquals("EMPTY_INPUT", result.interpretedIntent)
    }

    @Test
    fun `betting or prediction commands are rejected by charter`() {
        val result = OmegaCommandProcessor.evaluate(
            rawInput = "Predict guaranteed winning odds for SportyBet",
            platforms = samplePlatforms,
            totalObservations = 0,
            todayObservations = 0,
            recentErrorsCount = 0,
            recentActivities = emptyList(),
            previousCommandsCount = 0
        )
        assertEquals(CommandExecutionStatus.INVALID, result.executionStatus)
        assertEquals("PROHIBITED_BETTING_OR_PREDICTION", result.interpretedIntent)
        assertEquals("SportyBet", result.targetPlatform)
    }

    @Test
    fun `platform inspection executes with real registry counts`() {
        val result = OmegaCommandProcessor.evaluate(
            rawInput = "Inspect Bet9ja connection status",
            platforms = samplePlatforms,
            totalObservations = 0,
            todayObservations = 0,
            recentErrorsCount = 0,
            recentActivities = emptyList(),
            previousCommandsCount = 2
        )
        assertEquals(CommandExecutionStatus.EXECUTED, result.executionStatus)
        assertEquals("Bet9ja", result.targetPlatform)
        assertTrue(result.resultSummary.contains("Bet9ja: Not configured"))
    }

    @Test
    fun `pattern intelligence command executes in Phase 5 with real counters`() {
        val result = OmegaCommandProcessor.evaluate(
            rawInput = "Find recurring score patterns in the historical vault",
            platforms = samplePlatforms,
            totalObservations = 0,
            todayObservations = 0,
            recentErrorsCount = 0,
            recentActivities = emptyList(),
            previousCommandsCount = 0,
            vaultEventsTotal = 12,
            patternsCount = 4,
            teamsCount = 6,
            sequencesCount = 2
        )
        assertEquals(CommandExecutionStatus.EXECUTED, result.executionStatus)
        assertEquals("PATTERN_INTELLIGENCE_QUERY", result.interpretedIntent)
        assertTrue(result.resultSummary.contains("4 discovered patterns"))
    }

    @Test
    fun `today observation query detects platform category and timeframe`() {
        val result = OmegaCommandProcessor.evaluate(
            rawInput = "Show all scheduled virtual events observed on MSport today",
            platforms = samplePlatforms,
            totalObservations = 0,
            todayObservations = 0,
            recentErrorsCount = 0,
            recentActivities = emptyList(),
            previousCommandsCount = 0
        )
        assertEquals(CommandExecutionStatus.PARTIAL_PHASE_1, result.executionStatus)
        assertEquals("MSport", result.targetPlatform)
        assertEquals(VirtualCategory.SCHEDULED_VIRTUAL.displayName, result.targetCategory)
        assertEquals("TODAY", result.targetTimeframe)
    }

    @Test
    fun `acquisition session command reports real session and import counters`() {
        val result = OmegaCommandProcessor.evaluate(
            rawInput = "Show observation session and import status for SportyBet",
            platforms = samplePlatforms,
            totalObservations = 0,
            todayObservations = 0,
            recentErrorsCount = 0,
            recentActivities = emptyList(),
            previousCommandsCount = 1,
            activeSessionsCount = 2,
            importJobsCount = 3
        )
        assertEquals(CommandExecutionStatus.EXECUTED, result.executionStatus)
        assertEquals("ACQUISITION_OPERATIONS_STATUS", result.interpretedIntent)
        assertTrue(result.resultSummary.contains("2 open session(s)"))
        assertTrue(result.resultSummary.contains("3 manual import job(s)"))
    }

    @Test
    fun `phase 3 verification duplicate match and statistics commands report real counters`() {
        val pending = OmegaCommandProcessor.evaluate(
            rawInput = "Show pending event verification",
            platforms = samplePlatforms,
            totalObservations = 0,
            todayObservations = 0,
            recentErrorsCount = 0,
            recentActivities = emptyList(),
            previousCommandsCount = 0,
            pendingVerificationEventsCount = 3,
            requiresReviewEventsCount = 2
        )
        assertEquals(CommandExecutionStatus.EXECUTED, pending.executionStatus)
        assertEquals("PENDING_EVENT_VERIFICATION_QUERY", pending.interpretedIntent)
        assertTrue(pending.resultSummary.contains("5 event(s)"))

        val dups = OmegaCommandProcessor.evaluate(
            rawInput = "Find duplicate events",
            platforms = samplePlatforms,
            totalObservations = 0,
            todayObservations = 0,
            recentErrorsCount = 0,
            recentActivities = emptyList(),
            previousCommandsCount = 0,
            duplicateRecordsCount = 4
        )
        assertEquals(CommandExecutionStatus.EXECUTED, dups.executionStatus)
        assertEquals("DUPLICATE_DETECTION_QUERY", dups.interpretedIntent)
        assertTrue(dups.resultSummary.contains("4 duplicate/repeated"))

        val stats = OmegaCommandProcessor.evaluate(
            rawInput = "Show event processing statistics",
            platforms = samplePlatforms,
            totalObservations = 0,
            todayObservations = 0,
            recentErrorsCount = 0,
            recentActivities = emptyList(),
            previousCommandsCount = 0,
            normalizedEventsTotal = 10,
            verifiedEventsCount = 7,
            processingRunsCount = 4,
            processingSuccessRatePct = 75
        )
        assertEquals(CommandExecutionStatus.EXECUTED, stats.executionStatus)
        assertEquals("EVENT_PROCESSING_STATISTICS", stats.interpretedIntent)
        assertTrue(stats.resultSummary.contains("4 pipeline run(s), 75% success rate"))
    }
}
