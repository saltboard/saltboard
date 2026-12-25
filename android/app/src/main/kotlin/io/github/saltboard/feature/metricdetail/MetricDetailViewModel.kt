// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.metricdetail

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.saltboard.core.metric.DetailMetric
import io.github.saltboard.core.metric.DetailRange
import io.github.saltboard.core.metric.HISTORY_YEARS
import io.github.saltboard.core.metric.Vo2Sport
import io.github.saltboard.core.time.AppClock
import io.github.saltboard.core.time.SystemAppClock
import io.github.saltboard.core.ui.PageCache
import io.github.saltboard.data.error.GarminException
import io.github.saltboard.data.model.FitnessAge
import io.github.saltboard.data.prefs.Vo2HistoryDepth
import io.github.saltboard.data.repository.DayCall
import io.github.saltboard.data.repository.DayCalls
import io.github.saltboard.data.repository.Fetched
import io.github.saltboard.data.repository.GarminRepository
import io.github.saltboard.data.repository.PrefetchFocus
import io.github.saltboard.data.repository.PrefetchFocusReporter
import io.github.saltboard.data.repository.PrefetchFocusSink
import io.github.saltboard.data.repository.PrefetchItem
import io.github.saltboard.data.repository.WeighInSearch
import java.time.LocalDate
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * Loads the selected day's intraday data and the metric's history. History is fetched in chunks
 * aligned to fixed blocks (cache-friendly), newest first, one request at a time (gentle on the ~100
 * requests/min limit), and drawn as each chunk arrives. Chunks already loaded are not fetched again
 * when the range or date changes.
 *
 * Refresh-on-return ([refreshIfStale], android/docs/architecture.md section 3): each chunk,
 * fitness-age sample and the Day chart remember when their live data was fetched; when the screen
 * is shown again only the parts the cache policy calls stale (today after 5 min, yesterday after 30
 * min until noon; settled days never) and the parts that failed are fetched again, quietly behind
 * the wavy bar.
 *
 * Paging (#142): a new day shows at once what memory and the cache hold for it (its Day card,
 * the history chunks of its window) and goes to Garmin only after it has stayed for
 * [settleMillis], so days swiped past cost no requests. Once a day's own part has loaded, what
 * the days next to it need is read from the cache for the pager
 * ([MetricDetailUiState.neighbours]) and, while the screen is visible, prefetch gets the focus
 * ([PrefetchFocus.MetricDay], android/docs/architecture.md section 10).
 */
