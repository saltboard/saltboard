// SPDX-FileCopyrightText: 2027 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.share

import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import io.github.saltboard.R
import io.github.saltboard.core.ui.map.MapStyles
import io.github.saltboard.core.ui.theme.SaltboardTheme
import io.github.saltboard.feature.share.FakeMapSource.Companion.colorOf
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * The map in the preview of the Share screen, frame by frame, and when "Save image" and "Share…"
 * can be used: each format shows its own map only, a missing one leaves its frame, and nothing is
 * handed over without it.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(
    sdk = [35],
    qualifiers = "w411dp-h891dp-mdpi",
    application = android.app.Application::class,
)
class ShareMapFramesTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val source = FakeMapSource()
    private val images = mutableListOf<Bitmap>()
    private var state by mutableStateOf(
        ShareUiState(
            previewModel(
                PreviewCase(
                    PreviewSport.Run,
                    ShareFormat.Story,
                    ShareMapMode.None,
                    ShareStyle.Day,
                ),
            ).content,
            ShareOptions(style = ShareStyle.Day),
        ),
    )

    private fun show() {
        compose.setContent {
            CompositionLocalProvider(LocalShareMapSource provides source) {
                SaltboardTheme(darkTheme = false, dynamicColor = false) {
                    ShareScreenContent(
                        state = state,
                        actions = ShareActions(
                            onOptions = { state = state.copy(options = it(state.options)) },
                            onExport = { image, _ -> images += image },
                        ),
                        onClose = {},
                    )
                }
            }
        }
        idle()
    }

    private fun idle() {
        compose.waitForIdle()
        compose.mainClock.advanceTimeByFrame()
        compose.waitForIdle()
    }

    /** What a frame shows of the maps: where each is, and how much of a missing one. */
    private class Frame(val pixels: IntArray, val maps: Map<Int, Rect>, val land: Int) {
        fun map(format: ShareFormat, dark: Boolean = false) = maps[colorOf(format, dark)]
    }

    /**
     * How far the map of [from] has moved out of the window, from any fixed point: its edge on the
     * side of the other page, as the page cuts off the other one.
     */
    private fun Frame.leadingEdge(from: ShareFormat): Float? =
        map(from)?.let { if (from == ShareFormat.Story) -it.right else it.left }

    private fun frame(): Frame {
        val image = compose.onRoot().captureToImage().asAndroidBitmap()
        val pixels = IntArray(image.width * image.height)
        image.getPixels(pixels, 0, image.width, 0, 0, image.width, image.height)
        val maps = mutableMapOf<Int, Rect>()
        var land = 0
        pixels.forEachIndexed { i, color ->
            if (color in LANDS) land++
            if (color in MAPS) {
                val (x, y) = (i % image.width).toFloat() to (i / image.width).toFloat()
                val rect = maps[color] ?: Rect(x, y, x, y)
                maps[color] = Rect(
                    minOf(rect.left, x),
                    minOf(rect.top, y),
                    maxOf(rect.right, x),
                    maxOf(rect.bottom, y),
                )
            }
        }
        return Frame(pixels, maps, land)
    }

    /** The next [count] frames after [change]. */
    private fun framesAfter(count: Int, change: () -> Unit): List<Frame> {
        compose.mainClock.autoAdvance = false
        compose.runOnUiThread(change)
        val frames = List(count) {
            compose.mainClock.advanceTimeByFrame()
            compose.waitForIdle()
            frame()
        }
        compose.mainClock.autoAdvance = true
        return frames
    }

    /** Every frame of a swipe to the [format] beside the shown one, until the pages rest. */
    private fun swipeTo(format: ShareFormat): List<Frame> {
        val y = previewY
        val toTheLeft = format == ShareFormat.Post
        val step = if (toTheLeft) -STEP_PX else STEP_PX
        compose.mainClock.autoAdvance = false
        compose.onRoot().performTouchInput {
            down(Offset(if (toTheLeft) width * 0.8f else width * 0.2f, y))
        }
        val dragged = List(DRAG_FRAMES) {
            compose.onRoot().performTouchInput { moveBy(Offset(step, 0f)) }
            frame()
        }
        compose.onRoot().performTouchInput { up() }
        val settled = framesAfter(SETTLE_FRAMES) {}
        assertEquals(format, state.options.format)
        return dragged + settled
    }

    /** The middle of the map, as the finger meets it. */
    private val previewY: Float
        get() = frame().maps.values.firstOrNull()?.center?.y ?: (WINDOW_HEIGHT * 0.3f)

    private fun save() = compose.onNodeWithText(text(R.string.share_save))

    private fun share() = compose.onNodeWithText(text(R.string.share_share))

    private fun text(id: Int): String = compose.activity.getString(id)

    private fun assertWaiting() {
        save().assertIsNotEnabled()
        share().assertIsNotEnabled()
    }

    private fun assertReady() {
        save().assertIsEnabled()
        share().assertIsEnabled()
    }

    /** Both maps move like two pages side by side, and the one that left does not come back. */
    private fun assertPagesWithTheirMaps(frames: List<Frame>, from: ShareFormat, to: ShareFormat) {
        frames.forEachIndexed { i, frame ->
            assertTrue("frame $i: ${frame.land} px without a map", frame.land < STRAY_PX)
            val story = frame.map(ShareFormat.Story)
            val post = frame.map(ShareFormat.Post)
            assertTrue("frame $i: no map at all", story != null || post != null)
            if (story != null && post != null) {
                assertTrue("frame $i: $story over $post", story.right < post.left)
            }
        }
        val edges = frames.mapNotNull { it.leadingEdge(from) }
        edges.zipWithNext().forEachIndexed { i, (before, after) ->
            assertTrue("$from is back at $after in frame ${i + 1}: $edges", after >= before - 1f)
        }
        frames.forEachIndexed { i, frame ->
            val moved = (frame.leadingEdge(from) ?: Float.MAX_VALUE) - edges.first()
            val beside = "frame $i: $to has no map, $from moved by $moved"
            assertTrue(beside, moved < IN_SIGHT_PX || frame.map(to) != null)
        }
        val left = frames.dropWhile { it.map(from) != null }
        assertTrue("$from leaves", left.isNotEmpty())
        left.forEachIndexed { i, frame ->
            assertNull("$from again, $i frames after it left", frame.map(from))
        }
        frames.dropWhile { it.map(to) == null }.forEachIndexed { i, frame ->
            assertTrue("$to is gone, $i frames after it came", frame.map(to) != null)
        }
    }

    @Test
    fun aSwipeShowsEachFormatWithItsOwnMapInEveryFrame() {
        show()
        assertPagesWithTheirMaps(
            swipeTo(ShareFormat.Post),
            from = ShareFormat.Story,
            to = ShareFormat.Post,
        )
        assertReady()
        assertPagesWithTheirMaps(
            swipeTo(ShareFormat.Story),
            from = ShareFormat.Post,
            to = ShareFormat.Story,
        )
        assertEquals("taken", 2, source.asked.size)
    }

    @Test
    fun anotherMapStyleShowsNoFrameOfTheOneBefore() {
        show()
        // From the first frame that the new style changes at all.
        fun style(style: ShareStyle): List<Frame> {
            val before = frame().pixels
            val frames = framesAfter(STYLE_FRAMES) {
                state = state.copy(options = state.options.copy(style = style))
            }.dropWhile { it.pixels.contentEquals(before) }
            assertTrue("$style", frames.size > STYLE_FRAMES / 2)
            return frames
        }
        style(ShareStyle.Night).forEachIndexed { i, frame ->
            assertNull("frame $i", frame.map(ShareFormat.Story, dark = false))
        }
        style(ShareStyle.Day).forEachIndexed { i, frame ->
            assertTrue("frame $i", frame.map(ShareFormat.Story, dark = false) != null)
            assertNull("frame $i", frame.map(ShareFormat.Story, dark = true))
            assertTrue("frame $i: ${frame.land}", frame.land < STRAY_PX)
        }
        assertEquals("taken", 4, source.asked.size)
    }

    /** Shows the whole tracks of [content] with their map, then hides their ends. */
    private fun checkHiddenEnds(content: ShareContent) {
        state = ShareUiState(content, ShareOptions(style = ShareStyle.Day, hideEnds = false))
        show()
        val whole = frame()
        assertTrue("the whole track", whole.map(ShareFormat.Story) != null)
        // From here on a map can only be one of the whole track.
        source.held.value = ShareFormat.entries.toSet()
        val frames = framesAfter(STYLE_FRAMES) {
            state = state.copy(options = state.options.copy(hideEnds = true))
        }.dropWhile { it.pixels.contentEquals(whole.pixels) }
        assertTrue("changed", frames.size > STYLE_FRAMES / 2)
        frames.forEachIndexed { i, frame ->
            assertEquals("frame $i", emptyMap<Int, Rect>(), frame.maps)
        }
        assertWaiting()
        source.held.value = emptySet()
        idle()
        assertReady()
        val trimmed = shownTracks(content, hideEnds = true).routes.flatten()
        assertEquals(listOf(trimmed), source.asked.drop(2).map { it.route }.distinct())
    }

    @Test
    fun hiddenEndsLeaveNoFrameWithTheMapOfTheWholeTrack() =
        checkHiddenEnds(checkNotNull(state.content))

    @Test
    fun hiddenEndsOfJoinedSessionsLeaveNoFrameWithTheMapOfTheWholeTracks() = checkHiddenEnds(
        previewContent(
            PreviewCase(
                PreviewSport.Run,
                ShareFormat.Story,
                ShareMapMode.None,
                ShareStyle.Day,
                parts = 2,
            ),
        ),
    )

    /** The frame of the map is as large as the map, and nothing else moves. */
    @Test
    fun aMissingMapHoldsItsPlaceAndTheExport() {
        source.held.value = ShareFormat.entries.toSet()
        show()
        val before = frame()
        assertEquals(emptyMap<Int, Rect>(), before.maps)
        assertWaiting()
        source.held.value = emptySet()
        idle()
        val after = frame()
        val map = checkNotNull(after.map(ShareFormat.Story))
        assertTrue("${after.land} px", after.land < STRAY_PX)
        assertEquals("$map", 1f, before.land / (map.width * map.height), MUCH_OF_IT)
        assertReady()
    }

    @Test
    fun anImageSavedRightAfterASwipeHasTheMapOfItsFormat() {
        source.held.value = setOf(ShareFormat.Post)
        show()
        assertReady()
        val last = swipeTo(ShareFormat.Post).last()
        assertNull("the map of the other format", last.map(ShareFormat.Story))
        assertTrue("${last.land} px", last.land > STRAY_PX)
        assertWaiting()
        save().performClick()
        idle()
        assertEquals("nothing yet", 0, images.size)
        source.held.value = emptySet()
        idle()
        assertReady()
        // The preview records its layer when it is drawn, which a test does only for an image.
        val _ = frame()
        save().performClick()
        idle()
        val image = images.single()
        assertEquals(ShareFormat.Post.heightPx, image.height)
        // Beside the track, near the top edge of the map.
        val frame = ShareFormat.Post.frame
        val color = image.getPixel(image.width / 2, frame.topPx + RIM_PX)
        assertEquals(colorOf(ShareFormat.Post, dark = false), color)
    }

    @Test
    fun offlineTheRouteStandsAloneAndTheImageCanBeSaved() {
        source.offline = true
        show()
        assertReady()
        compose.onNodeWithText(text(R.string.share_map_offline)).assertExists()
        swipeTo(ShareFormat.Post).forEach { frame ->
            assertEquals(emptyMap<Int, Rect>(), frame.maps)
            assertTrue("${frame.land} px", frame.land < STRAY_PX)
        }
        assertReady()
        assertEquals("no second try", 2, source.asked.size)
        val _ = frame()
        save().performClick()
        idle()
        assertEquals(1, images.size)
    }

    @Test
    fun aMapThatNeverAnswersDoesNotHoldTheExportForever() {
        source.held.value = ShareFormat.entries.toSet()
        show()
        assertWaiting()
        compose.mainClock.advanceTimeBy(SHARE_MAP_TIMEOUT.inWholeMilliseconds)
        idle()
        assertReady()
        assertTrue(frame().land < STRAY_PX)
    }

    @Test
    fun withoutAMapNothingIsTakenAndNothingWaits() {
        state = state.copy(options = state.options.copy(mapMode = ShareMapMode.None))
        show()
        assertReady()
        assertEquals(0, source.asked.size)
    }

    private companion object {
        val LANDS = listOf(false, true).map { MapStyles.land(it).toArgb() }.toSet()
        val MAPS = ShareFormat.entries
            .flatMap { format -> listOf(false, true).map { colorOf(format, it) } }.toSet()
        const val WINDOW_HEIGHT = 891
        const val STEP_PX = 25f
        const val DRAG_FRAMES = 9
        const val SETTLE_FRAMES = 60
        const val STYLE_FRAMES = 6

        /** A page moved by this much shows a part of the map on the page beside it. */
        const val IN_SIGHT_PX = 120f

        /** Single pixels of that colour can come from blended edges; a map card has thousands. */
        const val STRAY_PX = 60

        /** The track covers a part of the land, and the credit one of the map. */
        const val MUCH_OF_IT = 0.3f

        /** Inside the rim of the map card. */
        const val RIM_PX = 20
    }
}
