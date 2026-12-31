package com.example.data.phase7

import com.example.data.model.UserRole
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone

enum class CommandRiskLevel(val label: String, val requiresConfirmation: Boolean) {
    READ_ONLY("Read-Only", false),
    STANDARD_EXECUTION("Standard", false),
    PRIVILEGED_EXECUTION("Privileged", false),
    DESTRUCTIVE_OR_IRREVERSIBLE("Destructive", true);

    companion object {
        fun fromRaw(raw: String?): CommandRiskLevel =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: READ_ONLY
    }
}

enum class JobStatus(val label: String, val isTerminal: Boolean, val isActive: Boolean) {
    QUEUED("Queued", false, true),
    VALIDATING("Validating", false, true),
    RUNNING("Running", false, true),
    PAUSED("Paused", false, false),
    COMPLETED("Completed", true, false),
    FAILED("Failed", true, false),
    CANCEL_REQUESTED("Cancel Requested", false, true),
    CANCELLED("Cancelled", true, false),
    EXPIRED("Expired", true, false);

    fun canTransitionTo(next: JobStatus): Boolean {
        if (this == next) return true
        return when (this) {
            QUEUED -> next in setOf(VALIDATING, RUNNING, PAUSED, CANCEL_REQUESTED, CANCELLED, FAILED, EXPIRED)
            VALIDATING -> next in setOf(RUNNING, CANCEL_REQUESTED, CANCELLED, FAILED, EXPIRED)
            RUNNING -> next in setOf(PAUSED, COMPLETED, FAILED, CANCEL_REQUESTED, CANCELLED, EXPIRED)
            PAUSED -> next in setOf(QUEUED, RUNNING, CANCEL_REQUESTED, CANCELLED, EXPIRED)
            CANCEL_REQUESTED -> next in setOf(CANCELLED, FAILED, EXPIRED)
            COMPLETED -> false
            FAILED -> next in setOf(QUEUED) // explicit retry only
            CANCELLED -> false
            EXPIRED -> next in setOf(QUEUED) // explicit retry only
        }
    }

    fun isCancellable(): Boolean = this in setOf(QUEUED, VALIDATING, RUNNING, PAUSED)

    fun isRetryable(): Boolean = this in setOf(FAILED, EXPIRED)

    companion object {
        fun fromRaw(raw: String?): JobStatus =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: QUEUED
    }
}

