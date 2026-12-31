package com.example.data.phase9

import com.example.data.local.OmegaDatabase
import com.example.data.local.ReportEvidenceReferenceEntity
import com.example.data.model.EventVerificationStatus
import com.example.data.model.StandardEventStatus
import com.example.data.model.UserRole
import java.util.Locale
import java.util.UUID
import kotlinx.coroutines.flow.first

data class GeneratedReportBundle(
    val document: StructuredReportDocument,
    val evidenceEntities: List<ReportEvidenceReferenceEntity>
)

/**
 * Generates traceable, structured, evidence-backed reports from actual Room v12 data.
 * Never invents missing metrics and explicitly distinguishes Observed Facts, Calculated
 * Statistics, Pattern Discoveries, Cross-Platform Comparisons, Simulated Results, and
 * Unverified Information.
 */
class ReportGeneratorEngine(
    private val db: OmegaDatabase,
    private val dashboardAggregator: AnalyticsDashboardAggregator = AnalyticsDashboardAggregator(db)
) {
    suspend fun generateReport(
        config: ReportConfiguration,
        actorUid: String,
        actorRole: UserRole,
        reportId: String,
        versionNumber: Int,
        executionId: String
    ): GeneratedReportBundle {
        val validationErrors = config.validate()
        require(validationErrors.isEmpty()) {
            validationErrors.joinToString(" ")
        }

        val now = System.currentTimeMillis()
        val versionId = "rver-${UUID.randomUUID().toString().take(12)}"

        val allPlatforms = db.platformDao().getAll()
        val allHistorical = db.historicalEventRecordDao().getAll()

        // Track exclusions deterministically
        var exclPlatform = 0
        var exclCategory = 0
        var exclDate = 0
        var exclVerification = 0
        var exclMissingScores = 0
        var exclDuplicates = 0

        val includedEvents = allHistorical.filter { ev ->
            if (config.platformFilter != null && !ev.platformId.equals(config.platformFilter, true)) {
                exclPlatform++; return@filter false
            }
            if (config.categoryFilter != null && !ev.categoryId.equals(config.categoryFilter, true)) {
                exclCategory++; return@filter false
            }
            val eventTs = ev.scheduledKickoffMs ?: ev.firstObservedAtMs
            if ((config.startDateMs != null && eventTs < config.startDateMs) ||
                (config.endDateMs != null && eventTs > config.endDateMs)
            ) {
                exclDate++; return@filter false
            }
            if (config.verificationStatusFilter != null &&
                !ev.verificationStatus.equals(config.verificationStatusFilter, true)
            ) {
                exclVerification++; return@filter false
            }
            if (ev.verificationStatus == EventVerificationStatus.DUPLICATE.name) {
                exclDuplicates++; return@filter false
            }
            true
        }
        exclMissingScores = includedEvents.count { it.homeScore == null || it.awayScore == null }

        val exclusions = ExclusionBreakdown(
            totalExamined = allHistorical.size,
            totalIncluded = includedEvents.size,
            excludedByPlatform = exclPlatform,
            excludedByCategory = exclCategory,
            excludedByDateRange = exclDate,
            excludedByVerification = exclVerification,
            excludedMissingScores = exclMissingScores,
            excludedDuplicates = exclDuplicates
        )

        val dash = dashboardAggregator.buildSnapshot(
            platformFilter = config.platformFilter,
            categoryFilter = config.categoryFilter,
            startDateMs = config.startDateMs,
            endDateMs = config.endDateMs
        )

        val patternExecs = if (config.includeStatisticalScope || config.reportCategory in listOf(
                ReportCategory.PATTERN_INTELLIGENCE, ReportCategory.COMPREHENSIVE_INTELLIGENCE
            )
        ) db.analysisExecutionHistoryDao().getAll() else emptyList()
        val patternRows = if (patternExecs.isNotEmpty() || config.reportCategory == ReportCategory.PATTERN_INTELLIGENCE) {
            db.patternDiscoveryDao().getAll()
        } else emptyList()
        val seqRows = if (config.reportCategory in listOf(ReportCategory.PATTERN_INTELLIGENCE, ReportCategory.COMPREHENSIVE_INTELLIGENCE)) {
            db.sequenceDiscoveryDao().getAll()
        } else emptyList()

        val statExecs = if (config.includeStatisticalScope || config.reportCategory in listOf(
                ReportCategory.STATISTICAL_INTELLIGENCE, ReportCategory.COMPREHENSIVE_INTELLIGENCE
            )
        ) db.statisticalAnalysisExecutionDao().getAll() else emptyList()
        val bayesRows = if (statExecs.isNotEmpty() || config.reportCategory == ReportCategory.STATISTICAL_INTELLIGENCE) {
            db.bayesianAnalysisResultDao().observeRecent(30).first()
        } else emptyList()
        val mcRows = if (config.includeStatisticalScope || config.reportCategory in listOf(
                ReportCategory.STATISTICAL_INTELLIGENCE, ReportCategory.COMPREHENSIVE_INTELLIGENCE
            )
        ) db.monteCarloSimulationDao().observeRecent(10).first() else emptyList()

        val cpExecs = if (config.includeCrossPlatformScope || config.reportCategory in listOf(
                ReportCategory.CROSS_PLATFORM_INTELLIGENCE, ReportCategory.PLATFORM_COVERAGE, ReportCategory.COMPREHENSIVE_INTELLIGENCE
            )
        ) db.crossPlatformComparisonExecutionDao().observeRecent(20).first() else emptyList()
        val cpDiscs = if (config.includeCrossPlatformScope || config.reportCategory in listOf(
                ReportCategory.CROSS_PLATFORM_INTELLIGENCE, ReportCategory.COMPREHENSIVE_INTELLIGENCE
            )
        ) db.eventDiscrepancyRecordDao().getAll() else emptyList()
        val cpIdentities = if (config.includeCrossPlatformScope || config.reportCategory in listOf(
                ReportCategory.CROSS_PLATFORM_INTELLIGENCE, ReportCategory.COMPREHENSIVE_INTELLIGENCE
            )
        ) db.crossPlatformEventIdentityDao().getActiveApproved() else emptyList()
        val cpCoverage = db.platformCoverageAssessmentDao().getLatestSnapshot()
        val cpCandidates = db.crossPlatformMatchCandidateDao().getUnresolved()

        val jobs = if (config.reportCategory in listOf(ReportCategory.OPERATIONAL_ACTIVITY, ReportCategory.COMPREHENSIVE_INTELLIGENCE)) {
            db.jobExecutionDao().observeAll(100).first()
        } else emptyList()
        val cmdRecords = if (config.reportCategory in listOf(ReportCategory.OPERATIONAL_ACTIVITY, ReportCategory.COMPREHENSIVE_INTELLIGENCE)) {
            db.commandExecutionRecordDao().getRecent(100)
        } else emptyList()
        val integrityReports = if (config.reportCategory in listOf(ReportCategory.DATA_QUALITY_INTEGRITY, ReportCategory.COMPREHENSIVE_INTELLIGENCE)) {
            db.historicalIntegrityReportDao().observeRecent(10).first()
        } else emptyList()

        // Reproducible dataset fingerprint across included sources + config scope
        val canonicalFingerprintSource = buildString {
            append("cat=").append(config.reportCategory.id).append('|')
            append("plat=").append(config.platformFilter ?: "ALL").append('|')
            append("vcat=").append(config.categoryFilter ?: "ALL").append('|')
            append("start=").append(config.startDateMs ?: "NONE").append('|')
            append("end=").append(config.endDateMs ?: "NONE").append('|')
            append("ver=").append(config.verificationStatusFilter ?: "ALL").append('\n')
            includedEvents.map { "${it.historicalEventId}:${it.rawPayloadSha256}:${it.verificationStatus}" }
                .sorted().forEach { append(it).append('\n') }
            patternExecs.take(10).map { it.executionId }.sorted().forEach { append("p:").append(it).append('\n') }
            statExecs.take(10).map { it.executionId }.sorted().forEach { append("s:").append(it).append('\n') }
            cpExecs.take(10).map { it.executionId }.sorted().forEach { append("c:").append(it).append('\n') }
        }
        val fingerprint = Phase9Utils.sha256Hex(canonicalFingerprintSource).take(32)

        // Build evidence references
        val evidenceEntities = mutableListOf<ReportEvidenceReferenceEntity>()
        val evidenceTextRefs = mutableListOf<String>()

        if (config.includeEvidence) {
            includedEvents.take(150).forEach { ev ->
                evidenceEntities.add(
                    ReportEvidenceReferenceEntity(
                        evidenceRefId = "evref-${UUID.randomUUID().toString().take(12)}",
                        reportId = reportId,
                        versionId = versionId,
                        referenceType = "HISTORICAL_EVENT",
                        sourceEntityId = ev.historicalEventId,
                        platformId = ev.platformId,
                        categoryId = ev.categoryId,
                        summaryNote = "${ev.homeTeamRaw} vs ${ev.awayTeamRaw} (${ev.homeScore ?: "?"}-${ev.awayScore ?: "?"}) [${ev.verificationStatus}]",
                        recordedAtMs = now
                    )
                )
            }
            patternExecs.take(20).forEach { px ->
                evidenceEntities.add(
                    ReportEvidenceReferenceEntity(
                        evidenceRefId = "evref-${UUID.randomUUID().toString().take(12)}",
                        reportId = reportId,
                        versionId = versionId,
                        referenceType = "PATTERN_EXECUTION",
                        sourceEntityId = px.executionId,
                        platformId = px.platformFilter,
                        categoryId = px.categoryFilter,
                        summaryNote = "Pattern run [${px.executionStatus}]: ${px.patternsGenerated} patterns",
                        recordedAtMs = now
                    )
                )
                evidenceTextRefs.add("pattern_exec:${px.executionId}")
            }
            statExecs.take(20).forEach { sx ->
                evidenceEntities.add(
                    ReportEvidenceReferenceEntity(
                        evidenceRefId = "evref-${UUID.randomUUID().toString().take(12)}",
                        reportId = reportId,
                        versionId = versionId,
                        referenceType = "STATISTICAL_EXECUTION",
                        sourceEntityId = sx.executionId,
                        platformId = sx.platformFilter,
                        categoryId = sx.categoryFilter,
                        summaryNote = "Stat run [${sx.executionStatus}]: n=${sx.recordsEligible}, rating=${sx.reliabilityRating}",
                        recordedAtMs = now
                    )
                )
                evidenceTextRefs.add("stat_exec:${sx.executionId}")
            }
            cpExecs.take(20).forEach { cx ->
                evidenceEntities.add(
                    ReportEvidenceReferenceEntity(
                        evidenceRefId = "evref-${UUID.randomUUID().toString().take(12)}",
                        reportId = reportId,
                        versionId = versionId,
                        referenceType = "CROSS_PLATFORM_EXECUTION",
                        sourceEntityId = cx.executionId,
                        platformId = cx.platformFilter,
                        categoryId = cx.categoryFilter,
                        summaryNote = "Cross-platform run [${cx.executionStatus}]: ${cx.candidatesFound} candidates",
                        recordedAtMs = now
                    )
                )
                evidenceTextRefs.add("cp_exec:${cx.executionId}")
            }
            mcRows.take(5).forEach { mc ->
                evidenceEntities.add(
                    ReportEvidenceReferenceEntity(
                        evidenceRefId = "evref-${UUID.randomUUID().toString().take(12)}",
                        reportId = reportId,
                        versionId = versionId,
                        referenceType = "MONTE_CARLO",
                        sourceEntityId = mc.simulationId,
                        platformId = mc.platformScope,
                        categoryId = mc.categoryId,
                        summaryNote = "SIMULATED ONLY seed=${mc.randomSeed}, runs=${mc.simulationCount}",
                        recordedAtMs = now
                    )
                )
                evidenceTextRefs.add("mc_sim:${mc.simulationId}")
            }
            evidenceTextRefs.addAll(includedEvents.take(20).map { "hist:${it.historicalEventId}" })
        }

        // Build Findings with explicit semantic contentKind separation
        val findings = mutableListOf<ReportFindingItem>()
        val tables = mutableListOf<ReportTableData>()
        val charts = mutableListOf<ChartSeriesData>()
        val limitations = mutableListOf<String>(
            "Descriptive historical intelligence only — NOT predictive of future virtual football matches.",
            "No betting advice, odds recommendations, or stake guidance are generated or implied.",
            "External platforms without authorized verified feeds remain NOT_CONFIGURED / NO_DATA.",
            "Simulated Monte Carlo outputs are strictly labelled SIMULATED_ONLY_NOT_OBSERVED and never counted as observations."
        )

        val verifiedCompleted = includedEvents.count {
            it.verificationStatus == EventVerificationStatus.VERIFIED.name &&
                it.eventStatusNormalized == StandardEventStatus.COMPLETED.name &&
                it.homeScore != null && it.awayScore != null
        }
        val unverifiedCount = includedEvents.count {
            it.verificationStatus != EventVerificationStatus.VERIFIED.name
        }

        // Status honesty determination
        val hasAnyDataForCategory = when (config.reportCategory) {
            ReportCategory.PLATFORM_COVERAGE -> allPlatforms.isNotEmpty()
            ReportCategory.OPERATIONAL_ACTIVITY -> jobs.isNotEmpty() || cmdRecords.isNotEmpty()
            ReportCategory.DATA_QUALITY_INTEGRITY -> allHistorical.isNotEmpty() || integrityReports.isNotEmpty() || allPlatforms.isNotEmpty()
            ReportCategory.CROSS_PLATFORM_INTELLIGENCE -> includedEvents.isNotEmpty() || cpIdentities.isNotEmpty() || cpCandidates.isNotEmpty()
            ReportCategory.PATTERN_INTELLIGENCE -> patternRows.isNotEmpty() || includedEvents.isNotEmpty()
            ReportCategory.STATISTICAL_INTELLIGENCE -> statExecs.isNotEmpty() || includedEvents.isNotEmpty()
            else -> includedEvents.isNotEmpty() || patternRows.isNotEmpty() || statExecs.isNotEmpty() || jobs.isNotEmpty()
        }

        val status = if (hasAnyDataForCategory && (
                includedEvents.isNotEmpty() ||
                    config.reportCategory in listOf(ReportCategory.PLATFORM_COVERAGE, ReportCategory.OPERATIONAL_ACTIVITY, ReportCategory.DATA_QUALITY_INTEGRITY)
                )
        ) ReportStatus.COMPLETED else ReportStatus.INSUFFICIENT_DATA

        if (status == ReportStatus.INSUFFICIENT_DATA) {
            limitations.add("INSUFFICIENT_DATA: No eligible records matched the selected filters. Configure authorized sources or import verified CSV/JSON archives.")
        }

        // 1. Observed Facts (Historical Vault)
        if (config.includeHistoricalScope || config.reportCategory in listOf(
                ReportCategory.HISTORICAL_DATA, ReportCategory.EVENT_OBSERVATION, ReportCategory.COMPREHENSIVE_INTELLIGENCE
            )
        ) {
            findings.add(
                ReportFindingItem(
                    title = "Historical Events In Scope",
                    contentKind = ReportContentKind.OBSERVED_FACT,
                    metricValue = "${includedEvents.size} events ($verifiedCompleted verified completed)",
                    detail = if (includedEvents.isEmpty()) "INSUFFICIENT_DATA — no archived events matched current scope filters."
                    else "Spanning ${dash.timeCoverageLabel} across ${includedEvents.map { it.platformId }.distinct().size} platform(s).",
                    sampleSize = includedEvents.size,
                    evidenceRef = "table:historical_events"
                )
            )
            if (unverifiedCount > 0) {
                findings.add(
                    ReportFindingItem(
                        title = "Unverified / Pending Events Present",
                        contentKind = ReportContentKind.UNVERIFIED_INFORMATION,
                        metricValue = "$unverifiedCount record(s)",
                        detail = "Records not yet in VERIFIED status are separated from verified statistics.",
                        sampleSize = unverifiedCount
                    )
                )
            }
            if (config.includeTables) {
                tables.add(
                    ReportTableData(
                        id = "tbl-historical-events",
                        title = "Historical Event Records (Observed Facts)",
                        contentKind = ReportContentKind.OBSERVED_FACT,
                        headers = listOf("Event ID", "Platform", "Category", "Fixture", "Score", "Status", "Verification"),
                        rows = includedEvents.take(50).map { ev ->
                            listOf(
                                ev.historicalEventId,
                                ev.platformId,
                                ev.categoryId,
                                "${ev.homeTeamRaw} vs ${ev.awayTeamRaw}",
                                if (ev.homeScore != null && ev.awayScore != null) "${ev.homeScore}-${ev.awayScore}" else "N/A",
                                ev.eventStatusNormalized,
                                ev.verificationStatus
                            )
                        },
                        footnote = if (includedEvents.size > 50) "Preview capped at 50 of ${includedEvents.size} included records; CSV/JSON include full dataset." else "Source: Phase 4 Historical Data Vault."
                    )
                )
            }
            if (config.includeCharts) {
                charts.add(dash.historical.growthSeries)
                charts.add(dash.historical.categoryChart)
                if (dash.historical.scorelineChart.points.isNotEmpty()) charts.add(dash.historical.scorelineChart)
                if (dash.historical.goalDistChart.points.isNotEmpty()) charts.add(dash.historical.goalDistChart)
            }
        }

        // 2. Pattern Discoveries
        if (config.reportCategory in listOf(ReportCategory.PATTERN_INTELLIGENCE, ReportCategory.COMPREHENSIVE_INTELLIGENCE)) {
            findings.add(
                ReportFindingItem(
                    title = "Discovered Historical Patterns",
                    contentKind = ReportContentKind.PATTERN_DISCOVERY,
                    metricValue = "${patternRows.size} pattern(s), ${seqRows.size} sequence(s)",
                    detail = if (patternRows.isEmpty()) "INSUFFICIENT_DATA — run Phase 5 Pattern Intelligence on verified events."
                    else "Reliability breakdown: ${dash.patterns.reliabilityBreakdown.entries.joinToString { "${it.key}=${it.value}" }}.",
                    sampleSize = patternRows.size
                )
            )
            if (config.includeTables && patternRows.isNotEmpty()) {
                tables.add(
                    ReportTableData(
                        id = "tbl-patterns",
                        title = "Pattern Intelligence Discoveries",
                        contentKind = ReportContentKind.PATTERN_DISCOVERY,
                        headers = listOf("Pattern", "Category", "Platform", "Sample", "Freq %", "Confidence"),
                        rows = patternRows.take(30).map { p ->
                            listOf(
                                p.patternName,
                                p.patternCategory,
                                p.platformScope,
                                p.sampleSize.toString(),
                                "%.1f%%".format(Locale.US, p.frequencyPercentage),
                                p.confidenceClassification
                            )
                        }
                    )
                )
            }
            if (config.includeCharts && dash.patterns.discoveryHistoryChart.points.isNotEmpty()) {
                charts.add(dash.patterns.discoveryHistoryChart)
            }
        }

        // 3. Statistical Intelligence & Simulated Results
        if (config.includeStatisticalScope || config.reportCategory in listOf(
                ReportCategory.STATISTICAL_INTELLIGENCE, ReportCategory.COMPREHENSIVE_INTELLIGENCE
            )
        ) {
            findings.add(
                ReportFindingItem(
                    title = "Statistical Analysis Summary",
                    contentKind = ReportContentKind.CALCULATED_STATISTIC,
                    metricValue = "${statExecs.size} execution(s) · Rating: ${dash.statistical.latestReliabilityRating}",
                    detail = "Distributions=${dash.statistical.distributionsCount}, Bayesian=${dash.statistical.bayesianCount}, Temporal=${dash.statistical.temporalCount}, Transitions=${dash.statistical.transitionCount}, Anomalies=${dash.statistical.anomaliesCount}.",
                    sampleSize = statExecs.firstOrNull()?.recordsEligible ?: 0
                )
            )
            if (bayesRows.isNotEmpty() && config.includeTables) {
                tables.add(
                    ReportTableData(
                        id = "tbl-bayesian",
                        title = "Bayesian Posterior Estimates (Calculated Statistics)",
                        contentKind = ReportContentKind.CALCULATED_STATISTIC,
                        headers = listOf("Outcome", "Sample", "Posterior Mean", "95% CI", "Reliability"),
                        rows = bayesRows.take(15).map { b ->
                            listOf(
                                b.eventOutcomeKey,
                                b.sampleSize.toString(),
                                "%.3f".format(Locale.US, b.posteriorMean),
                                "[${"%.3f".format(Locale.US, b.ci95Low)}, ${"%.3f".format(Locale.US, b.ci95High)}]",
                                b.reliabilityRating
                            )
                        }
                    )
                )
            }
            if (mcRows.isNotEmpty()) {
                val latestMc = mcRows.first()
                findings.add(
                    ReportFindingItem(
                        title = "Monte Carlo Bootstrap Simulation (NOT Observed)",
                        contentKind = ReportContentKind.SIMULATED_RESULT,
                        metricValue = "Sim mean goals=${"%.2f".format(Locale.US, latestMc.simulatedMeanTotalGoals)} (${latestMc.simulationCount} trials)",
                        detail = "Seed=${latestMc.randomSeed}, Observed n=${latestMc.observedSampleSize}. Strictly labelled SIMULATED_ONLY_NOT_OBSERVED.",
                        sampleSize = latestMc.observedSampleSize,
                        evidenceRef = "mc_sim:${latestMc.simulationId}"
                    )
                )
            }
            if (config.includeCharts) {
                if (dash.statistical.bayesianChart.points.isNotEmpty()) charts.add(dash.statistical.bayesianChart)
                if (dash.statistical.rollingAvgChart.points.isNotEmpty()) charts.add(dash.statistical.rollingAvgChart)
                if (dash.statistical.transitionChart.matrixLabels.isNotEmpty()) charts.add(dash.statistical.transitionChart)
            }
        }

        // 4. Cross-Platform Intelligence & Platform Coverage
        if (config.includeCrossPlatformScope || config.reportCategory in listOf(
                ReportCategory.CROSS_PLATFORM_INTELLIGENCE, ReportCategory.PLATFORM_COVERAGE, ReportCategory.COMPREHENSIVE_INTELLIGENCE
            )
        ) {
            findings.add(
                ReportFindingItem(
                    title = "Cross-Platform Correlation & Coverage",
                    contentKind = ReportContentKind.CROSS_PLATFORM_COMPARISON,
                    metricValue = "${cpIdentities.size} approved · ${cpCandidates.size} pending · ${cpDiscs.size} discrepancies",
                    detail = "${dash.crossPlatform.verifiedDataPlatforms}/${dash.crossPlatform.registeredPlatforms} platforms DATA_VERIFIED. HTTP 200 reachability is never treated as verified data.",
                    sampleSize = dash.crossPlatform.registeredPlatforms
                )
            )
            if (config.includeTables) {
                tables.add(
                    ReportTableData(
                        id = "tbl-platform-coverage",
                        title = "Platform Coverage & Reliability Matrix",
                        contentKind = ReportContentKind.CROSS_PLATFORM_COMPARISON,
                        headers = listOf("Platform", "Status", "Events", "Coverage Tier", "Reliability"),
                        rows = allPlatforms.map { p ->
                            val cov = cpCoverage.firstOrNull { it.platformId == p.platformId }
                            val cnt = allHistorical.count { it.platformId == p.platformId }
                            listOf(
                                p.name,
                                p.connectionStatus,
                                cnt.toString(),
                                cov?.coverageTier ?: if (cnt == 0) "NO_DATA" else "AVAILABLE",
                                cov?.reliabilityScore?.let { "%.1f".format(Locale.US, it) } ?: "N/A (no data)"
                            )
                        }
                    )
                )
            }
            if (config.includeCharts) {
                charts.add(dash.crossPlatform.coverageChart)
                if (dash.crossPlatform.discrepancyChart.points.isNotEmpty()) charts.add(dash.crossPlatform.discrepancyChart)
                if (dash.crossPlatform.syncChart.points.isNotEmpty()) charts.add(dash.crossPlatform.syncChart)
            }
        }

        // 5. Data Quality & Operational Activity
        if (config.reportCategory in listOf(ReportCategory.DATA_QUALITY_INTEGRITY, ReportCategory.COMPREHENSIVE_INTELLIGENCE)) {
            val latestInt = integrityReports.firstOrNull()
            findings.add(
                ReportFindingItem(
                    title = "Historical Data Quality & Integrity",
                    contentKind = ReportContentKind.OBSERVED_FACT,
                    metricValue = dash.historical.dataQualitySummary,
                    detail = latestInt?.let { "Latest integrity check [${it.status}]: ${it.totalRecordsChecked} checked, ${it.conflictingSourceCount} conflicting." }
                        ?: "No Phase 4 integrity check executed yet.",
                    sampleSize = allHistorical.size
                )
            )
        }

        if (config.reportCategory in listOf(ReportCategory.OPERATIONAL_ACTIVITY, ReportCategory.COMPREHENSIVE_INTELLIGENCE)) {
            findings.add(
                ReportFindingItem(
                    title = "Operational Execution Activity",
                    contentKind = ReportContentKind.OBSERVED_FACT,
                    metricValue = "${dash.operational.succeededJobs} succeeded · ${dash.operational.failedJobs} failed · ${dash.operational.activeSchedules} active schedules",
                    detail = "${dash.operational.totalCommands} commands logged, ${dash.operational.connectionTests} connection tests recorded, ${dash.operational.warningActivities} warnings/errors.",
                    sampleSize = jobs.size
                )
            )
            if (config.includeCharts && dash.operational.executionActivityChart.points.isNotEmpty()) {
                charts.add(dash.operational.executionActivityChart)
            }
        }

        val dataSources = allPlatforms
            .filter { config.platformFilter == null || it.platformId.equals(config.platformFilter, true) }
            .map { "${it.name} (${it.connectionStatus}, method=${it.integrationType})" }

        val methodology = if (config.includeMethodology) {
            "Consolidated strictly from local Room SQLite v${OmegaDatabase.CURRENT_SCHEMA_VERSION} records (Phases 2–10). " +
                "Scope: category=${config.reportCategory.id}, platform=${config.platformFilter ?: "ALL"}, " +
                "virtualCategory=${config.categoryFilter ?: "ALL"}, verification=${config.verificationStatusFilter ?: "ALL"}. " +
                "Observed facts, calculated statistics, pattern discoveries, cross-platform comparisons, simulated Monte Carlo outputs, and unverified records are segregated explicitly. " +
                "Dataset fingerprint SHA-256 prefix: $fingerprint."
        } else {
            "Methodology section omitted by report configuration."
        }

        val reliabilitySummary = when {
            includedEvents.isEmpty() && config.reportCategory !in listOf(
                ReportCategory.PLATFORM_COVERAGE, ReportCategory.OPERATIONAL_ACTIVITY
            ) -> "INSUFFICIENT_DATA (0 eligible historical events)"
            verifiedCompleted >= 50 -> "HIGH_RELIABILITY ($verifiedCompleted verified completed events)"
            verifiedCompleted >= 10 -> "MODERATE_RELIABILITY ($verifiedCompleted verified completed events)"
            verifiedCompleted > 0 -> "LOW_RELIABILITY ($verifiedCompleted verified completed events)"
            else -> "NO_VERIFIED_COMPLETED_EVENTS (${includedEvents.size} total in scope)"
        }

        val executiveSummary = "${config.title} [v$versionNumber, ${status.name}]: " +
            "Examined ${exclusions.totalExamined} historical event(s), included ${exclusions.totalIncluded}, excluded ${exclusions.totalExcluded}. " +
            "Verified platforms: ${dash.crossPlatform.verifiedDataPlatforms}/${dash.crossPlatform.registeredPlatforms}. " +
            "Reliability: $reliabilitySummary."

        val timeValues = includedEvents.map { it.scheduledKickoffMs ?: it.firstObservedAtMs }

        val doc = StructuredReportDocument(
            reportId = reportId,
            versionId = versionId,
            versionNumber = versionNumber,
            executionId = executionId,
            title = ExportSecretSanitizer.redactSecrets(config.title.trim()),
            reportCategory = config.reportCategory,
            status = status,
            config = config,
            datasetFingerprint = fingerprint,
            executiveSummary = executiveSummary,
            dataSources = dataSources,
            methodology = methodology,
            findings = findings,
            tables = tables,
            charts = charts,
            evidenceReferences = evidenceTextRefs.distinct(),
            exclusions = exclusions,
            reliabilitySummary = reliabilitySummary,
            limitations = limitations,
            generatedByUid = actorUid,
            generatedByRole = actorRole.wireValue,
            generatedAtMs = now,
            timeCoverageStartMs = timeValues.minOrNull(),
            timeCoverageEndMs = timeValues.maxOrNull()
        )
        return GeneratedReportBundle(doc, evidenceEntities)
    }
}
