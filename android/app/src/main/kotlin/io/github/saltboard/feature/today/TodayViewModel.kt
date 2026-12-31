// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.today

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.saltboard.core.time.AppClock
import io.github.saltboard.core.time.SystemAppClock
import io.github.saltboard.core.ui.PageCache
import io.github.saltboard.core.ui.UiState
import io.github.saltboard.data.model.Outings
import io.github.saltboard.data.model.TodayArrangement
import io.github.saltboard.data.repository.DayCall
import io.github.saltboard.data.repository.DayCalls
import io.github.saltboard.data.repository.GarminRepository
import io.github.saltboard.data.repository.OutingRepository
import io.github.saltboard.data.repository.PartLoader
import io.github.saltboard.data.repository.PrefetchFocus
import io.github.saltboard.data.repository.PrefetchFocusReporter
import io.github.saltboard.data.repository.PrefetchFocusSink
import io.github.saltboard.data.repository.PrefetchItem
import io.github.saltboard.data.repository.SessionEdits
import io.github.saltboard.data.repository.loadPart
import java.time.LocalDate
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class TodayViewModel(
    private val repository: GarminRepository,
    private val outings: OutingRepository,
    /**
     * The day to open (pushed Day screen from the Month calendar); null = today. Clamped to today.
     */
    initialDate: LocalDate? = null,
    /** Today's date, now and the time zone (a fake clock in tests). */
    private val clock: AppClock = SystemAppClock,
    /** "Arrange Today": nothing is asked for before it is known, and nothing for a hidden card. */
    arrangement: Flow<TodayArrangement> = flowOf(TodayArrangement.Default),
    /** Prefetches the neighbouring days once a day has loaded; null in tests. */
    prefetcher: PrefetchFocusSink? = null,
    /** Days prefetch has finished: the neighbours among them are read from the cache at once. */
    private val prefetched: Flow<PrefetchItem> = prefetcher?.completed ?: emptyFlow(),
    /** Where the models are built (the test dispatcher in tests). */
    private val compute: CoroutineDispatcher = Dispatchers.Default,
    /**
     * How long a swiped-to page must stay before it loads ([PrefetchFocusSink.SETTLE_MILLIS]):
     * pages swiped past quickly cost no requests, and the prefetch focus moves only to the page the
     * user stops on.
     */
    private val settleMillis: Long = PrefetchFocusSink.SETTLE_MILLIS,
) : ViewModel() {
    private val _state = MutableStateFlow(
        TodayUiState(
            date = initialDate?.takeIf {
                !it.isAfter(clock.today())
            } ?: clock.today(),
            today = clock.today(),
            arrangement = null,
        ),
    )
    val state: StateFlow<TodayUiState> = _state.asStateFlow()

    /** Undoes the separating that led back to this screen. */
    val sessionEdits = SessionEdits(outings, viewModelScope)
    private var joins = Outings()
    private var loadJob: Job? = null

    /**
     * The day whose load is in flight. A day's first model reads it when it is shown, so the wavy
     * bar does not depend on which build comes first: that of the cached parts, or one that newer
     * parts or joins put in its place.
     */
    private var loading: LocalDate? = null

    /** The requests of the shown cards and the parts they bring; none until the setting is read. */
    private var calls: List<DayCall<*>> = emptyList()
    private var wanted: Set<DayPart> = emptySet()

    /** What the load in flight asked for; null until it asks, for all that is [wanted] by then. */
    private var asked: Set<DayPart>? = null

    /** The parts of each day in memory; it asks only for those that are [wanted]. */
    private val parts = PartLoader<LocalDate, TodayParts, DayPart>(
        repository,
        empty = { TodayParts(it, wanted = wanted) },
        requests = { TodayRequests.all.filter { it.key in wanted } },
        rebuild = { rebuild(it) },
    )

    /**
     * Models built from [parts], so swiping to a day shows it at once: days shown before and the
     * neighbours of the shown day read from the cache. A day dropped from it loses its parts too,
     * unless it is the day on screen.
     */
    private val recent = PageCache<LocalDate, TodayModel>(MAX_RECENT) { oldest ->
        if (oldest != _state.value.date) parts.forget(oldest)
    }

    /** Reports the shown day to prefetch while the screen is visible. */
    private val focus = PrefetchFocusReporter(prefetcher)
    private var latestActivityJob: Job? = null
    private var neighboursJob: Job? = null

    /** The timed re-fetch of today's summary after a newer activity. */
    private val stepsSync = TodayStepsSync(
        repository,
        clock,
        viewModelScope,
        mayFetch = { date -> focus.visible && _state.value.date == date },
        // The rest of the day is unchanged: rebuild it with the new summary, no requests.
        onSummary = { date, fetched ->
            parts[date] = TodayRequests.summary.merge(parts[date], fetched)
            rebuild(date)
        },
        onSyncing = { date, on ->
            _state.update {
                val day = if (on) date else it.stepsSyncingDate?.takeIf { d -> d != date }
                if (day == it.stepsSyncingDate) it else it.copy(stepsSyncingDate = day)
            }
        },
    )

    init {
        // Before the load, which waits for the first arrangement.
        viewModelScope.launch { arrangement.collect { arrange(it) } }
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
            outings.outings.collect { stored ->
                // The first answer for most people: nothing joined, as assumed until then.
                if (stored == joins) return@collect
                joins = stored
                parts.pages.forEach { rebuild(it) }
                _state.value.latestActivity?.let { lookUpLatestActivity(_state.value.date, false) }
            }
        }
        viewModelScope.launch {
            prefetched.collect { item -> if (item is PrefetchItem.Day) onPrefetched(item.date) }
        }
    }

    /**
     * Shows the cards as [arrangement] says. A card that is shown again takes what the cache has of
     * it at once; the rest is asked for when Today is seen again ([refreshIfStale]), so switching a
     * card on and off costs nothing.
     */
    private suspend fun arrange(arrangement: TodayArrangement) {
        val before = wanted
        calls = DayCalls.forCards(arrangement.shown)
        wanted = TodayRequests.wantedBy(calls)
        _state.update { it.copy(arrangement = arrangement) }
        // Another order alone changes no model.
        if (wanted == before) return
        val days = parts.pages
        days.forEach { parts[it] = parts[it].copy(wanted = wanted) }
        for (date in days) {
            if (!complete(date)) peekInto(date)
            rebuild(date)
        }
    }

    fun refresh() = load(refresh = true)

    /**
     * Smart auto-refresh: called when the screen becomes visible (app back in the foreground,
     * screen on, tab switch) and every 10 minutes while it stays visible. Refetches only stale
     * data, keeping the shown numbers on screen (stale-while-revalidate, wavy bar only). After
     * midnight, a screen that showed today moves on.
     */
    fun refreshIfStale() {
        val current = _state.value
        val today = clock.today()
        if (current.isToday && current.today != today) {
            showDate(today)
            return
        }
        // A load that began before a card was shown again does not bring that card.
        if (loadJob?.isActive == true && asked?.containsAll(wanted) != false) return
        val stale = needsRefresh(current.date, current.updatedAtMillis) || !complete(current.date)
        if (current.content.data != null && stale) load(refresh = false, debounce = false)
    }

    /**
     * Whether the shown [date] should be fetched again: its live data is stale, or a card failed
     * with nothing cached (it is retried quietly; offline or in a 429 cool-down the request fails
     * at once).
     */
    private fun needsRefresh(date: LocalDate, updatedAtMillis: Long?): Boolean =
        repository.isStale(updatedAtMillis, date) ||
            parts[date].errors.isNotEmpty()

    fun showDate(date: LocalDate) {
        val today = clock.today()
        val clamped = if (date.isAfter(today)) today else date
        if (clamped == _state.value.date) return
        val cached = recent[clamped]
        _state.update {
            it.copy(
                date = clamped,
                today = today,
                content = UiState(data = cached, isLoading = cached == null),
                isUserRefresh = false,
                updatedAtMillis = parts[clamped].updatedAtMillis,
                latestActivity = null,
                anyActivityEver = null,
            )
        }
        publishNeighbours()
        // Moving on: nothing is prefetched around the day being left (or the days swiped past); the
        // focus moves to the new day once it has settled and loaded.
        focus.pause()
        load(refresh = false)
    }

    fun previousDay() {
        val shown = _state.value
        if (shown.canGoBack) showDate(shown.date.minusDays(1))
    }

    /** Pager page -> day (0 = the state's today). */
    fun showPage(page: Int) = showDate(_state.value.today.minusDays(page.toLong()))

    fun nextDay() = showDate(_state.value.date.plusDays(1))
    fun goToToday() = showDate(clock.today())

    private fun load(refresh: Boolean, debounce: Boolean = !refresh) {
        loadJob?.cancel()
        neighboursJob?.cancel()
        latestActivityJob?.cancel()
        val date = _state.value.date
        loading = date
        asked = null
        _state.update {
            // A shown model is refreshed behind the wavy bar only when it needs it; a fresh one
            // (a cached neighbour, a settled day) is re-read from the cache without an indicator.
            val stale = it.content.data != null && needsRefresh(date, it.updatedAtMillis)
            it.copy(
                today = clock.today(),
                content = it.content.copy(isRefreshing = refresh || stale, error = null),
                isUserRefresh = refresh,
            )
        }
        loadJob = viewModelScope.launch {
            _state.first { it.arrangement != null }
            // Show every card the cache has at once, before the debounce (also for a day that is
            // only partly in memory).
            if (!refresh && !complete(date)) peekInto(date)
            val shownBefore = parts[date].anyArrived
            // Debounce fast swipes: a page that is swiped past within 300 ms costs no requests.
            if (debounce) delay(settleMillis)
            asked = wanted
            val failures = parts.load(date, refresh) { part ->
                if (part == DayPart.Activities) onActivities(date, refresh)
            }
            val loaded = parts[date]
            // A pull or Retry reports what failed; an automatic refresh keeps the cached values
            // quietly (the attribution line shows how old they are), and a first load reports the
            // cards that failed without a cached value.
            val unreachable = repository.syncStatus.value.unreachableError(clock.nowMillis())
            val error = when {
                refresh -> failures.entries.firstOrNull { it.key !in TodayParts.SILENT }?.value
                    ?: unreachable

                shownBefore -> null

                else -> loaded.errors.firstOrNull()
            }
            loading = null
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
            if (date == clock.today()) stepsSync.onTodayLoaded(date, loaded)
            preloadNeighbours(date)
            // The focused day has loaded: prefetch its neighbours (architecture.md section 10).
            focus.report(PrefetchFocus.Day(date, calls))
        }
    }

    /**
     * True when every [wanted] part of [date] is in memory: nothing more to read from the cache.
     */
    private fun complete(date: LocalDate): Boolean = parts[date].allSettled

    /**
     * Builds the model of [date]'s parts off the main thread and shows it, unless newer parts
     * or joins arrived meanwhile (whoever brought them builds again). A day shown for the first
     * time while it still loads refreshes behind the wavy bar if what it shows is stale.
     */
    private suspend fun rebuild(date: LocalDate) {
        val built = parts[date]
        val with = joins
        if (!built.anyArrived) return
        val model = withContext(compute) {
            TodayModelBuilder.build(built, clock.zone, with, clock.nowMillis())
        }
        if (parts[date] !== built || joins !== with) return
        remember(date, model)
        val updatedAt = built.updatedAtMillis
        _state.update {
            if (it.date != date) {
                it
            } else {
                val first = it.content.data == null
                val refreshes = first && loading == date && repository.isStale(updatedAt, date)
                it.copy(
                    content = it.content.copy(
                        data = model,
                        isLoading = false,
                        isRefreshing = it.content.isRefreshing || refreshes,
                    ),
                    updatedAtMillis = updatedAt,
                )
            }
        }
    }

    /** Shows what the cache has of the parts of [date] that are not in memory; no requests. */
    private suspend fun peekInto(date: LocalDate) {
        if (parts.peek(date)) rebuild(date)
    }

    /** Keeps [model] of [date] in [recent]; updates the pager. */
    private fun remember(date: LocalDate, model: TodayModel) {
        recent[date] = model
        publishNeighbours()
    }

    /** Puts the models of the days next to the shown one into the state, for the pager. */
    private fun publishNeighbours() {
        _state.update { s ->
            val neighbours = recent.pick(listOf(s.date.minusDays(1), s.date.plusDays(1)))
            if (neighbours == s.neighbours) s else s.copy(neighbours = neighbours)
        }
    }

    /**
     * Reads the days next to [date] from the cache (no requests) when they are not in memory yet.
     */
    private fun preloadNeighbours(date: LocalDate) {
        neighboursJob?.cancel()
        neighboursJob = viewModelScope.launch {
            for (day in listOf(date.minusDays(1), date.plusDays(1))) {
                if (!day.isAfter(clock.today()) && !complete(day)) peekInto(day)
            }
        }
    }

    /**
     * Prefetch finished [date]: if it is the shown day or next to it, read it from the cache now.
     */
    private suspend fun onPrefetched(date: LocalDate) {
        val shown = _state.value.date
        if (complete(date) || date !in shown.minusDays(1)..shown.plusDays(1)) return
        peekInto(date)
    }

    /**
     * Today's activities part arrived: without an activity, the newest one of any day is looked
     * up for the "Latest activity" row (docs/ux-home.md section 5.2), beside the other parts.
     */
    private fun onActivities(date: LocalDate, refresh: Boolean) {
        val activities = parts[date].activities?.valueOrNull ?: return
        if (date == clock.today() && activities.isEmpty()) lookUpLatestActivity(date, refresh)
    }

    /** The screen is visible again: prefetch around the shown day if it is loaded. */
    fun onVisible() {
        focus.onVisible()
        val s = _state.value
        if (s.content.data != null && !s.content.isRefreshing) {
            focus.report(PrefetchFocus.Day(s.date, calls))
        }
    }

    /** The screen or the app went away: no prefetch from the background. */
    fun onHidden() = focus.onHidden()

    /**
     * The newest activity of any day (`activities/search`, `limit=1`) for today without
     * activities: the "Latest activity" row, and whether the account has any activity at all
     * ([DayDataState.NewUser]). A failure hides the row silently.
     */
    private fun lookUpLatestActivity(date: LocalDate, refresh: Boolean) {
        latestActivityJob?.cancel()
        latestActivityJob = viewModelScope.launch {
            val found = loadPart {
                repository.activities(start = 0, limit = 1, refresh = refresh)
            }.valueOrNull
            val latest = found?.firstOrNull()?.let { newest ->
                var row: LatestActivity
                // Again when the joins change while the day is read.
                do {
                    val with = joins
                    row = repository.latestActivity(newest, with)
                } while (joins !== with)
                row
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

    private companion object {
        /** Days kept in memory: the shown day, its two neighbours and a few seen before. */
        const val MAX_RECENT = 9
    }
}
