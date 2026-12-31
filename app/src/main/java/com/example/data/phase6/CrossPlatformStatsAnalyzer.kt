package com.example.data.phase6

import com.example.data.local.HistoricalEventRecordEntity
import com.example.data.model.VirtualCategory
import kotlin.math.abs

object CrossPlatformStatsAnalyzer {

    /**
     * Compares platforms strictly within the same category (never mixes categories or merges teams).
     */
    fun comparePlatformsWithinCategory(
        events: List<HistoricalEventRecordEntity>,
        categoryId: String,
        config: StatisticalConfig = StatisticalConfig()
    ): List<CrossPlatformStatComparison> {
        val scoped = events.filter {
            it.categoryId == categoryId && it.homeScore != null && it.awayScore != null
        }
        val byPlatform = scoped.groupBy { it.platformId }
        val platforms = byPlatform.keys.sorted()
        val results = mutableListOf<CrossPlatformStatComparison>()
        val minN = config.minComparablePlatformSample

        for (i in platforms.indices) {
            for (j in i + 1 until platforms.size) {
                val pA = platforms[i]
                val pB = platforms[j]
                val listA = byPlatform[pA].orEmpty()
                val listB = byPlatform[pB].orEmpty()
                results += buildComparison(
                    labelA = pA,
                    labelB = pB,
                    comparisonType = "PLATFORM_WITHIN_CATEGORY",
                    scopeContext = categoryId,
                    listA = listA,
                    listB = listB,
                    minN = minN
                )
            }
        }
        return results
    }

    /**
     * Compares virtual football categories separately without ever merging records.
     */
    fun compareCategories(
        events: List<HistoricalEventRecordEntity>,
        platformFilter: String? = null,
        config: StatisticalConfig = StatisticalConfig()
    ): List<CrossPlatformStatComparison> {
        val scoped = events.filter {
            (platformFilter.isNullOrBlank() || platformFilter == "ALL" || it.platformId == platformFilter) &&
                it.homeScore != null && it.awayScore != null
        }
        val categories = listOf(
            VirtualCategory.SCHEDULED_VIRTUAL.id,
            VirtualCategory.INSTANT_VIRTUAL.id,
            VirtualCategory.E_FOOTBALL.id
        )
        val byCat = scoped.groupBy { it.categoryId }
        val results = mutableListOf<CrossPlatformStatComparison>()
        val scopeLabel = if (platformFilter.isNullOrBlank() || platformFilter == "ALL") "ALL_PLATFORMS" else platformFilter

        for (i in categories.indices) {
            for (j in i + 1 until categories.size) {
                val cA = categories[i]
                val cB = categories[j]
                val listA = byCat[cA].orEmpty()
                val listB = byCat[cB].orEmpty()
                if (listA.isEmpty() && listB.isEmpty()) continue
                results += buildComparison(
                    labelA = cA,
                    labelB = cB,
                    comparisonType = "CATEGORY_COMPARISON",
                    scopeContext = scopeLabel,
                    listA = listA,
                    listB = listB,
                    minN = config.minComparablePlatformSample
                )
            }
        }
        return results
    }

    private fun buildComparison(
        labelA: String,
        labelB: String,
        comparisonType: String,
        scopeContext: String,
        listA: List<HistoricalEventRecordEntity>,
        listB: List<HistoricalEventRecordEntity>,
        minN: Int
    ): CrossPlatformStatComparison {
        val nA = listA.size
        val nB = listB.size
        val goalsA = listA.map { (it.homeScore!! + it.awayScore!!).toDouble() }
        val goalsB = listB.map { (it.homeScore!! + it.awayScore!!).toDouble() }
        val meanA = StatisticalMath.mean(goalsA)
        val meanB = StatisticalMath.mean(goalsB)

        val drawA = if (nA == 0) 0.0 else listA.count { it.homeScore!! == it.awayScore!! } * 100.0 / nA
        val drawB = if (nB == 0) 0.0 else listB.count { it.homeScore!! == it.awayScore!! } * 100.0 / nB
        val homeA = if (nA == 0) 0.0 else listA.count { it.homeScore!! > it.awayScore!! } * 100.0 / nA
        val homeB = if (nB == 0) 0.0 else listB.count { it.homeScore!! > it.awayScore!! } * 100.0 / nB

        val outCountsA = outcomeCounts(listA)
        val outCountsB = outcomeCounts(listB)
        val goalCountsA = listA.groupingBy { (it.homeScore!! + it.awayScore!!).toString() }.eachCount()
        val goalCountsB = listB.groupingBy { (it.homeScore!! + it.awayScore!!).toString() }.eachCount()

        val outcomeJsd = StatisticalMath.jensenShannonDivergence(outCountsA, outCountsB)
        val goalJsd = StatisticalMath.jensenShannonDivergence(goalCountsA, goalCountsB)

        val comparable = nA >= minN && nB >= minN
        val warning = when {
            nA == 0 || nB == 0 -> "Not comparable: missing verified observations in one dataset ($labelA=$nA, $labelB=$nB)."
            !comparable -> "Insufficient sample size for reliable comparison (requires n>=$minN each; got $labelA=$nA, $labelB=$nB)."
            abs(nA - nB) > (minOf(nA, nB) * 3) -> "Warning: unbalanced sample sizes ($labelA=$nA vs $labelB=$nB) may skew divergence estimates."
            !hasTimeOverlap(listA, listB) -> "Warning: time ranges do not overlap; observed differences may reflect temporal drift."
            else -> null
        }

        return CrossPlatformStatComparison(
            labelA = labelA,
            labelB = labelB,
            comparisonType = comparisonType,
            scopeContext = scopeContext,
            sampleSizeA = nA,
            sampleSizeB = nB,
            meanGoalsA = round4(meanA),
            meanGoalsB = round4(meanB),
            meanGoalsDiff = round4(meanA - meanB),
            drawRateDiffPct = round4(drawA - drawB),
            homeWinRateDiffPct = round4(homeA - homeB),
            outcomeJsd = round4(outcomeJsd),
            goalDistJsd = round4(goalJsd),
            isComparable = comparable,
            warningMessage = warning
        )
    }

    private fun outcomeCounts(list: List<HistoricalEventRecordEntity>): Map<String, Int> =
        list.groupingBy {
            when {
                it.homeScore!! > it.awayScore!! -> "H"
                it.homeScore == it.awayScore -> "D"
                else -> "A"
            }
        }.eachCount()

    private fun hasTimeOverlap(
        a: List<HistoricalEventRecordEntity>,
        b: List<HistoricalEventRecordEntity>
    ): Boolean {
        val minA = a.minOfOrNull { it.firstObservedAtMs } ?: return false
        val maxA = a.maxOfOrNull { it.firstObservedAtMs } ?: return false
        val minB = b.minOfOrNull { it.firstObservedAtMs } ?: return false
        val maxB = b.maxOfOrNull { it.firstObservedAtMs } ?: return false
        return minA <= maxB && minB <= maxA
    }
}
