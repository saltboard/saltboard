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
import io.github.saltboard.core.time.DateRange
import io.github.saltboard.data.network.GarminException
import io.github.saltboard.data.repository.loadPart
import java.time.LocalDate
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.first

/**
 * Background part of the smart auto-refresh: about every hour (network available, battery not low) refreshes
 * what Today needs for today and yesterday, so the app opens with fresh numbers. It goes through the normal
 * repository, so the cache policy applies: only stale data is requested and settled days are never refetched
 * (after noon yesterday costs nothing). Widgets can reuse it later.
 *
 * Note: Garmin only has new data after the watch synced to Garmin Connect on the phone.
 */
class FreshDataWorker(context: Context, params: WorkerParameters) :
    CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val container = (applicationContext as SaltboardApplication).container
        if (!container.credentials.hasApiKey.first()) return Result.success()
        val repository = container.repository
        val today = LocalDate.now()
        val errors: List<GarminException> = coroutineScope {
            val days = listOf(today, today.minusDays(1)).map { date ->
                async { repository.day(date).errors }
            }
            // Today's baselines (28 days): only the live tail (yesterday + today) is requested.
            val baselineRange = DateRange(today.minusDays(TODAY_CONTEXT_DAYS), today)
            val ranges = listOf(
                async { loadPart { repository.dailySummaries(baselineRange) }.errorOrNull },
                async { loadPart { repository.sleepSummaries(baselineRange) }.errorOrNull },
            )
            days.awaitAll().flatten() + ranges.awaitAll().filterNotNull()
        }
        if (errors.any { it.requiresLogin }) {
            // The executor already reported it: the session signs out (key, token, cache), so the
            // next app start opens Login. The worker never navigates; it only lets the wipe finish
            // before the process may stop. Nothing to retry.
            container.session.awaitAuthSignOut()
            return Result.success()
        }
        return when {
            errors.any {
                it is GarminException.Network || it is GarminException.RateLimited
            } -> Result.retry()

            else -> Result.success()
        }
    }

    companion object {
        private const val UNIQUE_NAME = "saltboard-fresh-data"

        /** Same window as Today's baselines (TodayViewModel). */
        private const val TODAY_CONTEXT_DAYS = 28L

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
