// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.ui.map

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.size
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.dp
import io.github.saltboard.core.ui.theme.LookColors
import io.github.saltboard.core.ui.theme.SaltboardDarkColors
import io.github.saltboard.core.ui.theme.SaltboardLightColors
import io.github.saltboard.core.ui.theme.contrastRatio
import io.github.saltboard.core.ui.theme.relativeLuminance
import io.github.saltboard.data.model.ColorStyle
import io.github.saltboard.data.model.GeoPoint
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * The dimmed route under a selected lap keeps at least 3:1 contrast (WCAG 1.4.11) with the land
 * of both basemaps and with its own casing, measured on the pixels [TrackMapStandIn] draws, which
 * uses the same look as the map (#282). The basemap colours are the opaque fills and the road
 * colours of OpenFreeMap's `liberty` and `dark` styles ([MapStyles]; `styles/<name>/style.json` in
 * github.com/hyperknot/openfreemap-styles). Light water is not in the list: `outline` reaches only
 * 2.4:1 on it, so there the white casing, 4.5:1 against the line, carries the line.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = android.app.Application::class)
class LapContextContrastTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    @Test
    @Config(qualifiers = "w411dp-h914dp-notnight-xxhdpi")
    fun theDimmedRouteStandsOutOnTheLightBasemap() = assertContrast(
        // The app's own colours, and Material's tone 50, which wallpaper colours use too.
        schemes = listOf(
            SaltboardLightColors,
            LookColors.of(ColorStyle.Calm, dark = false).scheme,
            lightColorScheme(),
        ),
        basemap = mapOf(
            "land" to 0xF8F4F0,
            "park, over land" to 0xE2ECD4,
            "building" to 0xDCDAD6,
            "minor road" to 0xFFFFFF,
            "main road" to 0xFFEEAA,
            "motorway" to 0xFFCC88,
        ),
        casing = 0xFFFFFF,
        lineIsDarkest = true,
    )

    @Test
    @Config(qualifiers = "w411dp-h914dp-night-xxhdpi")
    fun theDimmedRouteStandsOutOnTheDarkBasemap() = assertContrast(
        // The app's own colours, and Material's tone 60, which wallpaper colours use too.
        schemes = listOf(SaltboardDarkColors, darkColorScheme()),
        basemap = mapOf(
            "land" to 0x0C0C0C,
            "park" to 0x202020,
            "building" to 0x0A0A0A,
            "water" to 0x1B1B1D,
            "minor road" to 0x181818,
            "main road" to 0x2A2A2A,
        ),
        casing = 0x0F1514,
        lineIsDarkest = false,
    )

    private fun assertContrast(
        schemes: List<ColorScheme>,
        basemap: Map<String, Int>,
        casing: Int,
        lineIsDarkest: Boolean,
    ) {
        val land = basemap.getValue("land")
        var scheme by mutableStateOf(schemes.first())
        compose.setContent {
            TrackMapStandIn(
                track = ROUTE,
                lineColor = Color(0xFF00897B),
                modifier = Modifier.size(300.dp, 200.dp),
                backgroundColor = Color(OPAQUE or land),
                // Lap 1 has no GPS, so only the dimmed route is drawn.
                runs = listOf(TrackRun(number = 1, points = emptyList())),
                selectedRun = 1,
                transitColor = scheme.outline,
                runsAreLaps = true,
            )
        }
        val measured = schemes.flatMap { shown ->
            scheme = shown
            compose.waitForIdle()
            val line = lineColor(lineIsDarkest)
            (basemap + ("casing" to casing)).map { (name, argb) ->
                val outline = Integer.toHexString(shown.outline.toArgb())
                val ratio = contrastRatio(line, argb)
                "outline $outline drawn ${Integer.toHexString(line)} on $name: %.2f"
                    .format(ratio) to ratio
            }
        }
        val report = measured.joinToString("\n") { it.first }
        assertTrue(report, measured.all { it.second >= MIN_CONTRAST })
    }

    /** The colour of the horizontal route's middle: the extreme of the map's centre column. */
    private fun lineColor(darkest: Boolean): Int {
        val image = compose.onNodeWithTag(TRACK_MAP_STAND_IN_TAG).captureToImage()
        val column = IntArray(image.height)
        image.readPixels(
            column,
            startX = image.width / 2,
            startY = 0,
            width = 1,
            height = image.height,
        )
        return if (darkest) {
            column.minBy(::relativeLuminance)
        } else {
            column.maxBy(::relativeLuminance)
        }
    }

    private companion object {
        const val MIN_CONTRAST = 3.0
        const val OPAQUE = 0xFF000000.toInt()

        /** A made-up route at sea, straight east. */
        val ROUTE = listOf(GeoPoint(-33.05, 68.25), GeoPoint(-33.05, 68.27))
    }
}
