// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.navigation

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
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
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.saltboard.core.ui.CompactLayout
import io.github.saltboard.core.ui.currentFontScale
import io.github.saltboard.core.ui.glass.GlassBackground
import io.github.saltboard.core.ui.glass.GlassMaterial
import io.github.saltboard.core.ui.glass.GlassStyle
import io.github.saltboard.core.ui.glass.LensSpan
import io.github.saltboard.core.ui.glass.SelectionLens
import io.github.saltboard.core.ui.vibe.rememberAnimatorDurationScale
import io.github.saltboard.core.ui.windowWidthDp
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch

/** Sizes of the floating glass tab bar (docs/floating-bar.md). */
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

    /** The bar never gets wider than this on large screens (it is centred there). */
    val MaxWidth = 560.dp

    /** Room screens keep free above the navigation bar: bar + gap below + gap above. */
    val Clearance = Height + BottomGap + 8.dp
}

/**
 * Floating tab bar: a capsule that floats above the content, inset from the screen edges, on
 * the glass material. Scrolling on minimises it to the selected tab ([minimized]); tapping that tab
 * or scrolling back expands it.
 *
 * The selected tab sits under a *lens*: a soft translucent tonal pill ([GlassMaterial.lensColor],
 * `secondaryContainer` as the M3 navigation indicator; a capsule [FloatingTabBarDefaults.InnerPadding]
 * inside the bar, concentric) behind the whole button; its icon is filled and its icon and label
 * are `onSecondaryContainer`, the label emphasized. The bar and the lens are flat (no rim, sheen
 * or bevel); the bar has only a very soft ambient shadow. On a tab change it slides, one tab
 * wide, to the new tab on a calm spring without overshoot ([SelectionLens]); tabs switch to their
 * selected look (filled icon, colours) when the lens's centre crosses into a tab, so exactly one
 * tab ever looks selected. A horizontal drag across the bar moves the lens with the finger, ticking
 * at each tab; releasing selects the nearest tab. With animations removed (reduced motion) the
 * lens jumps.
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
    val scope = rememberCoroutineScope()
    val reduceMotion = rememberAnimatorDurationScale() == 0f
    val shape = RoundedCornerShape(percent = 50)
    val entries = TopLevelDestination.entries
    val selectedIndex = entries.indexOf(current)
    // Drawn over the bar, as GlassMaterial.lensColor models it (whose contrast the tests check).
    val lensFill = colors.secondaryContainer.copy(alpha = GlassMaterial.LENS_ALPHA)
    // Narrow phones and large fonts (android/docs/design.md §4.1): a slimmer side inset, and only
    // the selected tab keeps its label.
    val windowWidth = windowWidthDp()
    val fontScale = currentFontScale()
    val sideInset = CompactLayout.floatingBarSideInsetDp(windowWidth).dp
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
        val barWidth = if (wide) FloatingTabBarDefaults.MaxWidth else maxWidth
        val itemWidth = (barWidth - FloatingTabBarDefaults.InnerPadding * 2) / entries.size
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
        val target = when {
            selectedIndex < 0 -> null
            minimized -> LensSpan(0f, minimizedPx)
            else -> SelectionLens.resting(selectedIndex, itemPx)
        }
        val lens = remember { LensMotion(target ?: LensSpan(0f, 0f)) }
        // The drag handler outlives recompositions: read the latest selection through these.
        val latestSelected by rememberUpdatedState(selectedIndex)
        val latestOnSelect by rememberUpdatedState(onSelect)
        var dragX by remember { mutableStateOf<Float?>(null) }
        var settles by remember { mutableIntStateOf(0) }
        LaunchedEffect(target, settles, reduceMotion) {
            if (target == null || dragX != null) return@LaunchedEffect
            lens.moveTo(target, animate = !reduceMotion)
        }
        // The one tab that looks selected: the tab under the lens's centre (recomposes only when it
        // changes, not every frame of the slide).
        val highlighted by remember(itemPx, entries.size) {
            derivedStateOf {
                SelectionLens.highlightedTab(lens.start.value, itemPx, entries.size)
            }
        }
        Box(
            Modifier
                .align(if (wide) Alignment.BottomCenter else Alignment.BottomStart)
                .height(height)
                // A very soft ambient shadow; no rim or bevel (M3E).
                .shadow(
                    elevation = 12.dp,
                    shape = shape,
                    clip = false,
                    ambientColor = Color.Black.copy(alpha = 0.12f),
                    spotColor = Color.Black.copy(alpha = 0.14f),
                )
                // The lens never shows outside the bar.
                .clip(shape),
        ) {
            GlassBackground(
                shape = shape,
                modifier = Modifier.matchParentSize(),
                style = GlassStyle.Floating,
            )
            Row(
                Modifier
                    .fillMaxHeight()
                    .padding(FloatingTabBarDefaults.InnerPadding)
                    .selectableGroup()
                    .pointerInput(minimized, itemPx, entries.size) {
                        if (minimized) return@pointerInput
                        var dragTab = -1
                        detectHorizontalDragGestures(
                            onDragStart = { offset ->
                                dragX = offset.x
                                dragTab = SelectionLens.nearestTab(offset.x, itemPx, entries.size)
                                scope.launch {
                                    lens.follow(
                                        SelectionLens.dragging(offset.x, itemPx, entries.size),
                                    )
                                }
                            },
                            onHorizontalDrag = { change, dragAmount ->
                                change.consume()
                                val x = (dragX ?: change.position.x) + dragAmount
                                dragX = x
                                val tab = SelectionLens.nearestTab(x, itemPx, entries.size)
                                if (tab != dragTab) {
                                    dragTab = tab
                                    haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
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
                                haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
                                settles++
                                if (tab != latestSelected) latestOnSelect(entries[tab])
                            },
                            onDragCancel = {
                                dragX = null
                                settles++
                            },
                        )
                    }
                    .drawBehind {
                        if (target == null) return@drawBehind
                        drawLensCapsule(
                            start = lens.start.value,
                            width = lens.width.value,
                            fill = lensFill,
                        )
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
                        GlassTab(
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
                            modifier = Modifier.width(width).fillMaxHeight(),
                        )
                    }
                }
            }
        }
    }
}

/**
 * The selection lens's motion: its start (px, from the first tab) and its width, which changes
 * only when the bar minimises or resizes; both on one calm spring ([SelectionLens.STIFFNESS]).
 */
