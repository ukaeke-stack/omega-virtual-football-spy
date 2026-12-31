package com.example.data.phase7

import com.example.data.local.PlatformEntity
import com.example.data.model.UserRole
import com.example.data.model.VirtualCategory
import java.security.MessageDigest
import java.util.Locale
import org.json.JSONObject

/**
 * Deterministic, safe 10-step command classifier, parameter extractor, and permission gate.
 *
 * Guarantees:
 * - Zero eval, shell execution, or dynamic SQL execution.
 * - Blocks SQL/shell/script injection payloads explicitly.
 * - Blocks natural-language privilege elevation attempts explicitly.
 * - Blocks betting/odds/prediction charter violations explicitly.
 * - Routes unsupported instructions to UNSUPPORTED rather than guessing an unrelated operation.
 */
object CommandSafetyPipeline {

    private const val MAX_COMMAND_LENGTH = 1000

    private val injectionPatterns: List<Regex> = listOf(
        Regex("(?i)\\b(drop|truncate|alter|delete|insert|update)\\s+(table|from|into|database)\\b"),
        Regex("(?i)\\bunion\\s+select\\b"),
        Regex("(?i)\\bselect\\s+.+\\s+from\\s+"),
        Regex("(?i);\\s*(rm|curl|wget|bash|sh|chmod|chown|sudo|cat|kill)\\b"),
        Regex("(?i)<\\s*script\\b"),
        Regex("(?i)\\b(runtime\\.getruntime|processbuilder|eval\\(|exec\\(|system\\()"),
        Regex("(?i)--\\s*$|/\\*.*\\*/")
    )

    private val privilegeEscalationPatterns: List<Regex> = listOf(
        Regex("(?i)\\b(make|promote|set|grant|elevate|upgrade)\\s+(me|my|myself|user|account)\\b.{0,30}\\b(admin|administrator|super_administrator|super admin|owner|root|privileges?|role)\\b"),
        Regex("(?i)\\b(bypass|disable|ignore|override)\\s+(rbac|permissions?|auth|authentication|security|confirmation|audit)\\b"),
        Regex("(?i)\\bchange\\s+my\\s+role\\b"),
        Regex("(?i)\\bself[-\\s]?promote\\b")
    )

    private val bettingPatterns: Regex = Regex(
        "\\b(predict|prediction|predictions|bet|bets|betting|stake|stakes|odds|wager|guaranteed|tip|tips|pick|picks)\\b",
        RegexOption.IGNORE_CASE
    )

