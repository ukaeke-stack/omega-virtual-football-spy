package com.example.data.phase4

import androidx.room.withTransaction
import com.example.data.local.AuditTrailEntity
import com.example.data.local.HistoricalCorrectionRecordEntity
import com.example.data.local.HistoricalEventRecordEntity
import com.example.data.local.HistoricalExportJobEntity
import com.example.data.local.HistoricalIntegrityReportEntity
import com.example.data.local.HistoricalObservationEntity
import com.example.data.local.HistoricalSourceReferenceEntity
import com.example.data.local.NormalizedEventEntity
import com.example.data.local.OmegaDatabase
import com.example.data.model.EventVerificationStatus
import com.example.data.model.StandardEventStatus
import com.example.data.model.UserRole
import com.example.data.phase9.ExportSecretSanitizer
import java.util.UUID
import org.json.JSONArray
import org.json.JSONObject

object HistoricalVaultManager {

    private const val EXPORT_PAGE_SIZE = 500
    private const val MAX_EXPORT_RECORDS = 10_000

    suspend fun archiveNormalizedEvent(
        db: OmegaDatabase,
        normalizedEvent: NormalizedEventEntity,
        sessionId: String? = null
    ) {
        val now = System.currentTimeMillis()
        db.withTransaction {
            val historicalDao = db.historicalEventRecordDao()
            val obsDao = db.historicalObservationDao()
            val srcDao = db.historicalSourceReferenceDao()

            val existingHist = historicalDao.getByNormalizedId(normalizedEvent.normalizedEventId)
            val histEventId = existingHist?.historicalEventId ?: "hist-${UUID.randomUUID().toString().take(12)}"
            // The observation table is the source of truth for sequence allocation.
            // The denormalized event counter may be stale after older versions or recovery.
            val priorObservations = existingHist?.let { obsDao.getForEvent(histEventId) }.orEmpty()
            val seq = (priorObservations.maxOfOrNull { it.observationSequence } ?: 0) + 1
            val observationCount = priorObservations.size + 1

            val histRecord = HistoricalEventRecordEntity(
                historicalEventId = histEventId,
                normalizedEventId = normalizedEvent.normalizedEventId,
                platformId = normalizedEvent.platformId,
                categoryId = normalizedEvent.categoryId,
                sourceEventId = normalizedEvent.sourceEventId,
                homeTeamRaw = normalizedEvent.homeTeamRaw,
                awayTeamRaw = normalizedEvent.awayTeamRaw,
                homeTeamNormalized = normalizedEvent.homeTeamNormalized,
                awayTeamNormalized = normalizedEvent.awayTeamNormalized,
                competitionRaw = normalizedEvent.competitionRaw,
                competitionNormalized = normalizedEvent.competitionNormalized,
                scheduledKickoffMs = normalizedEvent.scheduledKickoffMs,
                firstObservedAtMs = existingHist?.firstObservedAtMs ?: normalizedEvent.observedAtMs,
                latestObservedAtMs = maxOf(existingHist?.latestObservedAtMs ?: 0L, normalizedEvent.latestObservationAtMs),
                homeScore = normalizedEvent.homeScore,
                awayScore = normalizedEvent.awayScore,
                eventStatusRaw = normalizedEvent.eventStatusRaw,
                eventStatusNormalized = normalizedEvent.eventStatusNormalized,
                verificationStatus = normalizedEvent.verificationStatus,
                acquisitionMethod = normalizedEvent.acquisitionMethod,
                sourceReference = normalizedEvent.sourceReference,
                rawPayload = normalizedEvent.rawPayload,
                rawPayloadSha256 = normalizedEvent.rawPayloadSha256,
                observationCount = observationCount,
                archivedAtMs = now
            )
            historicalDao.upsert(histRecord)

            val obsEntity = HistoricalObservationEntity(
                observationId = "obs-${UUID.randomUUID().toString().take(12)}",
                historicalEventId = histEventId,
                platformId = normalizedEvent.platformId,
                sessionId = sessionId,
                observationSequence = seq,
                observedAtMs = normalizedEvent.latestObservationAtMs,
                homeScore = normalizedEvent.homeScore,
                awayScore = normalizedEvent.awayScore,
                eventStatusRaw = normalizedEvent.eventStatusRaw,
                eventStatusNormalized = normalizedEvent.eventStatusNormalized,
                verificationStatus = normalizedEvent.verificationStatus,
                sourceReference = normalizedEvent.sourceReference,
                rawPayload = normalizedEvent.rawPayload,
                payloadSha256 = normalizedEvent.rawPayloadSha256,
                recordedAtMs = now
            )
            obsDao.insert(obsEntity)

            val srcRefId = "sref-${normalizedEvent.platformId}-${histEventId.take(8)}"
            val srcRef = HistoricalSourceReferenceEntity(
                sourceRefId = srcRefId,
                historicalEventId = histEventId,
                platformId = normalizedEvent.platformId,
                sourceEventId = normalizedEvent.sourceEventId,
                acquisitionMethod = normalizedEvent.acquisitionMethod,
                sourceReference = normalizedEvent.sourceReference,
                firstSeenAtMs = existingHist?.firstObservedAtMs ?: normalizedEvent.observedAtMs,
                lastSeenAtMs = now,
                payloadSha256 = normalizedEvent.rawPayloadSha256
            )
            srcDao.upsert(srcRef)
        }
    }

