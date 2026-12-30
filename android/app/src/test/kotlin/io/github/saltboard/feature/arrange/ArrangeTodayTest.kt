// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.arrange

import androidx.activity.ComponentActivity
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.input.InputModeManager
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.TouchInjectionScope
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.requestFocus
import io.github.saltboard.core.ui.theme.SaltboardTheme
import io.github.saltboard.data.model.TodayArrangement
import io.github.saltboard.data.model.TodayCard
import io.github.saltboard.testing.LocaleRule
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * The page "Arrange Today" (docs/ux-home.md section 4.1): what TalkBack reads, the four ways to move
 * a row, the switch, and the way back to the default. At mdpi 1 px is 1 dp.
 */
@RunWith(RobolectricTestRunner::class)
@Config(
    sdk = [35],
    application = android.app.Application::class,
    qualifiers = "en-rGB-w411dp-h1200dp-mdpi",
)
class ArrangeTodayTest {
    @get:Rule
    val locales = LocaleRule(phone = "en-GB")

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private var state by mutableStateOf(ArrangeTodayUiState(TodayArrangement.Default))
    private val arrangement: TodayArrangement get() = checkNotNull(state.arrangement)
    private val haptics = mutableListOf<HapticFeedbackType>()
    private lateinit var inputMode: InputModeManager

    private fun edit(change: (TodayArrangement) -> TodayArrangement) {
        state = state.copy(arrangement = change(arrangement))
    }

    private fun show() {
        val actions = ArrangeActions(
            move = { card, to -> edit { it.moved(card, to) } },
            step = { card, by -> edit { it.moved(card, it.order.indexOf(card) + by) } },
            show = { card, shown -> edit { it.withCard(card, shown) } },
            set = { whole -> edit { whole } },
        )
        val recording = object : HapticFeedback {
            override fun performHapticFeedback(hapticFeedbackType: HapticFeedbackType) {
                haptics += hapticFeedbackType
            }
        }
        compose.setContent {
            inputMode = LocalInputModeManager.current
            CompositionLocalProvider(LocalHapticFeedback provides recording) {
                SaltboardTheme(darkTheme = false, dynamicColor = false) {
                    ArrangeTodayContent(state, actions, onBack = {})
                }
            }
        }
        compose.waitForIdle()
    }

    /** The switch of the row whose name TalkBack begins with. */
    private fun row(name: String): SemanticsNodeInteraction =
        compose.onNode(hasContentDescription("$name, ", substring = true) and isToggleable())

    private fun handle(name: String): SemanticsNodeInteraction =
        compose.onNode(hasContentDescription("Move $name") and hasClickAction())

    /** As the keyboard does: in the touch mode the rule sets, no button takes the focus. */
    private fun focusHandle(name: String) {
        compose.runOnIdle { inputMode.requestInputMode(InputMode.Keyboard) }
        handle(name).requestFocus()
    }

    private fun button(text: String): SemanticsNodeInteraction =
        compose.onNode(hasText(text) and hasClickAction())

    private val SemanticsNode.words: String
        get() = config.getOrNull(SemanticsProperties.ContentDescription).orEmpty().single()

    /** Runs the row's TalkBack action [label]; false when it has none. */
    private fun act(name: String, label: String): Boolean {
        val actions = row(name).fetchSemanticsNode().config
            .getOrNull(SemanticsActions.CustomActions).orEmpty()
        val action = actions.firstOrNull { it.label == label } ?: return false
        compose.runOnUiThread { action.action() }
        compose.waitForIdle()
        return true
    }

