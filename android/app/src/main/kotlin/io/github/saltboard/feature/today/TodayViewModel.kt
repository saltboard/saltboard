// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.today

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.saltboard.core.metric.FitnessCardModel
import io.github.saltboard.core.ui.UiState
import io.github.saltboard.data.model.ActivityListItem
import io.github.saltboard.data.model.WeightEntry
import io.github.saltboard.data.network.GarminException
import io.github.saltboard.data.prefetch.PrefetchFocus
import io.github.saltboard.data.prefetch.PrefetchItem
import io.github.saltboard.data.prefetch.PrefetchRules
import io.github.saltboard.data.prefetch.Prefetcher
import io.github.saltboard.data.repository.GarminRepository
import io.github.saltboard.data.repository.Part
import io.github.saltboard.data.repository.QuietWeighInSearch
import io.github.saltboard.data.repository.orShown
import java.io.IOException
import java.time.LocalDate
import java.time.LocalTime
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

/**
 * Today screen state: the selected [date] and its [TodayModel].
 * [today] is captured when the state is created and refreshed on every load (the app may stay open past midnight).
 */
data class TodayUiState(
    val date: LocalDate = LocalDate.now(),
    val today: LocalDate = LocalDate.now(),
    val content: UiState<TodayModel> = UiState(isLoading = true),
    /**
     * True while a refresh the user asked for (pull, Retry) runs: the screen then shows only the pull-to-refresh
     * indicator. Other refreshes of shown data (cache on screen, network in flight) show the wavy bar.
     */
    val isUserRefresh: Boolean = false,
    /** When the live data on screen was fetched from Garmin; null when it is final (settled day) or unknown. */
    val updatedAtMillis: Long? = null,
    /** Garmin could not be reached on the last request: the header says "Offline · updated 14:05". */
    val offline: Boolean = false,
    /**
     * The below-the-fold Fitness card of [date], shown every day with the latest values
     * ([TodayFitness]); loaded beside the day's parts, on its own.
     */
    val fitness: Section<FitnessCardModel> = Section.Loading,
    /** Today without activities: the newest activity of any day (docs/ux-home.md section 5.5). */
    val latestActivity: LatestActivity? = null,
    /**
     * The days next to [date] whose models are already built (shown before, or read from the cache after
     * prefetch): the pager draws them during a swipe instead of a skeleton.
     */
    val neighbours: Map<LocalDate, TodayModel> = emptyMap(),
    /**
     * When Garmin's 429 cool-down ends (epoch millis); 0 = none. The rate-limit hint names this
     * time.
     */
    val rateLimitedUntilMillis: Long = 0,
    /**
     * Whether the newest-activity lookup (today without activities) found one; null when not looked
     * up or failed. False with no wellness data in 28 days makes today a [DayDataState.NewUser].
     */
    val anyActivityEver: Boolean? = null,
    /**
     * The day whose steps lag behind a newly listed activity while it is fetched again
     * (docs/ux-home.md section 5.7); null = none. The steps ring then says "Steps still syncing".
     */
    val stepsSyncingDate: LocalDate? = null,
) {
    /** The shown day's steps do not count its newest activity yet. */
    val stepsSyncing: Boolean get() = stepsSyncingDate != null && stepsSyncingDate == date

    val canGoForward: Boolean get() = date.isBefore(today)
    val isToday: Boolean get() = date == today

    /** The fetch time the top bar shows as "Updated 3 min ago": only on today, the live day. */
    val shownUpdatedAtMillis: Long? get() = updatedAtMillis.takeIf { isToday }

    /**
     * The data state of the shown day at the wall-clock time [now] (docs/ux-empty-states.md section
     * 3): picks the hint card and the reason lines of missing values.
     */
    fun dayState(now: LocalTime): DayDataState {
        val model = content.data
        return DayDataState.classify(
            DayFacts(
                date = date,
                today = today,
                now = now,
                loading = content.isLoading || content.isRefreshing,
                hasModel = model != null,
                error = content.error,
                summaryError = model?.summaryError,
                hasWellness = model?.hasWellness == true,
                hasSleep = model?.hasSleep == true,
                hasActivities = model?.hasActivities == true,
                contextHasWellness = model?.contextHasWellness,
                anyActivityEver = anyActivityEver,
                rateLimitedUntilMillis = rateLimitedUntilMillis.takeIf { it > 0 },
                settled = model?.hintReady ?: true,
            ),
        )
    }

    /** The state of the neighbouring page of [day], drawn with its [model] while the user swipes to it. */
    fun neighbourPage(day: LocalDate, model: TodayModel): TodayUiState = copy(
        date = day,
        content = UiState(data = model),
        isUserRefresh = false,
        updatedAtMillis = null,
        fitness = Section.Loading,
        latestActivity = null,
        neighbours = emptyMap(),
        anyActivityEver = null,
        stepsSyncingDate = null,
    )
}

