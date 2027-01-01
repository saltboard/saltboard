// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.ui.translucent

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import io.github.saltboard.core.platform.BuildChannel
import io.github.saltboard.core.ui.components.channelBadgeColors
import io.github.saltboard.core.ui.theme.LookColors
import io.github.saltboard.core.ui.theme.WALLPAPER_HUES
import io.github.saltboard.core.ui.theme.contrastRatio
import io.github.saltboard.core.ui.theme.relativeLuminance
import io.github.saltboard.core.ui.theme.wallpaperScheme
import io.github.saltboard.data.model.ColorStyle
import kotlin.math.roundToInt
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

/**
 * The one material of all bars keeps every text on it legible and the selected tab's pill apart
 * from the bar, whatever the content is, and the tab bar's edge a quiet line
 * (docs/translucent-bars.md 3).
 */
class TranslucentMaterialTest {
    /** The colours on the bars, as 0xRRGGBB. */
    private data class Palette(
        val surface: Int,
        val onSurface: Int,
        val onSurfaceVariant: Int,
        val outline: Int,
        val edge: Int,
        val primary: Int,
        val onPrimary: Int,
    ) {
        constructor(scheme: ColorScheme) : this(
            scheme.surface.rgb(),
            scheme.onSurface.rgb(),
            scheme.onSurfaceVariant.rgb(),
            scheme.outline.rgb(),
            TranslucentMaterial.edgeColor(scheme.outline, scheme.outlineVariant).rgb(),
            scheme.primary.rgb(),
            scheme.onPrimary.rgb(),
        )

        val dark = relativeLuminance(surface) < 0.5
    }

    /**
     * Both color styles with the app's own colours and with the wallpaper's in every hue, and the
     * M3 baseline (purple) scheme.
     */
    private val schemes =
        listOf(lightColorScheme(), darkColorScheme()) + ColorStyle.entries.flatMap { style ->
            listOf(false, true).flatMap { dark ->
                val look = LookColors.of(style, dark)
                val wallpapers = WALLPAPER_HUES.map { look.ofWallpaper(wallpaperScheme(it, dark)) }
                wallpapers + look.scheme
            }
        }

    private val palettes = schemes.map(::Palette)

    /** What can lie behind a bar: every grey, and colours from every part of the cube. */
    private val contents: List<Int> = (0..255).map(::grey) + CHANNEL.flatMap { r ->
        CHANNEL.flatMap { g -> CHANNEL.map { b -> (r shl 16) or (g shl 8) or b } }
    }

    private fun grey(v: Int) = (v shl 16) or (v shl 8) or v

    /** A bar over [content], as the backdrop's colour matrix and the tint draw it. */
    private fun bar(content: Int, palette: Palette): Int {
        val backdrop = through(TranslucentMaterial.backdropMatrix(palette.dark), content)
        val tint = TranslucentMaterial.TINT
        fun channel(shift: Int): Int {
            val behind = (backdrop shr shift) and 0xFF
            val surface = (palette.surface shr shift) and 0xFF
            return (tint * surface + (1 - tint) * behind).toInt()
        }
        return (channel(16) shl 16) or (channel(8) shl 8) or channel(0)
    }

    /**
     * Runs [check] with a bar over every content in every palette, and with the opaque one, which
     * is plain `surface`.
     */
    private fun overEveryContent(
        check: (where: () -> String, Palette, content: Int, bar: Int) -> Unit,
    ) {
        for (palette in palettes) {
            for (content in contents) {
                val where = { "over %06X %s".format(content, palette) }
                check(where, palette, content, bar(content, palette))
                check(where, palette, content, palette.surface)
            }
        }
    }

    /** Titles and tab names, and the subtitles and quiet icons of the top bars. */
    @Test
    fun textAndIconsReadOverEveryContent() = overEveryContent { where, palette, _, bar ->
        assertAtLeast(AA_TEXT, contrastRatio(palette.onSurface, bar), where)
        assertAtLeast(AA_TEXT, contrastRatio(palette.onSurfaceVariant, bar), where)
        assertAtLeast(AA_TEXT, contrastRatio(palette.onPrimary, palette.primary), where)
    }

    /** The outline of a button on a bar; its label, which it goes around, says what it is. */
    @Test
    fun theOutlineOfAButtonIsSeenOverEveryContent() = overEveryContent { where, palette, _, bar ->
        assertAtLeast(OUTLINE_SEEN, contrastRatio(palette.outline, bar), where)
    }

