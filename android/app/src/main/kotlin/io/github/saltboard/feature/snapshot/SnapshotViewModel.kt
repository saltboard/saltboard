// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.snapshot

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.saltboard.core.time.SnapshotWindow
import io.github.saltboard.data.network.GarminException
import io.github.saltboard.data.prefetch.PrefetchConditions
import io.github.saltboard.data.repository.SnapshotData
import io.github.saltboard.data.repository.SnapshotRepository
import io.github.saltboard.data.repository.SnapshotWeight
import io.github.saltboard.data.repository.orShown
import java.time.LocalDate
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * What the Snapshot tab shows. [model] is null until the remembered window is known (every card's
 * skeleton); each card in it has its own loading state. [error] is the first failed part with
 * nothing to show for it (a snackbar while cards are shown; on a pull-to-refresh any failed part).
 * [showWeight] is the app-wide setting, known before the model, so the skeleton has a Weight card
 * exactly when the real tab has one.
 */
data class SnapshotUiState(
    val window: SnapshotWindow = SnapshotWindow.MONTHS,
    val model: SnapshotModel? = null,
    val isRefreshing: Boolean = false,
    val error: GarminException? = null,
    val showWeight: Boolean = true,
)

/**
 * The Snapshot tab (docs/ux-snapshot-tab.md §1), card by card (android/docs/architecture.md §3
 * "Per-card loading"): Fitness, Sleep, Recovery and Weight each load on their own and are drawn as
 * soon as their own sources answer, so a slow source holds only its card. A window not shown yet
 * first draws every cached card (stale included, also after process death: the cache is on disk)
 * in one step, and only the others show their skeleton; then each card refreshes behind what is
 * shown, and a failed part keeps the value already shown. Once the Fitness, Sleep and Recovery
 * loads have finished, the 12-point charts are back-filled one request at a time while the tab is
 * visible (§D.6.5), each source updating its card. Not date-scoped: no pages, no neighbours; the
 * prefetch focus stays with Today/Week/Month.
 *
 * @param windowFlow the remembered window (`snapshot_window`); [saveWindow] stores the toggle.
 * @param showWeight the app-wide "Show weight" setting.
 * @param conditions network and battery state: a constrained device gets no back-fill.
 */
