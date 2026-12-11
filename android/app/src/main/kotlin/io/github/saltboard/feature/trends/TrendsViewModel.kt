// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.trends

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.saltboard.core.time.DateRange
import io.github.saltboard.core.ui.UiState
import io.github.saltboard.data.model.DailySummaryV2
import io.github.saltboard.data.model.FitnessAge
import io.github.saltboard.data.network.GarminException
import io.github.saltboard.data.prefetch.PeriodKind
import io.github.saltboard.data.prefetch.PrefetchFocus
import io.github.saltboard.data.prefetch.PrefetchItem
import io.github.saltboard.data.prefetch.PrefetchRules
import io.github.saltboard.data.prefetch.Prefetcher
import io.github.saltboard.data.repository.GarminRepository
import io.github.saltboard.data.repository.Part
import io.github.saltboard.data.repository.PeriodSnapshot
import io.github.saltboard.data.repository.ScreenRequests
import io.github.saltboard.data.repository.loadPart
import java.io.IOException
import java.time.LocalDate
import java.time.YearMonth
import java.time.temporal.ChronoUnit
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Week = ISO week (Monday to Sunday), Month = calendar month (product.md "Common behavior"). */
enum class TrendsPeriod {
    Week,
    Month,
    ;

    fun rangeContaining(date: LocalDate): DateRange = when (this) {
        Week -> DateRange.isoWeek(date)
        Month -> DateRange.month(date)
    }

    fun shift(date: LocalDate, steps: Long): LocalDate = when (this) {
        Week -> date.plusWeeks(steps)
        Month -> date.plusMonths(steps)
    }

    /** The period right before [range] (previous week / previous calendar month). */
    fun previous(range: DateRange): DateRange = rangeContaining(shift(range.start, -1))

    /** Pager page of [range]: 0 = the period containing [today], 1 = the one before, ... */
    fun pageOf(range: DateRange, today: LocalDate): Int = when (this) {
        Week -> ChronoUnit.WEEKS.between(range.start, rangeContaining(today).start)
        Month -> ChronoUnit.MONTHS.between(YearMonth.from(range.start), YearMonth.from(today))
    }.toInt()

    /** Last page: the period containing the day 3 years ago (product.md: "Prev/next works for 3 years back"). */
    fun maxPage(today: LocalDate): Int = pageOf(rangeContaining(minDate(today)), today)

    fun rangeForPage(page: Int, today: LocalDate): DateRange =
        rangeContaining(shift(today, -page.toLong()))

    companion object {
        fun minDate(today: LocalDate): LocalDate = today.minusYears(3)
    }
}

data class TrendsUiState(
    val period: TrendsPeriod,
    val range: DateRange,
    val today: LocalDate,
    val content: UiState<TrendsSummary> = UiState(isLoading = true),
    /** When the live data of the period (its last two days) was fetched; null for closed periods. */
    val updatedAtMillis: Long? = null,
    /** Garmin could not be reached on the last request ("Offline · updated 14:05"). */
    val offline: Boolean = false,
    /**
     * The periods next to [range] whose summaries are already built (shown before, or read from the cache
     * after prefetch): the pager draws them during a swipe instead of a skeleton.
     */
    val neighbours: Map<DateRange, TrendsSummary> = emptyMap(),
    /** When Garmin's 429 cool-down ends (epoch millis); 0 = none. The rate-limit hint names it. */
    val rateLimitedUntilMillis: Long = 0,
    /**
     * Garmin lists at least one activity (true) or none at all (false); null while not looked up.
     * Looked up only for an empty current period without watch data before it (the Welcome card).
     */
    val anyActivityEver: Boolean? = null,
) {
    val canGoForward: Boolean get() = range.endInclusive.isBefore(today)
    val isCurrent: Boolean get() = today in range

    /** The period just before the current one: the subtitle says "Last week" / "Last month". */
    val isPrevious: Boolean get() = page == 1

    /**
     * The fetch time the top bar shows as "Updated 3 min ago": only for the current period, the one with live
     * data. A closed week or month is final, so it shows no freshness even when its last day is still settling.
     */
    val shownUpdatedAtMillis: Long? get() = updatedAtMillis.takeIf { isCurrent }

    val page: Int get() = period.pageOf(range, today)
    val maxPage: Int get() = period.maxPage(today)

    /** docs/product.md: "Prev/next works for 3 years back". */
    val canGoBack: Boolean get() = page < maxPage

    /** The state of the neighbouring page of [other], drawn with its [summary] while the user swipes to it. */
    fun neighbourPage(other: DateRange, summary: TrendsSummary): TrendsUiState = copy(
        range = other,
        content = UiState(data = summary),
        updatedAtMillis = null,
        neighbours = emptyMap(),
    )
}

