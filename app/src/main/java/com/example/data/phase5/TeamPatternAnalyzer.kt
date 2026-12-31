package com.example.data.phase5

import com.example.data.local.HeadToHeadSummaryEntity
import com.example.data.local.HistoricalEventRecordEntity
import com.example.data.local.TeamIntelligenceProfileEntity
import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale

object TeamPatternAnalyzer {

    fun generateTeamProfiles(
        events: List<HistoricalEventRecordEntity>,
        nowMs: Long
    ): List<TeamIntelligenceProfileEntity> {
        val grouped = mutableMapOf<Triple<String, String, String>, MutableList<HistoricalEventRecordEntity>>()

        for (e in events) {
            val p = e.platformId
            val c = e.categoryId
            val h = e.homeTeamNormalized
            val a = e.awayTeamNormalized

            grouped.getOrPut(Triple(p, c, h)) { mutableListOf() }.add(e)
            grouped.getOrPut(Triple(p, c, a)) { mutableListOf() }.add(e)
        }

        val profiles = mutableListOf<TeamIntelligenceProfileEntity>()

        for ((key, teamEvents) in grouped) {
            val (platformId, categoryId, teamNorm) = key
            val total = teamEvents.size
            if (total == 0) continue

            var homeApps = 0
            var awayApps = 0
            var wins = 0
            var draws = 0
            var losses = 0
            var scored = 0
            var conceded = 0
            var matchesWithGoals = 0
            var matchesWithConceded = 0
            val scorelineCounts = mutableMapOf<String, Int>()
            val recentList = mutableListOf<String>()

            // Sort team events by observation/kickoff time descending
            val sortedEvents = teamEvents.sortedByDescending { it.scheduledKickoffMs ?: it.firstObservedAtMs }

            for (e in sortedEvents) {
                val isHome = e.homeTeamNormalized == teamNorm
                val myScore = if (isHome) e.homeScore ?: 0 else e.awayScore ?: 0
                val oppScore = if (isHome) e.awayScore ?: 0 else e.homeScore ?: 0
                val oppName = if (isHome) e.awayTeamRaw else e.homeTeamRaw

                if (isHome) homeApps++ else awayApps++

                scored += myScore
                conceded += oppScore
                if (myScore > 0) matchesWithGoals++
                if (oppScore > 0) matchesWithConceded++

                val outcome = when {
                    myScore > oppScore -> {
                        wins++
                        "W"
                    }
                    myScore == oppScore -> {
                        draws++
                        "D"
                    }
                    else -> {
                        losses++
                        "L"
                    }
                }

                val scoreStr = "${e.homeScore ?: 0}-${e.awayScore ?: 0}"
                scorelineCounts[scoreStr] = (scorelineCounts[scoreStr] ?: 0) + 1

                if (recentList.size < 5) {
                    recentList.add("$outcome $myScore-$oppScore vs $oppName")
                }
            }

            val avgScored = scored.toDouble() / total
            val avgConceded = conceded.toDouble() / total
            val scoringPct = (matchesWithGoals.toDouble() / total) * 100.0
            val concedingPct = (matchesWithConceded.toDouble() / total) * 100.0

            val topScoresJson = JSONArray()
            scorelineCounts.entries.sortedByDescending { it.value }.take(5).forEach { (sc, cnt) ->
                topScoresJson.put(JSONObject().put("score", sc).put("count", cnt))
            }

            val recentJson = JSONArray(recentList)
            val reliability = PatternConfidenceClassification.evaluate(total).name
            val displayName = sortedEvents.firstOrNull { it.homeTeamNormalized == teamNorm }?.homeTeamRaw
                ?: sortedEvents.firstOrNull { it.awayTeamNormalized == teamNorm }?.awayTeamRaw
                ?: teamNorm.replaceFirstChar { it.uppercase() }

            val profileId = "$platformId|$categoryId|$teamNorm"
            profiles.add(
                TeamIntelligenceProfileEntity(
                    profileId = profileId,
                    platformId = platformId,
                    categoryId = categoryId,
                    teamNormalized = teamNorm,
                    teamDisplayName = displayName,
                    totalEventsRecorded = total,
                    homeAppearances = homeApps,
                    awayAppearances = awayApps,
                    wins = wins,
                    draws = draws,
                    losses = losses,
                    goalsScored = scored,
                    goalsConceded = conceded,
                    averageGoalsScored = avgScored,
                    averageGoalsConceded = avgConceded,
                    mostCommonScorelinesJson = topScoresJson.toString(),
                    scoringFrequencyPercentage = scoringPct,
                    concedingFrequencyPercentage = concedingPct,
                    recentResultsJson = recentJson.toString(),
                    dataCoverageSummary = "$total matches on $platformId ($categoryId)",
                    reliabilityRating = reliability,
                    lastCalculatedAtMs = nowMs
                )
            )
        }

        return profiles
    }

