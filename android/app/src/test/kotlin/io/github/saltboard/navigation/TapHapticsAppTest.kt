// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.navigation

import androidx.activity.ComponentActivity
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.performClick
import io.github.saltboard.qa.QaStart
import io.github.saltboard.qa.SyntheticApp
import io.github.saltboard.testing.LocaleRule
import io.github.saltboard.testing.RecordingHaptics
import io.github.saltboard.testing.settle
import io.github.saltboard.testing.settleUntil
import io.github.saltboard.testing.showsLoading
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * What a tap feels like in the whole app (android/docs/design.md §8): exactly one feedback, a click
 * where it leads elsewhere and a tick where it changes a choice, whatever was tapped, and none
 * where it does neither. The window is tall, so every card and row is composed.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(
    sdk = [35],
    application = android.app.Application::class,
    qualifiers = "en-rUS-w411dp-h2400dp-mdpi",
)
class TapHapticsAppTest {
    @get:Rule
    val locales = LocaleRule()

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val haptics = RecordingHaptics()

    @Test
    fun cardsAndBackClickOnce() {
        open(QaStart())
        for (card in listOf("Steps, ", "Body Battery, ", "Calories so far, ")) {
            tap(card, reads(card), CLICK)
            tap("back from $card", reads("Back"), CLICK)
        }
        tap("Steps", reads("Steps, "), CLICK)
        compose.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }
        compose.settle(STEPS)
        assertEquals("the system's back", SILENT, haptics.take())
    }

    @Test
    fun theDayClicksOnlyWhenItChanges() {
        open(QaStart())
        tap("the arrow", reads("Previous day"), CLICK)
        tap("Today again", tab("Today"), CLICK)
        tap("Today once more", tab("Today"), SILENT)
        tap("the picker", reads("Today, "), SILENT)
        tap("its day as it was", hasText("OK"), SILENT)
    }

    @Test
    fun tabsRowsAndFiltersAnswerOnce() {
        open(QaStart())
        tap("another tab", tab("Activities"), CLICK)
        tap("every sport, as it is", reads("All, "), SILENT)
        val sport = SemanticsMatcher.keyIsDefined(SemanticsProperties.Selected) and
            hasContentDescription("minutes", substring = true) and !reads("All, ")
        tap("a sport", sport, TICK)
        tap("the same sport", sport, TICK)
        val row = SemanticsMatcher("a row of the list") { node ->
            node.config.getOrNull(SemanticsProperties.Role) == Role.Button &&
                node.config.getOrNull(SemanticsProperties.ContentDescription).orEmpty()
                    .any { ROW.containsMatchIn(it) }
        }
        tap("a row", row, CLICK)
    }

    @Test
    fun theSettingsAnswerByWhatARowDoes() {
        open(QaStart(TopLevelDestination.Me))
        tap("the gear", reads("Settings"), CLICK)
        tap("a link", hasText("Create a key"), CLICK)
        assertNotNull("no browser", shadowOf(compose.activity).nextStartedActivity)
        val switch = hasText("Use wallpaper colors")
        val first = tapped("a switch", switch).single()
        val second = tapped("the switch again", switch).single()
        assertEquals(
            setOf(HapticFeedbackType.ToggleOn, HapticFeedbackType.ToggleOff),
            setOf(first, second),
        )
        tap("a dialog", hasText("Replace key"), SILENT)
    }

    @Test
    fun theTabsOfTheStandardBarAnswerTheSame() {
        open(QaStart(), "use_translucent_bars=off")
        tap("another tab", tab("Activities"), CLICK)
        tap("the same tab", tab("Activities"), SILENT)
        tap("Today again", tab("Today"), CLICK)
    }

    private fun open(start: QaStart, settings: String = "") {
        val app = SyntheticApp(compose.activity)
        app.applySettings(start, settings)
        compose.mainClock.autoAdvance = false
        compose.setContent {
            CompositionLocalProvider(LocalHapticFeedback provides haptics) {
                SaltboardRoot(app.container)
            }
        }
        compose.settle(STEPS)
    }

    private fun tap(what: String, node: SemanticsMatcher, feels: List<HapticFeedbackType>) =
        assertEquals(what, feels, tapped(what, node))

    /** Taps the first [node] that takes a tap, once all is loaded, and returns what it plays. */
    private fun tapped(what: String, node: SemanticsMatcher): List<HapticFeedbackType> {
        val target = node and hasClickAction()
        compose.settleUntil(STEPS, what) {
            !compose.showsLoading() &&
                compose.onAllNodes(target).fetchSemanticsNodes().isNotEmpty()
        }
        assertEquals("before $what", SILENT, haptics.take())
        compose.onAllNodes(target).onFirst().performClick()
        compose.settle(STEPS)
        return haptics.take()
    }

    private fun reads(words: String) = SemanticsMatcher("begins with $words") { node ->
        node.config.getOrNull(SemanticsProperties.ContentDescription).orEmpty()
            .any { it.startsWith(words) }
    }

    private fun tab(label: String) =
        SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Tab) and hasText(label)

    private companion object {
        const val STEPS = 20
        val CLICK = listOf(HapticFeedbackType.VirtualKey)
        val TICK = listOf(HapticFeedbackType.SegmentTick)
        val SILENT = emptyList<HapticFeedbackType>()

        /** What only a row of the list reads: a distance or a time in words. */
        val ROW = Regex("""\b(?:kilometers|miles|minutes)\b""")
    }
}
