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
import java.time.LocalDate
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * What the Snapshot tab shows. [model] is null until the first paint; [error] is the first failed
 * part (a snackbar while cards are shown). [showWeight] is the app-wide setting, known before the
 * model, so the skeleton has a Weight card exactly when the real tab has one.
 */
data class SnapshotUiState(
    val window: SnapshotWindow = SnapshotWindow.MONTHS,
    val model: SnapshotModel? = null,
    val isLoading: Boolean = true,
    val isRefreshing: Boolean = false,
    val error: GarminException? = null,
    val showWeight: Boolean = true,
)

/**
 * The Snapshot tab (docs/ux-snapshot-tab.md §1): shows the cached first paint of the remembered
 * window at once (stale included), loads it from Garmin behind it, then back-fills the 12-point
 * charts one chunk at a time while the tab is visible (§D.6.5). The Weight card loads on its own
 * ([SnapshotRepository.weight], cache first too): its backwards search never holds up the other
 * cards, which show as soon as the first paint answers. Not date-scoped: no pages, no neighbours;
 * the prefetch focus stays with Today/Week/Month.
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
    private var data: SnapshotData? = null

    /** The window [data] was loaded for (a toggle mid-load must not draw the old data). */
    private var dataWindow: SnapshotWindow? = null
    private var loadJob: Job? = null

    /** The Weight card's own load and the window it belongs to. */
    private var weight: SnapshotWeight? = null
    private var weightWindow: SnapshotWindow? = null
    private var weightJob: Job? = null
    private var backfillJob: Job? = null

    /** Only a visible tab back-fills (§D.6.5); a hidden one keeps what it has. */
    private var visible = true

    init {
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
        _state.update {
            it.copy(
                window = window,
                isLoading = it.model == null || it.model.window != window,
                isRefreshing = refresh,
                error = null,
            )
        }
        // "Show weight" off hides the card everywhere: no weight request, no search.
        if (showWeight) loadWeight(window, refresh)
        loadJob = viewModelScope.launch {
            // Cache first: a window opened before shows its cards at once instead of a skeleton.
            if (!refresh && dataWindow != window) {
                snapshots.cachedFirstPaint(window)?.let { cached ->
                    data = cached
                    dataWindow = window
                    rebuild()
                    _state.update { it.copy(isLoading = false) }
                }
            }
            val loaded = snapshots.firstPaint(window, refresh)
            data = loaded
            dataWindow = window
            rebuild()
            val error = loaded.errors.firstOrNull()
            _state.update { it.copy(isLoading = false, isRefreshing = false, error = error) }
            startBackfill()
        }
    }

    /**
     * The Weight card of [window] on its own: its cached answer at once (a window not shown
     * before), then the repository's, each drawn when it arrives. A cached answer stays until the
     * new one replaces it, so the card never falls back to its skeleton.
     */
    private fun loadWeight(window: SnapshotWindow, refresh: Boolean) {
        weightJob?.cancel()
        if (weightWindow != window) {
            weight = null
            weightWindow = window
        }
        weightJob = viewModelScope.launch {
            if (!refresh && weight == null) {
                snapshots.cachedWeight(window)?.let {
                    weight = it
                    rebuild()
                }
            }
            weight = snapshots.weight(window, refresh)
            rebuild()
        }
    }

    private fun startBackfill() {
        val (window, showWeight) = settings ?: return
        val current = data?.takeIf { dataWindow == window } ?: return
        if (!visible || backfillJob?.isActive == true) return
        backfillJob = viewModelScope.launch {
            snapshots.backfill(window, current, constrained(), showWeight) { merged ->
                data = merged
                rebuild()
            }
        }
    }

    /** Metered network, Battery or Data Saver, offline: no back-fill, the charts show 90 days. */
    private fun constrained(): Boolean =
        conditions?.current()?.let { !it.allowed || it.metered } ?: false

    private suspend fun rebuild() {
        val (window, showWeight) = settings ?: return
        val current = data?.takeIf { dataWindow == window }
            ?.copy(weight = weight.takeIf { weightWindow == window })
            ?: return
        val span = when {
            window == SnapshotWindow.WEEKS -> ChartSpan.WEEKS_12
            constrained() -> ChartSpan.DAYS_90
            else -> ChartSpan.MONTHS_12
        }
        val model = withContext(compute) {
            SnapshotAggregation.build(window, current, clock(), span, showWeight)
        }
        _state.update { it.copy(window = window, model = model) }
    }
}
