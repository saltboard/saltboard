// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.navigation

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.border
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
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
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
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.traversalIndex
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import io.github.saltboard.core.ui.haptics.SaltboardHaptic
import io.github.saltboard.core.ui.haptics.perform
import io.github.saltboard.core.ui.motion.rememberAnimatorDurationScale
import io.github.saltboard.core.ui.theme.SaltboardTheme
import io.github.saltboard.core.ui.translucent.LensSpan
import io.github.saltboard.core.ui.translucent.LocalTranslucentQuality
import io.github.saltboard.core.ui.translucent.SelectionLens
import io.github.saltboard.core.ui.translucent.TranslucentBackground
import io.github.saltboard.core.ui.translucent.TranslucentMaterial
import io.github.saltboard.core.ui.translucent.TranslucentQuality
import io.github.saltboard.core.ui.translucent.TranslucentStyle
import kotlinx.coroutines.launch

/**
 * Floating tab bar: a capsule that floats above the content, inset from the screen edges, on the
 * translucent material, with a thin, quiet edge and a soft shadow around it. With the system's high
 * contrast settings it is opaque with a strong edge. It always shows all tabs with their whole
 * labels, all in one size ([FloatingTabBarLayout]).
 *
 * The selected tab lies on a *lens*: an opaque pill in `primary`
 * ([FloatingTabBarDefaults.InnerPadding] inside the bar, concentric) behind the whole button; its
 * icon is filled and its icon and label are `onPrimary`. The bar and the lens are flat (no sheen or
 * bevel). The capsule, the lens and the tabs' ripples always have circular corners, whatever the
 * corner style ([FloatingTabBarDefaults.Corners]). On a tab change the lens springs to the new tab:
 * its leading edge leaves first, so the pill stretches, overshoots up to the room before the next
 * label and settles ([SelectionLens], [LensMotion]); tabs switch to their selected look (filled
 * icon, colours) when the lens's centre crosses into a tab, so exactly one tab ever looks selected.
 * A horizontal drag across the bar moves the lens with the finger ([lensDrag]). With animations
 * removed (reduced motion) the lens jumps. In RTL the lens is mirrored both when drawn and when
 * dragged.
 *
 * Accessibility matches the M3E bar: a selectable group of `Role.Tab` items named by their visible
 * labels, read after the screen's content; the lens and the drag are decorative.
 */
@Composable
internal fun FloatingTabBar(
    current: TopLevelDestination?,
    layout: FloatingTabBarLayout,
    onSelect: (TopLevelDestination) -> Unit,
    modifier: Modifier = Modifier,
) {
    BoxWithConstraints(
        modifier
            .fillMaxWidth()
            .windowInsetsPadding(
                WindowInsets.safeDrawing.only(
                    WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom,
                ),
            )
            .padding(
                start = layout.sideInset,
                end = layout.sideInset,
                bottom = FloatingTabBarDefaults.BottomGap,
            )
            // The bar lies over the screen, whose content comes first.
            .semantics {
                isTraversalGroup = true
                traversalIndex = 1f
            },
        contentAlignment = Alignment.BottomCenter,
    ) {
        val colors = MaterialTheme.colorScheme
        val dark = colors.surface.luminance() < 0.5f
        val shape = FloatingTabBarDefaults.BarShape
        // With the system's high contrast settings the strong edge that cards have, too. It reaches
        // 3:1 only against an opaque bar, so nothing shows through then.
        val strongEdge = SaltboardTheme.cardBorder
        val quality =
            if (strongEdge == null) LocalTranslucentQuality.current else TranslucentQuality.Opaque
        val edge = strongEdge ?: BorderStroke(
            FloatingTabBarDefaults.EdgeWidth,
            TranslucentMaterial.edgeColor(colors.outline, colors.outlineVariant),
        )
        val itemWidth =
            FloatingTabBarDefaults.itemWidth(maxWidth, TopLevelDestination.entries.size)
        Box(
            Modifier
                .height(layout.height)
                .dropShadow(shape, FloatingTabBarDefaults.ambientShadow(dark))
                .dropShadow(shape, FloatingTabBarDefaults.keyShadow(dark))
                // The lens never shows outside the bar.
                .clip(shape)
                .border(edge, shape),
        ) {
            TranslucentBackground(
                shape = shape,
                modifier = Modifier.matchParentSize(),
                style = TranslucentStyle.Floating,
                quality = quality,
            )
            Tabs(current, itemWidth, layout.labelStyle, onSelect)
        }
    }
}

