package com.example.igtofb

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import java.io.File
import java.util.concurrent.TimeUnit

class CacheCleanupWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val cutoff = System.currentTimeMillis() - TimeUnit.HOURS.toMillis(24)
        cleanOlderThan(File(applicationContext.filesDir, "pending"), cutoff)
        cleanOlderThan(applicationContext.cacheDir, cutoff)
        return Result.success()
    }

    private fun cleanOlderThan(dir: File, cutoffMs: Long) {
        if (!dir.exists()) return
        dir.listFiles()?.forEach { file ->
            if (file.isDirectory) {
                cleanOlderThan(file, cutoffMs)
                if (file.listFiles().isNullOrEmpty() && file.lastModified() < cutoffMs) {
                    file.delete()
                }
            } else if (
                (file.name.endsWith(".mp4") ||
                    file.name.endsWith(".mp3") ||
                    file.name.endsWith(".txt")) &&
                file.lastModified() < cutoffMs
            ) {
                file.delete()
            }
        }
    }

    companion object {
        fun schedule(context: Context) {
            val req = PeriodicWorkRequestBuilder<CacheCleanupWorker>(24, TimeUnit.HOURS)
                .build()
            WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                "daily_cache_cleanup",
                ExistingPeriodicWorkPolicy.KEEP,
                req
            )
        }
    }
}
