package com.example.data.phase9

import java.security.MessageDigest
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import org.json.JSONArray
import org.json.JSONObject

enum class ReportCategory(val id: String, val label: String, val shortLabel: String) {
    HISTORICAL_DATA("HISTORICAL_DATA", "Historical Data Report", "Historical"),
    PATTERN_INTELLIGENCE("PATTERN_INTELLIGENCE", "Pattern Intelligence Report", "Patterns"),
    STATISTICAL_INTELLIGENCE("STATISTICAL_INTELLIGENCE", "Statistical Intelligence Report", "Statistical"),
    CROSS_PLATFORM_INTELLIGENCE("CROSS_PLATFORM_INTELLIGENCE", "Cross-Platform Intelligence Report", "Cross-Platform"),
    PLATFORM_COVERAGE("PLATFORM_COVERAGE", "Platform Coverage Report", "Coverage"),
    EVENT_OBSERVATION("EVENT_OBSERVATION", "Event and Observation Report", "Events & Obs"),
    DATA_QUALITY_INTEGRITY("DATA_QUALITY_INTEGRITY", "Data Quality and Integrity Report", "Data Quality"),
    OPERATIONAL_ACTIVITY("OPERATIONAL_ACTIVITY", "Operational Activity Report", "Operations"),
    COMPREHENSIVE_INTELLIGENCE("COMPREHENSIVE_INTELLIGENCE", "Comprehensive Intelligence Report", "Comprehensive");

    companion object {
        fun fromRaw(raw: String?): ReportCategory =
            entries.firstOrNull { it.id.equals(raw, ignoreCase = true) || it.name.equals(raw, ignoreCase = true) }
                ?: COMPREHENSIVE_INTELLIGENCE
    }
}

enum class ReportOutputFormat(val id: String, val label: String, val extension: String, val mimeType: String) {
    CSV("CSV", "CSV", "csv", "text/csv"),
    JSON("JSON", "JSON", "json", "application/json"),
    PDF("PDF", "PDF", "pdf", "application/pdf"),
    HTML("HTML", "HTML", "html", "text/html");

    companion object {
        fun fromRaw(raw: String?): ReportOutputFormat =
            entries.firstOrNull { it.id.equals(raw, ignoreCase = true) || it.name.equals(raw, ignoreCase = true) }
                ?: JSON
    }
}

enum class ReportStatus(val label: String) {
    RUNNING("Running"),
    COMPLETED("Completed"),
    INSUFFICIENT_DATA("Insufficient Data"),
    FAILED("Failed");

    companion object {
        fun fromRaw(raw: String?): ReportStatus =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: COMPLETED
    }
}

enum class ReportContentKind(val label: String) {
    OBSERVED_FACT("Observed Fact"),
    CALCULATED_STATISTIC("Calculated Statistic"),
    PATTERN_DISCOVERY("Pattern Discovery"),
    CROSS_PLATFORM_COMPARISON("Cross-Platform Comparison"),
    SIMULATED_RESULT("Simulated Only (Not Observed)"),
    UNVERIFIED_INFORMATION("Unverified Information")
}

