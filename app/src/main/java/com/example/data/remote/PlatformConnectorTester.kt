package com.example.data.remote

import com.example.data.local.PlatformEntity
import com.example.data.local.SourceConfigEntity
import com.example.data.model.IntegrationMethod
import com.example.data.model.PlatformConnectionStatus
import com.example.data.security.SourceUrlValidator
import okhttp3.OkHttpClient

data class ConnectionTestOutcome(
    val status: PlatformConnectionStatus,
    val message: String,
    val httpReachable: Boolean = false,
    val dataIntegrationVerified: Boolean = false,
    val latencyMs: Long? = null,
    val httpCode: Int? = null,
    val contentType: String? = null
)

/**
 * Modular Connector Registry & Test Facade.
 * Routes probe and verification requests across Authorized API, Permitted Website Observation,
 * and Extensible Custom Source implementations without ever marking HTTP reachability as DATA_VERIFIED.
 */
class PlatformConnectorTester(
    client: OkHttpClient = OkHttpClient.Builder().followRedirects(false).build(),
    private val urlValidator: SourceUrlValidator = SourceUrlValidator()
) {
    private val apiConnector = AuthorizedApiConnector(client, urlValidator)
    private val webConnector = PermittedWebObservationConnector(client, urlValidator)

    /**
     * Backward-compatible Phase 1 reachability test entrypoint.
     */
    suspend fun testEndpoint(platformName: String, rawEndpointUrl: String): ConnectionTestOutcome {
        val dummyPlatform = PlatformEntity(
            platformId = platformName.lowercase(),
            name = platformName,
            connectionStatus = PlatformConnectionStatus.NOT_CONFIGURED.name,
            integrationType = IntegrationMethod.AUTHORIZED_API.id,
            endpointUrl = rawEndpointUrl
        )
        val dummyConfig = SourceConfigEntity(
            platformId = dummyPlatform.platformId,
            integrationMethod = IntegrationMethod.AUTHORIZED_API.id,
            apiEndpointUrl = rawEndpointUrl
        )
        val res = executeAcquisitionCheck(
            platform = dummyPlatform,
            config = dummyConfig,
            verifyData = false,
            authHeader = null,
            previousContentHash = null
        )
        return ConnectionTestOutcome(
            status = res.resultingStatus,
            message = res.message,
            httpReachable = res.websiteReachable || res.endpointReachable,
            dataIntegrationVerified = res.validationPassed && res.relevantDataRetrieved,
            latencyMs = res.latencyMs,
            httpCode = res.httpCode
        )
    }

    suspend fun executeAcquisitionCheck(
        platform: PlatformEntity,
        config: SourceConfigEntity,
        verifyData: Boolean,
        authHeader: Pair<String, String>?,
        previousContentHash: String?
    ): AcquisitionCheckResult {
        if (!platform.isEnabled) {
            return AcquisitionCheckResult(
                resultingStatus = PlatformConnectionStatus.DISCONNECTED,
                websiteReachable = false,
                endpointReachable = false,
                authSucceeded = false,
                relevantDataRetrieved = false,
                validationPassed = false,
                message = "${platform.name} is currently disabled by operator.",
                failureReason = "Platform disabled"
            )
        }

        val method = IntegrationMethod.fromRaw(config.integrationMethod.ifBlank { platform.integrationType })
        return when (method) {
            IntegrationMethod.MANUAL_IMPORT -> {
                if (verifyData) {
                    AcquisitionCheckResult(
                        resultingStatus = if (platform.eventsObservedCount > 0 || platform.lastSuccessfulObservationMs != null) {
                            PlatformConnectionStatus.DATA_VERIFIED
                        } else {
                            PlatformConnectionStatus.NOT_CONFIGURED
                        },
                        websiteReachable = false,
                        endpointReachable = false,
                        authSucceeded = false,
                        relevantDataRetrieved = platform.lastSuccessfulObservationMs != null,
                        validationPassed = platform.lastSuccessfulObservationMs != null,
                        message = if (platform.lastSuccessfulObservationMs != null) {
                            "${platform.name} uses Manual Data Import with verified import job(s)."
                        } else {
                            "${platform.name} is set to Manual Data Import. Supply a CSV or JSON file to validate and ingest records."
                        },
                        failureReason = if (platform.lastSuccessfulObservationMs == null) "No manual import committed yet" else null
                    )
                } else {
                    val webUrl = config.websiteUrl.trim().ifBlank { platform.endpointUrl.trim() }
                    if (webUrl.isBlank()) {
                        AcquisitionCheckResult(
                            resultingStatus = PlatformConnectionStatus.NOT_CONFIGURED,
                            websiteReachable = false,
                            endpointReachable = false,
                            authSucceeded = false,
                            relevantDataRetrieved = false,
                            validationPassed = false,
                            message = "${platform.name} is configured for Manual Data Import (no HTTP probe URL configured)."
                        )
                    } else {
                        webConnector.executeCheck(platform, config, verifyData = false, authHeader = null, previousContentHash = previousContentHash)
                    }
                }
            }
            IntegrationMethod.PERMITTED_WEB_OBSERVATION -> {
                webConnector.executeCheck(platform, config, verifyData, authHeader, previousContentHash)
            }
            IntegrationMethod.AUTHORIZED_API,
            IntegrationMethod.CUSTOM_PERMITTED_SOURCE -> {
                apiConnector.executeCheck(platform, config, verifyData, authHeader, previousContentHash)
            }
        }
    }
}