/** The "Latest activity · Sat, 29 Nov" fallback row and the day it happened on. */
data class LatestActivity(val row: ActivityRowModel, val date: LocalDate?)

class TodayViewModel(
    private val repository: GarminRepository,
    /** The day to open (pushed Day screen from the Month calendar); null = today. Clamped to today. */
    initialDate: LocalDate? = null,
    private val clock: () -> LocalDate = { LocalDate.now() },
    /** Prefetches the neighbouring days once a day has loaded; null in tests. */
    private val prefetcher: Prefetcher? = null,
    /** Days prefetch has finished: the neighbours among them are read from the cache at once. */
    private val prefetched: Flow<PrefetchItem> = prefetcher?.completed ?: emptyFlow(),
    /** Where the models are built (the test dispatcher in tests). */
    private val compute: CoroutineDispatcher = Dispatchers.Default,
    /**
     * How long a swiped-to page must stay before it loads ([PrefetchRules.settleMillis]): pages swiped past
     * quickly cost no requests, and the prefetch focus moves only to the page the user stops on.
     */
    private val settleMillis: Long = PrefetchRules.App.settleMillis,
    /**
     * The "Show weight" setting (on by default): while it is off, the Weight card's backwards
     * search never runs.
     */
    showWeight: Flow<Boolean> = flowOf(true),
) : ViewModel() {
    private val _state = MutableStateFlow(
        TodayUiState(
            date = initialDate?.takeIf {
                !it.isAfter(clock())
            } ?: clock(),
            today = clock(),
        ),
    )
    val state: StateFlow<TodayUiState> = _state.asStateFlow()
    private var loadJob: Job? = null

    /**
     * The parts of each day in memory: the one copy that loads, cache peeks and the steps
     * refetch merge into (on the main dispatcher), so none of them overwrites another's newer
     * part.
     */
    private val parts = HashMap<LocalDate, TodayParts>()

    /**
     * Models built from [parts], newest last, so swiping to a day shows it at once: days shown
     * before and the neighbours of the shown day read from the cache.
     */
    private val recent = LinkedHashMap<LocalDate, TodayModel>()

    /** The Fitness card's loader and its cards by date, so a swipe back shows one at once. */
    private val fitness = TodayFitness(repository)
    private val fitnessByDate = HashMap<LocalDate, Section<FitnessCardModel>>()
    private var fitnessJob: Job? = null

    /**
     * The Weight card's backwards search ([searchWeighIn]), the day it runs for and whether it
     * may go to Garmin.
     */
    private val weighIns = QuietWeighInSearch(repository, clock)
    private var weighInSearchJob: Job? = null
    private var weighInSearchRun: Pair<LocalDate, Boolean>? = null

    /** The "Show weight" setting as last read; false until it is known. */
    private var weightShown = false
    private var latestActivityJob: Job? = null
    private var neighboursJob: Job? = null

    /** The timed re-fetch of today's summary after a newer activity ([StepsSyncCheck]). */
    private var stepsSyncJob: Job? = null

    /** The activity the re-fetch ran (or runs) for: never twice for the same one. */
    private var stepsSyncFor: Long? = null

    /** Today's activities at the last load, to notice a new one; null before the first load. */
    private var todayActivities: List<ActivityListItem>? = null

    /** Whether the screen is visible: the re-fetch never runs in the background. */
    private var visible = true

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
            prefetched.collect { item -> if (item is PrefetchItem.Day) onPrefetched(item.date) }
        }
        viewModelScope.launch {
            showWeight.collect { shown ->
                weightShown = shown
                if (!shown) {
                    weighInSearchJob?.cancel()
                } else {
                    // While the day loads, its weight part starts the search after the debounce.
                    searchWeighIn(_state.value.date, network = loadJob?.isActive != true)
                }
            }
        }
    }

    fun refresh() = load(refresh = true)

    /**
     * Smart auto-refresh: called when the screen becomes visible (app back in the foreground, screen on, tab
     * switch) and every 10 minutes while it stays visible. Refetches only stale data, keeping the shown numbers
     * on screen (stale-while-revalidate, wavy bar only). After midnight, a screen that showed today moves on.
     */
    fun refreshIfStale() {
        val current = _state.value
        val today = clock()
        if (current.isToday && current.today != today) {
            showDate(today)
            return
        }
        if (loadJob?.isActive == true) return
        if (current.content.data != null && needsRefresh(current.date, current.updatedAtMillis)) {
            load(refresh = false, debounce = false)
        }
    }

    /**
     * Whether the shown [date] should be fetched again: its live data is stale, or a card failed
     * with nothing cached (a day part, the Weight card's search or the Fitness card; it is
     * retried quietly; offline or in a 429 cool-down the request fails at once).
     */
    private fun needsRefresh(date: LocalDate, updatedAtMillis: Long?): Boolean =
        repository.isStale(updatedAtMillis, date) ||
            parts[date]?.errors?.isNotEmpty() == true ||
            (weightShown && parts[date]?.weighInSearch is Part.Failed) ||
            fitnessByDate[date] is Section.Failed

    fun showDate(date: LocalDate) {
        val today = clock()
        val clamped = if (date.isAfter(today)) today else date
        if (clamped == _state.value.date) return
        val cached = recent[clamped]
        _state.update {
            it.copy(
                date = clamped,
                today = today,
                content = UiState(data = cached, isLoading = cached == null),
                isUserRefresh = false,
                updatedAtMillis = parts[clamped]?.updatedAtMillis,
                fitness = fitnessByDate[clamped] ?: Section.Loading,
                latestActivity = null,
                anyActivityEver = null,
            )
        }
        publishNeighbours()
        // Moving on: nothing is prefetched around the day being left (or the days swiped past); the focus
        // moves to the new day once it has settled and loaded.
        if (visible) prefetcher?.pause()
        load(refresh = false)
    }

    fun previousDay() = showDate(_state.value.date.minusDays(1))
    fun nextDay() = showDate(_state.value.date.plusDays(1))
    fun goToToday() = showDate(clock())

    private fun load(refresh: Boolean, debounce: Boolean = !refresh) {
        loadJob?.cancel()
        neighboursJob?.cancel()
        fitnessJob?.cancel()
        weighInSearchJob?.cancel()
        latestActivityJob?.cancel()
        val date = _state.value.date
        _state.update {
            // A shown model is refreshed behind the wavy bar only when it needs it; a fresh one
            // (a cached neighbour, a settled day) is re-read from the cache without an indicator.
            val stale = it.content.data != null && needsRefresh(date, it.updatedAtMillis)
            it.copy(
                today = clock(),
                content = it.content.copy(isRefreshing = refresh || stale, error = null),
                isUserRefresh = refresh,
            )
        }
        loadFitness(date, refresh, debounce)
        loadJob = viewModelScope.launch {
            // Show every card the cache has at once, before the debounce (also for a day that is
            // only partly in memory).
            if (!refresh && !complete(date)) peekInto(date)
            val shownBefore = _state.value.content.data != null
            // Debounce fast swipes: a page that is swiped past within 300 ms costs no requests.
            if (debounce) delay(settleMillis)
            val failures = loadParts(date, refresh)
            val loaded = partsOf(date)
            // A pull or Retry reports what failed; an automatic refresh keeps the cached values
            // quietly (the header shows how old they are), and a first load reports the cards
            // that failed without a cached value.
            val error = when {
                refresh -> failures.firstOrNull() ?: unreachableError()
                shownBefore -> null
                else -> loaded.errors.firstOrNull()
            }
            _state.update {
                if (it.date != date) {
                    it
                } else {
                    it.copy(
                        content = it.content.copy(isRefreshing = false, error = error),
                        isUserRefresh = false,
                        updatedAtMillis = loaded.updatedAtMillis,
                    )
                }
            }
            if (date == clock()) onTodayLoaded(date, loaded)
            preloadNeighbours(date)
            // The focused day has loaded: prefetch its neighbours (architecture.md section 10).
            reportFocus(PrefetchFocus.Day(date))
        }
    }

    /**
     * Loads every part of [date] on its own (architecture.md section 3 "Per-card loading"): each
     * arrival is merged into [parts] at once (a failure keeps a cached value) and the model is
     * rebuilt off the main thread, conflated, so a slow or failing request holds only its own
     * card. Returns the errors of the day's own parts. A lost login cancels the load: the session
     * shows Login.
     */
    private suspend fun loadParts(date: LocalDate, refresh: Boolean): List<GarminException> {
        val load = currentCoroutineContext().job
        // Only the latest parts are built: arrivals during a build collapse into the next one.
        val arrivals = Channel<Unit>(Channel.CONFLATED)
        val failures = mutableListOf<GarminException>()
        coroutineScope {
            val builder = launch { arrivals.consumeEach { rebuild(date) } }
            coroutineScope {
                for (request in TodayRequests.all) {
                    launch {
                        val arrival = request.arrive(repository, date, refresh)
                        val error = arrival.error
                        // The executor already told SessionManager: it signs out, Login shows.
                        if (error?.requiresLogin == true) {
                            load.cancel()
                            return@launch
                        }
                        // Every arrival resumes on the ViewModel's main dispatcher, one at a time.
                        if (error != null && arrival.key != DayPart.Context) failures += error
                        parts[date] = arrival.into(partsOf(date))
                        arrivals.send(Unit)
                        if (arrival.key == DayPart.Activities) onActivities(date, refresh)
                        if (arrival.key == DayPart.WeighIns) searchWeighIn(date, network = true)
                    }
                }
            }
            arrivals.close()
            builder.join()
        }
        return failures.toList()
    }

    /** The parts of [date] in memory; none yet when it was never read. */
    private fun partsOf(date: LocalDate): TodayParts = parts[date] ?: TodayParts(date)

    /** True when every part of [date] is in memory: nothing more to read from the cache. */
    private fun complete(date: LocalDate): Boolean = parts[date]?.allSettled == true

    /**
     * Builds the model of [date]'s parts off the main thread and shows it, unless newer parts
     * arrived meanwhile (whoever merged them builds again). [fromCache]: the parts were read from
     * the cache, so a day shown for the first time refreshes behind the wavy bar only if stale.
     */
    private suspend fun rebuild(date: LocalDate, fromCache: Boolean = false) {
        val built = partsOf(date)
        if (!built.anyArrived) return
        val model = withContext(compute) { TodayModelBuilder.build(built) }
        if (parts[date] !== built) return
        remember(date, model)
        val updatedAt = built.updatedAtMillis
        _state.update {
            if (it.date != date) {
                it
            } else {
                val first = it.content.data == null
                val stale = first && fromCache && repository.isStale(updatedAt, date)
                it.copy(
                    content = it.content.copy(
                        data = model,
                        isLoading = false,
                        isRefreshing = it.content.isRefreshing || stale,
                    ),
                    updatedAtMillis = updatedAt,
                )
            }
        }
    }

    /**
     * Fills the parts of [date] that are not in memory from the cache (prefetched or seen
     * before), each read on its own, so a part missing from the cache leaves only its own card
     * loading (architecture.md section 10.2 rule 9), and shows them, with the Weight card's
     * search when the cache can answer it ([cachedWeighInSearch]). A part already in memory is
     * never replaced. Never goes to Garmin.
     */
    private suspend fun peekInto(date: LocalDate) {
        val cached = coroutineScope {
            TodayRequests.all.map { async { it.peek(repository, date) } }
                .awaitAll()
                .fold(TodayParts(date)) { found, arrival -> arrival?.into(found) ?: found }
        }
        val current = partsOf(date)
        val filled = current.filledFrom(cached)
            .let { it.copy(weighInSearch = cachedWeighInSearch(it)) }
        if (filled == current) return
        parts[date] = filled
        rebuild(date, fromCache = true)
    }

    /** Keeps [model] of [date] in [recent] (newest last, at most [MAX_RECENT]); updates the pager. */
    private fun remember(date: LocalDate, model: TodayModel) {
        recent.remove(date)
        recent[date] = model
        while (recent.size > MAX_RECENT) {
            val oldest = recent.keys.first()
            recent.remove(oldest)
            // Its parts go too, unless it is the day on screen.
            if (oldest != _state.value.date) parts.remove(oldest)
        }
        publishNeighbours()
    }

    /** Puts the models of the days next to the shown one into the state, for the pager. */
    private fun publishNeighbours() {
        _state.update { s ->
            val days = listOf(s.date.minusDays(1), s.date.plusDays(1))
            val neighbours = days.mapNotNull { d -> recent[d]?.let { d to it } }.toMap()
            if (neighbours == s.neighbours) s else s.copy(neighbours = neighbours)
        }
    }

    /** Reads the days next to [date] from the cache (no requests) when they are not in memory yet. */
    private fun preloadNeighbours(date: LocalDate) {
        neighboursJob?.cancel()
        neighboursJob = viewModelScope.launch {
            for (day in listOf(date.minusDays(1), date.plusDays(1))) {
                if (!day.isAfter(clock()) && !complete(day)) peekInto(day)
            }
        }
    }

    /** Prefetch finished [date]: if it is the shown day or next to it, read it from the cache now. */
    private suspend fun onPrefetched(date: LocalDate) {
        val shown = _state.value.date
        if (complete(date) || date !in shown.minusDays(1)..shown.plusDays(1)) return
        peekInto(date)
    }

    /**
     * Today's activities part arrived: without an activity, the newest one of any day is looked
     * up for the "Latest activity" row (docs/ux-home.md section 5.5), beside the other parts.
     */
    private fun onActivities(date: LocalDate, refresh: Boolean) {
        val activities = partsOf(date).activities?.valueOrNull ?: return
        if (date == clock() && activities.isEmpty()) lookUpLatestActivity(date, refresh)
    }

    /**
     * Today's [loaded] parts have settled: when its newest activity is not in the summary yet (or,
     * when that cannot be told, the activity is new since the last load), the summary is fetched
     * again after 1, 3 and 10 minutes (docs/ux-home.md section 5.7). A summary that caught up ends
     * it.
     */
    private fun onTodayLoaded(date: LocalDate, loaded: TodayParts) {
        val activities = loaded.activities?.valueOrNull ?: return
        val summaryPart = loaded.summary ?: return
        if (summaryPart is Part.Failed) return
        val previous = todayActivities
        todayActivities = activities
        val sync = StepsSyncCheck.check(summaryPart.valueOrNull, activities)
        val newest = StepsSyncCheck.newestActivity(activities)?.activityId
        val previousIds = previous?.map { it.activityId }?.toSet()
        when {
            StepsSyncCheck.shouldStart(sync, newest, stepsSyncFor, previousIds) ->
                startStepsSync(date, newest!!, sync == StepsSync.Behind)

            sync == StepsSync.CaughtUp && stepsSyncJob?.isActive == true -> {
                stepsSyncJob?.cancel()
                setStepsSyncing(date, false)
            }
        }
    }

    /**
     * Fetches today's summary again after each of [StepsSyncCheck.REFETCH_AFTER_MINUTES] (one
     * request each), skipping a turn while the screen is hidden, offline or in Garmin's 429
     * cool-down (architecture.md section 3), and stops once the summary includes the activity.
     * [behind] shows "Steps still syncing" meanwhile; without a way to tell it stays hidden.
     */
    private fun startStepsSync(date: LocalDate, activityId: Long, behind: Boolean) {
        stepsSyncJob?.cancel()
        stepsSyncFor = activityId
        setStepsSyncing(date, behind)
        stepsSyncJob = viewModelScope.launch {
            var waited = 0L
            for (minute in StepsSyncCheck.REFETCH_AFTER_MINUTES) {
                delay((minute - waited) * MILLIS_PER_MINUTE)
                waited = minute
                if (clock() != date) break
                val status = repository.syncStatus.value
                val blocked = status.offline || status.isRateLimited(System.currentTimeMillis())
                if (!visible || blocked || _state.value.date != date) continue
                val fetched = TodayRequests.summary.load(repository, date, refresh = true)
                val error = fetched.value.errorOrNull
                // A lost login: SessionManager signs out (reported by the executor).
                if (error?.requiresLogin == true) return@launch
                if (error != null) continue
                val summary = fetched.value.valueOrNull
                // The rest of the day is unchanged: rebuild it with the new summary, no requests.
                parts[date] = TodayRequests.summary.merge(partsOf(date), fetched)
                rebuild(date)
                val activities = todayActivities.orEmpty()
                if (StepsSyncCheck.check(summary, activities) == StepsSync.CaughtUp) break
            }
            setStepsSyncing(date, false)
        }
    }

    private fun setStepsSyncing(date: LocalDate, on: Boolean) {
        _state.update {
            val day = if (on) date else it.stepsSyncingDate?.takeIf { d -> d != date }
            if (day == it.stepsSyncingDate) it else it.copy(stepsSyncingDate = day)
        }
    }

    /** The screen is visible again: prefetch around the shown day if it is loaded. */
    fun onVisible() {
        visible = true
        val s = _state.value
        if (s.content.data != null &&
            !s.content.isRefreshing
        ) {
            reportFocus(PrefetchFocus.Day(s.date))
        }
    }

    /** The screen or the app went away: no prefetch from the background. */
    fun onHidden() {
        visible = false
        prefetcher?.clearFocus(lastFocus)
    }

    /** The focus this screen reported last, so leaving it never clears another screen's prefetch. */
    private var lastFocus: PrefetchFocus? = null

    /**
     * Only a visible screen reports focus: a load that ends after the user switched to Week or Month must not
     * take their prefetch focus (nor prefetch from the background).
     */
    private fun reportFocus(focus: PrefetchFocus) {
        if (!visible) return
        lastFocus = focus
        prefetcher?.focus(focus)
    }

    /**
     * The newest activity of any day (`activities/search`, `limit=1`) for today without
     * activities: the "Latest activity" row, and whether the account has any activity at all
     * ([DayDataState.NewUser]). A failure hides the row silently.
     */
    private fun lookUpLatestActivity(date: LocalDate, refresh: Boolean) {
        latestActivityJob?.cancel()
        latestActivityJob = viewModelScope.launch {
            val found = runCatchingGarmin {
                repository.activities(start = 0, limit = 1, refresh = refresh)
            }
            val latest = found
                ?.firstOrNull()
                ?.let {
                    LatestActivity(
                        TodayModelBuilder.activityRow(it),
                        it.startLocalDateTime?.toLocalDate(),
                    )
                }
            _state.update {
                if (it.date != date) {
                    it
                } else {
                    it.copy(latestActivity = latest, anyActivityEver = found?.isNotEmpty())
                }
            }
        }
    }

    /**
     * The below-the-fold Fitness card of [date], on its own beside the day's parts: from the cache
     * at once when it is cached, then (after the swipe debounce) loaded, which goes to Garmin only
     * for stale or missing data. A failure keeps a card already shown ([TodayFitness.resolve]);
     * with nothing shown the card offers Retry and the next automatic refresh loads it again
     * ([needsRefresh]).
     */
    private fun loadFitness(date: LocalDate, refresh: Boolean, debounce: Boolean) {
        fitnessJob?.cancel()
        fitnessJob = viewModelScope.launch {
            if (!refresh && fitnessByDate[date] !is Section.Shown) {
                fitness.cached(date)?.let { showFitness(date, it) }
            }
            if (debounce) delay(settleMillis)
            val loaded = fitness.load(date, refresh)
            // A lost login: SessionManager signs out and Login replaces the screen.
            if (loaded.failure?.error?.requiresLogin == true) return@launch
            showFitness(date, TodayFitness.resolve(loaded, fitnessByDate[date]))
        }
    }

    /**
     * The Weight card's backwards search for [date] ([QuietWeighInSearch]), in its own job: the
     * day's load, its refresh indicator and the other cards never wait for it, and the card
     * appears in its slot when it answers. Only while "Show weight" is on and the day's weight
     * part names no weigh-in ([TodayParts.needsWeighInSearch]); with [network] the blocks the
     * cache does not hold are fetched, else only the cache answers. A search that answered is not
     * run again for the day: its blocks are settled.
     */
    private fun searchWeighIn(date: LocalDate, network: Boolean) {
        if (!needsWeighInSearch(partsOf(date))) return
        val running = weighInSearchRun?.takeIf { weighInSearchJob?.isActive == true }
        // The same search runs already (a cache-only one gives way to one that may fetch).
        if (running == (date to true) || running == (date to network)) return
        weighInSearchJob?.cancel()
        weighInSearchRun = date to network
        weighInSearchJob = viewModelScope.launch {
            val found = weighIns.search(date, network) ?: return@launch
            // A lost login: SessionManager signs out and Login replaces the screen.
            if (found.errorOrNull?.requiresLogin == true) return@launch
            showWeighInSearch(date, found)
        }
    }

    private fun needsWeighInSearch(parts: TodayParts): Boolean =
        weightShown && parts.needsWeighInSearch

    /** The search's answer for [parts] from the cache alone, when it needs one and can. */
    private suspend fun cachedWeighInSearch(parts: TodayParts): Part<WeightEntry?>? =
        if (needsWeighInSearch(parts)) {
            weighIns.search(parts.date, network = false) ?: parts.weighInSearch
        } else {
            parts.weighInSearch
        }

    /**
     * Merges the search's answer [found] into the parts of [date] and rebuilds its model. A
     * failure never replaces an answer ([orShown]); a day no longer in memory is left alone.
     */
    private suspend fun showWeighInSearch(date: LocalDate, found: Part<WeightEntry?>) {
        val current = parts[date] ?: return
        parts[date] = current.copy(weighInSearch = found.orShown(current.weighInSearch))
        rebuild(date)
    }

    private fun showFitness(date: LocalDate, card: Section<FitnessCardModel>) {
        fitnessByDate[date] = card
        _state.update { if (it.date != date) it else it.copy(fitness = card) }
    }

    /** Runs [block]; a Garmin error gives null (below-the-fold extras fail silently). */
    private suspend fun <T> runCatchingGarmin(block: suspend () -> T): T? = try {
        block()
    } catch (e: GarminException) {
        null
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
        /** Days kept in memory: the shown day, its two neighbours and a few seen before. */
        const val MAX_RECENT = 9

        const val MILLIS_PER_MINUTE = 60_000L
    }
}