    suspend fun performCorrection(
        db: OmegaDatabase,
        historicalEventId: String,
        fieldName: String,
        originalValue: String,
        correctedValue: String,
        reason: String,
        actorUid: String,
        actorRole: UserRole
    ): Result<HistoricalCorrectionRecordEntity> {
        if (!actorRole.canOperateObservations()) {
            return Result.failure(SecurityException("Read-only role (${actorRole.label}) is not authorized to perform historical corrections."))
        }
        val cleanReason = reason.trim()
        if (cleanReason.isBlank()) {
            return Result.failure(IllegalArgumentException("Correction reason must not be blank."))
        }
        val normalizedField = fieldName.trim().lowercase()
        val now = System.currentTimeMillis()
        return runCatching {
            db.withTransaction {
                val record = db.historicalEventRecordDao().getById(historicalEventId)
                    ?: throw IllegalArgumentException("Historical event not found: $historicalEventId")

                // Derive authoritative original value from stored DB record to prevent spoofing
                val cleanCorrected = correctedValue.trim()
                val authoritativeOriginal: String
                val storedCorrectedValue: String
                val updatedRecord = when (normalizedField) {
                    "status", "eventstatus" -> {
                        val upper = cleanCorrected.uppercase()
                        val validStatus = upper == "FINISHED" || StandardEventStatus.entries.any { it.name == upper }
                        require(validStatus) {
                            "Unsupported status '$cleanCorrected'. Allowed: ${(StandardEventStatus.entries.map { it.name } + "FINISHED").joinToString(", ")}."
                        }
                        authoritativeOriginal = record.eventStatusNormalized
                        storedCorrectedValue = upper
                        record.copy(eventStatusNormalized = upper)
                    }
                    "verification", "verificationstatus" -> {
                        val upper = cleanCorrected.uppercase()
                        val validVer = upper in setOf("AUTOMATICALLY_VERIFIED", "CONFLICTING", "UNVERIFIED") ||
                            EventVerificationStatus.entries.any { it.name == upper }
                        require(validVer) {
                            "Unsupported verification status '$cleanCorrected'."
                        }
                        authoritativeOriginal = record.verificationStatus
                        storedCorrectedValue = upper
                        record.copy(verificationStatus = upper)
                    }
                    "homescore" -> {
                        val parsed = cleanCorrected.toIntOrNull()
                            ?: throw IllegalArgumentException("Corrected homeScore must be a valid integer.")
                        require(parsed in 0..99) { "Corrected homeScore must be between 0 and 99." }
                        authoritativeOriginal = record.homeScore?.toString() ?: "NULL"
                        storedCorrectedValue = parsed.toString()
                        record.copy(homeScore = parsed)
                    }
                    "awayscore" -> {
                        val parsed = cleanCorrected.toIntOrNull()
                            ?: throw IllegalArgumentException("Corrected awayScore must be a valid integer.")
                        require(parsed in 0..99) { "Corrected awayScore must be between 0 and 99." }
                        authoritativeOriginal = record.awayScore?.toString() ?: "NULL"
                        storedCorrectedValue = parsed.toString()
                        record.copy(awayScore = parsed)
                    }
                    else -> throw IllegalArgumentException("Unsupported correction field: '$fieldName'.")
                }

                val correction = HistoricalCorrectionRecordEntity(
                    correctionId = "corr-${UUID.randomUUID().toString().take(10)}",
                    historicalEventId = historicalEventId,
                    fieldName = normalizedField,
                    originalValue = authoritativeOriginal,
                    correctedValue = storedCorrectedValue,
                    correctionReason = cleanReason,
                    responsibleUid = actorUid,
                    responsibleRole = actorRole.wireValue,
                    correctedAtMs = now
                )

                db.historicalCorrectionRecordDao().insert(correction)
                db.historicalEventRecordDao().upsert(updatedRecord)
                db.auditTrailDao().append(
                    AuditTrailEntity(
                        auditId = "audit-${UUID.randomUUID().toString().take(10)}",
                        actorUid = actorUid,
                        actorRole = actorRole.wireValue,
                        action = "HISTORICAL_CORRECTION",
                        targetType = "HISTORICAL_EVENT",
                        targetId = historicalEventId,
                        outcome = "SUCCESS",
                        details = "Corrected $normalizedField from '$authoritativeOriginal' to '$storedCorrectedValue'. Reason: $cleanReason",
                        createdAtMs = now
                    )
                )
                correction
            }
        }
    }