data class ReportConfiguration(
    val title: String = "Comprehensive Intelligence Report",
    val reportCategory: ReportCategory = ReportCategory.COMPREHENSIVE_INTELLIGENCE,
    val platformFilter: String? = null,
    val categoryFilter: String? = null,
    val startDateMs: Long? = null,
    val endDateMs: Long? = null,
    val verificationStatusFilter: String? = null,
    val includeHistoricalScope: Boolean = true,
    val includeStatisticalScope: Boolean = true,
    val includeCrossPlatformScope: Boolean = true,
    val includeCharts: Boolean = true,
    val includeTables: Boolean = true,
    val includeEvidence: Boolean = true,
    val includeMethodology: Boolean = true,
    val outputFormat: ReportOutputFormat = ReportOutputFormat.PDF,
    val templateId: String? = null,
    val reportIdOverride: String? = null
) {
    fun validate(): List<String> {
        val errors = mutableListOf<String>()
        if (title.isBlank()) errors.add("Report title cannot be empty.")
        if (title.length > 140) errors.add("Report title must be 140 characters or fewer.")
        if (startDateMs != null && endDateMs != null && startDateMs > endDateMs) {
            errors.add("Start date must be before or equal to end date.")
        }
        return errors
    }

    fun toJsonString(): String = JSONObject().apply {
        put("title", title)
        put("reportCategory", reportCategory.id)
        put("platformFilter", platformFilter ?: JSONObject.NULL)
        put("categoryFilter", categoryFilter ?: JSONObject.NULL)
        put("startDateMs", startDateMs ?: JSONObject.NULL)
        put("endDateMs", endDateMs ?: JSONObject.NULL)
        put("verificationStatusFilter", verificationStatusFilter ?: JSONObject.NULL)
        put("includeHistoricalScope", includeHistoricalScope)
        put("includeStatisticalScope", includeStatisticalScope)
        put("includeCrossPlatformScope", includeCrossPlatformScope)
        put("includeCharts", includeCharts)
        put("includeTables", includeTables)
        put("includeEvidence", includeEvidence)
        put("includeMethodology", includeMethodology)
        put("outputFormat", outputFormat.id)
        put("templateId", templateId ?: JSONObject.NULL)
    }.toString()

    companion object {
        fun fromJsonString(jsonStr: String): ReportConfiguration {
            return runCatching {
                val o = JSONObject(jsonStr)
                ReportConfiguration(
                    title = o.optString("title", "Intelligence Report").ifBlank { "Intelligence Report" },
                    reportCategory = ReportCategory.fromRaw(o.optString("reportCategory", "COMPREHENSIVE_INTELLIGENCE")),
                    platformFilter = o.optString("platformFilter").takeIf { it.isNotBlank() && it != "null" },
                    categoryFilter = o.optString("categoryFilter").takeIf { it.isNotBlank() && it != "null" },
                    startDateMs = if (o.has("startDateMs") && !o.isNull("startDateMs")) o.optLong("startDateMs") else null,
                    endDateMs = if (o.has("endDateMs") && !o.isNull("endDateMs")) o.optLong("endDateMs") else null,
                    verificationStatusFilter = o.optString("verificationStatusFilter").takeIf { it.isNotBlank() && it != "null" },
                    includeHistoricalScope = o.optBoolean("includeHistoricalScope", true),
                    includeStatisticalScope = o.optBoolean("includeStatisticalScope", true),
                    includeCrossPlatformScope = o.optBoolean("includeCrossPlatformScope", true),
                    includeCharts = o.optBoolean("includeCharts", true),
                    includeTables = o.optBoolean("includeTables", true),
                    includeEvidence = o.optBoolean("includeEvidence", true),
                    includeMethodology = o.optBoolean("includeMethodology", true),
                    outputFormat = ReportOutputFormat.fromRaw(o.optString("outputFormat", "PDF")),
                    templateId = o.optString("templateId").takeIf { it.isNotBlank() && it != "null" }
                )
            }.getOrDefault(ReportConfiguration())
        }
    }
}

data class ChartDataPoint(
    val label: String,
    val value: Double,
    val secondaryValue: Double? = null,
    val lowBound: Double? = null,
    val highBound: Double? = null,
    val sampleSize: Int = 0,
    val note: String = ""
)

data class ChartSeriesData(
    val id: String,
    val title: String,
    val chartType: String, // BAR, LINE, CREDIBLE_INTERVAL, MATRIX
    val unitLabel: String,
    val sampleSize: Int,
    val legend: String,
    val disclaimer: String = "Descriptive historical visualization only; non-predictive.",
    val points: List<ChartDataPoint> = emptyList(),
    val matrixLabels: List<String> = emptyList(),
    val matrixValues: List<List<Double>> = emptyList()
)

data class ReportTableData(
    val id: String,
    val title: String,
    val contentKind: ReportContentKind,
    val headers: List<String>,
    val rows: List<List<String>>,
    val footnote: String = ""
)

