// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.trends

import androidx.activity.ComponentActivity
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import io.github.saltboard.R
import io.github.saltboard.core.ui.theme.SaltboardTheme
import io.github.saltboard.feature.trends.TrendsSamples.failing
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Week/Month cards whose part failed with nothing cached (#144): each says "Couldn't load ‹card›"
 * with Retry, never 0 or "no readings"; a failed tile of the totals says "couldn't load"; the
 * calendar says when its activity dots are unknown. Also in Arabic (right to left) at 200 % font
 * on a 360 dp phone.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(
    sdk = [35],
    qualifiers = "w360dp-h3000dp-mdpi",
    application = android.app.Application::class,
)
class TrendsFailedCardsRenderTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val week = TrendsSamples.parts(TrendsPeriod.Week, TrendsSamples.closedWeek)
    private val month = TrendsSamples.parts(TrendsPeriod.Month, TrendsSamples.closedMonth)

    @Test
    fun aFailedCardSaysSoAndRetries() {
        val summary = TrendsSamples.summary(TrendsPeriod.Week, week.failing(TrendsInput.Sleep))
        var retried = 0
        render {
            TrendsCardSlot(
                TrendsCardKind.Sleep,
                summary,
                isCurrent = false,
                onOpenDay = {},
                onRetry = { retried++ },
            )
        }
        compose.onNodeWithText(failedText(TrendsCardKind.Sleep)).assertExists()
        assertNoText(R.string.trends_sleep_per_night_none)
        compose.onNodeWithText(text(R.string.action_retry)).performClick()
        assertEquals(1, retried)
    }

    @Test
    fun failedDailySummariesNeverReadAsZerosOrNoReadings() {
        val summary = TrendsSamples.summary(TrendsPeriod.Week, week.failing(TrendsInput.Days))
        val kinds = listOf(
            TrendsCardKind.Steps,
            TrendsCardKind.RestingHr,
            TrendsCardKind.BodyBattery,
            TrendsCardKind.Stress,
        )
        render {
            Column(Modifier.fillMaxWidth()) {
                TrendsCardSlot(TrendsCardKind.Totals, summary, isCurrent = false, onOpenDay = {})
                kinds.forEach { TrendsCardSlot(it, summary, isCurrent = false, onOpenDay = {}) }
            }
        }
        kinds.forEach { compose.onNodeWithText(failedText(it)).assertExists() }
        // Steps per day and intensity are unknown; the activities loaded and still count.
        compose.onAllNodes(hasText(text(R.string.trends_tile_failed))).assertCountEquals(2)
        compose.onAllNodes(hasText(text(R.string.trends_this_week_lower))).assertCountEquals(1)
        assertNoText(R.string.trends_no_readings_week)
        assertNoText(R.string.trends_no_days_yet)
    }

    @Test
    fun failedDailySummariesAndActivitiesFailTheWholeTotalsCard() {
        val summary = TrendsSamples.summary(
            TrendsPeriod.Week,
            week.failing(TrendsInput.Days, TrendsInput.Activities),
        )
        render {
            TrendsCardSlot(TrendsCardKind.Totals, summary, isCurrent = false, onOpenDay = {})
        }
        compose.onNodeWithText(failedText(TrendsCardKind.Totals)).assertExists()
    }

    @Test
    fun failedActivitiesMarkOnlyTheirTileAndTheCalendarLegend() {
        val summary = TrendsSamples.summary(
            TrendsPeriod.Month,
            month.failing(TrendsInput.Activities),
        )
        render {
            Column(Modifier.fillMaxWidth()) {
                TrendsCardSlot(TrendsCardKind.Totals, summary, isCurrent = false, onOpenDay = {})
                TrendsCardSlot(TrendsCardKind.Calendar, summary, isCurrent = false, onOpenDay = {})
            }
        }
        compose.onAllNodes(hasText(text(R.string.trends_tile_failed))).assertCountEquals(1)
        compose.onNodeWithText(text(R.string.trends_calendar_activities_failed)).assertExists()
        assertNoText(R.string.trends_calendar_legend)
    }

    @Test
    @Config(qualifiers = "ar-ldrtl-w360dp-h3000dp-mdpi")
    fun inArabicAt200PercentTheFailureStartsAtTheRightAndFits() {
        val summary = TrendsSamples.summary(TrendsPeriod.Week, week.failing(TrendsInput.Days))
        render(fontScale = 2f) {
            Column(Modifier.fillMaxWidth()) {
                TrendsCardSlot(TrendsCardKind.Totals, summary, isCurrent = false, onOpenDay = {})
                TrendsCardSlot(TrendsCardKind.Steps, summary, isCurrent = false, onOpenDay = {})
            }
        }
        val width = bounds(ROOT).width
        val failed = bounds(failedText(TrendsCardKind.Steps))
        val retry = bounds(text(R.string.action_retry))
        // Right to left: the text starts at the right, Retry sits at the end (left) of the row.
        assertTrue("retry $retry, text $failed", retry.right <= failed.left + 1f)
        for (node in listOf(failed, retry)) {
            assertTrue("$node outside 0..$width", node.left >= -1f && node.right <= width + 1f)
        }
        compose.onAllNodes(hasText(text(R.string.trends_tile_failed))).assertCountEquals(2)
    }

    private fun text(@StringRes id: Int): String = compose.activity.getString(id)

    private fun failedText(kind: TrendsCardKind): String =
        compose.activity.getString(R.string.card_failed, text(kind.title))

    /** No node shows or reads [id] (as text or as a cleared node's description). */
    private fun assertNoText(@StringRes id: Int) {
        val shown = text(id)
        compose.onAllNodes(hasText(shown, substring = true)).assertCountEquals(0)
        compose.onAllNodes(hasContentDescription(shown, substring = true)).assertCountEquals(0)
    }

    private fun bounds(tagOrText: String): Rect {
        val node = if (tagOrText == ROOT) {
            compose.onNodeWithTag(ROOT)
        } else {
            compose.onNodeWithText(tagOrText, useUnmergedTree = true)
        }
        return node.fetchSemanticsNode().boundsInRoot
    }

    /** [content] 360 dp wide (mdpi: 1 px = 1 dp) at [fontScale]. */
    private fun render(fontScale: Float = 1f, content: @Composable () -> Unit) {
        compose.setContent {
            CompositionLocalProvider(LocalDensity provides Density(1f, fontScale)) {
                SaltboardTheme(darkTheme = false, dynamicColor = false) {
                    Box(Modifier.width(360.dp).testTag(ROOT)) { content() }
                }
            }
        }
        compose.waitForIdle()
    }

    private companion object {
        const val ROOT = "root"
    }
}
