// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.data.prefetch

import io.github.saltboard.core.metric.FitnessMath
import io.github.saltboard.core.time.AppClock
import io.github.saltboard.core.time.DateRange
import io.github.saltboard.core.time.SystemAppClock
import io.github.saltboard.data.error.GarminException
import io.github.saltboard.data.network.PrefetchRequest
import io.github.saltboard.data.repository.DayCalls
import io.github.saltboard.data.repository.GarminRepository
import io.github.saltboard.data.repository.MeHistoryPart
import io.github.saltboard.data.repository.PeriodCall
import io.github.saltboard.data.repository.PeriodCalls
import io.github.saltboard.data.repository.PrefetchFocus
import io.github.saltboard.data.repository.PrefetchFocusSink
import io.github.saltboard.data.repository.PrefetchItem
import io.github.saltboard.data.repository.ScreenRequests
import io.github.saltboard.data.repository.SummaryPages
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/**
 * The device state prefetch depends on, re-read before every request (architecture.md section 10.2,
 * rule 7).
 */
data class PrefetchState(
    /**
     * False when offline, in Battery Saver, with Data Saver on, on a low battery or a hot device.
     */
    val allowed: Boolean,
    /** On a metered network the scope shrinks ([PrefetchRules]: days ±1 by default). */
    val metered: Boolean,
)

/** Reads [PrefetchState]; Android APIs behind an interface so the queue is testable with a fake. */
fun interface PrefetchConditions {
    fun current(): PrefetchState
}

/**
 * The network side prefetch waits on: foreground requests in flight and the shared 429 cooldown.
 */
interface PrefetchGate {
    val foregroundInFlight: StateFlow<Int>

    fun isCoolingDown(): Boolean
}

/** One repository call of an item ([key] identifies it, e.g. `day/2026-12-02/sleep`). */
class PrefetchPart(val item: PrefetchItem, val key: String, val fetch: suspend () -> Unit)

/**
 * The repository calls a screen makes for an item, one part per call, so prefetch can stop between
 * them.
 */
fun interface PrefetchTarget {
    fun parts(item: PrefetchItem): List<PrefetchPart>
}

/**
 * The same calls as the screens: [DayCalls] for a day (its parts and Today's 28-day context) and
 * for a metric detail's day part (one call), and
 * [PeriodCalls] for a week or month (the period's and its comparison period's own parts plus the
 * baseline and the fitness age), so a prefetched page can be shown from the cache alone; one call
 * per block of the VO2max years of Me, and what its other cards need of the past.
 * Through the normal repository and executor: the cache answers settled data for free, and the
 * executor's per-key lock joins a running foreground request.
 */
class RepositoryPrefetchTarget(
    private val repository: GarminRepository,
    private val clock: AppClock = SystemAppClock,
) : PrefetchTarget {
    override fun parts(item: PrefetchItem): List<PrefetchPart> = when (item) {
        is PrefetchItem.Day -> DayCalls.all.map { call ->
            PrefetchPart(item, "day/${item.date}/${call.name}") {
                call.load(repository, item.date)
            }
        }

        is PrefetchItem.Period -> listOf(item.range, item.previous).flatMap { r ->
            PeriodCalls.own.map { call -> periodPart(item, call, r) }
        }.distinctBy { it.key } + PeriodCalls.context.map { periodPart(item, it, item.range) }

        is PrefetchItem.DayPart -> listOf(
            PrefetchPart(item, "day/${item.date}/${item.call.name}") {
                item.call.load(repository, item.date)
            },
        )

        is PrefetchItem.Vo2Years -> item.blocks.map { block ->
            PrefetchPart(item, "vo2/$block") { repository.maxMetrics(block) }
        }

        is PrefetchItem.MeHistory -> meHistory(item)
    }

    /** One part per request, except the 28-day buckets of the compared days and nights. */
    private fun meHistory(item: PrefetchItem.MeHistory): List<PrefetchPart> = when (item.part) {
        MeHistoryPart.Compared -> ScreenRequests.comparedBefore(item.today).let { range ->
            listOf(
                PrefetchPart(item, "me/$range/days") { repository.dailySummaries(range) },
                PrefetchPart(item, "me/$range/nights") { repository.sleepSummaries(range) },
            )
        }

        MeHistoryPart.Months -> SummaryPages.of(item.today).map { page ->
            PrefetchPart(item, "me/$page/page") { repository.dailySummaryPage(page) }
        }

        MeHistoryPart.FitnessAges -> FitnessMath.comparedSampleDates(item.today).map { day ->
            PrefetchPart(item, "day/$day/${DayCalls.fitnessAge.name}") {
                DayCalls.fitnessAge.load(repository, day)
            }
        }
    }

    /** [call] of [range], keyed `period/<range>/<name>`. */
    private fun periodPart(item: PrefetchItem, call: PeriodCall<*>, range: DateRange) =
        PrefetchPart(item, "period/$range/${call.name}") {
            call.load(repository, range, clock.today())
        }
}