data class ReportFindingItem(
    val title: String,
    val contentKind: ReportContentKind,
    val metricValue: String,
    val detail: String,
    val sampleSize: Int = 0,
    val evidenceRef: String = ""
)

data class ExclusionBreakdown(
    val totalExamined: Int = 0,
    val totalIncluded: Int = 0,
    val excludedByPlatform: Int = 0,
    val excludedByCategory: Int = 0,
    val excludedByDateRange: Int = 0,
    val excludedByVerification: Int = 0,
    val excludedMissingScores: Int = 0,
    val excludedDuplicates: Int = 0
) {
    val totalExcluded: Int
        get() = (totalExamined - totalIncluded).coerceAtLeast(0)

    fun toJsonString(): String = JSONObject().apply {
        put("totalExamined", totalExamined)
        put("totalIncluded", totalIncluded)
        put("totalExcluded", totalExcluded)
        put("excludedByPlatform", excludedByPlatform)
        put("excludedByCategory", excludedByCategory)
        put("excludedByDateRange", excludedByDateRange)
        put("excludedByVerification", excludedByVerification)
        put("excludedMissingScores", excludedMissingScores)
        put("excludedDuplicates", excludedDuplicates)
    }.toString()
}

data class StructuredReportDocument(
    val reportId: String,
    val versionId: String,
    val versionNumber: Int,
    val executionId: String,
    val title: String,
    val reportCategory: ReportCategory,
    val status: ReportStatus,
    val config: ReportConfiguration,
    val datasetFingerprint: String,
    val executiveSummary: String,
    val dataSources: List<String>,
    val methodology: String,
    val findings: List<ReportFindingItem>,
    val tables: List<ReportTableData>,
    val charts: List<ChartSeriesData>,
    val evidenceReferences: List<String>,
    val exclusions: ExclusionBreakdown,
    val reliabilitySummary: String,
    val limitations: List<String>,
    val generatedByUid: String,
    val generatedByRole: String,
    val generatedAtMs: Long,
    val timeCoverageStartMs: Long?,
    val timeCoverageEndMs: Long?
) {
    fun toJsonObject(): JSONObject = JSONObject().apply {
        put("schemaVersion", "omega.report.v9.1")
        put("reportId", reportId)
        put("versionId", versionId)
        put("versionNumber", versionNumber)
        put("executionId", executionId)
        put("title", ExportSecretSanitizer.redactSecrets(title))
        put("reportCategory", reportCategory.id)
        put("status", status.name)
        put("datasetFingerprint", datasetFingerprint)
        put("generatedAtMs", generatedAtMs)
        put("generatedAtIso", Phase9Utils.formatIsoUtc(generatedAtMs))
        put("generatedByUid", generatedByUid)
        put("generatedByRole", generatedByRole)
        put("timeCoverageStartMs", timeCoverageStartMs ?: JSONObject.NULL)
        put("timeCoverageEndMs", timeCoverageEndMs ?: JSONObject.NULL)
        put("reportConfig", JSONObject(ExportSecretSanitizer.redactSecrets(config.toJsonString())))
        put("executiveSummary", ExportSecretSanitizer.redactSecrets(executiveSummary))
        put("dataSources", JSONArray(dataSources.map { ExportSecretSanitizer.redactSecrets(it) }))
        put("methodology", ExportSecretSanitizer.redactSecrets(methodology))
        put("reliabilitySummary", ExportSecretSanitizer.redactSecrets(reliabilitySummary))
        put("exclusions", JSONObject(exclusions.toJsonString()))
        put("limitations", JSONArray(limitations.map { ExportSecretSanitizer.redactSecrets(it) }))
        put("evidenceReferences", JSONArray(evidenceReferences.map { ExportSecretSanitizer.redactSecrets(it) }))
        put("findings", JSONArray().apply {
            findings.forEach { f ->
                put(JSONObject().apply {
                    put("title", ExportSecretSanitizer.redactSecrets(f.title))
                    put("contentKind", f.contentKind.name)
                    put("contentKindLabel", f.contentKind.label)
                    put("metricValue", ExportSecretSanitizer.redactSecrets(f.metricValue))
                    put("detail", ExportSecretSanitizer.redactSecrets(f.detail))
                    put("sampleSize", f.sampleSize)
                    put("evidenceRef", ExportSecretSanitizer.redactSecrets(f.evidenceRef))
                })
            }
        })
        put("tables", JSONArray().apply {
            tables.forEach { t ->
                put(JSONObject().apply {
                    put("id", t.id)
                    put("title", ExportSecretSanitizer.redactSecrets(t.title))
                    put("contentKind", t.contentKind.name)
                    put("headers", JSONArray(t.headers))
                    put("rows", JSONArray().apply {
                        t.rows.forEach { r ->
                            put(JSONArray(r.map { ExportSecretSanitizer.redactSecrets(it) }))
                        }
                    })
                    put("footnote", ExportSecretSanitizer.redactSecrets(t.footnote))
                })
            }
        })
        put("charts", JSONArray().apply {
            charts.forEach { c ->
                put(JSONObject().apply {
                    put("id", c.id)
                    put("title", ExportSecretSanitizer.redactSecrets(c.title))
                    put("chartType", c.chartType)
                    put("unitLabel", c.unitLabel)
                    put("sampleSize", c.sampleSize)
                    put("legend", c.legend)
                    put("disclaimer", c.disclaimer)
                    put("points", JSONArray().apply {
                        c.points.forEach { p ->
                            put(JSONObject().apply {
                                put("label", p.label)
                                put("value", p.value)
                                put("secondaryValue", p.secondaryValue ?: JSONObject.NULL)
                                put("lowBound", p.lowBound ?: JSONObject.NULL)
                                put("highBound", p.highBound ?: JSONObject.NULL)
                                put("sampleSize", p.sampleSize)
                                put("note", p.note)
                            })
                        }
                    })
                    if (c.matrixLabels.isNotEmpty()) {
                        put("matrixLabels", JSONArray(c.matrixLabels))
                        put("matrixValues", JSONArray().apply {
                            c.matrixValues.forEach { row -> put(JSONArray(row)) }
                        })
                    }
                })
            }
        })
    }

    fun toJsonString(): String = toJsonObject().toString(2)
}