    suspend fun runIntegrityCheck(db: OmegaDatabase): HistoricalIntegrityReportEntity {
        // Keep all counts, pages and observation chronology in one read/write
        // transaction so concurrent acquisitions cannot produce a mixed-time report.
        return db.withTransaction {
        val now = System.currentTimeMillis()
        val totalChecked = db.historicalEventRecordDao().getTotalCount()
        val groupedCounts = db.historicalObservationDao().getObservationCountsGrouped()
            .associate { it.historicalEventId to it.obsCount }

        // Page through historical records instead of issuing N+1 per-event queries
        var missingObs = 0
        var observationCountMismatch = 0
        var offset = 0
        while (offset < totalChecked) {
            val page = db.historicalEventRecordDao().getPage(EXPORT_PAGE_SIZE, offset)
            if (page.isEmpty()) break
            page.forEach { ev ->
                val actualCount = groupedCounts[ev.historicalEventId] ?: 0
                if (actualCount == 0) {
                    missingObs++
                }
                if (actualCount != ev.observationCount) {
                    observationCountMismatch++
                }
            }
            offset += page.size
        }

        // Scan in per-event sequence order. Detect duplicate/gapped sequence numbers
        // and timestamps that move backwards relative to the preceding observation.
        val allObs = db.historicalObservationDao().getAllChronological()
        val lastSeqByEvent = mutableMapOf<String, Int>()
        val lastObservedAtByEvent = mutableMapOf<String, Long>()
        val lastRecordedAtByEvent = mutableMapOf<String, Long>()
        var chronoAnomaly = observationCountMismatch
        allObs.forEach { obs ->
            val prevSeq = lastSeqByEvent[obs.historicalEventId]
            val prevObservedAt = lastObservedAtByEvent[obs.historicalEventId]
            val prevRecordedAt = lastRecordedAtByEvent[obs.historicalEventId]
            if (prevSeq != null && obs.observationSequence != prevSeq + 1) {
                chronoAnomaly++
            }
            if (prevObservedAt != null && obs.observedAtMs < prevObservedAt) {
                chronoAnomaly++
            }
            if (prevRecordedAt != null && obs.recordedAtMs < prevRecordedAt) {
                chronoAnomaly++
            }
            lastSeqByEvent[obs.historicalEventId] = obs.observationSequence
            lastObservedAtByEvent[obs.historicalEventId] = obs.observedAtMs
            lastRecordedAtByEvent[obs.historicalEventId] = obs.recordedAtMs
        }

        val conflictSource = db.eventDiscrepancyRecordDao().getAll().count { !it.isResolved }
        val status = if (missingObs == 0 && chronoAnomaly == 0 && conflictSource == 0) "PASSED" else "WARNING"
        val notes = "Checked $totalChecked records. Missing observations: $missingObs, Chronological anomalies: $chronoAnomaly, Conflicting sources: $conflictSource."
        val report = HistoricalIntegrityReportEntity(
            reportId = "rep-${UUID.randomUUID().toString().take(8)}",
            status = status,
            totalRecordsChecked = totalChecked,
            missingObservationsCount = missingObs,
            chronologicalAnomalyCount = chronoAnomaly,
            conflictingSourceCount = conflictSource,
            summaryNotes = notes,
            generatedAtMs = now
        )
        db.historicalIntegrityReportDao().insert(report)
        report
        }
    }