/** Everything one Week/Month page is built from, with the age of the visible period's live data. */
private class PeriodData(
    val current: PeriodSnapshot,
    val previous: PeriodSnapshot,
    val baseline: Part<List<DailySummaryV2>>,
    /** Null when not read (a peek reads it on its own: the page does without it). */
    val fitnessAge: Part<FitnessAge?>?,
    val updatedAtMillis: Long?,
)

/**
 * Week and Month share this ViewModel (one instance per tab). Loads the period, the previous period
 * (for "change vs last week/month") and the 28 days before the period (baseline, health.md), then
 * aggregates them with [TrendsAggregator] (pure, unit-tested).
 */
class TrendsViewModel(
    private val period: TrendsPeriod,
    private val repository: GarminRepository,
    private val clock: () -> LocalDate = { LocalDate.now() },
    /** Prefetches the previous/next period once a period has loaded; null in tests. */
    private val prefetcher: Prefetcher? = null,
    /** Periods prefetch has finished: the neighbours among them are read from the cache at once. */
    private val prefetched: Flow<PrefetchItem> = prefetcher?.completed ?: emptyFlow(),
    /** Where the summaries are built (the test dispatcher in tests). */
    private val compute: CoroutineDispatcher = Dispatchers.Default,
    /**
     * How long a swiped-to page must stay before it loads ([PrefetchRules.settleMillis]): pages swiped past
     * quickly cost no requests, and the prefetch focus moves only to the page the user stops on.
     */
    private val settleMillis: Long = PrefetchRules.App.settleMillis,
) : ViewModel() {
    private val _state =
        MutableStateFlow(TrendsUiState(period, period.rangeContaining(clock()), clock()))
    val state: StateFlow<TrendsUiState> = _state.asStateFlow()
    private var loadJob: Job? = null
    private var neighboursJob: Job? = null

    /**
     * Whether the screen is visible. Only a visible screen reports focus: a load that ends after the user left
     * the tab must not take the prefetch focus from the screen now shown (nor prefetch from the background).
     */
    private var visible = true

    /**
     * Last built summaries (and their fetch time), so swiping to a period shows it at once: periods shown
     * before and the neighbours of the shown one read from the cache.
     */
    private val recent = LinkedHashMap<DateRange, Pair<TrendsSummary, Long?>>()

    init {
        load(refresh = false)
        viewModelScope.launch {
            repository.syncStatus.collect { status ->
                _state.update {
                    it.copy(
                        offline = status.offline,
                        rateLimitedUntilMillis = status.rateLimitedUntilMillis,
                    )
                }
            }
        }
        viewModelScope.launch {
            prefetched.collect { item -> if (item is PrefetchItem.Period) onPrefetched(item.range) }
        }
    }

    fun refresh() = load(refresh = true)

    /**
     * Smart auto-refresh: called when the screen becomes visible (foreground, screen on, tab switch). Refetches
     * the current period only when its live days are stale; closed weeks/months are final and never refetched.
     * When the week/month changed while the app was away, a screen that showed the current period moves on.
     */
    fun refreshIfStale() {
        val current = _state.value
        val today = clock()
        if (current.today in current.range && today !in current.range) {
            showContaining(today)
            return
        }
        if (loadJob?.isActive == true) return
        val lastDate = if (current.range.endInclusive.isAfter(
                today,
            )
        ) {
            today
        } else {
            current.range.endInclusive
        }
        val stale = when {
            current.content.data == null -> current.content.error != null
            else -> repository.isStale(current.updatedAtMillis, lastDate)
        }
        if (stale) load(refresh = false)
    }
    fun previous() {
        if (_state.value.canGoBack) showContaining(period.shift(_state.value.range.start, -1))
    }

    fun next() {
        if (_state.value.canGoForward) showContaining(period.shift(_state.value.range.start, 1))
    }

    fun showToday() = showContaining(clock())

    fun showContaining(date: LocalDate) {
        val today = clock()
        val min = TrendsPeriod.minDate(today)
        val target = when {
            date.isAfter(today) -> today
            date.isBefore(min) -> min
            else -> date
        }
        val range = period.rangeContaining(target)
        if (range == _state.value.range) return
        val cached = recent[range]
        _state.update {
            it.copy(
                range = range,
                today = today,
                content = UiState(data = cached?.first, isLoading = cached == null),
                updatedAtMillis = cached?.second,
            )
        }
        publishNeighbours()
        // Moving on: nothing is prefetched around the period being left (or the ones swiped past); the focus
        // moves to the new period once it has settled and loaded.
        if (visible) prefetcher?.pause()
        load(refresh = false, debounce = true)
    }

    /** Pager page -> period (0 = current). */
    fun showPage(page: Int) = showContaining(period.rangeForPage(page, clock()).start)

    private fun load(refresh: Boolean, debounce: Boolean = false) {
        loadJob?.cancel()
        val range = _state.value.range
        _state.update {
            // A shown summary is refreshed behind the wavy bar only when it is stale; a fresh one (a cached
            // neighbour, a closed period) is just re-read from the cache without any indicator.
            val stale = it.content.data != null && isStale(range, it.updatedAtMillis)
            it.copy(
                today = clock(),
                content = it.content.copy(isRefreshing = refresh || stale, error = null),
            )
        }
        loadJob = viewModelScope.launch {
            // Nothing in memory: show what the cache has (prefetched) at once, before the debounce.
            if (!refresh && _state.value.content.data == null) {
                peek(range)?.let { (summary, updatedAt) -> showPeeked(range, summary, updatedAt) }
            }
            // Swiping or tapping through several periods quickly costs no requests.
            if (debounce) delay(settleMillis)
            val data = fetch(range, refresh)
            val current = data.current
            val loginError =
                current.loginError ?: data.previous.loginError
                    ?: (data.baseline as? Part.Failed)?.error?.takeIf { it.requiresLogin }
            if (loginError != null) {
                // The executor already told SessionManager, which signs out and shows Login.
                return@launch
            }
            if (!refresh && _state.value.content.data != null && current.errors.isNotEmpty()) {
                // A failed automatic refresh keeps the numbers on screen (stale-while-revalidate).
                _state.update {
                    if (it.range != range) {
                        it
                    } else {
                        it.copy(content = it.content.copy(isRefreshing = false))
                    }
                }
                // The shown numbers stay: prefetch around them anyway (it checks the network itself).
                if (_state.value.range == range) reportFocus(prefetchFocus(range))
                return@launch
            }
            val summary = summarize(data)
            remember(range, summary, data.updatedAtMillis)
            _state.update {
                if (it.range != range) {
                    it
                } else {
                    val error =
                        current.errors.firstOrNull() ?: if (refresh) unreachableError() else null
                    it.copy(
                        content = UiState(data = summary, error = error),
                        updatedAtMillis = data.updatedAtMillis,
                    )
                }
            }
            checkNewUser(range, summary, refresh)
            preloadNeighbours(range)
            reportFocus(prefetchFocus(range))
        }
    }

    /**
     * For an empty current period without watch data in the 28 days before it, asks Garmin for the
     * newest activity (`limit=1`) to tell a new user (Welcome card) from a quiet week. The answer
     * is kept until a pull-to-refresh asks again (the first sync may have brought an activity). A
     * failure leaves it unknown (no Welcome card).
     */
    private suspend fun checkNewUser(range: DateRange, summary: TrendsSummary, refresh: Boolean) {
        val needed = summary.isEmpty && clock() in range && summary.baselineHasData == false
        if (!needed || (_state.value.anyActivityEver != null && !refresh)) return
        val found = try {
            repository.activities(start = 0, limit = 1, refresh = refresh).isNotEmpty()
        } catch (e: GarminException) {
            null
        }
        _state.update { if (found == null) it else it.copy(anyActivityEver = found) }
    }

    /**
     * The period, its comparison period (for "change vs last week/month"), the 28-day baseline and the
     * fitness age at the period's end, in parallel. Past periods are cached for good, so only the visible
     * period and its fitness age are refetched on pull-to-refresh; only the visible period's live days count
     * for "Updated 3 min ago".
     */
    private suspend fun fetch(
        range: DateRange,
        refresh: Boolean,
        withFitnessAge: Boolean = true,
    ): PeriodData = coroutineScope {
        val currentJob = async { repository.withDataAge { repository.period(range, refresh) } }
        val previousJob = async { repository.period(period.previous(range), refresh = false) }
        val baselineRange = ScreenRequests.periodBaseline(range)
        val fitnessDate = ScreenRequests.periodFitnessDate(range, clock())
        val baselineJob = async {
            loadPart { repository.dailySummaries(baselineRange, refresh = false) }
        }
        val fitnessJob = async {
            if (withFitnessAge) loadPart { repository.fitnessAge(fitnessDate, refresh) } else null
        }
        val current = currentJob.await()
        PeriodData(
            current = current.value,
            previous = previousJob.await(),
            baseline = baselineJob.await(),
            fitnessAge = fitnessJob.await(),
            updatedAtMillis = current.updatedAtMillis,
        )
    }

    private suspend fun summarize(data: PeriodData): TrendsSummary = withContext(compute) {
        TrendsAggregator.summarize(
            period,
            data.current,
            data.previous,
            data.baseline.valueOrNull,
            clock(),
            data.fitnessAge?.valueOrNull,
        )
    }

    /**
     * The summary of [range] built from the cache alone (prefetched or seen before), with its fetch time;
     * null when anything but the fitness age is not cached. Never goes to Garmin. The fitness age is read on
     * its own: one not cached yet (e.g. today's, not loaded before) must not keep the period from being
     * drawn; the load fills it in when the period is shown.
     */
    private suspend fun peek(range: DateRange): Pair<TrendsSummary, Long?>? {
        val data =
            repository.cachedOnly { fetch(range, refresh = false, withFitnessAge = false) }
                ?: return null
        val failed = data.current.errors.isNotEmpty() || data.previous.errors.isNotEmpty() ||
            data.baseline is Part.Failed
        if (failed) return null
        val fitnessDate = ScreenRequests.periodFitnessDate(range, clock())
        val fitnessAge = repository.cachedOnly { repository.fitnessAge(fitnessDate) }
        val withFitness = PeriodData(
            data.current,
            data.previous,
            data.baseline,
            Part.Loaded(fitnessAge),
            data.updatedAtMillis,
        )
        return summarize(withFitness) to data.updatedAtMillis
    }

    /** True when data of [range] fetched at [updatedAt] should be refetched (only its live days can be). */
    private fun isStale(range: DateRange, updatedAt: Long?): Boolean {
        val today = clock()
        val lastDate = if (range.endInclusive.isAfter(today)) today else range.endInclusive
        return repository.isStale(updatedAt, lastDate)
    }

    /** Shows a summary read from the cache for [range] while it is still loading. */
    private fun showPeeked(range: DateRange, summary: TrendsSummary, updatedAt: Long?) {
        remember(range, summary, updatedAt)
        _state.update {
            if (it.range != range || it.content.data != null) {
                it
            } else {
                it.copy(
                    content = UiState(data = summary, isRefreshing = isStale(range, updatedAt)),
                    updatedAtMillis = updatedAt,
                )
            }
        }
    }

    /** Keeps [summary] in [recent] (newest last, at most [MAX_RECENT]) and updates the neighbours. */
    private fun remember(range: DateRange, summary: TrendsSummary, updatedAt: Long?) {
        recent.remove(range)
        recent[range] = summary to updatedAt
        while (recent.size > MAX_RECENT) recent.remove(recent.keys.first())
        publishNeighbours()
    }

    /** The previous and (if it has started) the next period of [range]. */
    private fun neighboursOf(range: DateRange): List<DateRange> {
        val next = period.rangeContaining(period.shift(range.start, 1))
        return listOfNotNull(period.previous(range), next.takeIf { !it.start.isAfter(clock()) })
    }

    /** Puts the summaries of the periods next to the shown one into the state, for the pager. */
    private fun publishNeighbours() {
        _state.update { s ->
            val neighbours =
                neighboursOf(s.range).mapNotNull { r -> recent[r]?.let { r to it.first } }.toMap()
            if (neighbours == s.neighbours) s else s.copy(neighbours = neighbours)
        }
    }

    /** Reads the periods next to [range] from the cache (no requests) when they are not in memory yet. */
    private fun preloadNeighbours(range: DateRange) {
        neighboursJob?.cancel()
        neighboursJob = viewModelScope.launch {
            for (other in neighboursOf(range)) {
                if (other in recent) continue
                peek(other)?.let { (summary, updatedAt) -> remember(other, summary, updatedAt) }
            }
        }
    }

    /**
     * Prefetch finished [range]: if it is the shown period or next to it, read it from the cache now (again
     * when it is in memory already: an earlier peek may have lacked the fitness age).
     */
    private suspend fun onPrefetched(range: DateRange) {
        val shown = _state.value.range
        if (range != shown && range !in neighboursOf(shown)) return
        peek(range)?.let { (summary, updatedAt) ->
            if (range == _state.value.range) {
                showPeeked(range, summary, updatedAt)
            } else {
                remember(range, summary, updatedAt)
            }
        }
    }

    private fun prefetchFocus(range: DateRange) = PrefetchFocus.Period(
        range,
        if (period == TrendsPeriod.Week) PeriodKind.Week else PeriodKind.Month,
    )

    /** The screen is visible again: prefetch around the shown period if it is loaded. */
    fun onVisible() {
        visible = true
        val s = _state.value
        if (s.content.data != null && !s.content.isRefreshing) reportFocus(prefetchFocus(s.range))
    }

    /** The screen or the app went away: no prefetch from the background. */
    fun onHidden() {
        visible = false
        prefetcher?.clearFocus(lastFocus)
    }

    /** The focus this screen reported last, so leaving it never clears another screen's prefetch. */
    private var lastFocus: PrefetchFocus? = null

    private fun reportFocus(focus: PrefetchFocus) {
        if (!visible) return
        lastFocus = focus
        prefetcher?.focus(focus)
    }

    /** A pull that was answered from the cache because Garmin was unreachable still tells the user why. */
    private fun unreachableError(): GarminException? {
        val status = repository.syncStatus.value
        return when {
            status.offline -> GarminException.Network(IOException("Garmin not reachable"))
            status.isRateLimited(System.currentTimeMillis()) -> GarminException.RateLimited(null)
            else -> null
        }
    }

    private companion object {
        /** Periods kept in memory: the shown one, its two neighbours and a few seen before. */
        const val MAX_RECENT = 7
    }
}