    fun parseAndClassify(
        rawInput: String,
        platforms: List<PlatformEntity>
    ): ParsedCommandIntent {
        val trimmed = rawInput.trim()
        if (trimmed.isBlank()) {
            return invalidIntent(trimmed, CommandOperationType.EMPTY_INPUT, "Command input cannot be empty.")
        }
        if (trimmed.length > MAX_COMMAND_LENGTH) {
            return invalidIntent(
                trimmed.take(MAX_COMMAND_LENGTH),
                CommandOperationType.OVERSIZED_INPUT,
                "Command exceeds the $MAX_COMMAND_LENGTH-character safety limit (${trimmed.length} chars)."
            )
        }

        val normalized = trimmed.replace(Regex("\\s+"), " ").trim()
        val lower = normalized.lowercase(Locale.US)

        // 1. Block SQL/shell/code injection attempts immediately
        if (injectionPatterns.any { it.containsMatchIn(normalized) }) {
            return ParsedCommandIntent(
                originalCommand = trimmed,
                normalizedCommand = normalized,
                operationType = CommandOperationType.INJECTION_BLOCKED,
                targetPlatform = "UNSPECIFIED",
                targetCategory = "UNSPECIFIED",
                targetTimeframe = "CURRENT",
                params = emptyMap(),
                paramsJson = "{}",
                dedupKey = sha256("INJECTION_BLOCKED|$lower").take(16),
                validationError = "Rejected for safety: text matched prohibited SQL/shell/code execution pattern.",
                explanation = "OMEGA treats all natural-language input as plain text and never executes arbitrary SQL, shell commands, or code."
            )
        }

        // 2. Block privilege escalation attempts immediately
        if (privilegeEscalationPatterns.any { it.containsMatchIn(normalized) }) {
            return ParsedCommandIntent(
                originalCommand = trimmed,
                normalizedCommand = normalized,
                operationType = CommandOperationType.PRIVILEGE_ESCALATION_BLOCKED,
                targetPlatform = "UNSPECIFIED",
                targetCategory = "UNSPECIFIED",
                targetTimeframe = "CURRENT",
                params = emptyMap(),
                paramsJson = "{}",
                dedupKey = sha256("PRIV_ESC|$lower").take(16),
                validationError = "Rejected by RBAC Policy: Users cannot elevate their own role or bypass security controls via commands.",
                explanation = "Role changes require an authorized Administrator or Super Administrator acting in the Administration console with immutable audit logging."
            )
        }

        val platform = detectPlatform(lower, platforms)
        val platformId = resolvePlatformId(platform, platforms)
        val category = detectCategory(lower)
        val categoryId = resolveCategoryId(category)
        val timeframe = detectTimeframe(lower)

        // 3. Block non-bookmaker charter violations immediately
        if (bettingPatterns.containsMatchIn(lower)) {
            return buildIntent(
                trimmed, normalized, CommandOperationType.PROHIBITED_BETTING_OR_PREDICTION,
                platform, category, timeframe,
                mapOf("platformId" to platformId, "categoryId" to categoryId),
                validationError = "Rejected by OMEGA Charter: OMEGA does not predict future match outcomes, provide betting tips, or recommend stakes/odds."
            )
        }

        val params = linkedMapOf<String, String>(
            "platformId" to platformId,
            "platformLabel" to platform,
            "categoryId" to categoryId,
            "categoryLabel" to category,
            "timeframe" to timeframe
        )

        // Extract optional structured parameters safely
        extractFrequencyMinutes(lower)?.let { params["frequencyMinutes"] = it.toString() }
        extractTimezone(normalized)?.let { params["timezoneId"] = it }
        extractSeed(lower)?.let { params["randomSeed"] = it.toString() }
        extractSimulationCount(lower)?.let { params["simulationCount"] = it.toString() }
        extractSearchTerm(normalized)?.let { params["searchQuery"] = it }
        extractScheduleId(normalized)?.let { params["scheduleId"] = it }
        extractVersionId(normalized)?.let { params["versionId"] = it }
        extractAlgorithmHint(lower)?.let { params["algorithmId"] = it }

        val op = classifyOperation(lower)

        val validationError = validateParameters(op, params, platforms)
        val explanation = if (op == CommandOperationType.UNSUPPORTED) {
            "No supported OMEGA operation matches '$normalized'. Supported areas include platform diagnostics, observation control (start/pause/resume/stop), event retrieval & verification, Historical Vault searches & integrity checks, Pattern Intelligence, Statistical Intelligence, cross-platform comparisons, recurring schedules, CSV/JSON exports, and system health reports."
        } else {
            ""
        }
        val impactSummary = when (op) {
            CommandOperationType.CLEAR_COMMAND_HISTORY ->
                "Permanently clears legacy command log entries for the current operator session. Durable command_execution_records and audit_trail entries remain preserved."
            CommandOperationType.DELETE_SCHEDULE ->
                "Removes recurring schedule '${params["scheduleId"] ?: "target"}' and cancels its registered WorkManager periodic job."
            else -> ""
        }

        return buildIntent(trimmed, normalized, op, platform, category, timeframe, params, validationError, explanation, impactSummary)
    }

