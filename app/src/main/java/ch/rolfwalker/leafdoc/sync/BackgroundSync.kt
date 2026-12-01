package ch.rolfwalker.leafdoc.sync

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import ch.rolfwalker.leafdoc.LeafdocApp
import ch.rolfwalker.leafdoc.app.AppModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.concurrent.TimeUnit

/** Regular sync in the background (WorkManager, about every 30 minutes with network). Android decides the exact time. */
class SyncWorker(ctx: Context, params: WorkerParameters) : CoroutineWorker(ctx, params) {
    override suspend fun doWork(): Result {
        LeafdocApp.ensureInit(applicationContext)
        withContext(Dispatchers.Main) {
            val s = AppModel.session ?: return@withContext
            if (!s.isDemo) s.sync.sync()
        }
        return Result.success()
    }
}

object BackgroundSync {
    private const val NAME = "leafdoc.refresh"

    fun schedule(ctx: Context) {
        val req = PeriodicWorkRequestBuilder<SyncWorker>(30, TimeUnit.MINUTES)
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
            .build()
        WorkManager.getInstance(ctx).enqueueUniquePeriodicWork(NAME, ExistingPeriodicWorkPolicy.KEEP, req)
    }
}
