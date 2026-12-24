// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.i18n

import io.github.saltboard.R
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/**
 * Counted days, years, estimates and points agree with their number (#58, docs/ux-i18n.md §4),
 * including the plurals whose noun agrees with a later argument ("0 of 1 day", `%2$d`).
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = android.app.Application::class)
class CountPluralsTest {
    private fun plural(id: Int, quantity: Int, vararg args: Any): String =
        RuntimeEnvironment.getApplication().resources.getQuantityString(id, quantity, *args)

    @Test
    fun daysAtGoalAgreeWithTheDaysThatCount() {
        assertEquals("0 of 1 day at goal", plural(R.plurals.trends_days_at_goal, 1, 0, 1))
        assertEquals("1 of 7 days at goal", plural(R.plurals.trends_days_at_goal, 7, 1, 7))
    }

    @Test
    fun singleChartPointsReadInTheSingular() {
        assertEquals(
            "Steps, 1 point. Average 5, lowest 5, highest 5.",
            plural(R.plurals.metric_history_desc, 1, "Steps", 1, "5", "5", "5"),
        )
        assertEquals(
            "VO2max over 30 days: 1 estimate, from 50 to 50, latest 50 on 6 December.",
            plural(
                R.plurals.fitness_vo2_chart_desc,
                1,
                "30 days",
                1,
                "50",
                "50",
                "50",
                "6 December",
            ),
        )
        assertEquals(
            "Fitness age over 1 year: 1 weekly sample, from 30 to 30 years.",
            plural(R.plurals.fitness_age_chart_desc, 1, "1 year", 1, "30", "30"),
        )
    }

    @Test
    @Config(qualifiers = "pl")
    fun polishFormsFollowTheNumber() {
        fun age(years: Int) = plural(R.plurals.fitness_age_a11y, years, years, "")
        fun activityDays(days: Int) = plural(R.plurals.trends_calendar_desc_activity, days, days)
        assertEquals("Wiek sprawnościowy, 22 lata. ", age(22))
        assertEquals("Wiek sprawnościowy, 25 lat. ", age(25))
        assertEquals("Cel osiągnięty: 0 z 1 dnia", plural(R.plurals.trends_days_at_goal, 1, 0, 1))
        assertEquals("1 dzień z aktywnością", activityDays(1))
        assertEquals("3 dni z aktywnością", activityDays(3))
        assertEquals(
            "Cel osiągnięty: 1 z 2 pełnych dni",
            plural(R.plurals.trends_full_days_at_goal, 2, 1, 2),
        )
    }

    /** The metric details speak of 7 and 30 days, Me of 28 and 90 (#350). */
    @Test
    @Config(qualifiers = "ar")
    fun arabicDaysFollowTheNumber() {
        fun text(id: Int, count: Int) = plural(id, count, count.toString(), "x", "y")
        assertEquals("آخر 7 أيام x، وقبلها y", text(R.plurals.me_changes_days, 7))
        assertEquals("آخر 30 يومًا x، وقبلها y", text(R.plurals.me_changes_days, 30))
        assertEquals("آخر 7 ليالٍ x، وقبلها y", text(R.plurals.me_changes_nights, 7))
        assertEquals("آخر 28 ليلة x، وقبلها y", text(R.plurals.me_changes_nights, 28))
    }
}
