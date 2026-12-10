// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.activitydetail

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.saltboard.core.time.DateRange
import io.github.saltboard.core.ui.UiState
import io.github.saltboard.core.units.UnitSystem
import io.github.saltboard.data.fit.ActivityRuns
import io.github.saltboard.data.fit.ActivityRunsStore
import io.github.saltboard.data.fit.FitFileResult
import io.github.saltboard.data.model.Activity
import io.github.saltboard.data.model.ActivityDetails
import io.github.saltboard.data.network.GarminException
import io.github.saltboard.data.repository.GarminRepository
import io.github.saltboard.data.repository.loadPart
import java.time.LocalDate
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * Summary (stats) + details (track, metric series) + that day's sessions + runs and device from the
 * FIT file. Details, sessions and runs may fail alone: the stats still show. [fit] says where the
 * FIT file stands, so missing runs/laps are explained ([fitNotice]) instead of silently absent.
 */
data class ActivityDetailData(
    val activity: Activity,
    val details: ActivityDetails?,
    val sessions: SessionCount? = null,
    val runs: ActivityRuns? = null,
    val fit: FitExtrasState = FitExtrasState.Loading,
    /** Units of [ui] (docs/ux-units.md): the VM swaps them in when the setting changes. */
    val units: UnitSystem = UnitSystem.Metric,
) {
    val ui: ActivityDetailUi by lazy {
        buildActivityDetailUi(activity, details, sessions, runs, units)
    }

    /**
     * What to show instead of the FIT sections; null = nothing (loading, loaded, another maker's
     * device).
     */
    val fitNotice: FitNotice? by lazy {
        FitNotice.of(fit, activity.typeKey, ui.notFromGarminDevice)
    }
}

/**
 * Loads one activity. Refresh-on-return (android/docs/architecture.md section 3, "Smart
 * auto-refresh"): [refreshIfStale] runs whenever the screen is shown again and, behind the content
 * (no spinner over it), retries a failed first load or FIT download and reloads an activity whose
 * day is still live (today, or yesterday before noon) once its data is older than the cache policy
 * allows. An activity of a settled day is final and never reloaded on its own.
 */
