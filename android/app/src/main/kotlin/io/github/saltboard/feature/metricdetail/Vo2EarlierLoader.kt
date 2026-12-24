// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.metricdetail

import io.github.saltboard.core.metric.Vo2Blocks
import io.github.saltboard.core.time.DateRange
import io.github.saltboard.data.error.GarminException
import io.github.saltboard.data.prefs.Vo2HistoryDepth
import io.github.saltboard.data.repository.GarminRepository
import io.github.saltboard.data.repository.loadPart
import java.time.LocalDate
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * The years of VO2max before the usual history (docs/ux-fitness-metrics.md section 3), into
 * [MetricDetailUiState.vo2Earlier] and the history of [state]:
 *
 * - [restore] brings back what was read before, down to the remembered [depth], from the cache
 *   alone: a settled year is never requested again.
 * - [showEarlier] reads one more year, newest block first, one request at a time, as quiet reads
 *   ([GarminRepository.quietly]). The first failure, a 429 included, stops it; the blocks that
 *   arrived stay, count for the [depth], and the next tap goes on from there. While the screen is
 *   hidden ([onHidden]) no further request starts; the read goes on when it is visible again.
 *
 * Each of them changes [state] once, at its end, so the chart's axis and the hero's yearly change
 * do not move with every block. Neither belongs to the shown day, so a day change does not stop it.
 */
internal class Vo2EarlierLoader(
    private val repository: GarminRepository,
    private val state: MutableStateFlow<MetricDetailUiState>,
    private val scope: CoroutineScope,
    /** Null in tests that do not look at it: nothing is remembered. */
    private val depth: Vo2HistoryDepth?,
) {
    private var job: Job? = null
    private var restored = false

    /** False while the screen or the app is away. */
    private val visible = MutableStateFlow(true)

    /** What a read has collected so far: the history and its [blocks]' first days. */
    private class Found(val history: HistoryData, val blocks: Set<LocalDate>)

    /** On the All range, once per screen: the remembered years from the cache. */
    fun restore() {
        if (restored || !state.value.showsAllVo2Years) return
        restored = true
        job = scope.launch {
            val oldest = depth?.oldestRead() ?: return@launch
            val blocks = Vo2Blocks.between(oldest, Vo2History.readFrom(state.value))
            var found: Found? = null
            for (block in blocks) {
                // A block no longer in the cache ends it: "Show earlier" reads on from there.
                val history = repository.cachedOnly { fetch(block) } ?: break
                found = found + (history to block)
            }
            publish(found, error = null)
        }
    }

    fun onVisible() {
        visible.value = true
    }

    fun onHidden() {
        visible.value = false
    }

    /**
     * "Show earlier": one more year before what is loaded. Ignored while a read or the load of the
     * usual history runs.
     */
    fun showEarlier() {
        if (job?.isActive == true || state.value.historyLoading) return
        state.update { it.copy(vo2Earlier = it.vo2Earlier.copy(loading = true, error = null)) }
        val session = depth?.session()
        job = scope.launch {
            var found: Found? = null
            var error: GarminException? = null
            for (block in Vo2History.nextBlocks(state.value)) {
                visible.first { it }
                val part = loadPart { repository.quietly { fetch(block) } }
                error = part.errorOrNull
                val history = part.valueOrNull ?: break
                found = found + (history to block)
                if (session != null) depth?.remember(block.start, session)
            }
            publish(found, error)
        }
    }

    private suspend fun fetch(block: DateRange): HistoryData =
        HistoryMappers.fromMaxMet(repository.maxMetrics(block))

    private operator fun Found?.plus(next: Pair<HistoryData, DateRange>): Found {
        val (history, block) = next
        return Found(
            if (this == null) history else this.history + history,
            this?.blocks.orEmpty() + block.start,
        )
    }

    private fun publish(found: Found?, error: GarminException?) = state.update {
        it.copy(
            history = if (found == null) it.history else it.history + found.history,
            readBlocks = it.readBlocks + found?.blocks.orEmpty(),
            vo2Earlier = Vo2Earlier(
                readFrom = listOfNotNull(found?.blocks?.min(), it.vo2Earlier.readFrom).minOrNull(),
                loading = false,
                error = error,
            ),
        )
    }
}
