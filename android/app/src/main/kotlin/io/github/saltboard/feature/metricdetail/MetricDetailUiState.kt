// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.metricdetail

import io.github.saltboard.core.metric.CaloriesView
import io.github.saltboard.core.metric.DetailMetric
import io.github.saltboard.core.metric.DetailRange
import io.github.saltboard.core.metric.HISTORY_YEARS
import io.github.saltboard.core.metric.NightMinutes
import io.github.saltboard.core.metric.SleepCoach
import io.github.saltboard.core.metric.Vo2Sport
import io.github.saltboard.core.metric.Vo2Trend
import io.github.saltboard.core.ui.Section
import io.github.saltboard.data.error.GarminException
import io.github.saltboard.data.model.FitnessAge
import io.github.saltboard.data.model.WeightEntry
import io.github.saltboard.data.repository.Part
import java.time.LocalDate
import java.time.LocalTime
import java.time.temporal.ChronoUnit
import kotlin.math.ceil
import kotlin.math.floor

/**
 * Intraday chart of the selected day ("Day" card). Hours are local hours since the day's midnight.
 */
sealed interface DayChart {
    data class Line(
        val hours: List<Double>,
        val values: List<Double>,
        val areaFill: Boolean = false,
        val stepped: Boolean = false,
        val points: Boolean = false,
        /** Fixed 0..24 axis (HR, Body Battery); otherwise the data range (overnight HRV). */
        val fullDay: Boolean = true,
        val events: List<DayEvent> = emptyList(),
    ) : DayChart {
        /** The first and the last hour of the axis: whole hours around the data, or the day. */
        val axis: IntRange
            get() = if (fullDay) 0..24 else floor(hours.first()).toInt()..ceil(hours.last()).toInt()

        /** The hours with a label under the axis. */
        val labelledHours: IntProgression get() = axis step if (fullDay) 6 else 2
    }

    /** Stress: share of the day in rest / low / medium / high (percent). */
    data class StressSplit(
        val rest: Double,
        val low: Double,
        val medium: Double,
        val high: Double,
    ) : DayChart

    /** Sleep: the night's stages and bedtime / wake time. */
    data class SleepNight(
        val minutes: NightMinutes,
        val bedtime: LocalTime?,
        val wake: LocalTime?,
        /** Garmin's sleep need for the night (minutes). */
        val needMinutes: Int? = null,
    ) : DayChart
}

/** A Body Battery event: "Sleep +42" at [time]. */
data class DayEvent(val type: String, val time: LocalTime?, val impact: Int)

