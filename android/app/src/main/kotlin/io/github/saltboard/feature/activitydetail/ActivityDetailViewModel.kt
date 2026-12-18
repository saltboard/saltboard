// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.activitydetail

import androidx.annotation.StringRes
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.saltboard.R
import io.github.saltboard.core.time.AppClock
import io.github.saltboard.core.time.DateRange
import io.github.saltboard.core.time.SystemAppClock
import io.github.saltboard.core.ui.UiState
import io.github.saltboard.core.units.UnitSystem
import io.github.saltboard.data.error.GarminException
import io.github.saltboard.data.model.Activity
import io.github.saltboard.data.model.ActivityDetails
import io.github.saltboard.data.model.ActivityRuns
import io.github.saltboard.data.model.FitFileResult
import io.github.saltboard.data.repository.ActivityExtrasRepository
import io.github.saltboard.data.repository.Fetched
import io.github.saltboard.data.repository.GarminRepository
import io.github.saltboard.data.repository.Part
import io.github.saltboard.data.repository.loadPart
import java.time.LocalDate
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flowOf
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

    /** The card in place of the map and charts when the details failed; null = nothing to say. */
    val detailsNotice: DetailsNotice? by lazy { DetailsNotice.of(detailsState, ui) }
}

/**
 * Where the activity's details (GPS track and metric series) stand. They are the largest download
 * of the screen and load on their own, after or alongside the summary.
 */
sealed interface DetailsState {
    /** The first request is in flight and nothing is cached: placeholders. */
    data object Loading : DetailsState

    /**
     * Loaded (possibly empty: no GPS, no series, or none on Garmin at all); also a refresh that
     * keeps the shown details.
     */
    data object Loaded : DetailsState

    /**
     * The request failed and no details are shown ([error]); Retry or coming back tries again.
     * [retrying] = a new attempt is running (the notice stays, its Retry is disabled).
     */
    data class Failed(val error: GarminException, val retrying: Boolean = false) : DetailsState
}

/**
 * The hint card in place of the map and charts after the details failed: [reason] picks the
 * sentence, [withMap] = the summary promises a track, so the card names the map as well as the
 * charts; [retrying] disables Retry while a new attempt runs.
 */
data class DetailsNotice(
    val reason: FitReason,
    val withMap: Boolean,
    val retrying: Boolean = false,
) {
    /** Title of the hint card ("Map and charts didn't load", "Charts didn't load"). */
    @get:StringRes
    val titleRes: Int get() =
        if (withMap) R.string.act_details_title else R.string.act_details_title_charts

    /** The reason sentence (body of the card). */
    @get:StringRes
    val bodyRes: Int get() = when (reason) {
        FitReason.Offline ->
            if (withMap) R.string.act_details_offline else R.string.act_details_offline_charts

        FitReason.RateLimited -> R.string.error_rate_limited

        else -> if (withMap) R.string.act_details_failed else R.string.act_details_failed_charts
    }

    companion object {
        /**
         * The notice for [state], or null when there is nothing to say: loading, loaded, a lost
         * login (the app shows Login), or an activity whose summary promises no track and no
         * details chart ([ActivityDetailUi.expectsTrack], [ActivityDetailUi.expectsHeartRate],
         * [ActivityDetailUi.expectsSpeed]), so nothing on screen is missing.
         */
        fun of(state: DetailsState, ui: ActivityDetailUi): DetailsNotice? {
            val failed = state as? DetailsState.Failed ?: return null
            if (failed.error.requiresLogin) return null
            if (!ui.expectsTrack && !ui.expectsHeartRate && !ui.expectsSpeed) return null
            val reason = when (failed.error) {
                is GarminException.Network -> FitReason.Offline
                is GarminException.RateLimited -> FitReason.RateLimited
                else -> FitReason.Failed
            }
            return DetailsNotice(reason, withMap = ui.expectsTrack, retrying = failed.retrying)
        }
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
    private val runsStore: ActivityExtrasRepository? = null,
    /** Now, for the age of what is shown (a fake clock in tests). */
    private val clock: AppClock = SystemAppClock,
    /** The units setting; every change rebuilds the shown stats without reloading anything. */
    unitSystem: Flow<UnitSystem> = flowOf(UnitSystem.Metric),
    /** The "Surf mode" setting (docs/ux-art.md §4). */
    surfMode: Flow<Boolean> = flowOf(false),
) : ViewModel() {
    private val _state = MutableStateFlow(UiState<ActivityDetailData>(isLoading = true))
    val state: StateFlow<UiState<ActivityDetailData>> = _state.asStateFlow()

    /** "Surf mode": the header card keeps the tropical scene wherever the activity was. */
    val surfMode: StateFlow<Boolean> =
        surfMode.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), false)

    private val _revalidating = MutableStateFlow(false)

    /**
     * True while an automatic refresh runs behind content already on screen (the wavy bar, not a
     * spinner).
     */
    val revalidating: StateFlow<Boolean> = _revalidating.asStateFlow()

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
        val day: LocalDate = data.ui.start?.toLocalDate() ?: return false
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
                val data = publishSummary(summary, quiet)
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
     * Publishes the summary part and returns the data now shown; null = nothing to show the
     * details with (a lost login, or a failed first load whose error the screen shows).
     */
    private fun publishSummary(
        fetched: Fetched<Part<Activity?>>,
        quiet: Boolean,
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
                    previous?.runs,
                    previous?.fit ?: FitExtrasState.Loading,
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
