// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.metricdetail

import io.github.saltboard.core.metric.BodyCompositionMath
import io.github.saltboard.core.metric.CompositionMetric
import io.github.saltboard.core.metric.DetailMetric
import io.github.saltboard.core.time.DateRange
import io.github.saltboard.data.repository.GarminRepository
import io.github.saltboard.data.repository.loadPart
import java.time.LocalDate
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/*
 * Weight: the days just before the loaded history blocks (docs/ux-metric-detail.md "Weight").
 * The first averages of a range that starts early in a block reach back into the block before,
 * which the range itself does not need.
 */

/**
 * Weigh-ins read for the average line alone: [history] holds those of the days [read]. They stay
 * apart from [MetricDetailUiState.history] and [MetricDetailUiState.readBlocks], so nothing else
 * counts them and a few days never pass for a whole block.
 */
data class AverageDays(
    val history: HistoryData = HistoryData(),
    val read: Set<LocalDate> = emptySet(),
) {
    operator fun plus(other: AverageDays) = AverageDays(history + other.history, read + other.read)
}

/**
 * The days before the blocks of the shown range that its averages of [value] count, at most
 * [BodyCompositionMath.TREND_DAYS] − 1: from the first day that the average of the range's first
 * weigh-in with the value covers to the day before the blocks. Every weigh-in has a weight, so the
 * days of the weight hold those of the other values. Null when there are none, when the block that
 * holds them was read, when the range has fewer than two such weigh-ins, which are never a line,
 * and for every other metric.
 */
internal fun MetricDetailUiState.daysBeforeBlocks(
    value: CompositionMetric = CompositionMetric.Weight,
): DateRange? {
    if (metric != DetailMetric.Weight) return null
    val shown = MetricDetailMath.window(date, range)
    val weighIns = MetricDetailMath.compositionValues(history, value).keys.filter { it in shown }
    if (weighIns.size < 2) return null
    val from = DateRange.lastDays(weighIns.min(), BodyCompositionMath.TREND_DAYS).start
    val blocks = MetricDetailMath.fetchWindow(date, range, metric)
        .let { MetricDetailMath.chunks(it, metric.source.chunkDays, today) }
    val start = blocks.minOf { it.start }
    if (!from.isBefore(start)) return null
    val before = DateRange(from, start.minusDays(1))
    val known = MetricDetailMath.chunks(before, metric.source.chunkDays, today)
        .all { it.start in readBlocks }
    return before.takeUnless { known }
}

/** [daysBeforeBlocks] while they are not all read; else null. */
internal fun MetricDetailUiState.unreadAverageDays(
    value: CompositionMetric = CompositionMetric.Weight,
): DateRange? = daysBeforeBlocks(value)
    ?.takeUnless { averageDays.read.containsAll(it.days()) }

/**
 * Whether every day that the average line of [value] in the range counts was read. Only then is a
 * missing line one that the weigh-ins do not give.
 */
internal fun MetricDetailUiState.isAverageRead(
    value: CompositionMetric = CompositionMetric.Weight,
): Boolean = MetricDetailMath.isRangeRead(this) && unreadAverageDays(value) == null

/** The values of [metric] that the average line counts: the history and [daysBeforeBlocks]. */
internal fun MetricDetailUiState.averagedValues(metric: CompositionMetric): Map<LocalDate, Double> {
    val values = MetricDetailMath.compositionValues(history, metric)
    val before = daysBeforeBlocks(metric) ?: return values
    return values + MetricDetailMath.compositionValues(averageDays.history, metric)
        .filterKeys { it in before }
}

/**
 * The weigh-ins of [days] for the average line. The repository asks in its aligned buckets, and
 * the one that holds the day after [days] is in the cache with the block that starts there, so at
 * most one bucket is left to ask for; the block before finds it in the cache later.
 */
internal suspend fun GarminRepository.averageDays(days: DateRange): AverageDays =
    AverageDays(HistoryMappers.fromWeighIns(weighIns(days)), days.days().toSet())

/** Reads [unreadAverageDays] into [state]; they are settled, so a cached answer is final. */
internal class AverageDaysLoader(
    private val repository: GarminRepository,
    private val state: MutableStateFlow<MetricDetailUiState>,
    private val scope: CoroutineScope,
) {
    /**
     * Reads the days that the shown range misses, after its chart is there and in a job of its own.
     * A quiet read ([GarminRepository.quietly]): a 429, or a running cooldown, fails at once
     * without a retry or a sync-status message, and any failure leaves the line as it is until the
     * next load. A change of the day does not cancel it: the days serve the ranges next to it too.
     */
    fun load() {
        val shown = state.value
        val days = shown.unreadAverageDays() ?: return
        scope.launch {
            val read = loadPart { repository.quietly { repository.averageDays(days) } }
                .valueOrNull ?: return@launch
            add(read)
            // The pages beside the shown one count a day more or less.
            peek(shown.date.minusDays(1))
            peek(shown.date.plusDays(1))
        }
    }

    /** The days that the page of [date] misses, from the cache alone. */
    suspend fun peek(date: LocalDate) {
        cached(state.value.copy(date = date))?.let(::add)
    }

    /** What the cache has of the days that [page] misses; null when it misses none or has none. */
    suspend fun cached(page: MetricDetailUiState): AverageDays? {
        val days = page.unreadAverageDays() ?: return null
        return repository.cachedOnly { repository.averageDays(days) }
    }

    private fun add(read: AverageDays) = state.update {
        it.copy(averageDays = it.averageDays + read)
    }
}
