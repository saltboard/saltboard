// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.navigation

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.indication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.dropShadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.shadow.Shadow
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import io.github.saltboard.core.ui.CompactLayout
import io.github.saltboard.core.ui.art.rememberAnimatorDurationScale
import io.github.saltboard.core.ui.currentFontScale
import io.github.saltboard.core.ui.haptics.SaltboardHaptic
import io.github.saltboard.core.ui.haptics.perform
import io.github.saltboard.core.ui.theme.SaltboardCorners
import io.github.saltboard.core.ui.theme.SaltboardTheme
import io.github.saltboard.core.ui.theme.SmoothCorners
import io.github.saltboard.core.ui.translucent.LensSpan
import io.github.saltboard.core.ui.translucent.SelectionLens
import io.github.saltboard.core.ui.translucent.TranslucentBackground
import io.github.saltboard.core.ui.translucent.TranslucentMaterial
import io.github.saltboard.core.ui.translucent.TranslucentStyle
import io.github.saltboard.core.ui.windowWidthDp
import kotlin.math.abs
import kotlin.math.sqrt
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch

/** Sizes of the floating tab bar (docs/translucent-bars.md). */
internal object FloatingTabBarDefaults {
    /** Bar height when expanded: icon + label. */
    val Height = 64.dp

    /** Bar height when minimised: the selected icon only. */
    val MinimizedHeight = 52.dp

    /** Width of the single item shown when minimised. */
    val MinimizedItemWidth = 60.dp

    /** Gap between the bar and the navigation bar (gesture handle). */
    val BottomGap = 8.dp

    /**
     * Padding between the bar's rim and the selection lens; the lens radius is the bar radius
     * minus this.
     */
    val InnerPadding = 4.dp

    /** Height of the selection pill: the bar minus its inner padding (a capsule, radius half). */
    val LensHeight = Height - InnerPadding * 2

    /** Size of a tab's icon, above its label. */
    val IconSize = 24.dp

    /** Least room between a label and each end of its pill, whatever the end's shape. */
    val LabelMinInset = 4.dp

    /**
     * Most room between a label and each end of its pill. At large fonts the label reaches the
     * pill's top or bottom, where the curve is the whole radius deep; clearing it there would leave
     * a 360 dp phone's tab only a few dp for the label (just "…"), so the label keeps some room and
     * may touch the curve slightly instead.
     */
    val LabelMaxInset = 12.dp

    /**
     * Room on each side of a label so that it clears the curved ends of a capsule pill of
     * [radius] and [width]: the curve's depth at whichever of the label's top or bottom edge is
     * farther from the pill's centre line — `r − sqrt(r² − d²)` for circular ends, the smooth
     * outline's depth with [SaltboardCorners.Smooth] (#42), the whole radius when that edge is at
     * or past the pill's top or bottom — kept between [LabelMinInset] and [LabelMaxInset]. A label
     * that does not fit in the rest of the tab ellipsizes; it never widens the pill.
     *
     * @param labelOffset the label's top edge relative to the pill's centre line (dp, positive
     *   below it).
     * @param labelHeight the label's line height.
     * @param width the pill's width (one tab); only smooth ends depend on it.
     */
    fun labelInset(
        radius: Dp,
        labelOffset: Dp,
        labelHeight: Dp,
        corners: SaltboardCorners = SaltboardCorners.Circular,
        width: Dp = radius * 2,
    ): Dp {
        val d = maxOf(abs(labelOffset.value), abs((labelOffset + labelHeight).value))
        val curve = SmoothCorners.capsuleDepth(
            width = width.value,
            height = radius.value * 2,
            d = d,
            smooth = corners.isSmooth,
        )
        return curve.dp.coerceIn(LabelMinInset, LabelMaxInset)
    }

    /**
     * The wide, soft part of the capsule's shadow (#43): visible all around the capsule (its blur
     * reaches past the top and the sides), slightly lower than the capsule, as M3's floating
     * elements (floating toolbar, FAB: elevation level 3) cast it. Light theme: clearly visible
     * over light content; dark theme: stronger black, which over dark content stays subtle (the
     * capsule's tonal contrast does most of the separation there).
     *
     * A drop shadow with fixed colours, not an elevation shadow: the platform multiplies an
     * elevation shadow's colours by the theme's `ambientShadowAlpha` / `spotShadowAlpha` (about
     * 4 % and 19 %) and casts it mostly below the element, so a soft elevation shadow over a light
     * screen disappears. With blur the capsule's backdrop copy is opaque, so the shadow never shows
     * through the capsule; under the 94 % frosted fallback it darkens the capsule by under 2 %,
     * which only raises the labels' contrast.
     */
    fun ambientShadow(dark: Boolean): Shadow = Shadow(
        radius = AmbientShadowRadius,
        color = Color.Black,
        offset = DpOffset(0.dp, AmbientShadowOffsetY),
        alpha = if (dark) AMBIENT_SHADOW_ALPHA_DARK else AMBIENT_SHADOW_ALPHA_LIGHT,
    )

