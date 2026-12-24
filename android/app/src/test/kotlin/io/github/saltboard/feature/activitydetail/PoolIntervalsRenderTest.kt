// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.activitydetail

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.text.TextLayoutResult
import io.github.saltboard.core.ui.AppLocale
import io.github.saltboard.core.ui.Bidi
import io.github.saltboard.core.ui.Format
import io.github.saltboard.core.ui.FormatSymbols
import io.github.saltboard.core.ui.theme.SaltboardSpacing
import io.github.saltboard.core.ui.theme.SaltboardTheme
import io.github.saltboard.core.units.LengthUnit
import io.github.saltboard.data.fit.FitRuns
import io.github.saltboard.navigation.ShortNavBarLabelsRenderTest
import io.github.saltboard.qa.QaRequest
import io.github.saltboard.testing.FakeAppLanguage
import org.junit.After
import org.junit.Assert.assertEquals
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
 * The intervals card of a pool swim (docs/ux-activity-extras.md 2.5) in every shipped language, on
 * a 360 dp and a 411 dp phone, measured in the real fonts: the title reads number before unit,
 * every interval shows its distance, and selecting one moves nothing.
 */
@RunWith(ParameterizedRobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = android.app.Application::class)
class PoolIntervalsRenderTest(private val language: String, private val width: Int) {
    val compose = createAndroidComposeRule<ComponentActivity>()

    /** The phone's language, direction and width are set before the activity starts. */
    @get:Rule
    val rules: RuleChain = RuleChain.outerRule { base, _ ->
        object : Statement() {
            override fun evaluate() {
                RuntimeEnvironment.setQualifiers(ShortNavBarLabelsRenderTest.qualifiers(language))
                RuntimeEnvironment.setQualifiers("+w${width}dp-h2400dp")
                base.evaluate()
            }
        }
    }.around(compose)

    private val case get() = "$language, $width dp"
    private var selected by mutableStateOf<Int?>(null)

    @After
    fun tearDown() {
        AppLocale.unload()
        FormatSymbols.use()
    }

    @Test
    fun theTitleReadsTheNumberBeforeTheUnitInYards() =
        assertTitleOrder("fit_pool_yards_synthetic.zip", 91.44, LengthUnit.Yards)

    @Test
    fun theTitleReadsTheNumberBeforeTheUnitInMeters() =
        assertTitleOrder("fit_pool_synthetic.zip", 100.0, LengthUnit.Meters)

    @Test
    fun selectingAnIntervalMovesNoDistance() {
        show("fit_pool_yards_synthetic.zip")
        val before = distanceStarts()
        assertEquals("$case: every interval shows its distance", 3, before.size)
        (1..3).forEach { number ->
            selected = number
            compose.waitForIdle()
            distanceStarts().zip(before).forEach { (now, then) ->
                assertEquals("$case, interval $number selected", then.first, now.first, 1f)
                assertEquals("$case, interval $number selected", then.second, now.second, 1f)
            }
        }
    }

    private fun assertTitleOrder(fixture: String, meters: Double, unit: LengthUnit) {
        show(fixture)
        val distance = Format.lengthMeasure(meters, unit)
        val title = textNodes().single { "×" in it.text() }
        val text = title.text()
        // By their first characters: joiners may stand between the others (`unbroken`).
        val times = text.indexOf('×')
        val number = title.layout()
            .getBoundingBox(text.indexOf(distance.number.first(), times))
        val symbol = title.layout()
            .getBoundingBox(text.indexOf(distance.unit.symbol.first(), times))
        val inOrder = if (Bidi.isRtl(Format.locale())) {
            number.left >= symbol.right
        } else {
            number.right <= symbol.left
        }
        assertTrue("$case: \"$text\", number at $number, unit at $symbol", inOrder)
    }

    /** The top and the start edge of every interval's distance, in order. */
    private fun distanceStarts(): List<Pair<Float, Float>> {
        val distance = Bidi.strip(Format.lengthMeasure(91.44, LengthUnit.Yards).text)
        return textNodes().filter { Bidi.strip(it.text()) == distance }.map {
            val end = if (Bidi.isRtl(Format.locale())) it.size.width else 0
            it.positionInRoot.y to it.positionInRoot.x + end
        }
    }

    private fun show(fixture: String) {
        AppLocale.load(
            FakeAppLanguage(system = listOf(QaRequest.systemLocale(language).toLanguageTag())),
        )
        FormatSymbols.load(RuntimeEnvironment.getApplication().resources)
        val file = requireNotNull(javaClass.classLoader?.getResource("fixtures/$fixture"))
        val runs = FitRuns.fromFit(
            requireNotNull(FitRuns.fitBytes(file.readBytes().inputStream())),
        )
        val laps = buildLapsUi(
            requireNotNull(buildLapsModel("lap_swimming", runs)),
            ScopeSeriesSource(null, runs),
            water = true,
            withSpeed = false,
            utcOffsetSeconds = null,
        )!!
        compose.setContent {
            SaltboardTheme(darkTheme = false, dynamicColor = false) {
                Column(Modifier.padding(horizontal = SaltboardSpacing.gutter)) {
                    LapsCard(laps, Color.Blue, Color.Red, selected = selected)
                }
            }
        }
    }

    private fun textNodes(): List<SemanticsNode> = compose.onAllNodes(
        SemanticsMatcher.keyIsDefined(SemanticsActions.GetTextLayoutResult),
        useUnmergedTree = true,
    ).fetchSemanticsNodes()

    private fun SemanticsNode.text(): String =
        config.getOrNull(SemanticsProperties.Text).orEmpty().joinToString()

    private fun SemanticsNode.layout(): TextLayoutResult {
        val layouts = mutableListOf<TextLayoutResult>()
        config[SemanticsActions.GetTextLayoutResult].action?.invoke(layouts)
        return layouts.single()
    }

    companion object {
        @JvmStatic
        @ParameterizedRobolectricTestRunner.Parameters(name = "{0}, {1} dp")
        fun cases(): List<Array<Any>> = AppLocale.SHIPPED.flatMap { language ->
            listOf(360, 411).map { arrayOf<Any>(language, it) }
        }
    }
}