/** The tabs, [itemWidth] wide each, over the lens that marks the [current] one. */
@Composable
private fun Tabs(
    current: TopLevelDestination?,
    itemWidth: Dp,
    labelStyle: TextStyle,
    onSelect: (TopLevelDestination) -> Unit,
) {
    val motion = MaterialTheme.motionScheme
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val scope = rememberCoroutineScope()
    val reduceMotion = rememberAnimatorDurationScale() == 0f
    val entries = TopLevelDestination.entries
    val tapTab = tabTap(current, onSelect)
    val selectedIndex = entries.indexOf(current)
    // Lens geometry in px, from the start of the first tab.
    val limits = lensLimits(itemWidth, entries.size)
    val itemPx = limits.itemPx
    val travelLead = motion.fastSpatialSpec<Float>()
    val travelTrail = motion.defaultSpatialSpec<Float>()
    val target = if (selectedIndex < 0) null else SelectionLens.resting(selectedIndex, itemPx)
    val lens = remember { LensMotion(target ?: LensSpan(0f, 0f), itemPx) }
    val drag = remember { LensDrag() }
    LaunchedEffect(target, drag.settles, reduceMotion) {
        if (target == null || drag.x != null) return@LaunchedEffect
        val resized = lens.relayout(itemPx)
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
        derivedStateOf { SelectionLens.highlightedTab(lens.drawn(), itemPx, entries.size) }
    }
    val lensFill = MaterialTheme.colorScheme.primary
    Row(
        Modifier
            .fillMaxHeight()
            .padding(FloatingTabBarDefaults.InnerPadding)
            .selectableGroup()
            .lensDrag(drag, lens, itemPx, selectedIndex) { onSelect(entries[it]) }
            .drawBehind {
                if (target == null) return@drawBehind
                val drawn = SelectionLens.toPhysical(lens.drawn(), size.width, rtl)
                drawLens(drawn.start, drawn.width, lensFill)
            },
    ) {
        entries.forEachIndexed { index, destination ->
            FloatingTab(
                destination = destination,
                selected = destination == current,
                underLens = index == highlighted,
                labelStyle = labelStyle,
                onClick = { tapTab(destination) },
                modifier = Modifier.width(itemWidth).fillMaxHeight(),
            )
        }
    }
}

/** The lens's limits in px for [count] tabs of [itemWidth]. */
@Composable
private fun lensLimits(itemWidth: Dp, count: Int): LensLimits = with(LocalDensity.current) {
    LensLimits(
        itemPx = itemWidth.toPx(),
        count = count,
        labelInset = FloatingTabBarDefaults.LabelInset.toPx(),
        endOvershootCap = SelectionLens.EndOvershootCap.toPx(),
        shortStretchCap = SelectionLens.ShortStretchCap.toPx(),
        longStretchCap = SelectionLens.LongStretchCap.toPx(),
        releaseMinSpeed = SelectionLens.ReleaseMinSpeed.toPx(),
    )
}

/** A drag along the bar: where the finger is, and a count of releases that keep the tab. */
@Stable
private class LensDrag {
    /** The finger, px along the bar's start axis; null when none drags. */
    var x by mutableStateOf<Float?>(null)

    /** Grows when a drag ends on the tab it started from, so the lens springs back. */
    var settles by mutableIntStateOf(0)
}