    /**
     * The tight part of the capsule's shadow: a short contact shadow just under its edge that
     * gives the capsule a crisp outline over light content without a rim ([ambientShadow]).
     */
    fun keyShadow(dark: Boolean): Shadow = Shadow(
        radius = KeyShadowRadius,
        color = Color.Black,
        offset = DpOffset(0.dp, KeyShadowOffsetY),
        alpha = if (dark) KEY_SHADOW_ALPHA_DARK else KEY_SHADOW_ALPHA_LIGHT,
    )

    /** Blur radius of [ambientShadow]: wide, so the shadow fades softly. */
    val AmbientShadowRadius = 24.dp

    /** Downward offset of [ambientShadow]: small, so the shadow still shows above the capsule. */
    val AmbientShadowOffsetY = 4.dp

    /** Opacity of [ambientShadow] (black) in the light theme. */
    const val AMBIENT_SHADOW_ALPHA_LIGHT = 0.18f

    /** Opacity of [ambientShadow] (black) in the dark theme. */
    const val AMBIENT_SHADOW_ALPHA_DARK = 0.40f

    /** Blur radius of [keyShadow]. */
    val KeyShadowRadius = 4.dp

    /** Downward offset of [keyShadow]. */
    val KeyShadowOffsetY = 1.dp

    /** Opacity of [keyShadow] (black) in the light theme. */
    const val KEY_SHADOW_ALPHA_LIGHT = 0.10f

    /** Opacity of [keyShadow] (black) in the dark theme. */
    const val KEY_SHADOW_ALPHA_DARK = 0.24f

    /** The bar never gets wider than this on large screens (it is centred there). */
    val MaxWidth = 560.dp

    /** Width of each of [count] tabs in a bar with [available] width (at most [MaxWidth]). */
    fun itemWidth(available: Dp, count: Int): Dp =
        (minOf(available, MaxWidth) - InnerPadding * 2) / count.coerceAtLeast(1)

    /** Room screens keep free above the navigation bar: bar + gap below + gap above. */
    val Clearance = Height + BottomGap + 8.dp
}

/**
 * Floating tab bar: a capsule that floats above the content, inset from the screen edges, on the
 * translucent material. Scrolling on minimises it to the selected tab ([minimized]); tapping that
 * tab or scrolling back expands it.
 *
 * The selected tab sits under a *lens*: a soft translucent tonal pill
 * ([TranslucentMaterial.lensColor], `secondaryContainer` as the M3 navigation indicator; a capsule
 * [FloatingTabBarDefaults.InnerPadding] inside the bar, concentric) behind the whole button; its
 * icon is filled and its icon and label are `onSecondaryContainer`, the label emphasized. The bar
 * and the lens are flat (no rim, sheen or bevel); the bar has only a soft shadow all around. On a
 * tab change the lens springs to the new tab: its leading edge leaves first, so the pill stretches,
 * overshoots up to the room before the next label and settles ([SelectionLens], [LensMotion]); tabs
 * switch to their selected look (filled icon, colours) when the lens's centre crosses into a tab,
 * so exactly one tab ever looks selected. A horizontal drag across the bar moves the lens with the
 * finger, with one click at each tab it crosses ([SaltboardHaptic.TabCrossing]); releasing ticks
 * ([SaltboardHaptic.TabRelease]), selects the nearest tab and the lens springs there with the
 * finger's velocity, at least [SelectionLens.ReleaseMinSpeed]. Minimising and expanding move both
 * edges with the bar, without stretch. With animations removed (reduced motion) the lens jumps. In
 * RTL the lens is mirrored both when drawn and when dragged.
 *
 * Accessibility matches the M3E bar: a selectable group of `Role.Tab` items with their labels (the
 * lens and the drag are decorative); the caller keeps it expanded while TalkBack is on.
 */
