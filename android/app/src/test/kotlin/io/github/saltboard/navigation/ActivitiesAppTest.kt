// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.navigation

import androidx.activity.ComponentActivity
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import io.github.saltboard.feature.activities.ActivityFilter
import io.github.saltboard.feature.activities.ActivityFilterMemory
import io.github.saltboard.qa.QaDataSet
import io.github.saltboard.qa.QaScroll
import io.github.saltboard.qa.QaScroller
import io.github.saltboard.qa.QaStart
import io.github.saltboard.qa.SyntheticApp
import io.github.saltboard.testing.LocaleRule
import io.github.saltboard.testing.assertNoProblems
import io.github.saltboard.testing.settle
import io.github.saltboard.testing.settleUntil
import io.github.saltboard.testing.shows
import io.github.saltboard.testing.showsLoading
import io.github.saltboard.testing.textProblems
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * The activity list in the whole app: what a sport's chip shows and where the list starts then, the
 * lists that "Not recently" on Me and "+1 more" on Today lead to and the way back to the same
 * place, and a name with an emoji in the list and in the detail.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(
    sdk = [35],
    application = android.app.Application::class,
    qualifiers = "en-rUS-w411dp-h891dp-mdpi",
)
class ActivitiesAppTest {
    @get:Rule
    val locales = LocaleRule()

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    /** The process remembers the filter of the tab. */
    @After
    fun tearDown() {
        ActivityFilterMemory.last = ActivityFilter()
    }

    @Test
    fun aChipShowsItsSportFromTheTopAndTheShownOneEverySport() {
        open(QaDataSet.EverySport, TopLevelDestination.Activities)
        waitForRows("every sport") { rows -> rows.any { !it.startsWith(SWIM) } }
        val swim = compose.onNode(reads("Swim, ") and IS_CHIP)
        swim.assertIsNotSelected()

        scrollDown()
        tapUnseen(swim)
        waitForRows("only swims") { rows -> rows.all { it.startsWith(SWIM) } }
        assertEquals("the list of one sport starts at its top", 0f, scrolled(), 0f)
        swim.assertIsSelected()
        swim.assertIsDisplayed()

        scrollDown()
        tapUnseen(swim)
        waitForRows("every sport again") { rows -> rows.any { !it.startsWith(SWIM) } }
        assertEquals("the whole list starts at its top", 0f, scrolled(), 0f)
        swim.assertIsNotSelected()
        compose.onNode(reads("All, ") and IS_CHIP).assertIsDisplayed()
    }

    @Test
    fun notRecentlyLeadsToTheListOfTheSportAndBack() {
        val app = open(QaDataSet.PastSports, TopLevelDestination.Me) {
            runBlocking { container.repository.cachedOnly { container.activityIndex.sync() } }
        }
        compose.settleUntil(STEPS, "Me") { compose.shows("VO2max, running") }
        QaScroller(compose, compose::settle).scrollTo(QaScroll.parse("not-recently"))
        val place = scrolled()
        assertTrue("$place", place > 0f)
        compose.onNode(reads("Bike, Last: ") and hasClickAction()).performClick()
        waitForRows("only rides") { rows -> rows.all { it.startsWith("Road ride") } }
        back()
        compose.onNode(reads("Bike, Last: ") and hasClickAction()).assertIsDisplayed()
        assertEquals("Me is where it was", place, scrolled(), 0f)
    }

    @Test
    fun moreOfTheDayLeadsToTheListOfThatDayAndBack() {
        open(QaDataSet.TwoWakesurfSessions, TopLevelDestination.Today)
        val more = hasText("+1 more") and hasClickAction()
        compose.settleUntil(STEPS, "+1 more") {
            compose.onAllNodes(more).fetchSemanticsNodes().isNotEmpty() && !compose.showsLoading()
        }
        drag(-SHORT_DRAG_DP)
        val place = scrolled()
        assertTrue("$place", place > 0f)
        compose.onNode(more).performClick()
        waitForRows("both sessions and nothing else") { rows ->
            rows.size == 2 && rows.all { it.startsWith("Wakesurf") }
        }
        back()
        compose.onNode(more).assertIsDisplayed()
        assertEquals("Today is where it was", place, scrolled(), 0f)
    }