data class HistoricalDashboardMetrics(
    val totalEvents: Int = 0,
    val verifiedCompletedEvents: Int = 0,
    val totalObservations: Int = 0,
    val eventsByPlatform: Map<String, Int> = emptyMap(),
    val eventsByCategory: Map<String, Int> = emptyMap(),
    val earliestEventMs: Long? = null,
    val latestEventMs: Long? = null,
    val dataQualitySummary: String = "NO_DATA",
    val growthSeries: ChartSeriesData = ChartSeriesData("hist-growth", "Historical Record Growth", "BAR", "events", 0, "Events archived per period"),
    val categoryChart: ChartSeriesData = ChartSeriesData("cat-dist", "Category Distribution", "BAR", "events", 0, "Events per virtual category"),
    val scorelineChart: ChartSeriesData = ChartSeriesData("score-freq", "Scoreline Frequency", "BAR", "events", 0, "Top observed scorelines"),
    val goalDistChart: ChartSeriesData = ChartSeriesData("goal-dist", "Total Goals Distribution", "BAR", "events", 0, "Total goals per completed match")
)

data class PatternDashboardMetrics(
    val totalPatterns: Int = 0,
    val teamProfilesCount: Int = 0,
    val headToHeadCount: Int = 0,
    val sequencesCount: Int = 0,
    val anomaliesCount: Int = 0,
    val latestExecutionStatus: String = "NONE",
    val reliabilityBreakdown: Map<String, Int> = emptyMap(),
    val discoveryHistoryChart: ChartSeriesData = ChartSeriesData("pat-hist", "Pattern Discovery History", "BAR", "patterns", 0, "Discovered patterns by analysis run")
)