@Composable
internal fun FloatingTabBar(
    current: TopLevelDestination?,
    minimized: Boolean,
    onSelect: (TopLevelDestination) -> Unit,
    onExpand: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val motion = MaterialTheme.motionScheme
    val colors = MaterialTheme.colorScheme
    val density = LocalDensity.current
    val haptics = LocalHapticFeedback.current
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val scope = rememberCoroutineScope()
    val reduceMotion = rememberAnimatorDurationScale() == 0f
    val corners = SaltboardTheme.corners
    val shape = corners.capsule
    val entries = TopLevelDestination.entries
    val selectedIndex = entries.indexOf(current)
    // Drawn over the bar, as TranslucentMaterial.lensColor models it (whose contrast the tests
    // check).
    val lensFill = colors.secondaryContainer.copy(alpha = TranslucentMaterial.LENS_ALPHA)
    val dark = colors.surface.luminance() < 0.5f
    // Narrow phones and large fonts (android/docs/design.md §4.1): a slimmer side inset, and only
    // the selected tab keeps its label.
    val windowWidth = windowWidthDp()
    val fontScale = currentFontScale()
    val sideInset = CompactLayout.floatingTabBarSideInsetDp(windowWidth).dp
    BoxWithConstraints(
        modifier
            .fillMaxWidth()
            .windowInsetsPadding(
                WindowInsets.safeDrawing.only(
                    WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom,
                ),
            )
            .padding(
                start = sideInset,
                end = sideInset,
                bottom = FloatingTabBarDefaults.BottomGap,
            ),
    ) {
        val wide = maxWidth > FloatingTabBarDefaults.MaxWidth
        val itemWidth = FloatingTabBarDefaults.itemWidth(maxWidth, entries.size)
        val targetHeight =
            if (minimized) FloatingTabBarDefaults.MinimizedHeight else FloatingTabBarDefaults.Height
        val height by animateDpAsState(
            targetHeight,
            motion.defaultSpatialSpec(),
            label = "tabBarHeight",
        )
        // Lens geometry in px, from the start of the first tab.
        val itemPx = with(density) { itemWidth.toPx() }
        val minimizedPx = with(density) { FloatingTabBarDefaults.MinimizedItemWidth.toPx() }
        // The least room between a tab's end and its label: how far the lens may overshoot.
        val labels = entries.map { stringResource(it.label) }
        val labelStyle = MaterialTheme.typography.labelMediumEmphasized
        val measurer = rememberTextMeasurer()
        val labelInset = remember(labels, labelStyle, measurer, density, corners, itemWidth) {
            labels.minOf { labelInsetOf(it, labelStyle, measurer, density, corners, itemWidth) }
        }
        val limits = with(density) {
            LensLimits(
                itemPx = itemWidth.toPx(),
                count = entries.size,
                labelInset = labelInset.toPx(),
                endOvershootCap = SelectionLens.EndOvershootCap.toPx(),
                shortStretchCap = SelectionLens.ShortStretchCap.toPx(),
                longStretchCap = SelectionLens.LongStretchCap.toPx(),
                releaseMinSpeed = SelectionLens.ReleaseMinSpeed.toPx(),
            )
        }
        val travelLead = motion.fastSpatialSpec<Float>()
        val travelTrail = motion.defaultSpatialSpec<Float>()
        val target = when {
            selectedIndex < 0 -> null
            minimized -> LensSpan(0f, minimizedPx)
            else -> SelectionLens.resting(selectedIndex, itemPx)
        }
        val lens = remember {
            LensMotion(target ?: LensSpan(0f, 0f), LensLayout(minimized, itemPx))
        }
        // The drag handler outlives recompositions: read the latest selection through these.
        val latestSelected by rememberUpdatedState(selectedIndex)
        val latestOnSelect by rememberUpdatedState(onSelect)
        var dragX by remember { mutableStateOf<Float?>(null) }
        var settles by remember { mutableIntStateOf(0) }
        LaunchedEffect(target, settles, reduceMotion) {
            if (target == null || dragX != null) return@LaunchedEffect
            val resized = lens.relayout(LensLayout(minimized, itemPx))
            val move = when {
                reduceMotion -> LensMove.Snap
                resized -> LensMove.Resize
                else -> LensMove.Travel
            }
            // Launched outside the effect, so a new target interrupts the running springs through
            // Animatable (keeping their velocity) instead of cancelling them (which zeroes it).
            scope.launch { lens.moveTo(target, move, limits, travelLead, travelTrail) }
        }
        // The one tab that looks selected: the tab under the lens's centre (recomposes only when it
        // changes, not every frame of the slide).
        val highlighted by remember(itemPx, entries.size) {
            derivedStateOf {
                SelectionLens.highlightedTab(lens.drawn(), itemPx, entries.size)
            }
        }
        Box(
            Modifier
                .align(if (wide) Alignment.BottomCenter else Alignment.BottomStart)
                .height(height)
                // A soft shadow all around the capsule; no rim or bevel (M3E).
                .dropShadow(shape, FloatingTabBarDefaults.ambientShadow(dark))
                .dropShadow(shape, FloatingTabBarDefaults.keyShadow(dark))
                // The lens never shows outside the bar.
                .clip(shape),
        ) {
            TranslucentBackground(
                shape = shape,
                modifier = Modifier.matchParentSize(),
                style = TranslucentStyle.Floating,
            )
            Row(
                Modifier
                    .fillMaxHeight()
                    .padding(FloatingTabBarDefaults.InnerPadding)
                    .selectableGroup()
                    .pointerInput(minimized, itemPx, entries.size, rtl) {
                        if (minimized) return@pointerInput
                        var dragTab = -1
                        val velocity = VelocityTracker()

                        // Pointer x along the bar's start axis (mirrored in RTL).
                        fun startX(x: Float) =
                            SelectionLens.toStartAxis(x, size.width.toFloat(), rtl)
                        detectHorizontalDragGestures(
                            onDragStart = { offset ->
                                val x = startX(offset.x)
                                dragX = x
                                velocity.resetTracking()
                                dragTab = SelectionLens.nearestTab(x, itemPx, entries.size)
                                scope.launch {
                                    lens.follow(SelectionLens.dragging(x, itemPx, entries.size))
                                }
                            },
                            onHorizontalDrag = { change, _ ->
                                change.consume()
                                val x = startX(change.position.x)
                                dragX = x
                                velocity.addPosition(change.uptimeMillis, Offset(x, 0f))
                                val tab = SelectionLens.nearestTab(x, itemPx, entries.size)
                                if (tab != dragTab) {
                                    dragTab = tab
                                    haptics.perform(SaltboardHaptic.TabCrossing)
                                }
                                scope.launch {
                                    lens.follow(SelectionLens.dragging(x, itemPx, entries.size))
                                }
                            },
                            onDragEnd = {
                                val tab = SelectionLens.nearestTab(
                                    dragX ?: 0f,
                                    itemPx,
                                    entries.size,
                                )
                                dragX = null
                                haptics.perform(SaltboardHaptic.TabRelease)
                                lens.release(velocity.calculateVelocity().x)
                                // One move per release: the new target, or back to the same tab.
                                if (tab != latestSelected) {
                                    latestOnSelect(entries[tab])
                                } else {
                                    settles++
                                }
                            },
                            onDragCancel = {
                                dragX = null
                                settles++
                            },
                        )
                    }
                    .drawBehind {
                        if (target == null) return@drawBehind
                        val drawn = SelectionLens.toPhysical(lens.drawn(), size.width, rtl)
                        drawLensCapsule(drawn.start, drawn.width, lensFill, corners)
                    },
            ) {
                entries.forEachIndexed { index, destination ->
                    val selected = destination == current
                    val width by animateDpAsState(
                        when {
                            !minimized -> itemWidth
                            selected -> FloatingTabBarDefaults.MinimizedItemWidth
                            else -> 0.dp
                        },
                        motion.defaultSpatialSpec(),
                        label = "tabWidth",
                    )
                    if (width > 0.dp) {
                        TranslucentTab(
                            destination = destination,
                            selected = selected,
                            // Minimised, only the selected tab is left, under the lens.
                            underLens = if (minimized) selected else index == highlighted,
                            showLabel = !minimized &&
                                CompactLayout.showNavLabel(
                                    selected,
                                    windowWidth,
                                    fontScale,
                                    entries.size,
                                ),
                            onClick = { if (minimized) onExpand() else onSelect(destination) },
                            lensWidth = itemWidth,
                            modifier = Modifier.width(width).fillMaxHeight(),
                        )
                    }
                }
            }
        }
    }
}

