package com.example.data.model

enum class PlatformConnectionStatus(val label: String) {
    NOT_CONFIGURED("Not configured"),
    DISCONNECTED("Disconnected"),
    CONNECTING("Connecting"),
    HTTP_REACHABLE("HTTP reachable"),
    AUTHENTICATION_REQUIRED("Authentication required"),
    ACCESS_RESTRICTED("Access restricted"),
    DATA_VERIFIED("Data verified"),
    TEMPORARILY_UNAVAILABLE("Temporarily unavailable"),
    ERROR("Error");

    fun isDataReady(): Boolean = this == DATA_VERIFIED
    fun isReachable(): Boolean = this == HTTP_REACHABLE || this == DATA_VERIFIED

    companion object {
        fun fromRaw(raw: String?): PlatformConnectionStatus = when (raw?.trim()?.uppercase()) {
            "CONNECTED", "DATA_VERIFIED" -> DATA_VERIFIED
            "UNVERIFIED", "HTTP_REACHABLE" -> HTTP_REACHABLE
            else -> entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: NOT_CONFIGURED
        }
    }
}

enum class PlatformCategory(val id: String, val label: String) {
    SPORTSBOOK_VIRTUAL_HUB("SPORTSBOOK_VIRTUAL_HUB", "Virtual Sportsbook Hub"),
    EFOOTBALL_PORTAL("EFOOTBALL_PORTAL", "eFootball Competition Portal"),
    AUTHORIZED_DATA_FEED("AUTHORIZED_DATA_FEED", "Authorized Data API"),
    MANUAL_ARCHIVE_SOURCE("MANUAL_ARCHIVE_SOURCE", "Manual Import Source");

    companion object {
        fun fromRaw(raw: String?): PlatformCategory =
            entries.firstOrNull { it.id.equals(raw, ignoreCase = true) || it.name.equals(raw, ignoreCase = true) }
                ?: SPORTSBOOK_VIRTUAL_HUB
    }
}

enum class IntegrationMethod(val id: String, val label: String, val description: String) {
    AUTHORIZED_API(
        id = "AUTHORIZED_API",
        label = "Authorized API",
        description = "Permitted API endpoint with structured authentication, rate-limit handling, and payload validation."
    ),
    PERMITTED_WEB_OBSERVATION(
        id = "PERMITTED_WEB_OBSERVATION",
        label = "Permitted Website Observation",
        description = "Publicly accessible page reachability, change detection, and permitted structured metadata extraction."
    ),
    MANUAL_IMPORT(
        id = "MANUAL_IMPORT",
        label = "Manual Data Import",
        description = "Zero-permission CSV/JSON import with schema validation, preview, and duplicate detection."
    ),
    CUSTOM_PERMITTED_SOURCE(
        id = "CUSTOM_PERMITTED_SOURCE",
        label = "Extensible Custom Source",
        description = "Administrator-registered permitted feed or experimental research connector."
    );

    companion object {
        fun fromRaw(raw: String?): IntegrationMethod = when (raw?.trim()?.uppercase()) {
            "AUTHORIZED_API", "API" -> AUTHORIZED_API
            "PERMITTED_WEB_OBSERVATION", "WEB_OBSERVATION", "WEB" -> PERMITTED_WEB_OBSERVATION
            "MANUAL_IMPORT", "PERMITTED_MANUAL_IMPORT_OR_ENDPOINT", "MANUAL" -> MANUAL_IMPORT
            "CUSTOM_PERMITTED_SOURCE", "CUSTOM" -> CUSTOM_PERMITTED_SOURCE
            else -> entries.firstOrNull { it.id.equals(raw, ignoreCase = true) } ?: MANUAL_IMPORT
        }
    }
}

enum class AuthScheme(val id: String, val label: String, val defaultHeader: String) {
    NONE("NONE", "No Authentication", ""),
    BEARER_TOKEN("BEARER_TOKEN", "Bearer Token", "Authorization"),
    API_KEY_HEADER("API_KEY_HEADER", "API Key Header", "X-API-Key"),
    BASIC_CREDENTIALS("BASIC_CREDENTIALS", "Basic Header Value", "Authorization");

    companion object {
        fun fromRaw(raw: String?): AuthScheme =
            entries.firstOrNull { it.id.equals(raw, ignoreCase = true) } ?: NONE
    }
}