data class StatisticalDashboardMetrics(
    val executionCount: Int = 0,
    val distributionsCount: Int = 0,
    val bayesianCount: Int = 0,
    val temporalCount: Int = 0,
    val transitionCount: Int = 0,
    val anomaliesCount: Int = 0,
    val monteCarloCount: Int = 0,
    val latestReliabilityRating: String = "INSUFFICIENT_DATA",
    val bayesianChart: ChartSeriesData = ChartSeriesData("bayes-ci", "Bayesian Credible Intervals", "CREDIBLE_INTERVAL", "probability", 0, "Posterior mean with 95% credible interval"),
    val rollingAvgChart: ChartSeriesData = ChartSeriesData("temp-roll", "Temporal Rolling Averages", "LINE", "goals", 0, "Rolling mean total goals"),
    val transitionChart: ChartSeriesData = ChartSeriesData("trans-mat", "Transition Probability Matrix", "MATRIX", "prob", 0, "Empirical state-to-state transition frequencies")
)

data class CrossPlatformDashboardMetrics(
    val registeredPlatforms: Int = 0,
    val verifiedDataPlatforms: Int = 0,
    val approvedIdentities: Int = 0,
    val unresolvedCandidates: Int = 0,
    val totalDiscrepancies: Int = 0,
    val syncMeasurements: Int = 0,
    val comparisonExecutions: Int = 0,
    val coverageChart: ChartSeriesData = ChartSeriesData("plat-cov", "Platform Data Coverage", "BAR", "events", 0, "Historical events stored per platform"),
    val discrepancyChart: ChartSeriesData = ChartSeriesData("cp-disc", "Cross-Platform Discrepancies", "BAR", "count", 0, "Discrepancy records by type"),
    val syncChart: ChartSeriesData = ChartSeriesData("cp-sync", "Observation Synchronization Lag", "BAR", "sec", 0, "Mean absolute first-observed delta (seconds)")
)

data class OperationalDashboardMetrics(
    val totalCommands: Int = 0,
    val succeededJobs: Int = 0,
    val failedJobs: Int = 0,
    val activeSchedules: Int = 0,
    val observationSessions: Int = 0,
    val connectionTests: Int = 0,
    val warningActivities: Int = 0,
    val executionActivityChart: ChartSeriesData = ChartSeriesData("op-act", "Operational Execution Activity", "BAR", "jobs", 0, "Jobs grouped by terminal/active state")
)

data class AnalyticsDashboardSnapshot(
    val historical: HistoricalDashboardMetrics = HistoricalDashboardMetrics(),
    val patterns: PatternDashboardMetrics = PatternDashboardMetrics(),
    val statistical: StatisticalDashboardMetrics = StatisticalDashboardMetrics(),
    val crossPlatform: CrossPlatformDashboardMetrics = CrossPlatformDashboardMetrics(),
    val operational: OperationalDashboardMetrics = OperationalDashboardMetrics(),
    val totalReportsGenerated: Int = 0,
    val totalExportsSaved: Int = 0,
    val computedAtMs: Long = 0L,
    val timeCoverageLabel: String = "No historical observations recorded yet"
)

data class ExportArtifactResult(
    val exportId: String,
    val format: ReportOutputFormat,
    val fileName: String,
    val filePath: String,
    val mimeType: String,
    val sizeBytes: Long,
    val sha256Checksum: String,
    val validationPassed: Boolean,
    val secretsStripped: Boolean,
    val contentPreview: String
)

object ExportSecretSanitizer {
    private val sensitiveKeyValueRegex = Regex(
        "(?i)(password|passwd|api[_-]?key|secret|access[_-]?token|refresh[_-]?token|id[_-]?token|auth[_-]?token|bearer|x-api-key|authorization|private[_-]?key|set-cookie|cookie)(\\s*[:=]\\s*[\"']?)([^\"'\\s,;\\}\\]<>]+)"
    )
    private val bearerRegex = Regex("(?i)\\bBearer\\s+(?!\\[REDACTED\\])[A-Za-z0-9._~+/=-]{8,}")
    private val skKeyRegex = Regex("\\b(AIza[0-9A-Za-z_-]{20,}|sk-[A-Za-z0-9]{16,}|ghp_[A-Za-z0-9]{20,})\\b")
    private val jwtRegex = Regex("\\beyJ[A-Za-z0-9_-]{10,}\\.[A-Za-z0-9_-]{10,}\\.[A-Za-z0-9_-]{10,}\\b")
    private val plainNumericRegex = Regex("^-?\\d+(\\.\\d+)?$")

