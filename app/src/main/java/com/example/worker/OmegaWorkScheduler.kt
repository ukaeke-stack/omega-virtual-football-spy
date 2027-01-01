package com.example.worker

import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.Data
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

interface AcquisitionScheduler {
    suspend fun schedulePeriodicPlatformCheck(
        platformId: String,
        intervalMinutes: Int,
        sessionId: String? = null,
        verifyData: Boolean = true
    ): String

    suspend fun enqueueImmediatePlatformCheck(
        platformId: String,
        sessionId: String? = null,
        verifyData: Boolean = true
    ): String

    fun cancelPlatformWork(platformId: String)
}

class OmegaWorkScheduler(
    private val context: Context
) : AcquisitionScheduler {

    override suspend fun schedulePeriodicPlatformCheck(
        platformId: String,
        intervalMinutes: Int,
        sessionId: String?,
        verifyData: Boolean
    ): String {
        val uniqueName = periodicWorkName(platformId)
        val safeMinutes = intervalMinutes.coerceAtLeast(15).toLong()
        val input = Data.Builder()
            .putString(OmegaConnectionCheckWorker.KEY_PLATFORM_ID, platformId)
            .putString(OmegaConnectionCheckWorker.KEY_SESSION_ID, sessionId ?: "")
            .putString(OmegaConnectionCheckWorker.KEY_TRIGGER_TYPE, "PERIODIC")
            .putBoolean(OmegaConnectionCheckWorker.KEY_VERIFY_DATA, verifyData)
            .putString(OmegaConnectionCheckWorker.KEY_UNIQUE_WORK_NAME, uniqueName)
            .build()

        val constraints = Constraints.Builder()
            .setRequiredNetworkType(NetworkType.CONNECTED)
            .build()

        val request = PeriodicWorkRequestBuilder<OmegaConnectionCheckWorker>(
            safeMinutes,
            TimeUnit.MINUTES
        )
            .setConstraints(constraints)
            .setInputData(input)
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30L, TimeUnit.SECONDS)
            .addTag("omega_acquisition")
            .addTag("platform_$platformId")
            .build()

        val wm = WorkManager.getInstance(context.applicationContext)
        val operation = wm.enqueueUniquePeriodicWork(
            uniqueName,
            ExistingPeriodicWorkPolicy.UPDATE,
            request
        )
        return resolveEnqueuedWorkId(wm, uniqueName, request.id.toString(), operation)
    }

    override suspend fun enqueueImmediatePlatformCheck(
        platformId: String,
        sessionId: String?,
        verifyData: Boolean
    ): String {
        val uniqueName = oneTimeWorkName(platformId)
        val input = Data.Builder()
            .putString(OmegaConnectionCheckWorker.KEY_PLATFORM_ID, platformId)
            .putString(OmegaConnectionCheckWorker.KEY_SESSION_ID, sessionId ?: "")
            .putString(OmegaConnectionCheckWorker.KEY_TRIGGER_TYPE, "ONE_TIME")
            .putBoolean(OmegaConnectionCheckWorker.KEY_VERIFY_DATA, verifyData)
            .putString(OmegaConnectionCheckWorker.KEY_UNIQUE_WORK_NAME, uniqueName)
            .build()

        val constraints = Constraints.Builder()
            .setRequiredNetworkType(NetworkType.CONNECTED)
            .build()

        val request = OneTimeWorkRequestBuilder<OmegaConnectionCheckWorker>()
            .setConstraints(constraints)
            .setInputData(input)
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30L, TimeUnit.SECONDS)
            .addTag("omega_acquisition")
            .addTag("platform_$platformId")
            .build()

        val wm = WorkManager.getInstance(context.applicationContext)
        val operation = wm.enqueueUniqueWork(
            uniqueName,
            ExistingWorkPolicy.KEEP,
            request
        )
        return resolveEnqueuedWorkId(wm, uniqueName, request.id.toString(), operation)
    }

    private suspend fun resolveEnqueuedWorkId(
        workManager: WorkManager,
        uniqueName: String,
        fallbackId: String,
        operation: androidx.work.Operation
    ): String = withContext(Dispatchers.IO) {
        // KEEP may retain an older request, and UPDATE may update an existing
        // periodic request. The new request ID is not necessarily the worker ID.
        operation.result.get()
        workManager.getWorkInfosForUniqueWork(uniqueName).get()
            .firstOrNull {
                it.state == androidx.work.WorkInfo.State.ENQUEUED ||
                    it.state == androidx.work.WorkInfo.State.RUNNING ||
                    it.state == androidx.work.WorkInfo.State.BLOCKED
            }?.id?.toString() ?: fallbackId
    }

    override fun cancelPlatformWork(platformId: String) {
        val wm = WorkManager.getInstance(context.applicationContext)
        wm.cancelUniqueWork(periodicWorkName(platformId))
        wm.cancelUniqueWork(oneTimeWorkName(platformId))
    }

    companion object {
        fun periodicWorkName(platformId: String): String = "omega_periodic_$platformId"
        fun oneTimeWorkName(platformId: String): String = "omega_once_$platformId"
    }
}
