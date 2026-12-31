// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.activities

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.saltboard.core.metric.ActivityGroup
import io.github.saltboard.core.metric.sessionRows
import io.github.saltboard.core.time.AppClock
import io.github.saltboard.core.time.SystemAppClock
import io.github.saltboard.data.activities.ActivityIndexStore
import io.github.saltboard.data.cache.CachePolicy
import io.github.saltboard.data.error.GarminException
import io.github.saltboard.data.model.ActivityListItem
import io.github.saltboard.data.repository.Fetched
import io.github.saltboard.data.repository.GarminLimits
import io.github.saltboard.data.repository.GarminRepository
import io.github.saltboard.data.repository.OutingRepository
import io.github.saltboard.data.repository.SessionEdits
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class ActivitiesUiState(
    /** The loaded activities that match [filter], as Garmin has them. */
    val items: List<ActivityListItem> = emptyList(),
    /** [items] as rows by month, joined sessions as one; a moment behind them. */
    val sections: List<MonthSection> = emptyList(),
    val isLoading: Boolean = true,
    val isRefreshing: Boolean = false,
    /**
     * The user asked for the refresh that runs (a pull, a tap on the attribution line, Retry): it
     * shows the pull-to-refresh indicator, any other the wavy bar.
     */
    val isUserRefresh: Boolean = false,
    val isLoadingMore: Boolean = false,
    val endReached: Boolean = false,
    val error: GarminException? = null,
    val filter: ActivityFilter = ActivityFilter(),
    /** The chips, filter options and totals from the local index; null until it exists. */
    val facets: ActivityFacets? = null,
    /** An automatic refresh (refresh-on-return) runs behind the list: the wavy bar, no spinner. */
    val revalidating: Boolean = false,
    /**
     * When the shown list was fetched, for the attribution line; null when it is final (a range of
     * settled days) or not loaded.
     */
    val updatedAtMillis: Long? = null,
    /** Garmin could not be reached on the last request. */
    val offline: Boolean = false,
)

/**
 * The Activities tab's last filter for the app session. Seeded once per process from the stored
 * filter ([restore], docs/ux-period-navigation.md 6) before the first screen is shown; a fixed
 * period chosen later is kept here for the session but not stored ([ActivityFilterPersistence]).
 */
object ActivityFilterMemory {
    @Volatile
    var last: ActivityFilter = ActivityFilter()

    /** True once [restore] has run in this process (cold start or after process death). */
    @Volatile
    var restored: Boolean = false
        private set

    /** Seeds [last] with the [stored] filter, once per process; later calls change nothing. */
    @Synchronized
    fun restore(stored: ActivityFilter) {
        if (restored) return
        last = stored
        restored = true
    }

    /** Forgets the filter (sign-out). */
    fun clear() {
        last = ActivityFilter()
    }
}

/**
 * Newest-first activity list with infinite scroll (`start`/`limit`, page 20), filtered by
 * [ActivityFilter]: the period's date range is sent to the search endpoint, types are matched on
 * the client. With a type filter, pages are fetched until a page's worth of matching rows has
 * arrived (at most [MAX_PAGES_PER_LOAD] requests per load), and a complete local index narrows the
 * range to the span of matching activities. The matching rows of each page show as it arrives, with
 * the loading footer below them while the later pages of the load continue ([showPartial]).
 *
 * The local type/year index ([ActivityIndexStore]) feeds the chips, the filter options and every
 * total; it is synced incrementally on open, on pull-to-refresh and when the screen comes back
 * after the list's 5-minute freshness.
 *
 * Refresh-on-return ([refreshIfStale]) follows the cache policy like Today: the loaded list
 * remembers when its live data was fetched; a list whose range ends today (or the open-ended list)
 * is checked again after 5 minutes, yesterday's after 30 minutes until noon, and a list of settled
 * days never.
 *
 * Joined sessions are one row, and sessions with a short break are offered to be joined
 * ([sessionRows]); the rows are built from the loaded activities on [compute], follow [outings],
 * and change neither the paging nor the counts.
 *
 * @param initialFilter the filter of a list pushed from Trends; null for the Activities tab, which
 *   starts with (and remembers) the last filter of the session.
 * @param storeFilter stores the tab's filter for the next launch; called for the tab only,
 *   never for a pushed list. What is stored is decided by [ActivityFilterPersistence].
 */
