// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.navigation

import androidx.compose.animation.AnimatedContentScope
import androidx.compose.animation.EnterExitState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloat
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MotionScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavHostController
import androidx.navigationevent.NavigationEvent
import io.github.saltboard.core.ui.components.LocalSaltboardNavAnimatedVisibilityScope
import io.github.saltboard.core.ui.components.PredictiveBackTransform
import io.github.saltboard.core.ui.components.SwipeEdge
import io.github.saltboard.core.ui.theme.SaltboardTheme
import io.github.saltboard.core.ui.translucent.LocalTabBarInsets
import io.github.saltboard.core.ui.translucent.LocalTranslucentScope
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/*
 * M3 predictive back for pushed screens (design.md §2.4). System back is never intercepted: the NavHost
 * keeps handling the gesture (it pops on commit and keeps the previous screen composed beneath), and
 * [PredictiveBackController] only *observes* the gesture through the activity's NavigationEventDispatcher.
 * The NavHost's predictive transitions are "keep" / "none" for pushed screens, so the look comes from here:
 * [SaltboardDestinationFrame] draws the outgoing screen as a shrinking, rounded card and dims the screen beneath
 * (math in `PredictiveBackTransform`).
 */

/** Material's margin between the predictive-back card and the screen edge. */
private val CardMinMargin = 8.dp

/** Material's largest vertical follow of the card. */
private val CardMaxOffsetY = 24.dp

/**
 * State of one predictive back gesture over a pushed screen, shared by the outgoing and the beneath
 * destination frames. Fed by [onGesture] and [onIdle] from the dispatcher's transition state.
 */
@Stable
internal class PredictiveBackController {
    /** A gesture (or its commit / cancel settle) over a pushed screen is in flight. */
    var active by mutableStateOf(false)
        private set

    /**
     * The NavHost is really animating the outgoing screen (a sheet or an in-screen overlay can take the same
     * gesture; then nothing here is drawn).
     */
    var confirmed by mutableStateOf(false)
        private set

    /** Back stack entry id of the screen being swiped away. */
    var outgoingId: String? by mutableStateOf(null)
        private set

    /** Back stack entry id of the screen it reveals. */
    var beneathId: String? by mutableStateOf(null)
        private set

    /** Edge the swipe started at. */
    var edge by mutableStateOf(SwipeEdge.None)
        private set

    /** Finger movement since the gesture started, px, positive = down. */
    var touchDeltaY by mutableFloatStateOf(0f)
        private set

    /** Gesture progress 0..1; springs back to 0 on cancel. */
    val progress = Animatable(0f)

    /** Post-commit exit of the card (spatial), 0..1. */
    val commit = Animatable(0f)

    /** Post-commit fade of the card (effects), 0..1. */
    val fade = Animatable(0f)

    private var firstTouchY = 0f
    private val attached = mutableStateMapOf<String, Boolean>()

    /** A destination frame for [id] is composed. */
    fun attach(id: String) {
        attached[id] = true
    }

    /** The destination frame for [id] left the composition (the NavHost finished removing it). */
    fun detach(id: String) {
        attached.remove(id)
    }

    /** Called by the outgoing frame once the NavHost transition is seeking it toward its exit. */
    fun confirm(id: String) {
        if (active && id == outgoingId) confirmed = true
    }

    /**
     * One back gesture event. Starts tracking when the top of [navController]'s stack is a pushed screen
     * (tabs keep the NavHost's cross-fade).
     */
    suspend fun onGesture(event: NavigationEvent, navController: NavHostController) {
        if (!active) {
            val top = navController.currentBackStackEntry ?: return
            val previous = navController.previousBackStackEntry ?: return
            if (top.destination.isTopLevel()) return
            commit.snapTo(0f)
            fade.snapTo(0f)
            outgoingId = top.id
            beneathId = previous.id
            confirmed = false
            firstTouchY = event.touchY
            edge = event.swipeEdge.toSwipeEdge()
            active = true
        }
        touchDeltaY = event.touchY - firstTouchY
        progress.snapTo(event.progress)
    }

    /**
     * The gesture ended. If the NavHost popped the outgoing screen (commit), the card keeps moving and fades
     * out, then waits for the NavHost to remove it; otherwise (cancel) the progress springs back to 0
     * with the fast (bouncy) spatial spring.
     */
    suspend fun onIdle(navController: NavHostController, motion: MotionScheme) {
        if (!active) return
        val outgoing = outgoingId
        if (navController.currentBackStackEntry?.id != outgoing) {
            coroutineScope {
                launch { commit.animateTo(1f, motion.fastSpatialSpec<Float>()) }
                launch { fade.animateTo(1f, motion.fastEffectsSpec<Float>()) }
            }
            if (outgoing != null) snapshotFlow { attached[outgoing] == true }.first { !it }
        } else {
            progress.animateTo(0f, motion.fastSpatialSpec())
        }
        reset()
    }