data class MetricDetailUiState(
    val metric: DetailMetric,
    val date: LocalDate,
    val today: LocalDate,
    val range: DetailRange,
    val history: HistoryData = HistoryData(),
    /** Calories: what [history] holds, the totals or the active part alone ([inView]). */
    val caloriesView: CaloriesView = CaloriesView.All,
    /**
     * Weight: every loaded weigh-in plus the one Garmin names before each loaded chunk
     * ([io.github.saltboard.data.model.WeightHistory.previous]); the hero picks the latest on or
     * before [date] from it ([MetricDetailMath.heroWeighIn]). Empty for other metrics.
     */
    val weighIns: List<WeightEntry> = emptyList(),
    /** Weight: the days before the loaded blocks, for the average line alone. */
    val averageDays: AverageDays = AverageDays(),
    /** Weight: the hero's backwards search for a weigh-in older than the loaded days. */
    val weighInSearch: WeighInSearchState = WeighInSearchState.Idle,
    val historyLoading: Boolean = true,
    /** How many chunks (fitness age: samples) could not be loaded and are missing on the page. */
    val failedChunks: Int = 0,
    val error: GarminException? = null,
    /**
     * The Day card of [date]: null while its request is pending, and for a metric without one
     * ([daySection]). A failure never replaces a value.
     */
    val day: Part<DayCardData>? = null,
    /**
     * A pull-to-refresh failed, for the Day card or for days of the history that stay on screen:
     * the snackbar reports it, unless the page does ([showsFailure]). Cleared when the next load of
     * the day starts.
     */
    val refreshError: GarminException? = null,
    /** Body Battery: the level of today that Today shows; null while there is none on the phone. */
    val batteryNow: BatteryNow? = null,
    /**
     * Fitness age: Garmin's full response per sampled date (components, actual and achievable age).
     */
    val fitnessAges: Map<LocalDate, FitnessAge> = emptyMap(),
    /** VO2max: the sport the user picked; null until then. The screen shows [vo2Sport]. */
    val vo2Choice: Vo2Sport? = null,
    /** VO2max: the years read before the usual history ("Show earlier"). */
    val vo2Earlier: Vo2Earlier = Vo2Earlier(),
    /**
     * The first day of every history block that was read, with or without values: tells days
     * without a value from days that are not known, so no median stands for a part of its days
     * ([Vo2History.isRead]).
     */
    val readBlocks: Set<LocalDate> = emptySet(),
    /**
     * An automatic refresh (refresh-on-return) runs behind the content: the wavy bar, never the
     * pull-to-refresh spinner over it.
     */
    val revalidating: Boolean = false,
    /** Garmin could not be reached on the last request, of this screen or another one. */
    val offline: Boolean = false,
    /**
     * The Day card of the days next to [date], kept from before or read from the cache
     * (prefetched), so the pager draws them during a swipe ([page]); a day missing here shows the
     * Day card's own placeholder.
     */
    val neighbours: Map<LocalDate, DayCardData> = emptyMap(),
) {
    /** VO2max: the sport whose estimate the hero and the chart show ([Vo2Trend.shownSport]). */
    val vo2Sport: Vo2Sport by lazy {
        Vo2Trend.shownSport(Vo2History.days(history), date, vo2Choice, showsAllVo2Years)
    }

    /** Whether the history holds any value the screen shows; VO2max also shows cycling alone. */
    val hasHistory: Boolean
        get() = history.primary.isNotEmpty() ||
            (metric == DetailMetric.Vo2Max && history.secondary.isNotEmpty())

    /** The Day card waits for its data, with nothing to show meanwhile. */
    val dayLoading: Boolean get() = day == null && MetricDetailViewModel.hasDayChart(metric)

    /** What stands in the place of the Day card (android/docs/patterns.md "Parts"). */
    val daySection: Section<DayCardData>
        get() = when (day) {
            null -> if (dayLoading) Section.Loading else Section.Hidden
            is Part.Failed -> Section.Failed(day.error)
            is Part.Loaded -> if (day.value.isEmpty) Section.Hidden else Section.Shown(day.value)
        }

    /**
     * Days of the history could not be loaded, so a missing value is unknown: "not loaded", never
     * "not synced yet" or "no readings" (docs/ux-empty-states.md section 6).
     */
    val historyIncomplete: Boolean get() = failedChunks > 0 && !historyLoading

    /** Every day of the history was read: only then is a missing value one that Garmin has not. */
    val historyComplete: Boolean get() = failedChunks == 0 && !historyLoading

    /**
     * Whether "Some days couldn't load" stands over the history. Not next to a failed Day card,
     * whose message and Retry are for both: one failure, one card.
     */
    val showsPartialHistory: Boolean
        get() = historyIncomplete && day !is Part.Failed

    /**
     * [refreshError] once it is known where the page says it: while the Day card is a placeholder,
     * its own failure can still come ([showsFailure]).
     */
    val reportedError: GarminException? get() = refreshError.takeUnless { dayLoading }

    /** The page itself says that something failed, with Retry. */
    val showsFailure: Boolean get() = day is Part.Failed || showsPartialHistory

    val isToday: Boolean get() = date == today

    val canGoBack: Boolean get() = date.isAfter(oldest)

    /** The oldest day the screen goes back to (3 years, as Today). */
    val oldest: LocalDate get() = today.minusYears(HISTORY_YEARS.toLong())

    /** The pager's page of [oldest]; today is page 0. */
    val maxPage: Int get() = ChronoUnit.DAYS.between(oldest, today).toInt()

    /**
     * The page of [day] in the day pager: this state on the shown day; on another day the same
     * history, range and settings with that day's Day card from [neighbours] (its placeholder
     * when it is not there), the Weight hero's line from the loaded weigh-ins and no error.
     * Built from memory only, so a swipe never waits for the network.
     */
    fun page(day: LocalDate): MetricDetailUiState {
        if (day == date) return this
        val searching = metric == DetailMetric.Weight &&
            MetricDetailMath.heroWeighIn(weighIns, day) == null
        return copy(
            date = day,
            day = neighbours[day]?.let { Part.Loaded(it) },
            refreshError = null,
            weighInSearch = if (searching) {
                WeighInSearchState.Searching
            } else {
                WeighInSearchState.Idle
            },
            neighbours = emptyMap(),
        )
    }
}

/**
 * What the Day card of a day shows: the intraday [chart] (null: no chart) and, for Sleep, Garmin's
 * Sleep [coach] (docs/ux-sleep-coach.md) from the same response, without a request of its own.
 */
data class DayCardData(val chart: DayChart?, val coach: SleepCoach? = null) {
    /** Garmin answered, but has nothing to draw. */
    val isEmpty: Boolean get() = chart == null && coach == null
}
