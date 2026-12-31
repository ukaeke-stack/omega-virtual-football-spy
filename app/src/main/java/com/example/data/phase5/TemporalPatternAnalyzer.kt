package com.example.data.phase5

import com.example.data.local.HistoricalEventRecordEntity
import com.example.data.local.PatternDiscoveryEntity
import org.json.JSONObject
import java.util.Calendar
import java.util.Locale
import java.util.TimeZone

object TemporalPatternAnalyzer {

    fun analyzeTemporalPatterns(
        events: List<HistoricalEventRecordEntity>,
        platformId: String,
        categoryId: String,
        executionId: String,
        nowMs: Long
    ): List<PatternDiscoveryEntity> {
        val discoveries = mutableListOf<PatternDiscoveryEntity>()
        val total = events.size
        if (total < 5) return discoveries

        val hourlyCounts = IntArray(24)
        val hourlyGoals = IntArray(24)
        val dailyCounts = IntArray(7) // 0=Sunday..6=Saturday
        val utcCalendar = Calendar.getInstance(TimeZone.getTimeZone("UTC"))

        var kickoffTimeUsedCount = 0
        var observationTimeSubstitutedCount = 0

        for (e in events) {
            val hasKickoff = e.scheduledKickoffMs != null && e.scheduledKickoffMs > 0
            val timestamp = if (hasKickoff) {
                kickoffTimeUsedCount++
                e.scheduledKickoffMs!!
            } else {
                observationTimeSubstitutedCount++
                e.firstObservedAtMs
            }

            utcCalendar.timeInMillis = timestamp
            val hour = utcCalendar.get(Calendar.HOUR_OF_DAY)
            val dayOfWeek = utcCalendar.get(Calendar.DAY_OF_WEEK) - 1 // 0=Sunday..6=Saturday

            hourlyCounts[hour]++
            val totGoals = (e.homeScore ?: 0) + (e.awayScore ?: 0)
            hourlyGoals[hour] += totGoals
            dailyCounts[dayOfWeek]++
        }

        // Find peak activity hour
        var peakHour = 0
        var peakHourCount = 0
        for (h in 0 until 24) {
            if (hourlyCounts[h] > peakHourCount) {
                peakHourCount = hourlyCounts[h]
                peakHour = h
            }
        }

        val confidence = PatternConfidenceClassification.evaluate(total)
        val peakPct = (peakHourCount.toDouble() / total) * 100.0

        val timingLabel = if (observationTimeSubstitutedCount > 0) {
            "Kickoff timestamp used for $kickoffTimeUsedCount events; Observation timestamp substituted for $observationTimeSubstitutedCount events (explicitly labelled)."
        } else {
            "Genuine scheduled kickoff timestamps utilized for 100% of examined events."
        }

        val hourlyEvidence = JSONObject()
        for (h in 0 until 24) {
            if (hourlyCounts[h] > 0) {
                val avg = hourlyGoals[h].toDouble() / hourlyCounts[h]
                hourlyEvidence.put(String.format(Locale.US, "%02d:00_UTC", h), "${hourlyCounts[h]} events, avg ${String.format(Locale.US, "%.1f", avg)} goals")
            }
        }

        discoveries.add(
            PatternDiscoveryEntity(
                patternId = "pat-temporal-peak-$platformId-$categoryId-$executionId",
                patternName = "Peak Virtual Schedule Window (${String.format(Locale.US, "%02d:00", peakHour)} UTC)",
                patternCategory = "TEMPORAL",
                platformScope = platformId,
                categoryId = categoryId,
                sampleSize = total,
                occurrencesCount = peakHourCount,
                frequencyPercentage = peakPct,
                dateRangeStartMs = events.minOfOrNull { it.firstObservedAtMs },
                dateRangeEndMs = events.maxOfOrNull { it.firstObservedAtMs },
                discoveredAtMs = nowMs,
                sourceCoverage = "$platformId UTC time distributions",
                verificationCoverage = timingLabel,
                confidenceClassification = confidence.name,
                supportingEvidenceJson = hourlyEvidence.toString(),
                knownLimitations = "Server observation latency may vary from live bookmaker feed broadcast. $timingLabel",
                datasetVersion = "omega-v6-vault",
                executionId = executionId
            )
        )

        return discoveries
    }
}
