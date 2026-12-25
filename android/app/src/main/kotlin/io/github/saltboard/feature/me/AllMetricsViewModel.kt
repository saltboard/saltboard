// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.me

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.saltboard.core.metric.DetailMetric
import io.github.saltboard.core.time.AppClock
import io.github.saltboard.data.prefs.Vo2HistoryDepth
import io.github.saltboard.data.repository.DayCalls
import io.github.saltboard.data.repository.GarminRepository
import java.time.LocalDate
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** The latest readings that are on the phone, on [today]. */
@Immutable
data class AllMetricsUiState(
    val today: LocalDate,
    val readings: Map<DetailMetric, MetricReading> = emptyMap(),
)

/**
 * The list of all metrics: a way to every detail, with the latest value where the phone has one. It
 * reads the cache alone, stale or not, and never asks Garmin: a list that is only passed through
 * must not cost requests, and each detail reads its own data. Until today has a value, the one an
 * earlier day left there shows, with its day.
 */
class AllMetricsViewModel(
    private val repository: GarminRepository,
    vo2Depth: Vo2HistoryDepth,
    private val clock: AppClock,
    private val compute: CoroutineDispatcher,
) : ViewModel() {
    private val _state = MutableStateFlow(AllMetricsUiState(clock.today()))
    val state: StateFlow<AllMetricsUiState> = _state.asStateFlow()

    private val loader = MeLoader(repository, vo2Depth)
    private var job: Job? = null

    /** Reads the cache again: a detail opened from the list may have brought newer values. */
    fun onVisible() {
        job?.cancel()
        job = viewModelScope.launch {
            val today = clock.today()
            var parts = MeParts(today)
            for (request in MeRequests.always + MeRequests.weighIn) {
                request.peek(repository, loader, today)?.let { parts = it.into(parts) }
            }
            val summary = repository.newestCached(today) { day ->
                DayCalls.summary.load(repository, day)?.let { DatedSummary(it, day) }
            }
            val readings = withContext(compute) { AllMetrics.readings(parts, summary) }
            _state.update { AllMetricsUiState(today, readings) }
        }
    }
}