    /** Back to idle at once (a new gesture interrupted a settle, or the effect was disposed). */
    suspend fun reset() {
        active = false
        confirmed = false
        outgoingId = null
        beneathId = null
        touchDeltaY = 0f
        edge = SwipeEdge.None
        progress.snapTo(0f)
        commit.snapTo(0f)
        fade.snapTo(0f)
    }
}

private fun Int.toSwipeEdge(): SwipeEdge = when (this) {
    NavigationEvent.EDGE_LEFT -> SwipeEdge.Left
    NavigationEvent.EDGE_RIGHT -> SwipeEdge.Right
    else -> SwipeEdge.None
}

/**
 * Wraps every NavHost destination: provides its animated scope for container transforms
 * (`saltboardSharedContainer`) and its [LocalTranslucentScope] (the entry id, so translucent chrome
 * never samples another destination's content), keeps the tab bar's place free on a tab
 * ([TabBarShell]), and draws the predictive-back card (outgoing pushed
 * screen) or the dimmed parallax layer (the screen beneath) while [controller] tracks a gesture.
 *
 * Pushed screens also register a transition animation that does nothing visible but lasts the default
 * spatial spring: the NavHost removes the outgoing screen only when its transition ends, so the post-commit
 * exit has time to play.
 */
@Composable
internal fun AnimatedContentScope.SaltboardDestinationFrame(
    entry: NavBackStackEntry,
    controller: PredictiveBackController,
    content: @Composable () -> Unit,
) {
    val motion = MaterialTheme.motionScheme
    val pushed = !entry.destination.isTopLevel()
    if (pushed) {
        transition.animateFloat(
            transitionSpec = { motion.defaultSpatialSpec<Float>() },
            label = "predictive-back-keep",
        ) { state -> if (state == EnterExitState.PostExit) 1f else 0f }
    }
    val id = entry.id
    DisposableEffect(controller, id) {
        controller.attach(id)
        onDispose { controller.detach(id) }
    }
    val seekingOut = transition.targetState == EnterExitState.PostExit
    if (controller.active && id == controller.outgoingId && seekingOut && !controller.confirmed) {
        SideEffect { controller.confirm(id) }
    }
    val outgoing = controller.confirmed && id == controller.outgoingId
    val beneath = controller.confirmed && id == controller.beneathId
    val density = LocalDensity.current
    val minMargin = with(density) { CardMinMargin.toPx() }
    val maxOffsetY = with(density) { CardMaxOffsetY.toPx() }
    val corner = MaterialTheme.shapes.extraLarge.topStart
    val corners = SaltboardTheme.corners
    val scrim = MaterialTheme.colorScheme.scrim
    val modifier = when {
        outgoing -> Modifier.graphicsLayer {
            val frame = PredictiveBackTransform.outgoing(
                progress = controller.progress.value,
                commit = controller.commit.value,
                fade = controller.fade.value,
                edge = controller.edge,
                width = size.width,
                height = size.height,
                touchDeltaY = controller.touchDeltaY,
                minMargin = minMargin,
                maxOffsetY = maxOffsetY,
                maxCorner = corner.toPx(size, this),
            )
            scaleX = frame.scale
            scaleY = frame.scale
            translationX = frame.translationX
            translationY = frame.translationY
            alpha = frame.alpha
            shape = corners.shapePx(frame.cornerRadius)
            clip = true
        }

        beneath ->
            Modifier
                .graphicsLayer {
                    translationX = PredictiveBackTransform.beneath(
                        progress = controller.progress.value,
                        commit = controller.commit.value,
                        edge = controller.edge,
                        width = size.width,
                    ).translationX
                }
                .drawWithContent {
                    drawContent()
                    val frame = PredictiveBackTransform.beneath(
                        progress = controller.progress.value,
                        commit = controller.commit.value,
                        edge = controller.edge,
                        width = size.width,
                    )
                    drawRect(scrim, alpha = frame.scrimAlpha)
                }

        else -> Modifier
    }
    val tabBar = tabBarRoom(entry)
    CompositionLocalProvider(
        LocalSaltboardNavAnimatedVisibilityScope provides this,
        // Translucent bars: this destination's chrome samples only this destination's content.
        LocalTranslucentScope provides id,
        LocalTabBarInsets provides tabBar,
    ) {
        Box(Modifier.fillMaxSize().then(modifier).besideRail(tabBar)) { content() }
    }
}

/**
 * The place the tab bar takes over the screen of [entry]: on a tab, null on a pushed screen. By the
 * kind of screen, not by whether the bar is drawn, so the room of a tab under an arriving or leaving
 * detail never changes.
 */
@Composable
private fun tabBarRoom(entry: NavBackStackEntry): WindowInsets? =
    LocalTabBarInsets.current.takeIf { entry.destination.topLevel() != null }

/** Starts a tab beside the rail; under a bar the page runs on (`SaltboardScreenContent`). */
private fun Modifier.besideRail(tabBar: WindowInsets?): Modifier =
    if (tabBar == null) this else windowInsetsPadding(tabBar.only(WindowInsetsSides.Horizontal))
