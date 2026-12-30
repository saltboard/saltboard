// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.trends

import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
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
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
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
 * Trends cards whose part failed with nothing cached (#144): each says "Couldn't load ‹card›"
 * with Retry, never 0 or "no readings"; a failed tile says "couldn't load"; the calendar says when
 * its activity dots are unknown. Also in Arabic (right to left) at 200 % font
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
        var retried = 0
        render { Cards(week.failing(TrendsInput.Sleep), TrendsCard.Sleep) { retried++ } }
        compose.onNodeWithText(failedText(R.string.today_sleep_title)).assertExists()
        compose.onNodeWithText(text(R.string.action_retry)).performClick()
        assertEquals(1, retried)
    }

    @Test
    fun failedDailySummariesNeverReadAsZerosOrNoReadings() {
        render {
            Cards(
                week.failing(TrendsInput.Days),
                TrendsCard.Steps,
                TrendsCard.OnFoot,
                TrendsCard.Effort,
                TrendsCard.Heart,
                TrendsCard.Energy,
            )
        }
        compose.onNodeWithText(failedText(R.string.today_steps_title)).assertExists()
        // Two tiles on foot, intensity, resting HR, Body Battery and stress; the activity time and
        // the HRV loaded and still show.
        compose.onAllNodes(
            hasContentDescription(text(R.string.trends_tile_failed), substring = true),
        )
            .assertCountEquals(FAILED_DAYS_TILES)
        assertNoText(R.string.trends_no_readings_week)
        assertNoText(R.string.trends_no_days_yet)
    }

    @Test
    fun failedActivitiesMarkOnlyTheirTileAndTheCalendarLegend() {
        render {
            Cards(
                month.failing(TrendsInput.Activities),
                TrendsCard.Steps,
                TrendsCard.Effort,
                period = TrendsPeriod.Month,
            )
        }
        compose.onAllNodes(
            hasContentDescription(text(R.string.trends_tile_failed), substring = true),
        )
            .assertCountEquals(1)
        compose.onAllNodes(
            hasContentDescription(text(R.string.trends_legend_no_dots), substring = true),
        ).assertCountEquals(1)
        compose.onNodeWithText(text(R.string.trends_legend_no_dots), useUnmergedTree = true)
            .assertExists()
    }

    @Test
    @Config(qualifiers = "ar-ldrtl-w360dp-h3000dp-mdpi")
    fun inArabicAt200PercentTheFailureStartsAtTheRightAndFits() {
        render(fontScale = 2f) { Cards(week.failing(TrendsInput.Days), TrendsCard.Steps) }
        val width = bounds(ROOT).width
        val failed = bounds(failedText(R.string.today_steps_title))
        val retry = bounds(text(R.string.action_retry))
        // Right to left: the text starts at the right, Retry sits at the end (left) of the row.
        assertTrue("retry $retry, text $failed", retry.right <= failed.left + 1f)
        for (node in listOf(failed, retry)) {
            assertTrue("$node outside 0..$width", node.left >= -1f && node.right <= width + 1f)
        }
    }

    @Composable
    private fun Cards(
        parts: TrendsParts,
        vararg cards: TrendsCard,
        period: TrendsPeriod = TrendsPeriod.Week,
        onRetry: () -> Unit = {},
    ) {
        val summary = TrendsSamples.summary(period, parts)
        Column(Modifier.fillMaxWidth()) {
            cards.forEach { TrendsCardOf(it, summary, TrendsCardActions({}, onRetry)) }
        }
    }

    private fun text(@StringRes id: Int): String = compose.activity.getString(id)

    private fun failedText(@StringRes title: Int): String =
        compose.activity.getString(R.string.card_failed, text(title))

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
        const val FAILED_DAYS_TILES = 6
    }
}