    /** The badge of the build's channel brings its own opaque colour, whatever the bar's is. */
    @Test
    fun theChannelBadgeReadsOnItsOwnColour() {
        for (scheme in schemes) {
            for (channel in BuildChannel.entries) {
                val (container, content) = channelBadgeColors(channel, scheme)
                assertEquals(1f, container.alpha, 0f)
                assertAtLeast(AA_TEXT, contrastRatio(content.rgb(), container.rgb())) { "$channel" }
            }
        }
    }

    /** The pill is opaque, so only the bar around it changes with the content. */
    @Test
    fun thePillStandsOutFromTheBarOverEveryContent() = overEveryContent { where, palette, _, bar ->
        assertAtLeast(AA_GRAPHICS, contrastRatio(palette.primary, bar), where)
    }

    /** The edge is decoration, yet it never vanishes in both the bar and the content beside it. */
    @Test
    fun theEdgeIsVisibleOverEveryContent() = overEveryContent { where, palette, content, bar ->
        val inside = contrastRatio(palette.edge, bar)
        val outside = contrastRatio(palette.edge, content)
        assertAtLeast(EDGE_SEEN, maxOf(inside, outside), where)
    }

    /** A quiet line on a plain page: clearly there, and clearly weaker than `outline`. */
    @Test
    fun theEdgeIsLighterThanTheOutline() {
        for (palette in palettes) {
            val edge = contrastRatio(palette.edge, palette.surface)
            val outline = contrastRatio(palette.outline, palette.surface)
            assertTrue("$edge, outline $outline: $palette", edge in 2.0..outline * 0.6)
        }
    }

    /** With the high contrast settings the bar is opaque and its edge is the full `outline`. */
    @Test
    fun theStrongEdgeStandsOutFromTheOpaqueBar() {
        for (palette in palettes) {
            val seen = contrastRatio(palette.outline, palette.surface)
            assertAtLeast(AA_GRAPHICS, seen) { "$palette" }
        }
    }

    /** The ends of the band, in which greys stay grey and colours get stronger. */
    @Test
    fun theBackdropIsSaturatedWithinTheBand() {
        val light = TranslucentMaterial.backdropMatrix(dark = false)
        assertEquals(grey(255), through(light, 0xFFFFFF))
        assertEquals(grey(66), through(light, 0x000000))
        val dark = TranslucentMaterial.backdropMatrix(dark = true)
        assertEquals(grey(189), through(dark, 0xFFFFFF))
        assertEquals(grey(0), through(dark, 0x000000))
        for (matrix in listOf(light, dark)) {
            val middle = through(matrix, 0x808080)
            assertEquals(grey(middle and 0xFF), middle)
            // Alpha passes through unchanged.
            assertEquals(listOf(0f, 0f, 0f, 1f, 0f), matrix.slice(15..19))
            // Saturation pushes a muted red further from grey than the band alone would.
            val red = through(matrix, 0xC08080)
            val apart = ((red shr 16) and 0xFF) - ((red shr 8) and 0xFF)
            assertTrue("$apart", apart > 0x40 * TranslucentMaterial.BAND * 1.5f)
        }
    }

    /** [rgb] (0xRRGGBB) through a colour [matrix], as the platform's colour filter does it. */
    private fun through(matrix: FloatArray, rgb: Int): Int {
        val channels = listOf(16, 8, 0).map { (rgb shr it) and 0xFF }
        fun row(i: Int): Int {
            val sum = channels.indices.sumOf { (matrix[i * 5 + it] * channels[it]).toDouble() }
            return (sum + matrix[i * 5 + 4]).roundToInt().coerceIn(0, 255)
        }
        return (row(0) shl 16) or (row(1) shl 8) or row(2)
    }

    /** [where] is asked only for a failure: there are half a million places. */
    private fun assertAtLeast(min: Double, actual: Double, where: () -> String = { "" }) {
        if (actual < min) fail("contrast $actual < $min ${where()}")
    }

    private companion object {
        const val AA_TEXT = 4.5
        const val AA_GRAPHICS = 3.0
        const val EDGE_SEEN = 1.3
        const val OUTLINE_SEEN = 2.0
        val CHANNEL = 0..255 step 17

        fun Color.rgb(): Int = toArgb() and 0xFFFFFF
    }
}
