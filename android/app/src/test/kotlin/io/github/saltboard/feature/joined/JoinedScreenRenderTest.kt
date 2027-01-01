// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.joined

import androidx.activity.ComponentActivity
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.unit.Density
import io.github.saltboard.R
import io.github.saltboard.core.ui.session.PAGE_PART_TAG
import io.github.saltboard.core.ui.theme.SaltboardLook
import io.github.saltboard.core.ui.theme.SaltboardSizes
import io.github.saltboard.core.ui.theme.SaltboardSpacing
import io.github.saltboard.core.ui.theme.SaltboardTheme
import io.github.saltboard.core.units.UnitSystem
import io.github.saltboard.data.repository.JoinedSession
import io.github.saltboard.data.repository.SessionLoad
import io.github.saltboard.feature.joined.JoinedTestSessions.first
import io.github.saltboard.feature.joined.JoinedTestSessions.listed
import io.github.saltboard.feature.joined.JoinedTestSessions.second
import io.github.saltboard.testing.LocaleRule
import io.github.saltboard.testing.wholeBounds
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The joined view as it is used and as TalkBack reads it. Made-up sessions. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(
    sdk = [35],
    qualifiers = "en-rUS-w411dp-h914dp-mdpi",
    application = android.app.Application::class,
)
class JoinedScreenRenderTest {
    @get:Rule
    val locales = LocaleRule(phone = "en-US")

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val taps = mutableListOf<String>()

    /** The date stands on a line of its own, also in languages with lower-case days. */
    @Test
    fun theDateLineStartsWithACapital() {
        locales.usePhone("pl-PL")
        show()
        val title = read("Lagoon Bay Wakesurf, ")
        assertTrue(title, "Środa, 5 marca" in title)
    }

    @Test
    fun offlineTheAttributionLineSaysSo() {
        show(offline = true)
        compose.onNodeWithText("Offline", substring = true, useUnmergedTree = true).assertExists()
        compose.onNodeWithText("Data from Garmin", substring = true, useUnmergedTree = true)
            .assertExists()
    }

    private fun show(
        second: SessionLoad = JoinedTestSessions.second,
        fontScale: Float = 1f,
        offline: Boolean = false,
        look: SaltboardLook = SaltboardLook.TranslucentBars,
    ) {
        val sessions = listOf(
            JoinedSession(first, listed(first.activity), 1L),
            JoinedSession(second, listed(JoinedTestSessions.second.activity), 2L),
        )
        val state = JoinedUiState(joinedUi(sessions, UnitSystem.Metric), offline = offline)
        compose.setContent {
            val density = Density(LocalDensity.current.density, fontScale)
            CompositionLocalProvider(LocalDensity provides density) {
                SaltboardTheme(dynamicColor = false, look = look) {
                    JoinedScreenContent(
                        state,
                        JoinedActions(
                            onOpenActivity = { taps += "open $it" },
                            onShare = { taps += "share" },
                            onSeparate = { taps += "separate" },
                            onRetry = { taps += "retry" },
                        ),
                    )
                }
            }
        }
    }

    /** The content description that starts with [start]: one TalkBack stop. */
    private fun read(start: String): String = compose
        .onAllNodes(hasContentDescription(start, substring = true))
        .fetchSemanticsNodes()
        .mapNotNull { it.config.getOrNull(SemanticsProperties.ContentDescription)?.first() }
        .single { it.startsWith(start) }

    @Test
    fun theNumbersAreOneStopWithThePartOfEachMaximum() {
        show()
        val whole = read("Whole, ")
        assertTrue(whole, whole.startsWith("Whole, 17 waves, "))
        assertTrue(whole, "Fastest wave, 22.3 kilometers per hour, in part 2" in whole)
        assertTrue(whole, "in part 1" in whole)
        assertFalse("symbols: $whole", "km/h" in whole)
    }

    /** The label, the number and the part have the comma of the language between them. */
    @Test
    @Config(qualifiers = "b+zh+Hans+CN-w411dp-h914dp-mdpi")
    fun theNumbersAreJoinedAsChineseDoesIt() {
        locales.usePhone("zh-Hans-CN")
        show()
        val whole = read("全部，")
        val label = compose.activity.getString(R.string.joined_fastest_wave)
        val part = compose.activity.getString(R.string.joined_in_part, "2")
        assertTrue(whole, "$label，" in whole)
        assertTrue(whole, "，$part" in whole)
        assertFalse("a space before the part: $whole", " $part" in whole)
    }