enum class ObservationSessionStatus(val label: String) {
    ACTIVE("Active"),
    PAUSED("Paused"),
    COMPLETED("Completed"),
    FAILED("Failed"),
    CANCELLED("Cancelled");

    companion object {
        fun fromRaw(raw: String?): ObservationSessionStatus =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: COMPLETED
    }
}

enum class AcquisitionTaskStatus(val label: String) {
    ENQUEUED("Enqueued"),
    RUNNING("Running"),
    SUCCEEDED("Succeeded"),
    RETRY_SCHEDULED("Retry Scheduled"),
    FAILED("Failed"),
    CANCELLED("Cancelled");

    companion object {
        fun fromRaw(raw: String?): AcquisitionTaskStatus =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: ENQUEUED
    }
}

enum class ImportJobStatus(val label: String) {
    VALIDATED_PREVIEW("Validated Preview"),
    COMPLETED("Completed"),
    PARTIAL("Partial (With Row Errors)"),
    FAILED("Failed");

    companion object {
        fun fromRaw(raw: String?): ImportJobStatus =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: VALIDATED_PREVIEW
    }
}

enum class VirtualCategory(
    val id: String,
    val displayName: String,
    val shortName: String,
    val description: String
) {
    SCHEDULED_VIRTUAL(
        id = "scheduled_virtual",
        displayName = "Scheduled Virtual Football",
        shortName = "Scheduled Virtual",
        description = "Events organized into scheduled virtual football sessions or fixtures."
    ),
    INSTANT_VIRTUAL(
        id = "instant_virtual",
        displayName = "Instant Virtual Football",
        shortName = "Instant Virtual",
        description = "Rapidly generated virtual football events where accessible information permits identification and observation."
    ),
    E_FOOTBALL(
        id = "efootball",
        displayName = "eFootball",
        shortName = "eFootball",
        description = "Electronic football competitions and matches supported by verifiable competition data."
    );

    companion object {
        fun fromId(id: String?): VirtualCategory? =
            entries.firstOrNull { it.id.equals(id, ignoreCase = true) || it.name.equals(id, ignoreCase = true) }
    }
}

enum class UserRole(val wireValue: String, val label: String, val level: Int) {
    SUPER_ADMINISTRATOR("SUPER_ADMINISTRATOR", "Super Administrator", 4),
    ADMINISTRATOR("ADMINISTRATOR", "Administrator", 3),
    ANALYST("ANALYST", "Analyst", 2),
    READ_ONLY("READ_ONLY", "Read-only User", 1);

    fun canManagePlatforms(): Boolean = level >= ADMINISTRATOR.level
    fun canOperateObservations(): Boolean = level >= ANALYST.level
    fun canManageRoles(): Boolean = level >= ADMINISTRATOR.level
    fun canExecuteCommands(): Boolean = level >= READ_ONLY.level

    companion object {
        fun fromWire(raw: String?): UserRole =
            entries.firstOrNull { it.wireValue.equals(raw, ignoreCase = true) || it.name.equals(raw, ignoreCase = true) }
                ?: READ_ONLY
    }
}

enum class CommandExecutionStatus(val label: String) {
    EXECUTED("Executed"),
    PARTIAL_PHASE_1("Partial (Current Phase)"),
    UNSUPPORTED_IN_PHASE_1("Deferred (Later Phase)"),
    INVALID("Invalid");

    companion object {
        fun fromRaw(raw: String?): CommandExecutionStatus =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: INVALID
    }
}

enum class ActivitySeverity(val label: String) {
    INFO("Info"),
    SUCCESS("Success"),
    WARNING("Warning"),
    ERROR("Error");

    companion object {
        fun fromRaw(raw: String?): ActivitySeverity =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: INFO
    }
}

enum class VerificationStatus(val label: String) {
    VERIFIED("Verified"),
    PENDING_VALIDATION("Pending Validation"),
    CONFLICTING("Conflicting"),
    UNVERIFIED("Unverified");

    companion object {
        fun fromRaw(raw: String?): VerificationStatus =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: UNVERIFIED
    }
}

enum class StandardEventStatus(val label: String) {
    SCHEDULED("Scheduled"),
    LIVE("Live"),
    COMPLETED("Completed"),
    CANCELLED("Cancelled"),
    UNKNOWN("Unknown");