    @Test
    fun everyRowIsReadOnceWithItsPlace() {
        state = state.copy(withoutData = setOf(TodayCard.Spo2))
        show()
        val rows = compose.onAllNodes(isToggleable()).fetchSemanticsNodes()
            .sortedBy { it.positionInRoot.y }
        assertEquals(
            listOf(
                "Body Battery, 1 of 9",
                "Intensity, 2 of 9",
                "Calories, 3 of 9",
                "Sleep, 4 of 9",
                "Resting heart rate, HRV, Stress, 5 of 9",
                "Heart rate, 6 of 9",
                "Body Battery & stress, 7 of 9",
                "Blood oxygen (SpO2), 8 of 9, No data from your watch yet",
                "New VO2max estimate, 9 of 9, Only on the day of a new estimate",
            ),
            rows.map { it.words },
        )
        listOf("Steps", "Activity of the day").forEach {
            compose.onNode(hasContentDescription("$it, Always at the top")).assertExists()
        }
    }

    @Test
    fun theSwitchHidesACardAndLeavesItsRow() {
        show()
        row("Calories").assertIsOn().performClick()
        assertEquals(setOf(TodayCard.Calories), arrangement.hidden)
        row("Calories").assertIsOff().performClick()
        assertEquals(TodayArrangement.Default, arrangement)
    }

    @Test
    fun theActionsMoveARowByOnePlace() {
        show()
        assertTrue(act("Sleep", "Move up"))
        assertEquals(2, arrangement.order.indexOf(TodayCard.Sleep))
        assertEquals("Sleep, 3 of 9", row("Sleep").fetchSemanticsNode().words)
        assertTrue(act("Sleep", "Move down"))
        assertEquals(TodayArrangement.Default, arrangement)
        // Nothing to promise at the ends.
        assertEquals(false, act("Body Battery", "Move up"))
        assertEquals(false, act("New VO2max estimate", "Move down"))
    }

    /** For a keyboard and Switch Access; the focus is on the handle and goes with the row. */
    @Test
    fun theMenuOfTheHandleMovesTheRowAndTheFocusStaysOnIt() {
        show()
        handle("Sleep").performClick()
        compose.waitForIdle()
        button("Move down").performClick()
        compose.waitForIdle()
        assertEquals(4, arrangement.order.indexOf(TodayCard.Sleep))
        focusHandle("Calories")
        repeat(3) { assertTrue(act("Calories", "Move down")) }
        assertEquals(5, arrangement.order.indexOf(TodayCard.Calories))
        handle("Calories").assertIsFocused()
    }

    /** With the keys alone. The menu is a window of its own, which gets the keys while it is open. */
    @OptIn(ExperimentalTestApi::class)
    @Test
    fun theKeysOpenTheMenuAndMoveTheRow() {
        show()
        focusHandle("Sleep")
        handle("Sleep").performKeyInput { pressKey(Key.Enter) }
        compose.waitForIdle()
        val down = button("Move down")
        // Past "Move up", the first of the two.
        var presses = 0
        while (down.fetchSemanticsNode().config[SemanticsProperties.Focused].not()) {
            down.performKeyInput { pressKey(Key.Tab) }
            compose.waitForIdle()
            assertTrue("the keys do not reach it", ++presses < 4)
        }
        down.performKeyInput { pressKey(Key.Enter) }
        compose.waitForIdle()
        assertEquals(4, arrangement.order.indexOf(TodayCard.Sleep))
        down.assertDoesNotExist()
        handle("Sleep").assertIsFocused()
    }

    @Test
    fun theHandleDragsARowPastTheOthers() {
        show()
        handle("Body Battery").drag(2 * rowPitch() + 10)
        assertEquals(2, arrangement.order.indexOf(TodayCard.BodyBattery))
        assertEquals(
            TodayCard.entries - TodayCard.BodyBattery,
            arrangement.order - TodayCard.BodyBattery,
        )
        assertEquals(
            listOf(
                HapticFeedbackType.GestureThresholdActivate,
                HapticFeedbackType.VirtualKey,
                HapticFeedbackType.VirtualKey,
                HapticFeedbackType.SegmentTick,
            ),
            haptics,
        )
        handle("Body Battery").drag(-2 * rowPitch() - 10)
        assertEquals(TodayArrangement.Default, arrangement)
    }

