// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.data.sync

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequest
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import io.github.saltboard.SaltboardApplication
import java.util.concurrent.TimeUnit

/**
 * Background part of the smart auto-refresh: about every hour (network available, battery not
 * low) runs [FreshDataRefresher] (today, yesterday and today's 28-day context), so the app opens
 * with fresh numbers. Widgets can reuse it later.
 *
 * Note: Garmin only has new data after the watch synced to Garmin Connect on the phone.
 */
class FreshDataWorker(context: Context, params: WorkerParameters) :
    CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val refresher = (applicationContext as SaltboardApplication).container.freshDataRefresher
        return when (refresher.refresh()) {
            FreshDataRefresher.Outcome.Done -> Result.success()
            FreshDataRefresher.Outcome.Retry -> Result.retry()
        }
    }

    companion object {
        private const val UNIQUE_NAME = "saltboard-fresh-data"

        /** Starts (or keeps) the hourly job. Safe to call on every app start. */
        fun schedule(context: Context) {
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(NetworkType.CONNECTED)
                .setRequiresBatteryNotLow(true)
                .build()
            val request = PeriodicWorkRequest.Builder(
                FreshDataWorker::class.java,
                1,
                TimeUnit.HOURS,
            )
                .setConstraints(constraints)
                .build()
            WorkManager.getInstance(
                context,
            ).enqueueUniquePeriodicWork(UNIQUE_NAME, ExistingPeriodicWorkPolicy.UPDATE, request)
        }

        /** Stops the job (signed out: there is nothing to refresh). */
        fun cancel(context: Context) {
            WorkManager.getInstance(context).cancelUniqueWork(UNIQUE_NAME)
        }
    }
}
