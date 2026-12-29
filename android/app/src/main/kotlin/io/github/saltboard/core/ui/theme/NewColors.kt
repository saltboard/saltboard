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
 * 2. An animation, also a snap, starts one frame after the composition that asks for it. That one
 *    frame would show new colours next to old ones, so it is not drawn ([SkippedFrame]).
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
        val skipped = if (motion.arriving) SkippedFrame(view) else null
        onDispose { skipped?.cancel() }
    }
    LaunchedEffect(motion) {
        // By this frame every animation of the composition has started, and so has read its spec.
        withFrameNanos {}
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

/**
 * Keeps the window of [view] as it is for the next frame: Android asks before it draws, and after a
 * no it asks again in the frame after. It says no once, so the window can never stand still.
 */
private class SkippedFrame(private val view: View) : ViewTreeObserver.OnPreDrawListener {
    init {
        view.viewTreeObserver.addOnPreDrawListener(this)
    }

    override fun onPreDraw(): Boolean {
        cancel()
        return false
    }

    fun cancel() = view.viewTreeObserver.removeOnPreDrawListener(this)
}
