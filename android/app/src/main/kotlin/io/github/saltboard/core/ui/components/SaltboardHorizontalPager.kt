// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.ui.components

import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.animate
import androidx.compose.foundation.OverscrollEffect
import androidx.compose.foundation.gestures.ScrollScope
import androidx.compose.foundation.gestures.TargetedFlingBehavior
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerScope
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.rememberOverscrollEffect
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import io.github.saltboard.core.ui.art.rememberAnimatorDurationScale
import io.github.saltboard.core.ui.haptics.rememberScrollHaptics
import io.github.saltboard.core.ui.motion.PAGE_EPSILON
import io.github.saltboard.core.ui.motion.softOvershoot
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sign

/**
 * The app's only horizontal pager (Today, Week, Month, Share; android/docs/design.md §2.4): a
 * foundation [HorizontalPager] that settles on the motion scheme's `defaultSpatialSpec` with a
 * small overshoot past the page and one bounce back ([pagerFlingBehavior]), keeps the platform's
 * stretch overscroll at the ends, and plays one `VirtualKey` click per user page change and one
 * `Reject` double click per gesture at an end ([rememberScrollHaptics]). Programmatic page changes
 * go through [springToPage], on the same spring and silent. The stretch never takes a touch from
 * the pages' lists ([PagerOverscroll]). `ArchitectureRulesTest` forbids a raw `HorizontalPager`
 * anywhere else.
 *
 * @param reverseLayout page 0 at the end (Today, Week, Month: the newest page on the right in LTR).
 */
@Composable
fun SaltboardHorizontalPager(
    state: PagerState,
    modifier: Modifier = Modifier,
    reverseLayout: Boolean = false,
    pageContent: @Composable PagerScope.(page: Int) -> Unit,
) {
    val motion = rememberPagerMotion()
    val fling = remember(state, motion) { pagerFlingBehavior(state, motion) }
    val haptics = rememberScrollHaptics(state.interactionSource)
    val stretch = rememberOverscrollEffect()
    val overscroll = remember(stretch, state) { stretch?.let { PagerOverscroll(it, state) } }
    LaunchedEffect(state, haptics) {
        snapshotFlow {
            state.currentPage + state.currentPageOffsetFraction to state.isScrollInProgress
        }.collect { (position, scrolling) -> haptics.onPosition(position, scrolling) }
    }
    HorizontalPager(
        state = state,
        modifier = modifier.nestedScroll(haptics),
        reverseLayout = reverseLayout,
        flingBehavior = fling,
        overscrollEffect = overscroll,
        pageContent = pageContent,
    )
}

/**
 * The platform's stretch at the ends of a Saltboard pager, which reports [isInProgress] only while
 * the pager scrolls (#147).
 *
 * While the overscroll of a scrollable is in progress, foundation starts its drag at the touch
 * down, before the touch slop decides the direction, so that a finger catches the stretch. For
 * the pager that drag takes every touch on the page, also an up-or-down one, and the page's list
 * does not scroll. A stretch that does not settle after a sideways wiggle at an end would keep
 * that up, on every page, until the screen is left. While the pager settles, foundation starts
 * the drag at once anyway, to catch the settle; at rest a touch waits for the touch slop, and a
 * sideways one still moves the stretch.
 */
private class PagerOverscroll(
    private val platform: OverscrollEffect,
    private val state: PagerState,
) : OverscrollEffect by platform {
    override val isInProgress: Boolean
        get() = platform.isInProgress && state.isScrollInProgress
}

/**
 * How Saltboard pagers move: the [spec] every page change uses (swipe, arrows, date picker), the
 * overshoot limit and the fling speed that moves to the next page.
 *
 * @property spec `MaterialTheme.motionScheme.defaultSpatialSpec()`: a page is a full-screen move.
 * @property overshootCapPx most the settle goes past a page, in px ([PagerSettle.OvershootCap]),
 *   further limited to [PagerSettle.OVERSHOOT_FRACTION] of the page width.
 * @property flingThresholdPx release speed (px/s) above which the pager moves to the next page.
 * @property reduceMotion "Remove animations" is on: no overshoot.
 */
@Immutable
class PagerMotion(
    val spec: FiniteAnimationSpec<Float>,
    val overshootCapPx: Float,
    val flingThresholdPx: Float,
    val reduceMotion: Boolean,
)

/** The [PagerMotion] of the current theme, density and animation setting. */
@Composable
fun rememberPagerMotion(): PagerMotion {
    val spec = MaterialTheme.motionScheme.defaultSpatialSpec<Float>()
    val density = LocalDensity.current
    val reduceMotion = rememberAnimatorDurationScale() == 0f
    return remember(spec, density, reduceMotion) {
        with(density) {
            PagerMotion(
                spec = spec,
                overshootCapPx = PagerSettle.OvershootCap.toPx(),
                flingThresholdPx = PagerSettle.FlingThreshold.toPx(),
                reduceMotion = reduceMotion,
            )
        }
    }
}

