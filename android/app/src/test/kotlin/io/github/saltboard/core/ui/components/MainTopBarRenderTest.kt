// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.ui.components

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.text.TextLayoutResult
import io.github.saltboard.R
import io.github.saltboard.core.ui.AppLocale
import io.github.saltboard.core.ui.BarTitle
import io.github.saltboard.core.ui.CompactLayout
import io.github.saltboard.core.ui.Format
import io.github.saltboard.core.ui.PeriodKind
import io.github.saltboard.core.ui.PeriodTitles
import io.github.saltboard.core.ui.TopBarForm
import io.github.saltboard.qa.QaRequest
import io.github.saltboard.testing.InWindow
import io.github.saltboard.testing.ShippedLanguageRule
import io.github.saltboard.testing.WindowSize
import io.github.saltboard.testing.shippedLanguages
import io.github.saltboard.testing.wholeBounds
import java.time.LocalDate
import java.time.YearMonth
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.junit.runner.RunWith
import org.robolectric.ParameterizedRobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * The top bar in every shipped language at 320, 360 and 411 dp and 100, 130 and 200 % font, in the
 * real fonts, over every kind of period: title and date are whole, on one line each at 100 %, no
 * word breaks inside, the buttons keep their place and size, and the bar has one form and height for
 * every period of a kind, so a step to another one moves nothing.
 */
@RunWith(ParameterizedRobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = android.app.Application::class)
class MainTopBarRenderTest(private val language: String) {
    private val compose = createAndroidComposeRule<ComponentActivity>()

    @get:Rule
    val rules: RuleChain = RuleChain.outerRule(ShippedLanguageRule(language)).around(compose)

    private val today = LocalDate.parse("2026-12-23") // Wednesday
    private fun week(start: String, now: LocalDate = today) =
        LocalDate.parse(start).let { PeriodTitles.weekBar(it, it.plusDays(6), now) }

    /** Every kind of title, with the longest names of days and months. */
    private fun periods(): Map<String, BarTitle> = mapOf(
        "today" to PeriodTitles.dayBar(today, today),
        "yesterday" to PeriodTitles.dayBar(today.minusDays(1), today),
        "sunday" to LocalDate.parse("2026-09-27").let { PeriodTitles.dayBar(it, it) },
        "day" to PeriodTitles.dayBar(LocalDate.parse("2026-09-28"), today),
        "dayOfAnotherYear" to PeriodTitles.dayBar(LocalDate.parse("2025-09-28"), today),
        "thisWeek" to week("2026-12-21"),
        "lastWeek" to week("2026-12-14"),
        "weekAcrossMonths" to week("2026-09-28"),
        "thisMonth" to PeriodTitles.monthBar(YearMonth.of(2026, 12), today),
        "lastMonth" to PeriodTitles.monthBar(YearMonth.of(2026, 11), today),
        "month" to PeriodTitles.monthBar(YearMonth.of(2026, 9), today),
        // The one week a year that names two years may take a second line.
        NEW_YEAR to week("2026-12-28", LocalDate.parse("2027-02-01")),
        NEW_YEAR_CURRENT to week("2026-12-28", LocalDate.parse("2027-01-02")),
    )

