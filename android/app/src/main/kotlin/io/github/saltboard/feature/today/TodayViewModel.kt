// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.today

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.saltboard.core.metric.FitnessCardModel
import io.github.saltboard.core.metric.FitnessMath
import io.github.saltboard.core.time.DateRange
import io.github.saltboard.core.ui.UiState
import io.github.saltboard.data.model.ActivityListItem
import io.github.saltboard.data.network.GarminException
import io.github.saltboard.data.prefetch.PrefetchFocus
import io.github.saltboard.data.prefetch.PrefetchItem
import io.github.saltboard.data.prefetch.PrefetchRules
import io.github.saltboard.data.prefetch.Prefetcher
import io.github.saltboard.data.repository.GarminRepository
import io.github.saltboard.data.repository.Part
import java.io.IOException
import java.time.LocalDate
import java.time.LocalTime
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.flow.updateAndGet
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
    /** The below-the-fold Fitness card of [date]; loaded beside the day (null = hidden or not yet). */
    val fitness: FitnessCardModel? = null,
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
        fitness = null,
        latestActivity = null,
        neighbours = emptyMap(),
        anyActivityEver = null,
        stepsSyncingDate = null,
    )
}

/** The "Latest activity · Sat, 29 Nov" fallback row and the day it happened on. */
data class LatestActivity(val row: ActivityRowModel, val date: LocalDate?)

