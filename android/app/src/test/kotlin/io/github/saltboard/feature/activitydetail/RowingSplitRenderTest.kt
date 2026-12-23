// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.activitydetail

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import io.github.saltboard.R
import io.github.saltboard.core.metric.PaceLength
import io.github.saltboard.core.ui.AppLocale
import io.github.saltboard.core.ui.Bidi
import io.github.saltboard.core.ui.Format
import io.github.saltboard.core.ui.FormatSymbols
import io.github.saltboard.core.ui.art.CardDecoration
import io.github.saltboard.core.ui.theme.SaltboardSpacing
import io.github.saltboard.core.ui.theme.SaltboardTheme
import io.github.saltboard.core.units.LengthUnit
import io.github.saltboard.data.fit.FitRuns
import io.github.saltboard.feature.metricdetail.ChoiceLabelFit
import io.github.saltboard.navigation.ShortNavBarLabelsRenderTest
import io.github.saltboard.qa.QaRequest
import io.github.saltboard.testing.FakeAppLanguage
import java.util.Locale
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.junit.runner.RunWith
import org.junit.runners.model.Statement
import org.robolectric.ParameterizedRobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * The rowing detail on a 360 dp phone at 100 % font, in every shipped language, measured in the
 * real fonts (#260): the Avg split tile shows its whole value with the unit ("2:05 /500 m", never
 * "2:05 /500"), and the laps table's split header ("Split /500 m") is laid out whole, on at most
 * two lines, never ellipsized; at 200 % font the wrapped values keep their labels. The cards sit
 * inside the screen's gutters, as on the detail.
 */
@RunWith(ParameterizedRobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = android.app.Application::class)
class RowingSplitRenderTest(private val language: String) {
    val compose = createAndroidComposeRule<ComponentActivity>()

    /** The phone's language and direction are set before the activity starts. */
    @get:Rule
    val rules: RuleChain = RuleChain.outerRule { base, _ ->
        object : Statement() {
            override fun evaluate() {
                RuntimeEnvironment.setQualifiers(ShortNavBarLabelsRenderTest.qualifiers(language))
                base.evaluate()
            }
        }
    }.around(compose)

    @After
    fun tearDown() {
        AppLocale.unload()
        FormatSymbols.use()
    }

    @Test
    fun theSplitTileAndTheLapsHeaderAreWhole() {
        show(fontScale = 1f)
        val app = RuntimeEnvironment.getApplication()
        val texts = drawnTexts()
        // The tile's value, "2:05 /500 m": the number, then the whole unit.
        val value = requireNotNull(ActivityFormat.pacePerLength(4.0, PaceLength.Rowing500m))
        val split = texts.single { Bidi.strip(it.text).startsWith(value.number) }
        assertTrue(
            "$language: $split",
            Bidi.strip(split.text).replace('\u00A0', ' ').endsWith(value.unit),
        )
        assertTrue("$language: $split", split.whole && split.lines == 1)
        val header = app.getString(R.string.act_col_split_per_meters, Format.integer(500))
        val head = texts.single { it.text == header }
        assertTrue("$language: $head", head.whole && head.lines <= 2)
    }

    /**
     * At 200 % font the header names the first two columns, whole, and every wrapped value of a lap
     * stands after its own column label (#278).
     */
    @Test
    fun atDoubleFontEveryValueKeepsItsColumnLabel() {
        show(fontScale = 2f)
        val app = RuntimeEnvironment.getApplication()
        val texts = drawnTexts()
        val header = app.getString(R.string.act_col_split_per_meters, Format.integer(500))
        listOf(app.getString(R.string.act_col_lap), header).forEach { label ->
            // The last one: some languages title the card with the same word, above the table.
            val head = texts.last { it.text == label }
            assertTrue("$language: $head", head.whole)
        }
        val vsAverage = app.getString(R.string.act_col_vs_avg)
        val heartRate = app.getString(R.string.act_col_avg_hr)
        val locale = QaRequest.systemLocale(language)
        listOf(vsAverage, heartRate).forEach { label ->
            val labelled = texts.filter { label in it.text }
            assertEquals("$language: $label", LAPS, labelled.size)
            labelled.forEach {
                assertFalse("$language: $it", it.cut)
                assertTrue("$language, a label parts from its value: $it", it.keepsParts(locale))
            }
        }
        // The mark beside the number wraps between words instead of being cut.
        val fastest = texts.single { it.text.startsWith("★") }
        assertFalse("$language: $fastest", fastest.cut)
        assertTrue("$language: $fastest", fastest.breaksBetweenWords(locale))
    }

