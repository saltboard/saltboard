// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.trends

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.saltboard.core.metric.HISTORY_YEARS
import io.github.saltboard.core.time.AppClock
import io.github.saltboard.core.time.DateRange
import io.github.saltboard.core.time.SystemAppClock
import io.github.saltboard.core.ui.PageCache
import io.github.saltboard.core.ui.UiState
import io.github.saltboard.data.error.GarminException
import io.github.saltboard.data.repository.GarminRepository
import io.github.saltboard.data.repository.Part
import io.github.saltboard.data.repository.PeriodKind
import io.github.saltboard.data.repository.PrefetchFocus
import io.github.saltboard.data.repository.PrefetchFocusReporter
import io.github.saltboard.data.repository.PrefetchFocusSink
import io.github.saltboard.data.repository.PrefetchItem
import io.github.saltboard.data.repository.QuietWeighInSearch
import io.github.saltboard.data.repository.orShown
import java.time.LocalDate
import java.time.YearMonth
import java.time.temporal.ChronoUnit
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.channels.consumeEach
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.job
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
        fun minDate(today: LocalDate): LocalDate = today.minusYears(HISTORY_YEARS.toLong())
    }
}

data class TrendsUiState(
    val period: TrendsPeriod,
    val range: DateRange,
    val today: LocalDate,
    val content: UiState<TrendsSummary> = UiState(isLoading = true),
    /** When the live data of the period (its last two days) was fetched; null for closed periods. */
    val updatedAtMillis: Long? = null,
    /** Garmin could not be reached on the last request ("Offline · saved 14:05"). */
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

    /**
     * The fetch time behind "as of 14:05": only for the current period, the one with live data. A
     * closed week or month is final, so it shows no age even when its last day is still settling.
     */
    val shownUpdatedAtMillis: Long? get() = updatedAtMillis.takeIf { isCurrent }

    val page: Int get() = period.pageOf(range, today)
    val maxPage: Int get() = period.maxPage(today)

    /** docs/product.md: "Prev/next works for 3 years back". */
    val canGoBack: Boolean get() = page < maxPage

    /**
     * The state of the neighbouring page of [other], drawn with its [summary] while the user swipes
     * to it; without one (nothing of it built yet) the page shows its cards' skeletons.
     */
    fun neighbourPage(other: DateRange, summary: TrendsSummary?): TrendsUiState = copy(
        range = other,
        content = if (summary == null) UiState(isLoading = true) else UiState(data = summary),
        updatedAtMillis = null,
        neighbours = emptyMap(),
    )
}

/**
 * Week and Month share this ViewModel (one instance per tab). Loads each part of the period, the
 * previous period (for "change vs last week/month"), the 28 days before the period (baseline,
 * health.md) and the fitness age on its own and rebuilds the summary with [TrendsAggregator]
 * (pure, unit-tested) as each part arrives (android/docs/architecture.md section 3 "Per-card
 * loading").
 */