    @Test
    fun titleAndDateAreWholeAndTheButtonsKeepTheirPlace() {
        val periods = periods()
        compose.setContent {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                WindowSize.PHONES.forEach { size ->
                    InWindow(size) {
                        periods.forEach { (name, title) ->
                            Box(Modifier.testTag(name)) { PeriodBar(name, title) }
                        }
                        Box(Modifier.testTag(ACTIVITIES)) {
                            SaltboardMainTopBar(
                                stringResource(R.string.nav_activities),
                                stringResource(R.string.activities_newest_first),
                            )
                        }
                        Box(Modifier.testTag(ME)) {
                            SaltboardMainTopBar(
                                stringResource(R.string.nav_me),
                                stringResource(
                                    R.string.me_since_month,
                                    longestMonth(),
                                ),
                                picture = { Box(Modifier.size(PICTURE_SIZE)) },
                                onSettings = {},
                            )
                        }
                    }
                }
            }
        }
        compose.waitForIdle()
        WindowSize.PHONES.forEach { size ->
            (periods.keys + TITLES).forEach { checkBar(size, it) }
            checkHeights(size, periods.keys + TITLES)
            periods.keys.groupBy(::kindsOf)
                .forEach { (kinds, names) -> checkForm(size, kinds, names) }
        }
    }

    /** The month of a year whose name, as a sentence has it, holds the longest word. */
    private fun longestMonth(): String = (1..12)
        .map { Format.monthYearInText(LocalDate.of(2022, it, 1)) }
        .maxBy { month -> month.split(' ').maxOf { it.length } }

    @Composable
    private fun PeriodBar(name: String, title: BarTitle) {
        SaltboardMainTopBar(
            title = title.firstLine(),
            subtitle = title.detail,
            period = BarPeriod(
                order = 0,
                kinds = kindsOf(name),
                isCurrent = name in CURRENT,
                canGoBack = true,
                canGoForward = name !in CURRENT,
                labels = BarPeriodLabels(PICK, PREVIOUS, NEXT, GO_TO_CURRENT),
                actions = BarPeriodActions(
                    onOpenPicker = {},
                    onPrevious = {},
                    onNext = {},
                    onGoToCurrent = {},
                ),
            ),
        )
    }

    private fun checkBar(size: WindowSize, name: String) {
        val where = "$language $size $name"
        val bar = node(size, name)
        val texts = compose.onAllNodes(inBar(size, name) and HAS_LAYOUT, useUnmergedTree = true)
            .fetchSemanticsNodes()
        // Me names the build's channel, too.
        val most = if (name == ME) 3 else 2
        assertTrue("$where: ${texts.size} texts", texts.size in 1..most)
        texts.forEach { text ->
            val layout = text.layout()
            checkWhole("$where: \"${layout.layoutInput.text}\"", text, layout)
            // Beside the picture, the badge and the settings a long month may wrap on a small phone.
            val mayWrap = name == NEW_YEAR || name == NEW_YEAR_CURRENT ||
                (name == ME && size.widthDp < 360)
            if (size.fontScale == 1f && !mayWrap) {
                assertEquals("$where: ${layout.layoutInput.text}", 1, layout.lineCount)
            }
        }
        val title = texts.first().wholeBounds
        assertInside(where, title, bar.wholeBounds)
        val settings = compose.activity.getString(R.string.settings_title)
        val back = compose.onAllNodes(inBar(size, name) and hasContentDescription(GO_TO_CURRENT))
            .fetchSemanticsNodes().map { GO_TO_CURRENT }
        assertTrue("$where: $back", back.isEmpty() || name !in CURRENT)
        val labels = when (name) {
            ME -> listOf(settings)
            ACTIVITIES -> emptyList()
            else -> STEPS + back
        }
        val buttons = labels.map { it to button(size, name, it).wholeBounds }
        buttons.forEach { (label, box) ->
            assertInside("$where: $label", box, bar.wholeBounds)
            texts.forEach { assertFalse("$where: $label", it.wholeBounds.overlaps(box)) }
        }
        val steps = buttons.filter { it.first in STEPS }.map { it.second }
        // A title that says everything has no date under it.
        val date = texts.getOrNull(1)?.wholeBounds
        checkSteps(where, size, bar.wholeBounds, date, steps)
    }

    /** The arrows stand where the bar's form puts them; [steps] is empty without a period. */
    private fun checkSteps(
        where: String,
        size: WindowSize,
        bar: Rect,
        date: Rect?,
        steps: List<Rect>,
    ) {
        when (CompactLayout.topBarForm(size.widthDp.toFloat(), size.fontScale)) {
            TopBarForm.OneRow -> steps.forEach {
                assertEquals("$where: one row", bar.center.y, it.center.y, 1f)
            }

            TopBarForm.DateBelow, TopBarForm.ScrollsAway -> steps.forEach {
                val inRow = date == null || it.bottom <= date.top + 1f || it.top >= date.bottom - 1f
                assertTrue("$where: in a row", inRow)
            }
        }
    }

    /**
     * The arrows stand in the same place over every period of a screen, whatever its title: every
     * day, and on Trends every week and month. English has room for them beside the title; some
     * languages write a week, or a day of another year, too long for a 320 dp phone.
     */
    private fun checkForm(size: WindowSize, kinds: List<PeriodKind>, names: List<String>) {
        val beside = names.associateWith {
            val title = compose.onAllNodes(inBar(size, it) and HAS_LAYOUT, useUnmergedTree = true)
                .fetchSemanticsNodes().first().wholeBounds
            STEPS.all { step -> button(size, it, step).wholeBounds.overlapsRowOf(title) }
        }
        val what = "$language $size $kinds: beside the title $beside"
        assertEquals(what, 1, beside.values.toSet().size)
        if (language == "en" && size.widthDp / size.fontScale >= BESIDE_FROM_DP) {
            assertTrue(what, beside.values.all { it })
        }
    }

    private fun Rect.overlapsRowOf(other: Rect) = top < other.bottom && other.top < bottom

    /** One row: one height for all periods and screens. Two lines of large text: a limit. */
    private fun checkHeights(size: WindowSize, names: Collection<String>) {
        val heights = names.associateWith { node(size, it).size.height }
        when (CompactLayout.topBarForm(size.widthDp.toFloat(), size.fontScale)) {
            TopBarForm.OneRow -> {
                val usual = heights.filterKeys { it != NEW_YEAR && it != NEW_YEAR_CURRENT }
                // Up to a pixel: a smaller title is centred in the line of the full size.
                val spread = usual.values.max() - usual.values.min()
                assertTrue("$language $size: $heights", spread <= 1)
                // At least: Arabic letters need higher lines.
                assertTrue("$language $size: $heights", usual.values.first() >= ONE_ROW_DP)
            }

            TopBarForm.DateBelow -> if (size.fontScale == 1f) {
                val usual = heights - setOf(NEW_YEAR, NEW_YEAR_CURRENT) - TITLES
                usual.entries.groupBy({ kindOf(it.key) }, { it.value }).values.forEach {
                    assertTrue("$language $size: $heights", it.max() - it.min() <= 1)
                }
            }

            TopBarForm.ScrollsAway -> {
                val height = heights.getValue("today")
                assertTrue("$language $size: today is $height dp", height < TOO_HIGH_DP)
            }
        }
    }

    private fun checkWhole(what: String, node: SemanticsNode, layout: TextLayoutResult) {
        assertFalse("$what drops lines", layout.multiParagraph.didExceedMaxLines)
        assertTrue(
            "$what: ${layout.multiParagraph.height} in ${node.size}",
            layout.multiParagraph.height <= node.size.height + 1f,
        )
        val width = (0 until layout.lineCount)
            .maxOf { layout.getLineRight(it) - layout.getLineLeft(it) }
        assertTrue("$what: $width in ${node.size}", width <= node.size.width + 1f)
        val text = layout.layoutInput.text.text
        // Behind the wave of a Japanese range ("9月28日～", "10月4日") a line may end.
        val starts = (1 until layout.lineCount).map { layout.getLineStart(it) }
            .filter { text[it - 1] != '～' }
        assertTrue(
            "$what breaks inside a word at $starts",
            ChoiceLabelFit.breaksBetweenWords(
                text,
                starts,
                QaRequest.systemLocale(language),
            ),
        )
    }

    private fun assertInside(what: String, box: Rect, outer: Rect) = assertTrue(
        "$what ($box) in $outer",
        box.left >= outer.left - 1f && box.right <= outer.right + 1f &&
            box.top >= outer.top - 1f && box.bottom <= outer.bottom + 1f,
    )

    private fun SemanticsNode.layout(): TextLayoutResult {
        val layouts = mutableListOf<TextLayoutResult>()
        config[SemanticsActions.GetTextLayoutResult].action?.invoke(layouts)
        return layouts.single()
    }

    private fun inBar(size: WindowSize, name: String) =
        hasAnyAncestor(hasTestTag(name) and hasAnyAncestor(hasTestTag(size.toString())))

    private fun node(size: WindowSize, name: String): SemanticsNode = compose.onAllNodes(
        hasTestTag(name) and hasAnyAncestor(hasTestTag(size.toString())),
        useUnmergedTree = true,
    ).fetchSemanticsNodes().single()

    private fun button(size: WindowSize, name: String, label: String): SemanticsNode =
        compose.onAllNodes(inBar(size, name) and hasContentDescription(label))
            .fetchSemanticsNodes().single()

    companion object {
        private const val ACTIVITIES = "activities"
        private const val ME = "me"

        /** The bars without a period. */
        private val TITLES = setOf(ACTIVITIES, ME)
        private const val NEW_YEAR = "newYear"
        private const val NEW_YEAR_CURRENT = "newYearCurrent"
        private const val PICK = "pick"
        private const val PREVIOUS = "previous"
        private const val NEXT = "next"
        private const val GO_TO_CURRENT = "current"
        private val STEPS = listOf(PREVIOUS, NEXT)
        private val CURRENT = setOf("today", "sunday", "thisWeek", "thisMonth", NEW_YEAR_CURRENT)

        /** What the names in [periods] step through. */
        private fun kindOf(name: String): PeriodKind = when {
            name == NEW_YEAR || name == NEW_YEAR_CURRENT -> PeriodKind.Week
            name.contains("week", ignoreCase = true) -> PeriodKind.Week
            name.contains("month", ignoreCase = true) -> PeriodKind.Month
            else -> PeriodKind.Day
        }

        /** What the screen of [name] can show: Trends changes between weeks and months. */
        private fun kindsOf(name: String): List<PeriodKind> = when (kindOf(name)) {
            PeriodKind.Day -> listOf(PeriodKind.Day)
            PeriodKind.Week, PeriodKind.Month -> listOf(PeriodKind.Week, PeriodKind.Month)
        }

        /** The effective width of a 360 dp phone at 130 % font. */
        private const val BESIDE_FROM_DP = 276f

        /** The test window is mdpi: one px is one dp. */
        private const val ONE_ROW_DP = 64
        private const val TOO_HIGH_DP = 178
        private val HAS_LAYOUT =
            SemanticsMatcher.keyIsDefined(SemanticsActions.GetTextLayoutResult)

        @JvmStatic
        @ParameterizedRobolectricTestRunner.Parameters(name = "{0}")
        fun languages(): List<Array<Any>> = shippedLanguages()
    }
}
