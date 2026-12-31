// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.trends

import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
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
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import io.github.saltboard.core.time.DateRange
import io.github.saltboard.core.ui.theme.SaltboardTheme
import io.github.saltboard.feature.trends.TrendsSamples.without
import java.time.LocalDate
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
 * Each Trends card's skeleton has the height of the card it stands for (no layout jump when its
 * parts arrive, docs/ux-empty-states.md section 2): the card drawn with [TrendsSamples] is measured
 * against its skeleton on a 360 dp phone and at 600 dp, for a closed and a running week, the first
 * day of a week, and closed months whose calendar has four, five and six rows. Each loading card
 * is one TalkBack node.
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
        val card: TrendsCard,
        val shown: TrendsSummary,
        val loading: TrendsSummary,
    ) {
        val name: String get() = "${card.name} ${shown.period} ${shown.range}"
    }

    private fun cases(
        period: TrendsPeriod,
        range: DateRange,
        cards: List<TrendsCard> = SKELETONS,
        today: LocalDate = TrendsSamples.today,
    ) = cards.map { card ->
        val parts = TrendsSamples.parts(period, range, today)
        Case(
            card,
            TrendsSamples.summary(period, parts, today),
            TrendsSamples.summary(period, parts.without(card.inputs), today),
        )
    }

    private val monday = TrendsSamples.runningWeek.start

    private val cases =
        cases(TrendsPeriod.Week, TrendsSamples.closedWeek) +
            cases(TrendsPeriod.Week, TrendsSamples.runningWeek) +
            // Monday: today's own number, no comparison and no days at goal.
            cases(TrendsPeriod.Week, TrendsSamples.runningWeek, today = monday) +
            cases(TrendsPeriod.Month, TrendsSamples.closedMonth) +
            // Months of four, five and six rows: the skeleton has the rows of its own month.
            listOf("2027-02-01", "2026-10-01", "2026-08-01").flatMap {
                val month = DateRange.month(LocalDate.parse(it))
                cases(
                    TrendsPeriod.Month,
                    month,
                    listOf(TrendsCard.Steps),
                    today = month.endInclusive.plusDays(1),
                )
            }

    @Test
    fun skeletonsHaveTheCardsHeightOnAPhone() = assertSameHeights(widthDp = 360)

    @Test
    fun skeletonsHaveTheCardsHeightOnAWideScreen() = assertSameHeights(widthDp = 600)

    /** The usual values that size a loading card are drawn for nobody. */
    @Test
    fun theUsualValuesOfASkeletonAreNotRead() {
        val parts = TrendsSamples.parts(TrendsPeriod.Week, TrendsSamples.closedWeek)
            .without(TrendsInput.entries)
        val summary = TrendsSamples.summary(TrendsPeriod.Week, parts)
        render(widthDp = 360) {
            Column(Modifier.fillMaxWidth()) {
                SKELETONS.forEach { Card(it, summary) }
            }
        }
        // The merged tree is what TalkBack reads: cleared semantics leave no node there.
        compose.onAllNodes(hasText("8,000", substring = true)).assertCountEquals(0)
        compose.onAllNodes(hasContentDescription("8,000", substring = true)).assertCountEquals(0)
    }

    /** The tile keeps the place of the words about "your usual" while the baseline loads. */
    @Test
    fun recoveryTilesKeepTheirHeightWhenTheBaselineArrives() {
        val parts = TrendsSamples.parts(TrendsPeriod.Week, TrendsSamples.closedWeek)
        val loaded = TrendsSamples.summary(TrendsPeriod.Week, parts)
        val pending = TrendsSamples.summary(TrendsPeriod.Week, parts.without(TrendsInput.Baseline))
        assertTrue(loaded.restingHr.usual != null && pending.restingHr.usualPending)
        render(widthDp = 360) {
            Column(Modifier.fillMaxWidth()) {
                Box(Modifier.fillMaxWidth().testTag(REAL)) { Card(TrendsCard.Heart, loaded) }
                Box(Modifier.fillMaxWidth().testTag(SKELETON)) { Card(TrendsCard.Heart, pending) }
            }
        }
        assertEquals(height(REAL), height(SKELETON), 1f)
    }

    /** The comparison keeps its place in the steps while the period before loads. */
    @Test
    fun theStepsKeepTheirHeightWhenTheComparisonArrives() {
        val parts = TrendsSamples.parts(TrendsPeriod.Week, TrendsSamples.closedWeek)
        val loaded = TrendsSamples.summary(TrendsPeriod.Week, parts)
        val pending =
            TrendsSamples.summary(TrendsPeriod.Week, parts.without(TrendsInput.PreviousDays))
        assertTrue(pending.steps.changePending)
        render(widthDp = 360) {
            Column(Modifier.fillMaxWidth()) {
                Box(Modifier.fillMaxWidth().testTag(REAL)) { Card(TrendsCard.Steps, loaded) }
                Box(Modifier.fillMaxWidth().testTag(SKELETON)) { Card(TrendsCard.Steps, pending) }
            }
        }
        assertEquals(height(REAL), height(SKELETON), 1f)
    }

    /** Each of [cases] against its skeleton in a column [widthDp] wide. */
    private fun assertSameHeights(widthDp: Int, cases: List<Case> = this.cases) {
        var case by mutableStateOf(cases.first())
        render(widthDp) {
            Column(Modifier.fillMaxWidth()) {
                Box(Modifier.fillMaxWidth().testTag(REAL)) { Card(case.card, case.shown) }
                Box(Modifier.fillMaxWidth().testTag(SKELETON)) { Card(case.card, case.loading) }
            }
        }
        val failures = cases.mapNotNull { next ->
            compose.runOnIdle { case = next }
            compose.waitForIdle()
            assertTrue(next.name, next.card.inputs.any { next.loading.showsSkeleton(it) })
            val real = height(REAL)
            val skeleton = height(SKELETON)
            assertTrue(next.name, real > 0f)
            "${next.name}, $widthDp dp: card $real vs skeleton $skeleton"
                .takeIf { abs(real - skeleton) > 1f }
        }
        assertEquals(failures.joinToString("\n"), 0, failures.size)
    }

    @Composable
    private fun Card(card: TrendsCard, summary: TrendsSummary) =
        TrendsCardOf(card, summary, TrendsCardActions({}, {}))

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

        /**
         * The cards whose skeleton has a fixed number of lines; the sports have as many as there
         * are.
         */
        val SKELETONS = listOf(
            TrendsCard.Steps,
            TrendsCard.OnFoot,
            TrendsCard.Effort,
            TrendsCard.Sleep,
            TrendsCard.Heart,
            TrendsCard.Energy,
        )
    }
}