class SnapshotViewModel(
    private val snapshots: SnapshotRepository,
    windowFlow: Flow<SnapshotWindow>,
    showWeight: Flow<Boolean>,
    private val saveWindow: suspend (SnapshotWindow) -> Unit,
    private val conditions: PrefetchConditions? = null,
    private val clock: () -> LocalDate = { LocalDate.now() },
    /** Where the model is built (the test dispatcher in tests). */
    private val compute: CoroutineDispatcher = Dispatchers.Default,
) : ViewModel() {
    private val _state = MutableStateFlow(SnapshotUiState())
    val state: StateFlow<SnapshotUiState> = _state.asStateFlow()

    private var settings: Pair<SnapshotWindow, Boolean>? = null

    /** The cards of [dataWindow]; a card is null in it while its first load runs. */
    private var data = SnapshotData()

    /** The window [data] belongs to (a toggle mid-load must not draw the old window's cards). */
    private var dataWindow: SnapshotWindow? = null

    /** The Fitness, Sleep and Recovery loads of [dataWindow] have finished: back-fill may run. */
    private var cardsLoaded = false
    private var loadJob: Job? = null

    /** The Weight card's own load and the window it belongs to. */
    private var weight: SnapshotWeight? = null
    private var weightWindow: SnapshotWindow? = null
    private var weightJob: Job? = null
    private var backfillJob: Job? = null

    /** The inline Retry of each card, one at a time; a new load replaces them. */
    private val retryJobs = mutableMapOf<SnapshotCardKind, Job>()

    /** Only a visible tab back-fills (§D.6.5); a hidden one keeps what it has. */
    private var visible = true

    /** What the model is built from; a newer input cancels the build of an older one. */
    private val inputs = MutableStateFlow<ModelInputs?>(null)

    private data class ModelInputs(
        val window: SnapshotWindow,
        val showWeight: Boolean,
        val data: SnapshotData,
        val span: ChartSpan,
    )

    init {
        viewModelScope.launch {
            inputs.filterNotNull().collectLatest { input ->
                val model = withContext(compute) {
                    SnapshotAggregation.build(
                        input.window,
                        input.data,
                        clock(),
                        input.span,
                        input.showWeight,
                    )
                }
                _state.update { it.copy(model = model) }
            }
        }
        viewModelScope.launch {
            combine(windowFlow, showWeight) { w, s -> w to s }
                .distinctUntilChanged()
                .collect { next ->
                    val windowChanged = settings?.first != next.first
                    val weightShown = next.second && settings?.second == false
                    settings = next
                    _state.update { it.copy(showWeight = next.second) }
                    when {
                        windowChanged -> load(refresh = false)

                        // "Show weight" turned on: the Weight card loads now and the back-fill
                        // runs again for its chart (the other sources come from the cache).
                        weightShown -> {
                            loadWeight(next.first, refresh = false)
                            backfillJob?.cancel()
                            startBackfill()
                            rebuild()
                        }

                        else -> {
                            // Turned off: a hidden card costs no request.
                            if (!next.second) weightJob?.cancel()
                            rebuild()
                        }
                    }
                }
        }
    }

    /** The user picked a window on the toggle: remembered, every card changes at once. */
    fun selectWindow(window: SnapshotWindow) {
        if (window == settings?.first) return
        _state.update { it.copy(window = window) }
        viewModelScope.launch { saveWindow(window) }
    }

    /** Pull-to-refresh: the current chunks only (settled ones come from the cache). */
    fun refresh() = load(refresh = true)

    /**
     * The inline Retry of a [card] whose load failed with nothing cached: reloads only that card
     * (its skeleton meanwhile); the others stay as they are.
     */
    fun retry(card: SnapshotCardKind) {
        val (window, showWeight) = settings ?: return
        if (dataWindow != window) return
        if (card == SnapshotCardKind.WEIGHT) {
            if (!showWeight) return
            weight = null
            rebuild()
            loadWeight(window, refresh = false, peek = false)
            return
        }
        data = when (card) {
            SnapshotCardKind.FITNESS -> data.copy(fitness = null)
            SnapshotCardKind.SLEEP -> data.copy(sleep = null)
            else -> data.copy(recovery = null)
        }
        rebuild()
        retryJobs.remove(card)?.cancel()
        val job = viewModelScope.launch { loadCard(card, window, refresh = false) }
        retryJobs[card] = job
        job.invokeOnCompletion { if (retryJobs[card] === job) retryJobs.remove(card) }
    }

    fun onVisible() {
        visible = true
        startBackfill()
    }

    fun onHidden() {
        visible = false
        backfillJob?.cancel()
    }

    private fun load(refresh: Boolean) {
        val (window, showWeight) = settings ?: return
        loadJob?.cancel()
        backfillJob?.cancel()
        val retries = retryJobs.values.toList()
        retryJobs.clear()
        retries.forEach { it.cancel() }
        cardsLoaded = false
        _state.update { it.copy(window = window, isRefreshing = refresh, error = null) }
        loadJob = viewModelScope.launch {
            val peeked = dataWindow != window
            if (peeked) showCached(window, showWeight)
            // "Show weight" off hides the card everywhere: no weight request, no search.
            if (showWeight) loadWeight(window, refresh, peek = !peeked)
            val errors = coroutineScope {
                val cards = listOf(
                    SnapshotCardKind.FITNESS,
                    SnapshotCardKind.SLEEP,
                    SnapshotCardKind.RECOVERY,
                )
                cards.map { async { loadCard(it, window, refresh) } }.awaitAll().flatten()
            }
            cardsLoaded = true
            // A pull-to-refresh reports a failure (the Weight card's may be reported already).
            _state.update {
                it.copy(isRefreshing = false, error = it.error ?: errors.firstOrNull())
            }
            startBackfill()
        }
    }

    /**
     * A window not shown yet: every card's cache-only peek at once, drawn in one step, so a cached
     * card never flashes its skeleton and only the cards with nothing cached show theirs.
     */
    private suspend fun showCached(window: SnapshotWindow, showWeight: Boolean) = coroutineScope {
        val fitness = async { snapshots.cachedFitness(window) }
        val sleep = async { snapshots.cachedSleep(window) }
        val recovery = async { snapshots.cachedRecovery(window) }
        val cachedWeight = async { if (showWeight) snapshots.cachedWeight(window) else null }
        data = SnapshotData(fitness.await(), sleep.await(), recovery.await())
        dataWindow = window
        weightJob?.cancel()
        weight = cachedWeight.await()
        weightWindow = window
        rebuild()
    }

    /**
     * The Fitness, Sleep or Recovery [card] of [window], drawn as soon as its own sources answer; a
     * failed part keeps the value shown, and with nothing shown the card shows its own failure.
     * An answer for a window no longer shown is dropped. Returns the errors to report: every
     * failed part on a pull-to-refresh, none on an automatic load (the card shows them).
     */
    private suspend fun loadCard(
        card: SnapshotCardKind,
        window: SnapshotWindow,
        refresh: Boolean,
    ): List<GarminException> {
        val errors = when (card) {
            SnapshotCardKind.FITNESS -> {
                val loaded = snapshots.fitness(window, refresh)
                if (dataWindow != window) return emptyList()
                data = data.copy(fitness = loaded.keeping(data.fitness))
                loaded.errors
            }

            SnapshotCardKind.SLEEP -> {
                val loaded = snapshots.sleep(window, refresh)
                if (dataWindow != window) return emptyList()
                data = data.copy(sleep = loaded.orShown(data.sleep))
                listOfNotNull(loaded.errorOrNull)
            }

            else -> {
                val loaded = snapshots.recovery(window, refresh)
                if (dataWindow != window) return emptyList()
                data = data.copy(recovery = loaded.keeping(data.recovery))
                loaded.errors
            }
        }
        rebuild()
        return if (refresh) errors else emptyList()
    }

    /**
     * The Weight card of [window] on its own: with [peek], its cached answer at once (when it has
     * none yet), then the repository's, each drawn when it arrives. A failed load keeps the card
     * shown, so it never falls back to its skeleton or to "couldn't load" over a cached weigh-in;
     * a pull-to-refresh reports the failure.
     */
    private fun loadWeight(window: SnapshotWindow, refresh: Boolean, peek: Boolean = true) {
        weightJob?.cancel()
        if (weightWindow != window) {
            weight = null
            weightWindow = window
        }
        weightJob = viewModelScope.launch {
            if (peek && !refresh && weight == null) {
                snapshots.cachedWeight(window)?.let {
                    weight = it
                    rebuild()
                }
            }
            val loaded = snapshots.weight(window, refresh)
            if (weightWindow != window) return@launch
            val error = loaded.error
            if (refresh && error != null) _state.update { it.copy(error = it.error ?: error) }
            weight = loaded.keeping(weight)
            rebuild()
        }
    }

    private fun startBackfill() {
        val (window, showWeight) = settings ?: return
        if (!visible || !cardsLoaded || dataWindow != window) return
        if (backfillJob?.isActive == true) return
        backfillJob = viewModelScope.launch {
            snapshots.backfill(window, constrained(), showWeight) { older ->
                data = data.copy(history = data.history + older)
                rebuild()
            }
        }
    }

    /** Metered network, Battery or Data Saver, offline: no back-fill, the charts show 90 days. */
    private fun constrained(): Boolean =
        conditions?.current()?.let { !it.allowed || it.metered } ?: false

    /** Builds the model of the current window again (off the main thread, latest inputs only). */
    private fun rebuild() {
        val (window, showWeight) = settings ?: return
        if (dataWindow != window) return
        val span = when {
            window == SnapshotWindow.WEEKS -> ChartSpan.WEEKS_12
            constrained() -> ChartSpan.DAYS_90
            else -> ChartSpan.MONTHS_12
        }
        val current = data.copy(weight = weight.takeIf { weightWindow == window })
        inputs.value = ModelInputs(window, showWeight, current, span)
    }
}
