// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.metricdetail

import io.github.saltboard.core.metric.DetailMetric
import io.github.saltboard.core.metric.FitnessMath
import io.github.saltboard.core.metric.HistorySource
import io.github.saltboard.core.metric.Vo2Trend
import io.github.saltboard.core.time.AppClock
import io.github.saltboard.core.time.DateRange
import io.github.saltboard.data.error.GarminException
import io.github.saltboard.data.model.FitnessAge
import io.github.saltboard.data.model.WeightEntry
import io.github.saltboard.data.repository.DayCalls
import io.github.saltboard.data.repository.GarminRepository
import io.github.saltboard.data.repository.WeighInLookup
import io.github.saltboard.data.repository.WeighInSearch
import io.github.saltboard.data.repository.loadPart
import io.github.saltboard.feature.metricdetail.MetricDetailViewModel.Companion.hasDayChart
import java.time.LocalDate
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * The history part of [MetricDetailViewModel]: loads the history chunks (and the fitness-age
 * samples) of the shown window into [state], runs the hero's backwards searches (Weight, VO2max)
 * and reads the chunks of neighbouring days from the cache. It keeps which chunks and samples are
 * loaded and when their live data was fetched, so refresh-on-return refetches only the stale ones
 * ([dropStale]). Its jobs run in the ViewModel's [scope]; [onQuiet] reports a quiet (automatic)
 * history load to the ViewModel, and [onDayLoaded] is called when a load leaves the shown day's
 * own part loaded.
 */
