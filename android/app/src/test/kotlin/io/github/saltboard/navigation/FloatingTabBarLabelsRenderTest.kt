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
import io.github.saltboard.core.ui.theme.SaltboardCorners
import io.github.saltboard.core.ui.theme.SaltboardTheme
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory
import kotlin.math.abs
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
 * Every shipped language's tab labels fit their inset box on a 360 dp phone: measured in the app's
 * emphasized label style (Roboto Flex, native graphics) at 100 % and 200 % font, and stretched to
 * pseudo-locale length (+40 %), each label laid out in its tab minus the inset of
 * [FloatingTabBarDefaults.labelInset] on both sides stays within that width on one line whose
 * height is not cut. A long label may ellipsize (at 360 dp several do, e.g. "Aktivitäten",
 * "Aujourd’hui"). The labels are read from each `values*` folder's `strings*.xml`. The same holds
 * with "Smooth corners" (#42): a pill's short sides leave no room for smoothing, so its ends stay
 * circular where the label sits and the label keeps the same room (within a quarter dp).
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [31], application = android.app.Application::class)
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

    @Test
    fun eachLabelFitsItsInsetBoxOnOneLine() {
        val shipped = shippedLabels()
        // Pseudo-locale length: about 40 % longer than the real label.
        val stretched = shipped.map { it + it.take(ceil(it.length * STRETCH).toInt()) }
        val outside = fitAll(shipped + stretched, listOf(1f, 2f), CORNERS).filter {
            val layout = it.layout
            it.room <= 0f ||
                layout.lineCount != 1 ||
                layout.size.height < layout.multiParagraph.height ||
                layout.size.width > it.room
        }
        assertTrue("Outside the inset box: $outside", outside.isEmpty())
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
        const val STRETCH = 0.4
        const val EPSILON = 0.25f
        val CORNERS = listOf(SaltboardCorners.Circular, SaltboardCorners.Smooth)
        val SHIPPED_FOLDERS = setOf(
            "values", "values-pl", "values-ar", "values-ru", "values-de", "values-es", "values-fr",
            "values-b+zh+Hans", "values-b+zh+Hant", "values-ja", "values-b+pt+BR", "values-in",
        )
    }
}
