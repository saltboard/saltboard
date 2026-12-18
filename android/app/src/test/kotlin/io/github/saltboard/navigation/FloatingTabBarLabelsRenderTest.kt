// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.navigation

import android.content.Context
import android.content.res.Configuration
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import io.github.saltboard.core.ui.AppLocale
import io.github.saltboard.core.ui.CompactLayout
import io.github.saltboard.core.ui.theme.SaltboardCorners
import io.github.saltboard.core.ui.theme.SaltboardTheme
import io.github.saltboard.core.ui.theme.typographyFor
import io.github.saltboard.qa.QaRequest
import java.io.File
import java.util.Locale
import javax.xml.parsers.DocumentBuilderFactory
import kotlin.math.abs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.w3c.dom.Element

/**
 * The floating tab bar's labels on a 360 dp phone (#231), rendered with native graphics in every
 * shipped language in its own type scale ([typographyFor]: Roboto Flex, or the system font for
 * Arabic, Chinese and Japanese), Arabic right to left, at 100 % and 200 % font (linear, larger
 * than Android 14's non-linear scale), with Today and with Activities selected: frame by frame
 * while the bar minimises and expands, and at rest, no label is ever ellipsized or cut, and every
 * tab is named by its whole label, shown or as its content description (a label that does not fit
 * whole leaves the tab its icon), is a `Role.Tab`, and only the current tab is selected. The labels
 * are read from each `values*` folder's `strings*.xml`.
 * With "Smooth corners" (#42) a pill's short sides leave no room for smoothing, so its ends stay
 * circular where the label sits and the label keeps the same room (within a quarter dp).
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(
    sdk = [31],
    application = android.app.Application::class,
    qualifiers = "w360dp-h4000dp-mdpi",
)
class FloatingTabBarLabelsRenderTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    /** One label (with its font scale in [name]) laid out in its tab. */
    private class Fitted(
        val name: String,
        val corners: SaltboardCorners,
        val inset: Float,
        val room: Float,
        val layout: TextLayoutResult,
    ) {
        override fun toString() = "$name: inset $inset, room $room, laid out ${layout.size}"
    }

    /** One rendered bar: its [language] at [fontScale] with [selected] as the current tab. */
    private class Bar(
        val language: String,
        val fontScale: Float,
        val selected: TopLevelDestination,
        val locale: Locale,
        val labels: List<String>,
    ) {
        override fun toString() = "$language at ${fontScale}x, ${selected.name} selected"
    }

    private var minimized by mutableStateOf(false)

    @Test
    fun labelsAreWholeWhileTheBarMinimisesAndExpandsAndAtRest() {
        val english = labelsIn(Locale.ENGLISH)
        val bars = AppLocale.SHIPPED.flatMap { language ->
            val locale = QaRequest.systemLocale(language)
            val labels = labelsIn(locale)
            if (language != "en") {
                // The strings really are the language's own, not the English fallback.
                assertTrue("$language has its own labels", labels != english)
            }
            FONT_SCALES.flatMap { fontScale ->
                SELECTED.map { Bar(language, fontScale, it, locale, labels) }
            }
        }
        compose.setContent {
            SaltboardTheme(darkTheme = false, dynamicColor = false) {
                Column {
                    bars.forEachIndexed { index, bar -> LocalizedBar(bar, index) }
                }
            }
        }
        compose.waitForIdle()
        val shown = assertAtRest(bars)
        compose.mainClock.autoAdvance = false
        minimized = true
        repeat(FRAMES) {
            compose.mainClock.advanceTimeByFrame()
            assertNoCutLabel(bars, "minimising, frame $it")
        }
        minimized = false
        repeat(FRAMES) {
            compose.mainClock.advanceTimeByFrame()
            assertNoCutLabel(bars, "expanding, frame $it")
        }
        compose.mainClock.autoAdvance = true
        compose.waitForIdle()
        assertEquals("the same labels after expanding", shown, assertAtRest(bars))
        // Room for every label in English at 100 % font on 360 dp (CompactNavRenderTest).
        val englishAt100 = bars.indexOfFirst { it.language == "en" && it.fontScale == 1f }
        assertEquals(english, shown[englishAt100])
        // Shown in the test log: which labels each language shows at rest.
        println("Floating tab bar labels at rest on 360 dp:")
        bars.zip(shown).forEach { (bar, labels) -> println("  $bar: $labels") }
    }

    /** [bar] in its language, direction and font scale, tagged `bar<index>`. */
    @Composable
    private fun LocalizedBar(bar: Bar, index: Int) {
        val context = LocalContext.current
        val configuration = remember {
            Configuration(context.resources.configuration).apply { setLocale(bar.locale) }
        }
        val localized = remember { context.createConfigurationContext(configuration) }
        val direction = if (bar.language == "ar") LayoutDirection.Rtl else LayoutDirection.Ltr
        CompositionLocalProvider(
            LocalContext provides localized,
            LocalConfiguration provides configuration,
            LocalLayoutDirection provides direction,
            LocalDensity provides Density(LocalDensity.current.density, bar.fontScale),
        ) {
            MaterialTheme(
                colorScheme = MaterialTheme.colorScheme,
                shapes = MaterialTheme.shapes,
                typography = typographyFor(bar.locale),
            ) {
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(BAR_SLOT_DP.dp)
                        .testTag("bar$index"),
                ) {
                    FloatingTabBar(
                        current = bar.selected,
                        minimized = minimized,
                        onSelect = {},
                        onExpand = {},
                    )
                }
            }
        }
    }

    /**
     * Every label in every bar at rest is whole, and every tab is named by its whole label.
     * Returns the labels each bar shows.
     */
    private fun assertAtRest(bars: List<Bar>): List<List<String>> {
        assertNoCutLabel(bars, "at rest")
        assertNotClipped(bars)
        return bars.mapIndexed { index, bar ->
            val tabs = compose.onAllNodes(
                SemanticsMatcher.keyIsDefined(SemanticsProperties.Selected) and
                    hasAnyAncestor(hasTestTag("bar$index")),
            ).fetchSemanticsNodes()
            assertEquals("$bar: four tabs", bar.labels.size, tabs.size)
            tabs.forEachIndexed { tab, node ->
                val text = node.config.getOrNull(SemanticsProperties.Text).orEmpty()
                    .map { it.text }
                val description =
                    node.config.getOrNull(SemanticsProperties.ContentDescription).orEmpty()
                assertEquals("$bar: tab $tab named", listOf(bar.labels[tab]), text + description)
                assertEquals("$bar: tab $tab role", Role.Tab, node.config[SemanticsProperties.Role])
                val selected = TopLevelDestination.entries[tab] == bar.selected
                assertEquals(
                    "$bar: tab $tab selected",
                    selected,
                    node.config[SemanticsProperties.Selected],
                )
            }
            labelNodes(index).map { it.config[SemanticsProperties.Text].single().text }
        }
    }

    /** No label in [bars] is ellipsized, cut or wrapped ([phase] names the moment). */
    private fun assertNoCutLabel(bars: List<Bar>, phase: String) {
        bars.indices.forEach { index ->
            labelNodes(index).forEach { node ->
                val layout = layoutOf(node)
                val text = layout.layoutInput.text.text
                val what = "${bars[index]}, $phase: \"$text\""
                assertEquals("$what on one line", 1, layout.lineCount)
                assertFalse("$what ellipsized", layout.isLineEllipsized(0))
                // The whole line fits the box it is drawn in (within a px of rounding).
                val line = layout.multiParagraph.intrinsics.maxIntrinsicWidth
                val box = layout.size.width
                assertTrue("$what: line $line px in a $box px box", line <= box + 1f)
                assertEquals("$what cut", text.length, layout.getLineEnd(0))
            }
        }
    }

    /**
     * At rest no label in [bars] is clipped by its tab or the bar: its bounds in the root, which
     * every ancestor clips, keep its whole laid-out size (within a px of rounding). The tab clips
     * its content only while its width animates.
     */
    private fun assertNotClipped(bars: List<Bar>) {
        bars.indices.forEach { index ->
            labelNodes(index).forEach { node ->
                val text = node.config[SemanticsProperties.Text].single().text
                val visible = node.boundsInRoot
                val laidOut = node.size
                val what = "${bars[index]}, at rest: \"$text\" shows $visible of $laidOut px"
                assertTrue("$what (width)", visible.width >= laidOut.width - 1f)
                assertTrue("$what (height)", visible.height >= laidOut.height - 1f)
            }
        }
    }

    /** The label texts drawn in bar [index]. */
    private fun labelNodes(index: Int): List<SemanticsNode> = compose.onAllNodes(
        SemanticsMatcher.keyIsDefined(SemanticsProperties.Text) and
            hasAnyAncestor(hasTestTag("bar$index")),
        useUnmergedTree = true,
    ).fetchSemanticsNodes()

    private fun layoutOf(node: SemanticsNode): TextLayoutResult {
        val results = mutableListOf<TextLayoutResult>()
        node.config[SemanticsActions.GetTextLayoutResult].action?.invoke(results)
        assertEquals("one text layout", 1, results.size)
        return results.single()
    }

    /** The tab labels in [locale], in tab order. */
    private fun labelsIn(locale: Locale): List<String> {
        val configuration = Configuration(compose.activity.resources.configuration)
        configuration.setLocale(locale)
        val context: Context = compose.activity.createConfigurationContext(configuration)
        return TopLevelDestination.entries.map { context.getString(it.label) }
    }

    @Test
    fun smoothEndsLeaveTheLabelTheSameRoom() {
        val labels = shippedLabels()
        val all = fitAll(labels, listOf(1f, 2f), CORNERS)
        val circular = all.filter { it.corners == SaltboardCorners.Circular }
        val smooth = all.filter { it.corners == SaltboardCorners.Smooth }
        assertEquals(circular.size, smooth.size)
        val different = circular.zip(smooth).filter { (c, s) -> abs(s.inset - c.inset) > EPSILON }
        assertTrue("Smooth pill ends change the label's room: $different", different.isEmpty())
    }

    private fun fitAll(
        labels: List<String>,
        fontScales: List<Float>,
        corners: List<SaltboardCorners>,
    ): List<Fitted> {
        val tabs = TopLevelDestination.entries.size
        val sideInset = CompactLayout.floatingTabBarSideInsetDp(WIDTH_DP)
        val tab = FloatingTabBarDefaults.itemWidth((WIDTH_DP - 2 * sideInset).dp, tabs)
        val fitted = mutableListOf<Fitted>()
        compose.setContent {
            SaltboardTheme(darkTheme = false, dynamicColor = false) {
                val measurer = rememberTextMeasurer()
                val style = MaterialTheme.typography.labelMediumEmphasized
                fontScales.forEach { fontScale ->
                    // 1 px = 1 dp, so the sizes below are in dp.
                    val density = Density(1f, fontScale)
                    for ((ends, label) in corners.flatMap { c -> labels.map { c to it } }) {
                        val measured = measurer.measure(label, style, density = density)
                        val height = measured.size.height.dp
                        val inset = FloatingTabBarDefaults.labelInset(
                            radius = FloatingTabBarDefaults.LensHeight / 2,
                            labelOffset = (FloatingTabBarDefaults.IconSize - height) / 2,
                            labelHeight = height,
                            corners = ends,
                            width = tab,
                        )
                        val room = tab - inset * 2
                        val maxWidth = room.value.toInt().coerceAtLeast(0)
                        val layout = measurer.measure(
                            label,
                            style,
                            overflow = TextOverflow.Ellipsis,
                            maxLines = 1,
                            constraints = Constraints(maxWidth = maxWidth),
                            density = density,
                        )
                        val name = "\"$label\" at ${fontScale}x, ${ends.style}"
                        fitted += Fitted(name, ends, inset.value, room.value, layout)
                    }
                }
            }
        }
        compose.waitForIdle()
        return fitted
    }

    private fun shippedLabels(): List<String> {
        val names = TopLevelDestination.entries.map {
            compose.activity.resources.getResourceEntryName(it.label)
        }
        val labels = labelsByFolder(names)
        assertEquals(SHIPPED_FOLDERS, labels.keys)
        return labels.values.flatten().distinct()
    }

    /** The [names]d strings of every `values*` folder that has them all, by folder. */
    private fun labelsByFolder(names: List<String>): Map<String, List<String>> {
        val res = listOf(File("src/main/res"), File("app/src/main/res")).first { it.isDirectory }
        return res.listFiles().orEmpty()
            .filter { it.isDirectory && it.name.startsWith("values") }
            .mapNotNull { folder ->
                val byName = folder.listFiles().orEmpty()
                    .filter { it.name.startsWith("strings") && it.extension == "xml" }
                    .flatMap { file -> stringsOf(file).toList() }
                    .toMap()
                names.mapNotNull { byName[it] }.takeIf { it.size == names.size }
                    ?.let { folder.name to it }
            }
            .toMap()
    }

    /** The `<string>` resources of [file], by name. */
    private fun stringsOf(file: File): Map<String, String> {
        val strings = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(file)
            .documentElement.getElementsByTagName("string")
        return (0 until strings.length).map { strings.item(it) as Element }
            .associate { it.getAttribute("name") to it.textContent }
    }

    private companion object {
        const val WIDTH_DP = 360f
        const val BAR_SLOT_DP = 80
        const val FRAMES = 60
        val FONT_SCALES = listOf(1f, 2f)
        val SELECTED = listOf(TopLevelDestination.Today, TopLevelDestination.Activities)
        const val EPSILON = 0.25f
        val CORNERS = listOf(SaltboardCorners.Circular, SaltboardCorners.Smooth)
        val SHIPPED_FOLDERS = setOf(
            "values", "values-pl", "values-ar", "values-ru", "values-de", "values-es", "values-fr",
            "values-b+zh+Hans", "values-b+zh+Hant", "values-ja", "values-b+pt+BR", "values-in",
        )
    }
}
