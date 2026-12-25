// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.ui.components

import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.animate
import androidx.compose.foundation.gestures.ScrollScope
import androidx.compose.foundation.gestures.TargetedFlingBehavior
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerScope
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.BeyondBoundsLayout
import androidx.compose.ui.layout.BeyondBoundsLayoutProviderModifierNode
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.platform.InspectorInfo
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import io.github.saltboard.core.ui.art.rememberAnimatorDurationScale
import io.github.saltboard.core.ui.haptics.rememberScrollHaptics
import io.github.saltboard.core.ui.motion.PAGE_EPSILON
import io.github.saltboard.core.ui.motion.edgeSpring
import io.github.saltboard.core.ui.motion.rememberEdgeSpring
import io.github.saltboard.core.ui.motion.softOvershoot
import io.github.saltboard.core.ui.translucent.ClearOfBars
import io.github.saltboard.core.ui.translucent.SidewaysScroll
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sign

/**
 * The app's only horizontal pager (Today, Trends, the metric details, Share;
 * android/docs/design.md §2.4): a
 * foundation [HorizontalPager] that settles on the motion scheme's `fastSpatialSpec` with a small
 * overshoot past the page and one bounce back ([pagerFlingBehavior]), stretches at the ends and
 * springs back at once on release ([edgeSpring], shared with the scrolling chip rows), and plays
 * one `VirtualKey` click per user page change and one `Reject` double click per gesture at an end
 * ([rememberScrollHaptics]). Programmatic page changes go through [springToPage], on the same
 * spring and silent. The pager has no foundation overscroll effect, so nothing makes it take a
 * touch before the touch slop decides its direction and the pages' lists always get their
 * vertical swipes (#147). `ArchitectureRulesTest` forbids a raw `HorizontalPager` anywhere else.
 *
 * @param key a stable key of a page (its index without one).
 * @param reverseLayout page 0 at the end (Today, Trends: the newest page on the right in LTR).
 * @param page the page the screen's state names, if it has one. When it changes (an arrow, a
 *   picker), the pager springs there, also out of a swipe that still settles; only pages that a
 *   finger holds stay with it.
 * @param heading learns where a swipe is heading.
 */
@Composable
fun SaltboardHorizontalPager(
    state: PagerState,
    modifier: Modifier = Modifier,
    reverseLayout: Boolean = false,
    key: ((page: Int) -> Any)? = null,
    page: Int? = null,
    heading: PagerHeading = rememberPagerHeading(),
    pageContent: @Composable PagerScope.(page: Int) -> Unit,
) {
    val motion = rememberPagerMotion()
    val fling = remember(state, motion, heading) { pagerFlingBehavior(state, motion, heading) }
    val haptics = rememberScrollHaptics(state.interactionSource)
    val edge = rememberEdgeSpring(state.interactionSource)
    LaunchedEffect(state, haptics) {
        snapshotFlow {
            state.currentPage + state.currentPageOffsetFraction to state.isScrollInProgress
        }.collect { (position, scrolling) -> haptics.onPosition(position, scrolling) }
    }
    val dragged by state.interactionSource.collectIsDraggedAsState()
    // The page the user's own move led to last, null once the app has moved the pages itself.
    var reached by remember(state) { mutableStateOf<Int?>(null) }
    LaunchedEffect(state) { snapshotFlow { state.settledPage }.collect { reached = it } }
    LaunchedEffect(page, heading.turns) {
        // An arrow back to the page the swipe came from leaves [page] as it is.
        val away = heading.follow()
        // Pages dragged past their middle count as settled when the finger lifts: the screen then
        // names that page while the fling still moves, and the fling must keep its way.
        val there = page == reached && !away
        if (page == null || dragged || there) return@LaunchedEffect
        reached = null
        haptics.onProgrammaticMove()
        state.springToPage(page, motion)
    }
    SidewaysScroll {
        HorizontalPager(
            state = state,
            modifier = modifier.edgeSpring(edge, haptics),
            reverseLayout = reverseLayout,
            flingBehavior = fling,
            overscrollEffect = null,
            key = key,
        ) { index ->
            ClearOfBars {
                Box(OnePageForTheFocus, propagateMinConstraints = true) { pageContent(index) }
            }
        }
    }
}

/**
 * Keeps the keyboard's focus on the shown page. A pager lays out its next page when the focus is on
 * the last item, so the Tab key would go on to the day before and never reach the tab bar; the
 * other pages have the arrows of the top bar.
 */
private object OnePageForTheFocus : ModifierNodeElement<OnePageForTheFocus.Node>() {
    override fun create(): Node = Node()

    override fun update(node: Node) = Unit

    override fun InspectorInfo.inspectableProperties() {
        name = "onePageForTheFocus"
    }

    override fun hashCode(): Int = System.identityHashCode(this)

    override fun equals(other: Any?): Boolean = this === other

    class Node :
        Modifier.Node(),
        BeyondBoundsLayoutProviderModifierNode,
        BeyondBoundsLayout {
        override val beyondBoundsLayout: BeyondBoundsLayout get() = this

        /** Nothing lies beyond the page. */
        override fun <T> layout(
            direction: BeyondBoundsLayout.LayoutDirection,
            block: BeyondBoundsLayout.BeyondBoundsScope.() -> T?,
        ): T? = null
    }
}