/**
 * Limits of the lens's motion in px: the bar's [count] tabs of [itemPx], the least room between a
 * tab's end and its label ([labelInset]), [SelectionLens.EndOvershootCap],
 * [SelectionLens.ShortStretchCap], [SelectionLens.LongStretchCap] and
 * [SelectionLens.ReleaseMinSpeed] (px/s).
 */
@Immutable
private data class LensLimits(
    val itemPx: Float,
    val count: Int,
    val labelInset: Float,
    val endOvershootCap: Float,
    val shortStretchCap: Float,
    val longStretchCap: Float,
    val releaseMinSpeed: Float,
)

/** What the lens's width follows: the bar minimised or not, and the tab width in px. */
private data class LensLayout(val minimized: Boolean, val itemPx: Float)

/** How the lens gets to a new target. */
private enum class LensMove {
    /** Reduced motion: it jumps. */
    Snap,

    /**
     * The bar minimises, expands or resizes: both edges on `defaultSpatialSpec`, as the tab widths
     * and the bar height, and drawn as they are, so the lens stays on its tab.
     */
    Resize,

    /** A tab change: the leading edge springs ahead, drawn through [SelectionLens.shaped]. */
    Travel,
}

/**
 * The selection lens's motion: one [Animatable] per edge, in px along the bar's start axis.
 *
 * A [LensMove.Travel] puts the leading edge (in the direction of travel) on the fast spatial
 * spring and the trailing edge on the default one; the difference in stiffness makes the trailing
 * edge lag, with no delay, so a new target mid-flight continues from the current position and
 * velocity. [drawn] gives the lens as drawn, with the overshoot and stretch limits of
 * [SelectionLens.shaped] while travelling.
 */