    @Test
    fun theTableReadsARowAtATime() {
        show()
        val row = read("Fastest wave, Part 1: ")
        assertTrue(row, "Part 2: 22.3 kilometers per hour" in row)
        assertTrue(row, "Whole: 22.3 kilometers per hour" in row)
    }

    @Test
    fun mapAndChartHaveAText() {
        show()
        assertEquals("Map with the tracks of 2 parts", read("Map with"))
        val chart = read("Heart rate of 2 parts")
        assertTrue(chart, "152 beats per minute" in chart)
        assertTrue(chart, "gap for each break" in chart)
    }

    /** One choice changes the numbers and the map, and leads to that part's own detail. */
    @Test
    fun aPartCanBeChosenAndOpened() {
        show()
        compose.onAllNodes(hasText("Part 2") and hasClickAction()).onFirst().performClick()
        assertTrue(read("Part 2, ").isNotEmpty())
        assertEquals("Map with the track of part 2", read("Map with"))
        compose.onNodeWithText("Details of part 2").performScrollTo().performClick()
        assertEquals(listOf("open 2"), taps)
    }

    @Test
    fun theStuckPartsHaveRoomInTheTranslucentBar() = checkRoom(SaltboardLook.TranslucentBars)

    @Test
    fun theStuckPartsHaveRoomUnderTheStandardBar() = checkRoom(SaltboardLook.Expressive)

    /** As far from the cards as these from each other, and 8 dp from the top bar while stuck. */
    private fun checkRoom(look: SaltboardLook) {
        show(look = look)
        val part = hasText("Part 2") and hasClickAction()
        fun button() = compose.onAllNodes(part).onFirst().fetchSemanticsNode().wholeBounds
        fun pagePart(key: String) = compose.onNodeWithTag(PAGE_PART_TAG + key, true)
            .fetchSemanticsNode().wholeBounds

        val rest = button()
        val gap = SaltboardSpacing.cardGap.value
        assertEquals("above", gap, rest.top - pagePart("numbers").bottom, 1f)
        assertEquals("below", gap, pagePart("map").top - rest.bottom, 1f)
        assertEquals("touch target", SaltboardSizes.minTouchTarget.value, rest.height, 1f)

        val room = SaltboardSpacing.xs.value
        assertEquals("the strip", rest.height + 2 * room, pagePart("chips").height, 1f)
        val source = hasText("Data from Garmin", substring = true) and hasClickAction()
        val barBottom = compose.onNode(source).fetchSemanticsNode().wholeBounds.top -
            SaltboardSpacing.xxs.value
        compose.onNode(SemanticsMatcher.keyIsDefined(SemanticsProperties.VerticalScrollAxisRange))
            .performSemanticsAction(SemanticsActions.ScrollBy) { val _ = it(0f, rest.top) }
        compose.waitForIdle()
        assertEquals("stuck", barBottom + room, button().top, 1f)
    }

    @Test
    fun shareAndSeparateAreInReach() {
        show()
        compose.onAllNodes(hasText("Share", substring = true) and hasClickAction()).onFirst()
            .performClick()
        compose.onNodeWithContentDescription("More options").performClick()
        compose.onNodeWithText("Join with…").assertDoesNotExist()
        compose.onNodeWithText("Separate sessions").performClick()
        assertEquals(listOf("share", "separate"), taps)
    }

    @Test
    fun aMissingPartIsNamedAndTheOtherOneShown() {
        show(second = SessionLoad.Missing())
        compose.onNodeWithText(
            "Part 2 isn't completely on this phone yet",
            substring = true,
        ).assertExists()
        compose.onNodeWithText("Retry").performScrollTo().performClick()
        assertEquals(listOf("retry"), taps)
        val row = read("Fastest wave, Part 1: ")
        assertTrue(row, row.endsWith("Part 2: no value, Whole: no value"))
    }

    /** At 200 % each number has a line of its own; the texts and actions are the same. */
    @Test
    fun aLargeFontKeepsEverything() {
        show(fontScale = 2f)
        assertTrue(read("Fastest wave, Part 1: ").isNotEmpty())
        compose.onNodeWithText("From start to finish", substring = true, useUnmergedTree = true)
            .assertExists()
    }

    @Test
    fun theTableStacksWhereItsColumnsDoNotFit() {
        assertTrue(tableFits(411f, parts = 3))
        assertFalse(tableFits(411f, parts = 4))
        assertTrue(tableFits(360f, parts = 2))
        assertFalse(tableFits(205f, parts = 2))
    }
}
