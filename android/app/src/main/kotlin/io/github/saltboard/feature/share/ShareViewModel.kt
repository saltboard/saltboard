// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.share

import android.graphics.Bitmap
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.saltboard.core.coroutines.suspendRunCatching
import io.github.saltboard.core.metric.outingOf
import io.github.saltboard.core.metric.sameSportThatDay
import io.github.saltboard.core.time.DateRange
import io.github.saltboard.core.units.UnitSystem
import io.github.saltboard.data.model.ActivityListItem
import io.github.saltboard.data.model.Outings
import io.github.saltboard.data.prefs.ShareOptionsStore
import io.github.saltboard.data.repository.ActivityExtrasRepository
import io.github.saltboard.data.repository.GarminRepository
import io.github.saltboard.data.repository.OutingRepository
import io.github.saltboard.data.repository.ShareExporter
import io.github.saltboard.data.repository.loadPart
import java.time.LocalDateTime
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * Loads one activity for sharing, with the sessions it is joined with ([outings]), from the same caches as the
 * detail screen ([loadSession]) and keeps the options, remembered per sport. Every session loads on its own: the
 * image appears with the opened one and each other part follows. The screen renders the image; [export] hands it
 * over through [exporter] in [viewModelScope], so a rotation does not cancel a save. Nothing is uploaded.
 * "Surf mode" and "Show Saltboard" are app settings: read from their flows into the state and written through
 * their setters.
 */
