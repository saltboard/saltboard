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
import io.github.saltboard.core.ui.theme.SaltboardTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * The Month HRV and Sleep cards show Garmin's status share and the usual sleep times, and
 * TalkBack reads them as part of the card: each line sits in the card's one merged node, with
 * the card's title, and the usual times are read as words.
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
                        TrendsCardSlot(TrendsCardKind.Hrv, summary, false) {}
                        TrendsCardSlot(TrendsCardKind.Sleep, summary, false) {}
                    }
                }
            }
        }
        // Every November day of the samples is Balanced.
        compose.onAllNodes(
            hasText("HRV", substring = true) and hasText("Balanced on 30 of 30 days"),
        ).assertCountEquals(1)
        // The usual times are read as words: "Usually 23:00 to 06:40, varies by about 0 minutes".
        compose.onAllNodes(
            hasText("Sleep", substring = true) and
                hasContentDescription("Usually ", substring = true) and
                hasContentDescription(" to ", substring = true) and
                hasContentDescription("varies by about 0 minutes", substring = true),
        ).assertCountEquals(1)
        // TalkBack does not also read the written form with its dash, dot and "m".
        compose.onAllNodes(hasText("Usually ", substring = true)).assertCountEquals(0)
    }
}
