// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.ui.haptics

import android.os.SystemClock
import androidx.compose.foundation.interaction.DragInteraction
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.remember
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.platform.LocalHapticFeedback
import kotlin.math.abs

/**
 * Haptics of one horizontally scrolling surface (a pager or a row), driven by [ScrollHapticPolicy].
 *
 * As a [NestedScrollConnection] put on the scrollable's modifier (outside it, e.g.
 * `Modifier.edgeSpring(spring, haptics)`), it sees what a user drag leaves unconsumed at an end,
 * before the edge stretch takes it, and plays [SaltboardHaptic.ScrollEdge] once per gesture.
 * Pagers also report their position through [onPosition].
 */
@Stable
class ScrollHaptics internal constructor(
    private val policy: ScrollHapticPolicy,
    private val feedback: HapticFeedback,
) : NestedScrollConnection {
    internal fun onDragStart() = policy.onDragStart()

    /** The app moves the pages itself: silent, whatever moved them before. */
    internal fun onProgrammaticMove() = policy.onProgrammaticMove()

    /** The pager's position is now [position] pages, [scrolling] or not. */
    fun onPosition(position: Float, scrolling: Boolean) {
        policy.onPosition(position, scrolling, SystemClock.uptimeMillis())?.let(feedback::perform)
    }

    override fun onPostScroll(
        consumed: Offset,
        available: Offset,
        source: NestedScrollSource,
    ): Offset {
        if (source == NestedScrollSource.UserInput && abs(available.x) > EDGE_SLOP_PX) {
            policy.onEdgePull()?.let(feedback::perform)
        }
        return Offset.Zero
    }

    private companion object {
        /** Unconsumed drag (px) below this is float rounding, not a pull at an end. */
        const val EDGE_SLOP_PX = 0.5f
    }
}

/**
 * [ScrollHaptics] for the scrollable whose drags show in [interactionSource] (its state's
 * `interactionSource`): only a drag starts a gesture, so programmatic scrolling and accessibility
 * scroll actions stay silent. A TalkBack two-finger swipe reaches the app as a drag and plays as
 * one (android/docs/design.md §8, #160).
 */
@Composable
fun rememberScrollHaptics(interactionSource: InteractionSource): ScrollHaptics {
    val feedback = LocalHapticFeedback.current
    val haptics = remember(interactionSource, feedback) {
        ScrollHaptics(ScrollHapticPolicy(), feedback)
    }
    LaunchedEffect(haptics) {
        interactionSource.interactions.collect {
            if (it is DragInteraction.Start) haptics.onDragStart()
        }
    }
    return haptics
}
