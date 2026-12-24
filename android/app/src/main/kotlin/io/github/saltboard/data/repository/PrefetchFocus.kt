// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.data.repository

import io.github.saltboard.core.metric.FitnessMath
import io.github.saltboard.core.metric.Vo2Blocks
import io.github.saltboard.core.time.DateRange
import java.time.LocalDate
import kotlinx.coroutines.flow.Flow

/*
 * The public side of prefetch (android/docs/architecture.md section 10): what a screen reports
 * ([PrefetchFocus]) and hears back ([PrefetchItem]) through a [PrefetchFocusSink]. The queue, its
 * rules and planner stay inside `data.prefetch`.
 */

/** What the user looks at. Screens report it; ViewModels never prefetch themselves. */
sealed interface PrefetchFocus {
    /** The Today pager shows [date], with the cards that read [calls] ([DayCalls.forCards]). */
    data class Day(val date: LocalDate, val calls: List<DayCall<*>> = DayCalls.all) : PrefetchFocus

    /**
     * Trends shows the week or month [range]; [kind] says how to step to the neighbours.
     * [otherLength] is the month or week a tap on the other length opens.
     */
    data class Period(
        val range: DateRange,
        val kind: PeriodKind,
        val otherLength: DateRange? = null,
    ) : PrefetchFocus

    /**
     * A metric detail shows [date]; [call] is the request of that day its page needs beyond the
     * history it has loaded (the Day card's, or the fitness age of the day).
     */
    data class MetricDay(val date: LocalDate, val call: DayCall<*>) : PrefetchFocus

    /**
     * Me shows the VO2max history read back to [readFrom]: the rest of the usual years, which its
     * chart draws and the detail it opens reads too, is still missing. One focus is good for a
     * year; Me reports the next one while there can be earlier estimates.
     */
    data class Vo2Years(val readFrom: LocalDate) : PrefetchFocus

    /** Me does not have [part] of the past yet, which its cards further down need. */
    data class MeHistory(val part: MeHistoryPart) : PrefetchFocus
}

/** What the cards of Me below the first ones are built from, each read once. */
enum class MeHistoryPart {
    /** The days and nights the last weeks are compared with ([ScreenRequests.comparedBefore]). */
    Compared,

    /** The daily summaries of the own months ([SummaryPages]). */
    Months,

    /** The fitness ages of half a year that Me compares ([FitnessMath.comparedSampleDates]). */
    FitnessAges,
}

enum class PeriodKind {
    Week,
    Month,
    ;

    /** The other length Trends can show. */
    val other: PeriodKind get() = if (this == Week) Month else Week
}

/** One unit of prefetch work; its parts are the repository calls a screen makes for it. */
sealed interface PrefetchItem {
    /**
     * The parts of `day(date)` that the shown cards of Today read, [calls] (the 28-day context
     * buckets are shared and usually cached).
     */
    data class Day(val date: LocalDate, val calls: List<DayCall<*>> = DayCalls.all) : PrefetchItem

    /**
     * The `PeriodCalls` parts of [range] with its baseline, and those its comparison period
     * [previous] is compared by (Trends loads all of them).
     */
    data class Period(val range: DateRange, val previous: DateRange) : PrefetchItem

    /** One request of a day, [call] of [date] (a metric detail's neighbouring day). */
    data class DayPart(val date: LocalDate, val call: DayCall<*>) : PrefetchItem

    /** At most a year of VO2max [blocks] ([Vo2Blocks]), newest first, one request each. */
    data class Vo2Years(val blocks: List<DateRange>) : PrefetchItem

    /** [part] of the past that Me shows on [today]. */
    data class MeHistory(val part: MeHistoryPart, val today: LocalDate) : PrefetchItem
}

/**
 * Where screens report what the user looks at, so prefetch can load what is next to it. The app's
 * sink is the app-scoped `data.prefetch.Prefetcher`; a screen uses it through a
 * [PrefetchFocusReporter].
 */
interface PrefetchFocusSink {
    /**
     * Items whose last part has just finished (fetched or already cached): screens read the ones
     * next to what they show from the cache, so a swipe draws them at once.
     */
    val completed: Flow<PrefetchItem>

    /** The user now looks at [focus] (after the screen's own load): plan again around it. */
    fun focus(focus: PrefetchFocus)

    /**
     * The screen that reported [focus] (or, with null, the app) went away: nothing is prefetched
     * from the background. A screen leaving after another one took the focus changes nothing.
     */
    fun clearFocus(focus: PrefetchFocus? = null)

    /** The focused screen is moving to another page: drop what was planned around the old one. */
    fun pause()

    companion object {
        /**
         * How long a swiped-to page must stay before it loads (ms): swiping quickly through days,
         * weeks or months loads none of the pages passed over, only the one the user stops on,
         * and only then does the prefetch focus move there.
         */
        const val SETTLE_MILLIS = 300L
    }
}