@Stable
private class LensMotion(initial: LensSpan, private var layout: LensLayout) {
    private val start = Animatable(initial.start)
    private val end = Animatable(initial.end)
    private var target by mutableStateOf(initial)
    private var direction by mutableIntStateOf(0)
    private var shaping by mutableStateOf(false)
    private var overshootCap by mutableFloatStateOf(0f)
    private var maxStretch by mutableFloatStateOf(0f)
    private var releaseVelocity = Float.NaN

    /** The lens as drawn now, in start/end px. */
    fun drawn(): LensSpan {
        val raw = LensSpan(start.value, end.value)
        if (!shaping) return raw
        return SelectionLens.shaped(raw, target, direction, overshootCap, maxStretch)
    }

    /** Records [next]; true when it differs from the last one (the next move is a resize). */
    fun relayout(next: LensLayout): Boolean {
        val changed = next != layout
        layout = next
        return changed
    }

    /** Finger velocity at the end of a drag (px/s along the start axis) for the next move. */
    fun release(velocity: Float) {
        releaseVelocity = velocity
    }

    /** Moves to [to] as [move] says; [lead] and [trail] are the springs of a [LensMove.Travel]. */
    suspend fun moveTo(
        to: LensSpan,
        move: LensMove,
        limits: LensLimits,
        lead: FiniteAnimationSpec<Float>,
        trail: FiniteAnimationSpec<Float>,
    ) {
        val from = drawn()
        val travel = SelectionLens.travelDirection(from, to)
        val fling = releaseVelocity
        releaseVelocity = Float.NaN
        val released = SelectionLens.releaseVelocity(fling, travel, limits.releaseMinSpeed)
        val startVelocity = if (fling.isNaN()) start.velocity else released
        val endVelocity = if (fling.isNaN()) end.velocity else released
        // Continue from what is drawn, so a new target or a new kind of move never jumps.
        start.snapTo(if (move == LensMove.Snap) to.start else from.start)
        end.snapTo(if (move == LensMove.Snap) to.end else from.end)
        target = to
        direction = travel
        overshootCap = SelectionLens.overshootCap(
            SelectionLens.nearestTab(to.center, limits.itemPx, limits.count),
            limits.count,
            travel,
            limits.labelInset,
            limits.endOvershootCap,
        )
        maxStretch = SelectionLens.maxStretch(
            to.width,
            SelectionLens.jumpTabs(from, to, limits.itemPx),
            limits.shortStretchCap,
            limits.longStretchCap,
        )
        shaping = move == LensMove.Travel
        if (move == LensMove.Snap) return
        val endLeads = direction >= 0
        val startSpec = if (move == LensMove.Travel && !endLeads) lead else trail
        val endSpec = if (move == LensMove.Travel && endLeads) lead else trail
        coroutineScope {
            launch { start.animateTo(to.start, startSpec, startVelocity) }
            launch { end.animateTo(to.end, endSpec, endVelocity) }
        }
    }

