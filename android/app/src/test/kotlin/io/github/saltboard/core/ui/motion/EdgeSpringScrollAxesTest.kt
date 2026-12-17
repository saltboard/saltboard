// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.ui.motion

import androidx.compose.material3.MotionScheme
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.unit.Velocity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.StandardTestDispatcher
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * What [EdgeSpring], a nested scroll connection around a pager or row, takes from the scrolling
 * inside it: only horizontal drags of its own surface past an end (and their way back), never a
 * vertical delta or velocity and never the scroll of a child it did not see dragged. A vertical
 * list on a pager's page keeps every up-or-down swipe, also while the pager is stretched (#147).
 */
class EdgeSpringScrollAxesTest {
    // Never advanced: a spring-back is started but does not run, so the stretch stays put.
    private val scope = CoroutineScope(StandardTestDispatcher())
    private val spring = EdgeSpring(
        scope = scope,
        spec = MotionScheme.expressive().fastSpatialSpec(),
        reduceMotion = false,
    ).also { it.width = WIDTH }
    private val user = NestedScrollSource.UserInput

    @After
    fun tearDown() = scope.cancel()

    private fun stretchPastTheStart() {
        spring.onDragStart()
        spring.onPostScroll(Offset.Zero, Offset(PULL, 0f), user)
        assertTrue("the pull did not stretch", spring.stretch > 0f)
    }

    @Test
    fun atRestNothingIsTakenBeforeTheScrollable() {
        spring.onDragStart()
        for (delta in listOf(Offset(-PULL, 0f), Offset(PULL, 0f), Offset(0f, -PULL))) {
            assertEquals("$delta", Offset.Zero, spring.onPreScroll(delta, user))
        }
    }

    @Test
    fun aStretchedSurfaceNeverTakesAVerticalDelta() {
        stretchPastTheStart()
        val stretch = spring.stretch
        val up = Offset(0f, -PULL)
        assertEquals(Offset.Zero, spring.onPreScroll(up, user))
        assertEquals(Offset.Zero, spring.onPostScroll(Offset.Zero, up, user))
        assertEquals(stretch, spring.stretch, 0f)
        // A diagonal delta: only its horizontal part, back into the content, relaxes the stretch.
        val diagonal = spring.onPreScroll(Offset(-1f, -PULL), user)
        assertEquals(Offset(-1f, 0f), diagonal)
        assertTrue("the drag back did not relax the stretch", spring.stretch < stretch)
        val fling = runBlocking { spring.onPreFling(Velocity(0f, -VELOCITY)) }
        assertEquals(Velocity.Zero, fling)
    }

    @Test
    fun aVerticalDragNeverStretches() {
        spring.onDragStart()
        assertEquals(Offset.Zero, spring.onPostScroll(Offset.Zero, Offset(0f, -PULL), user))
        assertEquals(0f, spring.stretch, 0f)
    }

    @Test
    fun aChildScrollWithoutADragOfTheSurfaceNeverStretches() {
        // A horizontal scrollable on a page at the pager's end: the pager saw no drag of its own.
        val left = Offset(PULL, 0f)
        assertEquals(Offset.Zero, spring.onPostScroll(Offset.Zero, left, user))
        // Nor does a fling or a programmatic scroll past the end.
        spring.onDragStart()
        spring.onDragEnd()
        val sideEffect = NestedScrollSource.SideEffect
        assertEquals(Offset.Zero, spring.onPostScroll(Offset.Zero, left, sideEffect))
        assertEquals(0f, spring.stretch, 0f)
    }

    private companion object {
        const val WIDTH = 400f
        const val PULL = 40f
        const val VELOCITY = 3_000f
    }
}
