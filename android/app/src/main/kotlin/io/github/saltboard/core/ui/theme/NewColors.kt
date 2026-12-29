// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.ui.theme

import android.view.View
import android.view.ViewTreeObserver
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.snap
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MotionScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.platform.LocalView

/*
 * New colours reach the whole window in one frame (android/docs/design.md §2.4). List items, tabs
 * and other components of Material fade from colour to colour with the effects springs of the motion
 * scheme. That is meant for selecting, but a component cannot tell a new selection from a new colour
 * scheme, so the theme does it for all of them:
 *
 * 1. While new colours arrive, the effects springs are snaps ([ArrivingColors]). Position, size and
 *    shape keep their springs, so a switch still moves.
 * 2. A snap is an animation, too, and starts only after the composition that asks for it: a value of
 *    its own (`animateColorAsState`) arrives one frame later, a value of a transition (the colours of
 *    a list item) two. Those frames would show new colours next to old ones, so they are not drawn
 *    ([HeldFrames]).
 */

/**
 * The expressive motion scheme, whose colours and opacities jump in the composition that brings a
 * new [scheme], a scheme that is another object. The first scheme does not arrive, it is there.
 */
@Composable
internal fun rememberMotionFor(scheme: ColorScheme): MotionScheme {
    val view = LocalView.current
    val start = remember { ThemeStart() }
    val motion = remember(scheme) { ArrivingColors(MotionScheme.expressive(), start.isOver) }
    SideEffect { start.isOver = true }
    DisposableEffect(view, motion) {
        val held = if (motion.arriving) HeldFrames(view) else null
        onDispose { held?.cancel() }
    }
    LaunchedEffect(motion) {
        // By then every animation of the composition has read its spec and ended.
        repeat(FRAMES_TO_ARRIVE) { withFrameNanos {} }
        motion.arriving = false
    }
    return motion
}

/** Whether the first colours of the theme are composed: later ones replace colours on screen. */
private class ThemeStart {
    var isOver = false
}

/** [settled] with snaps for its effects springs (colour and opacity) while [arriving]. */
private class ArrivingColors(private val settled: MotionScheme, arriving: Boolean) :
    MotionScheme by settled {
    var arriving by mutableStateOf(arriving)

    override fun <T> defaultEffectsSpec(): FiniteAnimationSpec<T> =
        if (arriving) snap() else settled.defaultEffectsSpec()

    override fun <T> fastEffectsSpec(): FiniteAnimationSpec<T> =
        if (arriving) snap() else settled.fastEffectsSpec()

    override fun <T> slowEffectsSpec(): FiniteAnimationSpec<T> =
        if (arriving) snap() else settled.slowEffectsSpec()
}

/** Frames from the composition with new colours to the last snap: that of a transition. */
private const val FRAMES_TO_ARRIVE = 2

/**
 * Keeps the window of [view] as it is for [FRAMES_TO_ARRIVE] frames: Android asks before it draws a
 * frame, and after a no it asks again in the next one. The count ends it, whatever the animations
 * do, so the window can never stand still.
 */
private class HeldFrames(private val view: View) : ViewTreeObserver.OnPreDrawListener {
    private var left = FRAMES_TO_ARRIVE

    init {
        view.viewTreeObserver.addOnPreDrawListener(this)
    }

    override fun onPreDraw(): Boolean {
        if (--left == 0) cancel()
        return false
    }

    fun cancel() = view.viewTreeObserver.removeOnPreDrawListener(this)
}
