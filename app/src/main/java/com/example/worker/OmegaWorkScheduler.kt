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

interface AcquisitionScheduler {
    fun schedulePeriodicPlatformCheck(
        platformId: String,
        intervalMinutes: Int,
        sessionId: String? = null,
        verifyData: Boolean = true
    ): String

    fun enqueueImmediatePlatformCheck(
        platformId: String,
        sessionId: String? = null,
        verifyData: Boolean = true
    ): String

    fun cancelPlatformWork(platformId: String)
}

class OmegaWorkScheduler(
    private val context: Context
) : AcquisitionScheduler {

    override fun schedulePeriodicPlatformCheck(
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

        WorkManager.getInstance(context.applicationContext)
            .enqueueUniquePeriodicWork(
                uniqueName,
                ExistingPeriodicWorkPolicy.UPDATE,
                request
            )

        return request.id.toString()
    }

    override fun enqueueImmediatePlatformCheck(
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

        WorkManager.getInstance(context.applicationContext)
            .enqueueUniqueWork(
                uniqueName,
                ExistingWorkPolicy.KEEP,
                request
            )

        return request.id.toString()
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
