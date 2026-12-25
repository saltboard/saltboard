// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.ui.art

import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.MotionDurationScale
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.lifecycle.Lifecycle
import io.github.saltboard.core.ui.theme.LookColors
import io.github.saltboard.data.model.ColorStyle
import io.github.saltboard.navigation.SaltboardRoot
import io.github.saltboard.navigation.TabLabelChecks
import io.github.saltboard.qa.SyntheticApp
import io.github.saltboard.testing.settle
import io.github.saltboard.testing.settleUntil
import io.github.saltboard.testing.shows
import io.github.saltboard.testing.showsLoading
import java.util.concurrent.TimeUnit
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowLooper

/**
 * [rememberAnimatorDurationScale] follows the system setting while it is composed (#253) and stops
 * observing it when it leaves the composition. The whole app follows a change made while it is in
 * the background.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = android.app.Application::class)
class AnimatorDurationScaleTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>(SystemMotion)

    /** The speed of every animation, from the setting: what Compose does in a window of its own. */
    private object SystemMotion : MotionDurationScale {
        override val scaleFactor: Float
            get() = Settings.Global.getFloat(
                RuntimeEnvironment.getApplication().contentResolver,
                Settings.Global.ANIMATOR_DURATION_SCALE,
                1f,
            )
    }

    private val resolver get() = compose.activity.contentResolver
    private val uri = Settings.Global.getUriFor(Settings.Global.ANIMATOR_DURATION_SCALE)
    private val seen = mutableListOf<Float>()

    private fun change(scale: Float) {
        Settings.Global.putFloat(resolver, Settings.Global.ANIMATOR_DURATION_SCALE, scale)
        resolver.notifyChange(uri, null)
        compose.waitForIdle()
    }

    @Test
    fun aChangeOfTheSettingReachesTheUiWhileItIsShown() {
        compose.setContent { seen += rememberAnimatorDurationScale() }
        compose.waitForIdle()
        change(0f)
        change(1f)
        assertEquals(listOf(1f, 0f, 1f), seen)
    }

    @Test
    fun theObserverGoesWithTheReader() {
        val before = shadowOf(resolver).getContentObservers(uri).size
        var shown by mutableStateOf(true)
        compose.setContent { if (shown) rememberAnimatorDurationScale() }
        compose.waitForIdle()
        assertEquals(before + 1, shadowOf(resolver).getContentObservers(uri).size)
        shown = false
        compose.waitForIdle()
        assertEquals(before, shadowOf(resolver).getContentObservers(uri).size)
    }

    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    @Config(qualifiers = "en-rUS-w411dp-h914dp-notnight-mdpi")
    fun theAppFollowsAChangeMadeWhileItIsInTheBackground() {
        val app = SyntheticApp(compose.activity)
        app.applySettings(settings = "use_translucent_bars=on")
        compose.mainClock.autoAdvance = false
        compose.setContent { SaltboardRoot(app.container) }
        compose.settleUntil(STEPS, "Today") {
            compose.shows("Steps") && !compose.showsLoading() && has(PREVIOUS_DAY)
        }
        compose.settle(STEPS)

        changeInTheBackground(0f)
        frames(1)
        val first = window()
        compose.settle(STEPS)
        assertTrue("something on Today moves, such as the goal bar", first.contentEquals(window()))
        assertMoves(false)

        changeInTheBackground(1f)
        compose.settle(STEPS)
        assertMoves(true)
    }

    /** Whether the pages and the pill of the tab bar are still on their way a moment after a tap. */
    private fun assertMoves(expected: Boolean) {
        compose.onNode(PREVIOUS_DAY).performClick()
        frames(FEW)
        val early = pages()
        compose.settle(STEPS)
        assertEquals("the pages move", expected, early != pages())

        for (tab in listOf("Me", "Today")) {
            compose.onNode(TabLabelChecks.IS_TAB and hasText(tab)).performClick()
            frames(FEW)
            val pill = pillOn(tab)
            compose.settle(STEPS)
            val rest = pillOn(tab)
            assertTrue("no pill on $tab: ${colours(tab)}", rest > 0)
            assertEquals("the pill moves to $tab, $pill then $rest", expected, pill != rest)
        }
    }

    private fun changeInTheBackground(scale: Float) {
        val scenario = compose.activityRule.scenario
        scenario.moveToState(Lifecycle.State.CREATED)
        Settings.Global.putFloat(resolver, Settings.Global.ANIMATOR_DURATION_SCALE, scale)
        resolver.notifyChange(uri, null)
        ShadowLooper.idleMainLooper()
        scenario.moveToState(Lifecycle.State.RESUMED)
    }

    private fun frames(count: Int) = repeat(count) {
        ShadowLooper.idleMainLooper(FRAME_MILLIS, TimeUnit.MILLISECONDS)
        compose.mainClock.advanceTimeBy(FRAME_MILLIS)
        compose.waitForIdle()
    }

    private fun has(matcher: SemanticsMatcher) =
        compose.onAllNodes(matcher).fetchSemanticsNodes().isNotEmpty()

    /** How far everything that moves sideways is, the pages of the days included. */
    private fun pages(): List<Float> = compose.onAllNodes(
        SemanticsMatcher.keyIsDefined(SemanticsProperties.HorizontalScrollAxisRange),
        useUnmergedTree = true,
    ).fetchSemanticsNodes()
        .map { it.config[SemanticsProperties.HorizontalScrollAxisRange].value() }

    /** How much of [tab] the pill covers, in pixels of its colour. */
    private fun pillOn(tab: String): Int {
        val bounds = compose.onNode(TabLabelChecks.IS_TAB and hasText(tab)).fetchSemanticsNode()
            .boundsInRoot
        val pixels = compose.onRoot().captureToImage().toPixelMap()
        return (bounds.top.toInt() until bounds.bottom.toInt()).sumOf { y ->
            (bounds.left.toInt() until bounds.right.toInt()).count { x -> pixels[x, y].toArgb() == PILL }
        }
    }

    private fun colours(tab: String): String {
        val b = compose.onNode(TabLabelChecks.IS_TAB and hasText(tab)).fetchSemanticsNode()
            .boundsInRoot
        val p = compose.onRoot().captureToImage().toPixelMap()
        return "$b, want %08X: ".format(PILL) + (b.top.toInt() until b.bottom.toInt())
            .flatMap { y -> (b.left.toInt() until b.right.toInt()).map { p[it, y].toArgb() } }
            .groupingBy { "%08X".format(it) }.eachCount().entries.sortedByDescending { it.value }
            .take(6)
    }

    private fun window(): IntArray {
        val image = compose.onRoot().captureToImage()
        return IntArray(image.width * image.height).also { image.readPixels(it) }
    }

    private companion object {
        const val STEPS = 20
        const val FRAME_MILLIS = 16L

        /** Enough for a tap to take effect, too few for a spring to come to rest. */
        const val FEW = 5
        val PREVIOUS_DAY = hasContentDescription("Previous day", substring = true) and
            hasClickAction()
        val PILL = LookColors.of(ColorStyle.Calm, dark = false).scheme.primary.toArgb()
    }
}
