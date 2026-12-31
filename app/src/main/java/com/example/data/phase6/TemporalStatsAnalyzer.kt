package com.example.data.phase6

import com.example.data.local.HistoricalEventRecordEntity
import com.example.data.local.TemporalAnalysisResultEntity
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import java.util.UUID
import kotlin.math.abs
import org.json.JSONArray
import org.json.JSONObject

object TemporalStatsAnalyzer {

    private const val LEAKAGE_GUARD_NOTE =
        "Strictly chronological, backward-looking windows only. No future event data is used when computing historical rolling statistics or change-point checks."

    fun analyze(
        executionId: String,
        platformScope: String,
        categoryId: String,
        events: List<HistoricalEventRecordEntity>,
        missingRatePct: Double,
        verifiedCoveragePct: Double,
        config: StatisticalConfig,
        computedAtMs: Long
    ): TemporalAnalysisResultEntity? {
        data class TimedMatch(
            val eventId: String,
            val effectiveMs: Long,
            val isEventKickoffTime: Boolean,
            val totalGoals: Double,
            val homeWin: Boolean,
            val draw: Boolean
        )

        val validTimed = events.mapNotNull { e ->
            val hs = e.homeScore ?: return@mapNotNull null
            val asg = e.awayScore ?: return@mapNotNull null
            val kickoff = e.scheduledKickoffMs
            val effective = when {
                kickoff != null && kickoff > 0L -> kickoff to true
                e.firstObservedAtMs > 0L -> e.firstObservedAtMs to false
                else -> return@mapNotNull null
            }
            TimedMatch(
                eventId = e.historicalEventId,
                effectiveMs = effective.first,
                isEventKickoffTime = effective.second,
                totalGoals = (hs + asg).toDouble(),
                homeWin = hs > asg,
                draw = hs == asg
            )
        }.sortedBy { it.effectiveMs }

        if (validTimed.isEmpty()) return null

        val eventTimeCount = validTimed.count { it.isEventKickoffTime }
        val obsSubCount = validTimed.size - eventTimeCount
        val basis = when {
            obsSubCount == 0 -> "EVENT_KICKOFF"
            eventTimeCount == 0 -> "OBSERVATION_TIME_SUBSTITUTE"
            else -> "MIXED_WITH_OBSERVATION_SUBSTITUTE"
        }

        val w = config.rollingWindowSize.coerceIn(2, 50)
        val rollingArr = JSONArray()
        val rollingMeans = mutableListOf<Double>()

        // Strictly backward-looking rolling window (indices max(0, i-w+1)..i)
        for (i in validTimed.indices) {
            val startIdx = (i - w + 1).coerceAtLeast(0)
            val slice = validTimed.subList(startIdx, i + 1)
            val avg = StatisticalMath.mean(slice.map { it.totalGoals })
            rollingMeans += avg
            if (rollingArr.length() < 60) {
                rollingArr.put(
                    JSONObject()
                        .put("index", i + 1)
                        .put("timestampMs", validTimed[i].effectiveMs)
                        .put("windowCount", slice.size)
                        .put("totalGoals", validTimed[i].totalGoals)
                        .put("rollingMean", round4(avg))
                        .put("timeSource", if (validTimed[i].isEventKickoffTime) "EVENT_TIME" else "OBS_SUB")
                )
            }
        }

        // Volatility: standard deviation of consecutive total-goal deltas
        val deltas = validTimed.zipWithNext { a, b -> b.totalGoals - a.totalGoals }
        val volatility = StatisticalMath.stdDev(deltas)

        // OLS trend slope over sequential event index (x = 0..n-1)
        val slope = computeOlsSlope(validTimed.map { it.totalGoals })

        // Period breakdown grouped by UTC date (yyyy-MM-dd)
        val dateFmt = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply {
            timeZone = TimeZone.getTimeZone("UTC")
        }
        val byPeriod = validTimed.groupBy { dateFmt.format(Date(it.effectiveMs)) }.toSortedMap()
        val periodArr = JSONArray()
        byPeriod.forEach { (dateKey, list) ->
            periodArr.put(
                JSONObject()
                    .put("period", dateKey)
                    .put("count", list.size)
                    .put("meanGoals", round4(StatisticalMath.mean(list.map { it.totalGoals })))
                    .put("drawRatePct", round4(list.count { it.draw } * 100.0 / list.size))
                    .put("homeWinRatePct", round4(list.count { it.homeWin } * 100.0 / list.size))
            )
        }

        // Backward-looking change-point detection comparing prior window [i-2w..i-w) vs trailing [i-w..i)
        val changePoints = JSONArray()
        if (validTimed.size >= w * 2) {
            for (i in (w * 2) until validTimed.size) {
                val priorSlice = validTimed.subList(i - w * 2, i - w).map { it.totalGoals }
                val recentSlice = validTimed.subList(i - w, i).map { it.totalGoals }
                val priorMean = StatisticalMath.mean(priorSlice)
                val recentMean = StatisticalMath.mean(recentSlice)
                val priorSd = StatisticalMath.stdDev(priorSlice).coerceAtLeast(0.5)
                val shiftZ = abs(recentMean - priorMean) / priorSd
                if (shiftZ >= 2.0) {
                    changePoints.put(
                        JSONObject()
                            .put("atIndex", i)
                            .put("timestampMs", validTimed[i].effectiveMs)
                            .put("priorWindowMean", round4(priorMean))
                            .put("trailingWindowMean", round4(recentMean))
                            .put("shiftScore", round4(shiftZ))
                    )
                }
            }
        }

        val (reliability, _) = StatisticalReliability.evaluate(
            sampleSize = validTimed.size,
            missingRatePct = missingRatePct,
            verifiedCoveragePct = verifiedCoveragePct,
            config = config
        )

        return TemporalAnalysisResultEntity(
            temporalId = "temp-${UUID.randomUUID().toString().take(12)}",
            executionId = executionId,
            platformScope = platformScope,
            categoryId = categoryId,
            timestampBasis = basis,
            eventTimeCount = eventTimeCount,
            observationSubstituteCount = obsSubCount,
            sampleSize = validTimed.size,
            windowSize = w,
            trendSlopePerEvent = round4(slope),
            volatilityStdDev = round4(volatility),
            rollingAveragesJson = rollingArr.toString(),
            periodDistributionsJson = periodArr.toString(),
            changePointsJson = changePoints.toString(),
            leakageGuardNote = LEAKAGE_GUARD_NOTE,
            reliabilityRating = reliability.name,
            computedAtMs = computedAtMs
        )
    }

    private fun computeOlsSlope(y: List<Double>): Double {
        if (y.size < 2) return 0.0
        val n = y.size.toDouble()
        val meanX = (n - 1.0) / 2.0
        val meanY = StatisticalMath.mean(y)
        var num = 0.0
        var den = 0.0
        for (i in y.indices) {
            val dx = i - meanX
            num += dx * (y[i] - meanY)
            den += dx * dx
        }
        return if (den == 0.0) 0.0 else num / den
    }
}