/**
 * Moves [lens] with a finger dragged across the tabs of [itemPx] px, with one click at each tab it
 * crosses ([SaltboardHaptic.TabCrossing]). Releasing ticks ([SaltboardHaptic.TabRelease]) and
 * selects the nearest tab ([onSelect], by index) unless it is the [selected] one; the lens springs
 * there with the finger's velocity, at least [SelectionLens.ReleaseMinSpeed].
 */
@Composable
private fun Modifier.lensDrag(
    drag: LensDrag,
    lens: LensMotion,
    itemPx: Float,
    selected: Int,
    onSelect: (Int) -> Unit,
): Modifier {
    val haptics = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val count = TopLevelDestination.entries.size
    // The handler outlives recompositions: it reads the latest selection through these.
    val latestSelected by rememberUpdatedState(selected)
    val latestOnSelect by rememberUpdatedState(onSelect)
    return pointerInput(itemPx, count, rtl) {
        var dragTab = -1
        val velocity = VelocityTracker()

        // Pointer x along the bar's start axis (mirrored in RTL).
        fun startX(x: Float) = SelectionLens.toStartAxis(x, size.width.toFloat(), rtl)

        fun follow(x: Float) {
            drag.x = x
            scope.launch { lens.follow(SelectionLens.dragging(x, itemPx, count)) }
        }
        detectHorizontalDragGestures(
            onDragStart = { offset ->
                val x = startX(offset.x)
                velocity.resetTracking()
                dragTab = SelectionLens.nearestTab(x, itemPx, count)
                follow(x)
            },
            onHorizontalDrag = { change, _ ->
                change.consume()
                val x = startX(change.position.x)
                velocity.addPosition(change.uptimeMillis, Offset(x, 0f))
                val tab = SelectionLens.nearestTab(x, itemPx, count)
                if (tab != dragTab) {
                    dragTab = tab
                    haptics.perform(SaltboardHaptic.TabCrossing)
                }
                follow(x)
            },
            onDragEnd = {
                val tab = SelectionLens.nearestTab(drag.x ?: 0f, itemPx, count)
                drag.x = null
                haptics.perform(SaltboardHaptic.TabRelease)
                lens.release(velocity.calculateVelocity().x)
                // One move per release: the new target, or back to the same tab.
                if (tab != latestSelected) latestOnSelect(tab) else drag.settles++
            },
            onDragCancel = {
                drag.x = null
                drag.settles++
            },
        )
    }
}

/**
 * One tab. [selected] is the navigation state (semantics); [underLens] is the look (filled icon,
 * `onPrimary` on the lens), switched at once with the lens, never crossfaded, so only one tab looks
 * selected. Other tabs use full-strength `onSurface` (vibrancy). TranslucentMaterialTest checks
 * both against the bar and the lens.
 */
@Composable
private fun FloatingTab(
    destination: TopLevelDestination,
    selected: Boolean,
    underLens: Boolean,
    labelStyle: TextStyle,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val content = if (underLens) colors.onPrimary else colors.onSurface
    // The ripple (press, keyboard focus) takes the content colour, too.
    CompositionLocalProvider(LocalContentColor provides content) {
        Column(
            modifier
                .clip(FloatingTabBarDefaults.PillShape)
                .selectable(selected = selected, role = Role.Tab, onClick = onClick),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            // A light ring lifts the profile picture off a dark pill; a light pill needs none.
            val darkPill = colors.primary.luminance() < colors.onPrimary.luminance()
            TabIcon(
                destination,
                underLens,
                FloatingTabBarDefaults.IconSize,
                pictureRing = if (underLens && darkPill) colors.onPrimary else null,
            )
            TabLabel(
                stringResource(destination.label),
                labelStyle,
                Modifier.padding(horizontal = FloatingTabBarDefaults.LabelInset),
            )
        }
    }
}
