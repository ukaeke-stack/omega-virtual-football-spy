package com.example.data.phase5

import com.example.data.local.AnomalyRecordEntity
import com.example.data.local.HistoricalEventRecordEntity
import org.json.JSONObject
import java.util.Locale
import java.util.UUID

object AnomalyDetector {

    fun detectAnomalies(
        events: List<HistoricalEventRecordEntity>,
        nowMs: Long
    ): List<AnomalyRecordEntity> {
        val anomalies = mutableListOf<AnomalyRecordEntity>()
        val total = events.size
        if (total == 0) return anomalies

        // 1. Check for Extreme Goal Difference (>= 5 goals)
        for (e in events) {
            val h = e.homeScore ?: 0
            val a = e.awayScore ?: 0
            val diff = Math.abs(h - a)
            val tot = h + a

            if (diff >= 5) {
                anomalies.add(
                    AnomalyRecordEntity(
                        anomalyId = "anom-diff-${e.historicalEventId}-${UUID.randomUUID().toString().take(6)}",
                        anomalyType = "EXTREME_GOAL_DIFFERENCE",
                        platformId = e.platformId,
                        categoryId = e.categoryId,
                        eventId = e.historicalEventId,
                        detectionRule = "Rule: Absolute goal difference |Home - Away| >= 5 in 90-minute virtual match.",
                        severity = "SIGNIFICANT",
                        observedValue = "Goal difference of $diff ($h-$a: ${e.homeTeamRaw} vs ${e.awayTeamRaw})",
                        baselineExpectation = "Virtual football historical baseline margin typically <= 3 goals.",
                        detailsJson = JSONObject()
                            .put("homeScore", h)
                            .put("awayScore", a)
                            .put("margin", diff)
                            .put("event", "${e.homeTeamRaw} vs ${e.awayTeamRaw}")
                            .toString(),
                        detectedAtMs = nowMs
                    )
                )
            }

            // 2. High Total Goals Outlier (>= 7 total goals)
            if (tot >= 7) {
                anomalies.add(
                    AnomalyRecordEntity(
                        anomalyId = "anom-tot-${e.historicalEventId}-${UUID.randomUUID().toString().take(6)}",
                        anomalyType = "HIGH_TOTAL_GOALS_OUTLIER",
                        platformId = e.platformId,
                        categoryId = e.categoryId,
                        eventId = e.historicalEventId,
                        detectionRule = "Rule: Total combined goals >= 7 in single virtual football match.",
                        severity = "MODERATE",
                        observedValue = "Total goals = $tot ($h-$a: ${e.homeTeamRaw} vs ${e.awayTeamRaw})",
                        baselineExpectation = "Standard virtual football over/under baseline is 2.5 goals (mean ~2.6).",
                        detailsJson = JSONObject()
                            .put("totalGoals", tot)
                            .put("score", "$h-$a")
                            .toString(),
                        detectedAtMs = nowMs
                    )
                )
            }

            // 3. Negative or zero interval anomaly
            if (e.latestObservedAtMs < e.firstObservedAtMs) {
                anomalies.add(
                    AnomalyRecordEntity(
                        anomalyId = "anom-time-${e.historicalEventId}-${UUID.randomUUID().toString().take(6)}",
                        anomalyType = "NEGATIVE_OBSERVATION_INTERVAL",
                        platformId = e.platformId,
                        categoryId = e.categoryId,
                        eventId = e.historicalEventId,
                        detectionRule = "Rule: latestObservedAtMs < firstObservedAtMs (temporal inversion)",
                        severity = "SIGNIFICANT",
                        observedValue = "Latest observed ${e.latestObservedAtMs} < First observed ${e.firstObservedAtMs}",
                        baselineExpectation = "Observation timestamps must follow strict monotonic chronological sequence.",
                        detailsJson = JSONObject()
                            .put("firstObservedMs", e.firstObservedAtMs)
                            .put("latestObservedMs", e.latestObservedAtMs)
                            .toString(),
                        detectedAtMs = nowMs
                    )
                )
            }
        }

        // 4. Scoreline Frequency Anomaly per Platform/Category (if any single scoreline >= 35% with sample >= 15)
        val grouped = events.groupBy { Pair(it.platformId, it.categoryId) }
        for ((key, groupEvents) in grouped) {
            val (platformId, categoryId) = key
            val groupSize = groupEvents.size
            if (groupSize >= 15) {
                val scoreCounts = mutableMapOf<String, Int>()
                for (e in groupEvents) {
                    val s = "${e.homeScore ?: 0}-${e.awayScore ?: 0}"
                    scoreCounts[s] = (scoreCounts[s] ?: 0) + 1
                }
                for ((sc, cnt) in scoreCounts) {
                    val pct = (cnt.toDouble() / groupSize) * 100.0
                    if (pct >= 35.0) {
                        anomalies.add(
                            AnomalyRecordEntity(
                                anomalyId = "anom-freq-$platformId-$categoryId-$sc-${UUID.randomUUID().toString().take(6)}",
                                anomalyType = "UNUSUAL_SCORELINE_FREQUENCY",
                                platformId = platformId,
                                categoryId = categoryId,
                                eventId = null,
                                detectionRule = "Rule: Single exact scoreline occurrence rate >= 35% in sample of N >= 15.",
                                severity = "MODERATE",
                                observedValue = "Scoreline '$sc' occurred in $cnt of $groupSize matches (${String.format(Locale.US, "%.1f", pct)}%)",
                                baselineExpectation = "Normal virtual football maximum individual scoreline frequency typically <= 15-20%.",
                                detailsJson = JSONObject()
                                    .put("scoreline", sc)
                                    .put("count", cnt)
                                    .put("sampleSize", groupSize)
                                    .put("percentage", pct)
                                    .toString(),
                                detectedAtMs = nowMs
                            )
                        )
                    }
                }
            }
        }

        return anomalies
    }
}