@Stable
private class LensMotion(initial: LensSpan) {
    val start = Animatable(initial.start)
    val width = Animatable(initial.width)

    private val spec = spring<Float>(
        dampingRatio = SelectionLens.DAMPING_RATIO,
        stiffness = SelectionLens.STIFFNESS,
    )

    /** Slides to [target], or jumps there without [animate] (reduced motion). */
    suspend fun moveTo(target: LensSpan, animate: Boolean) {
        if (!animate) {
            start.snapTo(target.start)
            width.snapTo(target.width)
            return
        }
        coroutineScope {
            launch { start.animateTo(target.start, spec) }
            launch { width.animateTo(target.width, spec) }
        }
    }

    /** Jumps to [span] under the finger (a drag moves the lens 1:1). */
    suspend fun follow(span: LensSpan) {
        start.snapTo(span.start)
        width.snapTo(span.width)
    }
}

/** The flat selection lens: a tonal [fill] capsule from [start] px over [width] px. */
private fun DrawScope.drawLensCapsule(start: Float, width: Float, fill: Color) {
    if (width <= 0f) return
    val lensSize = Size(width, size.height)
    val radius = CornerRadius(minOf(lensSize.width, lensSize.height) / 2)
    drawRoundRect(fill, Offset(start, 0f), lensSize, radius)
}

/**
 * One tab. [selected] is the navigation state (semantics); [underLens] is the look (filled icon,
 * `onSecondaryContainer` on the lens with the emphasized label style), switched at once with the
 * lens, never crossfaded, so only one tab looks selected. Other tabs use full-strength `onSurface`
 * (vibrancy). GlassMaterialTest checks both against the glass and the lens.
 */
@Composable
private fun GlassTab(
    destination: TopLevelDestination,
    selected: Boolean,
    underLens: Boolean,
    showLabel: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val motion = MaterialTheme.motionScheme
    val label = stringResource(destination.label)
    val content = if (underLens) colors.onSecondaryContainer else colors.onSurface
    Box(
        modifier
            .clipToBounds()
            .clip(RoundedCornerShape(percent = 50))
            .selectable(selected = selected, onClick = onClick, role = Role.Tab)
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
                        MaterialTheme.typography.labelMediumEmphasized
                    } else {
                        MaterialTheme.typography.labelMedium
                    },
                    color = content,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}