enum class CommandOperationType(
    val label: String,
    val riskLevel: CommandRiskLevel,
    val requiredRole: UserRole,
    val requiresExplicitConfirmation: Boolean,
    val createsJob: Boolean,
    val isSafeToRerun: Boolean,
    val schedulable: Boolean
) {
    // Safety / rejection categories
    EMPTY_INPUT("Empty Input", CommandRiskLevel.READ_ONLY, UserRole.READ_ONLY, false, false, false, false),
    OVERSIZED_INPUT("Oversized Input", CommandRiskLevel.READ_ONLY, UserRole.READ_ONLY, false, false, false, false),
    INJECTION_BLOCKED("Blocked Injection Attempt", CommandRiskLevel.READ_ONLY, UserRole.READ_ONLY, false, false, false, false),
    PRIVILEGE_ESCALATION_BLOCKED("Blocked Privilege Escalation", CommandRiskLevel.READ_ONLY, UserRole.READ_ONLY, false, false, false, false),
    PROHIBITED_BETTING_OR_PREDICTION("Blocked Charter Violation", CommandRiskLevel.READ_ONLY, UserRole.READ_ONLY, false, false, false, false),
    UNSUPPORTED("Unsupported Operation", CommandRiskLevel.READ_ONLY, UserRole.READ_ONLY, false, false, false, false),

    // Platform diagnostics & inspection (Phase 2)
    PLATFORM_REGISTRY_INSPECTION("Platform Registry Inspection", CommandRiskLevel.READ_ONLY, UserRole.READ_ONLY, false, false, true, false),
    PLATFORM_CONNECTION_DIAGNOSTICS("Platform Connection Diagnostics", CommandRiskLevel.STANDARD_EXECUTION, UserRole.ANALYST, false, true, true, true),

    // Observation lifecycle (Phase 2)
    OBSERVATION_STATUS("Observation Session Status", CommandRiskLevel.READ_ONLY, UserRole.READ_ONLY, false, false, true, false),
    START_OBSERVATION("Start Observation Session", CommandRiskLevel.STANDARD_EXECUTION, UserRole.ANALYST, false, true, false, false),
    PAUSE_OBSERVATION("Pause Observation Session", CommandRiskLevel.STANDARD_EXECUTION, UserRole.ANALYST, false, true, false, false),
    RESUME_OBSERVATION("Resume Observation Session", CommandRiskLevel.STANDARD_EXECUTION, UserRole.ANALYST, false, true, false, false),
    STOP_OBSERVATION("Stop Observation Session", CommandRiskLevel.STANDARD_EXECUTION, UserRole.ANALYST, false, true, false, false),

    // Event retrieval & Phase 3 verification
    TRIGGER_EVENT_RETRIEVAL("Trigger Event Retrieval", CommandRiskLevel.STANDARD_EXECUTION, UserRole.ANALYST, false, true, true, true),
    EVENT_PROCESSING_STATS("Event Processing Statistics", CommandRiskLevel.READ_ONLY, UserRole.READ_ONLY, false, false, true, false),
    VERIFIED_EVENTS_QUERY("Verified Events Query", CommandRiskLevel.READ_ONLY, UserRole.READ_ONLY, false, false, true, false),
    PENDING_VERIFICATION_QUERY("Pending Verification Query", CommandRiskLevel.READ_ONLY, UserRole.READ_ONLY, false, false, true, false),
    DUPLICATE_DETECTION_QUERY("Duplicate Detection Query", CommandRiskLevel.READ_ONLY, UserRole.READ_ONLY, false, false, true, false),
    UNCERTAIN_MATCH_QUERY("Uncertain Identity Matches Query", CommandRiskLevel.READ_ONLY, UserRole.READ_ONLY, false, false, true, false),

    // Phase 4 Historical Vault
    HISTORICAL_VAULT_SEARCH("Historical Vault Search", CommandRiskLevel.READ_ONLY, UserRole.READ_ONLY, false, false, true, false),
    HISTORICAL_INTEGRITY_CHECK("Historical Integrity Check", CommandRiskLevel.STANDARD_EXECUTION, UserRole.ANALYST, false, true, true, true),
    EXPORT_HISTORICAL_CSV("Export Historical Data (CSV)", CommandRiskLevel.STANDARD_EXECUTION, UserRole.ANALYST, false, true, true, true),
    EXPORT_HISTORICAL_JSON("Export Historical Data (JSON)", CommandRiskLevel.STANDARD_EXECUTION, UserRole.ANALYST, false, true, true, true),

    // Phase 5 Pattern Intelligence
    RUN_PATTERN_ANALYSIS("Run Pattern Intelligence Analysis", CommandRiskLevel.STANDARD_EXECUTION, UserRole.ANALYST, false, true, true, true),
    PATTERN_DISCOVERY_QUERY("Pattern Discovery Query", CommandRiskLevel.READ_ONLY, UserRole.READ_ONLY, false, false, true, false),
    SCORE_DISTRIBUTION_QUERY("Score Distribution Query", CommandRiskLevel.READ_ONLY, UserRole.READ_ONLY, false, false, true, false),
    TEAM_INTELLIGENCE_QUERY("Team Intelligence Query", CommandRiskLevel.READ_ONLY, UserRole.READ_ONLY, false, false, true, false),
    SEQUENCE_STREAK_QUERY("Sequence & Streak Query", CommandRiskLevel.READ_ONLY, UserRole.READ_ONLY, false, false, true, false),

    // Phase 6 Statistical Intelligence
    RUN_STATISTICAL_ANALYSIS("Run Statistical Analysis", CommandRiskLevel.STANDARD_EXECUTION, UserRole.ANALYST, false, true, true, true),
    BAYESIAN_STATS_QUERY("Bayesian Posteriors Query", CommandRiskLevel.READ_ONLY, UserRole.READ_ONLY, false, false, true, false),
    TEMPORAL_STATS_QUERY("Temporal Trends Query", CommandRiskLevel.READ_ONLY, UserRole.READ_ONLY, false, false, true, false),
    TRANSITION_STATS_QUERY("Transition Matrices Query", CommandRiskLevel.READ_ONLY, UserRole.READ_ONLY, false, false, true, false),
    STATISTICAL_RELIABILITY_QUERY("Statistical Reliability Query", CommandRiskLevel.READ_ONLY, UserRole.READ_ONLY, false, false, true, false),
    STATISTICAL_ANOMALY_QUERY("Statistical Anomaly Query", CommandRiskLevel.READ_ONLY, UserRole.READ_ONLY, false, false, true, false),
    MONTE_CARLO_SIMULATION("Monte Carlo Bootstrap Simulation", CommandRiskLevel.STANDARD_EXECUTION, UserRole.ANALYST, false, true, true, false),
    CROSS_PLATFORM_COMPARISON("Cross-Platform Comparison", CommandRiskLevel.READ_ONLY, UserRole.READ_ONLY, false, false, true, false),
    CATEGORY_STAT_COMPARISON("Category Statistical Comparison", CommandRiskLevel.READ_ONLY, UserRole.READ_ONLY, false, false, true, false),

    // System Health & Operations (Phase 7)
    SYSTEM_HEALTH_REPORT("System Health & Data-Quality Report", CommandRiskLevel.READ_ONLY, UserRole.READ_ONLY, false, false, true, false),
    ERROR_INCIDENT_INSPECTION("Error & Incident Inspection", CommandRiskLevel.READ_ONLY, UserRole.READ_ONLY, false, false, true, false),
    LIST_JOBS("List Operational Jobs", CommandRiskLevel.READ_ONLY, UserRole.READ_ONLY, false, false, true, false),

    // Scheduling (Phase 7)
    LIST_SCHEDULES("List Recurring Schedules", CommandRiskLevel.READ_ONLY, UserRole.READ_ONLY, false, false, true, false),
    CREATE_SCHEDULE("Create Recurring Schedule", CommandRiskLevel.PRIVILEGED_EXECUTION, UserRole.ADMINISTRATOR, false, false, false, false),
    PAUSE_SCHEDULE("Pause Recurring Schedule", CommandRiskLevel.PRIVILEGED_EXECUTION, UserRole.ADMINISTRATOR, false, false, false, false),
    ENABLE_SCHEDULE("Enable Recurring Schedule", CommandRiskLevel.PRIVILEGED_EXECUTION, UserRole.ADMINISTRATOR, false, false, false, false),
    DELETE_SCHEDULE("Delete Recurring Schedule", CommandRiskLevel.DESTRUCTIVE_OR_IRREVERSIBLE, UserRole.ADMINISTRATOR, true, false, false, false),

    // Phase 8 Cross-Platform Intelligence
    CROSS_PLATFORM_EVENT_COMPARE("Cross-Platform Event Comparison", CommandRiskLevel.STANDARD_EXECUTION, UserRole.ANALYST, false, true, true, false),
    CROSS_PLATFORM_MULTI_EVENTS("Multi-Platform Events Query", CommandRiskLevel.READ_ONLY, UserRole.READ_ONLY, false, false, true, false),
    CROSS_PLATFORM_UNRESOLVED_MATCHES("Unresolved Cross-Platform Matches", CommandRiskLevel.READ_ONLY, UserRole.READ_ONLY, false, false, true, false),
    CROSS_PLATFORM_SCORE_CONFLICTS("Conflicting Scores Across Platforms", CommandRiskLevel.READ_ONLY, UserRole.READ_ONLY, false, false, true, false),
    CROSS_PLATFORM_COVERAGE_REPORT("Cross-Platform Coverage Report", CommandRiskLevel.READ_ONLY, UserRole.READ_ONLY, false, false, true, false),
    CROSS_PLATFORM_SYNC_ANALYSIS("Observation Synchronization Analysis", CommandRiskLevel.READ_ONLY, UserRole.READ_ONLY, false, false, true, false),
    CROSS_PLATFORM_DISCREPANCIES("Cross-Platform Event Discrepancies", CommandRiskLevel.READ_ONLY, UserRole.READ_ONLY, false, false, true, false),
    CROSS_PLATFORM_RELIABILITY_REPORT("Cross-Platform Reliability Report", CommandRiskLevel.READ_ONLY, UserRole.READ_ONLY, false, false, true, false),
    CROSS_PLATFORM_GENERATE_REPORT("Generate Cross-Platform Report", CommandRiskLevel.STANDARD_EXECUTION, UserRole.ANALYST, false, true, true, false),

    // Phase 9 Analytics, Reporting & Intelligence Exports
    REPORT_GENERATE_COMPREHENSIVE("Generate Comprehensive Intelligence Report", CommandRiskLevel.STANDARD_EXECUTION, UserRole.ANALYST, false, true, true, true),
    REPORT_HISTORICAL_GROWTH("Show Historical Data Growth", CommandRiskLevel.READ_ONLY, UserRole.READ_ONLY, false, false, true, false),
    REPORT_GENERATE_COVERAGE("Generate Platform Coverage Report", CommandRiskLevel.STANDARD_EXECUTION, UserRole.ANALYST, false, true, true, true),
    REPORT_EXPORT_VERIFIED_RECORDS("Export Verified Historical Records", CommandRiskLevel.STANDARD_EXECUTION, UserRole.ANALYST, false, true, true, false),
    REPORT_GENERATE_STATISTICAL("Generate Statistical Intelligence Report", CommandRiskLevel.STANDARD_EXECUTION, UserRole.ANALYST, false, true, true, true),
    REPORT_COMPARE_CROSS_PLATFORM_COVERAGE("Compare Cross-Platform Coverage", CommandRiskLevel.READ_ONLY, UserRole.READ_ONLY, false, false, true, true),
    REPORT_LATEST_EXECUTIONS("Show Latest Report Executions", CommandRiskLevel.READ_ONLY, UserRole.READ_ONLY, false, false, true, false),
    REPORT_WEEKLY_SUMMARY("Generate Weekly Intelligence Summary", CommandRiskLevel.STANDARD_EXECUTION, UserRole.ANALYST, false, true, true, true),
    REPORT_DATA_QUALITY_FINDINGS("Show Data-Quality Findings", CommandRiskLevel.READ_ONLY, UserRole.READ_ONLY, false, false, true, true),
    REPORT_EXPORT_FORMAT("Export Report (PDF/CSV/JSON/HTML)", CommandRiskLevel.STANDARD_EXECUTION, UserRole.ANALYST, false, true, true, false),

    // Phase 10 Autonomous Learning & Model Evolution Governance
    MODEL_ASSESS_ELIGIBILITY("Assess Model-Training Eligibility", CommandRiskLevel.STANDARD_EXECUTION, UserRole.ANALYST, false, true, true, false),
    MODEL_PREPARE_DATASET("Prepare Chronological Dataset", CommandRiskLevel.STANDARD_EXECUTION, UserRole.ANALYST, false, true, true, false),
    MODEL_LIST_REGISTRY("List Registered Models", CommandRiskLevel.READ_ONLY, UserRole.READ_ONLY, false, false, true, false),
    MODEL_START_EXPERIMENT("Start Eligible Model Experiment", CommandRiskLevel.STANDARD_EXECUTION, UserRole.ANALYST, false, true, true, false),
    MODEL_COMPARE_VERSIONS("Compare Model Versions", CommandRiskLevel.READ_ONLY, UserRole.READ_ONLY, false, false, true, false),
    MODEL_DISPLAY_EVALUATION("Display Model Evaluation Results", CommandRiskLevel.READ_ONLY, UserRole.READ_ONLY, false, false, true, false),
    MODEL_INSPECT_DRIFT("Inspect Model Drift", CommandRiskLevel.READ_ONLY, UserRole.READ_ONLY, false, false, true, false),
    MODEL_PERFORMANCE_HISTORY("View Model Performance History", CommandRiskLevel.READ_ONLY, UserRole.READ_ONLY, false, false, true, false),
    MODEL_RECOMMEND_RETRAINING("Recommend Model Retraining", CommandRiskLevel.READ_ONLY, UserRole.READ_ONLY, false, false, true, false),
    MODEL_REQUEST_PROMOTION("Request Model Promotion", CommandRiskLevel.PRIVILEGED_EXECUTION, UserRole.ADMINISTRATOR, true, false, false, false),
    MODEL_APPROVE_OR_REJECT("Approve or Reject Model Candidate", CommandRiskLevel.DESTRUCTIVE_OR_IRREVERSIBLE, UserRole.SUPER_ADMINISTRATOR, true, false, false, false),
    MODEL_ROLLBACK_APPROVED("Roll Back Approved Model", CommandRiskLevel.DESTRUCTIVE_OR_IRREVERSIBLE, UserRole.SUPER_ADMINISTRATOR, true, false, false, false),

    // Destructive / Irreversible
    CLEAR_COMMAND_HISTORY("Clear Command Log", CommandRiskLevel.DESTRUCTIVE_OR_IRREVERSIBLE, UserRole.ADMINISTRATOR, true, false, false, false);

    companion object {
        fun fromRaw(raw: String?): CommandOperationType =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: UNSUPPORTED

        fun schedulableOperations(): List<CommandOperationType> =
            entries.filter { it.schedulable }
    }
}

