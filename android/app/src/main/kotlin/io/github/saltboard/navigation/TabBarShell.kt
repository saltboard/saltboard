// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.navigation

import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.Transition
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.updateTransition
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Stable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import io.github.saltboard.core.ui.translucent.LocalTabBarInsets
import kotlin.math.roundToInt

/*
 * The shell around the NavHost, the same for both looks: the screens fill the window and the tab
 * bar lies over them, at the bottom, or at the start as a rail. The tabs keep its place free
 * themselves ([TabBarInsets], [SaltboardDestinationFrame]), the screens pushed on them do not. So a
 * page never changes its size or its padding when a detail opens over it or goes back, also under a
 * back gesture: only the bar moves.
 */

/**
 * The place the tab bar takes, measured, as window insets: at the bottom, or at the start for a
 * rail. The shell measures the bar before the screens and in every state, so a page has its room
 * from its first frame on, also under a detail the app was restored to.
 */
@Stable
internal class TabBarInsets : WindowInsets {
    private var start by mutableIntStateOf(0)
    private var bottom by mutableIntStateOf(0)

    /** The bar takes [start] px beside the pages or [bottom] px under them. */
    fun update(start: Int, bottom: Int) {
        this.start = start
        this.bottom = bottom
    }

    override fun getLeft(density: Density, layoutDirection: LayoutDirection): Int =
        if (layoutDirection == LayoutDirection.Ltr) start else 0

    override fun getRight(density: Density, layoutDirection: LayoutDirection): Int =
        if (layoutDirection == LayoutDirection.Rtl) start else 0

    override fun getTop(density: Density): Int = 0

    override fun getBottom(density: Density): Int = bottom
}

/**
 * Draws [content] over the whole window and [bar] over it. With a keyboard the focus goes through a
 * rail first and through a bar at the bottom last.
 *
 * @param shown whether the bar is there: on the tabs, not on pushed screens; null until the first
 *   screen is known, so an app that opens on a tab does not animate its bar in. A bar that is not
 *   there is still measured, but neither drawn nor reachable.
 * @param asRail the bar stands at the start of the window instead of its bottom.
 * @param gap room the pages keep free above the bar besides it.
 */
@Composable
internal fun TabBarShell(
    shown: Boolean?,
    asRail: Boolean,
    gap: Dp,
    bar: @Composable () -> Unit,
    content: @Composable () -> Unit,
) {
    val insets = remember { TabBarInsets() }
    val transition = updateTransition(shown, label = "tab-bar")
    val opacity by transition.presence(MaterialTheme.motionScheme.defaultEffectsSpec())
    val arrival by transition.presence(MaterialTheme.motionScheme.defaultSpatialSpec())
    val gone = transition.currentState != true && transition.targetState != true
    Layout(
        contents = listOf(
            {
                Box(Modifier.fillMaxSize()) {
                    CompositionLocalProvider(LocalTabBarInsets provides insets) { content() }
                }
            },
            { Box(if (gone) Modifier.clearAndSetSemantics {} else Modifier) { bar() } },
        ),
        modifier = Modifier.fillMaxSize(),
    ) { (pages, bars), constraints ->
        val barPlaceable = bars.single().measure(constraints.copy(minWidth = 0, minHeight = 0))
        when {
            asRail -> insets.update(start = barPlaceable.width, bottom = 0)

            // Before the first sign-in there is no bar at all.
            barPlaceable.height == 0 -> insets.update(start = 0, bottom = 0)

            else -> insets.update(start = 0, bottom = barPlaceable.height + gap.roundToPx())
        }
        val page = pages.single().measure(constraints)
        layout(constraints.maxWidth, constraints.maxHeight) {
            if (gone) {
                page.place(0, 0)
                return@layout
            }
            // Half its own depth away while it fades, towards the edge it stands on.
            val shift = (1f - arrival) / 2f
            // The Tab key goes from one to the next in the order they are placed: the rail before
            // the page, as it stands at its start, the bar at the bottom after it. Drawn over it
            // both.
            if (asRail) {
                val x = -(barPlaceable.width * shift).roundToInt()
                barPlaceable.placeRelativeWithLayer(x, 0, zIndex = 1f) { alpha = opacity }
                page.place(0, 0)
            } else {
                page.place(0, 0)
                val y = constraints.maxHeight - barPlaceable.height
                val down = (barPlaceable.height * shift).roundToInt()
                barPlaceable.placeRelativeWithLayer(0, y + down) { alpha = opacity }
            }
        }
    }
}

/** 1 while the bar is there, 0 while it is not; on [spec] between the two. */
@Composable
private fun Transition<Boolean?>.presence(spec: FiniteAnimationSpec<Float>): State<Float> =
    animateFloat(
        transitionSpec = { if (initialState == null) snap() else spec },
        label = "tab-bar-presence",
    ) { shown -> if (shown == true) 1f else 0f }