    @Test
    fun aLongPressLiftsTheRowAndDoesNotTurnItsSwitch() {
        show()
        row("Heart rate").performTouchInput {
            down(center)
            advanceEventTime(LONG_PRESS_MILLIS)
            moveInSteps(-rowPitch() - 10)
            up()
        }
        compose.waitForIdle()
        assertEquals(4, arrangement.order.indexOf(TodayCard.HeartRate))
        assertEquals(emptySet<TodayCard>(), arrangement.hidden)
    }

    /** Less than half of a row: it springs back. */
    @Test
    fun aShortDragChangesNothing() {
        show()
        handle("Sleep").drag(rowPitch() / 3)
        assertEquals(TodayArrangement.Default, arrangement)
    }

    /** Held under the lower edge, the row takes the list with it to its last place. */
    @Test
    @Config(qualifiers = "en-rGB-w411dp-h480dp-mdpi")
    fun theListScrollsUnderARowHeldBeyondItsEdge() {
        show()
        handle("Body Battery").performTouchInput {
            down(center)
            moveInSteps(480f)
            advanceEventTime(5_000)
            up()
        }
        compose.waitForIdle()
        assertEquals(TodayCard.BodyBattery, arrangement.order.last())
    }

    /** A mouse wheel, say, takes the row out of the window: its gesture ends without a callback. */
    @Test
    @Config(qualifiers = "en-rGB-w411dp-h600dp-mdpi")
    fun aRowThatLeavesTheWindowWhileLiftedIsLetGo() {
        show()
        handle("Body Battery").performTouchInput {
            down(center)
            passSlop(1f)
        }
        compose.waitForIdle()
        val list = compose.onNode(hasScrollToIndexAction())
        list.performScrollToIndex(ROWS - 1)
        compose.waitForIdle()
        list.performTouchInput { up() }
        list.performScrollToIndex(0)
        compose.waitForIdle()
        assertEquals(TodayArrangement.Default, arrangement)
        handle("Body Battery").drag(rowPitch() + 10)
        assertEquals(1, arrangement.order.indexOf(TodayCard.BodyBattery))
    }

    @Test
    fun theDefaultComesBackAndCanBeUndone() {
        show()
        button("Restore the default order").assertIsNotEnabled()
        assertTrue(act("Sleep", "Move up"))
        row("Calories").performClick()
        val before = arrangement
        button("Restore the default order").assertIsEnabled().performClick()
        compose.waitForIdle()
        assertEquals(TodayArrangement.Default, arrangement)
        button("Undo").performClick()
        compose.waitForIdle()
        assertEquals(before, arrangement)
    }

    /** From one row to the next, px: the least height of a row and the gap. */
    private fun rowPitch(): Float {
        val rows = compose.onAllNodes(isToggleable()).fetchSemanticsNodes()
            .map { it.positionInRoot.y }.sorted()
        return rows[1] - rows[0]
    }

    /** As a finger, with frames between its moves: the rows change places while it is down. */
    private fun SemanticsNodeInteraction.drag(distance: Float) {
        performTouchInput {
            down(center)
            passSlop(distance)
        }
        repeat(STEPS) {
            performTouchInput { moveBy(Offset(0f, distance / STEPS)) }
            compose.waitForIdle()
        }
        performTouchInput { up() }
        compose.waitForIdle()
    }

    private fun TouchInjectionScope.passSlop(distance: Float) {
        val slop = if (distance < 0) -viewConfiguration.touchSlop else viewConfiguration.touchSlop
        moveBy(Offset(0f, slop))
    }

    private fun TouchInjectionScope.moveInSteps(distance: Float) {
        passSlop(distance)
        repeat(STEPS) { moveBy(Offset(0f, distance / STEPS)) }
    }

    private companion object {
        const val STEPS = 40

        /** The hint, the two fixed rows, the cards and the button. */
        val ROWS = 3 + TodayCard.entries.size + 1
        const val LONG_PRESS_MILLIS = 700L
    }
}
