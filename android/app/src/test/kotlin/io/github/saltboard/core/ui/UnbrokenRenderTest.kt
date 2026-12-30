// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.ui

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.unit.dp
import io.github.saltboard.core.metric.ActivityTotals
import io.github.saltboard.core.ui.components.ActivityTotalsLine
import io.github.saltboard.core.ui.components.WholeWordsText
import io.github.saltboard.core.ui.components.durationFact
import io.github.saltboard.core.ui.components.startFacts
import io.github.saltboard.core.units.UnitSystem
import io.github.saltboard.testing.HAS_LAYOUT
import io.github.saltboard.testing.ShippedLanguageRule
import io.github.saltboard.testing.WindowSize
import io.github.saltboard.testing.assertNoProblems
import io.github.saltboard.testing.outOfArabicOrder
import io.github.saltboard.testing.showInWindows
import io.github.saltboard.testing.textLayout
import java.time.LocalDateTime
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.junit.runner.RunWith
import org.robolectric.ParameterizedRobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * The values of an activity in lines of every width, in the real fonts: no line ends inside a
 * start time, a duration or a distance, also where a line may end between any two characters
 * (Japanese, Chinese and Korean), and Arabic values are drawn from right to left.
 */
@RunWith(ParameterizedRobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = android.app.Application::class)
class UnbrokenRenderTest(private val language: String) {
    private val compose = createAndroidComposeRule<ComponentActivity>()

    @get:Rule
    val rules: RuleChain = RuleChain.outerRule(ShippedLanguageRule(language)).around(compose)

    private val start = LocalDateTime.of(2026, 12, 23, 7, 30)

    @Test
    fun aValueStaysOnOneLineAndInItsOrder() {
        val values = listOf(
            startFacts(start, dated = false, is24Hour = false).single(),
            durationFact(3_600 + 11 * 60.0),
            unbroken(Format.distanceMeasure(1_500.0, UnitSystem.Metric).text),
        )
        compose.showInWindows(listOf(WindowSize(411, 1f))) {
            val text = spokenList(values)
            Column {
                WIDTHS.forEach { width ->
                    WholeWordsText(
                        text,
                        MaterialTheme.typography.bodyMedium,
                        Modifier.width(width.dp),
                    )
                }
            }
        }
        assertUnbroken(values)
    }

    /** The totals above the list, in every size of window and font. */
    @Test
    fun theTotalsOfAListKeepTheirValuesWholeAndInTheirOrder() {
        compose.showInWindows(WindowSize.PHONES) { ActivityTotalsLine(TOTALS) }
        assertUnbroken(
            listOf(
                Format.distance(TOTALS.distanceM, UnitSystem.Metric),
                Format.activityDuration(TOTALS.durationS),
                Format.activityDuration(TOTALS.waterS),
            ).map(::unbroken),
        )
    }

    /** Every shown text holds each of [values] on one line, and Arabic ones in their order. */
    private fun assertUnbroken(values: List<String>) {
        val layouts = compose.onAllNodes(HAS_LAYOUT, useUnmergedTree = true)
            .fetchSemanticsNodes().map { it.textLayout() }
        assertTrue("some lines wrap", layouts.any { it.lineCount > 1 })
        val split = layouts.flatMap { layout ->
            val text = layout.layoutInput.text.text
            values.filter { value ->
                val from = text.indexOf(value)
                layout.getLineForOffset(from) != layout.getLineForOffset(from + value.length - 1)
            }.map { "\"$it\" on two lines in ${layout.size}" }
        }
        val order = if (language == "ar") layouts.flatMap { it.outOfArabicOrder() } else emptyList()
        assertNoProblems(split + order)
    }

    companion object {
        /** Wide enough for the widest value, up to all three on one line. */
        private val WIDTHS = 100..260 step 10

        private val TOTALS = ActivityTotals(
            count = 552,
            durationS = 558 * 3_600.0 + 30 * 60,
            waterS = 162 * 3_600.0 + 6 * 60,
            allInWater = false,
            distanceM = 2_333_000.0,
            activeKcal = 98_450.0,
        )

        @JvmStatic
        @ParameterizedRobolectricTestRunner.Parameters(name = "{0}")
        fun languages(): List<Array<Any>> =
            listOf("ja", "ko", "zh-Hans", "zh-Hant", "ar", "pl", "si").map { arrayOf(it) }
    }
}
