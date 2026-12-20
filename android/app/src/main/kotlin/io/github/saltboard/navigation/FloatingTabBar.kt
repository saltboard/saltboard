// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.navigation

import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.draw.dropShadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import io.github.saltboard.R
import io.github.saltboard.core.ui.CompactLayout
import io.github.saltboard.core.ui.art.rememberAnimatorDurationScale
import io.github.saltboard.core.ui.currentFontScale
import io.github.saltboard.core.ui.haptics.SaltboardHaptic
import io.github.saltboard.core.ui.haptics.perform
import io.github.saltboard.core.ui.theme.SaltboardCorners
import io.github.saltboard.core.ui.theme.SaltboardTheme
import io.github.saltboard.core.ui.touchOutset
import io.github.saltboard.core.ui.translucent.LensSpan
import io.github.saltboard.core.ui.translucent.SelectionLens
import io.github.saltboard.core.ui.translucent.TranslucentBackground
import io.github.saltboard.core.ui.translucent.TranslucentMaterial
import io.github.saltboard.core.ui.translucent.TranslucentStyle
import io.github.saltboard.core.ui.windowWidthDp
import kotlinx.coroutines.launch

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
 * lens and the drag are decorative); the caller keeps it expanded while TalkBack or another
 * accessibility tool is on. Minimised, the whole capsule is the one tab's touch target.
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
    val showTabs = stringResource(R.string.nav_show_tabs)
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
            labels.minOf { density.labelInsetOf(it, labelStyle, measurer, corners, itemWidth) }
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
                            // Minimised, a tap expands the bar: say so to accessibility services.
                            onClickLabel = if (minimized) showTabs else null,
                            lensWidth = itemWidth,
                            // Minimised, the one tab is the whole capsule's touch target (#246).
                            hitOutset = if (minimized && selected) {
                                FloatingTabBarDefaults.InnerPadding
                            } else {
                                0.dp
                            },
                            modifier = Modifier.width(width).fillMaxHeight(),
                        )
                    }
                }
            }
        }
    }
}

/**
 * One tab. [selected] is the navigation state (semantics); [underLens] is the look (filled icon,
 * `onSecondaryContainer` on the lens with the emphasized label style), switched at once with the
 * lens, never crossfaded, so only one tab looks selected. Other tabs use full-strength `onSurface`
 * (vibrancy). TranslucentMaterialTest checks both against the glass and the lens. Only the press
 * ripple is clipped to the pill's capsule; the icon and label are not, so at large fonts a label
 * may sit slightly over the curve ([FloatingTabBarDefaults.LabelMaxInset]) but its glyphs are never
 * cut. [onClickLabel] names what a tap does when it is not selecting the tab (minimised: show all
 * tabs). Its touch target and accessibility bounds reach [hitOutset] past its drawn rectangle
 * ([touchOutset]): minimised, the bar's inner padding, so the 68 × 52 dp capsule the user sees is
 * all one tab (≥ 48 dp both ways); expanded, none, so tabs never overlap.
 */
@Composable
private fun TranslucentTab(
    destination: TopLevelDestination,
    selected: Boolean,
    underLens: Boolean,
    showLabel: Boolean,
    onClick: () -> Unit,
    onClickLabel: String?,
    lensWidth: Dp,
    hitOutset: Dp,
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
        density.labelInsetOf(label, emphasized, measurer, corners, lensWidth)
    }
    val content = if (underLens) colors.onSecondaryContainer else colors.onSurface
    val interactions = remember { MutableInteractionSource() }
    Box(
        modifier
            .touchOutset(hitOutset)
            // Before `selectable`, whose unlabelled click action it overrides: on one node the
            // outer modifier's semantics win.
            .then(
                if (onClickLabel == null) {
                    Modifier
                } else {
                    Modifier.semantics {
                        onClick(label = onClickLabel) {
                            onClick()
                            true
                        }
                    }
                },
            )
            .selectable(
                selected = selected,
                interactionSource = interactions,
                indication = null,
                role = Role.Tab,
                onClick = onClick,
            )
            // Minimised, the label is hidden: keep the tab's name for screen readers and Switch
            // Access.
            .then(if (showLabel) Modifier else Modifier.semantics { contentDescription = label })
            .padding(hitOutset)
            // The tab's own rectangle: content never spills into a neighbour while the bar
            // minimises (tab widths shrink to 0).
            .clipToBounds(),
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

/**
 * [FloatingTabBarDefaults.labelInset] of the tab labelled [label] in [style]: the icon and label
 * are centred together, so the label spans (icon − h) / 2 to (icon + h) / 2 from the pill's centre
 * line.
 */
private fun Density.labelInsetOf(
    label: String,
    style: TextStyle,
    measurer: TextMeasurer,
    corners: SaltboardCorners,
    lensWidth: Dp,
): Dp {
    val height = measurer.measure(label, style, maxLines = 1).size.height.toDp()
    return FloatingTabBarDefaults.labelInset(
        radius = FloatingTabBarDefaults.LensHeight / 2,
        labelOffset = (FloatingTabBarDefaults.IconSize - height) / 2,
        labelHeight = height,
        corners = corners,
        width = lensWidth,
    )
}
