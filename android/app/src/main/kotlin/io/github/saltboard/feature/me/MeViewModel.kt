// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.me

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.saltboard.core.metric.Vo2Blocks
import io.github.saltboard.core.time.AppClock
import io.github.saltboard.data.activities.ActivityIndex
import io.github.saltboard.data.error.GarminException
import io.github.saltboard.data.prefs.Vo2HistoryDepth
import io.github.saltboard.data.repository.GarminRepository
import io.github.saltboard.data.repository.PrefetchFocus
import io.github.saltboard.data.repository.PrefetchFocusReporter
import io.github.saltboard.data.repository.PrefetchFocusSink
import io.github.saltboard.data.repository.PrefetchItem
import java.time.LocalDate
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Job
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * State of Me: the cards and how fresh they are.
 *
 * @property isRefreshing shown data is being read again; by the user's pull if [isUserRefresh].
 * @property error why the last refresh failed, or why nothing could be loaded at all.
 * @property updatedAtMillis when the live data on screen was fetched; null when it is final.
 */
@Immutable
data class MeUiState(
    val today: LocalDate,
    val model: MeModel = MeModel(),
    val isRefreshing: Boolean = false,
    val isUserRefresh: Boolean = false,
    val error: GarminException? = null,
    val offline: Boolean = false,
    val updatedAtMillis: Long? = null,
    val rateLimitedUntilMillis: Long = 0,
)

/**
 * What the phone knows of the years before without a request: how far back VO2max was read
 * ([vo2Depth]) and the activity index as it lies on the phone ([activities]), never synced from
 * here.
 */
class MePast(val vo2Depth: Vo2HistoryDepth, val activities: suspend () -> ActivityIndex?)

/**
 * Me: how the person is doing over the years (docs/ux-me.md). Loads only when the tab is opened,
 * each card on its own (android/docs/architecture.md section 3 "Per-card loading"): what the cache
 * has at once, then what is stale or missing. Once an estimate is there, prefetch reads the usual
 * VO2max years behind it ([PrefetchFocus.Vo2Years]), one after the other up to the first estimate,
 * and the chart grows once, when they are complete.
 *
 * @param past what the phone knows of the years before.
 */
