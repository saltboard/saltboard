// SPDX-FileCopyrightText: 2027 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.activities

import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.isHeading
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.performSemanticsAction
import io.github.saltboard.navigation.SaltboardRoot
import io.github.saltboard.navigation.TopLevelDestination
import io.github.saltboard.qa.QaStart
import io.github.saltboard.qa.SyntheticApp
import io.github.saltboard.testing.LocaleRule
import io.github.saltboard.testing.pixels
import io.github.saltboard.testing.settle
import io.github.saltboard.testing.settleUntil
import io.github.saltboard.testing.showsLoading
import io.github.saltboard.testing.wholeBounds
import kotlin.math.abs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Activities in the whole app with translucent bars: the top bar, the filters and the month that is
 * stuck are one bar, at every place of the list and while one month pushes out another. 1 dp is
 * 1 px.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(
    sdk = [35],
    application = android.app.Application::class,
    qualifiers = "en-rUS-w411dp-h891dp-mdpi",
)
class StuckMonthRenderTest {
    @get:Rule
    val locales = LocaleRule()

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun theBarTheFiltersAndTheMonthAreOne() {
        open("theme=light")
        checkMonths(ink = 0x40, dark = false)
    }

    @Test
    fun theBarTheFiltersAndTheMonthAreOneInDark() {
        open("theme=dark")
        checkMonths(ink = 0xB0, dark = true)
    }

    private fun checkMonths(ink: Int, dark: Boolean) {
        val list = list()
        val page = compose.pixels()
        val first = months().first()
        assertTrue("$first below $list", first.top > list.top)
        assertEquals("no background before it is stuck", page.at(list.top - 2), page.at(first.top))

        fun assertSharp(month: Rect, image: Bitmap) {
            val seen = maxOf(month.top, list.top).toInt() until month.bottom.toInt()
            val inked = seen.sumOf { y ->
                (16 until 200).count { x ->
                    val green = image.getPixel(x, y) shr 8 and 0xFF
                    if (dark) green > ink else green < ink
                }
            }
            assertTrue("$month is sharp: $inked", inked > 20)
        }

        /** Every frame of a fast scroll over several months and back. */
        fun checkFling(by: Float) {
            startScroll(by)
            repeat(FLING_FRAMES) {
                compose.settle(1)
                // Not a header of which only the last rows are left.
                val shown = months().first { it.bottom > list.top + it.height / 2 }
                val image = compose.pixels()
                assertSharp(shown, image)
                if (shown.top == list.top) assertNoSeam(image, shown.bottom.toInt())
            }
            compose.settle(SCROLL_STEPS)
        }

        // Through the first months, a little at a time.
        var stuck = 0
        repeat(8) {
            scroll(170f)
            val shown = months().first()
            val image = compose.pixels()
            assertSharp(shown, image)
            if (shown.top == list.top) {
                stuck++
                assertNoSeam(image, shown.bottom.toInt())
            }
        }
        assertTrue("$stuck", stuck > 4)

        // Two months meet.
        repeat(MOST_ROWS) { if (months().size < 2) scroll(80f) }
        val (old, next) = months()
        scroll(next.top - old.bottom)
        scroll(old.height / 2)
        val (leaving, coming) = months()
        assertEquals(list.top - old.height / 2, leaving.top, 1f)
        assertEquals(leaving.bottom, coming.top, 1f)
        val met = compose.pixels()
        assertSharp(coming, met)
        assertNoSeam(met, leaving.bottom.toInt())

        scroll(old.height)
        val now = months().first()
        assertEquals(list.top, now.top, 1f)
        val after = compose.pixels()
        assertSharp(now, after)
        assertNoSeam(after, now.bottom.toInt())

        checkFling(FLING)
        checkFling(-FLING)
    }

    /** At the edge of the window, beside the cards, the bar changes only softly down to [end]. */
    private fun assertNoSeam(image: Bitmap, end: Int) = (1 until end).forEach { y ->
        for (shift in listOf(0, 8, 16)) {
            val above = image.at(y - 1f) shr shift and 0xFF
            val here = image.at(y.toFloat()) shr shift and 0xFF
            assertTrue("row $y of $end: $above, $here", abs(above - here) <= 3)
        }
    }

    private fun Bitmap.at(y: Float) = getPixel(EDGE, y.toInt())

    // ------------------------------------------------------------------ the app

    private fun open(settings: String) {
        val app = SyntheticApp(compose.activity)
        app.applySettings(
            QaStart(TopLevelDestination.Activities),
            "use_translucent_bars=on, $settings",
        )
        compose.mainClock.autoAdvance = false
        compose.setContent { SaltboardRoot(app.container, null) }
        compose.settleUntil(SETTLE_STEPS, "the months") {
            months().isNotEmpty() && !compose.showsLoading()
        }
    }

    private fun scroll(by: Float) {
        startScroll(by)
        compose.settle(SCROLL_STEPS)
    }

    private fun startScroll(by: Float) {
        compose.onNode(LIST).performSemanticsAction(SemanticsActions.ScrollBy) {
            val _ = it(0f, by)
        }
    }

    private fun list(): Rect = compose.onNode(LIST).fetchSemanticsNode().wholeBounds

    /** The headers of the months in the window, from the top. */
    private fun months(): List<Rect> =
        compose.onAllNodes(isHeading(), useUnmergedTree = true).fetchSemanticsNodes()
            .filter { node ->
                val name = node.config.getOrNull(SemanticsProperties.ContentDescription)
                node.layoutInfo.isPlaced && MONTH.containsMatchIn(name?.firstOrNull().orEmpty())
            }
            .map { node ->
                // The whole header: TalkBack frames only its text.
                node.wholeBounds.let {
                    it.copy(top = it.top - PADDING, bottom = it.bottom + PADDING)
                }
            }
            .sortedBy { it.top }

    private companion object {
        const val SETTLE_STEPS = 40
        const val SCROLL_STEPS = 12
        const val FLING_FRAMES = 12
        const val FLING = 2_500f
        const val MOST_ROWS = 30
        const val PADDING = 8f

        /** A column in the gutter of the page. */
        const val EDGE = 3
        val LIST = SemanticsMatcher.keyIsDefined(SemanticsProperties.VerticalScrollAxisRange)
        val MONTH = Regex("^[A-Z][a-z]+ 20\\d\\d")
    }
}
