package com.mishjar.familytree.update

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.mishjar.familytree.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.concurrent.TimeUnit

/**
 * Periodic background check (every 6 hours while the device is online). When a
 * newer release exists it posts a local notification; the app itself also checks
 * on launch and from the settings dialog.
 */
class UpdateWorker(
    appContext: Context,
    params: WorkerParameters,
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        val prefs = UpdatePreferences(applicationContext)
        if (!prefs.autoCheck) return@withContext Result.success()
        val release = UpdateChecker.fetchLatestRelease(BuildConfig.UPDATE_REPO).getOrNull()
            ?: return@withContext Result.success()
        prefs.lastCheckAt = System.currentTimeMillis()
        if (release.version != prefs.skippedVersion &&
            UpdateChecker.isNewer(release.version, BuildConfig.VERSION_NAME)
        ) {
            UpdateNotifications.notifyUpdate(applicationContext, release)
        }
        Result.success()
    }
}

object UpdateScheduler {

    private const val UNIQUE_WORK = "mishjar_update_check"

    fun sync(context: Context, enabled: Boolean) {
        val manager = WorkManager.getInstance(context.applicationContext)
        if (!enabled) {
            manager.cancelUniqueWork(UNIQUE_WORK)
            return
        }
        val request = PeriodicWorkRequestBuilder<UpdateWorker>(6, TimeUnit.HOURS)
            .setConstraints(
                Constraints.Builder()
                    .setRequiredNetworkType(NetworkType.CONNECTED)
                    .build(),
            )
            .build()
        manager.enqueueUniquePeriodicWork(UNIQUE_WORK, ExistingPeriodicWorkPolicy.UPDATE, request)
    }
}
