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
import androidx.compose.runtime.SnapshotMutationPolicy
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView

/*
 * New colours reach a whole page in one frame (android/docs/design.md §2.4). List items, tabs
 * and other components of Material fade from colour to colour with the effects springs of the
 * motion scheme. That is meant for selecting, but a component cannot tell a new selection from a
 * new colour scheme, so the theme does it for all of them:
 *
 * 1. While new colours arrive, the effects springs are snaps ([ArrivingColors]). Position, size and
 *    shape keep their springs, so a switch still moves.
 * 2. A snap is an animation, too, and starts only after the composition that asks for it: a value
 *    of its own (`animateColorAsState`) arrives one frame later, a value of a transition (the
 *    colours of a list item) two. Those frames would show new colours next to old ones, so they are
 *    not drawn ([HeldFrames]).
 *
 * The frames are held in the window of the page. A dialog or a sheet is a window of its own: its
 * colours snap, too, but it may show the two frames that they take.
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
    val held = remember(view) { HeldFrames(view) }
    DisposableEffect(held) { onDispose { held.cancel() } }
    DisposableEffect(held, motion) {
        if (motion.arriving) held.start()
        onDispose {}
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
 * frame, and after a no it asks again in the next one. The window can never stand still: a count
 * ends the hold, whatever the animations do, every later question is a yes, and until a frame was
 * drawn no new hold starts, also when colours change in every frame.
 */
private class HeldFrames(private val view: View) : ViewTreeObserver.OnPreDrawListener {
    /** Where this listens, null while it does not. */
    private var observer: ViewTreeObserver? = null
    private var left = 0

    fun start() {
        if (observer != null) return
        left = FRAMES_TO_ARRIVE
        observer = view.viewTreeObserver.also { it.addOnPreDrawListener(this) }
    }

    override fun onPreDraw(): Boolean {
        if (left > 0) {
            left--
            return false
        }
        cancel()
        return true
    }

    /**
     * A view that has moved to another window has another observer, which took the listeners over.
     */
    fun cancel() {
        val registered = observer ?: return
        val current = if (registered.isAlive) registered else view.viewTreeObserver
        current.removeOnPreDrawListener(this)
        observer = null
    }
}

/**
 * [scheme], or the object before it when all its colours are the same: a scheme that the system
 * derives from the wallpaper is a new object each time, and only other colours are new ones.
 */
@Composable
internal fun rememberSameColors(scheme: ColorScheme): ColorScheme {
    val shown = remember { mutableStateOf(scheme, SameColors) }
    shown.value = scheme
    return shown.value
}

private object SameColors : SnapshotMutationPolicy<ColorScheme> {
    override fun equivalent(a: ColorScheme, b: ColorScheme) = a === b || a.roles() == b.roles()
}

/** Every colour of the scheme, which has no `equals` of its own. */
internal fun ColorScheme.roles(): List<Color> = listOf(
    primary,
    onPrimary,
    primaryContainer,
    onPrimaryContainer,
    inversePrimary,
    secondary,
    onSecondary,
    secondaryContainer,
    onSecondaryContainer,
    tertiary,
    onTertiary,
    tertiaryContainer,
    onTertiaryContainer,
    background,
    onBackground,
    surface,
    onSurface,
    surfaceVariant,
    onSurfaceVariant,
    surfaceTint,
    inverseSurface,
    inverseOnSurface,
    error,
    onError,
    errorContainer,
    onErrorContainer,
    outline,
    outlineVariant,
    scrim,
    surfaceBright,
    surfaceDim,
    surfaceContainer,
    surfaceContainerHigh,
    surfaceContainerHighest,
    surfaceContainerLow,
    surfaceContainerLowest,
    primaryFixed,
    primaryFixedDim,
    onPrimaryFixed,
    onPrimaryFixedVariant,
    secondaryFixed,
    secondaryFixedDim,
    onSecondaryFixed,
    onSecondaryFixedVariant,
    tertiaryFixed,
    tertiaryFixedDim,
    onTertiaryFixed,
    onTertiaryFixedVariant,
)
