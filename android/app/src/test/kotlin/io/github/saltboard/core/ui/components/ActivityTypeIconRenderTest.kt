// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.ui.components

import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.size
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import io.github.saltboard.core.metric.ActivityGroup
import io.github.saltboard.core.ui.theme.SaltboardTheme
import io.github.saltboard.core.ui.theme.activityTypeIcon
import io.github.saltboard.core.ui.theme.icon
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * The indoor rowing icon (#170) at the list glyph size (48 dp, Activities and Activity detail) and
 * the chip size (Type filter), in light and dark: it is drawn in the indoor cardio color, stands
 * out from its glyph background (at least 3:1, design.md 2.1), and its shape differs from the
 * surfer and from the other cardio glyph (the dumbbell).
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(
    sdk = [35],
    qualifiers = "w400dp-h800dp-xxhdpi",
    application = android.app.Application::class,
)
class ActivityTypeIconRenderTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun rowerAtListAndChipSizeInLight() = assertRower(dark = false)

    @Test
    fun rowerAtListAndChipSizeInDark() = assertRower(dark = true)

    private fun assertRower(dark: Boolean) {
        var cardio = Color.Unspecified
        var water = Color.Unspecified
        var chipTint = Color.Unspecified
        var surface = Color.Unspecified
        compose.setContent {
            SaltboardTheme(darkTheme = dark, dynamicColor = false) {
                cardio = SaltboardTheme.colors.forActivity(ActivityGroup.StrengthCardio)
                water = SaltboardTheme.colors.forActivity(ActivityGroup.WaterSports)
                chipTint = MaterialTheme.colorScheme.onSurfaceVariant
                surface = MaterialTheme.colorScheme.surface
                Column(Modifier.background(surface)) {
                    ActivityGlyph(
                        ActivityGroup.StrengthCardio,
                        Modifier.testTag(ROWER),
                        icon = activityTypeIcon("indoor_rowing"),
                    )
                    ActivityGlyph(
                        ActivityGroup.StrengthCardio,
                        Modifier.testTag(DUMBBELL),
                        icon = activityTypeIcon("elliptical"),
                    )
                    ActivityGlyph(ActivityGroup.WaterSports, Modifier.testTag(SURFER))
                    listOf(
                        CHIP_ROWER to activityTypeIcon("indoor_rowing"),
                        CHIP_DUMBBELL to ActivityGroup.StrengthCardio.icon(),
                        CHIP_SURFER to ActivityGroup.WaterSports.icon(),
                    ).forEach { (tag, icon) ->
                        Icon(
                            icon,
                            contentDescription = null,
                            tint = chipTint,
                            modifier = Modifier.size(FilterChipDefaults.IconSize).testTag(tag),
                        )
                    }
                }
            }
        }
        compose.waitForIdle()

        // List glyph: the rower in the cardio color, distinct from the dumbbell and the surfer.
        val rower = mask(ROWER, cardio)
        val rowerPixels = rower.count { it }
        assertTrue("rower drawn ($rowerPixels px)", rowerPixels > MIN_GLYPH_PIXELS)
        assertDistinct("rower vs dumbbell", rower, mask(DUMBBELL, cardio))
        assertDistinct("rower vs surfer", rower, mask(SURFER, water))
        val container = cardio.copy(alpha = 0.16f).compositeOver(surface)
        val ratio = contrast(cardio, container)
        assertTrue("rower on its glyph: $ratio:1", ratio >= 3.0)

        // Chip icon (18 dp): still a solid shape of its own.
        val chip = mask(CHIP_ROWER, chipTint)
        val chipPixels = chip.count { it }
        assertTrue("chip rower drawn ($chipPixels px)", chipPixels > MIN_CHIP_PIXELS)
        assertDistinct("chip rower vs dumbbell", chip, mask(CHIP_DUMBBELL, chipTint))
        assertDistinct("chip rower vs surfer", chip, mask(CHIP_SURFER, chipTint))
    }

    /** The pixels of [tag] drawn exactly in [ink] (the icon's solid inside). */
    private fun mask(tag: String, ink: Color): BooleanArray {
        val image = compose.onNodeWithTag(tag).captureToImage()
        val pixels = IntArray(image.width * image.height).also { image.readPixels(it) }
        val argb = ink.toArgb()
        return BooleanArray(pixels.size) { pixels[it] == argb }
    }

    private fun assertDistinct(what: String, a: BooleanArray, b: BooleanArray) {
        val differing = a.indices.count { a[it] != b[it] }
        assertTrue("$what: $differing px differ", differing > a.count { it } / 4)
    }

    private fun contrast(a: Color, b: Color): Double {
        val (light, dark) = listOf(a.luminance(), b.luminance()).sortedDescending()
        return (light + 0.05) / (dark + 0.05)
    }

    private companion object {
        const val ROWER = "rower"
        const val DUMBBELL = "dumbbell"
        const val SURFER = "surfer"
        const val CHIP_ROWER = "chip-rower"
        const val CHIP_DUMBBELL = "chip-dumbbell"
        const val CHIP_SURFER = "chip-surfer"

        /** Well below the rower's solid area in a 24 dp icon at xxhdpi, above stray pixels. */
        const val MIN_GLYPH_PIXELS = 400

        /** The same for the 18 dp chip icon. */
        const val MIN_CHIP_PIXELS = 200
    }
}