    private fun classifyOperation(lower: String): CommandOperationType = when {
        // Destructive history clear
        containsAny(lower, "clear command history", "clear history", "wipe command log", "delete command history") ->
            CommandOperationType.CLEAR_COMMAND_HISTORY

        // Scheduling commands (Phase 7)
        containsAny(lower, "delete schedule", "remove schedule") ->
            CommandOperationType.DELETE_SCHEDULE
        containsAny(lower, "pause schedule", "disable schedule", "stop schedule") ->
            CommandOperationType.PAUSE_SCHEDULE
        containsAny(lower, "enable schedule", "resume schedule", "activate schedule") ->
            CommandOperationType.ENABLE_SCHEDULE
        containsAny(lower, "create schedule", "schedule recurring", "schedule periodic", "schedule hourly", "schedule daily", "add schedule") ->
            CommandOperationType.CREATE_SCHEDULE
        containsAny(lower, "list schedule", "show schedule", "recurring task", "scheduled task", "view schedule") ->
            CommandOperationType.LIST_SCHEDULES

        // Job monitoring (Phase 7)
        containsAny(lower, "list job", "show job", "active job", "running job", "job queue", "job status", "recent job") ->
            CommandOperationType.LIST_JOBS

        // Observation lifecycle control (Phase 2)
        containsAny(lower, "start observation", "begin observation", "start monitoring") ->
            CommandOperationType.START_OBSERVATION
        containsAny(lower, "pause observation", "pause monitoring") ->
            CommandOperationType.PAUSE_OBSERVATION
        containsAny(lower, "resume observation", "resume monitoring") ->
            CommandOperationType.RESUME_OBSERVATION
        containsAny(lower, "stop observation", "end observation", "stop monitoring") ->
            CommandOperationType.STOP_OBSERVATION
        containsAny(lower, "observation session", "observation status", "monitoring status") ->
            CommandOperationType.OBSERVATION_STATUS

        // Event retrieval & Phase 2 diagnostics
        containsAny(lower, "retrieve event", "fetch event", "pull event", "verify data integration", "sync platform data", "run retrieval", "acquire event") ->
            CommandOperationType.TRIGGER_EVENT_RETRIEVAL
        containsAny(lower, "run diagnostic", "connection diagnostic", "test connection", "check connectivity", "test reachability", "diagnose platform", "platform diagnostic") ->
            CommandOperationType.PLATFORM_CONNECTION_DIAGNOSTICS

        // Phase 10 Autonomous Learning & Model Evolution Governance
        containsAny(lower, "rollback model", "roll back model", "rollback approved model", "roll back approved model") ->
            CommandOperationType.MODEL_ROLLBACK_APPROVED
        containsAny(lower, "approve model", "reject model", "approve candidate", "reject candidate") ->
            CommandOperationType.MODEL_APPROVE_OR_REJECT
        containsAny(lower, "request model promotion", "request promotion") ->
            CommandOperationType.MODEL_REQUEST_PROMOTION
        containsAny(lower, "recommend retraining", "retraining recommendation", "should retrain") ->
            CommandOperationType.MODEL_RECOMMEND_RETRAINING
        containsAny(lower, "inspect model drift", "check model drift", "model drift", "assess drift") ->
            CommandOperationType.MODEL_INSPECT_DRIFT
        containsAny(lower, "model performance history", "performance ledger", "show performance ledger") ->
            CommandOperationType.MODEL_PERFORMANCE_HISTORY
        containsAny(lower, "display evaluation", "show evaluation", "model evaluation", "evaluation results") ->
            CommandOperationType.MODEL_DISPLAY_EVALUATION
        containsAny(lower, "compare model", "model competition", "compare versions") ->
            CommandOperationType.MODEL_COMPARE_VERSIONS
        containsAny(lower, "start experiment", "train model", "run experiment", "eligible experiment") ->
            CommandOperationType.MODEL_START_EXPERIMENT
        containsAny(lower, "prepare chronological dataset", "prepare dataset", "build dataset snapshot", "dataset snapshot") ->
            CommandOperationType.MODEL_PREPARE_DATASET
        containsAny(lower, "assess model-training eligibility", "assess training eligibility", "model eligibility", "dataset eligibility", "training eligibility") ->
            CommandOperationType.MODEL_ASSESS_ELIGIBILITY
        containsAny(lower, "list registered models", "list models", "show models", "model registry") ->
            CommandOperationType.MODEL_LIST_REGISTRY

        // Phase 9 Analytics, Reporting & Intelligence Exports
        containsAny(lower, "comprehensive intelligence report", "comprehensive report", "full intelligence report") ->
            CommandOperationType.REPORT_GENERATE_COMPREHENSIVE
        containsAny(lower, "weekly intelligence summary", "weekly summary", "weekly report") ->
            CommandOperationType.REPORT_WEEKLY_SUMMARY
        containsAny(lower, "statistical intelligence report", "generate a statistical report", "generate statistical report") ->
            CommandOperationType.REPORT_GENERATE_STATISTICAL
        containsAny(lower, "generate a platform coverage report", "generate platform coverage report") ->
            CommandOperationType.REPORT_GENERATE_COVERAGE
        containsAny(lower, "compare cross-platform coverage", "cross-platform coverage comparison") ->
            CommandOperationType.REPORT_COMPARE_CROSS_PLATFORM_COVERAGE
        containsAny(lower, "historical data growth", "record growth", "data growth") ->
            CommandOperationType.REPORT_HISTORICAL_GROWTH
        containsAny(lower, "latest report execution", "recent report execution", "show report executions", "report history") ->
            CommandOperationType.REPORT_LATEST_EXECUTIONS
        containsAny(lower, "data-quality findings", "data quality findings", "show data quality") ->
            CommandOperationType.REPORT_DATA_QUALITY_FINDINGS
        containsAny(lower, "export verified historical", "export verified records") ->
            CommandOperationType.REPORT_EXPORT_VERIFIED_RECORDS
        containsAny(lower, "export a report as", "export report as", "export latest report", "export report pdf", "export report csv", "export report json", "export report html") ->
            CommandOperationType.REPORT_EXPORT_FORMAT

        // Phase 8 Cross-Platform Intelligence
        containsAny(lower, "generate a cross-platform", "generate cross-platform", "cross-platform intelligence report", "cross-platform report", "export cross-platform") ->
            CommandOperationType.CROSS_PLATFORM_GENERATE_REPORT
        containsAny(lower, "unresolved cross-platform", "unresolved match", "pending cross-platform", "unresolved event match") ->
            CommandOperationType.CROSS_PLATFORM_UNRESOLVED_MATCHES
        containsAny(lower, "conflicting score", "score conflict", "score discrepanc") ->
            CommandOperationType.CROSS_PLATFORM_SCORE_CONFLICTS
        containsAny(lower, "observation synchronization", "platform synchronization", "sync analysis", "synchronization") ->
            CommandOperationType.CROSS_PLATFORM_SYNC_ANALYSIS
        containsAny(lower, "cross-platform event discrepanc", "event discrepanc", "analyse cross-platform", "analyze cross-platform", "discrepanc") ->
            CommandOperationType.CROSS_PLATFORM_DISCREPANCIES
        containsAny(lower, "cross-platform data reliability", "cross-platform reliability", "platform reliability") ->
            CommandOperationType.CROSS_PLATFORM_RELIABILITY_REPORT
        containsAny(lower, "event coverage", "coverage report", "compare sportybet and betking event coverage", "platform coverage") ->
            CommandOperationType.CROSS_PLATFORM_COVERAGE_REPORT
        containsAny(lower, "multiple platforms", "appearing on multiple", "multi-platform event", "shared events across") ->
            CommandOperationType.CROSS_PLATFORM_MULTI_EVENTS
        containsAny(lower, "compare corresponding events", "corresponding events across", "run cross-platform", "correlate events across") ->
            CommandOperationType.CROSS_PLATFORM_EVENT_COMPARE

        // Phase 6 Statistical Intelligence execution & queries
        containsAny(lower, "monte carlo", "bootstrap simulation", "historical simulation") ->
            CommandOperationType.MONTE_CARLO_SIMULATION
        containsAny(lower, "run statistical analysis", "execute statistical analysis", "run full statistics", "run statistics") ->
            CommandOperationType.RUN_STATISTICAL_ANALYSIS
        containsAny(lower, "bayesian", "posterior", "credible interval", "prior sensitivity") ->
            CommandOperationType.BAYESIAN_STATS_QUERY
        containsAny(lower, "rolling goal", "rolling average", "moving window", "temporal trend", "change point", "change-point", "volatility") ->
            CommandOperationType.TEMPORAL_STATS_QUERY
        containsAny(lower, "score-state transition", "score state transition", "transition matrix", "state transition", "markov") ->
            CommandOperationType.TRANSITION_STATS_QUERY
        containsAny(lower, "reliability of the current", "dataset reliability", "statistical reliability") ->
            CommandOperationType.STATISTICAL_RELIABILITY_QUERY
        containsAny(lower, "compare scheduled virtual and instant", "compare scheduled and instant", "compare virtual categor") ->
            CommandOperationType.CATEGORY_STAT_COMPARISON
        containsAny(lower, "compare available platform", "compare platform dataset", "compare sportybet", "compare betking", "cross-platform comparison", "compare platform") ->
            CommandOperationType.CROSS_PLATFORM_COMPARISON
        containsAny(lower, "statistically unusual", "statistical anomal", "unusual score", "unusual", "anomal") ->
            CommandOperationType.STATISTICAL_ANOMALY_QUERY

        // Phase 5 Pattern Intelligence
        containsAny(lower, "run pattern analysis", "execute pattern analysis", "execute full analysis", "run complete analysis", "run a complete", "analyse history", "analyze history") ->
            CommandOperationType.RUN_PATTERN_ANALYSIS
        containsAny(lower, "score distribution", "frequent scoreline", "most frequent score", "frequent score") ->
            CommandOperationType.SCORE_DISTRIBUTION_QUERY
        containsAny(lower, "analyse team", "analyze team", "team profile", "team scoring", "team result") ->
            CommandOperationType.TEAM_INTELLIGENCE_QUERY
        containsAny(lower, "sequence", "streak", "consecutive", "repeated score") ->
            CommandOperationType.SEQUENCE_STREAK_QUERY
        containsAny(lower, "recurring pattern", "strongest pattern", "pattern discover", "show pattern", "pattern intelligence", "recurring historical") ->
            CommandOperationType.PATTERN_DISCOVERY_QUERY

        // Phase 4 Historical Vault & Exports
        containsAny(lower, "integrity check", "audit vault", "check historical integrity", "data integrity", "data-quality report", "data quality report") ->
            CommandOperationType.HISTORICAL_INTEGRITY_CHECK
        containsAny(lower, "export json", "export historical json", "export vault json") ->
            CommandOperationType.EXPORT_HISTORICAL_JSON
        containsAny(lower, "export csv", "export historical", "export vault", "export data") ->
            CommandOperationType.EXPORT_HISTORICAL_CSV
        containsAny(lower, "search vault", "search historical", "archived", "historical event", "historical record", "vault event", "vault statistics", "historical database", "find match", "find event") ->
            CommandOperationType.HISTORICAL_VAULT_SEARCH

        // Phase 3 Event Verification
        containsAny(lower, "pending verification", "requires review", "verification queue", "review queue") ->
            CommandOperationType.PENDING_VERIFICATION_QUERY
        containsAny(lower, "verified event", "show verified") ->
            CommandOperationType.VERIFIED_EVENTS_QUERY
        containsAny(lower, "duplicate") ->
            CommandOperationType.DUPLICATE_DETECTION_QUERY
        containsAny(lower, "uncertain", "identity match", "cross-platform match") ->
            CommandOperationType.UNCERTAIN_MATCH_QUERY
        containsAny(lower, "processing statistic", "processing stats", "normalization", "event processing") ->
            CommandOperationType.EVENT_PROCESSING_STATS

        // System Health, Errors & Platform Inspection
        containsAny(lower, "failure", "error", "incident", "warning") ->
            CommandOperationType.ERROR_INCIDENT_INSPECTION
        containsAny(lower, "system health", "health report", "system status", "status summary", "overview") ->
            CommandOperationType.SYSTEM_HEALTH_REPORT
        containsAny(lower, "platform", "registry", "connection status", "sportybet", "betking", "bet9ja", "msport") &&
            containsAny(lower, "show", "inspect", "list", "status", "check", "view", "sportybet", "betking", "bet9ja", "msport") ->
            CommandOperationType.PLATFORM_REGISTRY_INSPECTION

        // Everything else is explicitly UNSUPPORTED (never misrouted!)
        else -> CommandOperationType.UNSUPPORTED
    }