    /** Jumps to [span] under the finger (a drag moves the lens 1:1, drawn as it is). */
    suspend fun follow(span: LensSpan) {
        shaping = false
        start.snapTo(span.start)
        end.snapTo(span.end)
    }
}

/**
 * [FloatingTabBarDefaults.labelInset] of the tab labelled [label] in [style]: the icon and label
 * are centred together, so the label spans (icon − h) / 2 to (icon + h) / 2 from the pill's centre
 * line.
 */
private fun labelInsetOf(
    label: String,
    style: TextStyle,
    measurer: TextMeasurer,
    density: Density,
    corners: SaltboardCorners,
    lensWidth: Dp,
): Dp = with(density) {
    val height = measurer.measure(label, style, maxLines = 1).size.height.toDp()
    FloatingTabBarDefaults.labelInset(
        radius = FloatingTabBarDefaults.LensHeight / 2,
        labelOffset = (FloatingTabBarDefaults.IconSize - height) / 2,
        labelHeight = height,
        corners = corners,
        width = lensWidth,
    )
}

/**
 * The flat selection lens: a tonal [fill] capsule [start] px from the left, [width] px wide, with
 * the app's [corners].
 */
private fun DrawScope.drawLensCapsule(
    start: Float,
    width: Float,
    fill: Color,
    corners: SaltboardCorners,
) {
    if (width <= 0f) return
    val lensSize = Size(width, size.height)
    val radius = minOf(lensSize.width, lensSize.height) / 2
    corners.fillRoundRect(this, fill, Offset(start, 0f), lensSize, radius)
}

/**
 * One tab. [selected] is the navigation state (semantics); [underLens] is the look (filled icon,
 * `onSecondaryContainer` on the lens with the emphasized label style), switched at once with the
 * lens, never crossfaded, so only one tab looks selected. Other tabs use full-strength `onSurface`
 * (vibrancy). TranslucentMaterialTest checks both against the glass and the lens. Only the press
 * ripple is clipped to the pill's capsule; the icon and label are not, so at large fonts a label
 * may sit slightly over the curve ([FloatingTabBarDefaults.LabelMaxInset]) but its glyphs are never
 * cut.
 */
@Composable
private fun TranslucentTab(
    destination: TopLevelDestination,
    selected: Boolean,
    underLens: Boolean,
    showLabel: Boolean,
    onClick: () -> Unit,
    lensWidth: Dp,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val motion = MaterialTheme.motionScheme
    val corners = SaltboardTheme.corners
    val label = stringResource(destination.label)
    val emphasized = MaterialTheme.typography.labelMediumEmphasized
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    val labelInset = remember(label, emphasized, measurer, density, corners, lensWidth) {
        labelInsetOf(label, emphasized, measurer, density, corners, lensWidth)
    }
    val content = if (underLens) colors.onSecondaryContainer else colors.onSurface
    val interactions = remember { MutableInteractionSource() }
    Box(
        modifier
            // The tab's own rectangle: content never spills into a neighbour while the bar
            // minimises (tab widths shrink to 0).
            .clipToBounds()
            .selectable(
                selected = selected,
                interactionSource = interactions,
                indication = null,
                role = Role.Tab,
                onClick = onClick,
            )
            // Minimised, the label is hidden: keep the tab's name for screen readers and Switch
            // Access.
            .then(if (showLabel) Modifier else Modifier.semantics { contentDescription = label }),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Icon(
                if (underLens) destination.selectedIcon else destination.icon,
                contentDescription = null,
                tint = content,
                modifier = Modifier.size(FloatingTabBarDefaults.IconSize),
            )
            AnimatedVisibility(
                visible = showLabel,
                enter =
                    fadeIn(motion.defaultEffectsSpec()) +
                        expandVertically(motion.defaultSpatialSpec()),
                exit =
                    fadeOut(motion.defaultEffectsSpec()) +
                        shrinkVertically(motion.defaultSpatialSpec()),
            ) {
                Text(
                    label,
                    style = if (underLens) {
                        emphasized
                    } else {
                        MaterialTheme.typography.labelMedium
                    },
                    color = content,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    // Only the label is inset: the icon sits in the pill's straight middle.
                    modifier = Modifier.padding(horizontal = labelInset),
                )
            }
        }
        // The press ripple, alone clipped to the pill's capsule.
        Box(
            Modifier
                .matchParentSize()
                .clip(corners.capsule)
                .indication(interactions, LocalIndication.current),
        )
    }
}
