// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.ui.map

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import io.github.saltboard.core.ui.theme.SaltboardTheme
import io.github.saltboard.data.fit.FitRuns
import io.github.saltboard.data.model.GeoPoint
import io.github.saltboard.feature.share.ShareFormat
import io.github.saltboard.feature.share.shareMapCamera
import io.github.saltboard.feature.share.shareMapHeight
import io.github.saltboard.qa.QaMaps
import io.github.saltboard.qa.TOWN_SESSION_FIXTURE
import io.github.saltboard.testing.InventedTown
import io.github.saltboard.testing.PlanPoint
import io.github.saltboard.testing.isInside
import io.github.saltboard.testing.sides
import java.io.File
import kotlin.math.cos
import kotlin.math.sin
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The map of the invented town ([TownMap]) under the tracks of the README's pictures. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(
    sdk = [35],
    application = android.app.Application::class,
    qualifiers = "w411dp-h891dp-xhdpi",
)
class TownMapTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val town = InventedTown.instance
    private val session = checkNotNull(
        javaClass.classLoader?.getResource("fixtures/$TOWN_SESSION_FIXTURE"),
    ).openStream().use { FitRuns.fromFit(checkNotNull(FitRuns.fitBytes(it))) }
    private val track = session.trackLats.zip(session.trackLons)

    /** Fails when a corner of a [width] x [height] map lies outside what is drawn. */
    private fun assertDrawn(
        what: String,
        width: Float,
        height: Float,
        bearing: Int = 0,
        project: (Pair<Double, Double>) -> Offset,
    ) {
        val edge = InventedTown.points(town.extract)
            .map { (x, y) -> project(town.latLon(x, y)) }
            .map { PlanPoint(it.x.toDouble(), it.y.toDouble()) }
        val outline = sides(edge, closed = true)
        val angle = Math.toRadians(bearing.toDouble())
        listOf(-1 to -1, 1 to -1, 1 to 1, -1 to 1).forEach { (right, down) ->
            val (x, y) = right * width / 2.0 to down * height / 2.0
            val corner = PlanPoint(
                width / 2 + x * cos(angle) - y * sin(angle),
                height / 2 + x * sin(angle) + y * cos(angle),
            )
            assertTrue("$what at $bearing degrees: $corner", isInside(corner, outline))
        }
    }

    /** The camera of the stand-in on [points], in dp. */
    private fun camera(
        points: List<Pair<Double, Double>>,
        width: Float,
        height: Float,
        padding: PaddingValues,
        creditRoom: Float = 0f,
    ): (Pair<Double, Double>) -> Offset {
        val bounds = TrackGeometry.boundsOf(points)
        val free = MapInset(
            padding.calculateLeftPadding(LayoutDirection.Ltr).value,
            padding.calculateTopPadding().value,
            padding.calculateRightPadding(LayoutDirection.Ltr).value,
            padding.calculateBottomPadding().value,
        )
        val inset = fitInset(free, creditRoom, width, height)
        return { standInPoints(listOf(it), bounds, width, height, inset).single() }
    }

    @Test
    fun theMapOfTheActivityLiesInTheDrawing() {
        val waves = session.runs.map { "wave ${it.number}" to it.lats.zip(it.lons) }
        (waves + ("session" to track)).forEach { (what, points) ->
            val padding = TrackMapDefaults.cameraPadding()
            listOf(0f, LARGE_CREDIT_ROOM).forEach { room ->
                val project = camera(points, CARD_WIDTH, CARD_HEIGHT, padding, room)
                assertDrawn("$what, credit $room", CARD_WIDTH, CARD_HEIGHT, project = project)
            }
        }
    }

    /** In the windows of the README and of the QA job, however it is turned. */
    @Test
    fun theFullScreenMapLiesInTheDrawing() {
        listOf(891f, 914f).forEach { height ->
            listOf(0.dp, 80.dp).forEach { top ->
                val padding = TrackMapDefaults.cameraPadding(extraTop = top)
                val project = camera(track, WINDOW_WIDTH, height, padding)
                (0 until 360 step 5).forEach { bearing ->
                    assertDrawn("full screen $height", WINDOW_WIDTH, height, bearing, project)
                }
            }
        }
    }

    /**
     * Also of a card that is lower because the text under it is taller: down to 280 px
     * (`shareTopHeight`).
     */
    @Test
    fun theMapOfTheShareCardLiesInTheDrawing() {
        ShareFormat.entries.forEach { format ->
            (280..shareMapHeight(format) step 20).forEach { height ->
                val camera =
                    checkNotNull(shareMapCamera(town.runTrack, format.cardWidthPx, height))
                assertDrawn(
                    "$format $height",
                    camera.widthPx.toFloat(),
                    camera.heightPx.toFloat(),
                ) { place -> camera.project(place).let { (x, y) -> Offset(x, y) } }
            }
        }
    }

    /** Water, land, a main road on land and on a bridge and a house, in both looks. */
    @Test
    fun theTownHasTheColoursOfTheStyles() {
        val light = BasemapColors.LIGHT
        val dark = BasemapColors.DARK
        listOf(false, true).forEach { isDark ->
            val water = if (isDark) dark.getValue("water") else BasemapColors.LIGHT_WATER
            val park = if (isDark) dark.getValue("park") else light.getValue("park, over land")
            val beach = if (isDark) dark.getValue("land") else LIGHT_SAND
            SEA.forEach { assertEquals("$it, dark $isDark", hex(water), hex(pixel(it, isDark))) }
            assertEquals("park, dark $isDark", hex(park), hex(pixel(PARK, isDark)))
            assertEquals("beach, dark $isDark", hex(beach), hex(pixel(BEACH, isDark)))
            val listed = if (isDark) dark else light
            mapOf(MAIN_ROAD to "main road", BRIDGE to "main road", HOUSE to "building")
                .forEach { (place, name) ->
                    val color = listed.getValue(name)
                    val what = "$name at $place, dark $isDark"
                    assertEquals(what, hex(color), hex(pixel(place, isDark)))
                }
        }
    }

    private fun hex(argb: Int) = "%06x".format(argb and 0xFFFFFF)

    /** The colour of the town at [place], a kilometre around it on 500 px. */
    private fun pixel(place: PlanPoint, dark: Boolean): Int {
        val image = TownMap.image(Size(500f, 500f), 1f, dark) {
            val (x, y) = town.plan(it)
            Offset((250 + (x - place.x) / 2).toFloat(), (250 - (y - place.y) / 2).toFloat())
        }
        return image.asAndroidBitmap().getPixel(250, 250)
    }

    /** A turned map turns the town with its track. */
    @Test
    fun aTurnedMapShowsTheSameTown() {
        val image = TownMap.image(Size(400f, 400f), 1f, dark = false) {
            // East is up.
            val (x, y) = town.plan(it)
            Offset((200 + (y - BEACH.y) / 2).toFloat(), (200 - (x - BEACH.x) / 2).toFloat())
        }.asAndroidBitmap()
        assertEquals(hex(LIGHT_SAND), hex(image.getPixel(200, 200)))
        // 200 m south of the beach, now on the left.
        assertEquals(hex(BasemapColors.LIGHT_WATER), hex(image.getPixel(100, 200)))
    }

    private fun showMap(inTown: Boolean) = compose.setContent {
        SaltboardTheme(darkTheme = false, dynamicColor = false) {
            QaMaps(inTown) {
                TrackMap(
                    track = track.map { (lat, lon) -> GeoPoint(lat, lon) },
                    lineColor = Color.Black,
                    modifier = Modifier.width(CARD_WIDTH.dp).height(CARD_HEIGHT.dp),
                    fallbackColor = Color(PLAIN),
                )
            }
        }
    }

    /** The colour of the card [right] and [down] of its corner, in dp. */
    private fun mapPixel(right: Int, down: Int): Int =
        with(compose.onNodeWithTag(TRACK_MAP_STAND_IN_TAG).captureToImage().asAndroidBitmap()) {
            val density = width / CARD_WIDTH
            getPixel((right * density).toInt(), (down * density).toInt())
        }

    @Test
    fun theTownLiesUnderTheTrack() {
        showMap(inTown = true)
        // Open sea at the bottom, far from the credit and the track.
        assertEquals(hex(BasemapColors.LIGHT_WATER), hex(mapPixel(200, 220)))
    }

    @Test
    fun withoutTheTownTheSurfaceIsPlain() {
        showMap(inTown = false)
        listOf(200 to 220, 10 to 60, 100 to 30).forEach { (right, down) ->
            assertEquals(hex(PLAIN), hex(mapPixel(right, down)))
        }
    }

    /**
     * The app always names the sources of its map: neither the credit of the renders nor a map
     * under the stand-in exists in what it is built from.
     */
    @Test
    fun theAppHasNeitherTheTownNorItsCredit() {
        val files = File("src").listFiles { file -> file.name != "test" }.orEmpty()
            .flatMap { it.walk() }.filter { it.isFile }
        assertEquals(emptyList<File>(), files.filter { TOWN_FILE.containsMatchIn(it.name) })
        val sources =
            files.filter { it.extension in setOf("kt", "xml", "json", "txt", "html") }
        assertTrue(sources.any { it.name == "MapCredit.kt" })
        assertTrue(sources.any { it.name == "strings_share.xml" })
        sources.forEach { file ->
            val text = file.readText()
            assertFalse(file.path, text.contains("fictional map", ignoreCase = true))
            assertFalse(file.path, text.contains("invented_town", ignoreCase = true))
            assertFalse(file.path, PROVIDER.containsMatchIn(text))
        }
    }

    @Test
    fun theFileOfTheTownIsSmall() {
        val file = checkNotNull(javaClass.classLoader?.getResource(InventedTown.FIXTURE))
        assertTrue(file.readBytes().size < MAX_FILE_BYTES)
    }

    private companion object {
        /** The map card on a phone 411 dp wide. */
        const val CARD_WIDTH = 379f
        const val CARD_HEIGHT = 260f
        const val WINDOW_WIDTH = 411f

        /** Room for a credit of two lines at its largest font, with a marker above it. */
        const val LARGE_CREDIT_ROOM = 66f
        const val PLAIN = 0xFF123456.toInt()
        const val LIGHT_SAND = 0xF7EFC3
        const val MAX_FILE_BYTES = 32 * 1024

        val TOWN_FILE = Regex("town", RegexOption.IGNORE_CASE)

        /** A class that would be such a map, or a composition that has one or its credit. */
        val PROVIDER = Regex(""":\s*StandInBasemap\s*\{|LocalStandIn\w+\s+provides""")

        /** Open sea, and the marina between its bridges. */
        val SEA = listOf(PlanPoint(1_500.0, -900.0), PlanPoint(600.0, 500.0))
        val BEACH = PlanPoint(-439.0, -1_133.0)
        val PARK = PlanPoint(-719.0, 693.0)
        val MAIN_ROAD = PlanPoint(757.0, 754.0)
        val BRIDGE = PlanPoint(262.0, 561.0)
        val HOUSE = PlanPoint(6.0, 311.0)
    }
}