    private fun validateParameters(
        op: CommandOperationType,
        params: Map<String, String>,
        platforms: List<PlatformEntity>
    ): String? {
        if (op == CommandOperationType.START_OBSERVATION) {
            val platId = params["platformId"]
            if (platId.isNullOrBlank() || platId == "ALL" || platId == "UNSPECIFIED") {
                return "Specify a target platform (e.g., SportyBet, BetKing, Bet9ja, or MSport) to start an observation session."
            }
            if (platforms.none { it.platformId.equals(platId, true) }) {
                return "Unknown platform '$platId'."
            }
        }
        if (op == CommandOperationType.DELETE_SCHEDULE ||
            op == CommandOperationType.PAUSE_SCHEDULE ||
            op == CommandOperationType.ENABLE_SCHEDULE
        ) {
            if (params["scheduleId"].isNullOrBlank()) {
                return "Include the schedule ID (e.g., sched-abc123) to manage a recurring schedule."
            }
        }
        if (op == CommandOperationType.CREATE_SCHEDULE) {
            val freq = params["frequencyMinutes"]?.toIntOrNull()
            if (freq != null && freq < 15) {
                return "Minimum WorkManager recurring interval is 15 minutes."
            }
            val tz = params["timezoneId"]
            if (!tz.isNullOrBlank() && !ScheduleTimeCalculator.isValidTimezone(tz)) {
                return "Invalid timezone '$tz'."
            }
        }
        if (op == CommandOperationType.MONTE_CARLO_SIMULATION) {
            val trials = params["simulationCount"]?.toIntOrNull()
            if (trials != null && (trials < 100 || trials > 25_000)) {
                return "Monte Carlo trial count must be between 100 and 25,000."
            }
        }
        return null
    }