/**
 * Moves [this] pager to [page] on the [motion]'s spring, with the same overshoot as a swipe; more
 * than [PagerSettle.MAX_ANIMATED_PAGES] away (or before the first layout) it jumps. Silent: only
 * user gestures play haptics.
 */
suspend fun PagerState.springToPage(page: Int, motion: PagerMotion) {
    val target = page.coerceIn(0, (pageCount - 1).coerceAtLeast(0))
    if (target == currentPage && currentPageOffsetFraction == 0f) return
    if (abs(target - currentPage) > PagerSettle.MAX_ANIMATED_PAGES || layoutInfo.pageSize <= 0) {
        scrollToPage(target)
        return
    }
    scroll { settle(this@springToPage, target, velocity = 0f, motion = motion) }
}

/**
 * The fling of a Saltboard pager. Foundation's snap fling clamps its snap animation at the target
 * page, so an underdamped spring would arrive and stop hard (checked by
 * `SaltboardHorizontalPagerTest`); this one picks the target page as foundation does
 * ([PagerSettle.targetPage]) and settles there on [PagerMotion.spec] with the release velocity,
 * through [softOvershoot].
 */
internal fun pagerFlingBehavior(state: PagerState, motion: PagerMotion): TargetedFlingBehavior =
    object : TargetedFlingBehavior {
        override suspend fun ScrollScope.performFling(
            initialVelocity: Float,
            onRemainingDistanceUpdated: (Float) -> Unit,
        ): Float {
            val position = state.currentPage + state.currentPageOffsetFraction
            val page = PagerSettle.targetPage(
                position,
                initialVelocity,
                motion.flingThresholdPx,
                state.pageCount,
            )
            settle(state, page, initialVelocity, motion, onRemainingDistanceUpdated)
            return 0f
        }
    }

/**
 * Scrolls [state] to [page] on [motion]'s spring from [velocity] (px/s), drawing the overshoot past
 * the page through [softOvershoot] with [PagerSettle.overshootLimit] (none with reduced motion),
 * and ends exactly on [page] unless a new gesture cancels it.
 */
private suspend fun ScrollScope.settle(
    state: PagerState,
    page: Int,
    velocity: Float,
    motion: PagerMotion,
    onRemainingDistanceUpdated: (Float) -> Unit = {},
) {
    val span = (state.layoutInfo.pageSize + state.layoutInfo.pageSpacing).toFloat()
    if (span <= 0f) return
    val distance = (page - (state.currentPage + state.currentPageOffsetFraction)) * span
    val cap = if (motion.reduceMotion) {
        0f
    } else {
        PagerSettle.overshootLimit(span, motion.overshootCapPx)
    }
    val direction = sign(distance).toInt()
    var applied = 0f
    animate(0f, distance, velocity, motion.spec) { value, _ ->
        val drawn = softOvershoot(value, distance, direction, cap)
        applied += scrollBy(drawn - applied)
        onRemainingDistanceUpdated(distance - applied)
    }
    // At the first or last page the overshoot asks to scroll past the end: the pager refuses it
    // but keeps its sub-pixel remainder, so the spring comes back a pixel off the page, between
    // two pages for foundation (#147). Land exactly on the page.
    if (state.currentPage != page || state.currentPageOffsetFraction != 0f) {
        with(state) { updateCurrentPage(page) }
    }
}

/** The pure settle rules of [SaltboardHorizontalPager]. */
object PagerSettle {
    /** Most the settle goes past a page, as a fraction of the page width (3 %). */
    const val OVERSHOOT_FRACTION = 0.03f

    /** Most the settle goes past a page, whatever the page width. */
    val OvershootCap = 12.dp

    /** Release speed (per second) above which the pager moves on, as foundation's pager. */
    val FlingThreshold = 400.dp

    /** Programmatic moves further than this many pages jump instead of animating. */
    const val MAX_ANIMATED_PAGES = 3

    /**
     * The page a release at [position] pages with [velocity] (px/s, positive towards higher pages)
     * settles on: the next page in the fling's direction at [threshold] px/s or faster (at most
     * one page, as foundation's `PagerSnapDistance.atMost(1)`), otherwise the nearest page;
     * within the [pageCount] pages.
     */
    fun targetPage(position: Float, velocity: Float, threshold: Float, pageCount: Int): Int {
        if (pageCount <= 0) return 0
        val page = when {
            velocity >= threshold -> floor(position + PAGE_EPSILON).toInt() + 1
            velocity <= -threshold -> ceil(position - PAGE_EPSILON).toInt() - 1
            else -> position.roundToInt()
        }
        return page.coerceIn(0, pageCount - 1)
    }

    /** Overshoot limit in px for a page [span] px wide and a [capPx] limit. */
    fun overshootLimit(span: Float, capPx: Float): Float = min(span * OVERSHOOT_FRACTION, capPx)
}