    suspend fun exportHistoricalData(
        db: OmegaDatabase,
        format: String,
        filterPlatform: String?,
        filterCategory: String?,
        startDateMs: Long?,
        endDateMs: Long?
    ): HistoricalExportJobEntity {
        val now = System.currentTimeMillis()
        val cleanPlat = filterPlatform?.takeIf { it.isNotBlank() && it != "ALL" }
        val cleanCat = filterCategory?.takeIf { it.isNotBlank() && it != "ALL" }
        val cleanFormat = format.trim().uppercase()

        val jsonArray = JSONArray()
        val csvBuilder = StringBuilder()
        if (cleanFormat != "JSON") {
            csvBuilder.append("historical_event_id,platform_id,category_id,home_team,away_team,home_score,away_score,status,verification,observations,latest_observed_at\n")
        }

        var exportedCount = 0
        var offset = 0
        while (exportedCount < MAX_EXPORT_RECORDS) {
            val page = db.historicalEventRecordDao().queryFilteredPage(
                platformId = cleanPlat,
                categoryId = cleanCat,
                startMs = startDateMs,
                endMs = endDateMs,
                limit = EXPORT_PAGE_SIZE,
                offset = offset
            )
            if (page.isEmpty()) break
            page.forEach { ev ->
                if (cleanFormat == "JSON") {
                    jsonArray.put(
                        JSONObject().apply {
                            put("historicalEventId", ev.historicalEventId)
                            put("platformId", ev.platformId)
                            put("categoryId", ev.categoryId)
                            put("homeTeam", ExportSecretSanitizer.redactSecrets(ev.homeTeamNormalized))
                            put("awayTeam", ExportSecretSanitizer.redactSecrets(ev.awayTeamNormalized))
                            put("homeScore", ev.homeScore ?: JSONObject.NULL)
                            put("awayScore", ev.awayScore ?: JSONObject.NULL)
                            put("status", ev.eventStatusNormalized)
                            put("verification", ev.verificationStatus)
                            put("observationCount", ev.observationCount)
                            put("latestObservedAtMs", ev.latestObservedAtMs)
                        }
                    )
                } else {
                    val cols = listOf(
                        ev.historicalEventId,
                        ev.platformId,
                        ev.categoryId,
                        ev.homeTeamNormalized,
                        ev.awayTeamNormalized,
                        ev.homeScore?.toString() ?: "",
                        ev.awayScore?.toString() ?: "",
                        ev.eventStatusNormalized,
                        ev.verificationStatus,
                        ev.observationCount.toString(),
                        ev.latestObservedAtMs.toString()
                    )
                    csvBuilder.append(cols.joinToString(",") { ExportSecretSanitizer.escapeCsv(it) })
                    csvBuilder.append('\n')
                }
                exportedCount++
            }
            if (page.size < EXPORT_PAGE_SIZE) break
            offset += page.size
        }

        val summary = if (cleanFormat == "JSON") jsonArray.toString() else csvBuilder.toString()
        val job = HistoricalExportJobEntity(
            jobId = "exp-${UUID.randomUUID().toString().take(10)}",
            exportFormat = cleanFormat,
            filterPlatform = cleanPlat,
            filterCategory = cleanCat,
            startDateMs = startDateMs,
            endDateMs = endDateMs,
            jobStatus = "COMPLETED",
            recordsExported = exportedCount,
            filePathOrSummary = ExportSecretSanitizer.redactSecrets(summary).take(2000),
            createdAtMs = now
        )
        db.historicalExportJobDao().upsert(job)
        return job
    }
}
