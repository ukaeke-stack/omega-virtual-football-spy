package com.example.worker

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.example.data.local.OmegaDatabase
import kotlinx.coroutines.CancellationException

/**
 * Repairs acquisition task-history rows after the application process restarts.
 * The actual WorkManager state remains authoritative; missing/pruned WorkInfo is
 * deliberately left for manual inspection rather than guessed as a failure.
 */
class OmegaTaskHistoryRecoveryWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        return try {
            reconcilePendingAcquisitionTasks(
                db = OmegaDatabase.getInstance(applicationContext),
                workManager = WorkManager.getInstance(applicationContext),
                nowMs = System.currentTimeMillis()
            )
            Result.success()
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            if (runAttemptCount < MAX_RETRIES) Result.retry() else Result.failure()
        }
    }

    companion object {
        private const val MAX_RETRIES = 3
        const val UNIQUE_WORK_NAME = "omega_acquisition_task_history_recovery"
    }
}
