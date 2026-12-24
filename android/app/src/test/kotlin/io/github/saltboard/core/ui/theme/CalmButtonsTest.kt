// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import io.github.saltboard.core.ui.art.contrastRatio
import io.github.saltboard.data.model.ColorStyle
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The colour of buttons, switches, links and the selected tab in Calm (android/docs/design.md
 * §2.1), with the app's colours and with those of every wallpaper: quiet, and still easy to read
 * and to tell from what is not selected.
 */
class CalmButtonsTest {
    private val themes = listOf(false, true)

    private fun calm(dark: Boolean) = LookColors.of(ColorStyle.Calm, dark)

    /** Every scheme Calm can have in a theme, by name; the app's own is the first. */
    private fun schemes(dark: Boolean): Map<String, ColorScheme> =
        mapOf("app, dark $dark" to calm(dark).scheme) + WALLPAPER_HUES.associate {
            "wallpaper $it, dark $dark" to calm(dark).ofWallpaper(wallpaperScheme(it, dark))
        }

    @Test
    fun theButtonsAreQuiet() = themes.forEach { dark ->
        schemes(dark).forEach { (name, scheme) ->
            val chroma = scheme.primary.chroma()
            assertTrue("$name: $chroma", chroma <= MAX_CHROMA)
        }
        // Brightness tires the eye on a dark page more than saturation does.
        val light = calm(dark).scheme.primary.luminance()
        assertTrue("dark $dark: $light", light <= 0.461f)
    }

    /**
     * Links and icons on everything they stand on. The same steps tell a filled button, switch or
     * tab from an unselected one, which has one of the containers.
     */
    @Test
    fun theColourReadsOnEverySurface() = themes.forEach { dark ->
        val topics = calm(dark).topics
        schemes(dark).forEach { (name, scheme) ->
            val surfaces = scheme.run {
                listOf(
                    background,
                    surface,
                    surfaceContainerLowest,
                    surfaceContainerLow,
                    surfaceContainer,
                    surfaceContainerHigh,
                    surfaceContainerHighest,
                    secondaryContainer,
                )
            } + topics.neutral.container + topics.inner.container
            surfaces.forEach { assertContrast(4.5, scheme.primary, it, name) }
        }
    }

    /** Labels, icons and the ring around the person's picture on the selected tab. */
    @Test
    fun theLabelReadsOnTheButton() = themes.forEach { dark ->
        schemes(dark).entries.forEachIndexed { index, (name, scheme) ->
            val limit = if (index == 0) 7.0 else 4.5
            assertContrast(limit, scheme.onPrimary, scheme.primary, name)
        }
    }

    /** Vivid takes the system's scheme as it is. */
    @Test
    fun aWallpaperIsUnchangedInVivid() = themes.forEach { dark ->
        val system = wallpaperScheme(hue = 270, dark)
        assertEquals(system, LookColors.of(ColorStyle.Vivid, dark).ofWallpaper(system))
    }

    private fun assertContrast(min: Double, over: Color, under: Color, what: String) {
        val ratio = contrastRatio(over.toArgb(), under.toArgb())
        val pair = "%06X on %06X".format(over.toArgb() and 0xFFFFFF, under.toArgb() and 0xFFFFFF)
        assertTrue("$what, $pair is %.2f:1".format(ratio), ratio >= min)
    }

    private companion object {
        /** As saturated as the secondary colour of a wallpaper; Vivid has 30 and 42. */
        const val MAX_CHROMA = 18.0
    }
}
