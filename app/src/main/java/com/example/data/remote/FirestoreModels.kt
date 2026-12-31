package com.example.data.remote

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

@Keep
@IgnoreExtraProperties
data class FirestoreUserProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val email: String = "",
    val displayName: String = "",
    val role: String = "READ_ONLY",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class FirestoreAdminEntry(
    @DocumentId val id: String = "",
    val userId: String = "",
    val email: String = "",
    val role: String = "ADMINISTRATOR",
    val grantedBy: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class FirestorePlatformSource(
    @DocumentId val id: String = "",
    val platformId: String = "",
    val name: String = "",
    val connectionStatus: String = "NOT_CONFIGURED",
    val integrationType: String = "PERMITTED_MANUAL_IMPORT_OR_ENDPOINT",
    val endpointUrl: String = "",
    val monitoringEnabled: Boolean = false,
    val monitoringStatus: String = "IDLE",
    val dataAvailability: String = "PHASE_2_PENDING",
    val dataQualityScore: Long = 0L,
    val eventsObservedCount: Long = 0L,
    val latestError: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class FirestoreCommandRecord(
    @DocumentId val id: String = "",
    val userId: String = "",
    val rawCommand: String = "",
    val interpretedIntent: String = "",
    val targetPlatform: String = "",
    val targetCategory: String = "",
    val targetTimeframe: String = "",
    val executionStatus: String = "INVALID",
    val resultSummary: String = "",
    val limitations: String = "",
    val evidenceRefs: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class FirestoreSettingEntry(
    @DocumentId val id: String = "",
    val settingKey: String = "",
    val settingValue: String = "",
    val section: String = "GENERAL",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class FirestoreAuditLog(
    @DocumentId val id: String = "",
    val actorUid: String = "",
    val actorRole: String = "",
    val action: String = "",
    val targetType: String = "",
    val targetId: String = "",
    val outcome: String = "",
    val details: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null
)
