// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.data.prefetch

import io.github.saltboard.core.time.DateRange
import io.github.saltboard.core.time.SnapshotWindow
import io.github.saltboard.data.network.GarminException
import io.github.saltboard.data.network.PrefetchRequest
import io.github.saltboard.data.repository.GarminRepository
import io.github.saltboard.data.repository.LatestWeighIn
import io.github.saltboard.data.repository.ScreenRequests
import io.github.saltboard.data.repository.SnapshotRequests
import io.github.saltboard.data.repository.WeighInLookup
import io.github.saltboard.data.repository.WeighInSearch
import java.time.LocalDate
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
 * The same calls as the screens: `day(date)` per part plus Today's 28-day context, and
 * `period(range)` of the period and its comparison period plus the baseline and the fitness age
 * Week/Month load ([ScreenRequests]), so a prefetched page can be shown from the cache alone.
 * Through the normal repository and executor: the cache answers settled data for free, and the
 * executor's per-key lock joins a running foreground request.
 */
class RepositoryPrefetchTarget(
    private val repository: GarminRepository,
    /** The Snapshot tab's remembered window (DataStore `snapshot_window`). */
    private val snapshotWindow: () -> SnapshotWindow = { SnapshotWindow.MONTHS },
    /** The app-wide "Show weight" setting: off, the Snapshot's weight parts are not fetched. */
    private val showWeight: () -> Boolean = { true },
    /** The rules the [Prefetcher] runs with ([PrefetchRules.historyYears] bounds the search). */
    private val rules: PrefetchRules = PrefetchRules.App,
    private val today: () -> LocalDate = { LocalDate.now() },
) : PrefetchTarget {
    override fun parts(item: PrefetchItem): List<PrefetchPart> = when (item) {
        is PrefetchItem.Day -> {
            val d = item.date
            val day = DateRange.day(d)
            val context = ScreenRequests.dayContext(d)
            listOf(
                PrefetchPart(item, "day/$d/summary") { repository.dailySummary(d) },
                PrefetchPart(item, "day/$d/sleep") { repository.sleep(d) },
                PrefetchPart(item, "day/$d/hrv") { repository.hrv(d) },
                PrefetchPart(item, "day/$d/hr") { repository.heartRate(d) },
                PrefetchPart(item, "day/$d/bb") { repository.bodyBattery(day) },
                PrefetchPart(item, "day/$d/activities") { repository.activitiesIn(day) },
                PrefetchPart(item, "day/$d/weight") { repository.weighIns(day) },
                PrefetchPart(item, "day/$d/context-days") { repository.dailySummaries(context) },
                PrefetchPart(item, "day/$d/context-sleep") { repository.sleepSummaries(context) },
            )
        }

        is PrefetchItem.Period -> listOf(item.range, item.previous).flatMap { r ->
            listOf(
                PrefetchPart(item, "period/$r/days") { repository.dailySummaries(r) },
                PrefetchPart(item, "period/$r/sleep") { repository.sleepSummaries(r) },
                PrefetchPart(item, "period/$r/hrv") { repository.hrvSummaries(r) },
                PrefetchPart(item, "period/$r/activities") { repository.activitiesIn(r) },
                PrefetchPart(item, "period/$r/maxmet") { repository.maxMetrics(r) },
                PrefetchPart(item, "period/$r/weight") { repository.weighIns(r) },
            )
        }.distinctBy { it.key } + periodExtras(item)

        is PrefetchItem.Snapshot -> snapshotParts(item)
    }

    /**
     * The Snapshot first paint of the remembered window, one part per call, and, while "Show
     * weight" is on, the Weight card's weigh-ins and backwards search (within
     * [PrefetchRules.historyYears], once: settled blocks stay cached).
     */
    private fun snapshotParts(item: PrefetchItem): List<PrefetchPart> {
        val window = snapshotWindow()
        val day = today()
        val span = SnapshotRequests.firstPaint(window, day)
        val hrv = SnapshotRequests.firstPaintHrv(window, day)
        val w = window.name
        val weight = if (showWeight()) weightParts(item, window, day) else emptyList()
        return listOf(
            PrefetchPart(item, "snapshot/$w/sleep") { repository.sleepSummaries(span) },
            PrefetchPart(item, "snapshot/$w/hrv") { repository.hrvSummaries(hrv) },
            PrefetchPart(item, "snapshot/$w/maxmet") { repository.maxMetrics(span) },
            PrefetchPart(item, "snapshot/$w/days") { repository.dailySummaries(span) },
        ) + SnapshotRequests.fitnessDays(window, day).map { d ->
            PrefetchPart(item, "snapshot/$w/fitnessage/$d") { repository.fitnessAge(d) }
        } + weight
    }

    /**
     * The Snapshot Weight card's own load: the span's weigh-ins and, only when they have none
     * (the cached span tells, no extra call), the backwards search within
     * [PrefetchRules.historyYears]. A failed search stops prefetch like any other failed part.
     */
    private fun weightParts(
        item: PrefetchItem,
        window: SnapshotWindow,
        day: LocalDate,
    ): List<PrefetchPart> {
        val span = SnapshotRequests.firstPaint(window, day)
        val w = window.name
        return listOf(
            PrefetchPart(item, "snapshot/$w/weight") { repository.weightHistory(span) },
            PrefetchPart(item, "snapshot/$w/weigh-in-search") {
                if (LatestWeighIn.of(repository.weightHistory(span), day) == null) {
                    val found = WeighInSearch(repository).latestUpTo(
                        SnapshotRequests.weighInSearchEnd(window, day),
                        coverFrom = WeighInSearch.lookBackStart(day),
                        notBefore = day.minusYears(rules.historyYears),
                    )
                    if (found is WeighInLookup.Failed) throw found.error
                }
            },
        )
    }

    private fun periodExtras(item: PrefetchItem.Period): List<PrefetchPart> {
        val r = item.range
        val baseline = ScreenRequests.periodBaseline(r)
        val fitnessDate = ScreenRequests.periodFitnessDate(r, today())
        return listOf(
            PrefetchPart(item, "period/$r/baseline") { repository.dailySummaries(baseline) },
            PrefetchPart(item, "period/$r/fitnessage") { repository.fitnessAge(fitnessDate) },
        )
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
 * budget, and a new focus ends that wait at once (so Week/Month are still preloaded
 * after a day prefetch).
 *
 * @param clock epoch millis (virtual time in tests).
 */
class Prefetcher(
    private val target: PrefetchTarget,
    private val gate: PrefetchGate,
    private val conditions: PrefetchConditions,
    private val scope: CoroutineScope,
    private val dispatcher: CoroutineDispatcher,
    private val today: () -> LocalDate = { LocalDate.now() },
    private val clock: () -> Long = System::currentTimeMillis,
    /** What to prefetch and how much it may spend (the app's rules; tests pass their own). */
    private val rules: PrefetchRules = PrefetchRules.App,
) {
    private val queue = MutableStateFlow<List<PrefetchPart>>(emptyList())

    private val completedItems = MutableSharedFlow<PrefetchItem>(
        extraBufferCapacity = COMPLETED_BUFFER,
        onBufferOverflow = BufferOverflow.DROP_OLDEST,
    )

    /**
     * Items whose last part has just finished (fetched or already cached). Screens peek the cache
     * for them then, so the neighbouring page is drawn with data before the user swipes to it.
     */
    val completed: SharedFlow<PrefetchItem> = completedItems.asSharedFlow()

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
    fun focus(focus: PrefetchFocus) {
        synchronized(this) {
            val hidden = hiddenSinceMillis
            if (hidden != null && clock() - hidden >= rules.newSessionAfterMillis) {
                budgets.values.forEach { it.reset() }
            }
            hiddenSinceMillis = null
            currentFocus = focus
        }
        needsQuiet = true
        val state = conditions.current()
        val parts = if (state.allowed) {
            PrefetchPlanner.plan(focus, today(), state.metered, rules).flatMap {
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
    fun clearFocus(focus: PrefetchFocus? = null) {
        synchronized(this) {
            if (focus != null && focus != currentFocus) return
            currentFocus = null
            if (hiddenSinceMillis == null) hiddenSinceMillis = clock()
        }
        queue.value = emptyList()
        focusChanges.update { it + 1 }
    }

    /**
     * The screen that has the focus is navigating (a swipe or a tap to another page): drop the
     * queue at once, so nothing is prefetched around a page the user is leaving. The next [focus]
     * (after the new page has settled and loaded) plans again; the part in flight finishes.
     */
    fun pause() {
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
                budget.waitMillis(clock(), rules.perMinuteBudget).also {
                    if (it <=
                        0L
                    ) {
                        budget.record(clock())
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
            is PrefetchItem.Day -> BudgetKind.Days
            is PrefetchItem.Period, PrefetchItem.Snapshot -> BudgetKind.Periods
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