    companion object {
        fun fromRaw(raw: String?): StandardEventStatus {
            val cleaned = raw?.trim()?.lowercase()?.replace("-", "_")?.replace(" ", "_") ?: return UNKNOWN
            return when (cleaned) {
                "scheduled", "upcoming", "not_started", "ns", "prematch", "pre_match", "fixture", "pending" -> SCHEDULED
                "live", "in_play", "inplay", "playing", "1h", "2h", "ht", "active", "ongoing" -> LIVE
                "completed", "finished", "ft", "ended", "settled", "final", "full_time", "closed", "done" -> COMPLETED
                "cancelled", "canceled", "postponed", "abandoned", "void", "suspended" -> CANCELLED
                else -> entries.firstOrNull { it.name.equals(cleaned, ignoreCase = true) } ?: UNKNOWN
            }
        }
    }
}

enum class EventVerificationStatus(val label: String) {
    PENDING_VERIFICATION("Pending Verification"),
    VERIFIED("Verified"),
    PARTIALLY_VERIFIED("Partially Verified"),
    REJECTED("Rejected"),
    DUPLICATE("Duplicate"),
    REQUIRES_REVIEW("Requires Review");

    companion object {
        fun fromRaw(raw: String?): EventVerificationStatus =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: PENDING_VERIFICATION
    }
}

enum class DuplicateType(val label: String) {
    NONE("None"),
    EXACT_SOURCE_DUPLICATE("Exact Source Duplicate"),
    CONTENT_DUPLICATE("Content Duplicate"),
    REPEATED_OBSERVATION("Repeated Observation");

    companion object {
        fun fromRaw(raw: String?): DuplicateType =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: NONE
    }
}

enum class IdentityMatchStatus(val label: String) {
    UNCERTAIN_PENDING_REVIEW("Uncertain · Pending Review"),
    CONFIRMED_MATCH("Confirmed Match"),
    REJECTED_DIFFERENT_EVENTS("Rejected · Different Events");

    companion object {
        fun fromRaw(raw: String?): IdentityMatchStatus =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: UNCERTAIN_PENDING_REVIEW
    }
}

enum class NavDestination(
    val route: String,
    val title: String,
    val sectionGroup: String,
    val phaseBadge: String? = null
) {
    OVERVIEW("overview", "Overview", "CORE"),
    COMMAND_CENTRE("command_centre", "Command Centre", "CORE", "P7"),
    OPERATIONS_MONITOR("operations_monitor", "Operations Monitor", "OPERATIONS", "P7"),
    LIVE_OBSERVATION("live_observation", "Observation Management", "OPERATIONS", "P2"),
    PLATFORM_CONNECTIONS("platform_connections", "Platform Connections", "OPERATIONS", "P2"),
    VIRTUAL_SCHEDULED("virtual_scheduled", "Scheduled Virtual", "VIRTUAL FOOTBALL", "P3"),
    VIRTUAL_INSTANT("virtual_instant", "Instant Virtual", "VIRTUAL FOOTBALL", "P3"),
    VIRTUAL_EFOOTBALL("virtual_efootball", "eFootball", "VIRTUAL FOOTBALL", "P3"),
    EVENT_VERIFICATION("event_verification", "Event Verification", "INTELLIGENCE", "P3"),
    EVENT_EXPLORER("event_explorer", "Event Explorer", "INTELLIGENCE", "P3"),
    HISTORICAL_VAULT("historical_vault", "Historical Vault", "INTELLIGENCE", "P4"),
    PATTERN_INTELLIGENCE("pattern_intelligence", "Pattern Intelligence", "INTELLIGENCE", "P5"),
    ANALYTICS("analytics", "Statistical Intelligence", "INTELLIGENCE", "P6"),
    CROSS_PLATFORM_INTELLIGENCE("cross_platform_intelligence", "Cross-Platform Intel", "INTELLIGENCE", "P8"),
    OBSERVATION_CALENDAR("observation_calendar", "Observation Calendar", "INTELLIGENCE", "P4"),
    REPORTS("reports", "Analytics & Reports", "INTELLIGENCE", "P9"),
    MODEL_INTELLIGENCE("model_intelligence", "Model Intelligence", "INTELLIGENCE", "P10"),
    NOTIFICATIONS("notifications", "Notifications", "SYSTEM"),
    SYSTEM_HEALTH("system_health", "System Health", "SYSTEM"),
    SETTINGS("settings", "Settings", "SYSTEM"),
    ADMINISTRATION("administration", "Administration", "SYSTEM"),
    HELP_DOCS("help_docs", "Help & Docs", "SYSTEM")
}
