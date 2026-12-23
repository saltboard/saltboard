// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.trends

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import io.github.saltboard.R
import io.github.saltboard.core.time.DateRange
import io.github.saltboard.core.ui.theme.SaltboardTheme
import io.github.saltboard.data.model.WeightEntry
import io.github.saltboard.data.model.WeightHistory
import io.github.saltboard.data.repository.Part
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * The Week/Month cards of #48 and #143 as TalkBack reads them: the Body Battery card's average
 * overnight charge and its change line inside the card's one node, and the Weight card of a
 * week without weigh-ins with the earlier weigh-in and its date. Synthetic values.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = android.app.Application::class)
class TrendsWeightAndChargeRenderTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private fun string(id: Int): String = compose.activity.getString(id)

    /** The Body Battery card of [week]. */
    private fun showBodyBattery(week: DateRange) {
        val parts = TrendsSamples.parts(TrendsPeriod.Week, week)
        val summary = TrendsSamples.summary(TrendsPeriod.Week, parts)
        compose.setContent {
            SaltboardTheme(darkTheme = false, dynamicColor = false) {
                CompositionLocalProvider(LocalOpenMetric provides {}) {
                    TrendsCardSlot(
                        TrendsCardKind.BodyBattery,
                        summary,
                        isCurrent = false,
                        onOpenDay = {},
                    )
                }
            }
        }
    }

    @Test
    fun bodyBatteryCardReadsTheOvernightCharge() {
        showBodyBattery(TrendsSamples.closedWeek)
        // The samples charge 50 a night this week and 38 the week before: +12, higher. The change
        // line is its own node (an arrow with its words), like every change line.
        compose.onAllNodes(
            hasText(string(R.string.trends_bb_avg_charge), substring = true) and
                hasText("+50", substring = true),
        ).assertCountEquals(1)
        compose.onAllNodes(
            hasText("+12", substring = true) and
                hasText("Higher than the week before", substring = true),
        ).assertCountEquals(1)
    }

    /** Only the running week is compared with "last week" (#303). */
    @Test
    fun theRunningWeekIsComparedWithLastWeek() {
        showBodyBattery(TrendsSamples.runningWeek)
        compose.onAllNodes(hasText("Higher than last week", substring = true))
            .assertCountEquals(1)
        compose.onAllNodes(hasText("the week before", substring = true)).assertCountEquals(0)
    }

    @Test
    fun weekWithoutWeighInsShowsTheEarlierOneWithItsDate() {
        val week = TrendsSamples.closedWeek
        val parts = TrendsSamples.parts(TrendsPeriod.Week, week).let {
            it.copy(
                current = it.current.copy(weight = Part.Loaded(WeightHistory(emptyList(), null))),
                weighInSearch = Part.Loaded(
                    WeightEntry(calendarDate = "2025-02-14", date = 1L, weight = 81_300.0),
                ),
            )
        }
        val summary = TrendsSamples.summary(TrendsPeriod.Week, parts)
        compose.setContent {
            SaltboardTheme(darkTheme = false, dynamicColor = false) {
                CompositionLocalProvider(LocalOpenMetric provides {}) {
                    Column { WeightCard(summary) }
                }
            }
        }
        // The date is read with the month spelled out; no change line, no average.
        compose.onAllNodes(
            hasText(string(R.string.trends_weight_title), substring = true) and
                hasContentDescription("February", substring = true) and
                hasContentDescription("2025", substring = true),
        ).assertCountEquals(1)
        compose.onAllNodes(hasText(string(R.string.trends_period_average), substring = true))
            .assertCountEquals(0)
    }
}