class MeViewModel(
    private val repository: GarminRepository,
    private val past: MePast,
    private val clock: AppClock,
    prefetcher: PrefetchFocusSink?,
    private val compute: CoroutineDispatcher,
    showWeight: Flow<Boolean>,
) : ViewModel() {
    private val _state = MutableStateFlow(MeUiState(clock.today()))
    val state: StateFlow<MeUiState> = _state.asStateFlow()

    private val loader = MeLoader(repository, past.vo2Depth, clock)

    /** The one copy that every arrival goes into, on the main dispatcher. */
    private var parts = MeParts(clock.today())

    /** The "Show weight" setting; false until it is read, so nothing is asked for in vain. */
    private var weightShown = false
    private var loadJob: Job? = null
    private var weightJob: Job? = null
    private val focus = PrefetchFocusReporter(prefetcher)

    init {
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
            showWeight.collect { shown ->
                weightShown = shown
                weightJob?.cancel()
                // Neither a hidden value nor its failure may count for the page's state.
                if (!shown) parts = parts.withoutWeighIn()
                rebuild()
                if (shown) loadWeight(refresh = false)
            }
        }
        if (prefetcher != null) {
            viewModelScope.launch {
                prefetcher.completed.collect { if (it is PrefetchItem.Vo2Years) onYearRead(it) }
            }
        }
        load(refresh = false)
    }

    fun refresh() = load(refresh = true)

    /** The tab is shown again: reads what is stale, failed, or of an earlier day. */
    fun refreshIfStale() {
        if (loadJob?.isActive == true) return
        val stale = parts.today != clock.today() ||
            repository.isStale(parts.updatedAtMillis, parts.today) || parts.errors.isNotEmpty()
        if (stale) load(refresh = false)
    }

    fun onVisible() {
        focus.onVisible()
        viewModelScope.launch {
            // The Activities tab may have read the index since.
            val index = past.activities()
            if (index != parts.activities) arrive { it.copy(activities = index) }
        }
        if (loadJob?.isActive != true) reportFocus()
    }

    /** The screen or the app went away: no prefetch from the background. */
    fun onHidden() = focus.onHidden()

    private fun load(refresh: Boolean) {
        loadJob?.cancel()
        val today = clock.today()
        parts = parts.copy(today = today)
        _state.update {
            it.copy(
                today = today,
                isRefreshing = refresh || isShownStale(today),
                isUserRefresh = refresh,
                error = null,
            )
        }
        val failures = mutableListOf<GarminException>()
        if (weightShown) loadWeight(refresh, failures)
        loadJob = viewModelScope.launch {
            if (!refresh) peek(MeRequests.always, today)
            val shownBefore = parts.anyLoaded
            // What the cache answered can be old: the wavy bar runs until it has been read again.
            if (!refresh && isShownStale(today)) _state.update { it.copy(isRefreshing = true) }
            coroutineScope {
                for (request in MeRequests.always) {
                    launch { request.fetch(today, refresh)?.let { failures += it } }
                }
            }
            weightJob?.join()
            // The session is over and Login replaces the screen: nothing to report.
            if (failures.any { it.requiresLogin }) return@launch
            val error = when {
                refresh -> failures.firstOrNull() ?: unreachable()
                shownBefore -> null
                else -> parts.errors.firstOrNull()
            }
            _state.update {
                it.copy(isRefreshing = false, isUserRefresh = false, error = error)
            }
            reportFocus()
        }
    }

    /** Why a pull was answered from the cache; null when it was not. */
    private fun unreachable(): GarminException? =
        repository.syncStatus.value.unreachableError(clock.nowMillis())

    private fun isShownStale(today: LocalDate): Boolean =
        parts.anyLoaded && repository.isStale(parts.updatedAtMillis, today)

    /** Loads this part and shows it; returns why it failed. */
    private suspend fun MeRequest<*>.fetch(today: LocalDate, refresh: Boolean): GarminException? {
        val arrived = load(repository, loader, today, refresh)
        if (arrived.error?.requiresLogin != true) arrive(arrived::into)
        return arrived.error
    }

    /** Shows the parts of [requests] that are not on hand but in the cache, each on its own. */
    private suspend fun peek(requests: List<MeRequest<*>>, today: LocalDate) {
        coroutineScope {
            for (request in requests.filterNot { it.isIn(parts) }) {
                launch { request.peek(repository, loader, today)?.let { arrive(it::into) } }
            }
        }
    }

    /** The weight has a job of its own, which ends when the setting is turned off. */
    private fun loadWeight(
        refresh: Boolean,
        failures: MutableList<GarminException> = mutableListOf(),
    ) {
        weightJob?.cancel()
        val today = clock.today()
        weightJob = viewModelScope.launch {
            if (!refresh) peek(listOf(MeRequests.weighIn), today)
            MeRequests.weighIn.fetch(today, refresh)?.let { failures += it }
        }
    }

    /**
     * Prefetch has read a [year]: it is in the cache now. The next one follows, or the chart takes
     * them all. A block that left no answer in the cache ends it: asked again at once it would be
     * asked for ever.
     */
    private suspend fun onYearRead(year: PrefetchItem.Vo2Years) {
        val years = MeRequests.vo2.peek(repository, loader, parts.today) ?: return
        val next = years.into(parts).missingYears()
            ?.takeIf { !it.readFrom.isAfter(year.blocks.last().start) }
        if (next != null) focus.report(next) else arrive(years::into)
    }

    private fun reportFocus() {
        parts.missingYears()?.let { focus.report(it) }
    }

    /**
     * The usual years that these parts do not have yet: null without an estimate, as a watch may
     * never make one, and once a year without any lies before the first.
     */
    private fun MeParts.missingYears(): PrefetchFocus.Vo2Years? {
        val read = vo2?.valueOrNull ?: return null
        val first = read.firstEstimate ?: return null
        val missing = read.readFrom.isAfter(Vo2Blocks.usualStart(today)) && !read.isFirstEver(first)
        return if (missing) PrefetchFocus.Vo2Years(read.readFrom) else null
    }

    /** Changes the parts and shows them. */
    private suspend fun arrive(change: (MeParts) -> MeParts) {
        parts = change(parts)
        rebuild()
    }

    /**
     * Builds the cards off the main thread, unless newer parts arrived meanwhile: whoever brought
     * them builds again.
     */
    private suspend fun rebuild() {
        val built = parts
        val shown = weightShown
        val model = withContext(compute) { MeModelBuilder.build(built, shown) }
        if (parts !== built || weightShown != shown) return
        _state.update { it.copy(model = model, updatedAtMillis = built.updatedAtMillis) }
    }
}