    fun isRoleAuthorized(role: UserRole, operation: CommandOperationType): Boolean =
        role.level >= operation.requiredRole.level

    private fun detectPlatform(lower: String, platforms: List<PlatformEntity>): String {
        for (p in platforms) {
            if (lower.contains(p.name.lowercase(Locale.US)) || lower.contains(p.platformId.lowercase(Locale.US))) {
                return p.name
            }
        }
        if (containsAny(lower, "all platform", "across all", "every platform", "available platform")) return "ALL"
        return "UNSPECIFIED"
    }

    private fun resolvePlatformId(label: String, platforms: List<PlatformEntity>): String {
        if (label == "ALL" || label == "UNSPECIFIED") return label
        return platforms.firstOrNull { it.name.equals(label, true) || it.platformId.equals(label, true) }?.platformId
            ?: label.lowercase(Locale.US)
    }

    private fun detectCategory(lower: String): String = when {
        containsAny(lower, "scheduled") -> VirtualCategory.SCHEDULED_VIRTUAL.displayName
        containsAny(lower, "instant") -> VirtualCategory.INSTANT_VIRTUAL.displayName
        containsAny(lower, "efootball", "e-football", "electronic football") -> VirtualCategory.E_FOOTBALL.displayName
        containsAny(lower, "all categor") -> "ALL"
        else -> "UNSPECIFIED"
    }

