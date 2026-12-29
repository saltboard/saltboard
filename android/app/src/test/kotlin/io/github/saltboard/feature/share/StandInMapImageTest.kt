// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.share

import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.font.createFontFamilyResolver
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import io.github.saltboard.R
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * The Share map card's image without MapLibre ([standInMapImage], #234): a plain surface with the
 * camera of a real snapshot, so the card keeps its size and the route lands where it would.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = android.app.Application::class)
class StandInMapImageTest {
    private val route = listOf(-33.060 to 68.250, -33.050 to 68.260)

    @Test
    fun hasTheSnapshotsSizeCameraAndColour() {
        val image = checkNotNull(standInMapImage(route, 984, 520, SURFACE))
        assertEquals(image.camera.widthPx, image.bitmap.width)
        assertEquals(image.camera.heightPx, image.bitmap.height)
        assertEquals(984, image.bitmap.width)
        assertTrue(image.bitmap.height > 520)
        assertEquals(SURFACE, image.bitmap.getPixel(10, 10))
        // The route lands inside the visible part, as on a real snapshot.
        route.forEach { p ->
            val (x, y) = image.camera.project(p)
            assertTrue(x in 0f..984f && y in 0f..520f)
        }
    }

    /** From the lowest card of joined sessions to that of one activity; tracks long, high and small. */
    @Test
    fun everyTrackIsWholeAboveTheCreditWithRoomForItsNumber() {
        val tracks = listOf(
            route,
            listOf(-33.050 to 68.200, -33.051 to 68.400),
            listOf(-33.000 to 68.250, -33.200 to 68.251),
            listOf(-33.0500 to 68.2500, -33.0501 to 68.2501),
        )
        // The number's disc with its halo beside the card's rim, and the credit's box.
        val number = 26f + 9f
        val credit = 86f
        val cards = listOf(948, 984).flatMap { width -> (130..440 step 10).map { width to it } }
        cards.forEach { (width, height) ->
            // Above the credit, or in a low card beside it.
            val above = height >= 210
            val bottom = if (above) height - credit else height - 9f
            val left = if (above) number else MAP_CREDIT_WIDTH_PX + 26f
            val points = tracks.flatMap { track ->
                track.map(checkNotNull(shareMapCamera(track, width, height))::project)
            }
            points.forEach { (x, y) ->
                val what = "$width x $height: $x, $y"
                assertTrue(what, x >= left && x <= width - number)
                assertTrue(what, y >= number && y + 26f <= bottom)
            }
        }
    }

    /** The columns that a low card keeps free hold the widest line of the credit and its surface. */
    @Test
    fun theCreditFitsIntoItsColumns() {
        val context = RuntimeEnvironment.getApplication()
        val measurer = TextMeasurer(
            createFontFamilyResolver(context),
            Density(1f, 1f),
            LayoutDirection.Ltr,
        )
        val credit = shareMapCredit(
            context.getString(R.string.share_map_credit),
            context.getString(R.string.share_map_licence),
        )
        val width = CREDIT_LEFT_PX + measurer.measure(credit, shareCreditStyle).size.width + 8f
        assertTrue("the credit ends at $width px", width in 300f..MAP_CREDIT_WIDTH_PX.toFloat())
    }

    @Test
    fun noImageWithoutARoute() {
        assertNull(standInMapImage(route.take(1), 984, 520, SURFACE))
    }

    private companion object {
        const val SURFACE = 0xFFE3E9E7.toInt()
    }
}
