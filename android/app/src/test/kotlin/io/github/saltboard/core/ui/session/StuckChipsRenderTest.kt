// SPDX-FileCopyrightText: 2027 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.ui.session

import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.saltboard.core.ui.theme.SaltboardLook
import io.github.saltboard.core.ui.theme.SaltboardSpacing
import io.github.saltboard.core.ui.theme.SaltboardTheme
import io.github.saltboard.core.ui.translucent.LocalTranslucentBackdrop
import io.github.saltboard.core.ui.translucent.LocalTranslucentQuality
import io.github.saltboard.core.ui.translucent.TranslucentBackdrop
import io.github.saltboard.core.ui.translucent.TranslucentQuality
import io.github.saltboard.testing.pixels
import io.github.saltboard.testing.wholeBounds
import kotlin.math.abs
import kotlin.math.roundToInt
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * What sticks on a [SessionPage] is one bar with the top bar while it is stuck, and a part of the
 * page before (`StuckStrips.kt`). The strip here is see-through with a black "chip" in its middle
 * and a half black one at its start, which would be darker if it were drawn twice. 1 dp is 1 px.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(
    sdk = [35],
    qualifiers = "w360dp-h640dp-mdpi",
    application = android.app.Application::class,
)
class StuckChipsRenderTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private var look by mutableStateOf(SaltboardLook.TranslucentBars)
    private var quality by mutableStateOf(TranslucentQuality.Blur)
    private var scale by mutableFloatStateOf(1f)
    private var stripColor by mutableStateOf(Color.Transparent)
    private var surface = Color.Unspecified
    private var primary = Color.Unspecified
    private var indicator = Color.Unspecified
    private var chipTaps = 0
    private var cardTaps = 0
    private var compositions = 0

    /** The bottom of the whole top bar. */
    private var chrome = 0

    private fun show(
        dark: Boolean = false,
        hero: Dp = 300.dp,
        revalidating: Boolean = false,
        refreshing: Boolean = false,
    ) {
        compose.setContent {
            SaltboardTheme(dark, dynamicColor = false, look = look) {
                surface = MaterialTheme.colorScheme.surface
                primary = MaterialTheme.colorScheme.primary
                indicator = MaterialTheme.colorScheme.primaryContainer
                CompositionLocalProvider(
                    LocalTranslucentBackdrop provides remember { TranslucentBackdrop() },
                    LocalTranslucentQuality provides quality,
                ) {
                    Box(
                        Modifier.graphicsLayer {
                            scaleX = scale
                            scaleY = scale
                        },
                    ) { Page(hero, SessionPageLoad(refreshing, revalidating) {}) }
                }
            }
        }
        letDraw()
        chrome = (bounds(HERO).top - SaltboardSpacing.xxs.value).roundToInt()
    }

    @Composable
    private fun Page(hero: Dp, load: SessionPageLoad) = SessionPage(
        bar = SessionPageBar("Run", subtitle = null, onBack = {}, menu = null),
        load = load,
        onShare = {},
        snackbar = remember { SnackbarHostState() },
    ) {
        SideEffect { compositions++ }
        Box(Modifier.testTag(HERO).fillMaxWidth().height(hero).background(Color(0xFF3060C0)))
        Sticky {
            SideEffect { compositions++ }
            Box(
                Modifier.testTag(STRIP).fillMaxWidth().height(STRIP_HEIGHT.dp)
                    .background(stripColor),
            ) {
                Box(Modifier.offset(40.dp).size(20.dp).background(HalfBlack))
                Box(
                    Modifier.align(Alignment.Center).size(48.dp, CHIP_HEIGHT.dp)
                        .background(Color.Black).clickable { chipTaps++ },
                )
            }
        }
        Box(
            Modifier.testTag(CARD).fillMaxWidth().height(4000.dp).background(CardColor)
                .clickable { cardTaps++ },
        )
    }

    // ------------------------------------------------------------------ one bar

    @Test
    fun barAndChipsAreOneMaterialInLight() = checkOneBar(dark = false)

    @Test
    fun barAndChipsAreOneMaterialInDark() = checkOneBar(dark = true)

    private fun checkOneBar(dark: Boolean) {
        show(dark)
        scrollPastSticking(400)
        for (step in TranslucentQuality.entries) {
            quality = step
            val image = capture()
            val bar = image.getPixel(CLEAR, 2)
            for (y in 0 until chrome + STRIP_HEIGHT) {
                assertNear("$step, row $y of $chrome", bar, image.getPixel(CLEAR, y), 1)
                // Beside the chip: no smudge of it in the blur.
                assertNear("$step, chip, row $y", bar, image.getPixel(BESIDE_CHIP, y), 1)
            }
            val opaque = step == TranslucentQuality.Opaque
            assertEquals("$step", opaque, bar == surface.toArgb())
            assertEquals(CardColor.toArgb(), image.getPixel(CLEAR, chrome + STRIP_HEIGHT + 1))
            assertEquals(CHIP_HEIGHT, image.blackRows())
        }
    }

    /** A bar that has left with the page still draws the chips and their part of the band. */
    @Test
    @Config(fontScale = 2f)
    fun theChipsKeepTheirBandWhenTheBarHasLeft() {
        show()
        repeat(2) {
            compose.onRoot().performTouchInput { swipeUp(startY = 440f, endY = 40f) }
        }
        letDraw()
        val strip = bounds(STRIP)
        assertTrue("the bar has left: $strip, $chrome", strip.top < chrome)
        val image = capture()
        val band = image.getPixel(CLEAR, strip.bottom.toInt() - 1)
        assertTrue("a band: ${hex(band)}", band != CardColor.toArgb())
        for (y in 0 until strip.bottom.toInt()) {
            assertNear("row $y", band, image.getPixel(CLEAR, y), 1)
        }
        assertEquals(CHIP_HEIGHT, image.blackRows())
    }

    @Test
    fun aSmallerScreenKeepsBarAndChipsTogether() {
        show()
        scrollPastSticking(400)
        val whole = capture()
        scale = 0.5f
        val half = capture()
        for ((x, y) in listOf(CLEAR to 10, CLEAR to chrome + 24, MIDDLE to chrome + 24)) {
            val shown = half.getPixel(90 + x / 2, 160 + y / 2)
            assertNear("$x, $y", whole.getPixel(x, y), shown, 3)
        }
    }

    // ------------------------------------------------------------------ the change

    /** Pixel by pixel until the bar has grown: nothing flashes, doubles or is missing. */
    @Test
    fun theBarTakesTheChipsWithoutAJump() {
        show()
        scrollPastSticking(-6)
        var before = capture()
        // As long as no card has reached the chips.
        repeat(16) { step ->
            scroll(1f)
            val now = capture()
            assertEquals("step $step", CHIP_HEIGHT, now.blackRows())
            val half = bounds(STRIP).top.toInt() + 10
            assertNear("step $step", HALF_BLACK_ON_PAGE, now.getPixel(50, half), 12)
            // The bar and, once they stand still, the chips.
            val stuck = step >= 6
            for (y in 0 until chrome + if (stuck) STRIP_HEIGHT - 12 else 0) {
                for (x in 104 until 360 step 4) {
                    val was = before.getPixel(x, y)
                    assertNear("step $step at $x, $y", was, now.getPixel(x, y), MOST_STEP)
                }
            }
            before = now
        }
    }

    /** With the standard bars it keeps the colour of the page. */
    @Test
    fun withTheStandardBarsTheChipsHaveThePagesColour() {
        look = SaltboardLook.Expressive
        show()
        scrollPastSticking(400)
        val image = capture()
        for (y in chrome until chrome + STRIP_HEIGHT) {
            assertEquals(hex(surface.toArgb()), hex(image.getPixel(CLEAR, y)))
        }
        assertEquals(CardColor.toArgb(), image.getPixel(CLEAR, chrome + STRIP_HEIGHT + 1))
        assertEquals(CHIP_HEIGHT, image.blackRows())
    }

    /** Before it is stuck it is a part of the page: the bar under "Share" shows it. */
    @Test
    fun theBarUnderShareShowsTheChipsBehindIt() {
        show(hero = 500.dp)
        val strip = bounds(STRIP)
        val row = strip.center.y.toInt()
        val page = capture().getPixel(4, row)
        stripColor = Color.Red
        val shown = capture().getPixel(4, row)
        assertTrue("${hex(page)} ${hex(shown)}", green(page) - green(shown) > 20)
    }

    // ------------------------------------------------------------------ over the chips

    @Test
    fun theRefreshBarStaysSharp() {
        compose.mainClock.autoAdvance = false
        show(revalidating = true)
        scrollPastSticking(400)
        val drawn = capture().count(primary)
        assertTrue("$drawn", drawn > 100)
    }

    @Test
    fun thePullIndicatorStaysSharp() {
        compose.mainClock.autoAdvance = false
        show(refreshing = true)
        val before = capture().count(indicator)
        scrollPastSticking(400)
        val after = capture().count(indicator)
        assertTrue("$before, $after", before > 100 && after > before / 2)
    }

    /** The pixels of exactly [color] where the top bar ends and the chips stand. */
    private fun Bitmap.count(color: Color): Int =
        (chrome until chrome + STRIP_HEIGHT + 16).sumOf { y ->
            (0 until width).count { getPixel(it, y) == color.toArgb() }
        }

    // ------------------------------------------------------------------ touch, TalkBack, work

    @Test
    fun aTapBesideAChipStaysOffTheCard() {
        show()
        scrollPastSticking(400)
        for (shown in SaltboardLook.entries) {
            look = shown
            chipTaps = 0
            cardTaps = 0
            letDraw()
            tap(CLEAR, chrome + 24)
            assertEquals("$shown, beside the chip", 0 to 0, chipTaps to cardTaps)
            tap(MIDDLE, chrome + 24)
            assertEquals("$shown, the chip", 1 to 0, chipTaps to cardTaps)
            tap(CLEAR, chrome + 100)
            assertEquals("$shown, the card", 1 to 1, chipTaps to cardTaps)
        }
    }

    @Test
    fun scrollingComposesNothingAndKeepsTheOrder() {
        show()
        val order = tags()
        assertEquals(setOf(HERO, STRIP, CARD), order.toSet())
        assertEquals(3, order.size)
        val before = compositions
        scrollPastSticking(-4)
        repeat(12) { scroll(1f) }
        scroll(300f)
        assertEquals(before, compositions)
        assertEquals(order, tags())
    }

    private fun tags(): List<String> = compose.onAllNodes(
        SemanticsMatcher("one of the page") {
            it.config.getOrNull(SemanticsProperties.TestTag) in listOf(HERO, STRIP, CARD)
        },
        useUnmergedTree = true,
    ).fetchSemanticsNodes().map { it.config[SemanticsProperties.TestTag] }

    // ------------------------------------------------------------------ steps

    /** From the top: to where the page has scrolled on for [past] px since the chips arrived. */
    private fun scrollPastSticking(past: Int) = scroll(bounds(STRIP).top - chrome + past)

    private fun scroll(by: Float) {
        compose.onNode(PAGE).performSemanticsAction(SemanticsActions.ScrollBy) {
            val _ = it(0f, by)
        }
        letDraw()
    }

    private fun tap(x: Int, y: Int) {
        compose.onRoot().performTouchInput {
            down(Offset(x.toFloat(), y.toFloat()))
            up()
        }
        letDraw()
    }

    private fun letDraw() {
        // The waves of a refresh never end.
        if (!compose.mainClock.autoAdvance) compose.mainClock.advanceTimeBy(2_000)
        compose.waitForIdle()
    }

    private fun capture(): Bitmap {
        letDraw()
        return compose.pixels()
    }

    private fun bounds(tag: String) =
        compose.onNodeWithTag(tag, useUnmergedTree = true).fetchSemanticsNode().wholeBounds

    private fun Bitmap.blackRows() =
        (0 until height).count { getPixel(MIDDLE, it) == Color.Black.toArgb() }

    private fun assertNear(what: String, expected: Int, actual: Int, slack: Int) {
        for (shift in listOf(0, 8, 16)) {
            val difference = (expected shr shift and 0xFF) - (actual shr shift and 0xFF)
            assertTrue("$what: ${hex(expected)}, ${hex(actual)}", abs(difference) <= slack)
        }
    }

    private fun green(argb: Int) = argb shr 8 and 0xFF

    private fun hex(argb: Int) = "%06X".format(argb and 0xFFFFFF)

    private companion object {
        const val HERO = "hero"
        const val STRIP = "strip"
        const val CARD = "card"
        const val STRIP_HEIGHT = 48
        const val CHIP_HEIGHT = 32

        /** Columns: through the chip, right beside it, and clear of it and of the title. */
        const val MIDDLE = 180
        const val BESIDE_CHIP = 210
        const val CLEAR = 260

        /** What one pixel of scrolling changes at most in a colour channel. */
        const val MOST_STEP = 6
        const val HALF_BLACK_ON_PAGE = 0x7C7D7D
        val HalfBlack = Color.Black.copy(alpha = 0.5f)
        val CardColor = Color(0xFFB04060)
        val PAGE = SemanticsMatcher.keyIsDefined(SemanticsProperties.VerticalScrollAxisRange)
    }
}