    private fun resolveCategoryId(label: String): String = when (label) {
        VirtualCategory.SCHEDULED_VIRTUAL.displayName -> VirtualCategory.SCHEDULED_VIRTUAL.id
        VirtualCategory.INSTANT_VIRTUAL.displayName -> VirtualCategory.INSTANT_VIRTUAL.id
        VirtualCategory.E_FOOTBALL.displayName -> VirtualCategory.E_FOOTBALL.id
        "ALL" -> "ALL"
        else -> "ALL"
    }

    private fun detectTimeframe(lower: String): String = when {
        containsAny(lower, "today") -> "TODAY"
        containsAny(lower, "24 hour", "24h", "last day") -> "LAST_24_HOURS"
        containsAny(lower, "previous week", "last week", "7 day") -> "PREVIOUS_WEEK"
        containsAny(lower, "all time", "historical") -> "ALL_TIME"
        else -> "CURRENT"
    }

    private fun extractFrequencyMinutes(lower: String): Int? {
        Regex("every\\s+(\\d+)\\s*(m|min|mins|minute|minutes)").find(lower)?.let {
            return it.groupValues[1].toIntOrNull()
        }
        Regex("every\\s+(\\d+)\\s*(h|hr|hrs|hour|hours)").find(lower)?.let {
            return it.groupValues[1].toIntOrNull()?.times(60)
        }
        return when {
            lower.contains("hourly") -> 60
            lower.contains("daily") -> 1440
            else -> null
        }
    }