    /**
     * At 100 % font the fastest lap's mark keeps its star and its word whole on one line, in the
     * wide and the narrow lap columns (#285).
     */
    @Test
    fun atNormalFontTheFastestMarkIsWhole() {
        loadLanguage()
        val cards = listOf(
            laps("running", "fit_run_laps_synthetic.zip"),
            laps("indoor_rowing", "fit_rowing_laps_synthetic.zip"),
            laps("lap_swimming", "fit_pool_synthetic.zip"),
        )
        compose.setContent {
            SaltboardTheme(darkTheme = false, dynamicColor = false) {
                Column(
                    Modifier
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = SaltboardSpacing.gutter),
                ) {
                    cards.forEach {
                        LapsCard(it, Color.Blue, Color.Red, selected = null, onSelect = {})
                    }
                }
            }
        }
        val word = RuntimeEnvironment.getApplication().getString(R.string.act_laps_fastest)
        val marks = drawnTexts().filter { it.text.startsWith("★") }
        assertEquals(language, cards.size, marks.size)
        marks.forEach {
            assertTrue("$language: $it", it.text.endsWith(word))
            assertFalse("$language: $it", it.cut)
            assertTrue("$language: $it", it.lines == 1 && it.fitsWidth)
        }
    }

    /**
     * The distance of a yard pool's intervals is whole at 100 % font: beside the number where it
     * fits, else under it ("100 ياردة").
     */
    @Test
    fun atNormalFontAYardPoolsDistancesAreWhole() {
        loadLanguage()
        val card = laps("lap_swimming", "fit_pool_yards_synthetic.zip")
        compose.setContent {
            SaltboardTheme(darkTheme = false, dynamicColor = false) {
                Column(Modifier.padding(horizontal = SaltboardSpacing.gutter)) {
                    LapsCard(card, Color.Blue, Color.Red, selected = null, onSelect = {})
                }
            }
        }
        val distance = Bidi.strip(Format.lengthMeasure(91.44, LengthUnit.Yards).text)
        val drawn = drawnTexts().filter { Bidi.strip(it.text) == distance }
        // The fastest interval shows its mark instead.
        assertEquals(language, 2, drawn.size)
        drawn.forEach { assertTrue("$language: $it", !it.cut && it.fitsWidth && it.fitsHeight) }
    }

    /** At 200 % font the disc grows with its number: no digit loses its bottom. */
    @Test
    fun atDoubleFontTheLapNumbersFitTheirDiscs() {
        show(fontScale = 2f)
        val numbers = (1..LAPS).map { Format.integer(it) }
        // The laps' numbers; another bare number on the cards must fit its box as well.
        val drawn = drawnTexts().filter { it.text in numbers }
        assertEquals(language, numbers.toSet(), drawn.map { it.text }.toSet())
        drawn.forEach { assertTrue("$language: $it", it.fitsHeight) }
    }

    /** Two and three digits widen the disc instead of losing their sides. */
    @Test
    fun atDoubleFontLongLapNumbersFitTheirDiscs() {
        loadLanguage()
        compose.setContent {
            val density = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(density.density, 2f)) {
                SaltboardTheme(darkTheme = false, dynamicColor = false) {
                    Column { LONG_NUMBERS.forEach { NumberDisc(it, Color.Blue) } }
                }
            }
        }
        val discs = drawnTexts()
        assertEquals(language, LONG_NUMBERS.size, discs.size)
        discs.forEach { assertTrue("$language: $it", it.fitsHeight && it.fitsWidth) }
    }

    private fun loadLanguage() {
        AppLocale.load(
            FakeAppLanguage(system = listOf(QaRequest.systemLocale(language).toLanguageTag())),
        )
        FormatSymbols.load(RuntimeEnvironment.getApplication().resources)
    }

    /** The stats grid and the laps card of the synthetic rowing session, at [fontScale]. */
    private fun show(fontScale: Float) {
        loadLanguage()
        val stats = listOfNotNull(
            ActivityFormat.distance(2_300.0)?.let { StatItem(R.string.act_stat_distance, it) },
            ActivityFormat.duration(565.0)?.let { StatItem(R.string.act_stat_duration, it) },
            ActivityFormat.pacePerLength(4.0, PaceLength.Rowing500m)?.let {
                StatItem(R.string.act_stat_avg_split, it)
            },
        )
        val laps = laps("indoor_rowing", "fit_rowing_laps_synthetic.zip")
        compose.setContent {
            val density = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(density.density, fontScale)) {
                SaltboardTheme(darkTheme = false, dynamicColor = false) {
                    Column(
                        Modifier
                            .verticalScroll(rememberScrollState())
                            .padding(horizontal = SaltboardSpacing.gutter),
                    ) {
                        StatsGrid(stats, null, Color.Blue, false, CardDecoration.None)
                        LapsCard(laps, Color.Blue, Color.Red, selected = null, onSelect = {})
                    }
                }
            }
        }
    }

    /** The laps of the synthetic FIT file [fixture], as an activity of [type]. */
    private fun laps(type: String, fixture: String): LapsUi {
        val file = requireNotNull(javaClass.classLoader?.getResource("fixtures/$fixture"))
        val runs = FitRuns.fromFit(
            requireNotNull(FitRuns.fitBytes(file.readBytes().inputStream())),
        )
        return buildLapsUi(
            requireNotNull(buildLapsModel(type, runs)),
            ScopeSeriesSource(null, runs),
            water = false,
            withSpeed = false,
            utcOffsetSeconds = null,
        )!!
    }

    /** One drawn text: its layout and whether any of it is cut. */
    private class Drawn(val text: String, private val layout: TextLayoutResult) {
        val lines = layout.lineCount
        val ellipsized = (0 until lines).any { layout.isLineEllipsized(it) }
        val whole = !ellipsized && !layout.hasVisualOverflow

        /**
         * Whether lines are missing. For a text as wide as its content: [whole] compares it with
         * the width it was offered, so it is false there even when every glyph is drawn.
         */
        val cut = ellipsized || layout.multiParagraph.didExceedMaxLines

        /** Whether the box is as tall as the text needs. */
        val fitsHeight = layout.multiParagraph.height <= layout.size.height + 0.5f

        /** Whether the box is as wide as the text needs on one line. */
        val fitsWidth =
            layout.multiParagraph.intrinsics.maxIntrinsicWidth <= layout.size.width + 0.5f

        /** Whether every line ends where [locale] lets a line break. */
        fun breaksBetweenWords(locale: Locale): Boolean =
            ChoiceLabelFit.fits(layout, Int.MAX_VALUE, locale)

        /**
         * Whether every "label value" part between the dots stays on one line; one wider than a
         * line starts its own line and breaks between words.
         */
        fun keepsParts(locale: Locale): Boolean = PART.findAll(text).all { part ->
            val first = layout.getLineForOffset(part.range.first)
            val last = layout.getLineForOffset(part.range.last)
            first == last ||
                (part.range.first == layout.getLineStart(first) && breaksBetweenWords(locale))
        }

        override fun toString(): String = "\"$text\": $lines line(s), ellipsized $ellipsized, " +
            "lines from ${(0 until lines).map { layout.getLineStart(it) }}, " +
            "height ${layout.multiParagraph.height} in ${layout.size.height}, " +
            "whole $whole, needs ${layout.multiParagraph.intrinsics.maxIntrinsicWidth} of " +
            "${layout.layoutInput.constraints.maxWidth} px"
    }

    /** Every text the cards draw, from the unmerged tree (also under a tile's cleared node). */
    private fun drawnTexts(): List<Drawn> = compose.onAllNodes(
        SemanticsMatcher.keyIsDefined(SemanticsActions.GetTextLayoutResult),
        useUnmergedTree = true,
    ).fetchSemanticsNodes().mapNotNull { node ->
        val layouts = mutableListOf<TextLayoutResult>()
        node.config[SemanticsActions.GetTextLayoutResult].action?.invoke(layouts)
        val text = node.config.getOrNull(SemanticsProperties.Text).orEmpty().joinToString()
        layouts.singleOrNull()?.let { Drawn(text, it) }
    }

    companion object {
        /** Laps of the synthetic rowing session. */
        private const val LAPS = 5

        private val LONG_NUMBERS = listOf(10, 42, 118)

        /** A "label value" part of a " · " list, without the spaces around it. */
        private val PART = Regex("""[^·\s\u00A0](?:[^·]*[^·\s\u00A0])?""")

        @JvmStatic
        @ParameterizedRobolectricTestRunner.Parameters(name = "{0}")
        fun languages(): List<Array<Any>> = AppLocale.SHIPPED.map { arrayOf<Any>(it) }
    }
}
