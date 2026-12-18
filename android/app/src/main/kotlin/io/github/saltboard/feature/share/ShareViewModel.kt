// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.share

import android.content.Intent
import android.graphics.Bitmap
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.saltboard.core.coroutines.suspendRunCatching
import io.github.saltboard.core.units.UnitSystem
import io.github.saltboard.data.prefs.ShareOptionsStore
import io.github.saltboard.data.repository.ActivityExtrasRepository
import io.github.saltboard.data.repository.GarminRepository
import io.github.saltboard.data.repository.ShareExporter
import io.github.saltboard.data.repository.loadPart
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * State of the Share screen: the activity's [content] (null while loading), the [options] and which secondary
 * metrics the user swapped in ([metricOrder], indexes into [ShareContent.metrics]).
 */
data class ShareUiState(
    val content: ShareContent? = null,
    val options: ShareOptions = ShareOptions(),
    val metricOrder: List<Int> = listOf(0, 1, 2),
    val failed: Boolean = false,
    /** Where the last "Save image" or "Share…" stands; the screen reports the result once. */
    val export: ShareExport = ShareExport.Idle,
    /** "Surf mode" (docs/ux-art.md §4): the tropical scene wherever the activity was. */
    val surfMode: Boolean = false,
    /** "Show Saltboard" on the image. */
    val showBrand: Boolean = true,
)

/** Where the rendered image goes: a copy in Pictures, or the Android share sheet. */
sealed interface ShareTarget {
    data object Pictures : ShareTarget

    /** The share sheet titled [chooserTitle], with the text [summary] apps may use as alt text. */
    data class Sheet(val summary: String, val chooserTitle: String) : ShareTarget
}

/** The state of an export ([ShareViewModel.export]). */
sealed interface ShareExport {
    /** Nothing running or left to report. */
    data object Idle : ShareExport

    /** Writing the image; another tap is ignored meanwhile. */
    data object Running : ShareExport

    /** Saved to Pictures: the screen says so. */
    data object Saved : ShareExport

    /** The share file is written: the screen starts [chooser]. */
    data class Ready(val chooser: Intent) : ShareExport

    /** The image could not be written: the screen says so. */
    data object Failed : ShareExport
}

/**
 * Loads one activity for sharing from the same caches as the detail screen (summary, details for the track, the
 * parsed FIT file for the device model and runs) and keeps the options, remembered per sport. The screen renders
 * the image; [export] hands it over through [exporter] in [viewModelScope], so a rotation does not cancel a save.
 * Nothing is uploaded. "Surf mode" and "Show Saltboard" are app settings: read from their flows
 * into the state and written through their setters.
 */
class ShareViewModel(
    private val activityId: Long,
    private val repository: GarminRepository,
    private val runsStore: ActivityExtrasRepository,
    private val optionsStore: ShareOptionsStore,
    /** Writes the rendered image to Pictures or the share file. */
    private val exporter: ShareExporter,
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

    init {
        viewModelScope.launch {
            surfMode.collect { on -> _state.update { it.copy(surfMode = on) } }
        }
        viewModelScope.launch {
            showBrand.collect { on -> _state.update { it.copy(showBrand = on) } }
        }
        viewModelScope.launch {
            val activityJob = async { loadPart { repository.activity(activityId) } }
            val detailsJob = async { loadPart { repository.activityDetails(activityId) } }
            val activity = activityJob.await()
            val details = detailsJob.await()
            val error = activity.errorOrNull ?: details.errorOrNull
            if (error?.requiresLogin == true) {
                // The executor already told SessionManager, which signs out and shows Login.
                return@launch
            }
            val summary = activity.valueOrNull
            if (summary == null) {
                _state.update { it.copy(failed = true) }
                return@launch
            }
            // The share image works without the FIT extras (offline, no file): just less detail.
            val fit = suspendRunCatching { runsStore.runs(activityId) }.getOrNull()
            val content = buildShareContent(summary, details.valueOrNull, fit, unitSystem.first())
            // Remembered per sport (the share-art motif).
            val saved = suspendRunCatching {
                optionsStore.load(ShareOptionsPolicy.storeKey(content.typeKey))
            }.getOrNull()
            var options = ShareOptionsPolicy.initial(content.typeKey, saved)
            // Without GPS there is no map to choose (3.1).
            if (!content.hasTrack) options = options.copy(mapMode = ShareMapMode.None)
            _state.update { it.copy(content = content, options = options) }
        }
    }

    private var exportJob: Job? = null

    /**
     * Hands [bitmap] to [target]: [ShareUiState.export] goes [ShareExport.Running], then
     * [ShareExport.Saved] or [ShareExport.Ready], or [ShareExport.Failed] when it could not be
     * written. A tap while an export runs is ignored: queuing it would save a duplicate or open a
     * second share sheet. Closing the screen cancels the export without reporting a failure.
     */
    fun export(bitmap: Bitmap, target: ShareTarget) {
        val content = _state.value.content ?: return
        if (exportJob?.isActive == true) return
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
        val next = change(_state.value.options)
        _state.update { it.copy(options = next) }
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