class MetricDetailViewModel(
    private val metric: DetailMetric,
    initialDate: LocalDate,
    initialRange: DetailRange,
    private val repository: GarminRepository,
    /** Today's date, now and the time zone of the Day charts (a fake clock in tests). */
    private val clock: AppClock = SystemAppClock,
    /** Prefetches the neighbouring days' request once a day has loaded; null in tests. */
    prefetcher: PrefetchFocusSink? = null,
    /** Items prefetch has finished: the neighbouring days among them are read from the cache. */
    private val prefetched: Flow<PrefetchItem> = prefetcher?.completed ?: emptyFlow(),
    /**
     * How long a day must stay before it loads ([PrefetchFocusSink.SETTLE_MILLIS]): days swiped
     * past quickly cost no requests.
     */
    private val settleMillis: Long = PrefetchFocusSink.SETTLE_MILLIS,
    /** How far back VO2max was read on request; null in tests that do not look at it. */
    vo2Depth: Vo2HistoryDepth? = null,
) : ViewModel() {
    private val _state = MutableStateFlow(
        MetricDetailUiState(
            metric = metric,
            date = if (initialDate.isAfter(clock.today())) clock.today() else initialDate,
            today = clock.today(),
            range = metric.coerceRange(initialRange),
        ),
    )
    val state: StateFlow<MetricDetailUiState> = _state.asStateFlow()

    /** The history chunks, the fitness-age samples and the hero's backwards searches. */
    private val history = MetricHistoryLoader(
        repository = repository,
        clock = clock,
        state = _state,
        scope = viewModelScope,
        onQuiet = { setQuiet(history = it) },
        onDayLoaded = ::onDayLoaded,
    )

    /** VO2max: the years before the usual history. */
    private val vo2Earlier = Vo2EarlierLoader(repository, _state, viewModelScope, vo2Depth)

    private var dayJob: Job? = null

    /** Fetch time of the Day chart's live data (null = final, or no chart loaded). */
    private var dayAge: Long? = null

    /** Quiet (automatic) history / Day loads running ([MetricDetailUiState.revalidating]). */
    private var quietHistory = false
    private var quietDay = false

    /** Reads the Day card of a day (the screen's and prefetch's request). */
    private val dayCards = DayCardLoader(metric, repository, clock)

    /** The Day cards of days seen or read from the cache ([MAX_RECENT] at most). */
    private val recentDays = PageCache<LocalDate, Fetched<DayCardData>>(MAX_RECENT)

    /** A day change waiting for [settleMillis] before its history loads. */
    private var settleJob: Job? = null
    private var neighboursJob: Job? = null

    /**
     * Reports the shown day to prefetch while the screen is visible. A new screen is shown, so its
     * first load reports one; [onHidden] and [onVisible] follow it from there.
     */
    private val focus = PrefetchFocusReporter(prefetcher)

    init {
        readBatteryNow()
        loadDay(refresh = false)
        history.loadHistory(refresh = false)
        vo2Earlier.restore()
        viewModelScope.launch {
            repository.syncStatus.collect { status ->
                _state.update { it.copy(offline = status.offline) }
            }
        }
        viewModelScope.launch {
            prefetched.collect { item ->
                if (item is PrefetchItem.DayPart && item.call == dayCall(metric)) {
                    onPrefetched(item.date)
                }
            }
        }
    }

    /** Switches the VO2max chart between the running and the cycling estimate. */
    fun setVo2Sport(sport: Vo2Sport) {
        _state.update { it.copy(vo2Choice = sport) }
        // The hero's last change follows the toggle; a running history load searches when it ends.
        if (!history.isLoading) history.searchOlderVo2Change()
    }

    fun setRange(range: DetailRange) {
        if (range == _state.value.range || range !in metric.ranges) return
        _state.update { it.copy(range = range) }
        history.loadHistory(refresh = false)
        vo2Earlier.restore()
    }

    /** VO2max, "Show earlier": reads one more year before what is loaded. */
    fun showEarlierVo2() = vo2Earlier.showEarlier()

    /**
     * Shows [date] (a swipe, the arrows, the picker, "Show day"), within today and
     * [HISTORY_YEARS] back: at once with what memory and the cache hold for
     * it, then, after [settleMillis], loads what is missing or stale.
     */
    fun showDate(date: LocalDate) {
        val today = clock.today()
        val min = today.minusYears(HISTORY_YEARS.toLong())
        val target = when {
            date.isAfter(today) -> today
            date.isBefore(min) -> min
            else -> date
        }
        if (target == _state.value.date) return
        // The history load and the hero's searches belong to the day being left; the new day's
        // run after it has settled.
        history.cancel()
        _state.update {
            val searching = metric == DetailMetric.Weight &&
                MetricDetailMath.heroWeighIn(it.weighIns, target) == null
            it.copy(
                date = target,
                today = today,
                weighInSearch = if (searching) {
                    WeighInSearchState.Searching
                } else {
                    WeighInSearchState.Idle
                },
            )
        }
        publishNeighbours()
        // Moving on: nothing is prefetched around the day being left (or the days swiped past);
        // the focus moves to the new day once it has settled and loaded.
        focus.pause()
        loadDay(refresh = false, settle = true)
        settleJob?.cancel()
        settleJob = viewModelScope.launch {
            history.peekHistory(target)
            delay(settleMillis)
            history.loadHistory(refresh = false)
        }
    }

    /** Pager page -> day (0 = the state's today). */
    fun showPage(page: Int) = showDate(_state.value.today.minusDays(page.toLong()))

    fun previousDay() = showDate(_state.value.date.minusDays(1))
    fun nextDay() = showDate(_state.value.date.plusDays(1))
    fun goToToday() = showDate(clock.today())

    /** The screen is visible again: prefetch around the shown day if its own part has loaded. */
    fun onVisible() {
        focus.onVisible()
        readBatteryNow()
        vo2Earlier.onVisible()
        val s = _state.value
        if (!s.dayLoading && !s.historyLoading) reportFocus(s.date)
    }

    /** The screen or the app went away: no prefetch and no further earlier year meanwhile. */
    fun onHidden() {
        focus.onHidden()
        vo2Earlier.onHidden()
    }

    /**
     * Gives prefetch the focus on [date] (its neighbours' request of this metric), only while the
     * screen is visible; a metric whose pages are built from its history alone prefetches nothing.
     */
    private fun reportFocus(date: LocalDate) {
        val call = dayCall(metric) ?: return
        focus.report(PrefetchFocus.MetricDay(date, call))
    }

    /** Pull-to-refresh: the shown Day card stays behind the indicator until the new one arrives. */
    fun refresh() {
        loadDay(refresh = true, keepShown = true)
        history.loadHistory(refresh = true)
        // The large number of a running day must not stay behind the charts that a pull renews.
        if (_state.value.date == clock.today()) readBatteryNow(refresh = true)
    }

    /** Retries only the chunks that failed (loaded ones are kept). */
    fun retry() = history.loadHistory(refresh = false)

    /** Weight: Retry under the hero after the backwards search failed; runs only that search. */
    fun retryWeighInSearch() {
        if (_state.value.weighInSearch != WeighInSearchState.Failed) return
        history.searchOlderWeighIn(WeighInSearch.endBefore(_state.value.date), refresh = false)
    }

    /**
     * Refresh-on-return: called each time the screen becomes visible. Refetches, behind the
     * content, the chunks, samples and Day chart whose live data is stale, and the chunks that
     * failed; does nothing when everything shown is fresh or final, or while a load runs. A failure
     * keeps what is shown, silently.
     */
    fun refreshIfStale() {
        val s = _state.value
        if (s.historyLoading || s.dayLoading || quietHistory || quietDay) return
        if (dayJob?.isActive == true) return
        val today = clock.today()
        if (today != s.today) _state.update { it.copy(today = today) }
        if (history.dropStale() || s.failedChunks > 0) {
            history.loadHistory(refresh = false, quiet = true)
        }
        if (hasDayChart(metric) && repository.isStale(dayAge, s.date)) {
            loadDay(refresh = false, quiet = true)
        }
    }

    private fun setQuiet(history: Boolean = quietHistory, day: Boolean = quietDay) {
        quietHistory = history
        quietDay = day
        _state.update { it.copy(revalidating = history || day) }
    }

    /**
     * Loads the selected day's chart. [quiet] = an automatic refresh (the wavy bar); [keepShown] =
     * a pull-to-refresh of the same day. Both keep the shown chart until the new one arrives, and a
     * failure keeps it; a skeleton shows only when nothing is shown yet. [settle] = a new day: its
     * Day card from memory or the cache at once (refreshed behind the wavy bar when stale), the
     * request after [settleMillis], and a failure keeps that card.
     */
    private fun loadDay(
        refresh: Boolean,
        quiet: Boolean = false,
        keepShown: Boolean = false,
        settle: Boolean = false,
    ) {
        dayJob?.cancel()
        val date = _state.value.date
        val shown = _state.value.let { it.dayChart != null || it.sleepCoach != null }
        val keep = quiet || (keepShown && shown)
        val known = if (settle) recentDays[date] else null
        if (!keep) showKnownDay(known)
        if (!quiet) _state.update { it.copy(dayError = null) }
        if (!hasDayChart(metric)) return
        if (quiet) setQuiet(day = true)
        dayJob = viewModelScope.launch {
            val cached = if (settle) settleOn(date, known) else null
            // Stale data from memory or the cache refreshes behind the wavy bar.
            val stale = cached != null && repository.isStale(cached.updatedAtMillis, date)
            loadDayCard(date, refresh, keep || cached != null, report = keepShown, quiet || stale)
        }
    }

    /**
     * Fetches the Day card of [date] and shows it, then reads its neighbours and moves the
     * prefetch focus there; [keep] and [report] as in [fetchDayOrKeep]. [behind]: the load runs
     * behind the shown content (the wavy bar).
     */
    private suspend fun loadDayCard(
        date: LocalDate,
        refresh: Boolean,
        keep: Boolean,
        report: Boolean,
        behind: Boolean,
    ) {
        if (behind) setQuiet(day = true)
        try {
            val day = fetchDayOrKeep(date, refresh, keep, report)
            readBatteryNow()
            if (day != null) showDay(date, Fetched(day, dayAge))
            if (_state.value.date == date) onDayLoaded(date)
        } finally {
            if (behind) setQuiet(day = false)
        }
    }

    /**
     * Body Battery: reads again what Today has left in the cache for the hero of a running day.
     * Asks Garmin only on a pull ([refresh]), for the summary that Today reads too.
     */
    private fun readBatteryNow(refresh: Boolean = false) {
        if (metric != DetailMetric.BodyBattery) return
        viewModelScope.launch {
            val now = dayCards.batteryNow(refresh)
            _state.update { it.copy(batteryNow = now) }
        }
    }

    /**
     * The Day card a load starts from: [known] from memory, or its placeholder when there is none
     * (no placeholder for a metric without a Day card).
     */
    private fun showKnownDay(known: Fetched<DayCardData>?) {
        dayAge = known?.updatedAtMillis
        _state.update {
            it.copy(
                dayChart = known?.value?.chart,
                sleepCoach = known?.value?.coach,
                dayLoading = hasDayChart(metric) && known == null,
            )
        }
    }

    /**
     * A new day: its Day card from memory ([known]) or the cache, shown at once, then the wait of
     * [settleMillis] before its request; the card it started from, if any.
     */
    private suspend fun settleOn(
        date: LocalDate,
        known: Fetched<DayCardData>?,
    ): Fetched<DayCardData>? {
        val cached = known ?: peekDay(date)?.also { showDay(date, it) }
        delay(settleMillis)
        return cached
    }

    /** Shows [day] as the Day card of [date] if it is still shown, and keeps it for the pager. */
    private fun showDay(date: LocalDate, day: Fetched<DayCardData>) {
        rememberDay(date, day)
        _state.update {
            if (it.date != date) {
                it
            } else {
                it.copy(
                    dayChart = day.value.chart,
                    sleepCoach = day.value.coach,
                    dayLoading = false,
                )
            }
        }
    }

    /**
     * The Day card of [date] from the cache alone (prefetched or seen before), stale entries
     * included, with the age of its live data; null when it is not cached. Never goes to Garmin.
     */
    private suspend fun peekDay(date: LocalDate): Fetched<DayCardData>? {
        val fetched = repository.withDataAge {
            repository.cachedOnly { dayCards.load(date, refresh = false) }
        }
        return fetched.value?.let { Fetched(it, fetched.updatedAtMillis) }
    }

    /**
     * The shown day's own part has loaded: the days next to it are read from the cache for the
     * pager, and prefetch gets the focus on it.
     */
    private fun onDayLoaded(date: LocalDate) {
        preloadNeighbours(date)
        reportFocus(date)
    }

    /** Keeps the Day card of [date] and updates the pager. */
    private fun rememberDay(date: LocalDate, day: Fetched<DayCardData>) {
        recentDays[date] = day
        publishNeighbours()
    }

    /** Puts the Day cards of the days next to the shown one into the state, for the pager. */
    private fun publishNeighbours() {
        _state.update { s ->
            val days = listOf(s.date.minusDays(1), s.date.plusDays(1))
            val neighbours = recentDays.pick(days).mapValues { it.value.value }
            if (neighbours == s.neighbours) s else s.copy(neighbours = neighbours)
        }
    }

    /**
     * Reads what the days next to [date] need from the cache (no requests) when memory does not
     * hold it: their Day card, the fitness age sample of the day, and the history chunks of their
     * windows.
     */
    private fun preloadNeighbours(date: LocalDate) {
        neighboursJob?.cancel()
        neighboursJob = viewModelScope.launch {
            val today = clock.today()
            for (day in listOf(date.minusDays(1), date.plusDays(1))) {
                if (!day.isAfter(today) && !day.isBefore(_state.value.oldest)) peekNeighbour(day)
            }
        }
    }

    /** Prefetch finished [date]'s request: if it is next to the shown day, read it now. */
    private suspend fun onPrefetched(date: LocalDate) {
        val shown = _state.value.date
        if (date == shown.minusDays(1) || date == shown.plusDays(1)) peekNeighbour(date)
    }

    private suspend fun peekNeighbour(day: LocalDate) {
        if (hasDayChart(metric) && day !in recentDays) peekDay(day)?.let { rememberDay(day, it) }
        if (metric == DetailMetric.FitnessAge) history.peekSample(day)
        history.peekHistory(day)
    }

    /**
     * The Day data of [date], or null when the shown Day card stays as it is: a lost login
     * (SessionManager signs out, reported by the executor) or a failed refresh that [keep]s the
     * shown card. A failure is reported in [MetricDetailUiState.dayError] when [report] (a pull);
     * otherwise it shows no Day card (the history still shows) and is not kept for the pager.
     */
    private suspend fun fetchDayOrKeep(
        date: LocalDate,
        refresh: Boolean,
        keep: Boolean,
        report: Boolean,
    ): DayCardData? = try {
        val fetched = repository.withDataAge { dayCards.load(date, refresh) }
        dayAge = fetched.updatedAtMillis
        fetched.value
    } catch (e: GarminException) {
        if (!e.requiresLogin && report) {
            _state.update { if (it.date == date) it.copy(dayError = e) else it }
        }
        if (!e.requiresLogin && !keep) {
            _state.update {
                if (it.date != date) {
                    it
                } else {
                    it.copy(dayChart = null, sleepCoach = null, dayLoading = false)
                }
            }
        }
        null
    }

    companion object {
        /** Day cards kept in memory: the shown day, its two neighbours and a few seen before. */
        private const val MAX_RECENT = 9

        /**
         * The request of a day that [metric]'s page needs beyond its history: the Day card's, or
         * the fitness age of the day (the fitness age detail's sample); null when the history is
         * all (prefetch then has nothing to do for a neighbouring day).
         */
        fun dayCall(metric: DetailMetric): DayCall<*>? = when (metric) {
            DetailMetric.HeartRate -> DayCalls.heartRate
            DetailMetric.Hrv -> DayCalls.hrv
            DetailMetric.BodyBattery -> DayCalls.bodyBattery
            DetailMetric.Stress -> DayCalls.summary
            DetailMetric.Sleep -> DayCalls.sleep
            DetailMetric.FitnessAge -> DayCalls.fitnessAge
            else -> null
        }

        /**
         * True for the metrics with a Day card. SpO2 hourly values are not in the Personal API
         * day response, so SpO2 has no Day chart.
         */
        fun hasDayChart(metric: DetailMetric): Boolean =
            metric != DetailMetric.FitnessAge && dayCall(metric) != null
    }
}