class ShareViewModel(
    private val activityId: Long,
    private val repository: GarminRepository,
    private val runsStore: ActivityExtrasRepository,
    private val optionsStore: ShareOptionsStore,
    /** Writes the rendered image to Pictures or the share file. */
    private val exporter: ShareExporter,
    /** The sessions the user joined. */
    private val outings: OutingRepository,
    /** The units setting: the image uses the value at the time it is built (docs/ux-units.md 5). */
    private val unitSystem: Flow<UnitSystem> = flowOf(UnitSystem.Metric),
    /** The "Surf mode" setting (docs/ux-art.md §4). */
    surfMode: Flow<Boolean> = flowOf(false),
    /** Stores "Surf mode". */
    private val saveSurfMode: suspend (Boolean) -> Unit = {},
    /** The "Show Saltboard" setting of the image. */
    showBrand: Flow<Boolean> = flowOf(true),
    /** Stores "Show Saltboard". */
    private val saveShowBrand: suspend (Boolean) -> Unit = {},
) : ViewModel() {
    private val _state = MutableStateFlow(ShareUiState())
    val state: StateFlow<ShareUiState> = _state.asStateFlow()

    /** The ids on the image; [activityId] alone, or everything it is joined with. */
    private var sessions: List<Long> = listOf(activityId)
    private val loads = mutableMapOf<Long, SessionLoad>()

    /** The activities of that day, for the offer and "Add session"; empty until they are known. */
    private var sameDay: List<ActivityListItem> = emptyList()

    /** Activities Garmin answered with 404; a day's list from the cache can still have them. */
    private val gone = mutableSetOf<Long>()

    /** What can be joined: [sameDay] without the deleted activities. */
    private val joinable get() = sameDay.filter { it.activityId !in gone }

    /** The joins as this screen knows them, and as they were before the last change. */
    private var known = Outings()
    private var undoTo: Outings? = null
    private var changed: SessionsChange? = null

    /** The user's choices; null until the opened activity is there and names the sport. */
    private var chosen: ShareOptions? = null
    private var units = UnitSystem.Metric

    init {
        viewModelScope.launch {
            surfMode.collect { on -> _state.update { it.copy(surfMode = on) } }
        }
        viewModelScope.launch {
            showBrand.collect { on -> _state.update { it.copy(showBrand = on) } }
        }
        viewModelScope.launch { open() }
    }

    private suspend fun open() = coroutineScope {
        val opened = async { loadSession(activityId, repository, runsStore) }
        known = suspendRunCatching { outings.outings() }.getOrDefault(known)
        sessions = known.partsOf(activityId).ifEmpty { sessions }
        val others = sessions.filter { it != activityId }.map { launch { load(it) } }
        val load = opened.await()
        if (load !is SessionLoad.Ready) {
            others.forEach { it.cancel() }
            if (load == SessionLoad.Gone) forget(activityId)
            // A lost login shows no error: the session signs out and Login replaces the screen.
            if (load != SessionLoad.SignedOut) _state.update { it.copy(failed = true) }
            return@coroutineScope
        }
        units = unitSystem.first()
        // Remembered per sport (the share-art motif).
        val typeKey = load.activity.typeKey
        val saved = suspendRunCatching {
            optionsStore.load(ShareOptionsPolicy.storeKey(typeKey))
        }.getOrNull()
        val day = load.activity.summaryDTO?.startLocalDateTime?.toLocalDate()?.let {
            DateRange.day(it)
        }
        // From the cache first, so the offer is there with the image and moves nothing later.
        sameDay = day?.let { repository.cachedOnly { repository.activitiesIn(it) } }.orEmpty()
        chosen = ShareOptionsPolicy.initial(typeKey, saved)
        loads[activityId] = load
        render()
        if (day != null) loadSameDay(day)
    }

    /**
     * The day's activities by the usual cache rules. A part that a fresh list no longer has was
     * probably deleted; only Garmin's 404 for the activity itself takes it out of the outing. An
     * activity that is not joined has no outing to correct, so it is not asked for again.
     */
    private suspend fun loadSameDay(day: DateRange) = coroutineScope {
        val listed = loadPart { repository.activitiesIn(day) }.valueOrNull ?: return@coroutineScope
        sameDay = listed
        render()
        if (sessions.size < 2) return@coroutineScope
        val ids = listed.map { it.activityId }
        sessions.filter { it !in ids && loads[it] is SessionLoad.Ready }
            .forEach { launch { load(it, refresh = true) } }
    }

    /** Loads one part and shows it; a [refresh] that brings nothing keeps the part shown. */
    private suspend fun load(id: Long, refresh: Boolean = false) {
        if (!refresh) loads[id] = SessionLoad.Loading
        render()
        val load = loadSession(id, repository, runsStore, refresh)
        when {
            load == SessionLoad.Gone -> forget(id)
            load is SessionLoad.Ready || !refresh -> loads[id] = load
        }
        render()
    }

    /** Garmin no longer has the activity [id]: it leaves its outing for good, also for "Undo". */
    private suspend fun forget(id: Long) {
        suspendRunCatching { outings.edit { it.without(id) } }
        known = known.without(id)
        undoTo = undoTo?.without(id)
        gone += id
        if (id !in sessions) return
        sessions = sessions - id
        if (sessions.size < 2) {
            // The outing is over, and with it the change that made it.
            sessions = listOf(activityId)
            undoTo = null
            changed = null
        }
    }

    /** Rebuilds the image and the offers from what has loaded so far. */
    private fun render() {
        val options = chosen ?: return
        val listed = sameDay.associateBy { it.activityId }
        val parts = sessions.map { JoinedSession(loads[it] ?: SessionLoad.Loading, listed[it]) }
            .sortedWith(compareBy<JoinedSession, LocalDateTime?>(nullsLast()) { it.span?.start })
        val opened = loads[activityId] as? SessionLoad.Ready ?: return
        val joined = parts.size > 1
        val content = if (joined) {
            joinedShareContent(parts, units)
        } else {
            buildShareContent(opened.activity, opened.details, opened.fit, units)
        }
        val together = offered()
        val states = parts.map { it.state }
        _state.update { old ->
            old.copy(
                content = content,
                options = options.shownFor(content),
                metricOrder = old.metricOrder.takeIf { sameMetrics(old.content, content) }
                    ?: ShareUiState().metricOrder,
                sessions = ShareSessions(
                    offer = together.size,
                    addable = sameSportThatDay(activityId, joinable)
                        .filter { it.activityId !in sessions }
                        .sortedBy { it.startTimeLocal },
                    joined = joined,
                    waiting = joined && states.any { it != SharePartState.Ready },
                    missingPart = states.indexOf(SharePartState.Missing)
                        .takeIf { joined && it >= 0 }?.plus(1),
                    changed = changed,
                ),
            )
        }
    }

    /**
     * The sessions "Join" would put on one image, with those that any of them is already joined
     * with; empty when none is missing from it.
     */
    private fun offered(): List<Long> {
        val outing = outingOf(activityId, joinable)
        if (sessions.containsAll(outing)) return emptyList()
        return known.join(sessions + outing).partsOf(activityId)
    }

    private var changeJob: Job? = null

    /** Joins the sessions of the offer. */
    fun join() {
        val ids = offered()
        if (ids.isNotEmpty()) change(SessionsChange.Joined) { it.join(ids) }
    }

    /** Joins the session [id] of that day by hand. */
    fun addSession(id: Long) = change(SessionsChange.Joined) { it.join(sessions + id) }

    /** Takes the joined sessions apart again. */
    fun separate() = change(SessionsChange.Separated) { it.separate(activityId) }

    /** Takes the last [join], [addSession] or [separate] back. */
    fun undo() {
        val before = undoTo ?: return
        change(null) { before }
    }

    /** Loads the parts that are missing again. */
    fun retryParts() {
        sessions.filter { loads[it].isMissing }.forEach { viewModelScope.launch { load(it) } }
    }

    /**
     * Applies [edit] to the joins and shows the image it leads to. When it cannot be stored (disk
     * full), the image still changes, only the join is not remembered. A tap while a change runs
     * is ignored, so "Undo" always goes back to before the first of two quick taps.
     */
    private fun change(what: SessionsChange?, edit: (Outings) -> Outings) {
        if (changeJob?.isActive == true || chosen == null) return
        changeJob = viewModelScope.launch {
            val before = suspendRunCatching { outings.edit(edit) }.getOrDefault(known)
            known = edit(before)
            undoTo = before.takeIf { what != null }
            changed = what
            sessions = known.partsOf(activityId).ifEmpty { listOf(activityId) }
            sessions.filter { loads[it] == null || loads[it].isMissing }
                .forEach { viewModelScope.launch { load(it) } }
            render()
        }
    }

    private val SessionLoad?.isMissing: Boolean
        get() = this == SessionLoad.Missing || (this is SessionLoad.Ready && !complete)

    private var exportJob: Job? = null

    /**
     * Hands [bitmap] to [target]: [ShareUiState.export] goes [ShareExport.Running], then
     * [ShareExport.Saved] or [ShareExport.Ready], or [ShareExport.Failed] when it could not be
     * written. A tap while an export runs is ignored: queuing it would save a duplicate or open a
     * second share sheet. Nothing is exported while a part is loading or missing. Closing the
     * screen cancels the export without reporting a failure.
     */
    fun export(bitmap: Bitmap, target: ShareTarget) {
        val content = _state.value.content ?: return
        if (exportJob?.isActive == true || _state.value.sessions.waiting) return
        val name = shareFileName(content.typeKey, content.date)
        _state.update { it.copy(export = ShareExport.Running) }
        exportJob = viewModelScope.launch {
            val result = suspendRunCatching {
                when (target) {
                    ShareTarget.Pictures -> if (exporter.saveToPictures(bitmap, name)) {
                        ShareExport.Saved
                    } else {
                        ShareExport.Failed
                    }

                    is ShareTarget.Sheet -> ShareExport.Ready(
                        exporter.share(bitmap, name, target.summary, target.chooserTitle),
                    )
                }
            }.getOrDefault(ShareExport.Failed)
            _state.update { it.copy(export = result) }
        }
    }

    /** The screen has shown the export's result: back to [ShareExport.Idle]. */
    fun exportHandled() {
        _state.update {
            if (it.export == ShareExport.Running) it else it.copy(export = ShareExport.Idle)
        }
    }

    /** Applies [change] to the options and remembers them for this sport. */
    fun update(change: (ShareOptions) -> ShareOptions) {
        val content = _state.value.content ?: return
        val next = change(chosen ?: return)
        chosen = next
        _state.update { it.copy(options = next.shownFor(content)) }
        val key = ShareOptionsPolicy.storeKey(content.typeKey)
        viewModelScope.launch { suspendRunCatching { optionsStore.save(key, next.encode()) } }
    }

    /** Turns "Surf mode" on or off (an app setting, also in Settings). */
    fun setSurfMode(on: Boolean) {
        viewModelScope.launch { saveSurfMode(on) }
    }

    /** Shows or hides "Saltboard" on the image (remembered for the next image). */
    fun setShowBrand(on: Boolean) {
        viewModelScope.launch { saveShowBrand(on) }
    }

    /** Replaces the secondary metric in [slot] (0..2) with the next metric that is not shown yet. */
    fun swapMetric(slot: Int) {
        _state.update { s ->
            val available = s.content?.metrics?.size ?: return@update s
            if (available <= s.metricOrder.size) return@update s
            val current = s.metricOrder.getOrNull(slot) ?: return@update s
            var next = current
            do {
                next = (next + 1) % available
            } while (next in s.metricOrder && next != current)
            s.copy(metricOrder = s.metricOrder.toMutableList().also { it[slot] = next })
        }
    }
}

/** These choices as the image of [content] can show them: without GPS there is no map (3.1). */
private fun ShareOptions.shownFor(content: ShareContent): ShareOptions =
    if (content.hasTrack) this else copy(mapMode = ShareMapMode.None)

private fun sameMetrics(a: ShareContent?, b: ShareContent): Boolean =
    a?.metrics?.map { it.kind } == b.metrics.map { it.kind }