class TrendsViewModel(
    private val period: TrendsPeriod,
    private val repository: GarminRepository,
    /** Today's date and now (a fake clock in tests). */
    private val clock: AppClock = SystemAppClock,
    /** Prefetches the previous/next period once a period has loaded; null in tests. */
    prefetcher: PrefetchFocusSink? = null,
    /** Periods prefetch has finished: the neighbours among them are read from the cache at once. */
    private val prefetched: Flow<PrefetchItem> = prefetcher?.completed ?: emptyFlow(),
    /** Where the summaries are built (the test dispatcher in tests). */
    private val compute: CoroutineDispatcher = Dispatchers.Default,
    /**
     * How long a swiped-to page must stay before it loads ([PrefetchFocusSink.SETTLE_MILLIS]):
     * pages swiped past quickly cost no requests, and the prefetch focus moves only to the page the
     * user stops on.
     */
    private val settleMillis: Long = PrefetchFocusSink.SETTLE_MILLIS,
    /**
     * The "Show weight" setting (on by default): while it is off, the Weight card's backwards
     * search never runs.
     */
    showWeight: Flow<Boolean> = flowOf(true),
) : ViewModel() {
    private val _state = MutableStateFlow(
        TrendsUiState(period, period.rangeContaining(clock.today()), clock.today()),
    )
    val state: StateFlow<TrendsUiState> = _state.asStateFlow()
    private var loadJob: Job? = null
    private var neighboursJob: Job? = null

    /** Reports the shown period to prefetch while the screen is visible. */
    private val focus = PrefetchFocusReporter(prefetcher)

    /**
     * The parts of each period in memory: the one copy that loads and cache peeks merge into (on
     * the main dispatcher), so neither overwrites the other's newer part.
     */
    private val parts = HashMap<DateRange, TrendsParts>()

    /**
     * Summaries built from [parts], so swiping to a period shows it at once: periods shown before
     * and the neighbours of the shown one read from the cache. A period dropped from it loses its
     * parts too, unless it is the period on screen.
     */
    private val recent = PageCache<DateRange, TrendsSummary>(MAX_RECENT) { oldest ->
        if (oldest != _state.value.range) parts.remove(oldest)
    }

    /**
     * The Weight card's backwards search ([searchWeighIn]), the period it runs for and whether it
     * may go to Garmin.
     */
    private val weighIns = QuietWeighInSearch(repository, clock)
    private var weighInSearchJob: Job? = null
    private var weighInSearchRun: Pair<DateRange, Boolean>? = null

    /** The "Show weight" setting as last read; false until it is known. */
    private var weightShown = false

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
        viewModelScope.launch {
            showWeight.collect { shown ->
                weightShown = shown
                if (!shown) {
                    weighInSearchJob?.cancel()
                } else {
                    // While the period loads, its weight part starts the search after the debounce.
                    searchWeighIn(_state.value.range, network = loadJob?.isActive != true)
                }
            }
        }
    }

    fun refresh() = load(refresh = true)

    /**
     * Smart auto-refresh: called when the screen becomes visible (foreground, screen on, tab
     * switch). Refetches the shown period only when it needs it ([needsRefresh]); a closed week
     * or month is final, so only a card of it that failed is asked for again. When the week/month
     * changed while the app was away, a screen that showed the current period moves on.
     */
    fun refreshIfStale() {
        val current = _state.value
        val today = clock.today()
        if (current.today in current.range && today !in current.range) {
            showContaining(today)
            return
        }
        if (loadJob?.isActive == true) return
        val stale = when {
            current.content.data == null -> current.content.error != null
            else -> needsRefresh(current.range, current.updatedAtMillis)
        }
        if (stale) load(refresh = false)
    }

    /**
     * Whether [range] should be fetched again: its live days are stale, or one of its cards failed
     * with nothing cached, the Weight card's search included (it is retried quietly; offline or in
     * a 429 cool-down the request fails at once).
     */
    private fun needsRefresh(range: DateRange, updatedAtMillis: Long?): Boolean =
        isStale(range, updatedAtMillis) || parts[range]?.failed?.isNotEmpty() == true ||
            (weightShown && parts[range]?.weighInSearch is Part.Failed)

    fun previous() {
        if (_state.value.canGoBack) showContaining(period.shift(_state.value.range.start, -1))
    }

    fun next() {
        if (_state.value.canGoForward) showContaining(period.shift(_state.value.range.start, 1))
    }

    fun showToday() = showContaining(clock.today())

    fun showContaining(date: LocalDate) {
        val today = clock.today()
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
                content = UiState(data = cached, isLoading = cached == null),
                updatedAtMillis = parts[range]?.updatedAtMillis,
            )
        }
        publishNeighbours()
        // Moving on: nothing is prefetched around the period being left (or the ones swiped past); the focus
        // moves to the new period once it has settled and loaded.
        focus.pause()
        load(refresh = false, debounce = true)
    }

    /** Pager page -> period (0 = current). */
    fun showPage(page: Int) = showContaining(period.rangeForPage(page, clock.today()).start)

    private fun load(refresh: Boolean, debounce: Boolean = false) {
        loadJob?.cancel()
        neighboursJob?.cancel()
        weighInSearchJob?.cancel()
        val range = _state.value.range
        _state.update {
            // A shown summary is refreshed behind the wavy bar only when it needs it; a fresh one
            // (a cached neighbour, a closed period) is re-read from the cache without an indicator.
            val stale = it.content.data != null && needsRefresh(range, it.updatedAtMillis)
            it.copy(
                today = clock.today(),
                content = it.content.copy(isRefreshing = refresh || stale, error = null),
            )
        }
        loadJob = viewModelScope.launch {
            // Show every card the cache has at once, before the debounce (also for a period that is
            // only partly in memory).
            if (!refresh && !complete(range)) peekInto(range)
            val shownBefore = _state.value.content.data != null
            // Swiping or tapping through several periods quickly costs no requests.
            if (debounce) delay(settleMillis)
            val failures = loadParts(range, refresh)
            val loaded = partsOf(range)
            // A pull reports what failed; an automatic refresh keeps the cached values quietly
            // (the attribution line shows how old they are), and a first load reports the cards
            // that failed without a cached value.
            val error = when {
                refresh -> failures.firstOrNull() ?: unreachableError()
                shownBefore -> null
                else -> TrendsInput.own.firstNotNullOfOrNull { loaded.part(it)?.errorOrNull }
            }
            _state.update {
                if (it.range != range) {
                    it
                } else {
                    it.copy(
                        content = it.content.copy(isRefreshing = false, error = error),
                        updatedAtMillis = loaded.updatedAtMillis,
                    )
                }
            }
            recent[range]?.let { checkNewUser(range, it, refresh) }
            preloadNeighbours(range)
            focus.report(prefetchFocus(range))
        }
    }

    /**
     * Loads every part of [range] on its own (architecture.md section 3 "Per-card loading"): each
     * arrival is merged into [parts] at once (a failure keeps a cached value) and the summary is
     * rebuilt off the main thread, conflated, so a slow or failing request holds only its own
     * card. Returns the errors of the period's own parts. A lost login cancels the load: the
     * session shows Login.
     */
    private suspend fun loadParts(range: DateRange, refresh: Boolean): List<GarminException> {
        val load = currentCoroutineContext().job
        val today = clock.today()
        // Only the latest parts are built: arrivals during a build collapse into the next one.
        val arrivals = Channel<Unit>(Channel.CONFLATED)
        val failures = mutableListOf<GarminException>()
        coroutineScope {
            val builder = launch { arrivals.consumeEach { rebuild(range) } }
            coroutineScope {
                for (request in TrendsRequests.all) {
                    launch {
                        val arrival = request.arrive(repository, partsOf(range), today, refresh)
                        val error = arrival.error
                        // The executor already told SessionManager: it signs out, Login shows.
                        if (error?.requiresLogin == true) {
                            load.cancel()
                            return@launch
                        }
                        // Every arrival resumes on the ViewModel's main dispatcher, one at a time.
                        if (error != null && arrival.key in TrendsInput.own) failures += error
                        parts[range] = arrival.into(partsOf(range))
                        arrivals.send(Unit)
                        if (arrival.key == TrendsInput.Weight) searchWeighIn(range, network = true)
                    }
                }
            }
            arrivals.close()
            builder.join()
        }
        return failures.toList()
    }

    /** The parts of [range] in memory; none yet when it was never read. */
    private fun partsOf(range: DateRange): TrendsParts =
        parts[range] ?: TrendsParts.of(period, range)

    /** True when every part of [range] is in memory: nothing more to read from the cache. */
    private fun complete(range: DateRange): Boolean = parts[range]?.allSettled == true

    /**
     * Builds the summary of [range]'s parts off the main thread and shows it, unless newer parts
     * arrived meanwhile (whoever merged them builds again). [fromCache]: the parts were read from
     * the cache, so a period shown for the first time refreshes behind the wavy bar only if stale.
     */
    private suspend fun rebuild(range: DateRange, fromCache: Boolean = false) {
        val built = partsOf(range)
        if (!built.anyArrived) return
        val summary =
            withContext(compute) { TrendsAggregator.summarize(period, built, clock.today()) }
        if (parts[range] !== built) return
        remember(range, summary)
        val updatedAt = built.updatedAtMillis
        _state.update {
            if (it.range != range) {
                it
            } else {
                val stale = it.content.data == null && fromCache && isStale(range, updatedAt)
                it.copy(
                    content = it.content.copy(
                        data = summary,
                        isLoading = false,
                        isRefreshing = it.content.isRefreshing || stale,
                    ),
                    updatedAtMillis = updatedAt,
                )
            }
        }
    }

    /**
     * Fills the parts of [range] that are not in memory from the cache (prefetched or seen before),
     * each read on its own, so a part missing from the cache leaves only its own card loading
     * (architecture.md section 10.2 rule 9), and shows them. A part already in memory is never
     * replaced. Never goes to Garmin.
     */
    private suspend fun peekInto(range: DateRange) {
        val empty = TrendsParts.of(period, range)
        val today = clock.today()
        val cached = coroutineScope {
            TrendsRequests.all.map { async { it.peek(repository, empty, today) } }
                .awaitAll()
                .fold(empty) { found, arrival -> arrival?.into(found) ?: found }
        }
        val current = partsOf(range)
        val filled = current.filledFrom(cached)
        if (filled == current) return
        parts[range] = filled
        rebuild(range, fromCache = true)
        // The search's blocks may be cached too: the Weight card shows at once.
        if (range == _state.value.range) searchWeighIn(range, network = false)
    }

    /**
     * The Weight card's backwards search for [range] ([QuietWeighInSearch], #143), in its own job:
     * the period's load, its refresh indicator and the other cards never wait for it, and the card
     * appears in its slot when it answers. Only while "Show weight" is on and the period's weight
     * part names no weigh-in ([TrendsParts.needsWeighInSearch]); with [network] the blocks the
     * cache does not hold are fetched, else only the cache answers. It shares its blocks and cache
     * keys with Today and the Weight detail, so it adds no request they have made.
     */
    private fun searchWeighIn(range: DateRange, network: Boolean) {
        if (!weightShown || !partsOf(range).needsWeighInSearch) return
        val running = weighInSearchRun?.takeIf { weighInSearchJob?.isActive == true }
        // The same search runs already (a cache-only one gives way to one that may fetch).
        if (running == (range to true) || running == (range to network)) return
        weighInSearchJob?.cancel()
        weighInSearchRun = range to network
        weighInSearchJob = viewModelScope.launch {
            val found = weighIns.search(range.start, network) ?: return@launch
            // A lost login: SessionManager signs out and Login replaces the screen.
            if (found.errorOrNull?.requiresLogin == true) return@launch
            val current = parts[range] ?: return@launch
            parts[range] = current.copy(weighInSearch = found.orShown(current.weighInSearch))
            // While the first summary is being built from the cache, this one takes its place: it
            // shows the same cached parts, with the refresh behind them.
            rebuild(range, fromCache = _state.value.content.data == null)
        }
    }

    /**
     * For an empty current period without watch data in the 28 days before it, asks Garmin for the
     * newest activity (`limit=1`) to tell a new user (Welcome card) from a quiet week. The answer
     * is kept until a pull-to-refresh asks again (the first sync may have brought an activity). A
     * failure leaves it unknown (no Welcome card).
     */
    private suspend fun checkNewUser(range: DateRange, summary: TrendsSummary, refresh: Boolean) {
        val needed = summary.isEmpty && clock.today() in range && summary.baselineHasData == false
        if (!needed || (_state.value.anyActivityEver != null && !refresh)) return
        val found = try {
            repository.activities(start = 0, limit = 1, refresh = refresh).isNotEmpty()
        } catch (e: GarminException) {
            null
        }
        _state.update { if (found == null) it else it.copy(anyActivityEver = found) }
    }

    /** True when data of [range] fetched at [updatedAt] should be refetched (only its live days can be). */
    private fun isStale(range: DateRange, updatedAt: Long?): Boolean {
        val today = clock.today()
        val lastDate = if (range.endInclusive.isAfter(today)) today else range.endInclusive
        return repository.isStale(updatedAt, lastDate)
    }

    /** Keeps [summary] of [range] in [recent]; updates the pager. */
    private fun remember(range: DateRange, summary: TrendsSummary) {
        recent[range] = summary
        publishNeighbours()
    }

    /** The previous and (if it has started) the next period of [range]. */
    private fun neighboursOf(range: DateRange): List<DateRange> {
        val next = period.rangeContaining(period.shift(range.start, 1))
        val started = next.takeIf { !it.start.isAfter(clock.today()) }
        return listOfNotNull(period.previous(range), started)
    }

    /** Puts the summaries of the periods next to the shown one into the state, for the pager. */
    private fun publishNeighbours() {
        _state.update { s ->
            val neighbours = recent.pick(neighboursOf(s.range))
            if (neighbours == s.neighbours) s else s.copy(neighbours = neighbours)
        }
    }

    /** Reads the periods next to [range] from the cache (no requests) when they are not in memory yet. */
    private fun preloadNeighbours(range: DateRange) {
        neighboursJob?.cancel()
        neighboursJob = viewModelScope.launch {
            for (other in neighboursOf(range)) {
                if (!complete(other)) peekInto(other)
            }
        }
    }

    /**
     * Prefetch finished [range]: if it is the shown period or next to it, read the parts not in
     * memory yet from the cache now.
     */
    private suspend fun onPrefetched(range: DateRange) {
        val shown = _state.value.range
        if (complete(range) || (range != shown && range !in neighboursOf(shown))) return
        peekInto(range)
    }

    private fun prefetchFocus(range: DateRange) = PrefetchFocus.Period(
        range,
        if (period == TrendsPeriod.Week) PeriodKind.Week else PeriodKind.Month,
    )

    /** The screen is visible again: prefetch around the shown period if it is loaded. */
    fun onVisible() {
        focus.onVisible()
        val s = _state.value
        if (s.content.data != null && !s.content.isRefreshing) focus.report(prefetchFocus(s.range))
    }

    /** The screen or the app went away: no prefetch from the background. */
    fun onHidden() = focus.onHidden()

    /** A pull that was answered from the cache because Garmin was unreachable still tells the user why. */
    private fun unreachableError(): GarminException? =
        repository.syncStatus.value.unreachableError(clock.nowMillis())

    private companion object {
        /** Periods kept in memory: the shown one, its two neighbours and a few seen before. */
        const val MAX_RECENT = 7
    }
}
