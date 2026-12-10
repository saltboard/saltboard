// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.share

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.saltboard.core.units.UnitSystem
import io.github.saltboard.data.fit.ActivityRunsStore
import io.github.saltboard.data.network.GarminException
import io.github.saltboard.data.prefs.ShareOptionsStore
import io.github.saltboard.data.repository.GarminRepository
import io.github.saltboard.data.repository.loadPart
import kotlinx.coroutines.CancellationException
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
)

/**
 * Loads one activity for sharing from the same caches as the detail screen (summary, details for the track, the
 * parsed FIT file for the device model and runs) and keeps the options, remembered per sport. Nothing here sends
 * data anywhere: the image is rendered and handed over by the screen.
 */
class ShareViewModel(
    private val activityId: Long,
    private val repository: GarminRepository,
    private val runsStore: ActivityRunsStore,
    private val optionsStore: ShareOptionsStore,
    /** The units setting: the image uses the value at the time it is built (docs/ux-units.md 5). */
    private val unitSystem: Flow<UnitSystem> = flowOf(UnitSystem.Metric),
) : ViewModel() {
    private val _state = MutableStateFlow(ShareUiState())
    val state: StateFlow<ShareUiState> = _state.asStateFlow()

    init {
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
            val fit = try {
                runsStore.runs(activityId)
            } catch (e: CancellationException) {
                throw e
            } catch (e: GarminException) {
                null
            } catch (e: Exception) {
                null
            }
            val content = buildShareContent(summary, details.valueOrNull, fit, unitSystem.first())
            // Remembered per sport (the share-art motif).
            val saved = runCatching {
                optionsStore.load(ShareOptionsPolicy.storeKey(content.typeKey))
            }.getOrNull()
            var options = ShareOptionsPolicy.initial(content.typeKey, saved)
            // Without GPS there is no map to choose (3.1).
            if (!content.hasTrack) options = options.copy(mapMode = ShareMapMode.None)
            _state.update { it.copy(content = content, options = options) }
        }
    }

    /** Applies [change] to the options and remembers them for this sport. */
    fun update(change: (ShareOptions) -> ShareOptions) {
        val content = _state.value.content ?: return
        val next = change(_state.value.options)
        _state.update { it.copy(options = next) }
        val key = ShareOptionsPolicy.storeKey(content.typeKey)
        viewModelScope.launch { runCatching { optionsStore.save(key, next.encode()) } }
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