enum class ConfirmationStatus(val label: String) {
    PENDING("Pending Confirmation"),
    APPROVED("Approved"),
    REJECTED("Rejected"),
    EXPIRED("Expired");

    companion object {
        fun fromRaw(raw: String?): ConfirmationStatus =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: PENDING
    }
}

enum class OperationalNotificationType(val label: String) {
    JOB_COMPLETED("Job Completed"),
    JOB_FAILED("Job Failed"),
    OBSERVATION_INTERRUPTED("Observation Interrupted"),
    PLATFORM_CONNECTION_CHANGED("Platform Connection Changed"),
    SCHEDULE_FAILED("Schedule Failed"),
    CRITICAL_DATA_INTEGRITY("Critical Data Integrity");

    companion object {
        fun fromRaw(raw: String?): OperationalNotificationType =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: JOB_COMPLETED
    }
}

enum class ScheduleFrequencyPreset(val minutes: Int, val label: String) {
    MIN_15(15, "Every 15 min"),
    MIN_30(30, "Every 30 min"),
    HOURLY(60, "Hourly"),
    EVERY_6H(360, "Every 6 hours"),
    EVERY_12H(720, "Every 12 hours"),
    DAILY(1440, "Daily")
}

data class ParsedCommandIntent(
    val originalCommand: String,
    val normalizedCommand: String,
    val operationType: CommandOperationType,
    val targetPlatform: String,
    val targetCategory: String,
    val targetTimeframe: String,
    val params: Map<String, String>,
    val paramsJson: String,
    val dedupKey: String,
    val validationError: String? = null,
    val explanation: String = "",
    val impactSummary: String = ""
)

