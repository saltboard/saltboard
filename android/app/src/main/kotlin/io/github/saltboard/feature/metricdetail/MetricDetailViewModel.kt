// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.metricdetail

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.saltboard.core.metric.BodyCompositionMath
import io.github.saltboard.core.metric.DetailMetric
import io.github.saltboard.core.metric.DetailRange
import io.github.saltboard.core.metric.FitnessMath
import io.github.saltboard.core.metric.HistorySource
import io.github.saltboard.core.metric.SleepCoach
import io.github.saltboard.core.metric.SleepCoachMath
import io.github.saltboard.core.metric.Vo2Sport
import io.github.saltboard.core.time.DateRange
import io.github.saltboard.data.model.DailySleep
import io.github.saltboard.data.model.DailySummaryV2
import io.github.saltboard.data.model.FitnessAge
import io.github.saltboard.data.model.HrvSummary
import io.github.saltboard.data.model.MaxMetDay
import io.github.saltboard.data.model.WeightEntry
import io.github.saltboard.data.network.GarminException
import io.github.saltboard.data.prefetch.PrefetchFocus
import io.github.saltboard.data.prefetch.PrefetchItem
import io.github.saltboard.data.prefetch.PrefetchRules
import io.github.saltboard.data.prefetch.Prefetcher
import io.github.saltboard.data.repository.DayCall
import io.github.saltboard.data.repository.DayCalls
import io.github.saltboard.data.repository.Fetched
import io.github.saltboard.data.repository.GarminRepository
import io.github.saltboard.data.repository.WeighInLookup
import io.github.saltboard.data.repository.WeighInSearch
import io.github.saltboard.data.repository.loadPart
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZoneOffset
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Intraday chart of the selected day ("Day" card). Hours are local hours since the day's midnight. */
sealed interface DayChart {
    data class Line(
        val hours: List<Double>,
        val values: List<Double>,
        val areaFill: Boolean = false,
        val stepped: Boolean = false,
        val points: Boolean = false,
        /** Fixed 0..24 axis (HR, Body Battery); otherwise the data range (overnight HRV). */
        val fullDay: Boolean = true,
        val events: List<DayEvent> = emptyList(),
    ) : DayChart

    /** Stress: share of the day in rest / low / medium / high (percent). */
    data class StressSplit(
        val rest: Double,
        val low: Double,
        val medium: Double,
        val high: Double,
    ) : DayChart

    /** Sleep: stage durations (seconds) and bedtime / wake time. */
    data class SleepNight(
        val deep: Int,
        val light: Int,
        val rem: Int,
        val awake: Int,
        val bedtime: LocalTime?,
        val wake: LocalTime?,
        /** Garmin's sleep need for the night (minutes). */
        val needMinutes: Int? = null,
    ) : DayChart
}

/** A Body Battery event: "Sleep +42" at [time]. */
data class DayEvent(val type: String, val time: LocalTime?, val impact: Int)

data class MetricDetailUiState(
    val metric: DetailMetric,
    val date: LocalDate,
    val today: LocalDate,
    val range: DetailRange,
    val history: HistoryData = HistoryData(),
    /**
     * Weight: every loaded weigh-in plus the one Garmin names before each loaded chunk
     * ([io.github.saltboard.data.model.WeightHistory.previous]); the hero picks the latest on or
     * before [date] from it ([MetricDetailMath.heroWeighIn]). Empty for other metrics.
     */
    val weighIns: List<WeightEntry> = emptyList(),
    /** Weight: the hero's backwards search for a weigh-in older than the loaded days. */
    val weighInSearch: WeighInSearchState = WeighInSearchState.Idle,
    val historyLoading: Boolean = true,
    val failedChunks: Int = 0,
    val error: GarminException? = null,
    val dayChart: DayChart? = null,
    val dayLoading: Boolean = false,
    /**
     * The Day request of a pull-to-refresh failed: the snackbar reports it (the shown Day card
     * stays). Cleared when the next Day load starts.
     */
    val dayError: GarminException? = null,
    /**
     * Sleep: Garmin's Sleep coach for the shown day (docs/ux-sleep-coach.md), read from the same
     * `dailySleep` response as the Day chart (no extra request); null = no card.
     */
    val sleepCoach: SleepCoach? = null,
    /** Fitness age: Garmin's full response per sampled date (components, actual and achievable age). */
    val fitnessAges: Map<LocalDate, FitnessAge> = emptyMap(),
    /** VO2max: which estimate the chart shows; the toggle appears only when cycling values exist. */
    val vo2Sport: Vo2Sport = Vo2Sport.Running,
    /**
     * An automatic refresh (refresh-on-return) runs behind the content: the wavy bar, never the
     * pull-to-refresh spinner over it.
     */
    val revalidating: Boolean = false,
    /**
     * The Day card of the days next to [date], kept from before or read from the cache
     * (prefetched), so the pager draws them during a swipe ([page]); a day missing here shows the
     * Day card's own placeholder.
     */
    val neighbours: Map<LocalDate, DayCardData> = emptyMap(),
) {
    val isToday: Boolean get() = date == today
    val canGoBack: Boolean get() = date.isAfter(oldest)

    /** The oldest day the screen goes back to (3 years, as Today). */
    val oldest: LocalDate get() = today.minusYears(HISTORY_YEARS)

    /**
     * The page of [day] in the day pager: this state on the shown day; on another day the same
     * history, range and settings with that day's Day card from [neighbours] (its placeholder
     * when it is not there), the Weight hero's line from the loaded weigh-ins and no Day error.
     * Built from memory only, so a swipe never waits for the network.
     */
    fun page(day: LocalDate): MetricDetailUiState {
        if (day == date) return this
        val card = neighbours[day]
        val searching = metric == DetailMetric.Weight &&
            MetricDetailMath.heroWeighIn(weighIns, day) == null
        return copy(
            date = day,
            dayChart = card?.chart,
            sleepCoach = card?.coach,
            dayLoading = card == null && MetricDetailViewModel.hasDayChart(metric),
            dayError = null,
            weighInSearch = if (searching) {
                WeighInSearchState.Searching
            } else {
                WeighInSearchState.Idle
            },
            neighbours = emptyMap(),
        )
    }

    companion object {
        /** How far back the screen goes, in years. */
        const val HISTORY_YEARS = 3L
    }
}

