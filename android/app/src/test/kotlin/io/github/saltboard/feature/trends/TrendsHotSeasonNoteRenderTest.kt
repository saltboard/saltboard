// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.trends

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import io.github.saltboard.core.time.DateRange
import io.github.saltboard.core.ui.theme.SaltboardTheme
import java.time.LocalDate
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * The Resting HR and Sleep cards show the hot-season note when the period's comparison crosses
 * the season boundary, and TalkBack reads it as part of the card (in the card's one merged node,
 * with its title); other periods and other cards show none.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = android.app.Application::class)
class TrendsHotSeasonNoteRenderTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private fun render(range: DateRange) {
        val parts = TrendsSamples.parts(TrendsPeriod.Month, range)
        val summary = TrendsSamples.summary(TrendsPeriod.Month, parts)
        compose.setContent {
            SaltboardTheme(darkTheme = false, dynamicColor = false) {
                CompositionLocalProvider(LocalOpenMetric provides {}) {
                    Column {
                        for (kind in listOf(
                            TrendsCardKind.RestingHr,
                            TrendsCardKind.Sleep,
                            TrendsCardKind.Stress,
                        )) {
                            TrendsCardSlot(kind, summary, isCurrent = false, onOpenDay = {})
                        }
                    }
                }
            }
        }
    }

    @Test
    fun octoberAfterSeptemberShowsTheNoteInsideEachCard() {
        render(DateRange.month(LocalDate.parse("2026-10-01")))
        compose.onAllNodes(
            hasText("Resting heart rate", substring = true) and hasText(RHR_NOTE),
        ).assertCountEquals(1)
        compose.onAllNodes(
            hasText("Sleep", substring = true) and hasText(SLEEP_NOTE),
        ).assertCountEquals(1)
        compose.onAllNodes(hasText("Hot months", substring = true)).assertCountEquals(2)
    }

    @Test
    fun novemberAfterOctoberShowsNone() {
        render(TrendsSamples.closedMonth)
        compose.onAllNodes(hasText("Hot months", substring = true)).assertCountEquals(0)
    }

    private companion object {
        const val RHR_NOTE = "Hot months often raise resting heart rate."
        const val SLEEP_NOTE = "Hot months can shorten sleep."
    }
}