    fun generateHeadToHeadSummaries(
        events: List<HistoricalEventRecordEntity>,
        nowMs: Long
    ): List<HeadToHeadSummaryEntity> {
        val pairs = mutableMapOf<Pair<String, Pair<String, String>>, MutableList<HistoricalEventRecordEntity>>()

        for (e in events) {
            val h = e.homeTeamNormalized
            val a = e.awayTeamNormalized
            if (h == a) continue

            val (teamA, teamB) = if (h < a) Pair(h, a) else Pair(a, h)
            val key = Pair("${e.platformId}|${e.categoryId}", Pair(teamA, teamB))
            pairs.getOrPut(key) { mutableListOf() }.add(e)
        }

        val summaries = mutableListOf<HeadToHeadSummaryEntity>()

        for ((key, pairEvents) in pairs) {
            val (scope, teams) = key
            val parts = scope.split("|")
            val platformId = parts[0]
            val categoryId = parts[1]
            val (teamA, teamB) = teams
            val total = pairEvents.size
            if (total == 0) continue

            var teamAWins = 0
            var teamBWins = 0
            var draws = 0
            var teamAGoals = 0
            var teamBGoals = 0
            val scoreCounts = mutableMapOf<String, Int>()
            val totalGoalsDist = mutableMapOf<Int, Int>()
            val recentMeetings = mutableListOf<String>()

            val sorted = pairEvents.sortedByDescending { it.scheduledKickoffMs ?: it.firstObservedAtMs }

            for (e in sorted) {
                val h = e.homeTeamNormalized
                val homeScore = e.homeScore ?: 0
                val awayScore = e.awayScore ?: 0
                val aScore = if (h == teamA) homeScore else awayScore
                val bScore = if (h == teamB) homeScore else awayScore

                teamAGoals += aScore
                teamBGoals += bScore

                when {
                    aScore > bScore -> teamAWins++
                    aScore == bScore -> draws++
                    else -> teamBWins++
                }

                val sc = "$homeScore-$awayScore"
                scoreCounts[sc] = (scoreCounts[sc] ?: 0) + 1

                val tot = homeScore + awayScore
                totalGoalsDist[tot] = (totalGoalsDist[tot] ?: 0) + 1

                if (recentMeetings.size < 5) {
                    recentMeetings.add("${e.homeTeamRaw} $homeScore - $awayScore ${e.awayTeamRaw}")
                }
            }

            val commonScoresJson = JSONArray()
            scoreCounts.entries.sortedByDescending { it.value }.take(3).forEach { (sc, cnt) ->
                commonScoresJson.put(JSONObject().put("score", sc).put("count", cnt))
            }

            val goalsDistJson = JSONObject()
            totalGoalsDist.forEach { (goals, cnt) -> goalsDistJson.put(goals.toString(), cnt) }

            val h2hId = "$platformId|$categoryId|$teamA|$teamB"
            summaries.add(
                HeadToHeadSummaryEntity(
                    h2hId = h2hId,
                    platformId = platformId,
                    categoryId = categoryId,
                    teamANormalized = teamA,
                    teamBNormalized = teamB,
                    totalMeetings = total,
                    teamAWins = teamAWins,
                    teamBWins = teamBWins,
                    draws = draws,
                    teamAGoals = teamAGoals,
                    teamBGoals = teamBGoals,
                    commonScorelinesJson = commonScoresJson.toString(),
                    totalGoalsDistributionJson = goalsDistJson.toString(),
                    recentMeetingsJson = JSONArray(recentMeetings).toString(),
                    observationCoverage = "$total verified historical meetings",
                    lastCalculatedAtMs = nowMs
                )
            )
        }

        return summaries
    }
}