/**
 * What the Day card of a day shows: the intraday [chart] (null: no chart) and, for Sleep, the
 * Sleep [coach] from the same response.
 */
data class DayCardData(val chart: DayChart?, val coach: SleepCoach? = null)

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
    private val clock: () -> LocalDate = { LocalDate.now() },
    private val zone: ZoneId = ZoneId.systemDefault(),
    /** Prefetches the neighbouring days' request once a day has loaded; null in tests. */
    private val prefetcher: Prefetcher? = null,
    /** Items prefetch has finished: the neighbouring days among them are read from the cache. */
    private val prefetched: Flow<PrefetchItem> = prefetcher?.completed ?: emptyFlow(),
    /**
     * How long a day must stay before it loads ([PrefetchRules.settleMillis]): days swiped past
     * quickly cost no requests.
     */
    private val settleMillis: Long = PrefetchRules.App.settleMillis,
) : ViewModel() {
    private val _state = MutableStateFlow(
        MetricDetailUiState(
            metric = metric,
            date = if (initialDate.isAfter(clock())) clock() else initialDate,
            today = clock(),
            range = metric.coerceRange(initialRange),
        ),
    )
    val state: StateFlow<MetricDetailUiState> = _state.asStateFlow()

    private val loadedChunks = mutableSetOf<DateRange>()

    /**
     * Weight: what each backwards search answered, by its end and the first day it covers, not
     * asked again: [WeighInSearchState.Idle] when it found a weigh-in (now in the loaded
     * weigh-ins), [WeighInSearchState.None] when not. The first day follows the selected day
     * ([WeighInSearch.lookBackStart]), so an earlier day with the same end, which looks further
     * back, searches again.
     */
    private val searchAnswers = mutableMapOf<Pair<LocalDate, LocalDate>, WeighInSearchState>()

    /** Fitness age: sample dates already fetched (past days are final and cached forever). */
    private val loadedSamples = mutableSetOf<LocalDate>()
    private var historyJob: Job? = null

    /** Weight and VO2max: the backwards search for the hero, apart from the history load. */
    private var searchJob: Job? = null
    private var dayJob: Job? = null

    /** Fetch time of each loaded chunk's / sample's live data (null = final). */
    private val chunkAges = mutableMapOf<DateRange, Long?>()
    private val sampleAges = mutableMapOf<LocalDate, Long?>()

    /** Fetch time of the Day chart's live data (null = final, or no chart loaded). */
    private var dayAge: Long? = null

    /** Quiet (automatic) history / Day loads running ([MetricDetailUiState.revalidating]). */
    private var quietHistory = false
    private var quietDay = false

    /** The Day cards of days seen or read from the cache, newest last ([MAX_RECENT] at most). */
    private val recentDays = LinkedHashMap<LocalDate, Fetched<DayCardData>>()

    /** A day change waiting for [settleMillis] before its history loads. */
    private var settleJob: Job? = null
    private var neighboursJob: Job? = null

    /**
     * The screen is visible: only then does it report a prefetch focus. A new screen is shown, so
     * its first load reports one; [onHidden] and [onVisible] follow it from there.
     */
    private var visible = true

    /** The focus this screen reported last, so leaving it never clears another screen's. */
    private var lastFocus: PrefetchFocus? = null

    init {
        loadDay(refresh = false)
        loadHistory(refresh = false)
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
        _state.update { it.copy(vo2Sport = sport) }
        // The hero's last change follows the toggle; a running history load searches when it ends.
        if (historyJob?.isActive != true) searchOlderVo2Change()
    }

    fun setRange(range: DetailRange) {
        if (range == _state.value.range || range !in metric.ranges) return
        _state.update { it.copy(range = range) }
        loadHistory(refresh = false)
    }

    /**
     * Shows [date] (a swipe, the arrows, the picker, "Show day"), within today and
     * [MetricDetailUiState.HISTORY_YEARS] back: at once with what memory and the cache hold for
     * it, then, after [settleMillis], loads what is missing or stale.
     */
    fun showDate(date: LocalDate) {
        val today = clock()
        val min = today.minusYears(MetricDetailUiState.HISTORY_YEARS)
        val target = when {
            date.isAfter(today) -> today
            date.isBefore(min) -> min
            else -> date
        }
        if (target == _state.value.date) return
        // The history load and the hero's searches belong to the day being left; the new day's
        // run after it has settled.
        historyJob?.cancel()
        searchJob?.cancel()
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
        if (visible) prefetcher?.pause()
        loadDay(refresh = false, settle = true)
        settleJob?.cancel()
        settleJob = viewModelScope.launch {
            peekHistory(target)
            delay(settleMillis)
            loadHistory(refresh = false)
        }
    }

    fun previousDay() = showDate(_state.value.date.minusDays(1))
    fun nextDay() = showDate(_state.value.date.plusDays(1))
    fun goToToday() = showDate(clock())

    /** The screen is visible again: prefetch around the shown day if its own part has loaded. */
    fun onVisible() {
        visible = true
        val s = _state.value
        if (!s.dayLoading && !s.historyLoading) reportFocus(s.date)
    }

    /** The screen or the app went away: no prefetch from the background. */
    fun onHidden() {
        visible = false
        lastFocus?.let { prefetcher?.clearFocus(it) }
    }

    /**
     * Gives prefetch the focus on [date] (its neighbours' request of this metric), only while the
     * screen is visible; a metric whose pages are built from its history alone prefetches nothing.
     */
    private fun reportFocus(date: LocalDate) {
        val call = dayCall(metric) ?: return
        if (!visible) return
        val focus = PrefetchFocus.MetricDay(date, call)
        lastFocus = focus
        prefetcher?.focus(focus)
    }

    /** Pull-to-refresh: the shown Day card stays behind the indicator until the new one arrives. */
    fun refresh() {
        loadDay(refresh = true, keepShown = true)
        loadHistory(refresh = true)
    }

    /** Retries only the chunks that failed (loaded ones are kept). */
    fun retry() = loadHistory(refresh = false)

    /** Weight: Retry under the hero after the backwards search failed; runs only that search. */
    fun retryWeighInSearch() {
        if (_state.value.weighInSearch != WeighInSearchState.Failed) return
        searchOlderWeighIn(WeighInSearch.endBefore(_state.value.date), refresh = false)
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
        val today = clock()
        if (today != s.today) _state.update { it.copy(today = today) }
        val staleChunks = chunkAges
            .filter { (chunk, age) -> repository.isStale(age, chunk.endInclusive) }
            .keys
        // Their ages stay: if the quiet refetch fails, the next return tries again.
        loadedChunks -= staleChunks
        val staleSamples = sampleAges.filter { (date, age) -> repository.isStale(age, date) }.keys
        loadedSamples -= staleSamples
        if (staleChunks.isNotEmpty() || staleSamples.isNotEmpty() || s.failedChunks > 0) {
            loadHistory(refresh = false, quiet = true)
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
     * Fetches the chunks of the current window that are not loaded (all of them with [refresh]).
     * [quiet] = an automatic refresh: no loading state over the content, and it can only clear
     * earlier failures.
     */
    private fun loadHistory(refresh: Boolean, quiet: Boolean = false) {
        if (metric.source == HistorySource.FitnessAgeWeekly) {
            loadFitnessAgeSamples(refresh, quiet)
            return
        }
        historyJob?.cancel()
        val s = _state.value
        val today = clock()
        val window = MetricDetailMath.fetchWindow(s.date, s.range, metric)
        val allChunks = MetricDetailMath.chunks(window, metric.source.chunkDays, today)
        val chunks = allChunks.filter { refresh || it !in loadedChunks }
        // Weight: where the backwards search starts when the chunks hold no weigh-in for the hero:
        // the same end as Today's Weight card for the day, so the two share their blocks.
        val searchEnd = WeighInSearch.endBefore(s.date)
        if (chunks.isEmpty()) {
            if (!quiet) {
                _state.update { it.copy(historyLoading = false, failedChunks = 0, error = null) }
            }
            searchOlder(searchEnd, refresh)
            if (!hasDayChart(metric)) onDayLoaded(s.date)
            return
        }
        if (quiet) {
            setQuiet(history = true)
        } else {
            startHistoryLoad(today)
        }
        historyJob = viewModelScope.launch {
            try {
                var failed = 0
                var lastError: GarminException? = null
                for (chunk in chunks) {
                    try {
                        val fetched = repository.withDataAge { fetchChunk(chunk, refresh) }
                        loadedChunks += chunk
                        chunkAges[chunk] = fetched.updatedAtMillis
                        addChunk(fetched.value)
                    } catch (e: GarminException) {
                        // A lost login: SessionManager signs out (reported by the executor).
                        if (e.requiresLogin) return@launch
                        failed++
                        lastError = e
                    }
                }
                _state.update { finished(it, quiet, failed, lastError) }
                // After the history is shown: only the hero waits for the search.
                if (failed == 0) searchOlder(searchEnd, refresh)
                if (!hasDayChart(metric)) onDayLoaded(s.date)
            } finally {
                if (quiet) setQuiet(history = false)
            }
        }
    }

    /** The hero's backwards search: Weight from [searchEnd], VO2max before the range's chunks. */
    private fun searchOlder(searchEnd: LocalDate, refresh: Boolean) {
        searchOlderWeighIn(searchEnd, refresh)
        searchOlderVo2Change()
    }

    /**
     * Weight: Garmin's `previousDateWeight` reaches only ~31 days before the loaded chunks, so when
     * the loaded weigh-ins have none on or before the selected day, an older one comes from the
     * [WeighInSearch] up to [end] (the day before the selected day's 28-day bucket, as on Today's
     * Weight card, so either screen finds the other's blocks in the cache), in its own job: the
     * chart, the range's numbers and the refresh indicator never wait for it, only the hero
     * updates when it answers. A search that answered
     * ([searchAnswers]) is not asked again unless [refresh]; its blocks are settled, so even a
     * [refresh] reads them from the cache. The blocks it has to fetch are quiet reads
     * ([GarminRepository.quietly]): a 429, or a running cooldown, fails at once without a retry or
     * a sync-status message, and the hero shows the failure with its own Retry
     * ([retryWeighInSearch]).
     */
    private fun searchOlderWeighIn(end: LocalDate, refresh: Boolean) {
        if (metric != DetailMetric.Weight) return
        cancelWeighInSearch()
        val s = _state.value
        val key = end to WeighInSearch.lookBackStart(s.date)
        val answer = when {
            MetricDetailMath.heroWeighIn(s.weighIns, s.date) != null -> WeighInSearchState.Idle
            refresh -> null
            else -> searchAnswers[key]
        }
        if (answer != null) {
            _state.update { it.copy(weighInSearch = answer) }
            return
        }
        _state.update { it.copy(weighInSearch = WeighInSearchState.Searching) }
        searchJob = viewModelScope.launch {
            val found = repository.quietly {
                WeighInSearch(repository).latestUpTo(end, coverFrom = key.second, today = clock())
            }
            when (found) {
                is WeighInLookup.Found -> {
                    searchAnswers[key] = WeighInSearchState.Idle
                    _state.update {
                        it.copy(
                            weighIns = it.weighIns + found.weighIn,
                            weighInSearch = WeighInSearchState.Idle,
                        )
                    }
                }

                WeighInLookup.None -> {
                    searchAnswers[key] = WeighInSearchState.None
                    _state.update { it.copy(weighInSearch = WeighInSearchState.None) }
                }

                is WeighInLookup.Failed ->
                    _state.update { it.copy(weighInSearch = WeighInSearchState.Failed) }
            }
        }
    }

    /**
     * A user history load starts: the loading state over the content, and the Weight hero's search
     * answers again for the new days.
     */
    private fun startHistoryLoad(today: LocalDate) {
        cancelWeighInSearch()
        _state.update {
            it.copy(
                historyLoading = true,
                failedChunks = 0,
                error = null,
                today = today,
                weighInSearch = WeighInSearchState.Idle,
            )
        }
    }

    /** Weight: stops a running search, so it never reports into the hero of other days. */
    private fun cancelWeighInSearch() {
        if (metric == DetailMetric.Weight) searchJob?.cancel()
    }

    /**
     * VO2max: the hero's last integer change ([FitnessMath.vo2Status]) counts within
     * [FitnessMath.LAST_CHANGE_DAYS] before the shown date, which can reach past the range's
     * chunks. While the shown sport has no estimate or no change in what is loaded, older blocks
     * before the range's chunks are read newest first, one at a time, back to that limit; the
     * search follows the Running / Cycling toggle and stops once the shown sport has its change. It
     * runs in its own job like the weigh-in search, so the chart never waits for it, only the hero
     * updates. The blocks are settled and come from the cache when they can; the others are quiet
     * reads ([GarminRepository.quietly]): a 429, or a running cooldown, fails at once without a
     * retry or a sync-status message, and any failure stops the search until the next load.
     */
    private fun searchOlderVo2Change() {
        if (metric != DetailMetric.Vo2Max) return
        searchJob?.cancel()
        val s = _state.value
        val loadedFrom = MetricDetailMath.chunks(
            MetricDetailMath.fetchWindow(s.date, s.range, metric),
            metric.source.chunkDays,
            clock(),
        ).minOfOrNull { it.start } ?: return
        val from = s.date.minusDays(FitnessMath.LAST_CHANGE_DAYS.toLong())
        if (!from.isBefore(loadedFrom) || !needsVo2Search()) return
        val older = MetricDetailMath.chunks(
            DateRange(from, loadedFrom.minusDays(1)),
            metric.source.chunkDays,
            clock(),
        )
        searchJob = viewModelScope.launch {
            var rest = older.filter { it !in loadedChunks }
            while (rest.isNotEmpty() && needsVo2Search()) {
                val chunk = rest.first()
                val loaded = loadPart {
                    repository.quietly { fetchChunk(chunk, refresh = false) }
                }.valueOrNull
                rest = if (loaded == null) emptyList() else rest.drop(1)
                if (loaded != null) {
                    loadedChunks += chunk
                    _state.update { it.copy(history = it.history + loaded.history) }
                }
            }
        }
    }

    /**
     * True while the loaded VO2max history of the shown sport has no estimate on or before the
     * shown date, or no last change for it (see [searchOlderVo2Change]).
     */
    private fun needsVo2Search(): Boolean {
        val s = _state.value
        val estimates = MetricDetailMath.vo2Estimates(s.history, s.vo2Sport)
        return FitnessMath.vo2Status(estimates, s.date)?.step == null
    }

    /**
     * The state after a history load: a user load reports its failures; a quiet one only clears
     * earlier failures it fixed (it never turns a working chart into an error).
     */
    private fun finished(
        state: MetricDetailUiState,
        quiet: Boolean,
        failed: Int,
        error: GarminException?,
    ): MetricDetailUiState = when {
        !quiet -> state.copy(historyLoading = false, failedChunks = failed, error = error)
        state.failedChunks == 0 -> state
        failed == 0 -> state.copy(failedChunks = 0, error = null)
        else -> state.copy(failedChunks = minOf(state.failedChunks, failed))
    }

    /**
     * Fitness age history (ux-fitness-metrics.md section 1): one request per weekly sample, newest first, one at
     * a time, drawn as they arrive. A 429 stops the fill (the chart keeps what loaded, plus a Retry note).
     */
    private fun loadFitnessAgeSamples(refresh: Boolean, quiet: Boolean) {
        historyJob?.cancel()
        val s = _state.value
        val today = clock()
        val dates = FitnessMath.weeklySampleDates(MetricDetailMath.window(s.date, s.range))
            .filter { !it.isAfter(today) && (refresh || it !in loadedSamples) }
        if (dates.isEmpty()) {
            if (!quiet) {
                _state.update { it.copy(historyLoading = false, failedChunks = 0, error = null) }
            }
            onDayLoaded(s.date)
            return
        }
        if (quiet) {
            setQuiet(history = true)
        } else {
            _state.update {
                it.copy(historyLoading = true, failedChunks = 0, error = null, today = today)
            }
        }
        historyJob = viewModelScope.launch {
            try {
                var failed = 0
                var lastError: GarminException? = null
                for ((i, date) in dates.withIndex()) {
                    try {
                        val fetched = repository.withDataAge {
                            DayCalls.fitnessAge.load(repository, date, refresh)
                        }
                        loadedSamples += date
                        sampleAges[date] = fetched.updatedAtMillis
                        addSample(date, fetched.value)
                    } catch (e: GarminException) {
                        // A lost login: SessionManager signs out (reported by the executor).
                        if (e.requiresLogin) return@launch
                        lastError = e
                        if (e is GarminException.RateLimited) {
                            failed += dates.size - i
                            break
                        }
                        failed++
                    }
                }
                _state.update { finished(it, quiet, failed, lastError) }
                onDayLoaded(s.date)
            } finally {
                if (quiet) setQuiet(history = false)
            }
        }
    }

    /** Adds a loaded [chunk]'s history and weigh-ins to the state. */
    private fun addChunk(chunk: Chunk) {
        _state.update {
            it.copy(
                history = it.history + chunk.history,
                weighIns = (it.weighIns + chunk.weighIns).distinctBy { e -> e.date to e.weight },
            )
        }
    }

    /** Adds the fitness-age sample [age] of [date] to the history, when it has a value. */
    private fun addSample(date: LocalDate, age: FitnessAge?) {
        val value = age?.fitnessAge?.takeIf { it > 0.0 } ?: return
        _state.update {
            it.copy(
                history = it.history + HistoryData(primary = mapOf(date to value)),
                fitnessAges = it.fitnessAges + (date to age),
            )
        }
    }

    /** One loaded chunk: its history and, for Weight, its weigh-ins for the hero. */
    private data class Chunk(
        val history: HistoryData,
        val weighIns: List<WeightEntry> = emptyList(),
    )

    private suspend fun fetchChunk(chunk: DateRange, refresh: Boolean): Chunk =
        when (metric.source) {
            HistorySource.DailySummaries -> Chunk(
                fromDailySummaries(metric, repository.dailySummaries(chunk, refresh)),
            )

            HistorySource.Hrv -> Chunk(fromHrv(repository.hrvSummaries(chunk, refresh)))

            HistorySource.Sleep -> Chunk(fromSleep(repository.sleepSummaries(chunk, refresh)))

            // weightHistory, not weighIns: the weigh-in before the chunk is the hero's when the
            // loaded days have none (LatestWeighIn's sources).
            HistorySource.Weight -> repository.weightHistory(chunk, refresh).let {
                Chunk(fromWeighIns(it.entries), it.entries + listOfNotNull(it.previous))
            }

            HistorySource.MaxMet -> Chunk(fromMaxMet(repository.maxMetrics(chunk, refresh)))

            // Loaded per sample, see loadFitnessAgeSamples.
            HistorySource.FitnessAgeWeekly -> Chunk(HistoryData())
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
            val stale = cached?.let { repository.isStale(it.updatedAtMillis, date) } == true
            val behind = quiet || stale
            if (behind) setQuiet(day = true)
            try {
                val day = fetchDayOrKeep(date, refresh, keep || cached != null, report = keepShown)
                if (day != null) showDay(date, Fetched(day, dayAge))
                if (_state.value.date == date) onDayLoaded(date)
            } finally {
                if (behind) setQuiet(day = false)
            }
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
            repository.cachedOnly { fetchDay(date, refresh = false) }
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

    /** Keeps the Day card of [date] (newest last, at most [MAX_RECENT]) and updates the pager. */
    private fun rememberDay(date: LocalDate, day: Fetched<DayCardData>) {
        recentDays.remove(date)
        recentDays[date] = day
        while (recentDays.size > MAX_RECENT) recentDays.remove(recentDays.keys.first())
        publishNeighbours()
    }

    /** Puts the Day cards of the days next to the shown one into the state, for the pager. */
    private fun publishNeighbours() {
        _state.update { s ->
            val days = listOf(s.date.minusDays(1), s.date.plusDays(1))
            val neighbours = days.mapNotNull { d -> recentDays[d]?.let { d to it.value } }.toMap()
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
            for (day in listOf(date.minusDays(1), date.plusDays(1))) {
                if (!day.isAfter(clock()) && !day.isBefore(_state.value.oldest)) peekNeighbour(day)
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
        if (metric == DetailMetric.FitnessAge) peekSample(day)
        peekHistory(day)
    }

    /**
     * Fitness age: the sample of [date] from the cache alone into the history, so the hero of a
     * neighbouring day shows its own value during a swipe.
     */
    private suspend fun peekSample(date: LocalDate) {
        if (date in loadedSamples) return
        val fetched = repository.withDataAge {
            repository.cachedOnly { listOf(DayCalls.fitnessAge.load(repository, date)) }
        }
        val sample = fetched.value ?: return
        if (date in loadedSamples) return
        loadedSamples += date
        sampleAges[date] = fetched.updatedAtMillis
        addSample(date, sample.single())
    }

    /**
     * The history chunks of [date]'s window that are not loaded, from the cache alone, so the
     * History card of that day is drawn in full during a swipe; a chunk not cached is left to the
     * day's own load.
     */
    private suspend fun peekHistory(date: LocalDate) {
        if (metric.source == HistorySource.FitnessAgeWeekly) return
        val window = MetricDetailMath.fetchWindow(date, _state.value.range, metric)
        val chunks = MetricDetailMath.chunks(window, metric.source.chunkDays, clock())
        for (chunk in chunks.filter { it !in loadedChunks }) {
            val fetched = repository.withDataAge {
                repository.cachedOnly { fetchChunk(chunk, refresh = false) }
            }
            val loaded = fetched.value
            // A load of the shown day may have brought it meanwhile.
            if (loaded != null && chunk !in loadedChunks) {
                loadedChunks += chunk
                chunkAges[chunk] = fetched.updatedAtMillis
                addChunk(loaded)
            }
        }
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
        val fetched = repository.withDataAge { fetchDay(date, refresh) }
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

    /**
     * The Day card of [date], read through the metric's [dayCall] (the same request and cache key
     * as prefetch's).
     */
    private suspend fun fetchDay(date: LocalDate, refresh: Boolean): DayCardData {
        if (metric == DetailMetric.Sleep) return fetchSleepDay(date, refresh)
        return DayCardData(fetchDayChart(date, refresh))
    }

    /**
     * Sleep: the night's stage bar (only when the night has data) and the Sleep coach, which can
     * exist without a night (e.g. today's `nextSleepNeed` before the watch synced the night).
     */
    private suspend fun fetchSleepDay(date: LocalDate, refresh: Boolean): DayCardData {
        val night = DayCalls.sleep.load(repository, date, refresh)
        val coach = SleepCoachMath.of(night, isToday = date == clock())
        val data = night?.takeIf { it.hasData } ?: return DayCardData(null, coach)

        // The "Local" timestamps are already shifted to local time: read them as UTC wall-clock.
        fun wallClock(ms: Long?) =
            ms?.let { Instant.ofEpochMilli(it).atOffset(ZoneOffset.UTC).toLocalTime() }
        val chart = DayChart.SleepNight(
            deep = data.deepSleepSeconds ?: 0,
            light = data.lightSleepSeconds ?: 0,
            rem = data.remSleepSeconds ?: 0,
            awake = data.awakeSleepSeconds ?: 0,
            bedtime = wallClock(data.sleepStartTimestampLocal),
            wake = wallClock(data.sleepEndTimestampLocal),
            needMinutes = data.sleepNeed?.actual?.takeIf { it > 0 },
        )
        return DayCardData(chart, coach)
    }

    private suspend fun fetchDayChart(date: LocalDate, refresh: Boolean): DayChart? {
        val midnight = date.atStartOfDay(zone).toInstant().toEpochMilli()
        fun hoursOf(ms: Long) = (ms - midnight) / 3_600_000.0
        return when (metric) {
            DetailMetric.HeartRate -> {
                val points = DayCalls.heartRate.load(repository, date, refresh)
                    ?.samples().orEmpty()
                    .filter { it.value > 0 }
                    .map { hoursOf(it.timestampMs) to it.value }
                    .filter { it.first in 0.0..24.0 }
                    .sortedBy { it.first }
                if (points.size <
                    2
                ) {
                    null
                } else {
                    DayChart.Line(
                        points.map {
                            it.first
                        },
                        points.map { it.second },
                        areaFill = true,
                    )
                }
            }

            DetailMetric.Hrv -> {
                val localMidnight = date.atStartOfDay()
                val readings = DayCalls.hrv.load(repository, date, refresh)?.hrvReadings
                val points = readings.orEmpty().mapNotNull { r ->
                    val time = parseLocal(r.readingTimeLocal) ?: return@mapNotNull null
                    val value = r.hrvValue?.takeIf { it > 0 } ?: return@mapNotNull null
                    java.time.Duration.between(localMidnight, time).toMinutes() / 60.0 to
                        value.toDouble()
                }.sortedBy { it.first }
                if (points.size <
                    2
                ) {
                    null
                } else {
                    DayChart.Line(
                        points.map {
                            it.first
                        },
                        points.map { it.second },
                        fullDay = false,
                    )
                }
            }

            DetailMetric.BodyBattery -> {
                val day = DayCalls.bodyBattery.load(repository, date, refresh) ?: return null
                val points = day.samples().map { hoursOf(it.timestampMs) to it.value }.filter {
                    it.first in
                        0.0..24.0
                }.sortedBy { it.first }
                if (points.isEmpty()) return null
                val events = day.bodyBatteryActivityEvent.orEmpty().mapNotNull { e ->
                    val impact = e.bodyBatteryImpact ?: return@mapNotNull null
                    val time = parseLocal(
                        e.eventStartTimeGmt,
                    )?.atOffset(ZoneOffset.UTC)?.atZoneSameInstant(zone)?.toLocalTime()
                    DayEvent(e.eventType ?: "", time, impact)
                }
                DayChart.Line(
                    points.map {
                        it.first
                    },
                    points.map { it.second },
                    stepped = true,
                    points = true,
                    events = events,
                )
            }

            DetailMetric.Stress -> {
                val s = DayCalls.summary.load(repository, date, refresh) ?: return null
                val parts =
                    listOf(
                        s.restStressPercentage,
                        s.lowStressPercentage,
                        s.mediumStressPercentage,
                        s.highStressPercentage,
                    )
                if (parts.all { it == null || it <= 0.0 }) {
                    null
                } else {
                    DayChart.StressSplit(
                        parts[0] ?: 0.0,
                        parts[1] ?: 0.0,
                        parts[2] ?: 0.0,
                        parts[3] ?: 0.0,
                    )
                }
            }

            else -> null
        }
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

        private fun parseLocal(text: String?): LocalDateTime? =
            text?.let { runCatching { LocalDateTime.parse(it.replace(' ', 'T')) }.getOrNull() }

        private fun date(text: String?): LocalDate? = text?.take(10)?.let {
            runCatching { LocalDate.parse(it) }.getOrNull()
        }

        fun fromDailySummaries(metric: DetailMetric, days: List<DailySummaryV2>): HistoryData {
            val primary = mutableMapOf<LocalDate, Double>()
            val secondary = mutableMapOf<LocalDate, Double>()
            val goal = mutableMapOf<LocalDate, Double>()
            days.forEach { d ->
                val day = date(d.calendarDate) ?: return@forEach
                val value: Double? = when (metric) {
                    DetailMetric.HeartRate -> d.heartRate?.restingValue?.takeIf {
                        it > 0
                    }?.toDouble()

                    DetailMetric.BodyBattery -> d.bodyBattery?.maxValue?.toDouble()

                    DetailMetric.Stress -> d.stress?.avgLevel?.takeIf { it >= 0 }?.toDouble()

                    DetailMetric.Spo2 -> d.pulseOx?.avgValue?.takeIf { it > 0 }

                    DetailMetric.Steps -> d.movement?.steps?.value?.takeIf { it > 0 }

                    DetailMetric.Intensity -> d.intensityMinutes?.total?.toDouble()

                    DetailMetric.ActiveKcal -> d.calories?.burnedActive

                    DetailMetric.Distance -> d.movement?.steps?.distanceInMeters?.takeIf {
                        it > 0
                    }?.div(1000.0)

                    else -> null
                }
                if (value != null) primary[day] = value
                val second: Double? = when (metric) {
                    DetailMetric.BodyBattery -> d.bodyBattery?.minValue?.toDouble()
                    DetailMetric.Spo2 -> d.pulseOx?.minValue?.takeIf { it > 0 }
                    else -> null
                }
                if (second != null) secondary[day] = second
                if (metric ==
                    DetailMetric.Steps
                ) {
                    d.movement?.steps?.goal?.takeIf { it > 0 }?.let {
                        goal[day] =
                            it
                    }
                }
            }
            return HistoryData(primary = primary, secondary = secondary, goal = goal)
        }

        fun fromHrv(summaries: List<HrvSummary>): HistoryData {
            val data = HistoryData()
            val primary = mutableMapOf<LocalDate, Double>()
            val secondary = mutableMapOf<LocalDate, Double>()
            val labels = mutableMapOf<LocalDate, String>()
            val low = mutableMapOf<LocalDate, Double>()
            val high = mutableMapOf<LocalDate, Double>()
            summaries.forEach { s ->
                val day = date(s.calendarDate) ?: return@forEach
                s.lastNightAvg?.takeIf { it > 0 }?.let { primary[day] = it.toDouble() }
                s.weeklyAvg?.takeIf { it > 0 }?.let { secondary[day] = it.toDouble() }
                s.status?.takeIf { it.isNotBlank() && it != "NONE" }?.let { labels[day] = it }
                s.baseline?.balancedLow?.let { low[day] = it.toDouble() }
                s.baseline?.balancedUpper?.let { high[day] = it.toDouble() }
            }
            return data.copy(
                primary = primary,
                secondary = secondary,
                labels = labels,
                bandLow = low,
                bandHigh = high,
            )
        }

        /** Sleep: primary = hours asleep, secondary = score, labels = Garmin qualifier, goal = sleep need (hours). */
        fun fromSleep(nights: List<DailySleep>): HistoryData {
            val primary = mutableMapOf<LocalDate, Double>()
            val secondary = mutableMapOf<LocalDate, Double>()
            val labels = mutableMapOf<LocalDate, String>()
            val goal = mutableMapOf<LocalDate, Double>()
            nights.filter { it.hasData }.forEach { n ->
                val day = date(n.calendarDate) ?: return@forEach
                primary[day] = (n.sleepTimeSeconds ?: 0) / 3600.0
                n.score?.let { secondary[day] = it.toDouble() }
                n.scoreQualifier?.let { labels[day] = it }
                n.sleepNeed?.actual?.takeIf { it > 0 }?.let { goal[day] = it / 60.0 }
            }
            return HistoryData(
                primary = primary,
                secondary = secondary,
                labels = labels,
                goal = goal,
            )
        }

        /**
         * VO2max: primary = running (`generic`) precise value, secondary = cycling precise value,
         * display / secondaryDisplay = Garmin's running / cycling integer, labels = the sport.
         */
        fun fromMaxMet(days: List<MaxMetDay>): HistoryData {
            val running = FitnessMath.vo2Estimates(days, Vo2Sport.Running)
            val cycling = FitnessMath.vo2Estimates(days, Vo2Sport.Cycling)
            val sports = days.mapNotNull { d ->
                val g = d.generic ?: return@mapNotNull null
                val day = date(g.calendarDate) ?: return@mapNotNull null
                g.sport?.let { day to it }
            }.toMap()
            return HistoryData(
                primary = running.associate { it.date to it.precise },
                secondary = cycling.associate { it.date to it.precise },
                labels = sports,
                display = running.associate { it.date to it.rounded.toDouble() },
                secondaryDisplay = cycling.associate { it.date to it.rounded.toDouble() },
            )
        }

        /**
         * Weight in kg, the last weigh-in of each day, with that weigh-in's body fat (%) and
         * muscle mass (kg) when the scale measured them (ux-metric-detail.md "Weight").
         */
        fun fromWeighIns(entries: List<WeightEntry>): HistoryData {
            val primary = mutableMapOf<LocalDate, Double>()
            entries.sortedBy { it.date ?: it.timestampGMT ?: 0L }.forEach { e ->
                val kg = e.weightKg?.takeIf { it > 0 } ?: return@forEach
                val day = date(e.calendarDate)
                    ?: (e.date ?: e.timestampGMT)?.let {
                        Instant.ofEpochMilli(it).atOffset(ZoneOffset.UTC).toLocalDate()
                    }
                    ?: return@forEach
                primary[day] = kg
            }
            val readings = BodyCompositionMath.readings(entries)
            return HistoryData(
                primary = primary,
                bodyFat = readings.mapNotNull { r -> r.fatPercent?.let { r.date to it } }.toMap(),
                muscle = readings.mapNotNull { r -> r.muscleKg?.let { r.date to it } }.toMap(),
            )
        }
    }
}
