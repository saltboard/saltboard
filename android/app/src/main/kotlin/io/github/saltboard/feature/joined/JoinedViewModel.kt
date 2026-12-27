// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.joined

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.saltboard.core.units.UnitSystem
import io.github.saltboard.data.error.GarminException
import io.github.saltboard.data.model.ActivityListItem
import io.github.saltboard.data.repository.ActivityExtrasRepository
import io.github.saltboard.data.repository.GarminRepository
import io.github.saltboard.data.repository.OutingRepository
import io.github.saltboard.data.repository.SessionEdits
import io.github.saltboard.data.repository.SessionGroup
import java.time.LocalDate
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.consumeAsFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** Why the joined view has nothing to show any more. */
sealed interface JoinedEnd {
    /** The sessions were separated, here or on another screen. */
    data object Separated : JoinedEnd

    /** Garmin deleted all parts but the activity [id]. */
    data class OneLeft(val id: Long) : JoinedEnd
}

/** State of the joined view: [ui] is null until the first part or list row is there. */
data class JoinedUiState(
    val ui: JoinedUi? = null,
    /** The other sessions of the sport that day, for "Join with…". */
    val addable: List<ActivityListItem> = emptyList(),
    /** The user pulled to refresh. */
    val isRefreshing: Boolean = false,
    /** An automatic refresh runs behind the view. */
    val revalidating: Boolean = false,
    /** Why the last pull failed, with the parts still on screen; null while it did not. */
    val refreshError: GarminException? = null,
    /** Garmin cannot be reached. */
    val offline: Boolean = false,
    /** Since when the parts are out of date; null while they are not. */
    val staleSinceMillis: Long? = null,
    val end: JoinedEnd? = null,
)

/**
 * The joined sessions that hold the activity [activityId] (docs/ux-activity-extras.md 3.6). Every
 * part loads on its own from the caches of the activity detail, its summary first ([SessionGroup]);
 * the model is built on [compute]. The view follows the joins: separated on any screen, it ends
 * ([JoinedUiState.end]).
 */
class JoinedViewModel(
    private val activityId: Long,
    repository: GarminRepository,
    extras: ActivityExtrasRepository,
    outings: OutingRepository,
    unitSystem: Flow<UnitSystem> = flowOf(UnitSystem.Metric),
    /** Where the model is built (the test dispatcher in tests). */
    private val compute: CoroutineDispatcher = Dispatchers.Default,
) : ViewModel() {
    private val _state = MutableStateFlow(JoinedUiState())
    val state: StateFlow<JoinedUiState> = _state.asStateFlow()

    val sessionEdits = SessionEdits(outings, viewModelScope)

    private val group = SessionGroup(
        activityId,
        repository,
        extras,
        outings,
        viewModelScope,
        partial = true,
        onChange = ::onChange,
    )

    /** Parts that arrive while the model is built collapse into one more build. */
    private val builds = Channel<Unit>(Channel.CONFLATED)
    private var units = UnitSystem.Metric

    /** One build at a time, so an older one never replaces a newer. */
    private val building = Mutex()

    /** False until the joins are read: before that every activity looks single. */
    private var started = false
    private var day: LocalDate? = null
    private var refreshJob: Job? = null

    init {
        viewModelScope.launch { builds.consumeAsFlow().collect { build() } }
        viewModelScope.launch {
            repository.syncStatus.collect { status ->
                _state.update { it.copy(offline = status.offline) }
            }
        }
        viewModelScope.launch {
            unitSystem.collect {
                units = it
                builds.trySend(Unit)
            }
        }
        viewModelScope.launch {
            group.start()
            started = true
            onChange()
            if (group.ids.size < 2) return@launch
            group.loadNew()
            // Offline, the rows of the list are all there is of parts that were never opened.
            group.cachedDay()?.let(::loadDay)
        }
    }

    private fun onChange() {
        if (!started) return
        if (group.ids.size < 2) {
            val end = if (group.lastOneLeft) {
                JoinedEnd.OneLeft(group.ids.first())
            } else {
                JoinedEnd.Separated
            }
            _state.update { it.copy(end = end) }
            return
        }
        // Separated and joined again on the Share screen, before this one could leave.
        _state.update { it.copy(end = null) }
        builds.trySend(Unit)
    }

    private suspend fun build(): Unit = building.withLock {
        if (!started || group.ids.size < 2) return@withLock
        val sessions = group.sessions()
        val addable = group.addable()
        val shownIn = units
        val ui = withContext(compute) { joinedUi(sessions, shownIn) }
        // Without a start nothing of any part is known yet: the skeleton stays.
        val known = ui.parts.any { it.start != null } || ui.missingPart != null
        val staleSince = ui.date?.let(group::staleSince)
        _state.update {
            it.copy(
                ui = ui.takeIf { known } ?: it.ui,
                addable = addable,
                staleSinceMillis = staleSince,
            )
        }
        ui.date?.let(::loadDay)
    }

    /** The day's list, once the day is known: for "Join with…", and to notice deleted parts. */
    private fun loadDay(date: LocalDate) {
        if (day != null) return
        day = date
        viewModelScope.launch {
            group.peekDay(date)
            group.loadDay(date)
        }
    }

    /** Loads the parts that are missing again. */
    fun retryParts() = group.retryMissing()

    /** Pull to refresh: asks Garmin for every part again, the shown ones stay meanwhile. */
    fun refresh() {
        if (refreshJob?.isActive == true) return
        refreshJob = viewModelScope.launch {
            _state.update { it.copy(isRefreshing = true, refreshError = null) }
            val error = group.refresh()
            // First the card of a part that is missing: it says the failure, and no snackbar does.
            build()
            _state.update { it.copy(isRefreshing = false, refreshError = error) }
        }
    }

    /**
     * Refresh-on-return: loads missing parts again and, on a day that is still live, the others
     * once they are older than the cache policy allows, behind what is shown.
     */
    fun refreshIfStale() {
        if (!started || group.ids.size < 2 || refreshJob?.isActive == true) return
        group.retryMissing()
        if (day?.let(group::staleSince) != null) {
            refreshJob = viewModelScope.launch {
                _state.update { it.copy(revalidating = true) }
                group.refresh()
                _state.update { it.copy(revalidating = false) }
            }
        }
    }

    /** Joins the session [id] of that day by hand. */
    fun joinWith(id: Long) = sessionEdits.join(group.ids + id)

    /** Takes the sessions apart; the screen before says so, with "Undo". */
    fun separate() = sessionEdits.separate(group.ids.first())
}