    /** The name is drawn whole and with the emoji in its colours, not as an empty box. */
    @Test
    fun aNameWithAnEmojiIsWholeInTheListAndInTheDetail() {
        val app = open(QaDataSet.LongActivity, TopLevelDestination.Activities)
        val name = checkNotNull(app.account.activities.first().name)
        assertTrue(name, SUNRISE in name)
        waitForRows("the walk") { rows -> rows.first().startsWith(name) }
        assertDrawnWhole(name)
        compose.onNode(reads(name) and hasClickAction()).performClick()
        compose.settleUntil(STEPS, "the detail") {
            compose.shows(name) && compose.shows("Whole walk", substring = true)
        }
        compose.settle(STEPS)
        assertDrawnWhole(name)
    }

    private fun assertDrawnWhole(name: String) {
        val text = compose.onNode(hasText(name), useUnmergedTree = true)
        assertNoProblems(text.fetchSemanticsNode().textProblems("en"))
        val pixels = text.captureToImage().toPixelMap()
        val orange = (0 until pixels.height).sumOf { y ->
            (0 until pixels.width).count { x ->
                pixels[x, y].let { it.red > 0.8f && it.blue < 0.4f }
            }
        }
        assertTrue("$orange orange pixels", orange > EMOJI_PIXELS)
    }

    // ------------------------------------------------------------------ the app

    private fun open(
        dataSet: QaDataSet,
        tab: TopLevelDestination,
        prepare: SyntheticApp.() -> Unit = {},
    ): SyntheticApp {
        val app = SyntheticApp(compose.activity, dataSet)
        app.applySettings(QaStart(tab))
        app.prepare()
        compose.mainClock.autoAdvance = false
        compose.setContent { SaltboardRoot(app.container) }
        return app
    }

    private fun waitForRows(what: String, hold: (List<String>) -> Boolean) {
        var seen = emptyList<String>()
        val wait = runCatching {
            compose.settleUntil(STEPS, what) {
                seen = rows()
                seen.isNotEmpty() && hold(seen)
            }
        }
        if (wait.isFailure) throw AssertionError("not $what: $seen", wait.exceptionOrNull())
        compose.settle(STEPS)
    }

    /** What TalkBack reads for each row of the list on the screen. */
    private fun rows(): List<String> = compose.onAllNodes(
        SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Button),
    ).fetchSemanticsNodes()
        .mapNotNull { it.config.getOrNull(SemanticsProperties.ContentDescription)?.singleOrNull() }
        .filter { ROW.containsMatchIn(it) }

    /** A tap that does not scroll the chip into view first, as a keyboard's or TalkBack's. */
    private fun tapUnseen(chip: SemanticsNodeInteraction) {
        chip.performSemanticsAction(SemanticsActions.OnClick)
    }

    private fun scrollDown() {
        drag(-LONG_DRAG_DP)
        assertTrue("the list does not scroll", scrolled() > 0f)
    }

    /** Moves the finger by [distance] from the lower part of the window and holds it. */
    private fun drag(distance: Float) {
        compose.onRoot().performTouchInput {
            down(Offset(centerX, height * 0.7f))
            repeat(DRAG_FRAMES) { moveBy(Offset(0f, distance / DRAG_FRAMES)) }
            repeat(HOLD_FRAMES) { moveBy(Offset.Zero) }
            up()
        }
        compose.settle(STEPS)
    }

    /** How far the shown page is scrolled; the days beside it are at their top. */
    private fun scrolled(): Float = compose.onAllNodes(
        SemanticsMatcher.keyIsDefined(SemanticsProperties.VerticalScrollAxisRange),
    ).fetchSemanticsNodes()
        .maxOf { it.config[SemanticsProperties.VerticalScrollAxisRange].value() }

    private fun back() {
        compose.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }
        compose.settle(STEPS)
    }

    private fun reads(words: String) = SemanticsMatcher("begins with $words") { node ->
        node.config.getOrNull(SemanticsProperties.ContentDescription).orEmpty()
            .any { it.startsWith(words) }
    }

    private companion object {
        const val STEPS = 20
        const val DRAG_FRAMES = 20
        const val HOLD_FRAMES = 5
        const val LONG_DRAG_DP = 300f
        const val SHORT_DRAG_DP = 80f

        /** What the rows of the swims begin with. */
        const val SWIM = "Pool swim"
        const val SUNRISE = "\uD83C\uDF05"

        /** A good part of an emoji as high as the text of a row. */
        const val EMOJI_PIXELS = 20
        val IS_CHIP = SemanticsMatcher.keyIsDefined(SemanticsProperties.Selected)

        /** What only a row of the list reads: a time in words. */
        val ROW = Regex("""\b(?:hours?|minutes?)\b""")
    }
}
