package com.petertv.app

import android.app.Application
import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import java.util.concurrent.TimeUnit

class PeterApp : Application() {
    override fun onCreate() {
        super.onCreate()
        PlaylistRepo.init(this)
    }
}

/** Actualiza todas las listas en segundo plano cada X horas. */
class UpdateWorker(ctx: Context, params: WorkerParameters) : CoroutineWorker(ctx, params) {
    override suspend fun doWork(): Result {
        PlaylistRepo.init(applicationContext)
        for (p in PlaylistRepo.playlists()) PlaylistRepo.refresh(p)
        PlaylistRepo.lastAutoRun = System.currentTimeMillis()
        return Result.success()
    }

    companion object {
        private const val NAME = "petertv-auto-update"

        fun schedule(ctx: Context, mode: Int) {
            val wm = WorkManager.getInstance(ctx)
            val hours = when (mode) {
                2 -> 6L
                3 -> 12L
                4 -> 24L
                else -> 0L
            }
            if (hours == 0L) {
                wm.cancelUniqueWork(NAME)
                return
            }
            val req = PeriodicWorkRequestBuilder<UpdateWorker>(hours, TimeUnit.HOURS)
                .setConstraints(
                    Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()
                )
                .build()
            wm.enqueueUniquePeriodicWork(NAME, ExistingPeriodicWorkPolicy.UPDATE, req)
        }
    }
}
