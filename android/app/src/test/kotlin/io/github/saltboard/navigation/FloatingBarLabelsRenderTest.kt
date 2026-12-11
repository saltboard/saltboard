// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.navigation

import androidx.activity.ComponentActivity
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import io.github.saltboard.core.ui.CompactLayout
import io.github.saltboard.core.ui.theme.SaltboardTheme
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.w3c.dom.Element

/**
 * The floating bar's tab labels in every shipped language fit a 360 dp phone at 100 % font: each
 * label, measured in the app's emphasized label style (Roboto Flex, the wider selected look),
 * fits its tab with the inset of [FloatingTabBarDefaults.labelInset], so none ellipsizes. The
 * labels are read from each `values*` folder's `strings*.xml`.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [31], application = android.app.Application::class)
class FloatingBarLabelsRenderTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun noShippedLanguageEllipsizesALabelAt360dp() {
        val names = TopLevelDestination.entries.map {
            compose.activity.resources.getResourceEntryName(it.label)
        }
        val labels = labelsByFolder(names)
        assertEquals(SHIPPED_FOLDERS, labels.keys)
        val sideInset = CompactLayout.floatingBarSideInsetDp(WIDTH_DP)
        val tab = FloatingTabBarDefaults.itemWidth((WIDTH_DP - 2 * sideInset).dp, names.size)
        val widths = mutableMapOf<String, Float>()
        compose.setContent {
            CompositionLocalProvider(LocalDensity provides Density(1f, 1f)) {
                SaltboardTheme(darkTheme = false, dynamicColor = false) {
                    val measurer = rememberTextMeasurer()
                    val style = MaterialTheme.typography.labelMediumEmphasized
                    labels.values.flatten().forEach { label ->
                        val layout = measurer.measure(label, style, maxLines = 1, softWrap = false)
                        widths[label] = layout.size.width.toFloat()
                    }
                }
            }
        }
        compose.waitForIdle()
        val tooLong = widths.filter { (_, width) ->
            val inset = FloatingTabBarDefaults.labelInset(tab, width.dp)
            width > (tab - inset * 2).value
        }
        assertTrue("Ellipsized in a ${tab.value} dp tab: $tooLong", tooLong.isEmpty())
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
        val SHIPPED_FOLDERS = setOf(
            "values", "values-pl", "values-ar", "values-ru", "values-de", "values-es", "values-fr",
            "values-b+zh+Hans", "values-b+zh+Hant", "values-ja", "values-b+pt+BR", "values-in",
        )
    }
}
