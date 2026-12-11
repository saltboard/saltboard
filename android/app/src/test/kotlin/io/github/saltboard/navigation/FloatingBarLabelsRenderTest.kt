// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.navigation

import androidx.activity.ComponentActivity
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import io.github.saltboard.core.ui.CompactLayout
import io.github.saltboard.core.ui.theme.SaltboardTheme
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory
import kotlin.math.ceil
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.w3c.dom.Element

/**
 * The floating bar's tab labels in every shipped language, measured in the app's emphasized label
 * style (Roboto Flex, the wider selected look) in a 360 dp phone's tab with the inset of
 * [FloatingTabBarDefaults.labelInset] and [FloatingTabBarDefaults.labelMinInset]: at 100 % font
 * none ellipsizes; with stretched (pseudo-locale-length, +40 %) labels and at 200 % font a label
 * may ellipsize but never leaves its inset box (clear of the pill's curved ends, within the pill's
 * height under the icon). The labels are read from each `values*` folder's `strings*.xml`; native
 * graphics, so the text is measured with the real font.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [31], application = android.app.Application::class)
class FloatingBarLabelsRenderTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    /** One label laid out in its tab at [fontScale]. */
    private class Fitted(
        val label: String,
        val fontScale: Float,
        val natural: Float,
        val inset: Float,
        val minInset: Float,
        val room: Float,
        val layout: TextLayoutResult,
    ) {
        override fun toString() = "\"$label\" at ${fontScale}x: $natural wide, inset $inset, " +
            "room $room, laid out ${layout.size}"
    }

    private fun fitAll(labels: List<String>, fontScales: List<Float>): List<Fitted> {
        val tabs = TopLevelDestination.entries.size
        val sideInset = CompactLayout.floatingBarSideInsetDp(WIDTH_DP)
        val tab = FloatingTabBarDefaults.itemWidth((WIDTH_DP - 2 * sideInset).dp, tabs)
        val radius = FloatingTabBarDefaults.LensHeight / 2
        val fitted = mutableListOf<Fitted>()
        compose.setContent {
            SaltboardTheme(darkTheme = false, dynamicColor = false) {
                val measurer = rememberTextMeasurer()
                val style = MaterialTheme.typography.labelMediumEmphasized
                fontScales.forEach { fontScale ->
                    // 1 px = 1 dp, so the sizes below are in dp.
                    val density = Density(1f, fontScale)
                    labels.forEach { label ->
                        val natural = measurer.measure(
                            label,
                            style,
                            maxLines = 1,
                            softWrap = false,
                            density = density,
                        ).size
                        val minInset =
                            FloatingTabBarDefaults.labelMinInset(radius, natural.height.dp)
                        val inset =
                            FloatingTabBarDefaults.labelInset(tab, natural.width.dp, minInset)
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
                        fitted += Fitted(
                            label,
                            fontScale,
                            natural.width.toFloat(),
                            inset.value,
                            minInset.value,
                            room.value,
                            layout,
                        )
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

    @Test
    fun noShippedLanguageEllipsizesALabelAt360dp() {
        val ellipsized = fitAll(shippedLabels(), listOf(1f))
            .filter { it.layout.isLineEllipsized(0) }
        assertTrue("Ellipsized: $ellipsized", ellipsized.isEmpty())
    }

    @Test
    fun longLabelsAndLargeFontsEllipsizeButAreNeverClipped() {
        val shipped = shippedLabels()
        // Pseudo-locale length: about 40 % longer than the real label.
        val stretched = shipped.map { it + it.take(ceil(it.length * STRETCH).toInt()) }
        val clipped = fitAll(shipped + stretched, listOf(1f, 2f)).filter {
            val layout = it.layout
            it.room <= 0f ||
                layout.lineCount != 1 ||
                layout.didOverflowHeight ||
                layout.size.width > it.room ||
                it.inset < it.minInset ||
                ICON_DP + layout.size.height > FloatingTabBarDefaults.LensHeight.value
        }
        assertTrue("Clipped: $clipped", clipped.isEmpty())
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
        const val STRETCH = 0.4

        /** The tab icon above the label. */
        const val ICON_DP = 24f
        val SHIPPED_FOLDERS = setOf(
            "values", "values-pl", "values-ar", "values-ru", "values-de", "values-es", "values-fr",
            "values-b+zh+Hans", "values-b+zh+Hant", "values-ja", "values-b+pt+BR", "values-in",
        )
    }
}