class ActivitiesViewModel(
    private val repository: GarminRepository,
    private val indexStore: ActivityIndexStore,
    private val outings: OutingRepository,
    initialFilter: ActivityFilter? = null,
    private val storeFilter: suspend (ActivityFilter) -> Unit = {},
    /** Today's date and now (a fake clock in tests). */
    private val clock: AppClock = SystemAppClock,
    /** Where the rows are built (the test dispatcher in tests). */
    private val compute: CoroutineDispatcher = Dispatchers.Default,
) : ViewModel() {
    /** Joining, keeping separate and undoing, with the message about it. */
    val sessionEdits = SessionEdits(outings, viewModelScope)

    private val remembers = initialFilter == null
    private val _state = MutableStateFlow(
        ActivitiesUiState(
            filter =
                initialFilter ?: ActivityFilterMemory.last,
        ),
    )
    val state: StateFlow<ActivitiesUiState> = _state.asStateFlow()

    /**
     * Every loaded activity of [loadedRange] (before the type filter); its size is the next page's
     * offset.
     */
    private var raw: List<ActivityListItem> = emptyList()

    /** The request the loaded pages belong to. */
    private var loadedRange: RequestRange? = null

    /** After a pull-to-refresh, later pages bypass the cache too: offsets may have shifted. */
    private var bypassCache = false
    private var pageJob: Job? = null
    private var indexJob: Job? = null

    /** When the index was last synced on return (epoch millis); it follows the list's 5 minutes. */
    private var lastCheckMillis = 0L

    /** Fetch time of the loaded list's live data (null = final), for [refreshIfStale]. */
    private var listUpdatedAt: Long? = null

    /** Fetch time of the loaded list's responses, final or not (the open-ended list has no day). */
    private var listFetchedAt: Long? = null

    init {
        viewModelScope.launch {
            repository.syncStatus.collect { status ->
                _state.update { it.copy(offline = status.offline) }
            }
        }
        viewModelScope.launch { followFacets() }
        viewModelScope.launch { followRows() }
        viewModelScope.launch {
            // The cached index first, so a type filter can narrow the very first request.
            indexStore.load()
            loadFirstPage(refresh = false)
            syncIndex(refresh = false)
        }
    }

    /**
     * Counts and adds up again when the index or the filter changes, on [compute]: a tap on a chip
     * selects it at once, and its totals follow.
     */
    private suspend fun followFacets() {
        val filters = _state.map { it.filter }.distinctUntilChanged()
        combine(indexStore.index, filters) { index, filter -> index to filter }
            .collectLatest { (index, filter) ->
                val today = clock.today()
                val facets = index?.let {
                    withContext(compute) { buildFacets(it.entries, it.complete, filter, today) }
                }
                _state.update { it.copy(facets = facets) }
            }
    }

    /** What the rows are made of. */
    private data class RowInput(
        val items: List<ActivityListItem>,
        val known: List<ActivityListItem>,
        val complete: Boolean,
    )

    /** Builds the rows again when the loaded activities, the filter or the joins change. */
    private suspend fun followRows() {
        val inputs = _state.map { RowInput(it.items, raw, it.endReached) }.distinctUntilChanged()
        combine(inputs, outings.outings) { input, joins -> input to joins }
            .collectLatest { (input, joins) ->
                val sections = withContext(compute) {
                    groupByMonth(sessionRows(input.items, input.known, joins, input.complete))
                }
                _state.update { it.copy(sections = sections) }
            }
    }

    /** Pull-to-refresh: the list and the index, bypassing the cache. */
    fun refresh() {
        loadFirstPage(refresh = true)
        syncIndex(refresh = true)
    }

    /**
     * Smart auto-refresh (screen visible again): retries a failed first load; syncs the index after
     * the list's freshness ([CachePolicy.LIST_MAX_AGE_MILLIS]); adds new activities at the top,
     * without losing the scroll position, when the loaded list is stale by the cache policy
     * ([listIsStale]).
     */
    fun refreshIfStale() {
        val current = _state.value
        if (current.isLoading || current.isRefreshing || current.revalidating) return
        if (current.items.isEmpty() && current.error != null) {
            loadFirstPage(refresh = false) // retry a failed first load quietly
            return
        }
        if (clock.nowMillis() - lastCheckMillis >= CachePolicy.LIST_MAX_AGE_MILLIS) {
            lastCheckMillis = clock.nowMillis()
            syncIndex(refresh = false)
        }
        if (listIsStale()) topUp()
    }

    /**
     * True when the loaded list may miss new activities: its range ends on a live day and its data
     * is older than the cache policy allows, or (no range) it is older than
     * [CachePolicy.LIST_MAX_AGE_MILLIS].
     */
    private fun listIsStale(): Boolean {
        val request = loadedRange as? RequestRange.Range ?: return false
        val range = request.range
            ?: return clock.nowMillis() - (listFetchedAt ?: 0L) > CachePolicy.LIST_MAX_AGE_MILLIS
        return repository.isStale(listUpdatedAt, range.endInclusive)
    }

    private fun remember(fetched: Fetched<*>) {
        listUpdatedAt = fetched.updatedAtMillis
        listFetchedAt = fetched.fetchedAtMillis ?: clock.nowMillis()
        val openEnded = (loadedRange as? RequestRange.Range)?.range == null
        val updatedAt = if (openEnded) listFetchedAt else listUpdatedAt
        _state.update { it.copy(updatedAtMillis = updatedAt) }
    }

    // ---------------------------------------------------------------- filter

    /** [group] alone, or every sport: for null, and for the sport that is shown already. */
    fun showSport(group: ActivityGroup?) {
        val all = _state.value.filter.withoutTypes()
        val alone = all.copy(groups = setOfNotNull(group))
        setFilter(if (_state.value.filter == alone) all else alone)
    }
    fun toggleGroup(group: ActivityGroup) = setFilter(_state.value.filter.toggleGroup(group))
    fun toggleType(type: String) = setFilter(_state.value.filter.toggleType(type))
    fun clearTypes() = setFilter(_state.value.filter.withoutTypes())
    fun setPeriod(period: ActivityPeriod?) = setFilter(_state.value.filter.withPeriod(period))
    fun clearAll() = setFilter(ActivityFilter())

    private fun setFilter(filter: ActivityFilter) {
        if (filter == _state.value.filter) return
        if (remembers) {
            ActivityFilterMemory.last = filter
            viewModelScope.launch { storeFilter(filter) }
        }
        val today = clock.today()
        // Show what the loaded rows already allow at once; the reload below completes it.
        _state.update {
            it.copy(
                filter = filter,
                items = filter.apply(raw, today),
            )
        }
        loadFirstPage(refresh = false)
    }

    private fun currentRequest(filter: ActivityFilter): RequestRange {
        val index = indexStore.index.value
        return requestRange(filter, index?.entries, index?.complete == true, clock.today())
    }

    // ---------------------------------------------------------------- index

    private fun syncIndex(refresh: Boolean) {
        if (indexJob?.isActive == true && !refresh) return
        indexJob?.cancel()
        indexJob = viewModelScope.launch {
            try {
                indexStore.sync(refresh)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // The list reports its own errors; a lost login reaches SessionManager through the
                // executor.
                return@launch
            }
            // A newly complete or updated index can narrow the request, prove that nothing matches,
            // or hold a new activity of a sport that was over. A first load under way took its
            // range from the index as it was, so it is compared once that load shows something.
            val current = _state.first { !it.isLoading }
            if (currentRequest(current.filter) != loadedRange) {
                // In place of the load of a pull it is still what the user waits for.
                loadFirstPage(refresh = false, isUserRefresh = current.isUserRefresh)
            }
        }
    }

    // ---------------------------------------------------------------- paging

    private fun loadFirstPage(refresh: Boolean, isUserRefresh: Boolean = refresh) {
        _state.update {
            it.copy(
                isRefreshing = it.items.isNotEmpty(),
                isUserRefresh = isUserRefresh,
                isLoading = it.items.isEmpty(),
                isLoadingMore = false,
                error = null,
            )
        }
        bypassCache = refresh
        if (refresh) lastCheckMillis = clock.nowMillis()
        pageJob?.cancel()
        pageJob = viewModelScope.launch {
            try {
                val filter = _state.value.filter
                val request = currentRequest(filter)
                if (request !is RequestRange.Range) {
                    // The complete index has no matching activity: no request needed.
                    raw = emptyList()
                    loadedRange = request
                    _state.update { it.loaded(emptyList(), end = true) }
                    return@launch
                }
                val fetched = repository.withDataAge {
                    loadPages(emptyList(), filter, request, refresh) { showPartial(it, request) }
                }
                val (loaded, end) = fetched.value
                raw = loaded
                loadedRange = request
                remember(fetched)
                if (!refresh && lastCheckMillis == 0L) lastCheckMillis = clock.nowMillis()
                _state.update { it.loaded(it.filter.apply(loaded, clock.today()), end) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: GarminException) {
                handle(e)
            } catch (e: Exception) {
                handle(GarminException.Unexpected(e))
            }
        }
    }

    /** The state once the first page has loaded; [end]: no page follows [items]. */
    private fun ActivitiesUiState.loaded(items: List<ActivityListItem>, end: Boolean) = copy(
        items = items,
        isLoading = false,
        isRefreshing = false,
        isUserRefresh = false,
        isLoadingMore = false,
        endReached = end,
        error = null,
    )

    /** Call when the list nears its end. */
    fun loadMore() {
        val current = _state.value
        val request = loadedRange as? RequestRange.Range ?: return
        if (current.isLoading || current.isRefreshing || current.isLoadingMore ||
            current.endReached
        ) {
            return
        }
        _state.update { it.copy(isLoadingMore = true) }
        pageJob = viewModelScope.launch {
            try {
                val (loaded, end) = loadPages(raw, current.filter, request, bypassCache) {
                    showPartial(it, request)
                }
                raw = loaded
                _state.update {
                    it.copy(
                        items = it.filter.apply(loaded, clock.today()),
                        isLoadingMore = false,
                        endReached = end,
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: GarminException) {
                handle(e)
            } catch (e: Exception) {
                handle(GarminException.Unexpected(e))
            }
        }
    }

    /**
     * New activities at the top of the loaded list (first page again, through the cache), keeping
     * the rest.
     */
    private fun topUp() {
        val request = loadedRange as? RequestRange.Range ?: return
        if (pageJob?.isActive == true) return
        _state.update { it.copy(revalidating = true) }
        pageJob = viewModelScope.launch {
            try {
                val fetched = repository.withDataAge {
                    repository.activities(
                        start = 0,
                        limit = GarminLimits.ACTIVITY_PAGE,
                        range = request.range,
                    )
                }
                val first = fetched.value
                remember(fetched)
                val firstIds = first.mapTo(HashSet()) { it.activityId }
                val merged = first + raw.filter { it.activityId !in firstIds }
                if (merged != raw) {
                    raw = merged
                    _state.update { it.copy(items = it.filter.apply(merged, clock.today())) }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // A failed background check keeps the list as it is (a lost login goes to
                // SessionManager through the executor).
            } finally {
                _state.update { it.copy(revalidating = false) }
            }
        }
    }

    /**
     * Fetches pages after [before] until enough rows match [filter], the end is reached or the
     * cap is hit. [onPartial] gets every loaded activity after each page that another page of the
     * same load follows.
     */
    private suspend fun loadPages(
        before: List<ActivityListItem>,
        filter: ActivityFilter,
        request: RequestRange.Range,
        refresh: Boolean,
        onPartial: (List<ActivityListItem>) -> Unit,
    ): Pair<List<ActivityListItem>, Boolean> {
        val today = clock.today()
        val wanted = filter.apply(before, today).size + GarminLimits.ACTIVITY_PAGE
        var all = before
        var pages = 0
        while (true) {
            val page = repository.activities(
                start = all.size,
                limit = GarminLimits.ACTIVITY_PAGE,
                range = request.range,
                refresh = refresh,
            )
            all = (all + page).distinctBy { it.activityId }
            val end = page.size < GarminLimits.ACTIVITY_PAGE
            pages++
            if (end || !filter.hasTypes || pages >= MAX_PAGES_PER_LOAD) return all to end
            if (filter.apply(all, today).size >= wanted) return all to end
            onPartial(all)
        }
    }

    /**
     * Shows the rows of [loaded] that match the filter while a filtered load fetches its later
     * pages, with the loading footer below them, and keeps [loaded] as the list's pages: a failure
     * or a 429 on a later page keeps them, and the next [loadMore] continues after them instead of
     * fetching them again. Nothing changes while no row matches yet (the skeleton stays) or while
     * fewer rows match than are shown (a reload behind the rows of a refresh or a new filter never
     * shrinks the list; a next page only adds rows).
     */
    private fun showPartial(loaded: List<ActivityListItem>, request: RequestRange.Range) {
        val current = _state.value
        val items = current.filter.apply(loaded, clock.today())
        if (items.isEmpty() || items.size < current.items.size) return
        raw = loaded
        loadedRange = request
        _state.update {
            it.copy(
                items = items,
                isLoading = false,
                isLoadingMore = true,
                endReached = false,
            )
        }
    }

    private fun handle(e: GarminException) {
        // A lost login: the executor told SessionManager, which signs out and shows Login.
        if (e.requiresLogin) return
        _state.update {
            it.copy(
                isLoading = false,
                isRefreshing = false,
                isUserRefresh = false,
                isLoadingMore = false,
                error = e,
            )
        }
    }

    private companion object {
        const val MAX_PAGES_PER_LOAD = 10
    }
}