class ActivityDetailViewModel(
    private val activityId: Long,
    private val repository: GarminRepository,
    private val runsStore: ActivityRunsStore? = null,
    private val nowMillis: () -> Long = System::currentTimeMillis,
    /** The units setting; every change rebuilds the shown stats without reloading anything. */
    unitSystem: Flow<UnitSystem> = flowOf(UnitSystem.Metric),
) : ViewModel() {
    private val _state = MutableStateFlow(UiState<ActivityDetailData>(isLoading = true))
    val state: StateFlow<UiState<ActivityDetailData>> = _state.asStateFlow()

    private val _revalidating = MutableStateFlow(false)

    /**
     * True while an automatic refresh runs behind content already on screen (the wavy bar, not a
     * spinner).
     */
    val revalidating: StateFlow<Boolean> = _revalidating.asStateFlow()

    private var loadJob: Job? = null
    private var fitJob: Job? = null

    /**
     * When the shown summary and details were fetched from Garmin (epoch millis); null before the
     * first load.
     */
    private var fetchedAtMillis: Long? = null

    /** The latest units from [unitSystem]; new data is built in them. */
    private var units: UnitSystem = UnitSystem.Metric

    init {
        viewModelScope.launch {
            unitSystem.collect { u ->
                units = u
                _state.update { s ->
                    val data = s.data
                    if (data == null || data.units == u) s else s.copy(data = data.copy(units = u))
                }
            }
        }
        load(refresh = false, quiet = false)
    }

    /**
     * Pull-to-refresh or Retry: summary and details bypass the cache; a failed FIT download is
     * tried again.
     */
    fun refresh() = load(refresh = true, quiet = false)

    /** Retry of the FIT notice: downloads the file again. */
    fun retryFit() {
        val data = _state.value.data ?: return
        startFit(data, force = true)
    }

    /**
     * Refresh-on-return: called each time the screen becomes visible. Does nothing while a load
     * runs or when everything shown is still fresh; otherwise refreshes quietly (a failure keeps
     * what is shown, silently).
     */
    fun refreshIfStale() {
        val current = _state.value
        if (current.isLoading || current.isRefreshing || loadJob?.isActive == true) return
        val data = current.data
        if (data == null) {
            // A failed first load (offline when opened): try again on return.
            if (current.error != null) load(refresh = false, quiet = false)
            return
        }
        if (isStale(data)) {
            load(refresh = true, quiet = true)
        } else if (data.fit is FitExtrasState.Failed) {
            startFit(data, force = true)
        }
    }

    /**
     * True when [data] belongs to a live day and was fetched longer ago than the cache policy
     * allows.
     */
    private fun isStale(data: ActivityDetailData): Boolean {
        val day: LocalDate = data.ui.start?.toLocalDate() ?: return false
        return repository.isStale(fetchedAtMillis ?: return false, day)
    }

    private fun load(refresh: Boolean, quiet: Boolean) {
        loadJob?.cancel()
        if (quiet) {
            _revalidating.value = true
        } else {
            _state.update { it.copy(isRefreshing = it.data != null, error = null) }
        }
        loadJob = viewModelScope.launch {
            try {
                val fetched = repository.withDataAge {
                    val activityJob =
                        async { loadPart { repository.activity(activityId, refresh) } }
                    val detailsJob =
                        async { loadPart { repository.activityDetails(activityId, refresh) } }
                    activityJob.await() to detailsJob.await()
                }
                val (activity, details) = fetched.value
                val error: GarminException? = activity.errorOrNull ?: details.errorOrNull
                if (error?.requiresLogin == true) {
                    // The executor already told SessionManager, which signs out and shows Login.
                    return@launch
                }
                val summary = activity.valueOrNull
                if (summary != null) fetchedAtMillis = fetched.fetchedAtMillis ?: nowMillis()
                val previous = _state.value.data
                val data =
                    summary?.let {
                        ActivityDetailData(
                            it,
                            details.valueOrNull ?: previous?.details,
                            previous?.sessions,
                            previous?.runs,
                            previous?.fit ?: FitExtrasState.Loading,
                            units,
                        )
                    }
                        ?: previous
                // A quiet refresh never shows its error: the numbers on screen stay as they were.
                val shownError = if (quiet && previous != null) null else error
                _state.value =
                    UiState(
                        data = data,
                        isLoading = false,
                        isRefreshing = false,
                        error = shownError,
                    )
                if (data != null) {
                    // A failed download is tried again on any refresh; a loaded or missing file
                    // never is.
                    startFit(data, force = refresh && data.fit is FitExtrasState.Failed)
                    loadSessions(data, refresh && !quiet)
                }
            } finally {
                if (quiet) _revalidating.value = false
            }
        }
    }

    /**
     * From the activity's FIT file: runs (waves) inside it (FIT `split` messages), laps and the
     * recording device (for "Data from Garmin [model]"). The FIT file never changes, so the parsed
     * result is cached on disk and downloaded at most once. [force] retries after a failure;
     * otherwise only a first attempt runs.
     */
    private fun startFit(data: ActivityDetailData, force: Boolean) {
        val store = runsStore ?: return
        if (fitJob?.isActive == true) return
        when (val fit = data.fit) {
            FitExtrasState.Loading -> Unit

            // The notice stays while it retries (Retry disabled), so it does not blink away and
            // back.
            is FitExtrasState.Failed -> if (force) {
                setFit(
                    fit.copy(retrying = true),
                    runs = null,
                )
            } else {
                return
            }

            else -> return
        }
        fitJob = viewModelScope.launch {
            val result: FitExtrasState = try {
                when (val file = store.load(activityId)) {
                    is FitFileResult.Loaded -> {
                        setFit(FitExtrasState.Loaded, file.runs)
                        return@launch
                    }

                    FitFileResult.NoFile -> FitExtrasState.NoFile

                    FitFileResult.Unreadable -> FitExtrasState.Unreadable
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: GarminException) {
                // A lost login also reaches SessionManager (through the executor).
                FitExtrasState.of(e)
            } catch (e: Exception) {
                // Disk error while saving or reading the file: worth another try.
                FitExtrasState.Failed(GarminException.Unexpected(e))
            }
            setFit(result, runs = null)
        }
    }

    private fun setFit(fit: FitExtrasState, runs: ActivityRuns?) {
        _state.update { state ->
            state.copy(data = state.data?.let { it.copy(fit = fit, runs = runs ?: it.runs) })
        }
    }

    /** Wakesurf sessions are separate activities: count that day's activities of the same type. */
    private suspend fun loadSessions(data: ActivityDetailData, refresh: Boolean) {
        if (data.ui.kind != DetailKind.Wakesurf) return
        val day = data.ui.start?.toLocalDate() ?: return
        val sameDay = loadPart { repository.activitiesIn(DateRange.day(day), refresh) }
        val list = sameDay.valueOrNull ?: return
        val sessions = sessionsOnDay(list, activityId, data.activity.typeKey, day)
        _state.update { state -> state.copy(data = state.data?.copy(sessions = sessions)) }
    }
}