/**
 * The period pager of a screen that steps through days, weeks or months (Today and the pushed Day,
 * Trends, the metric details): a [SaltboardHorizontalPager] with page 0, the current period,
 * at the end and older periods towards the start (`reverseLayout`; RTL mirrors it). The screen's
 * state owns the shown period: a swipe reports the page it settles on through [onSettle], also when
 * it brings back pages that were springing to another [page], and when
 * [page] changes (arrows, picker, `⟲`, a "Show day" action) the pager springs there on the swipe's
 * spring ([springToPage]) unless a finger holds the pages. One host for every period screen, so the
 * settle, the edge spring, the haptics and the TalkBack rules are the same everywhere.
 *
 * @param page the page of the period the screen shows.
 * @param pageCount the current period and the older ones the screen can go back to.
 * @param onSettle called with the page a swipe settled on (also once with [page] at the start).
 * @param heading where a swipe is heading before it settles, for the screen's arrows.
 * @param series what the pages are, for a screen that can change it (weeks or months). With a new
 *   series the pager stands on its [page] at once, without a movement, and the composition of the
 *   shown page stays: its scroll place, and the button TalkBack is on.
 */
@Composable
fun SaltboardPeriodPager(
    page: Int,
    pageCount: Int,
    onSettle: (page: Int) -> Unit,
    modifier: Modifier = Modifier,
    heading: PagerHeading = rememberPagerHeading(),
    series: Any = Unit,
    pageContent: @Composable PagerScope.(page: Int) -> Unit,
) {
    val state = rememberPagerState(initialPage = page) { pageCount }
    val keys = remember { PageKeys(series) }
    // Before the pages compose again: a page whose key the pager cannot find by then is disposed.
    if (keys.series != series) {
        Snapshot.withoutReadObservation {
            keys.changeTo(series, from = state.currentPage, to = page)
            state.requestScrollToPage(page)
        }
    }
    val settled by rememberUpdatedState(onSettle)
    val shown by rememberUpdatedState(page)
    LaunchedEffect(state, heading) {
        var reported: Int? = null
        // The settled page stays the same when a finger drags springing pages back to it, so the
        // end of every swipe counts, too: the screen must name the page that rests.
        snapshotFlow { state.settledPage to heading.rests }.collect { (rested, _) ->
            // The page a swipe reached in the moment an arrow took it over is already left.
            if (heading.isTurning) return@collect
            if (rested == reported && rested == shown) return@collect
            reported = rested
            settled(rested)
        }
    }
    SaltboardHorizontalPager(
        state = state,
        modifier = modifier,
        reverseLayout = true,
        key = keys.key,
        page = page,
        heading = heading,
        pageContent = pageContent,
    )
}

/**
 * The keys of a period pager's pages: a page's index within its [series]. When the series changes,
 * the page that takes the shown one's place takes over its key, too, so to the pager it is the same
 * page with other content.
 */
@Stable
private class PageKeys(series: Any) {
    var series: Any by mutableStateOf(series)
        private set

    /** How often the series has changed: keys of different series never meet. */
    private var generation by mutableIntStateOf(0)

    /** The page that took over a key, and that key. */
    private var kept by mutableStateOf<Pair<Int, String>?>(null)

    /** The key of a page; one instance, so the pager builds its keys again only after a change. */
    val key: (Int) -> Any = { page -> keyOf(page) }

    private fun keyOf(page: Int): String =
        kept?.takeIf { it.first == page }?.second ?: "$generation/$page"

    /** Hands the key of page [from] to page [to] of the [next] series. */
    fun changeTo(next: Any, from: Int, to: Int) {
        kept = to to keyOf(from)
        generation++
        series = next
    }
}

/**
 * How Saltboard pagers move: the [spec] every page change uses (swipe, arrows, date picker), the
 * overshoot limit and the fling speed that moves to the next page.
 *
 * @property spec `MaterialTheme.motionScheme.fastSpatialSpec()`: the stiffest, least damped
 *   spatial spring of the scheme, so a page lands quickly and visibly bounces once (the overshoot
 *   stays within [overshootCapPx]); the default spatial spring settles slowly and barely
 *   overshoots on a full-screen move.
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
    val spec = MaterialTheme.motionScheme.fastSpatialSpec<Float>()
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
 * through [softOvershoot]. [heading] learns the page.
 */
internal fun pagerFlingBehavior(
    state: PagerState,
    motion: PagerMotion,
    heading: PagerHeading = PagerHeading(),
): TargetedFlingBehavior = object : TargetedFlingBehavior {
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
        heading.settling(page) {
            settle(state, page, initialVelocity, motion, onRemainingDistanceUpdated)
        }
        return 0f
    }
}

/**
 * Scrolls [state] to [page] on [motion]'s spring from [velocity] (px/s), drawing the overshoot past
 * the page through [softOvershoot] with [PagerSettle.overshootLimit] (none with reduced motion),
 * and ends exactly on [page] unless a new gesture cancels it. A pager already on [page] stays.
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
    // Already on the page, as after a pull past the first or last page (the edge spring took the
    // pull): nothing to settle. A spring from rest with the release velocity would only swing
    // into the neighbouring page and back, composing it at the reader's old place.
    if (abs(distance) < PAGE_EPSILON * span) {
        land(state, page)
        return
    }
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
    // two pages for foundation (#147).
    land(state, page)
}

/** Puts [state] exactly on [page] when a settle ends a float rounding away from it. */
private fun ScrollScope.land(state: PagerState, page: Int) {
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
