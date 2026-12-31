// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.ui.haptics

import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** When pagers and scrolling rows play haptics (android/docs/design.md §8). */
class ScrollHapticPolicyTest {
    private val policy = ScrollHapticPolicy()
    private var now = 1_000L

    /** Feeds [positions] (pages) 16 ms apart while scrolling, then rests; returns the haptics. */
    private fun scroll(vararg positions: Float, rest: Boolean = true): List<SaltboardHaptic> {
        val played = positions.toList().mapNotNull {
            now += FRAME_MS
            policy.onPosition(it, scrolling = true, nowMillis = now)
        }
        if (!rest) return played
        now += FRAME_MS
        return played + listOfNotNull(policy.onPosition(positions.last(), false, now))
    }

    private fun start(page: Float = 0f) {
        policy.onPosition(page, scrolling = false, nowMillis = now)
    }

    @Test
    fun aSwipeToTheNextPagePlaysOnceWhenItFirstReachesIt() {
        start()
        policy.onDragStart()
        // Drag, release, settle with an overshoot past page 1 and back onto it.
        val played = scroll(0.2f, 0.5f, 0.8f, 0.97f, 1.02f, 1.03f, 1.01f, 0.999f, 1f)
        assertEquals(listOf(SaltboardHaptic.PageChange), played)
    }

    @Test
    fun aSwipeThatSnapsBackIsSilent() {
        start(page = 3f)
        policy.onDragStart()
        assertEquals(emptyList<SaltboardHaptic>(), scroll(3.2f, 3.4f, 3.1f, 2.98f, 3f))
    }

    @Test
    fun fastRepeatedSwipesPlayPerPageButNotWithin60ms() {
        start()
        policy.onDragStart()
        // Two pages in consecutive frames (16 ms apart): the second feedback is dropped.
        assertEquals(listOf(SaltboardHaptic.PageChange), scroll(0.6f, 1f, 2f, rest = false))
        now += ScrollHapticPolicy.DEBOUNCE_MILLIS
        assertEquals(listOf(SaltboardHaptic.PageChange), scroll(2.5f, 3f))
    }

    @Test
    fun programmaticAndAccessibilityScrollActionsAreSilent() {
        start()
        // No drag: arrows, the date picker or an accessibility scroll action (#160).
        assertEquals(emptyList<SaltboardHaptic>(), scroll(0.5f, 1f, 2f, 3f))
        // A finished gesture does not make the next programmatic move play feedback.
        policy.onDragStart()
        assertEquals(listOf(SaltboardHaptic.PageChange), scroll(3.5f, 4f))
        now += 1_000L
        assertEquals(emptyList<SaltboardHaptic>(), scroll(4.5f, 5f))
    }

    /**
     * An arrow tapped while a swipe settles: the tap has clicked, the pages it turns are silent.
     */
    @Test
    fun aProgrammaticMoveEndsTheSwipesGesture() {
        start()
        policy.onDragStart()
        assertEquals(emptyList<SaltboardHaptic>(), scroll(0.4f, 0.7f, rest = false))
        policy.onProgrammaticMove()
        assertEquals(emptyList<SaltboardHaptic>(), scroll(1f, 2f))
    }

    @Test
    fun theEdgePlaysOncePerGesture() {
        start()
        policy.onDragStart()
        assertEquals(SaltboardHaptic.ScrollEdge, policy.onEdgePull())
        assertNull(policy.onEdgePull())
        assertNull(policy.onEdgePull())
        policy.onDragStart()
        assertEquals(SaltboardHaptic.ScrollEdge, policy.onEdgePull())
    }

    @Test
    fun theEdgeIsSilentWithoutAUserDrag() {
        start()
        assertNull(policy.onEdgePull())
    }

    @Test
    fun reachedPageIsTheWholePageClosestToTheNewPosition() {
        assertEquals(1, ScrollHapticPolicy.reachedPage(0.8f, 1.1f))
        assertEquals(3, ScrollHapticPolicy.reachedPage(0.5f, 3.4f))
        assertEquals(2, ScrollHapticPolicy.reachedPage(3.5f, 1.6f))
        assertEquals(1, ScrollHapticPolicy.reachedPage(0.9f, 0.9996f))
        assertNull(ScrollHapticPolicy.reachedPage(0.2f, 0.7f))
        assertNull(ScrollHapticPolicy.reachedPage(1.7f, 1.2f))
    }

    @Test
    fun eventsMapToTheDesignedFeedback() {
        assertEquals(HapticFeedbackType.VirtualKey, SaltboardHaptic.PageChange.type)
        assertEquals(HapticFeedbackType.Reject, SaltboardHaptic.ScrollEdge.type)
        // The tab bar drag: a full click per tab, a step above the release tick (#115).
        assertEquals(HapticFeedbackType.VirtualKey, SaltboardHaptic.TabCrossing.type)
        assertEquals(HapticFeedbackType.SegmentTick, SaltboardHaptic.TabRelease.type)
        // A tap that opens a day feels as the swipe to it (#375).
        assertEquals(SaltboardHaptic.PageChange.type, SaltboardHaptic.Open.type)
        assertEquals(HapticFeedbackType.SegmentTick, SaltboardHaptic.Choice.type)
        assertEquals(HapticFeedbackType.ToggleOn, SaltboardHaptic.SwitchOn.type)
        assertEquals(HapticFeedbackType.ToggleOff, SaltboardHaptic.SwitchOff.type)
    }

    private companion object {
        const val FRAME_MS = 16L
    }
}