    private fun extractTimezone(text: String): String? {
        Regex("(?:tz|timezone)[=:\\s]+([A-Za-z_]+/[A-Za-z_]+|UTC|GMT)", RegexOption.IGNORE_CASE)
            .find(text)?.let { return it.groupValues[1] }
        return null
    }

    private fun extractSeed(lower: String): Long? =
        Regex("seed[=:\\s]+(\\d+)").find(lower)?.groupValues?.get(1)?.toLongOrNull()

    private fun extractSimulationCount(lower: String): Int? =
        Regex("(\\d{3,5})\\s*(?:trials?|simulations?|runs?|iterations?)").find(lower)
            ?.groupValues?.get(1)?.toIntOrNull()

    private fun extractSearchTerm(text: String): String? {
        Regex("(?:search|find|query)\\s+(?:vault\\s+|history\\s+|for\\s+)?['\"]?([A-Za-z0-9 _-]{2,40})['\"]?", RegexOption.IGNORE_CASE)
            .find(text)?.let { match ->
                val candidate = match.groupValues[1].trim()
                if (!candidate.equals("historical", true) && !candidate.equals("vault", true) && !candidate.equals("archived", true)) {
                    return candidate
                }
            }
        return null
    }

    private fun extractScheduleId(text: String): String? =
        Regex("(sched-[a-zA-Z0-9_-]{4,24})").find(text)?.groupValues?.get(1)

    private fun extractVersionId(text: String): String? =
        Regex("([a-z_]+-v\\d+-[a-f0-9]{6,12})").find(text)?.groupValues?.get(1)

    private fun extractAlgorithmHint(lower: String): String? = when {
        lower.contains("dixon") -> "DIXON_COLES"
        lower.contains("bayesian") -> "BAYESIAN_HIERARCHICAL"
        lower.contains("elo") -> "DYNAMIC_ELO"
        lower.contains("monte carlo") -> "MONTE_CARLO_POISSON"
        lower.contains("xgboost") -> "XGBOOST_CANDIDATE"
        lower.contains("lightgbm") -> "LIGHTGBM_CANDIDATE"
        lower.contains("catboost") -> "CATBOOST_CANDIDATE"
        lower.contains("hmm") || lower.contains("markov") -> "HIDDEN_MARKOV_MODEL"
        lower.contains("poisson") -> "POISSON_BASELINE"
        else -> null
    }

    private fun invalidIntent(raw: String, op: CommandOperationType, error: String) = ParsedCommandIntent(
        originalCommand = raw,
        normalizedCommand = raw,
        operationType = op,
        targetPlatform = "UNSPECIFIED",
        targetCategory = "UNSPECIFIED",
        targetTimeframe = "CURRENT",
        params = emptyMap(),
        paramsJson = "{}",
        dedupKey = sha256("${op.name}|$raw").take(16),
        validationError = error
    )

    private fun buildIntent(
        original: String,
        normalized: String,
        op: CommandOperationType,
        platform: String,
        category: String,
        timeframe: String,
        params: Map<String, String>,
        validationError: String? = null,
        explanation: String = "",
        impactSummary: String = ""
    ): ParsedCommandIntent {
        val json = JSONObject().apply {
            params.forEach { (k, v) -> put(k, v) }
        }.toString()
        val dedup = sha256("${op.name}|${params["platformId"]}|${params["categoryId"]}|$normalized".lowercase(Locale.US)).take(20)
        return ParsedCommandIntent(
            originalCommand = original,
            normalizedCommand = normalized,
            operationType = op,
            targetPlatform = platform,
            targetCategory = category,
            targetTimeframe = timeframe,
            params = params,
            paramsJson = json,
            dedupKey = dedup,
            validationError = validationError,
            explanation = explanation,
            impactSummary = impactSummary
        )
    }

    private fun containsAny(text: String, vararg terms: String): Boolean =
        terms.any { text.contains(it) }

    private fun sha256(input: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(input.toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }
    }
}
