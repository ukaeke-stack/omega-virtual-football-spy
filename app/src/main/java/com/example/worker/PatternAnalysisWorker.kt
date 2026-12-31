package com.example.worker

import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.CoroutineWorker
import androidx.work.Data
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.example.data.local.OmegaDatabase
import com.example.data.phase5.PatternIntelligenceEngine
import java.util.concurrent.TimeUnit

class PatternAnalysisWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        if (isStopped) return Result.success()
        val scopeType = inputData.getString(KEY_SCOPE_TYPE) ?: "INCREMENTAL"
        val platformFilter = inputData.getString(KEY_PLATFORM_FILTER)?.takeIf { it.isNotBlank() && it != "ALL" }
        val categoryFilter = inputData.getString(KEY_CATEGORY_FILTER)?.takeIf { it.isNotBlank() && it != "ALL" }

        val db = OmegaDatabase.getInstance(applicationContext)
        val engine = PatternIntelligenceEngine(db)
        return try {
            val outcome = engine.runAnalysis(
                scopeType = scopeType,
                platformFilter = platformFilter,
                categoryFilter = categoryFilter,
                actorUid = "workmanager-scheduler",
                actorRole = "ANALYST"
            )
            when {
                outcome.isSuccess -> Result.success()
                runAttemptCount < MAX_RETRIES -> Result.retry()
                else -> Result.failure()
            }
        } catch (ce: kotlinx.coroutines.CancellationException) {
            throw ce
        } catch (_: Exception) {
            if (runAttemptCount < MAX_RETRIES) Result.retry() else Result.failure()
        }
    }

    companion object {
        const val KEY_SCOPE_TYPE = "scope_type"
        const val KEY_PLATFORM_FILTER = "platform_filter"
        const val KEY_CATEGORY_FILTER = "category_filter"
        const val PERIODIC_WORK_NAME = "omega_pattern_analysis_periodic"
        const val ONE_TIME_WORK_NAME = "omega_pattern_analysis_once"
        const val MAX_RETRIES = 3

        fun schedulePeriodic(
            context: Context,
            intervalHours: Long = 6L,
            scopeType: String = "INCREMENTAL"
        ): String {
            val safeHours = intervalHours.coerceAtLeast(1L)
            val input = Data.Builder()
                .putString(KEY_SCOPE_TYPE, scopeType)
                .build()

            val request = PeriodicWorkRequestBuilder<PatternAnalysisWorker>(safeHours, TimeUnit.HOURS)
                .setInputData(input)
                .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 1L, TimeUnit.MINUTES)
                .addTag("omega_pattern_intelligence")
                .build()

            WorkManager.getInstance(context.applicationContext)
                .enqueueUniquePeriodicWork(
                    PERIODIC_WORK_NAME,
                    ExistingPeriodicWorkPolicy.KEEP,
                    request
                )
            return request.id.toString()
        }

        fun enqueueOneTime(
            context: Context,
            scopeType: String = "INCREMENTAL",
            platformFilter: String? = null,
            categoryFilter: String? = null
        ): String {
            val input = Data.Builder()
                .putString(KEY_SCOPE_TYPE, scopeType)
                .putString(KEY_PLATFORM_FILTER, platformFilter ?: "ALL")
                .putString(KEY_CATEGORY_FILTER, categoryFilter ?: "ALL")
                .build()

            val request = OneTimeWorkRequestBuilder<PatternAnalysisWorker>()
                .setInputData(input)
                .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30L, TimeUnit.SECONDS)
                .addTag("omega_pattern_intelligence")
                .build()

            WorkManager.getInstance(context.applicationContext)
                .enqueueUniqueWork(
                    ONE_TIME_WORK_NAME,
                    ExistingWorkPolicy.KEEP,
                    request
                )
            return request.id.toString()
        }

        fun cancelPeriodic(context: Context) {
            WorkManager.getInstance(context.applicationContext)
                .cancelUniqueWork(PERIODIC_WORK_NAME)
        }
    }
}