/** A day in memory: its parts as they arrived and the model built from them. */
private class DayEntry(val parts: TodayParts, val model: TodayModel)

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
     * Days in memory (their parts and models), so swiping to a day shows it at once: days shown
     * before and the neighbours of the shown day read from the cache.
     */
    private val recent = LinkedHashMap<LocalDate, DayEntry>()

    /** Fitness cards already built, by date (VO2max changes rarely; fitness age is one call per day). */
    private val fitnessByDate = HashMap<LocalDate, FitnessCardModel?>()
    private var fitnessJob: Job? = null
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
        val stale = when {
            current.content.data == null -> current.content.error != null

            // retry a failed first load quietly
            else -> repository.isStale(current.updatedAtMillis, current.date)
        }
        if (stale) load(refresh = false, debounce = false)
    }

    fun showDate(date: LocalDate) {
        val today = clock()
        val clamped = if (date.isAfter(today)) today else date
        if (clamped == _state.value.date) return
        val cached = recent[clamped]
        _state.update {
            it.copy(
                date = clamped,
                today = today,
                content = UiState(data = cached?.model, isLoading = cached == null),
                isUserRefresh = false,
                updatedAtMillis = cached?.parts?.updatedAtMillis,
                fitness = fitnessByDate[clamped],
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
        fitnessJob?.cancel()
        latestActivityJob?.cancel()
        val date = _state.value.date
        _state.update {
            // A shown model is refreshed behind the wavy bar only when it is stale; a fresh one (a cached
            // neighbour, a settled day) is just re-read from the cache without any indicator.
            val stale = it.content.data != null && repository.isStale(it.updatedAtMillis, date)
            it.copy(
                today = clock(),
                content = it.content.copy(isRefreshing = refresh || stale, error = null),
                isUserRefresh = refresh,
            )
        }
        loadJob = viewModelScope.launch {
            // Nothing in memory: show what the cache has (prefetched) at once, before the debounce.
            if (!refresh && _state.value.content.data == null) {
                val peeked = peek(date)
                if (peeked.anyArrived) showPeeked(date, peeked, build(peeked))
            }
            val shownBefore = _state.value.content.data != null
            // Debounce fast swipes: a page that is swiped past within 300 ms costs no requests.
            if (debounce) delay(settleMillis)
            if (refresh || !fitnessByDate.containsKey(date)) loadFitness(date, refresh)
            val (parts, failures) = loadParts(date, refresh)
            // A pull or Retry reports what failed; an automatic refresh keeps the cached values
            // quietly (the header shows how old they are), and a first load reports the cards
            // that failed without a cached value.
            val error = when {
                refresh -> failures.firstOrNull() ?: unreachableError()
                shownBefore -> null
                else -> parts.errors.firstOrNull()
            }
            _state.update {
                if (it.date != date) {
                    it
                } else {
                    it.copy(
                        content = it.content.copy(isRefreshing = false, error = error),
                        isUserRefresh = false,
                        updatedAtMillis = parts.updatedAtMillis,
                    )
                }
            }
            if (date == clock()) onTodayLoaded(date, parts)
            preloadNeighbours(date)
            // The focused day has loaded: prefetch its neighbours (architecture.md section 10).
            reportFocus(PrefetchFocus.Day(date))
        }
    }

    /**
     * Loads every part of [date] on its own (architecture.md section 3 "Per-card loading"),
     * starting from the parts in memory: each arrival is merged at once (a failure keeps a
     * cached value) and the model is rebuilt off the main thread, conflated, so a slow or failing
     * request holds only its own card. Returns the settled parts and the errors of the day's own
     * parts. A lost login cancels the load: the session shows Login.
     */
    private suspend fun loadParts(
        date: LocalDate,
        refresh: Boolean,
    ): Pair<TodayParts, List<GarminException>> {
        val load = currentCoroutineContext().job
        val current = MutableStateFlow(recent[date]?.parts ?: TodayParts(date))
        // Only the latest parts are built: arrivals during a build collapse into the next one.
        val arrivals = Channel<TodayParts>(Channel.CONFLATED)
        val failures = mutableListOf<GarminException>()
        coroutineScope {
            val builder = launch { for (parts in arrivals) show(date, parts, build(parts)) }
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
                        val parts = current.updateAndGet { arrival.into(it) }
                        arrivals.send(parts)
                        if (arrival.key == DayPart.Activities) onActivities(date, parts, refresh)
                    }
                }
            }
            arrivals.close()
            builder.join()
        }
        return current.value to failures.toList()
    }

    /** The model of [parts], built off the main thread. */
    private suspend fun build(parts: TodayParts): TodayModel =
        withContext(compute) { TodayModelBuilder.build(parts) }

    /**
     * Every part of [date] the cache has (prefetched or seen before), each read on its own, so a
     * part missing from the cache leaves only its own card loading (architecture.md section 10.2
     * rule 9). Never goes to Garmin.
     */
    private suspend fun peek(date: LocalDate): TodayParts = coroutineScope {
        TodayRequests.all.map { async { it.peek(repository, date) } }
            .awaitAll()
            .fold(TodayParts(date)) { parts, arrival -> arrival?.into(parts) ?: parts }
    }

    /** Shows [model] of [date] built from newly arrived [parts]. */
    private fun show(date: LocalDate, parts: TodayParts, model: TodayModel) {
        remember(date, parts, model)
        _state.update {
            if (it.date != date) {
                it
            } else {
                it.copy(
                    content = it.content.copy(data = model, isLoading = false),
                    updatedAtMillis = parts.updatedAtMillis,
                )
            }
        }
    }

    /** Shows a model of [date] read from the cache while it loads (refresh bar only if stale). */
    private fun showPeeked(date: LocalDate, parts: TodayParts, model: TodayModel) {
        remember(date, parts, model)
        _state.update {
            if (it.date != date || it.content.data != null) {
                it
            } else {
                val updatedAt = parts.updatedAtMillis
                val stale = repository.isStale(updatedAt, date)
                it.copy(
                    content = UiState(data = model, isRefreshing = stale),
                    updatedAtMillis = updatedAt,
                )
            }
        }
    }

    /** Keeps [date] in [recent] (newest last, at most [MAX_RECENT]) and updates the neighbours. */
    private fun remember(date: LocalDate, parts: TodayParts, model: TodayModel) {
        recent.remove(date)
        recent[date] = DayEntry(parts, model)
        while (recent.size > MAX_RECENT) recent.remove(recent.keys.first())
        publishNeighbours()
    }

    /** Puts the models of the days next to the shown one into the state, for the pager. */
    private fun publishNeighbours() {
        _state.update { s ->
            val days = listOf(s.date.minusDays(1), s.date.plusDays(1))
            val neighbours = days.mapNotNull { d -> recent[d]?.let { d to it.model } }.toMap()
            if (neighbours == s.neighbours) s else s.copy(neighbours = neighbours)
        }
    }

    /** True when every part of [date] is in memory: nothing more to read from the cache. */
    private fun complete(date: LocalDate): Boolean = recent[date]?.parts?.allSettled == true

    /** Reads the days next to [date] from the cache (no requests) when they are not in memory yet. */
    private fun preloadNeighbours(date: LocalDate) {
        neighboursJob?.cancel()
        neighboursJob = viewModelScope.launch {
            for (day in listOf(date.minusDays(1), date.plusDays(1))) {
                if (day.isAfter(clock()) || complete(day)) continue
                val parts = peek(day)
                if (parts.anyArrived) remember(day, parts, build(parts))
            }
        }
    }

    /** Prefetch finished [date]: if it is the shown day or next to it, read it from the cache now. */
    private suspend fun onPrefetched(date: LocalDate) {
        val shown = _state.value
        if (complete(date) || date !in shown.date.minusDays(1)..shown.date.plusDays(1)) return
        // The shown day with cards on screen is being loaded: its own load merges the parts.
        if (date == shown.date && shown.content.data != null) return
        val parts = peek(date)
        if (!parts.anyArrived) return
        val model = build(parts)
        if (date == _state.value.date) {
            showPeeked(date, parts, model)
        } else {
            remember(date, parts, model)
        }
    }

    /**
     * Today's activities part arrived: without an activity, the newest one of any day is looked
     * up for the "Latest activity" row (docs/ux-home.md section 5.5), beside the other parts.
     */
    private fun onActivities(date: LocalDate, parts: TodayParts, refresh: Boolean) {
        val activities = parts.activities?.valueOrNull ?: return
        if (date == clock() && activities.isEmpty()) lookUpLatestActivity(date, refresh)
    }

    /**
     * Today's [parts] have settled: when its newest activity is not in the summary yet (or, when
     * that cannot be told, the activity is new since the last load), the summary is fetched again
     * after 1, 3 and 10 minutes (docs/ux-home.md section 5.7). A summary that caught up ends it.
     */
    private fun onTodayLoaded(date: LocalDate, parts: TodayParts) {
        val activities = parts.activities?.valueOrNull ?: return
        val summaryPart = parts.summary ?: return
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
                recent[date]?.let { entry ->
                    val parts = TodayRequests.summary.merge(entry.parts, fetched)
                    show(date, parts, build(parts))
                }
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
     * The below-the-fold Fitness card of [date] (VO2max of the last 90 days, or the last year
     * when there is none, plus the day's fitness age), loaded beside the day's parts so it never
     * waits for them. A failure hides the card silently.
     */
    private fun loadFitness(date: LocalDate, refresh: Boolean) {
        fitnessJob?.cancel()
        fitnessJob = viewModelScope.launch {
            val card = fitnessCard(date, refresh)
            fitnessByDate[date] = card
            _state.update { if (it.date != date) it else it.copy(fitness = card) }
        }
    }

    private suspend fun fitnessCard(date: LocalDate, refresh: Boolean): FitnessCardModel? {
        val recentRange = DateRange(date.minusDays(FitnessMath.CHANGE_DAYS.toLong()), date)
        var days = runCatchingGarmin { repository.maxMetrics(recentRange, refresh) }.orEmpty()
        if (FitnessMath.latestOnOrBefore(FitnessMath.vo2Estimates(days), date) == null) {
            // No estimate in 90 days: look back a year for the last one (shown as stale). Settled buckets are
            // cached forever, so this costs requests once.
            val older = DateRange(date.minusDays(OLDEST_VO2_DAYS), recentRange.start.minusDays(1))
            days =
                runCatchingGarmin { repository.maxMetrics(older, refresh = false) }.orEmpty() + days
        }
        val age = runCatchingGarmin { repository.fitnessAge(date, refresh) }
        val estimates = FitnessMath.vo2Estimates(days)
        // Only on a day with news (S6): a past day's fitness age is cached forever, so this is cheap.
        if (estimates.none { it.date == date }) {
            val dayBefore = runCatchingGarmin { repository.fitnessAge(date.minusDays(1)) }
            if (!FitnessMath.showOnToday(estimates, age, dayBefore, date)) return null
        }
        return FitnessMath.card(estimates, age, date)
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

        /** How far back the Fitness card looks for a VO2max estimate when the last 90 days have none. */
        const val OLDEST_VO2_DAYS = 365L
        const val MILLIS_PER_MINUTE = 60_000L
    }
}
