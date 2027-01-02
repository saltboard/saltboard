// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.share

import androidx.activity.ComponentActivity
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import io.github.saltboard.core.ui.theme.SaltboardTheme
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Which maps the Share screen takes, in which order, and which it has in each composition
 * ([rememberShareMaps]): never one that was taken for anything else.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = android.app.Application::class)
class ShareMapTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val content = previewModel(
        PreviewCase(
            PreviewSport.entries.first(),
            ShareFormat.Story,
            mapMode = ShareMapMode.None,
            style = ShareStyle.Day,
        ),
    ).content

    private val source = FakeMapSource()
    private var options by mutableStateOf(ShareOptions(style = ShareStyle.Day))
    private val heights = mutableStateMapOf(ShareFormat.Story to 440, ShareFormat.Post to 400)

    /** The maps of every composition since the last [compositionsAfter]. */
    private val seen = mutableListOf<Map<ShareFormat, ShareMap>>()

    /** Maps that a composition had for something they were not taken for. */
    private val wrong = mutableListOf<String>()

    private fun show(mapSource: ShareMapSource? = source) {
        compose.setContent {
            CompositionLocalProvider(LocalShareMapSource provides mapSource) {
                SaltboardTheme(dynamicColor = false) {
                    val hideEnds = options.hideEnds
                    val card = shareCardModel(
                        content,
                        ShareUiState(options = options),
                        remember(hideEnds) { shownTracks(content, hideEnds) },
                        darkTheme = false,
                        surfArt = true,
                    )
                    val maps = rememberShareMaps(card, heights)
                    if (mapSource == source) check(card, maps)
                    seen += maps
                }
            }
        }
        idle()
    }

    private fun check(card: ShareCardModel, maps: Map<ShareFormat, ShareMap>) {
        maps.forEach { (format, map) ->
            val key = source.keyOf(map.image ?: return@forEach)
            val own = ShareMapKey(
                format,
                heights.getValue(format),
                card.palette.darkMap,
                card.tracks.routes.flatten(),
            )
            if (key != own) wrong += "$options: $format has that of ${key.format}, ${key.heightPx}"
        }
    }

    private fun idle() {
        compose.waitForIdle()
        compose.mainClock.advanceTimeByFrame()
        compose.waitForIdle()
    }

    private fun compositionsAfter(change: () -> Unit): List<Map<ShareFormat, ShareMap>> {
        seen.clear()
        compose.runOnIdle(change)
        idle()
        assertTrue("composed again", seen.isNotEmpty())
        return seen.toList()
    }

    private fun Map<ShareFormat, ShareMap>.image(format: ShareFormat) = getValue(format).image

    @After
    fun noCompositionHadTheMapOfAnother() {
        assertEquals(emptyList<String>(), wrong)
        assertTrue("one snapshotter at a time", source.mostAtOnce <= 1)
    }

    @Test
    fun theStandInHasTheSizeOfEachFormat() {
        show(mapSource = null)
        ShareFormat.entries.forEach { format ->
            val image = checkNotNull(seen.last().image(format))
            assertEquals(format.cardWidthPx, image.bitmap.width)
            assertEquals(heights[format], image.cardHeightPx)
        }
        val without = compositionsAfter { options = options.copy(mapMode = ShareMapMode.None) }
        assertEquals("without a map", setOf(ShareMap()), without.last().values.toSet())
    }

    @Test
    fun theMapOfTheChosenFormatComesFirstAndTheOtherRightAfterIt() {
        options = options.copy(format = ShareFormat.Post)
        source.held.value = setOf(ShareFormat.Story)
        show()
        assertEquals(listOf(ShareFormat.Post, ShareFormat.Story), source.asked.map { it.format })
        assertNotNull(seen.last().image(ShareFormat.Post))
        assertEquals(ShareMap(), seen.last().getValue(ShareFormat.Story))
        source.held.value = emptySet()
        idle()
        assertNotNull(seen.last().image(ShareFormat.Story))
    }

    @Test
    fun nothingIsTakenBeforeTheLayout() {
        heights.clear()
        show()
        assertEquals(emptyList<ShareMapKey>(), source.asked)
        compose.runOnIdle { heights[ShareFormat.Story] = 440 }
        idle()
        assertEquals(listOf(ShareFormat.Story), source.asked.map { it.format })
    }

    @Test
    fun anotherFormatHasItsMapAtOnceInBothDirections() {
        show()
        val maps = seen.last()
        listOf(ShareFormat.Post, ShareFormat.Story, ShareFormat.Post).forEach { format ->
            compositionsAfter { options = options.copy(format = format) }.forEach { shown ->
                assertEquals("$format", maps, shown)
            }
        }
        assertEquals(2, source.asked.size)
    }

    @Test
    fun aMapStyleSeenBeforeHasItsMapAtOnce() {
        show()
        val day = seen.last()
        compositionsAfter { options = options.copy(style = ShareStyle.Sunset) }.forEach {
            assertEquals("the same light map", day, it)
        }
        val night = compositionsAfter { options = options.copy(style = ShareStyle.Night) }
        assertEquals("not the light one", ShareMap(), night.first().getValue(ShareFormat.Story))
        assertEquals(listOf(false, false, true, true), source.asked.map { it.dark })
        compositionsAfter { options = options.copy(style = ShareStyle.Day) }.forEach {
            assertEquals("back", day, it)
        }
        compositionsAfter { options = options.copy(style = ShareStyle.Night) }.forEach {
            assertEquals("and there again", night.last(), it)
        }
        assertEquals(4, source.asked.size)
    }

    /** The map of a whole track would show where a trimmed one begins. */
    @Test
    fun anotherTrimHasNoMapOfTheTrackBeforeAndLetsGoOfIt() {
        show()
        val whole = compositionsAfter { options = options.copy(hideEnds = false) }
        assertEquals(setOf(ShareMap()), whole.first().values.toSet())
        assertEquals(4, source.asked.size)
        val (trimmed, all) = source.asked[1].route to source.asked[2].route
        assertTrue(trimmed.first() != all.first() && trimmed.last() != all.last())
        val again = compositionsAfter { options = options.copy(hideEnds = true) }
        assertEquals("nothing is kept", setOf(ShareMap()), again.first().values.toSet())
        assertEquals(6, source.asked.size)
        val named = compositionsAfter { options = options.copy(showName = true) }
        assertSame(
            "the same track",
            again.last().image(ShareFormat.Story),
            named.last().image(ShareFormat.Story),
        )
        assertEquals(6, source.asked.size)
    }

    @Test
    fun anotherHeightHasItsOwnMap() {
        show()
        val post = seen.last().image(ShareFormat.Post)
        val lower = compositionsAfter { heights[ShareFormat.Story] = 360 }
        assertEquals(ShareMap(), lower.first().getValue(ShareFormat.Story))
        assertEquals(360, lower.last().image(ShareFormat.Story)?.cardHeightPx)
        assertSame(post, lower.last().image(ShareFormat.Post))
        assertEquals(3, source.asked.size)
    }

    @Test
    fun aChangeOfFormatGoesOnWithTheMapThatIsBeingTaken() {
        source.held.value = setOf(ShareFormat.Post)
        show()
        compositionsAfter { options = options.copy(format = ShareFormat.Post) }
        assertEquals(listOf(ShareFormat.Story, ShareFormat.Post), source.asked.map { it.format })
        source.held.value = emptySet()
        idle()
        assertNotNull(seen.last().image(ShareFormat.Post))
        assertEquals(2, source.asked.size)
    }

    @Test
    fun theFormatChosenMeanwhileGoesBeforeTheOneBeingTaken() {
        source.held.value = setOf(ShareFormat.Story)
        show()
        compositionsAfter { options = options.copy(format = ShareFormat.Post) }
        assertNotNull(seen.last().image(ShareFormat.Post))
        assertEquals(
            listOf(ShareFormat.Story, ShareFormat.Post, ShareFormat.Story),
            source.asked.map { it.format },
        )
    }

    @Test
    fun aFailureStandsUntilMapIsChosenAgain() {
        source.offline = true
        show()
        val failed = setOf(ShareMap(failed = true))
        assertEquals(failed, seen.last().values.toSet())
        ShareFormat.entries.reversed().forEach { format ->
            compositionsAfter { options = options.copy(format = format) }.forEach {
                assertEquals(failed, it.values.toSet())
            }
        }
        assertEquals(2, source.asked.size)
        source.offline = false
        compositionsAfter { options = options.copy(mapMode = ShareMapMode.RouteOnly) }
        compositionsAfter { options = options.copy(mapMode = ShareMapMode.Map) }
        assertEquals(4, source.asked.size)
        ShareFormat.entries.forEach { assertNotNull("$it", seen.last().image(it)) }
    }

    @Test
    fun aMapThatNeverAnswersFails() {
        source.held.value = ShareFormat.entries.toSet()
        show()
        fun failed() = ShareFormat.entries.filter { seen.last().getValue(it).failed }
        val timeout = SHARE_MAP_TIMEOUT.inWholeMilliseconds
        compose.mainClock.advanceTimeBy(timeout - MARGIN_MILLIS)
        idle()
        assertEquals(emptyList<ShareFormat>(), failed())
        compose.mainClock.advanceTimeBy(2 * MARGIN_MILLIS)
        idle()
        assertEquals(listOf(ShareFormat.Story), failed())
        repeat(3) {
            compose.mainClock.advanceTimeBy(timeout)
            idle()
        }
        assertEquals(ShareFormat.entries.toList(), failed())
        assertEquals("no second try", 2, source.asked.size)
    }

    private companion object {
        const val MARGIN_MILLIS = 1_000L
    }
}
