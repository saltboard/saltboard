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
    fun aSwipeToTheNextPageTicksOnceWhenItFirstReachesIt() {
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
    fun fastRepeatedSwipesTickPerPageButNotWithin60ms() {
        start()
        policy.onDragStart()
        // Two pages in consecutive frames (16 ms apart): the second tick is dropped.
        assertEquals(listOf(SaltboardHaptic.PageChange), scroll(0.6f, 1f, 2f, rest = false))
        now += ScrollHapticPolicy.DEBOUNCE_MILLIS
        assertEquals(listOf(SaltboardHaptic.PageChange), scroll(2.5f, 3f))
    }

    @Test
    fun programmaticAndTalkBackScrollingIsSilent() {
        start()
        // No drag: arrows, the date picker or a TalkBack scroll action.
        assertEquals(emptyList<SaltboardHaptic>(), scroll(0.5f, 1f, 2f, 3f))
        // A finished gesture does not make the next programmatic move tick.
        policy.onDragStart()
        assertEquals(listOf(SaltboardHaptic.PageChange), scroll(3.5f, 4f))
        now += 1_000L
        assertEquals(emptyList<SaltboardHaptic>(), scroll(4.5f, 5f))
    }

    @Test
    fun theEdgeTicksOncePerGesture() {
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
        assertEquals(HapticFeedbackType.SegmentTick, SaltboardHaptic.PageChange.type)
        assertEquals(HapticFeedbackType.SegmentFrequentTick, SaltboardHaptic.ScrollEdge.type)
    }

    private companion object {
        const val FRAME_MS = 16L
    }
}