internal class MetricHistoryLoader(
    private val repository: GarminRepository,
    private val clock: AppClock,
    private val state: MutableStateFlow<MetricDetailUiState>,
    private val scope: CoroutineScope,
    private val onQuiet: (Boolean) -> Unit,
    private val onDayLoaded: (LocalDate) -> Unit,
) {
    /** The metric of [state]: a screen shows one metric for its whole life. */
    private val metric: DetailMetric = state.value.metric

    private val loadedChunks = mutableSetOf<DateRange>()

    /**
     * Weight: what each backwards search answered, by its end and the first day it covers, not
     * asked again: [WeighInSearchState.Idle] when it found a weigh-in (now in the loaded
     * weigh-ins), [WeighInSearchState.None] when not. The first day follows the selected day
     * ([WeighInSearch.lookBackStart]), so an earlier day with the same end, which looks further
     * back, searches again.
     */
    private val searchAnswers = mutableMapOf<Pair<LocalDate, LocalDate>, WeighInSearchState>()

    /** Weight: the days before the chunks that the average line counts. */
    private val averageDays = AverageDaysLoader(repository, state, scope)

    /** Fitness age: sample dates already fetched (past days are final and cached forever). */
    private val loadedSamples = mutableSetOf<LocalDate>()
    private var historyJob: Job? = null

    /**
     * What is read apart from the history load, one per metric: the backwards search for the hero
     * of Weight and VO2max, and the compared days of the others.
     */
    private var searchJob: Job? = null

    /**
     * Fetch time of each loaded chunk's / sample's live data (null = final). A stale one keeps its
     * entry while it is fetched again.
     */
    private val chunkAges = mutableMapOf<DateRange, Long?>()
    private val sampleAges = mutableMapOf<LocalDate, Long?>()

    /**
     * Fetches the chunks of the current window that are not loaded (all of them with [refresh], a
     * pull). A chunk that cannot be loaded is missing on the page, unless it was read before: its
     * days then stay, and only a pull reports it ([MetricDetailUiState.refreshError]). [quiet] = an
     * automatic refresh: no loading state over the content, and it can only clear earlier failures.
     */
    fun loadHistory(refresh: Boolean, quiet: Boolean = false) {
        if (metric.source == HistorySource.FitnessAgeWeekly) {
            loadFitnessAgeSamples(refresh, quiet)
            return
        }
        historyJob?.cancel()
        val s = state.value
        val today = clock.today()
        val window = MetricDetailMath.fetchWindow(s.date, s.range, metric)
        val allChunks = MetricDetailMath.chunks(window, metric.source.chunkDays, today)
        val chunks = allChunks.filter { refresh || it !in loadedChunks }
        // Weight: where the backwards search starts when the chunks hold no weigh-in for the hero:
        // the same end as Me's weight row for the day, so the two share their blocks.
        val searchEnd = WeighInSearch.endBefore(s.date)
        if (chunks.isEmpty()) {
            if (!quiet) {
                state.update { it.copy(historyLoading = false, failedChunks = 0, error = null) }
            }
            searchOlder(searchEnd, refresh)
            if (!hasDayChart(metric)) onDayLoaded(s.date)
            return
        }
        if (quiet) {
            setQuiet(history = true)
        } else {
            startHistoryLoad(today)
        }
        historyJob = scope.launch {
            try {
                val failures = Failures()
                for (chunk in chunks) {
                    try {
                        val fetched = repository.withDataAge { fetchChunk(chunk, refresh) }
                        // Drawn with the chunk when they are cached, so the line does not move.
                        val before = averageDays.cached(state.value.withChunk(chunk, fetched.value))
                        loadedChunks += chunk
                        chunkAges[chunk] = fetched.updatedAtMillis
                        addChunk(chunk, fetched.value, before)
                    } catch (e: GarminException) {
                        // A lost login: SessionManager signs out (reported by the executor).
                        if (e.requiresLogin) return@launch
                        failures.add(e, listOf(isKnown(chunk)))
                    }
                }
                finish(failures, quiet, refresh)
                // After the history is shown: only the hero waits for the search.
                if (failures.missing == 0) searchOlder(searchEnd, refresh)
                if (!hasDayChart(metric)) onDayLoaded(s.date)
            } finally {
                if (quiet) setQuiet(history = false)
            }
        }
    }

    /**
     * What waits until the chart is there: the hero's backwards search (Weight from [searchEnd],
     * VO2max before the range's chunks), the days before the chunks that Weight's average line
     * counts, or the days the range is compared with.
     */
    private fun searchOlder(searchEnd: LocalDate, refresh: Boolean) {
        searchOlderWeighIn(searchEnd, refresh)
        averageDays.load()
        searchOlderVo2Change()
        loadComparedDays()
    }

    /**
     * The blocks of [MetricDetailMath.comparedWindow] before the chart's, newest first, in a job of
     * their own: only the line about the change waits for them. They are settled, so the cache
     * answers when it can; the others are quiet reads ([GarminRepository.quietly]): a 429, or a
     * running cooldown, fails at once without a retry or a sync-status message, and any failure
     * leaves the line out until the next load.
     */
    private fun loadComparedDays() {
        val s = state.value
        val window = MetricDetailMath.comparedWindow(metric, s.date, s.range) ?: return
        searchJob?.cancel()
        val older = MetricDetailMath.chunks(window, metric.source.chunkDays, clock.today())
            .filter { it !in loadedChunks }
        if (older.isEmpty()) return
        searchJob = scope.launch {
            for (chunk in older) {
                val loaded = loadPart {
                    repository.quietly { fetchChunk(chunk, refresh = false) }
                }.valueOrNull ?: break
                loadedChunks += chunk
                addChunk(chunk, loaded)
            }
        }
    }

    /**
     * Weight: Garmin's `previousDateWeight` reaches only ~31 days before the loaded chunks, so when
     * the loaded weigh-ins have none on or before the selected day, an older one comes from the
     * [WeighInSearch] up to [end] (the day before the selected day's 28-day bucket, as on Me's
     * weight row, so either screen finds the other's blocks in the cache), in its own job: the
     * chart, the range's numbers and the refresh indicator never wait for it, only the hero
     * updates when it answers. A search that answered
     * ([searchAnswers]) is not asked again unless [refresh]; its blocks are settled, so even a
     * [refresh] reads them from the cache. The blocks it has to fetch are quiet reads
     * ([GarminRepository.quietly]): a 429, or a running cooldown, fails at once without a retry or
     * a sync-status message, and the hero shows the failure with its own Retry
     * ([retryWeighInSearch]).
     */
    fun searchOlderWeighIn(end: LocalDate, refresh: Boolean) {
        if (metric != DetailMetric.Weight) return
        cancelWeighInSearch()
        val s = state.value
        val key = end to WeighInSearch.lookBackStart(s.date)
        val answer = when {
            MetricDetailMath.heroWeighIn(s.weighIns, s.date) != null -> WeighInSearchState.Idle
            refresh -> null
            else -> searchAnswers[key]
        }
        if (answer != null) {
            state.update { it.copy(weighInSearch = answer) }
            return
        }
        state.update { it.copy(weighInSearch = WeighInSearchState.Searching) }
        searchJob = scope.launch {
            val found = repository.quietly {
                WeighInSearch(repository)
                    .latestUpTo(end, coverFrom = key.second, today = clock.today())
            }
            when (found) {
                is WeighInLookup.Found -> {
                    searchAnswers[key] = WeighInSearchState.Idle
                    state.update {
                        it.copy(
                            weighIns = it.weighIns + found.weighIn,
                            weighInSearch = WeighInSearchState.Idle,
                        )
                    }
                }

                WeighInLookup.None -> {
                    searchAnswers[key] = WeighInSearchState.None
                    state.update { it.copy(weighInSearch = WeighInSearchState.None) }
                }

                is WeighInLookup.Failed ->
                    state.update { it.copy(weighInSearch = WeighInSearchState.Failed) }
            }
        }
    }

    /**
     * A user history load starts: the loading state over the content, and the Weight hero's search
     * answers again for the new days.
     */
    private fun startHistoryLoad(today: LocalDate) {
        cancelWeighInSearch()
        state.update {
            it.copy(
                historyLoading = true,
                failedChunks = 0,
                error = null,
                today = today,
                weighInSearch = WeighInSearchState.Idle,
            )
        }
    }

    /** Weight: stops a running search, so it never reports into the hero of other days. */
    private fun cancelWeighInSearch() {
        if (metric == DetailMetric.Weight) searchJob?.cancel()
    }

    /**
     * VO2max: the hero's last integer change ([FitnessMath.vo2Status]) counts within
     * [FitnessMath.LAST_CHANGE_DAYS] before the shown date, and its median change compares
     * [Vo2Trend.COMPARED_DAYS] days; both can reach past the range's chunks. The blocks before them
     * are read newest first, one at a time: always those of the compared days, and further back,
     * to the 12 months, only while the last change or the shown sport is open ([needsVo2Search]).
     * The search follows the Running / Cycling toggle. It runs in its own job like the weigh-in
     * search, so the chart never waits for it, only the hero updates. The blocks are settled and
     * come from the cache when they can; the others are quiet reads ([GarminRepository.quietly]):
     * a 429, or a running cooldown, fails at once without a retry or a sync-status message, and any
     * failure stops the search until the next load.
     */
    fun searchOlderVo2Change() {
        if (metric != DetailMetric.Vo2Max) return
        searchJob?.cancel()
        val s = state.value
        val loadedFrom = MetricDetailMath.chunks(
            MetricDetailMath.fetchWindow(s.date, s.range, metric),
            metric.source.chunkDays,
            clock.today(),
        ).minOfOrNull { it.start } ?: return
        val from = s.date.minusDays(FitnessMath.LAST_CHANGE_DAYS.toLong())
        if (!from.isBefore(loadedFrom)) return
        val comparedFrom = DateRange.lastDays(s.date, Vo2Trend.COMPARED_DAYS).start
        val older = MetricDetailMath.chunks(
            DateRange(from, loadedFrom.minusDays(1)),
            metric.source.chunkDays,
            clock.today(),
        )
        searchJob = scope.launch {
            var rest = older.filter { it !in loadedChunks }
            while (rest.isNotEmpty()) {
                val chunk = rest.first()
                val compared = !chunk.endInclusive.isBefore(comparedFrom)
                if (!compared && !needsVo2Search()) break
                val loaded = loadPart {
                    repository.quietly { fetchChunk(chunk, refresh = false) }
                }.valueOrNull
                rest = if (loaded == null) emptyList() else rest.drop(1)
                if (loaded != null) {
                    loadedChunks += chunk
                    addChunk(chunk, loaded)
                }
            }
        }
    }

    /**
     * True while the loaded VO2max history has no running estimate on or before the shown date (so
     * whether running is over, and cycling takes its place, is not known yet), or no last change
     * of the shown sport (see [searchOlderVo2Change]).
     */
    private fun needsVo2Search(): Boolean {
        val s = state.value
        if (s.history.primary.keys.none { !it.isAfter(s.date) }) return true
        val estimates = MetricDetailMath.vo2Estimates(s.history, s.vo2Sport)
        return FitnessMath.vo2Status(estimates, s.date)?.step == null
    }

    /**
     * The state after a history load: a user load reports its failures; a quiet one only clears
     * earlier failures it fixed (it never turns a working chart into an error).
     */
    private fun finished(
        state: MetricDetailUiState,
        quiet: Boolean,
        failed: Int,
        error: GarminException?,
    ): MetricDetailUiState = when {
        !quiet -> state.copy(historyLoading = false, failedChunks = failed, error = error)
        state.failedChunks == 0 -> state
        failed == 0 -> state.copy(failedChunks = 0, error = null)
        else -> state.copy(failedChunks = minOf(state.failedChunks, failed))
    }

    /**
     * The page has every day of [chunk]. The block of today ends a day later after midnight: what
     * was read of it the day before does not hold the new day.
     */
    private fun isKnown(chunk: DateRange) = chunk in loadedChunks || chunk in chunkAges

    /** What a history load could not bring. */
    private class Failures {
        /** How many chunks or samples the page is without, and why the last of them failed. */
        var missing = 0
            private set
        var error: GarminException? = null
            private set

        /** Why chunks or samples that the page has could not be renewed. */
        var notRenewed: GarminException? = null
            private set

        /** [failure] of one or more chunks or samples; [known]: whether the page has each. */
        fun add(failure: GarminException, known: List<Boolean>) {
            if (true in known) notRenewed = failure
            if (false in known) error = failure
            missing += known.count { !it }
        }
    }

    /**
     * Ends a history load. A pull ([refresh]) reports what it could not renew, once for the whole
     * page: the Day card may have failed before.
     */
    private fun finish(failures: Failures, quiet: Boolean, refresh: Boolean) = state.update {
        finished(it, quiet, failures.missing, failures.error).copy(
            refreshError = it.refreshError ?: failures.notRenewed.takeIf { refresh },
        )
    }

    /**
     * Fitness age history (ux-fitness-metrics.md section 1): one request per weekly sample, newest
     * first, one at a time, drawn as they arrive. A 429 stops the fill (the chart keeps what
     * loaded, plus a Retry note when a sample is missing). Failures count as in [loadHistory].
     */
    private fun loadFitnessAgeSamples(refresh: Boolean, quiet: Boolean) {
        historyJob?.cancel()
        val s = state.value
        val today = clock.today()
        val dates = FitnessMath.weeklySampleDates(MetricDetailMath.window(s.date, s.range))
            .filter { !it.isAfter(today) && (refresh || it !in loadedSamples) }
        if (dates.isEmpty()) {
            if (!quiet) {
                state.update { it.copy(historyLoading = false, failedChunks = 0, error = null) }
            }
            onDayLoaded(s.date)
            return
        }
        if (quiet) {
            setQuiet(history = true)
        } else {
            state.update {
                it.copy(historyLoading = true, failedChunks = 0, error = null, today = today)
            }
        }
        historyJob = scope.launch {
            try {
                val failures = Failures()
                for ((i, date) in dates.withIndex()) {
                    try {
                        val fetched = repository.withDataAge {
                            DayCalls.fitnessAge.load(repository, date, refresh)
                        }
                        loadedSamples += date
                        sampleAges[date] = fetched.updatedAtMillis
                        addSample(date, fetched.value)
                    } catch (e: GarminException) {
                        // A lost login: SessionManager signs out (reported by the executor).
                        if (e.requiresLogin) return@launch
                        val stopped = e is GarminException.RateLimited
                        val left = if (stopped) dates.drop(i) else listOf(date)
                        failures.add(e, left.map { it in sampleAges })
                        if (stopped) break
                    }
                }
                finish(failures, quiet, refresh)
                onDayLoaded(s.date)
            } finally {
                if (quiet) setQuiet(history = false)
            }
        }
    }

    /**
     * Adds what was [loaded] for the days of [chunk] to the state, with the days [before] it that
     * the average line counts.
     */
    private fun addChunk(chunk: DateRange, loaded: Chunk, before: AverageDays? = null) {
        state.update {
            val next = it.withChunk(chunk, loaded)
            if (before == null) next else next.copy(averageDays = next.averageDays + before)
        }
    }

    /** This state with the history and weigh-ins [loaded] for the days of [chunk]. */
    private fun MetricDetailUiState.withChunk(chunk: DateRange, loaded: Chunk) = copy(
        history = history + loaded.history,
        weighIns = (weighIns + loaded.weighIns).distinctBy { e -> e.date to e.weight },
        readBlocks = readBlocks + chunk.start,
    )

    /** Adds the fitness-age sample [age] of [date] to the history, when it has a value. */
    private fun addSample(date: LocalDate, age: FitnessAge?) {
        val value = age?.fitnessAge?.takeIf { it > 0.0 } ?: return
        state.update {
            it.copy(
                history = it.history + HistoryData(primary = mapOf(date to value)),
                fitnessAges = it.fitnessAges + (date to age),
            )
        }
    }

    /** One loaded chunk: its history and, for Weight, its weigh-ins for the hero. */
    private data class Chunk(
        val history: HistoryData,
        val weighIns: List<WeightEntry> = emptyList(),
    )

    private suspend fun fetchChunk(chunk: DateRange, refresh: Boolean): Chunk =
        when (metric.source) {
            HistorySource.DailySummaries -> Chunk(
                HistoryMappers.fromDailySummaries(
                    metric,
                    repository.dailySummaries(chunk, refresh),
                ),
            )

            HistorySource.Hrv -> Chunk(
                HistoryMappers.fromHrv(repository.hrvSummaries(chunk, refresh)),
            )

            HistorySource.Sleep -> Chunk(
                HistoryMappers.fromSleep(repository.sleepSummaries(chunk, refresh)),
            )

            // weightHistory, not weighIns: the weigh-in before the chunk is the hero's when the
            // loaded days have none (LatestWeighIn's sources).
            HistorySource.Weight -> repository.weightHistory(chunk, refresh).let {
                Chunk(
                    HistoryMappers.fromWeighIns(it.entries),
                    it.entries + listOfNotNull(it.previous),
                )
            }

            HistorySource.MaxMet -> Chunk(
                HistoryMappers.fromMaxMet(repository.maxMetrics(chunk, refresh)),
            )

            // Loaded per sample, see loadFitnessAgeSamples.
            HistorySource.FitnessAgeWeekly -> Chunk(HistoryData())
        }

    /**
     * Fitness age: the sample of [date] from the cache alone into the history, so the hero of a
     * neighbouring day shows its own value during a swipe.
     */
    suspend fun peekSample(date: LocalDate) {
        if (date in loadedSamples) return
        val fetched = repository.withDataAge {
            repository.cachedOnly { listOf(DayCalls.fitnessAge.load(repository, date)) }
        }
        val sample = fetched.value ?: return
        if (date in loadedSamples) return
        loadedSamples += date
        sampleAges[date] = fetched.updatedAtMillis
        addSample(date, sample.single())
    }

    /**
     * The history chunks of [date]'s window that are not loaded, and the days before them that
     * Weight's average line counts, from the cache alone, so the History card of that day is drawn
     * in full during a swipe; a chunk not cached is left to the day's own load.
     */
    suspend fun peekHistory(date: LocalDate) {
        if (metric.source == HistorySource.FitnessAgeWeekly) return
        val range = state.value.range
        val shown = MetricDetailMath.fetchWindow(date, range, metric)
        val compared = MetricDetailMath.comparedWindow(metric, date, range)
        val window = DateRange(minOf(shown.start, compared?.start ?: shown.start), date)
        val chunks = MetricDetailMath.chunks(window, metric.source.chunkDays, clock.today())
        for (chunk in chunks.filter { it !in loadedChunks }) {
            val fetched = repository.withDataAge {
                repository.cachedOnly { fetchChunk(chunk, refresh = false) }
            }
            val loaded = fetched.value
            // A load of the shown day may have brought it meanwhile.
            if (loaded != null && chunk !in loadedChunks) {
                loadedChunks += chunk
                chunkAges[chunk] = fetched.updatedAtMillis
                addChunk(chunk, loaded)
            }
        }
        averageDays.peek(date)
    }

    /** A history load is running. */
    val isLoading: Boolean get() = historyJob?.isActive == true

    /** Stops the running history load and the hero's search (the shown day changes). */
    fun cancel() {
        historyJob?.cancel()
        searchJob?.cancel()
    }

    /**
     * Forgets the loaded chunks and samples whose live data is stale, so the next [loadHistory]
     * fetches them again; true when there were any. Their ages stay: if the quiet refetch fails,
     * the next return tries again.
     */
    fun dropStale(): Boolean {
        val staleChunks = chunkAges
            .filter { (chunk, age) -> repository.isStale(age, chunk.endInclusive) }
            .keys
        loadedChunks -= staleChunks
        val staleSamples = sampleAges.filter { (date, age) -> repository.isStale(age, date) }.keys
        loadedSamples -= staleSamples
        return staleChunks.isNotEmpty() || staleSamples.isNotEmpty()
    }

    private fun setQuiet(history: Boolean) = onQuiet(history)
}