    fun redactSecrets(input: String): String {
        if (input.isEmpty()) return input
        var out = input.replace(bearerRegex, "Bearer [REDACTED]")
        out = out.replace(skKeyRegex, "[REDACTED_KEY]")
        out = out.replace(jwtRegex, "[REDACTED_JWT]")
        out = out.replace(sensitiveKeyValueRegex) { m ->
            val rawVal = m.groupValues[3]
            if (rawVal.equals("Bearer", ignoreCase = true) || rawVal.startsWith("[REDACTED")) {
                m.value
            } else {
                "${m.groupValues[1]}${m.groupValues[2]}[REDACTED]"
            }
        }
        return out
    }

    fun containsExposedSecrets(input: String): Boolean {
        if (bearerRegex.containsMatchIn(input)) return true
        if (skKeyRegex.containsMatchIn(input)) return true
        if (jwtRegex.containsMatchIn(input)) return true
        return sensitiveKeyValueRegex.findAll(input).any { m ->
            val v = m.groupValues[3]
            val isSafePlaceholder = v.isBlank() ||
                v.startsWith("[REDACTED") ||
                v.equals("REDACTED", true) ||
                v.equals("Bearer", true) ||
                v.equals("null", true) ||
                v.equals("none", true) ||
                v.equals("false", true) ||
                v.equals("true", true) ||
                v.equals("0", true)
            !isSafePlaceholder
        }
    }

    fun sanitizeFileName(raw: String, fallbackExt: String): String {
        val cleaned = raw.lowercase(Locale.US)
            .replace(Regex("[^a-z0-9_-]+"), "_")
            .trim('_')
            .take(48)
            .ifBlank { "omega_report" }
        val safeExt = fallbackExt.lowercase(Locale.US).replace(Regex("[^a-z0-9]"), "").ifBlank { "txt" }
        return "$cleaned.$safeExt"
    }

    fun neutralizeCsvFormula(value: String): String {
        if (value.isEmpty()) return value
        val first = value[0]
        val isFormulaTrigger = first == '=' || first == '+' || first == '@' || first == '\t' || first == '\r' ||
            (first == '-' && !plainNumericRegex.matches(value))
        return if (isFormulaTrigger) "'$value" else value
    }

    fun escapeCsv(value: String): String {
        val safe = neutralizeCsvFormula(redactSecrets(value))
        return if (safe.contains(',') || safe.contains('"') || safe.contains('\n') || safe.contains('\r')) {
            "\"${safe.replace("\"", "\"\"")}\""
        } else {
            safe
        }
    }

    fun escapeHtml(value: String): String {
        return redactSecrets(value)
            .replace("&", "&amp;")
            .replace("<", "&lt;")
            .replace(">", "&gt;")
            .replace("\"", "&quot;")
            .replace("'", "&#39;")
    }
}

object Phase9Utils {
    fun sha256Hex(bytes: ByteArray): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(bytes)
        return digest.joinToString("") { "%02x".format(it) }
    }

    fun sha256Hex(text: String): String = sha256Hex(text.toByteArray(Charsets.UTF_8))

    fun formatIsoUtc(ms: Long?): String {
        if (ms == null) return "N/A"
        val fmt = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US)
        fmt.timeZone = TimeZone.getTimeZone("UTC")
        return fmt.format(Date(ms))
    }

    fun formatDateShort(ms: Long?): String {
        if (ms == null) return "N/A"
        val fmt = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        fmt.timeZone = TimeZone.getTimeZone("UTC")
        return fmt.format(Date(ms))
    }

    fun formatMonthBucket(ms: Long): String {
        val fmt = SimpleDateFormat("yyyy-MM", Locale.US)
        fmt.timeZone = TimeZone.getTimeZone("UTC")
        return fmt.format(Date(ms))
    }
}
