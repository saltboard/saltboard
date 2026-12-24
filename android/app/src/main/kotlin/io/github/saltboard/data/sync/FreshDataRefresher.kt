// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.data.sync

import io.github.saltboard.core.time.AppClock
import io.github.saltboard.core.time.SystemAppClock
import io.github.saltboard.data.auth.CredentialStore
import io.github.saltboard.data.error.GarminException
import io.github.saltboard.data.model.TodayCard
import io.github.saltboard.data.repository.DayCall
import io.github.saltboard.data.repository.DayCalls
import io.github.saltboard.data.repository.GarminRepository
import io.github.saltboard.data.repository.loadPart
import java.time.LocalDate
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.first

/**
 * One background refresh of what Today needs ([requests]), run by [FreshDataWorker]. It goes
 * through the normal repository, so the cache policy applies: only stale data is requested and
 * settled days are never refetched (after noon yesterday costs nothing).
 *
 * @param awaitAuthSignOut waits for the sign-out that a lost login started
 *   (`SessionManager.awaitAuthSignOut`).
 * @param shownCards the cards of Today that are not hidden: nothing else is asked for.
 * @param clock the app clock (today's date).
 */
class FreshDataRefresher(
    private val credentials: CredentialStore,
    private val repository: GarminRepository,
    private val awaitAuthSignOut: suspend () -> Unit,
    private val shownCards: suspend () -> Collection<TodayCard>,
    private val clock: AppClock = SystemAppClock,
) {
    /** What the worker tells WorkManager after a refresh. */
    enum class Outcome {
        /** Finished, or nothing to do: wait for the next hourly run. */
        Done,

        /** No connection or Garmin's rate limit: WorkManager retries with its backoff. */
        Retry,
    }

    /** One call of the refresh: [call] for [date]. */
    data class Request(val call: DayCall<*>, val date: LocalDate)

    /**
     * Refreshes every request of [requests] in parallel (each on its own, so one failure does not
     * stop the others). Signed out, nothing is requested.
     */
    suspend fun refresh(): Outcome {
        if (!credentials.hasApiKey.first()) return Outcome.Done
        val cards = shownCards()
        val errors: List<GarminException> = coroutineScope {
            requests(clock.today(), cards).map { (call, date) ->
                async { loadPart { call.load(repository, date) }.errorOrNull }
            }.awaitAll().filterNotNull()
        }
        if (errors.any { it.requiresLogin }) {
            // The executor already reported it: the session signs out (key, token, cache), so the
            // next app start opens Login. The refresh never navigates; it only lets the wipe finish
            // before the process may stop. Nothing to retry.
            awaitAuthSignOut()
            return Outcome.Done
        }
        val retry = errors.any {
            it is GarminException.Network || it is GarminException.RateLimited
        }
        return if (retry) Outcome.Retry else Outcome.Done
    }

    companion object {
        /**
         * The calls of one refresh: the parts of [today] and yesterday, and today's 28-day context
         * (only its live tail, yesterday and today, goes to Garmin): the same calls as Today with
         * the shown [cards] ([DayCalls.forCards]), without forcing a refresh.
         */
        fun requests(today: LocalDate, cards: Collection<TodayCard>): List<Request> {
            val (context, day) = DayCalls.forCards(cards).partition { it in DayCalls.context }
            return listOf(today, today.minusDays(1)).flatMap { date ->
                day.map { Request(it, date) }
            } + context.map { Request(it, today) }
        }
    }
}
