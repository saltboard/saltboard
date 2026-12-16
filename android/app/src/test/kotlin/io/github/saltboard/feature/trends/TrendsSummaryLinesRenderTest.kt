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
import io.github.saltboard.core.metric.UsualSleepTimes
import io.github.saltboard.core.ui.theme.SaltboardTheme
import java.time.LocalTime
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * The Month HRV and Sleep cards show Garmin's status share and the usual sleep times, and
 * TalkBack reads them as part of the card: each line sits in the card's one merged node, with
 * the card's title, and the usual times are read as words, without a variation that rounds to 0.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = android.app.Application::class)
class TrendsSummaryLinesRenderTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun monthCardsReadTheirSummaryLines() {
        val parts = TrendsSamples.parts(TrendsPeriod.Month, TrendsSamples.closedMonth)
        val summary = TrendsSamples.summary(TrendsPeriod.Month, parts)
        compose.setContent {
            SaltboardTheme(darkTheme = false, dynamicColor = false) {
                CompositionLocalProvider(LocalOpenMetric provides {}) {
                    Column {
                        for (kind in listOf(TrendsCardKind.Hrv, TrendsCardKind.Sleep)) {
                            TrendsCardSlot(kind, summary, isCurrent = false, onOpenDay = {})
                        }
                    }
                }
            }
        }
        // Every November day of the samples is Balanced.
        compose.onAllNodes(
            hasText("HRV", substring = true) and hasText("Balanced on 30 of 30 days"),
        ).assertCountEquals(1)
        // The samples' nights all start at 23:00 and last as long: the variation rounds to 0, so
        // only the times are shown and read ("Usually 23:00 to 06:40").
        compose.onAllNodes(
            hasText("Sleep", substring = true) and
                hasContentDescription("Usually ", substring = true) and
                hasContentDescription(" to ", substring = true),
        ).assertCountEquals(1)
        compose.onAllNodes(hasContentDescription("varies", substring = true)).assertCountEquals(0)
        // TalkBack does not also read the written form with its dash and dot.
        compose.onAllNodes(hasText("Usually ", substring = true)).assertCountEquals(0)
    }

    @Test
    fun usualTimesReadTheVariationOnlyWhenItIsNotZero() {
        val varied = UsualSleepTimes(LocalTime.of(23, 20), LocalTime.of(7, 5), 40)
        compose.setContent {
            SaltboardTheme(darkTheme = false, dynamicColor = false) {
                Column {
                    UsualTimesLine(varied)
                    UsualTimesLine(varied.copy(variationMinutes = 0))
                }
            }
        }
        compose.onAllNodes(
            hasContentDescription("varies by about 40 minutes", substring = true),
        ).assertCountEquals(1)
        compose.onAllNodes(hasContentDescription("Usually ", substring = true)).assertCountEquals(2)
        compose.onAllNodes(hasContentDescription("varies", substring = true)).assertCountEquals(1)
    }
}
