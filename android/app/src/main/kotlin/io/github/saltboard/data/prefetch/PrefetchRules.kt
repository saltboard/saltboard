// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.data.prefetch

import io.github.saltboard.data.repository.PeriodKind
import io.github.saltboard.data.repository.PrefetchFocus

/**
 * What prefetch loads and how much it may spend (android/docs/architecture.md section 10.1): the
 * single place to change the prefetch scope. Not a user setting. [App] is what the app uses; tests
 * pass any configuration to [PrefetchPlanner.plan] and [Prefetcher].
 *
 * The goal: when the app opens, everything near what the user will look at is
 * loaded before they swipe. Today warms, in order: the neighbouring days, the current and previous
 * week, the current and previous month; Trends prefetches the neighbours of the shown period and the
 * period of its other length; a metric detail prefetches the one request of its neighbouring days;
 * Me the rest of the usual years of VO2max and the past its other cards need.
 * There is no request budget by default: the key is the user's own, Garmin publishes no limits,
 * settled data is cached for good (the warm-up costs its requests once), and any HTTP 429 stops all
 * prefetch until the shared cooldown ends.
 *
 * To change the scope, edit the defaults here and the table in architecture.md section 10.1
 * together (both platforms follow the same rules), then adjust `PrefetchPlannerTest`.
 */
data class PrefetchRules(
    /**
     * Days on each side of the day Today shows (nearest first, the past before the future, never
     * after today). Of each day only what the shown cards read ([PrefetchFocus.Day]).
     */
    val dayRadius: Int = 3,
    /** [dayRadius] on a metered network. */
    val meteredDayRadius: Int = 1,
    /**
     * Days on each side of the day a metric detail shows whose one request of the page (the Day
     * card's, or the fitness age) is prefetched, so a swipe draws the neighbouring day at once.
     */
    val metricDayRadius: Int = 1,
    /** [metricDayRadius] on a metered network: one request per day, so the same. */
    val meteredMetricDayRadius: Int = 1,
    /**
     * Periods warmed while Today is shown, after its day neighbours, in [PeriodKind] order (weeks,
     * then months): for each, the period containing today and then [warmPreviousPeriods] periods
     * before it. A warmed period includes everything Trends needs to draw it from the cache (its
     * comparison period, the baseline and the fitness age), so opening Trends in either length, and
     * swiping one back, shows data at once.
     */
    val warmPeriods: Set<PeriodKind> = setOf(PeriodKind.Week, PeriodKind.Month),
    /**
     * Periods before the current one warmed for each of [warmPeriods] (0 = the current one only).
     */
    val warmPreviousPeriods: Int = 1,
    /** [warmPeriods] on a metered network: the current week and month, so Trends opens at once. */
    val meteredWarmPeriods: Set<PeriodKind> = setOf(PeriodKind.Week, PeriodKind.Month),
    /** [warmPreviousPeriods] on a metered network: none, swiping back loads normally. */
    val meteredWarmPreviousPeriods: Int = 0,
    /**
     * Lengths of Trends that prefetch the periods next to the shown one: the previous one (with
     * its own comparison period), then the next one if it has started.
     */
    val periodNeighbours: Set<PeriodKind> = setOf(PeriodKind.Week, PeriodKind.Month),
    /**
     * On a metered network: the kinds that still prefetch the previous period only (a closed period
     * is settled: a one-time cost, cached for good).
     */
    val meteredPeriodNeighbours: Set<PeriodKind> = setOf(PeriodKind.Week, PeriodKind.Month),
    /**
     * Whether Trends prefetches the period that a tap on the other length opens (the month of the
     * shown week, or the week of the shown month), after the neighbours of the shown one.
     */
    val otherLength: Boolean = true,
    /**
     * [otherLength] on a metered network: no, a month costs more than a neighbouring week. The
     * current week and month are warmed there as well ([meteredWarmPeriods]).
     */
    val meteredOtherLength: Boolean = false,
    /**
     * Whether Me prefetches the VO2max blocks between what it loads itself (half a year) and the
     * start of the usual history (three years), a year at a time and no further than a year
     * without an estimate: 13 to 33 requests, once, as settled blocks are cached for good. Only
     * for a person who has an estimate.
     */
    val vo2Years: Boolean = true,
    /** [vo2Years] on a metered network: no, the chart then shows what is cached. */
    val meteredVo2Years: Boolean = false,
    /**
     * Whether Me prefetches what its cards further down are built from, after the VO2max years: the
     * 90 days before the last weeks, the own months of three years in pages of 365 days, and the
     * fitness ages of half a year, up to 19 requests, once, as settled days are final.
     */
    val meHistory: Boolean = true,
    /**
     * [meHistory] on a metered network: no. A card that comes into view reads what it needs itself,
     * but never the fitness ages.
     */
    val meteredMeHistory: Boolean = false,
    /**
     * Prefetch requests per session and budget kind (days; weeks/months), or null for no cap (the
     * default: a 429 is the throttle). Cache hits never count.
     */
    val sessionBudget: Int? = null,
    /** Prefetch requests per rolling minute and budget kind, or null for no cap (the default). */
    val perMinuteBudget: Int? = null,
    /**
     * Quiet time after the focused screen's own load (and after foreground traffic) before prefetch
     * starts.
     */
    val quietMillis: Long = 500L,
    /**
     * Back in the foreground after this long in the background starts a new session (fresh
     * budgets).
     */
    val newSessionAfterMillis: Long = 30 * 60_000L,
    /** How far back the app goes: no day older than this many years is prefetched. */
    val historyYears: Long = 3L,
) {
    companion object {
        /** The rules the app runs with. */
        val App = PrefetchRules()
    }
}