/**
 * App-scoped prefetch queue (android/docs/architecture.md section 10): one worker, at most one
 * request in flight, started only when no foreground request runs plus a quiet period. A new
 * [focus] drops the queue and plans again (the part in flight finishes; its response is cached).
 * Prefetch stops on a 429 or an active cooldown (never retries), drops an item on a network error,
 * stops when login is required and runs only while a screen is visible ([clearFocus] on stop).
 *
 * What is planned and the budgets come from [rules] ([PrefetchRules]); the app runs without budgets
 * (a 429 is the throttle). Optional budgets (per session and per rolling minute) are counted only
 * for requests that really go to Garmin, and separately for days and for weeks/months
 * ([BudgetKind]), so one kind never uses up the other's. A cache hit never waits for the per-minute
 * budget, and a new focus ends that wait at once (so Trends is still preloaded
 * after a day prefetch).
 *
 * @param clock today and epoch millis (virtual time in tests).
 */
class Prefetcher(
    private val target: PrefetchTarget,
    private val gate: PrefetchGate,
    private val conditions: PrefetchConditions,
    private val scope: CoroutineScope,
    private val dispatcher: CoroutineDispatcher,
    private val clock: AppClock = SystemAppClock,
    /** What to prefetch and how much it may spend (the app's rules; tests pass their own). */
    private val rules: PrefetchRules = PrefetchRules.App,
) : PrefetchFocusSink {
    private val queue = MutableStateFlow<List<PrefetchPart>>(emptyList())

    private val completedItems = MutableSharedFlow<PrefetchItem>(
        extraBufferCapacity = COMPLETED_BUFFER,
        onBufferOverflow = BufferOverflow.DROP_OLDEST,
    )

    /**
     * Items whose last part has just finished (fetched or already cached). Screens peek the cache
     * for them then, so the neighbouring page is drawn with data before the user swipes to it.
     */
    override val completed: SharedFlow<PrefetchItem> = completedItems.asSharedFlow()

    /** Wait a quiet period before the next part: set by a new focus and by foreground traffic. */
    @Volatile
    private var needsQuiet = true

    /** The budgets of this session, one per kind of item; guarded by `this`. */
    private val budgets = BudgetKind.entries.associateWith { Budget() }
    private var hiddenSinceMillis: Long? = null

    /**
     * Bumped by every [focus] and [clearFocus]: a request waiting for the per-minute budget gives
     * way.
     */
    private val focusChanges = MutableStateFlow(0L)

    private var started = false
    private var currentFocus: PrefetchFocus? = null

    /** Requests sent this session, all kinds together (for tests and debugging). */
    val requestsThisSession: Int get() = synchronized(this) {
        budgets.values.sumOf { it.sessionRequests }
    }

    /** Parts still queued, in order (for tests). */
    val queuedKeys: List<String> get() = queue.value.map { it.key }

    /**
     * The user now looks at [focus] (after the screen's own load): plan again and drop the old
     * queue.
     */
    override fun focus(focus: PrefetchFocus) {
        synchronized(this) {
            val hidden = hiddenSinceMillis
            if (hidden != null && clock.nowMillis() - hidden >= rules.newSessionAfterMillis) {
                budgets.values.forEach { it.reset() }
            }
            hiddenSinceMillis = null
            currentFocus = focus
        }
        needsQuiet = true
        val state = conditions.current()
        val parts = if (state.allowed) {
            PrefetchPlanner.plan(focus, clock.today(), state.metered, rules).flatMap {
                target.parts(it)
            }.distinctBy { it.key }
        } else {
            emptyList()
        }
        queue.value = parts
        focusChanges.update { it + 1 }
        ensureWorker()
    }

    /**
     * The screen that reported [focus] (or the app) went away: drop the queue, nothing runs from
     * the background. A screen leaving after another one already took the focus (tab switch
     * animations) changes nothing.
     */
    override fun clearFocus(focus: PrefetchFocus?) {
        synchronized(this) {
            if (focus != null && focus != currentFocus) return
            currentFocus = null
            if (hiddenSinceMillis == null) hiddenSinceMillis = clock.nowMillis()
        }
        queue.value = emptyList()
        focusChanges.update { it + 1 }
    }

    /**
     * The screen that has the focus is navigating (a swipe or a tap to another page): drop the
     * queue at once, so nothing is prefetched around a page the user is leaving. The next [focus]
     * (after the new page has settled and loaded) plans again; the part in flight finishes.
     */
    override fun pause() {
        queue.value = emptyList()
        focusChanges.update { it + 1 }
    }

    private fun ensureWorker() {
        synchronized(this) {
            if (started) return
            started = true
        }
        scope.launch(dispatcher) { work() }
    }

    private suspend fun work() {
        while (true) {
            queue.first { it.isNotEmpty() }
            // Foreground idle, then a quiet period with still nothing in flight: once after a new
            // focus or after foreground traffic, not before every part (7 parts of a day would take
            // 3.5 s).
            if (needsQuiet || gate.foregroundInFlight.value != 0) {
                gate.foregroundInFlight.first { it == 0 }
                delay(rules.quietMillis)
                if (gate.foregroundInFlight.value != 0) continue
                needsQuiet = false
            }
            val current = queue.value
            val part = current.firstOrNull() ?: continue
            if (!conditions.current().allowed || gate.isCoolingDown()) {
                queue.value = emptyList()
                continue
            }
            // Take the part only if the queue was not replaced meanwhile (a new focus plans again).
            if (!queue.compareAndSet(current, current.drop(1))) continue
            val focusChange = focusChanges.value
            try {
                val request =
                    PrefetchRequest { awaitRequestSlot(part.item.budgetKind, focusChange) }
                withContext(request) { part.fetch() }
                partDone(part)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Superseded) {
                // A new focus came while waiting for the per-minute budget: its queue is already in
                // place. Foreground traffic instead: give way (it may need this very key, whose
                // lock the wait holds) and take the part again after the quiet period.
                if (focusChanges.value == focusChange) {
                    needsQuiet = true
                    queue.update { listOf(part) + it }
                }
            } catch (e: BudgetSpent) {
                // No requests left for this kind: drop the item; cached items (free) can still
                // complete.
                dropItem(part.item)
            } catch (e: GarminException) {
                when {
                    // Login needed (the screens handle it) or rate limited: stop until the next
                    // focus.
                    e.requiresLogin || e is GarminException.RateLimited -> queue.value = emptyList()

                    // Garmin has nothing for this part (e.g. no fitness age for a date): a final
                    // answer, the page shows the part as missing, so the item can still be reported
                    // done.
                    e is GarminException.NotFound -> partDone(part)

                    // Network and other errors: drop the rest of this item, no retry.
                    else -> dropItem(part.item)
                }
            } catch (e: Exception) {
                dropItem(part.item)
            }
        }
    }

    /** Reports [part]'s item done when no other part of it is queued any more. */
    private fun partDone(part: PrefetchPart) {
        if (queue.value.none { it.item == part.item }) completedItems.tryEmit(part.item)
    }

    private fun dropItem(item: PrefetchItem) {
        queue.update { parts -> parts.filterNot { it.item == item } }
    }

    /**
     * Called by the executor right before a prefetch request goes to Garmin (never for a cache
     * hit): takes a request from the [kind]'s budget, waiting while its rolling minute is full.
     * Throws [BudgetSpent] when the session budget of [kind] is used up, and [Superseded] when a
     * new focus (or clear) or a foreground request comes during the wait, so the new focus starts
     * at once instead of after up to a minute and the screens never wait for prefetch (the wait
     * holds the executor's lock of the part's key).
     *
     * @param focusChange the value of [focusChanges] when the part was taken from the queue.
     */
    private suspend fun awaitRequestSlot(kind: BudgetKind, focusChange: Long) {
        while (true) {
            val wait = synchronized(this) {
                val budget = budgets.getValue(kind)
                val sessionBudget = rules.sessionBudget
                if (sessionBudget != null &&
                    budget.sessionRequests >= sessionBudget
                ) {
                    throw BudgetSpent()
                }
                budget.waitMillis(clock.nowMillis(), rules.perMinuteBudget).also {
                    if (it <=
                        0L
                    ) {
                        budget.record(clock.nowMillis())
                    }
                }
            }
            if (wait <= 0L) return
            val interrupted = withTimeoutOrNull(wait) {
                merge(
                    focusChanges.filter { it != focusChange }.map { },
                    gate.foregroundInFlight.filter { it > 0 }.map { },
                ).first()
            }
            if (interrupted != null) throw Superseded()
        }
    }

    /**
     * The budget kinds: days and weeks/months (neighbours and the warmed periods) never use up each
     * other's requests.
     */
    private enum class BudgetKind { Days, Periods }

    private val PrefetchItem.budgetKind: BudgetKind
        get() = when (this) {
            is PrefetchItem.Day, is PrefetchItem.DayPart -> BudgetKind.Days

            is PrefetchItem.Period, is PrefetchItem.Vo2Years, is PrefetchItem.MeHistory ->
                BudgetKind.Periods
        }

    /**
     * One kind's requests this session: a count and the times of the last minute's ones (epoch
     * millis).
     */
    private class Budget {
        var sessionRequests = 0
            private set
        private val requestTimes = ArrayDeque<Long>()

        fun reset() {
            sessionRequests = 0
            requestTimes.clear()
        }

        fun record(now: Long) {
            sessionRequests++
            requestTimes.addLast(now)
        }

        /**
         * How long until a request fits the rolling minute of [perMinute] again; 0 when it fits now
         * or there is no cap (null).
         */
        fun waitMillis(now: Long, perMinute: Int?): Long {
            while (requestTimes.isNotEmpty() && now - requestTimes.first() >= MINUTE_MILLIS) {
                requestTimes.removeFirst()
            }
            return if (perMinute == null || requestTimes.size < perMinute) {
                0L
            } else {
                requestTimes.first() + MINUTE_MILLIS - now
            }
        }
    }

    /** The session budget of a part's kind is used up (thrown before any request is sent). */
    private class BudgetSpent : Exception()

    /**
     * A new focus came while a part waited for the per-minute budget (thrown before any request is
     * sent).
     */
    private class Superseded : Exception()

    private companion object {
        const val MINUTE_MILLIS = 60_000L

        /**
         * Completion events kept for slow collectors; older ones are dropped (they are hints only).
         */
        const val COMPLETED_BUFFER = 16
    }
}
