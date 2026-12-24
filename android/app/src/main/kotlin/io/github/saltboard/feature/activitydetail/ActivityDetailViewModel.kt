// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.activitydetail

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.saltboard.core.metric.SessionSport
import io.github.saltboard.core.time.AppClock
import io.github.saltboard.core.time.DateRange
import io.github.saltboard.core.time.SystemAppClock
import io.github.saltboard.core.ui.UiState
import io.github.saltboard.core.units.UnitSystem
import io.github.saltboard.data.error.GarminException
import io.github.saltboard.data.model.Activity
import io.github.saltboard.data.model.ActivityDetails
import io.github.saltboard.data.model.ActivityListItem
import io.github.saltboard.data.model.ActivityRuns
import io.github.saltboard.data.model.FitFileResult
import io.github.saltboard.data.repository.ActivityExtrasRepository
import io.github.saltboard.data.repository.Fetched
import io.github.saltboard.data.repository.GarminRepository
import io.github.saltboard.data.repository.OutingRepository
import io.github.saltboard.data.repository.Part
import io.github.saltboard.data.repository.SessionEdits
import io.github.saltboard.data.repository.cachedActivitiesOn
import io.github.saltboard.data.repository.loadPart
import java.time.LocalDate
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * Summary (stats) + details (track, metric series) + that day's sessions + runs and device from the
 * FIT file. Each is a part of its own (android/docs/architecture.md section 3, "Per-card
 * loading"): the summary shows as soon as it arrives, and details, sessions and runs may load late
 * or fail alone while the stats stay. [detailsState] says where the details stand, so the map and
 * charts hold their place while they load and explain a failure ([detailsNotice]); [fit] says where
 * the FIT file stands, so missing runs/laps are explained ([fitNotice]) instead of silently absent.
 */
data class ActivityDetailData(
    val activity: Activity,
    val details: ActivityDetails?,
    val sessions: SessionCount? = null,
    val runs: ActivityRuns? = null,
    val fit: FitExtrasState = FitExtrasState.Loading,
    /** Units of [ui] (docs/ux-units.md): the VM swaps them in when the setting changes. */
    val units: UnitSystem = UnitSystem.Metric,
    val detailsState: DetailsState = DetailsState.Loaded,
) {
    val ui: ActivityDetailUi by lazy {
        buildActivityDetailUi(activity, details, sessions, runs, units)
    }

    /** The day it started, on the clock of the place; known without building [ui]. */
    val day: LocalDate? get() = activity.summaryDTO?.startLocalDateTime?.toLocalDate()

    /**
     * What to show instead of the FIT sections; null = nothing (loading, loaded, another maker's
     * device).
     */
    val fitNotice: FitNotice? by lazy {
        FitNotice.of(fit, activity.typeKey, ui.notFromGarminDevice)
    }

    /**
     * True while the details are loading and nothing from them is shown yet: the map and the
     * charts the summary promises show their placeholders.
     */
    val detailsPending: Boolean get() = detailsState == DetailsState.Loading

    /**
     * The card in place of the map and charts when the details failed and the FIT file did not
     * stand in for them; null = nothing to say.
     */
    val detailsNotice: DetailsNotice? by lazy {
        DetailsNotice.of(detailsState, ui, fitPending = fit == FitExtrasState.Loading)
    }
}

/**
 * Loads one activity, each part on its own (android/docs/architecture.md section 3, "Per-card
 * loading"): the summary, the details, the FIT extras and the wakesurf sessions. Refresh-on-return
 * ("Smart auto-refresh"): [refreshIfStale] runs whenever the screen is shown again and, behind the
 * content (no spinner over it), retries a failed first load, details download or FIT download and
 * reloads an activity whose day is still live (today, or yesterday before noon) once its data is
 * older than the cache policy allows. An activity of a settled day is final and never reloaded on
 * its own.
 */
class ActivityDetailViewModel(
    private val activityId: Long,
    private val repository: GarminRepository,
    outings: OutingRepository,
    private val runsStore: ActivityExtrasRepository? = null,
    /** Now, for the age of what is shown (a fake clock in tests). */
    private val clock: AppClock = SystemAppClock,
    /** The units setting; every change rebuilds the shown stats without reloading anything. */
    unitSystem: Flow<UnitSystem> = flowOf(UnitSystem.Metric),
    /** Where [ActivityDetailData.ui] is built before it is shown; null = where it is first read. */
    compute: CoroutineDispatcher? = null,
) : ViewModel() {
    private val _state = MutableStateFlow(UiState<ActivityDetailData>(isLoading = true))

    /**
     * What the screen shows. Its model is built before it is published: the charts and windows of a
     * hundred waves take too long for the main thread. While one is built, newer data replaces what
     * waits.
     */
    val state: StateFlow<UiState<ActivityDetailData>> = if (compute == null) {
        _state.asStateFlow()
    } else {
        _state.onEach { it.data?.ui }
            .flowOn(compute)
            .stateIn(viewModelScope, SharingStarted.Eagerly, _state.value)
    }

    private val _revalidating = MutableStateFlow(false)

    /**
     * True while an automatic refresh runs behind content already on screen (the wavy bar, not a
     * spinner).
     */
    val revalidating: StateFlow<Boolean> = _revalidating.asStateFlow()

    /** Joining the activity with others, with the message about it. */
    val sessionEdits = SessionEdits(outings, viewModelScope)

    /** The activities of that day, as far as they are on the phone. */
    private val sameDay = MutableStateFlow<List<ActivityListItem>>(emptyList())

    /** What the activity can be joined with; follows the joins, as every screen does. */
    val sessions: StateFlow<DetailSessions> =
        combine(sameDay, outings.outings) { day, joins -> detailSessions(activityId, day, joins) }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), DetailSessions())

    /**
     * The summary and the details of one load; active until both are published, so a details
     * Retry waits for it (its notice shows Retry disabled meanwhile).
     */
    private var loadJob: Job? = null

    /** A Retry of the details alone ([retryDetails]); a full load carries its own details part. */
    private var detailsJob: Job? = null

    /** The wakesurf sessions of a load, apart from [loadJob] so they never hold a Retry. */
    private var sessionsJob: Job? = null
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

    /** Retry of the details notice: asks for the details (track and series) again, nothing else. */
    fun retryDetails() {
        if (_state.value.data?.detailsState !is DetailsState.Failed) return
        // A load in flight asks for the details itself (its notice already shows Retry disabled).
        if (loadJob?.isActive == true || detailsJob?.isActive == true) return
        markDetailsRetrying()
        detailsJob = viewModelScope.launch {
            val fetched = repository.withDataAge {
                loadPart { repository.activityDetails(activityId, refresh = false) }
            }
            applyDetails(fetched, quiet = false)
        }
    }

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
        if (detailsJob?.isActive == true) return
        val data = current.data
        if (data == null) {
            // A failed first load (offline when opened): try again on return.
            if (current.error != null) load(refresh = false, quiet = false)
            return
        }
        if (isStale(data)) {
            load(refresh = true, quiet = true)
            return
        }
        if (data.detailsState is DetailsState.Failed) retryDetails()
        if (data.fit is FitExtrasState.Failed) startFit(data, force = true)
    }

    /**
     * True when [data] belongs to a live day and was fetched longer ago than the cache policy
     * allows.
     */
    private fun isStale(data: ActivityDetailData): Boolean {
        val day: LocalDate = data.day ?: return false
        return repository.isStale(fetchedAtMillis ?: return false, day)
    }

    /**
     * Loads the summary and the details as two parts at once. The summary is published as soon as
     * it returns (header, stats; the FIT file and the sessions start from it); the details follow
     * when they return, so the largest download never holds the stats.
     */
    private fun load(refresh: Boolean, quiet: Boolean) {
        loadJob?.cancel()
        detailsJob?.cancel()
        sessionsJob?.cancel()
        // A details notice already shown disables its Retry while this load asks again.
        markDetailsRetrying()
        if (quiet) {
            _revalidating.value = true
        } else {
            _state.update { it.copy(isRefreshing = it.data != null, error = null) }
        }
        loadJob = viewModelScope.launch {
            try {
                val detailsPart = async {
                    repository.withDataAge {
                        loadPart { repository.activityDetails(activityId, refresh) }
                    }
                }
                val summary = repository.withDataAge {
                    loadPart { repository.activity(activityId, refresh) }
                }
                val data = publishSummary(summary, quiet, firstRuns(summary.value.valueOrNull))
                if (data == null) {
                    detailsPart.cancel()
                    return@launch
                }
                // A failed download is tried again on any refresh; a loaded or missing file never
                // is.
                startFit(data, force = refresh && data.fit is FitExtrasState.Failed)
                sessionsJob = viewModelScope.launch { loadSessions(data, refresh && !quiet) }
                applyDetails(detailsPart.await(), quiet)
            } finally {
                if (quiet) _revalidating.value = false
            }
        }
    }

    /**
     * The cached FIT extras of an activity about to be shown first, where the numbers of the strong
     * card come from them: a pool swim opens in its pool's unit, a water sport with its waves. Null for
     * other activities, whose summary does not wait for the file.
     */
    private suspend fun firstRuns(activity: Activity?): ActivityRuns? {
        if (activity == null || _state.value.data != null) return null
        val needed = when (SessionSport.of(activity.typeKey)) {
            SessionSport.PoolSwim, SessionSport.WaterSport -> true
            else -> false
        }
        return if (needed) runsStore?.cached(activityId) else null
    }

    /**
     * Publishes the summary part (with [cachedRuns] when nothing is shown yet) and returns the data
     * now shown; null = nothing to show the details with (a lost login, or a failed first load
     * whose error the screen shows).
     */
    private fun publishSummary(
        fetched: Fetched<Part<Activity?>>,
        quiet: Boolean,
        cachedRuns: ActivityRuns?,
    ): ActivityDetailData? {
        val error: GarminException? = fetched.value.errorOrNull
        // The executor already told SessionManager, which signs out and shows Login.
        if (error?.requiresLogin == true) return null
        val summary = fetched.value.valueOrNull
        if (summary != null) fetchedAtMillis = fetched.fetchedAtMillis ?: clock.nowMillis()
        val previous = _state.value.data
        val data =
            summary?.let {
                ActivityDetailData(
                    it,
                    previous?.details,
                    previous?.sessions,
                    previous?.runs ?: cachedRuns,
                    previous?.fit ?: fitStateOf(cachedRuns),
                    units,
                    detailsState = previous?.detailsState ?: DetailsState.Loading,
                )
            }
                ?: previous
        if (data == null) {
            _state.value = UiState(isLoading = false, error = error)
            return null
        }
        // A quiet refresh never shows its error: the numbers on screen stay as they were.
        val shownError = if (quiet && previous != null) null else error
        _state.update {
            UiState(
                data = data,
                isLoading = false,
                // A pull keeps its indicator until the details are in too.
                isRefreshing = it.isRefreshing,
                error = shownError,
            )
        }
        return data
    }

    /**
     * Publishes the details part. A success replaces the shown details; a failure keeps details
     * already shown (a pull reports it in the snackbar, a quiet refresh says nothing) and otherwise
     * shows the details notice.
     */
    private fun applyDetails(fetched: Fetched<Part<ActivityDetails?>>, quiet: Boolean) {
        val part = fetched.value
        val error = part.errorOrNull
        // A lost login: SessionManager signs out and shows Login.
        if (error?.requiresLogin == true) return
        if (error == null) {
            // The shown data is as old as its oldest part.
            val at = fetched.fetchedAtMillis ?: clock.nowMillis()
            fetchedAtMillis = listOfNotNull(fetchedAtMillis, at).min()
        }
        _state.update { state ->
            val data = state.data ?: return@update state.copy(isRefreshing = false)
            val shown = data.detailsState == DetailsState.Loaded
            val next = when {
                error == null -> data.copy(
                    details = part.valueOrNull ?: data.details,
                    detailsState = DetailsState.Loaded,
                )

                shown -> data

                else -> data.copy(detailsState = DetailsState.Failed(error))
            }
            // Garmin's 404 for the details is no details, not an error
            // ([GarminRepository.activityDetails]), so a pull never reports it.
            val reported = error?.takeIf { shown && !quiet && state.isRefreshing }
            state.copy(data = next, isRefreshing = false, error = state.error ?: reported)
        }
    }

    private fun markDetailsRetrying() {
        val failed = _state.value.data?.detailsState as? DetailsState.Failed ?: return
        setDetailsState(failed.copy(retrying = true))
    }

    private fun setDetailsState(details: DetailsState) {
        _state.update { state ->
            state.copy(data = state.data?.copy(detailsState = details))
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

    /** Current [cached] extras need no load; missing or outdated ones still do. */
    private fun fitStateOf(cached: ActivityRuns?): FitExtrasState =
        if (cached == null || cached.isOutdated) FitExtrasState.Loading else FitExtrasState.Loaded

    private fun setFit(fit: FitExtrasState, runs: ActivityRuns?) {
        _state.update { state ->
            state.copy(data = state.data?.let { it.copy(fit = fit, runs = runs ?: it.runs) })
        }
    }

    /**
     * That day's activities, for the sessions this one can be joined with: only from the phone, so
     * nobody pays a request for an offer. Wakesurf sessions are also counted ("Session 2 of 3"),
     * which asks for the day's list.
     */
    private suspend fun loadSessions(data: ActivityDetailData, refresh: Boolean) {
        val day = data.day ?: return
        sameDay.value = repository.cachedActivitiesOn(day)
        if (DetailKind.of(data.activity.typeKey) != DetailKind.Wakesurf) return
        val list = loadPart { repository.activitiesIn(DateRange.day(day), refresh) }.valueOrNull
            ?: return
        sameDay.value = list
        val sessions = sessionsOnDay(list, activityId, data.activity.typeKey, day)
        _state.update { state -> state.copy(data = state.data?.copy(sessions = sessions)) }
    }
}
