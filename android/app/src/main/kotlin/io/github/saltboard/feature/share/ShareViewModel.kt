// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.share

import android.graphics.Bitmap
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.saltboard.core.coroutines.suspendRunCatching
import io.github.saltboard.core.ui.art.SceneLight
import io.github.saltboard.core.units.UnitSystem
import io.github.saltboard.data.model.Outings
import io.github.saltboard.data.prefs.ShareOptionsStore
import io.github.saltboard.data.repository.ActivityExtrasRepository
import io.github.saltboard.data.repository.GarminRepository
import io.github.saltboard.data.repository.OutingRepository
import io.github.saltboard.data.repository.PartState
import io.github.saltboard.data.repository.SessionGroup
import io.github.saltboard.data.repository.SessionLoad
import io.github.saltboard.data.repository.ShareExporter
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
 * Loads one activity for sharing, with the sessions it is joined with ([outings]), from the same
 * caches as the detail screen ([SessionGroup]) and keeps the options, remembered per sport. Every
 * session loads on its own: the image appears with the opened one and each other part follows. The
 * screen renders the image; [export] hands it over through [exporter] in [viewModelScope], so a
 * rotation does not cancel a save. Nothing is uploaded. "Surf mode" and "Show Saltboard" are app
 * settings: read from their flows into the state and written through their setters.
 */
class ShareViewModel(
    private val activityId: Long,
    repository: GarminRepository,
    runsStore: ActivityExtrasRepository,
    private val optionsStore: ShareOptionsStore,
    /** Writes the rendered image to Pictures or the share file. */
    private val exporter: ShareExporter,
    /** The sessions the user joined. */
    outings: OutingRepository,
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

    /** The sessions on the image: [activityId] alone, or everything it is joined with. */
    private val group = SessionGroup(
        activityId,
        repository,
        runsStore,
        outings,
        viewModelScope,
        onChange = ::render,
    )

    /** The user's choices; null until the opened activity is there and names the sport. */
    private var chosen: ShareOptions? = null
    private var units = UnitSystem.Metric

    /** The sessions on the image and the light it has for them ([settled]). */
    private var timeOfDay: Pair<Set<Long>, SceneLight>? = null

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
        val opened = async { group.load(activityId) }
        group.start()
        val others = group.ids.filter { it != activityId }.map { launch { group.load(it) } }
        val load = opened.await()
        if (load !is SessionLoad.Ready) {
            others.forEach { it.cancel() }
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
        val day = load.activity.summaryDTO?.startLocalDateTime?.toLocalDate()
        // From the cache first, so the offer is there with the image and moves nothing later.
        day?.let { group.peekDay(it) }
        chosen = ShareOptionsPolicy.initial(typeKey, saved)
        render()
        day?.let { group.loadDay(it) }
    }

    /** Rebuilds the image and the offers from what has loaded so far. */
    private fun render() {
        val options = chosen ?: return
        val opened = group[activityId] as? SessionLoad.Ready ?: return
        val parts = group.sessions()
        val joined = parts.size > 1
        val content = settled(
            if (joined) {
                joinedShareContent(parts, units)
            } else {
                buildShareContent(opened.activity, opened.details, opened.fit, units)
            },
        )
        val states = parts.map { it.state }
        _state.update { old ->
            old.copy(
                content = content,
                options = options.shownFor(content),
                metricOrder = old.metricOrder.takeIf { sameMetrics(old.content, content) }
                    ?: ShareUiState().metricOrder,
                sessions = ShareSessions(
                    offer = group.offer().size,
                    addable = group.addable(),
                    joined = joined,
                    waiting = joined && states.any { it != PartState.Ready },
                    missingPart = states.indexOf(PartState.Missing)
                        .takeIf { joined && it >= 0 }?.plus(1),
                    changed = group.change?.edit,
                ),
            )
        }
    }

    /**
     * [content] with the light that the image of these sessions began with: a part whose time is
     * known only when it has loaded does not change the sky that is shown.
     */
    private fun settled(content: ShareContent): ShareContent {
        val ids = group.ids.toSet()
        val light = timeOfDay?.takeIf { it.first == ids }?.second ?: content.timeOfDay
        timeOfDay = ids to light
        return content.copy(timeOfDay = light)
    }

    /** Joins the sessions of the offer. */
    fun join() {
        val ids = group.offer()
        if (ids.isNotEmpty()) change { it.join(ids) }
    }

    /** Joins the session [id] of that day by hand. */
    fun addSession(id: Long) = change { it.join(group.ids + id) }

    /** Takes the joined sessions apart again. */
    fun separate() = change { it.separate(activityId) }

    private fun change(edit: (Outings) -> Outings) {
        if (chosen != null) group.edit(edit)
    }

    /** Takes the last [join], [addSession] or [separate] back, and no other change. */
    fun undo() = group.undo()

    /** Loads the parts that are missing again. */
    fun retryParts() = group.retryMissing()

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

    /**
     * Replaces the secondary metric in [slot] (0..2) with the next metric that is not shown yet.
     */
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
