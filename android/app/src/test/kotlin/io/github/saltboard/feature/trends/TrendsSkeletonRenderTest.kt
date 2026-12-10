// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.trends

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import io.github.saltboard.core.time.DateRange
import io.github.saltboard.core.ui.theme.SaltboardTheme
import io.github.saltboard.feature.trends.TrendsSamples.without
import kotlin.math.abs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Each Week/Month card's skeleton has the height of the card it stands for (no layout jump when
 * its parts arrive, docs/ux-empty-states.md section 2): the card drawn with [TrendsSamples] (every
 * part with data, so every change, "usual" and legend line shows) is measured against its
 * skeleton on a 360 dp phone and at 600 dp, for a closed week, a running week and a closed month.
 * Each loading card is one TalkBack node.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(
    sdk = [35],
    qualifiers = "w600dp-h3000dp-mdpi",
    application = android.app.Application::class,
)
class TrendsSkeletonRenderTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    /** One card of one page: its loaded summary and the summary while its own parts load. */
    private class Case(
        val kind: TrendsCardKind,
        val shown: TrendsSummary,
        val loading: TrendsSummary,
    ) {
        val name: String get() = "${kind.name} ${shown.period} ${shown.range}"
    }

    private fun cases(period: TrendsPeriod, range: DateRange, kinds: List<TrendsCardKind>) =
        kinds.map { kind ->
            val parts = TrendsSamples.parts(period, range)
            Case(
                kind,
                TrendsSamples.summary(period, parts),
                TrendsSamples.summary(period, parts.without(kind.inputs)),
            )
        }

    private val cases =
        cases(TrendsPeriod.Week, TrendsSamples.closedWeek, WEEK_CARDS) +
            cases(TrendsPeriod.Week, TrendsSamples.runningWeek, listOf(TrendsCardKind.Totals)) +
            cases(
                TrendsPeriod.Month,
                TrendsSamples.closedMonth,
                listOf(TrendsCardKind.Totals, TrendsCardKind.Calendar),
            )

    @Test
    fun skeletonsHaveTheCardsHeightOnAPhone() = assertSameHeights(widthDp = 360)

    @Test
    fun skeletonsHaveTheCardsHeightOnAWideScreen() = assertSameHeights(widthDp = 600)

    /** Every card in [cases] against its skeleton in a column [widthDp] wide. */
    private fun assertSameHeights(widthDp: Int) {
        var case by mutableStateOf(cases.first())
        render(widthDp) {
            Column(Modifier.fillMaxWidth()) {
                Box(Modifier.fillMaxWidth().testTag(REAL)) {
                    TrendsCardSlot(case.kind, case.shown, isCurrent = false, onOpenDay = {})
                }
                Box(Modifier.fillMaxWidth().testTag(SKELETON)) {
                    TrendsCardSlot(case.kind, case.loading, isCurrent = false, onOpenDay = {})
                }
            }
        }
        val failures = cases.mapNotNull { next ->
            compose.runOnIdle { case = next }
            compose.waitForIdle()
            assertTrue(next.name, next.loading.showsSkeleton(next.kind))
            compose.onNodeWithContentDescription(label(next.kind)).assertExists()
            val real = height(REAL)
            val skeleton = height(SKELETON)
            assertTrue(next.name, real > 0f)
            "${next.name}, $widthDp dp: card $real vs skeleton $skeleton"
                .takeIf { abs(real - skeleton) > 1f }
        }
        assertEquals(failures.joinToString("\n"), 0, failures.size)
    }

    private fun label(kind: TrendsCardKind): String =
        compose.activity.getString(kind.loadingLabel)

    /** [content] in a column [widthDp] wide (mdpi: 1 px = 1 dp) at 100 % font. */
    private fun render(widthDp: Int, content: @Composable () -> Unit) {
        compose.setContent {
            CompositionLocalProvider(LocalDensity provides Density(1f, 1f)) {
                SaltboardTheme(darkTheme = false, dynamicColor = false) {
                    Box(Modifier.width(widthDp.dp)) { content() }
                }
            }
        }
        compose.waitForIdle()
    }

    private fun height(tag: String): Float =
        compose.onNodeWithTag(tag, useUnmergedTree = true).fetchSemanticsNode().boundsInRoot.height

    private companion object {
        const val REAL = "real"
        const val SKELETON = "skeleton"

        /** The cards of a week (the calendar is Month only). */
        val WEEK_CARDS = TrendsCardKind.entries - TrendsCardKind.Calendar
    }
}
