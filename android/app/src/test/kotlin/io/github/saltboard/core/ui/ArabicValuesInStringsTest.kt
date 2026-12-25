// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.ui

import android.content.Context
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.font.createFontFamilyResolver
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import io.github.saltboard.R
import io.github.saltboard.core.units.UnitSystem
import io.github.saltboard.testing.ArabicPhoneRule
import io.github.saltboard.testing.assertNoProblems
import io.github.saltboard.testing.outOfArabicOrder
import java.time.LocalDate
import java.time.LocalTime
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.ParameterizedRobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Every Arabic text that takes a value with letters, drawn on one line, alone and after other
 * numbers, with Arabic-Indic and with Latin digits: with [Bidi.inSentence] it always keeps its
 * reading order, and with the isolate a formatted value has on its own it does not, so the marks are
 * what holds it. Which numbers stand before the value decides whether Android draws an isolate
 * wrongly, hence the different starts.
 */
@RunWith(ParameterizedRobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = android.app.Application::class)
class ArabicValuesInStringsTest(region: String) {
    @get:Rule
    val phone = ArabicPhoneRule(region)

    private val context: Context get() = RuntimeEnvironment.getApplication()

    private val texts: List<Text> by lazy {
        val duration = Format.duration(7 * 3_600 + 14 * 60)
        val signed = Format.signedMinutes(-80)
        val window = Format.timeWindow(LocalTime.of(23, 20), LocalTime.of(7, 5), is24Hour = false)
        val distance = Format.distance(6_400.0, UnitSystem.Metric)
        val mass = Format.weight(41.6, UnitSystem.Metric)
        val bpm = Format.bpm(72)
        val day = Format.shortDate(DAY, DAY.plusYears(1))
        val moment = Format.dayMonthTime(DAY.atTime(9, 12), is24Hour = false)
        val days = Format.integer(28)
        listOf(
            Text(R.string.today_hr_latest, bpm, Format.timeOfDay(LocalTime.NOON, false)),
            Text(R.string.today_sleep_tonight, duration),
            Text(R.string.today_sleep_tonight_bedtime, duration, window),
            Text(R.string.today_on_foot, distance),
            Text(R.string.sleep_coach_bedtime, window),
            Text(R.string.sleep_coach_vs_baseline, signed, duration),
            Text(R.string.sleep_coach_same_as_baseline, duration),
            Text(R.string.sleep_coach_info_window, window),
            Text(R.string.trends_sleep_usual_times, window, duration),
            Text(R.string.trends_sleep_usual_times_steady, window),
            Text(R.string.trends_compared_days, days, duration, duration),
            Text(R.string.trends_compared_values, distance, distance),
            Text(R.string.trends_per_day_value, distance),
            Text(R.string.trends_change_higher_on, day),
            Text(R.string.trends_change_lower_on, day),
            Text(R.string.trends_change_same_on, day),
            Text(R.string.metric_above_usual, duration),
            Text(R.string.metric_below_usual, duration),
            Text(R.string.metric_same_as_usual, duration),
            Text(R.string.composition_muscle_value, mass),
            Text(R.string.composition_last_weigh_in, day),
            Text(R.string.composition_change_higher, mass),
            Text(R.string.composition_change_lower, mass),
            Text(R.string.me_vo2_estimate, day),
            Text(R.string.fitness_vo2_stale, day),
            Text(R.string.label_value, days, distance),
            Text(R.string.freshness_as_of, moment),
            Text(R.string.freshness_offline, moment),
            Text(R.string.act_summary_in_water, duration),
            Text(R.string.act_laps_auto, distance),
            Text(R.string.act_laps_pool, distance),
            Text(R.string.act_run_avg, bpm),
            Text(R.string.act_run_max, bpm),
            Text(R.string.act_chart_summary, bpm, days, days),
            Text(R.string.share_sweat_line, mass),
            Text(R.string.cmp_palm_info, distance),
            Text(R.string.cmp_pool_info, distance),
            Text(R.plurals.me_changes_days, days, distance, distance, plural = true),
            Text(R.plurals.me_changes_nights, days, duration, duration, plural = true),
            Text(R.string.me_changes_weeks, days, duration, duration),
            Text(R.plurals.sessions_offer_apart, days, days, duration, plural = true),
        )
    }

    @Test
    fun aValueWithLettersKeepsItsOrderInEveryText() =
        assertNoProblems(texts.flatMap { outOfOrder(it, Bidi::inSentence) })

    @Test
    fun withoutTheMarksEveryTextWouldBeOutOfOrder() = assertEquals(
        emptyList<String>(),
        texts.filter { outOfOrder(it) { value, _ -> value }.isEmpty() }
            .map { context.resources.getResourceEntryName(it.id) },
    )

    /** What is out of order in [text] with each value placed by [place]. */
    private fun outOfOrder(text: Text, place: (String, Locale) -> String): List<String> {
        val values = text.values.map { value ->
            // Bare numbers stand in a text as they are.
            if (value.any(Char::isLetter)) place(value, Format.locale()) else value
        }.toTypedArray()
        val line = if (text.plural) {
            context.resources.getQuantityString(text.id, QUANTITY, *values)
        } else {
            context.getString(text.id, *values)
        }
        val measurer = TextMeasurer(
            createFontFamilyResolver(context),
            Density(context),
            LayoutDirection.Rtl,
        )
        return STARTS.flatMap { numbers ->
            val start = "${Format.integer(QUANTITY)} · ".repeat(numbers)
            measurer.measure(start + line, softWrap = false).outOfArabicOrder()
        }
    }

    private class Text(val id: Int, vararg val values: String, val plural: Boolean = false)

    companion object {
        private const val QUANTITY = 28

        /** How many numbers stand before a text. */
        private val STARTS = 0..2
        private val DAY = LocalDate.of(2025, 12, 13)

        @JvmStatic
        @ParameterizedRobolectricTestRunner.Parameters(name = "{0}")
        fun regions(): List<Array<Any>> = listOf("EG", "AE").map { arrayOf(it) }
    }
}