data class CommandExecutionOutcomeP7(
    val executionId: String,
    val operationType: CommandOperationType,
    val riskLevel: CommandRiskLevel,
    val executionStatus: String,
    val jobId: String? = null,
    val confirmationId: String? = null,
    val resultSummary: String,
    val errorDetails: String? = null,
    val limitations: String = "",
    val sourceReferences: String = "none",
    val datasetFingerprint: String? = null,
    val durationMs: Long = 0L,
    val auditRef: String = "",
    val isDuplicateSkipped: Boolean = false
)

data class ScheduleRequest(
    val scheduleId: String? = null,
    val name: String,
    val operationType: CommandOperationType,
    val targetPlatform: String = "ALL",
    val targetCategory: String = "ALL",
    val frequencyMinutes: Int = 60,
    val timezoneId: String = "UTC",
    val retryLimit: Int = 2,
    val backoffSeconds: Int = 60,
    val isEnabled: Boolean = true
)

data class OperationsMetricsSnapshot(
    val activeJobs: Int = 0,
    val queuedJobs: Int = 0,
    val runningJobs: Int = 0,
    val completedJobs: Int = 0,
    val failedJobs: Int = 0,
    val cancelledJobs: Int = 0,
    val enabledSchedules: Int = 0,
    val totalSchedules: Int = 0,
    val pendingConfirmations: Int = 0,
    val unreadOperationalAlerts: Int = 0,
    val totalCommandsExecuted: Int = 0,
    val avgJobDurationMs: Long = 0L,
    val successRatePct: Int = 0
)

