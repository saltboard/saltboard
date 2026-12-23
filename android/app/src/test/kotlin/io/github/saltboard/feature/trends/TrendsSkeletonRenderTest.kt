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
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import io.github.saltboard.R
import io.github.saltboard.core.time.DateRange
import io.github.saltboard.core.ui.GuideNumbers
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
 * Each Week/Month card's skeleton has the height of the card it stands for (no layout jump when
 * its parts arrive, docs/ux-empty-states.md section 2): the card drawn with [TrendsSamples] (every
 * part with data, so every change, "usual" and legend line shows) is measured against its
 * skeleton on a 360 dp phone and at 600 dp, for a closed week, a running week, a closed month,
 * its first day (only the nights have a change line), a month three days in (the Sleep and HRV
 * summary lines need more days than that) and a month with the hot-season note.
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

    private fun cases(
        period: TrendsPeriod,
        range: DateRange,
        kinds: List<TrendsCardKind>,
        today: LocalDate = TrendsSamples.today,
    ) = kinds.map { kind ->
        val parts = TrendsSamples.parts(period, range, today)
        Case(
            kind,
            TrendsSamples.summary(period, parts, today),
            TrendsSamples.summary(period, parts.without(kind.inputs), today),
        )
    }

    private val cases =
        cases(TrendsPeriod.Week, TrendsSamples.closedWeek, WEEK_CARDS) +
            // Four days in: the HRV share already shows, the usual sleep times not yet.
            cases(
                TrendsPeriod.Week,
                TrendsSamples.runningWeek,
                listOf(TrendsCardKind.Totals, TrendsCardKind.Sleep, TrendsCardKind.Hrv),
            ) +
            // Monday: no completed day yet, so the day metrics have no change line.
            cases(
                TrendsPeriod.Week,
                TrendsSamples.runningWeek,
                WEEK_CARDS,
                today = TrendsSamples.runningWeek.start,
            ) +
            // Three days in: neither summary line shows, and neither skeleton keeps room for it.
            cases(
                TrendsPeriod.Month,
                TrendsSamples.runningMonth,
                listOf(TrendsCardKind.Sleep, TrendsCardKind.Hrv),
            ) +
            cases(
                TrendsPeriod.Month,
                TrendsSamples.closedMonth,
                listOf(TrendsCardKind.Totals, TrendsCardKind.Calendar),
            ) +
            // October after September: the hot-season note shows, and both skeletons keep room.
            cases(
                TrendsPeriod.Month,
                DateRange.month(LocalDate.parse("2026-10-01")),
                listOf(TrendsCardKind.RestingHr, TrendsCardKind.Sleep),
            )

    @Test
    fun skeletonsHaveTheCardsHeightOnAPhone() = assertSameHeights(widthDp = 360)

    @Test
    fun skeletonsHaveTheCardsHeightOnAWideScreen() = assertSameHeights(widthDp = 600)

    /**
     * The invisible sample texts that size the placeholders (a change line, a legend) are never
     * read by TalkBack: not in a loaded card waiting for its comparison period or baseline, and
     * not in a skeleton.
     */
    @Test
    fun placeholderSamplesAreNotRead() {
        val parts = TrendsSamples.parts(TrendsPeriod.Week, TrendsSamples.closedWeek).without(
            TrendsInput.PreviousDays,
            TrendsInput.PreviousSleep,
            TrendsInput.PreviousActivities,
            TrendsInput.Baseline,
            TrendsInput.Hrv,
        )
        val summary = TrendsSamples.summary(TrendsPeriod.Week, parts)
        assertTrue(summary.steps.changePending && summary.steps.baselinePending)
        val kinds = listOf(
            TrendsCardKind.Totals,
            TrendsCardKind.Steps,
            TrendsCardKind.Sleep,
            TrendsCardKind.RestingHr,
            TrendsCardKind.Hrv,
        )
        render(widthDp = 360) {
            Column(Modifier.fillMaxWidth()) {
                kinds.forEach { TrendsCardSlot(it, summary, isCurrent = false, onOpenDay = {}) }
            }
        }
        val legend = compose.activity.getString(R.string.trends_hrv_band_legend)
        val usualBand = compose.activity.getString(
            R.string.metric_legend_usual_band,
            GuideNumbers.baselineDays(),
            GuideNumbers.restingHrBand(),
        )
        // The merged tree is what TalkBack reads: cleared semantics leave no node there (the
        // unmerged test tree still lists the cleared children).
        for (text in listOf(HIGHER, legend, usualBand)) {
            compose.onAllNodes(hasText(text, substring = true)).assertCountEquals(0)
        }
    }

    /**
     * The resting HR card keeps the place of its band legend while the baseline loads, so it has
     * the same height before and after the baseline arrives (no jump under it).
     */
    @Test
    fun restingHrCardKeepsItsHeightWhenTheBaselineArrives() {
        val parts = TrendsSamples.parts(TrendsPeriod.Week, TrendsSamples.closedWeek)
        val loaded = TrendsSamples.summary(TrendsPeriod.Week, parts)
        val pending = TrendsSamples.summary(TrendsPeriod.Week, parts.without(TrendsInput.Baseline))
        assertTrue(loaded.restingHr.baseline != null && pending.restingHr.baselinePending)
        render(widthDp = 360) {
            Column(Modifier.fillMaxWidth()) {
                Box(Modifier.fillMaxWidth().testTag(REAL)) {
                    TrendsCardSlot(
                        TrendsCardKind.RestingHr,
                        loaded,
                        isCurrent = false,
                        onOpenDay = {},
                    )
                }
                Box(Modifier.fillMaxWidth().testTag(BASELINE_PENDING)) {
                    TrendsCardSlot(
                        TrendsCardKind.RestingHr,
                        pending,
                        isCurrent = false,
                        onOpenDay = {},
                    )
                }
            }
        }
        assertEquals(height(REAL), height(BASELINE_PENDING), 1f)
    }

    /**
     * In German the line of a changed value ("+20% · Höher als in der Woche davor") is much longer
     * than that of an unchanged one ("Etwa wie in der Woche davor") and takes a line more in a
     * phone's tiles.
     */
    @Test
    @Config(qualifiers = "de-w600dp-h3000dp-mdpi")
    fun totalsSkeletonFitsChangedValuesInGerman() = assertSameHeights(
        widthDp = 360,
        cases = cases(TrendsPeriod.Week, TrendsSamples.closedWeek, listOf(TrendsCardKind.Totals)),
    )

    /** Each of [cases] against its skeleton in a column [widthDp] wide. */
    private fun assertSameHeights(widthDp: Int, cases: List<Case> = this.cases) {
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

    private fun label(kind: TrendsCardKind): String = compose.activity.getString(kind.loadingLabel)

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
        const val BASELINE_PENDING = "baseline-pending"

        /** The words of the change placeholder's sample ("+10% · Higher than last week"). */
        const val HIGHER = "Higher than"

        /** The cards of a week (the calendar is Month only). */
        val WEEK_CARDS = TrendsCardKind.entries - TrendsCardKind.Calendar
    }
}
