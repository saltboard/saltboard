// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.ui.map

import android.view.View
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.core.graphics.Insets
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import io.github.saltboard.core.ui.theme.SaltboardTheme
import io.github.saltboard.core.ui.theme.typographyFor
import io.github.saltboard.data.model.GeoPoint
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * The credit covers nothing the map frames (#467): with the camera [TrackMap] fits, every point of
 * the track lies far enough above the credit for a marker on it, whatever the credit's height. The
 * places are those of the stand-in, whose inset is the one the real map's camera gets. One pixel is
 * one dp.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(
    sdk = [35],
    application = android.app.Application::class,
    qualifiers = "w920dp-h920dp-mdpi",
)
class MapCreditRoomTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    /** What the map shows, and the points its camera [frames]. */
    private enum class Scope(val frames: List<Pair<Double, Double>>) {
        Session(TRACK),
        ChosenWave(SECOND),
        Lap(FIRST),
        Joined(TRACK),
    }

    private data class Place(val width: Int, val height: Int, val fullScreen: Boolean = false)

    private data class Case(
        val place: Place,
        val scope: Scope = Scope.Session,
        val language: String = "en",
        val fontScale: Float = 1f,
    )

    private var case by mutableStateOf(Case(Place(width = 200, height = 200)))
    private var framed = emptyList<Offset>()
    private lateinit var view: View

    /** Notes where the points the camera frames are drawn. */
    private val recorder = object : StandInBasemap {
        override fun DrawScope.drawUnder(
            dark: Boolean,
            project: (List<Pair<Double, Double>>) -> List<Offset>,
        ) {
            framed = project(case.scope.frames)
        }
    }

    @Test
    fun theCreditCoversNothingOfTheMapCard() {
        show()
        assertClear(CARDS)
    }

    @Test
    fun theCreditCoversNothingOfTheFullScreenMapAboveTheNavigationBar() {
        show()
        // The insets reach a map only once it reads them, which the full-screen one does.
        val window = WINDOWS.first()
        draw(Case(window))
        val bar = WindowInsetsCompat.Builder()
            .setInsets(WindowInsetsCompat.Type.systemBars(), Insets.of(0, 24, 0, NAVIGATION_BAR))
            .build()
        compose.runOnIdle { ViewCompat.dispatchApplyWindowInsets(view, bar) }
        val aboveBar = window.height - NAVIGATION_BAR - MapCreditDefaults.bottom.value
        assertEquals(aboveBar, draw(Case(window)).credit.bottom, 0.5f)
        assertClear(WINDOWS)
    }

    /** The usual padding already covers the credit at the default font, so nothing is added. */
    @Test
    fun atTheDefaultFontTheTrackLiesWhereThePaddingPutsIt() {
        show()
        for (place in CARDS) {
            val drawn = draw(Case(place))
            val inset = MapInset(left = 48f, top = 48f, right = 48f, bottom = 56f)
            val bounds = TrackGeometry.boundsOf(TRACK)
            val expected = standInPoints(
                TRACK,
                bounds,
                place.width.toFloat(),
                place.height.toFloat(),
                inset,
            )
            expected.zip(drawn.points).forEach { (usual, now) ->
                assertEquals("$place", usual.x, now.x, 0.5f)
                assertEquals("$place", usual.y, now.y, 0.5f)
            }
        }
    }

    /** Every case follows the one before on the same map, so a change of the font refits too. */
    private fun assertClear(places: List<Place>) = casesOf(places).forEach { next ->
        val drawn = draw(next)
        val lowest = drawn.points.maxOf { it.y }
        val highest = drawn.points.minOf { it.y }
        assertTrue(
            "$next: a marker at $lowest, the credit at ${drawn.credit}",
            lowest + MARKER_RADIUS <= drawn.credit.top,
        )
        assertTrue("$next: from $highest", highest >= MARKER_RADIUS)
        assertTrue("$next: $highest to $lowest", lowest - highest > MIN_TRACK)
    }

    private fun casesOf(places: List<Place>): List<Case> = places.flatMap { place ->
        Scope.entries.flatMap { scope ->
            listOf("en", "ar").flatMap { language ->
                listOf(1f, 2f).map { Case(place, scope, language, it) }
            }
        }
    }

    /** Where the framed [points] and the [credit] lie on the map. */
    private class Drawn(val points: List<Offset>, val credit: Rect)

    private fun draw(next: Case): Drawn {
        if (next != case) {
            framed = emptyList()
            case = next
        }
        compose.onNodeWithTag(TRACK_MAP_STAND_IN_TAG).captureToImage()
        assertEquals("$next is drawn", next.scope.frames.size, framed.size)
        val credit = compose.onNodeWithTag(MAP_CREDIT_TAG).fetchSemanticsNode().boundsInRoot
        return Drawn(framed, credit)
    }

    private fun show() = compose.setContent {
        view = LocalView.current
        val rtl = case.language == "ar"
        CompositionLocalProvider(
            LocalLayoutDirection provides if (rtl) LayoutDirection.Rtl else LayoutDirection.Ltr,
            LocalDensity provides Density(1f, case.fontScale),
            LocalStandInBasemap provides recorder,
        ) {
            SaltboardTheme(darkTheme = false, dynamicColor = false) {
                MaterialTheme(
                    colorScheme = MaterialTheme.colorScheme,
                    shapes = MaterialTheme.shapes,
                    typography = typographyFor(Locale.forLanguageTag(case.language)),
                ) {
                    val joined = case.scope == Scope.Joined
                    TrackMap(
                        track = TRACK.map { (lat, lon) -> GeoPoint(lat, lon) },
                        lineColor = Color.Blue,
                        modifier = Modifier.size(case.place.width.dp, case.place.height.dp),
                        interactive = case.place.fullScreen,
                        runs = if (joined) emptyList() else RUNS,
                        selectedRun = when (case.scope) {
                            Scope.Lap -> 1
                            Scope.ChosenWave -> 2
                            else -> null
                        },
                        runsAreLaps = case.scope == Scope.Lap,
                        parts = if (joined) PARTS else emptyList(),
                    )
                }
            }
        }
    }

    private companion object {
        /** Radius (dp) of the largest marker, a number. */
        const val MARKER_RADIUS = 11f
        const val NAVIGATION_BAR = 48

        /** The least height (dp) of a track that is still readable. */
        const val MIN_TRACK = 100f

        /** The map card in windows of 320, 360 and 411 dp and in landscape. */
        val CARDS = listOf(288, 328, 379, 840).map { Place(it, height = 260) }

        /** The full-screen map in the same windows. */
        val WINDOWS = listOf(320 to 640, 360 to 800, 411 to 914, 914 to 411)
            .map { (width, height) -> Place(width, height, fullScreen = true) }

        /** A made-up session at sea, longer from north to south than any of the maps. */
        val FIRST = listOf(-33.05 to 68.250, -33.07 to 68.251)
        val SECOND = listOf(-33.07 to 68.252, -33.09 to 68.253)
        val TRACK = FIRST + SECOND
        val RUNS = listOf(TrackRun(1, FIRST), TrackRun(2, SECOND, highlight = true))
        val PARTS = listOf(TrackPart(0, FIRST, Color.Blue), TrackPart(1, SECOND, Color.Red))
    }
}
