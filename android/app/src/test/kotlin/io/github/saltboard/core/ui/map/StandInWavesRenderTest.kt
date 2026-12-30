// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.ui.map

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import io.github.saltboard.core.ui.theme.discInk
import io.github.saltboard.data.model.GeoPoint
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * The pixels of a session with two waves on the map's stand-in, which follow the map's rules
 * ([runMapLook]). The track is a "U" on its side: wave 1 east along the north, the way south, and
 * the longest wave, 28, west along the south.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(
    sdk = [35],
    application = android.app.Application::class,
    qualifiers = "w411dp-h914dp-notnight-xxhdpi",
)
class StandInWavesRenderTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private var runs by mutableStateOf(WAVES)
    private var selected by mutableStateOf<Int?>(null)
    private var laps by mutableStateOf(false)
    private var fontScale by mutableFloatStateOf(1f)

    @Test
    fun theSessionInLight() = assertSession(casing = Color.White)

    @Test
    @Config(qualifiers = "w411dp-h914dp-night-xxhdpi")
    fun theSessionInDark() = assertSession(casing = trackCasing(dark = true))

    @Test
    fun aChosenWaveInLight() = assertChosen(casing = Color.White)

    @Test
    @Config(qualifiers = "w411dp-h914dp-night-xxhdpi")
    fun aChosenWaveInDark() = assertChosen(casing = trackCasing(dark = true))

    @Test
    fun theNumbersStayInsideTheirCirclesAtTheLargestFont() {
        show()
        val usual = shot()
        fontScale = 2f
        val large = shot()
        for ((wave, disc) in listOf(FIRST to LINE, LONGEST to ACCENT)) {
            val center = usual.at(wave.points.first(), SESSION)
            // The larger credit moves the track up.
            val largeCenter = large.at(wave.points.first(), SESSION)
            assertTrue("$largeCenter above $center", largeCenter.y < center.y)
            assertNumber(large, largeCenter, disc)
            // The markers are images, so they are the same at every font size.
            for (y in -MARKER_RADIUS..MARKER_RADIUS) {
                for (x in -MARKER_RADIUS..MARKER_RADIUS) {
                    val by = Offset(x.toFloat(), y.toFloat())
                    assertEquals("$by", usual.color(center, by), large.color(largeCenter, by))
                }
            }
        }
    }

    @Test
    fun aWaveWithoutGpsKeepsTheSession() {
        runs = WAVES + TrackRun(number = 3, points = emptyList())
        show()
        val session = shot()
        selected = 3
        assertArrayEquals(session.pixels, shot().pixels)
    }

    @Test
    fun lapsKeepThePlainTrackUntilOneIsSelected() {
        laps = true
        show()
        val withLaps = shot()
        runs = emptyList()
        assertArrayEquals(shot().pixels, withLaps.pixels)
        assertTrue(withLaps.has(Color(START_GREEN)))
        assertFalse(withLaps.has(ACCENT))
        assertFalse(withLaps.has(TRANSIT))
    }

    private fun assertSession(casing: Color) {
        show()
        val shot = shot()
        val way = shot.at(middle(FIRST.points.last(), LONGEST.points.first()), SESSION)
        assertEquals(TRANSIT, shot.color(way))
        assertEquals("thin", casing, shot.color(way, Offset(2f, 0f)))
        for ((wave, color) in listOf(FIRST to LINE, LONGEST to ACCENT)) {
            val on = shot.at(middle(wave.points.first(), wave.points.last()), SESSION)
            assertEquals(color, shot.color(on))
            assertEquals("wide", color, shot.color(on, Offset(0f, 2f)))
            assertEquals("cased", casing, shot.color(on, Offset(0f, 3f)))
            assertNumber(shot, shot.at(wave.points.first(), SESSION), color)
        }
        assertFalse("no start dot", shot.has(Color(START_GREEN)))
    }

    private fun assertChosen(casing: Color) {
        show()
        // The longest wave has the activity's colour too when it is alone.
        for (wave in listOf(FIRST, LONGEST)) {
            selected = wave.number
            val shot = shot()
            val (start, end) = wave.points.first() to wave.points.last()
            val on = shot.at(middle(start, end), wave.points)
            assertEquals(LINE, shot.color(on))
            assertEquals("cased", casing, shot.color(on, Offset(0f, 3f)))
            assertFalse("only the wave", shot.has(TRANSIT) || shot.has(ACCENT))
            assertEquals("start dot", Color(START_GREEN), shot.color(shot.at(start, wave.points)))
            val flag = shot.at(end, wave.points)
            assertEquals("flag", Color.Black, shot.color(flag, Offset(2f, 2f)))
            assertEquals("flag", Color.White, shot.color(flag, Offset(2f, -2f)))
        }
    }

    /** A [disc] at [center] with a number in it and nothing on its white ring. */
    private fun assertNumber(shot: Shot, center: Offset, disc: Color) {
        for (step in 0 until RING_STEPS) {
            val angle = 2 * PI.toFloat() * step / RING_STEPS
            val direction = Offset(cos(angle), sin(angle))
            assertEquals("ring at $step", Color.White, shot.color(center, direction * 10f))
            assertEquals("disc at $step", disc, shot.color(center, direction * 8f))
        }
        val inside = (-6..6).flatMap { y -> (-6..6).map { x -> Offset(x.toFloat(), y.toFloat()) } }
        assertTrue("a number", inside.any { shot.color(center, it) == discInk(disc) })
    }

    private fun show() = compose.setContent {
        val density = LocalDensity.current.density
        CompositionLocalProvider(LocalDensity provides Density(density, fontScale)) {
            TrackMap(
                track = SESSION.map { (lat, lon) -> GeoPoint(lat, lon) },
                lineColor = LINE,
                modifier = Modifier.size(WIDTH.dp, HEIGHT.dp),
                fallbackColor = Color.Gray,
                runs = runs,
                selectedRun = selected,
                accentColor = ACCENT,
                transitColor = TRANSIT,
                runsAreLaps = laps,
            )
        }
    }

    private fun shot(): Shot {
        compose.waitForIdle()
        val image = compose.onNodeWithTag(TRACK_MAP_STAND_IN_TAG).captureToImage()
        val pixels = IntArray(image.width * image.height)
        image.readPixels(pixels)
        val credit = compose.onNodeWithTag(MAP_CREDIT_TAG).fetchSemanticsNode().boundsInRoot
        return Shot(pixels, image.width, image.height, creditTop = credit.top)
    }

    private class Shot(
        val pixels: IntArray,
        val width: Int,
        val height: Int,
        private val creditTop: Float,
    ) {
        private val density = width / WIDTH

        fun has(color: Color): Boolean = color.toArgb() in pixels

        /** The colour [by] dp from [point]. */
        fun color(point: Offset, by: Offset = Offset.Zero): Color {
            val (x, y) = point + by * density
            return Color(pixels[y.roundToInt() * width + x.roundToInt()])
        }

        /** Where [place] lies with the camera fitted to [framed]. */
        fun at(place: Pair<Double, Double>, framed: List<Pair<Double, Double>>): Offset {
            // TrackMapDefaults.cameraPadding, or the credit with MapCreditDefaults.markerRoom
            val side = 48 * density
            val bottom = maxOf(56 * density, height - creditTop + 12 * density)
            val inset = MapInset(side, side, side, bottom)
            val bounds = TrackGeometry.boundsOf(framed)
            val size = width.toFloat() to height.toFloat()
            return standInPoints(listOf(place), bounds, size.first, size.second, inset).single()
        }
    }

    private companion object {
        const val WIDTH = 300f
        const val HEIGHT = 300f
        const val MARKER_RADIUS = 11
        const val RING_STEPS = 16

        val LINE = Color(0xFF00695C)
        val ACCENT = Color(0xFFC98000)
        val TRANSIT = Color(0xFF7A3E9D)

        /** A made-up session at sea. */
        val FIRST = TrackRun(1, listOf(-33.05 to 68.25, -33.05 to 68.27))
        val LONGEST = TrackRun(28, listOf(-33.06 to 68.27, -33.06 to 68.25), highlight = true)
        val WAVES = listOf(FIRST, LONGEST)
        val SESSION = FIRST.points + LONGEST.points

        fun middle(a: Pair<Double, Double>, b: Pair<Double, Double>) =
            (a.first + b.first) / 2 to (a.second + b.second) / 2
    }
}
