// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.navigation

import androidx.activity.ComponentActivity
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.adaptive.navigationsuite.NavigationSuiteScaffold
import androidx.compose.material3.adaptive.navigationsuite.NavigationSuiteType
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.platform.WindowInfo
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntSize
import io.github.saltboard.core.ui.AppLocale
import io.github.saltboard.core.ui.theme.SaltboardTheme
import io.github.saltboard.qa.QaRequest
import java.util.Locale
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.junit.rules.TestRule
import org.junit.runner.Description
import org.junit.runner.RunWith
import org.junit.runners.model.Statement
import org.robolectric.ParameterizedRobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * The M3E short navigation bar (Translucent bars off, #247) never cuts a tab label: in every
 * shipped language on a 360 dp phone, LTR and Arabic RTL, with each tab selected in turn, every
 * label it draws is laid out whole on one line (not ellipsized, not wider or taller than its box)
 * and is not clipped by the bar, and it is never drawn smaller than at 100 % font. The font
 * scales: 100 %, 115 % (the largest at which `CompactLayout.showNavLabel` shows all four labels on
 * a 360 dp phone), 130 % and 200 % (only the selected label). At 200 % the selected label of most
 * languages needs more than its 90 dp tab ("Aujourd’hui", "Aktywności", "アクティビティ") and
 * shrinks to fit (`NavBarLabel`). Drawn in the app's theme with native graphics, so the labels are
 * measured in the real fonts; the measurements are printed to the test's standard output.
 */
@RunWith(ParameterizedRobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [31], application = android.app.Application::class)
class ShortNavBarLabelsRenderTest(private val language: String, private val fontScale: Float) {
    private val compose = createAndroidComposeRule<ComponentActivity>()

    /** The phone's language and direction are set before the activity starts. */
    @get:Rule
    val rules: RuleChain = RuleChain.outerRule(LanguageRule()).around(compose)

    @Test
    fun noLabelIsCut() {
        val selected = mutableStateOf(TopLevelDestination.entries.first())
        var base = 0f
        compose.setContent {
            CompositionLocalProvider(
                LocalWindowInfo provides FixedWindow(IntSize(WIDTH_DP, HEIGHT_DP)),
                LocalDensity provides Density(1f, fontScale),
            ) {
                SaltboardTheme(darkTheme = false, dynamicColor = false) {
                    base = MaterialTheme.typography.labelMedium.fontSize.value
                    NavigationSuiteScaffold(
                        navigationItems = {
                            SaltboardNavigationItems(
                                current = selected.value,
                                navigationType = SHORT_BAR,
                                onTab = {},
                            )
                        },
                        navigationSuiteType = SHORT_BAR,
                    ) {}
                }
            }
        }
        val cut = TopLevelDestination.entries.flatMap { tab ->
            compose.runOnIdle { selected.value = tab }
            compose.waitForIdle()
            labels().mapNotNull { label ->
                println("$language ${fontScale}x, ${tab.name} selected: $label")
                label.takeIf { it.cut || it.shownSp * fontScale < base - EPSILON }
            }
        }
        assertTrue("$language at ${fontScale}x, $WIDTH_DP dp: cut labels $cut", cut.isEmpty())
    }

    /** One drawn label: its layout and whether anything of it is cut. */
    private class Label(val text: String, val layout: TextLayoutResult, val clipped: Boolean) {
        val ellipsized = (0 until layout.lineCount).any { layout.isLineEllipsized(it) }
        val wide = layout.multiParagraph.width > layout.size.width + EPSILON
        val tall = layout.multiParagraph.height > layout.size.height + EPSILON
        val cut = ellipsized || clipped || layout.lineCount != 1 || wide || tall

        /** The font size it is drawn at (sp, before the font scale). */
        val shownSp = layout.layoutInput.style.fontSize.value

        override fun toString(): String {
            val whole = layout.multiParagraph.intrinsics.maxIntrinsicWidth
            val room = layout.layoutInput.constraints.maxWidth
            return "\"$text\" at $shownSp sp needs $whole of $room dp, box ${layout.size}, " +
                "text height ${layout.multiParagraph.height}, ${layout.lineCount} line(s), " +
                "ellipsized $ellipsized, clipped $clipped"
        }
    }

    /** Every text the bar draws, from the unmerged tree. */
    private fun labels(): List<Label> = compose.onAllNodes(
        SemanticsMatcher.keyIsDefined(SemanticsActions.GetTextLayoutResult),
        useUnmergedTree = true,
    ).fetchSemanticsNodes().map { node ->
        val layouts = mutableListOf<TextLayoutResult>()
        node.config[SemanticsActions.GetTextLayoutResult].action?.invoke(layouts)
        val text = node.config.getOrNull(SemanticsProperties.Text).orEmpty().joinToString()
        Label(text, layouts.single(), clipped(node))
    }

    /** Whether an ancestor's clip or the window's edge cuts any of [node]. */
    private fun clipped(node: SemanticsNode): Boolean {
        val shown = node.boundsInRoot
        val whole = node.size
        val window = shown.left < 0f || shown.right > WIDTH_DP
        val cut = shown.width < whole.width - EPSILON || shown.height < whole.height - EPSILON
        return window || cut
    }

    /** Sets the phone's locale and layout direction; restores the JVM's default locale after. */
    private inner class LanguageRule : TestRule {
        override fun apply(base: Statement, description: Description): Statement =
            object : Statement() {
                override fun evaluate() {
                    val default = Locale.getDefault()
                    RuntimeEnvironment.setQualifiers(qualifiers(language))
                    Locale.setDefault(QaRequest.systemLocale(language))
                    try {
                        base.evaluate()
                    } finally {
                        Locale.setDefault(default)
                    }
                }
            }
    }

    /** A window of a fixed size: the width [io.github.saltboard.core.ui.windowWidthDp] reads. */
    private class FixedWindow(private val size: IntSize) : WindowInfo {
        override val isWindowFocused: Boolean = true
        override val containerSize: IntSize get() = size
    }

    companion object {
        private const val WIDTH_DP = 360
        private const val HEIGHT_DP = 640
        private const val EPSILON = 0.5f
        private val SHORT_BAR = NavigationSuiteType.ShortNavigationBarCompact

        /** Resource qualifiers of a shipped [language] on a 360 dp mdpi phone (1 px = 1 dp). */
        fun qualifiers(language: String): String {
            val locale = when (language) {
                "zh-Hans" -> "b+zh+Hans+CN"

                "zh-Hant" -> "b+zh+Hant+TW"

                else -> QaRequest.systemLocale(language).let {
                    if (it.country.isEmpty()) it.language else "${it.language}-r${it.country}"
                }
            }
            val direction = if (language == "ar") "ldrtl" else "ldltr"
            return "$locale-$direction-w${WIDTH_DP}dp-h${HEIGHT_DP}dp-mdpi"
        }

        /** Every shipped language at each of [FONT_SCALES]. */
        @JvmStatic
        @ParameterizedRobolectricTestRunner.Parameters(name = "{0} {1}x")
        fun cases(): List<Array<Any>> =
            AppLocale.SHIPPED.flatMap { language -> FONT_SCALES.map { arrayOf<Any>(language, it) } }

        private val FONT_SCALES = listOf(1f, 1.15f, 1.3f, 2f)
    }
}