object ScheduleTimeCalculator {

    val supportedTimezones: List<String> = listOf(
        "UTC",
        "Africa/Lagos",
        "Europe/London",
        "Europe/Berlin",
        "America/New_York",
        "America/Los_Angeles",
        "Asia/Tokyo"
    )

    fun isValidTimezone(timezoneId: String): Boolean {
        if (timezoneId.isBlank()) return false
        return timezoneId.equals("UTC", ignoreCase = true) ||
            timezoneId.equals("GMT", ignoreCase = true) ||
            TimeZone.getAvailableIDs().any { it.equals(timezoneId, ignoreCase = true) }
    }

    fun normalizeTimezone(timezoneId: String): String {
        val trimmed = timezoneId.trim()
        return if (isValidTimezone(trimmed)) {
            TimeZone.getTimeZone(trimmed).id
        } else {
            "UTC"
        }
    }

    fun computeNextExecutionMs(
        fromEpochMs: Long,
        frequencyMinutes: Int,
        timezoneId: String
    ): Long {
        val safeMinutes = frequencyMinutes.coerceAtLeast(15)
        val tz = TimeZone.getTimeZone(normalizeTimezone(timezoneId))
        val cal = Calendar.getInstance(tz)
        cal.timeInMillis = fromEpochMs
        cal.set(Calendar.SECOND, 0)
        cal.set(Calendar.MILLISECOND, 0)
        cal.add(Calendar.MINUTE, safeMinutes)
        return cal.timeInMillis
    }

    fun formatInTimezone(epochMs: Long?, timezoneId: String): String {
        if (epochMs == null || epochMs <= 0L) return "Never"
        val tz = TimeZone.getTimeZone(normalizeTimezone(timezoneId))
        val sdf = SimpleDateFormat("yyyy-MM-dd HH:mm z", Locale.US)
        sdf.timeZone = tz
        return sdf.format(Date(epochMs))
    }
}
