// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.today

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import io.github.saltboard.core.ui.art.CardDecoration
import io.github.saltboard.core.ui.art.LocalSurfArt
import io.github.saltboard.core.ui.art.nightSkyColors
import io.github.saltboard.core.ui.theme.SaltboardSpacing
import io.github.saltboard.core.ui.theme.SaltboardTheme
import java.time.LocalTime
import kotlin.math.abs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * The Today Sleep card's night sky (#47, docs/ux-art.md §6.4) as drawn, with Illustrations on
 * and off, in light and dark, right to left and at 200 % font: the tonal moon in the top end corner and the
 * swell along the bottom edge; nothing with Illustrations off; the same card size and the same
 * TalkBack text either way. Synthetic values; mdpi, so 1 px = 1 dp.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(
    sdk = [35],
    qualifiers = "en-w360dp-h2000dp-mdpi",
    application = android.app.Application::class,
)
class SleepCardArtRenderTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val sleep = SleepModel(
        score = 82,
        qualifier = "GOOD",
        scoreTrend = null,
        sleepSeconds = 26_160,
        deepSeconds = 6_240,
        lightSeconds = 14_100,
        remSeconds = 5_820,
        awakeSeconds = 1_320,
        bedtime = LocalTime.of(23, 38),
        wake = LocalTime.of(7, 19),
        needMinutes = 430,
    )

    /** The card's colour and the expected moon colour of the last render. */
    private var card = 0
    private var moon = 0

    @Test
    fun lightShowsTheSkyOnlyWithIllustrations() = assertSky(dark = false)

    @Test
    fun darkShowsTheSkyOnlyWithIllustrations() = assertSky(dark = true)

    @Test
    @Config(qualifiers = "ar-ldrtl-w360dp-h2000dp-mdpi")
    fun rightToLeftPutsTheMoonAtTheEnd() = assertSky(dark = false, rtl = true)

    @Test
    fun at200PercentFontTheCardKeepsItsSize() = assertSky(dark = true, fontScale = 2f)

    @Test
    fun theSleepCardShowsTheSkyOnlyWithIllustrations() {
        assertEquals(CardDecoration.NightSky, sleepDecoration(surfArt = true))
        assertEquals(CardDecoration.None, sleepDecoration(surfArt = false))
    }

    private fun assertSky(dark: Boolean, rtl: Boolean = false, fontScale: Float = 1f) {
        render(dark, fontScale)
        val on = compose.onNodeWithTag(ART_ON).captureToImage()
        val off = compose.onNodeWithTag(ART_OFF).captureToImage()
        assertEquals("same card size with the art on and off", off.height, on.height)
        assertEquals(off.width, on.width)
        val w = on.width
        // A point on the lit side of the crescent: 80 dp from the end, 28 dp from the top.
        val moonX = if (rtl) MOON_END_DP else w - MOON_END_DP
        val swellX = w / 2
        val swellY = on.height - 2
        fun pixel(image: ImageBitmap, x: Int, y: Int): Int {
            val out = IntArray(1)
            image.readPixels(out, startX = x, startY = y, width = 1, height = 1)
            return out[0]
        }
        // At 200 % font the header text may pass over the moon (tonal art allows it).
        if (fontScale == 1f) {
            assertClose("moon (dark=$dark rtl=$rtl)", moon, pixel(on, moonX, MOON_TOP_DP))
            assertEquals("no moon with Illustrations off", card, pixel(off, moonX, MOON_TOP_DP))
        }
        assertNotEquals("swell (dark=$dark rtl=$rtl)", card, pixel(on, swellX, swellY))
        assertEquals("no swell with Illustrations off", card, pixel(off, swellX, swellY))
        // The art is decorative: both cards read the same and have the same nodes.
        assertEquals(descriptions(ART_OFF), descriptions(ART_ON))
    }

    private fun descriptions(tag: String): List<String> = compose.onAllNodes(
        hasAnyAncestor(hasTestTag(tag)) and
            SemanticsMatcher.keyIsDefined(SemanticsProperties.ContentDescription),
    ).fetchSemanticsNodes().map {
        it.config.getOrNull(SemanticsProperties.ContentDescription).orEmpty().joinToString()
    }.also { assertTrue("$tag has a TalkBack text", it.isNotEmpty()) }

    private fun assertClose(what: String, expected: Int, actual: Int) {
        val close = listOf(16, 8, 0).all { shift ->
            abs(((expected shr shift) and 0xFF) - ((actual shr shift) and 0xFF)) <= TOLERANCE
        }
        assertTrue(
            "$what: expected ${Integer.toHexString(expected)}, got ${Integer.toHexString(actual)}",
            close,
        )
    }

    /** The card twice between the gutters of a 360 dp phone: Illustrations on, then off. */
    private fun render(dark: Boolean, fontScale: Float) {
        compose.setContent {
            val density = LocalDensity.current
            CompositionLocalProvider(
                LocalDensity provides Density(density.density, fontScale),
            ) { Cards(dark) }
        }
        compose.waitForIdle()
    }

    @Composable
    private fun Cards(dark: Boolean) {
        SaltboardTheme(darkTheme = dark, dynamicColor = false) {
            val scheme = MaterialTheme.colorScheme
            card = scheme.surfaceContainerLow.toArgb()
            moon = nightSkyColors(card, scheme.primary.toArgb(), dark)[0]
            Column(Modifier.width(360.dp).padding(horizontal = SaltboardSpacing.gutter)) {
                listOf(ART_ON to true, ART_OFF to false).forEach { (tag, art) ->
                    CompositionLocalProvider(LocalSurfArt provides art) {
                        Box(Modifier.testTag(tag)) { SleepCard(sleep) }
                    }
                }
            }
        }
    }

    private companion object {
        const val ART_ON = "art-on"
        const val ART_OFF = "art-off"
        const val MOON_END_DP = 80
        const val MOON_TOP_DP = 28

        /** Rounding between the blend in Kotlin and the canvas. */
        const val TOLERANCE = 3
    }
}
