// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.ui.components

import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.BoundsTransform
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.layout.ContentScale

/*
 * M3E container transform between screens (design.md §2.4): a list row grows into the screen it
 * opens and shrinks back into it on the way back. The navigation layer provides the scopes below
 * (`navigation/SaltboardNavHost.kt`); screens only tag the two containers with
 * [saltboardSharedContainer] and the same key. Without the scopes (previews, tests) the modifier
 * does nothing.
 */

/** The `SharedTransitionLayout` around the NavHost; null outside it. */
val LocalSaltboardSharedTransitionScope = staticCompositionLocalOf<SharedTransitionScope?> { null }

/** The NavHost's animated scope of the current destination; null outside a destination. */
val LocalSaltboardNavAnimatedVisibilityScope = compositionLocalOf<AnimatedVisibilityScope?> { null }

/**
 * False while a predictive back gesture drives the screen transition: the outgoing screen then
 * shrinks as a card (`PredictiveBackTransform`) instead of folding back into its row.
 */
val LocalSaltboardSharedTransitionsEnabled = compositionLocalOf { true }

/** Key of the container transform between an activity's list row and its detail screen. */
fun activityContainerKey(activityId: Long): Any = "activity-container-$activityId"

/**
 * Marks this layout as one end of a container transform with [key]. The bounds move with the motion
 * scheme's default spatial spring; the content is laid out at its own size and scaled into the
 * moving bounds (top-aligned, filling the width), so a full screen is never re-measured at row
 * size. While the transition runs the container is clipped to [shape].
 */
@Composable
fun Modifier.saltboardSharedContainer(
    key: Any,
    shape: Shape = MaterialTheme.shapes.large,
): Modifier {
    val sharedScope = LocalSaltboardSharedTransitionScope.current ?: return this
    val visibilityScope = LocalSaltboardNavAnimatedVisibilityScope.current ?: return this
    val enabled = LocalSaltboardSharedTransitionsEnabled.current
    val motion = MaterialTheme.motionScheme
    return with(sharedScope) {
        val state = rememberSharedContentState(key)
        if (!enabled) {
            this@saltboardSharedContainer
        } else {
            this@saltboardSharedContainer.sharedBounds(
                sharedContentState = state,
                animatedVisibilityScope = visibilityScope,
                boundsTransform = BoundsTransform { _, _ -> motion.defaultSpatialSpec<Rect>() },
                resizeMode = SharedTransitionScope.ResizeMode.scaleToBounds(
                    ContentScale.FillWidth,
                    Alignment.TopCenter,
                ),
                clipInOverlayDuringTransition = OverlayClip(shape),
            )
        }
    }
}
