// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

@file:OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalMaterial3Api::class)

package io.github.saltboard.core.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.DropdownMenuGroup
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.DropdownMenuPopup
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuDefaults
import androidx.compose.material3.MenuGroupShapes
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarScrollBehavior
import androidx.compose.material3.Typography
import androidx.compose.material3.contentColorFor
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.PullToRefreshDefaults
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.material3.toPath
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Matrix
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.graphics.shapes.Morph
import androidx.graphics.shapes.RoundedPolygon
import androidx.graphics.shapes.pill
import io.github.saltboard.core.metric.ActivityGroup
import io.github.saltboard.core.ui.art.SportMotif
import io.github.saltboard.core.ui.art.SurfWave
import io.github.saltboard.core.ui.art.SurfWaveStyle
import io.github.saltboard.core.ui.art.drawGlyphAccent
import io.github.saltboard.core.ui.art.typeIcon
import io.github.saltboard.core.ui.theme.SaltboardCorners
import io.github.saltboard.core.ui.theme.SaltboardTheme
import io.github.saltboard.core.ui.theme.icon
import io.github.saltboard.core.ui.translucent.LocalTranslucentChrome

/*
 * M3 Expressive wrappers (design.md §12).
 *
 * This is the ONLY file in the app that opts into ExperimentalMaterial3ExpressiveApi (the pull-to-refresh
 * loading-indicator colors, MaterialShapes, RoundedPolygon.toShape, Morph.toPath; the M3E menu wrappers live
 * here too so a menu API change also touches one file). Screens call these wrappers instead, so an API
 * change in material3 touches one file (design.md checklist 16).
 *
 * Loading is the app's own "board riding a wave" animation (SurfWave, design.md "Surf art") in the M3E loading
 * indicator slots: same sizes, containers and colors as LoadingIndicator / ContainedLoadingIndicator / the pull-to-refresh
 * LoadingIndicator / LinearWavyProgressIndicator, motion from MaterialTheme.motionScheme, indeterminate progress
 * semantics, a still frame with "Remove animations".
 */

// ---------------------------------------------------------------- loading

/** Uncontained loading indicator (a board riding a wave, 48 dp by default). Use inside buttons and small inline slots. */
@Composable
fun SaltboardLoadingIndicator(modifier: Modifier = Modifier, color: Color = Color.Unspecified) {
    SurfWave(
        modifier = modifier.size(48.dp),
        color = if (color == Color.Unspecified) MaterialTheme.colorScheme.primary else color,
    )
}

/** Contained loading indicator (the wave in a 48 dp primaryContainer circle): first load of a screen and "load more" rows. */
@Composable
fun SaltboardContainedLoadingIndicator(modifier: Modifier = Modifier) {
    Box(
        modifier
            .size(48.dp)
            .clip(SaltboardCorners.Circle)
            .background(MaterialTheme.colorScheme.primaryContainer),
    ) {
        SurfWave(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.onPrimaryContainer)
    }
}

// ---------------------------------------------------------------- refresh

/**
 * Pull-to-refresh with the M3E morphing-shape indicator. Fires one
 * `GestureThresholdActivate` haptic when the pull crosses the refresh threshold.
 *
 * @param indicatorTopPadding pushes the indicator down, e.g. below a map drawn under the status bar.
 * @param topBarScroll a top bar that leaves with the content ([rememberTopBarScroll]): a drag down
 *   at the top of the list brings it back first and pulls after that.
 */
@Composable
fun SaltboardPullToRefreshBox(
    isRefreshing: Boolean,
    onRefresh: () -> Unit,
    modifier: Modifier = Modifier,
    indicatorTopPadding: Dp = 0.dp,
    topBarScroll: TopAppBarScrollBehavior? = null,
    content: @Composable BoxScope.() -> Unit,
) {
    val state = rememberPullToRefreshState()
    val haptics = LocalHapticFeedback.current
    val chromeTop = LocalTranslucentChrome.current.top
    val refreshing by rememberUpdatedState(isRefreshing)
    val pastThreshold by remember(state) { derivedStateOf { state.distanceFraction >= 1f } }
    LaunchedEffect(pastThreshold) {
        if (pastThreshold &&
            !refreshing
        ) {
            haptics.performHapticFeedback(HapticFeedbackType.GestureThresholdActivate)
        }
    }
    PullToRefreshBox(
        isRefreshing = isRefreshing,
        onRefresh = onRefresh,
        modifier = modifier,
        state = state,
        indicator = {
            // The M3E pull-to-refresh container (IndicatorBox: follows the pull, elevation, clip) as a 56 x 40 dp pill,
            // with the wave inside: pulling raises the wave and the board, refreshing rides it.
            PullToRefreshDefaults.IndicatorBox(
                state = state,
                isRefreshing = isRefreshing,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    // Translucent bars: content runs under the top bar, so the indicator starts
                    // below it.
                    .padding(top = indicatorTopPadding + chromeTop)
                    .size(width = 56.dp, height = 40.dp),
                shape = SaltboardTheme.corners.capsule,
                containerColor = PullToRefreshDefaults.loadingIndicatorContainerColor,
                elevation = PullToRefreshDefaults.LoadingIndicatorElevation,
            ) {
                val color = PullToRefreshDefaults.loadingIndicatorColor
                Crossfade(
                    targetState = isRefreshing,
                    animationSpec = MaterialTheme.motionScheme.defaultEffectsSpec(),
                ) { refreshing ->
                    if (refreshing) {
                        SurfWave(Modifier.fillMaxSize(), color = color)
                    } else {
                        SurfWave(
                            modifier = Modifier
                                .fillMaxSize()
                                .clearAndSetSemantics {
                                    val progress = state.distanceFraction
                                    if (progress >
                                        0f
                                    ) {
                                        progressBarRangeInfo =
                                            ProgressBarRangeInfo(progress.coerceIn(0f, 1f), 0f..1f)
                                    }
                                },
                            color = color,
                            progress = { state.distanceFraction },
                        )
                    }
                }
            }
        },
    ) {
        Box(Modifier.fillMaxSize().scrollsTopBar(topBarScroll), content = content)
    }
}

/**
 * Background refresh bar: a board riding a full-width wavy line (the LinearWavyProgressIndicator slot and
 * colors: primary on a secondaryContainer track) under the top bar while cached data is shown and the network request runs. Not for user pulls (those show the pull-to-refresh indicator only). Fades with
 * the motion scheme's effects spec.
 */
@Composable
fun SaltboardRefreshBar(visible: Boolean, modifier: Modifier = Modifier) {
    val motion = MaterialTheme.motionScheme
    AnimatedVisibility(
        visible = visible,
        // Translucent bars: content runs under the top bar, so the bar sits below it.
        modifier = modifier.padding(top = LocalTranslucentChrome.current.top).fillMaxWidth(),
        enter = fadeIn(motion.defaultEffectsSpec<Float>()),
        exit = fadeOut(motion.defaultEffectsSpec<Float>()),
    ) {
        SurfWave(
            modifier = Modifier.fillMaxWidth().height(16.dp),
            style = SurfWaveStyle.Bar,
            color = MaterialTheme.colorScheme.primary,
            trackColor = MaterialTheme.colorScheme.secondaryContainer,
        )
    }
}

// ---------------------------------------------------------------- shapes

/** Shapes from `MaterialShapes` that screens may use, without opting into the experimental API themselves. */
enum class SaltboardShape {
    Cookie4,
    Cookie9,
    Cookie12,
    SoftBurst,
    Sunny,
    Circle,
    Pill,
    Arch,
    Square,
}

/**
 * A lying pill in the unit square, its height 3/4 of its width: `MaterialShapes.Pill` stands at an
 * angle, which reads as a tilted badge next to the upright shapes.
 */
private val LyingPill =
    RoundedPolygon.pill(width = 1f, height = 0.75f, centerX = 0.5f, centerY = 0.5f)

/** The [Shape] for [shape]; composable because `RoundedPolygon.toShape` is. */
@Composable
fun saltboardShape(shape: SaltboardShape): Shape = when (shape) {
    SaltboardShape.Cookie4 -> MaterialShapes.Cookie4Sided.toShape()
    SaltboardShape.Cookie9 -> MaterialShapes.Cookie9Sided.toShape()
    SaltboardShape.Cookie12 -> MaterialShapes.Cookie12Sided.toShape()
    SaltboardShape.SoftBurst -> MaterialShapes.SoftBurst.toShape()
    SaltboardShape.Sunny -> MaterialShapes.Sunny.toShape()
    SaltboardShape.Circle -> SaltboardCorners.Circle
    SaltboardShape.Pill -> LyingPill.toShape()
    SaltboardShape.Arch -> MaterialShapes.Arch.toShape()
    SaltboardShape.Square -> MaterialShapes.Square.toShape()
}

/**
 * Activity type glyph: the type icon in its activity color on a 16% tint of it, clipped to
 * `Cookie9Sided`. The same glyph on Today, Activities and Activity detail. While [pressed] the cookie
 * morphs into a circle (`Morph` of the two `MaterialShapes`, the motion scheme's fast spatial spring) and
 * back on release; with "Remove animations" it snaps.
 *
 * @param contentDescription null when the row already reads the activity type.
 * @param motif adds the sport's small surf-art accent at the bottom (water, lane rope, hills or
 *   road), below the icon, and for a board or boat water sport its own type icon ([typeIcon],
 *   design.md 10.2) instead of [icon].
 * @param icon the type's Material icon (`activityTypeIcon` where the type is known), else the
 *   group's.
 */
@Composable
fun ActivityGlyph(
    group: ActivityGroup,
    modifier: Modifier = Modifier,
    size: Dp = 48.dp,
    pressed: Boolean = false,
    contentDescription: String? = null,
    motif: SportMotif? = null,
    icon: ImageVector = group.icon(),
) {
    val color = SaltboardTheme.colors.forActivity(group)
    val foam = Color.White.copy(
        alpha = if (MaterialTheme.colorScheme.surface.luminance() <
            0.5f
        ) {
            0.6f
        } else {
            0.9f
        },
    )
    val morph = remember { Morph(MaterialShapes.Cookie9Sided, MaterialShapes.Circle) }
    val morphProgress by animateFloatAsState(
        targetValue = if (pressed) 1f else 0f,
        animationSpec = MaterialTheme.motionScheme.fastSpatialSpec(),
        label = "glyph-morph",
    )
    Box(
        modifier
            .size(size)
            .graphicsLayer {
                shape = MorphShape(morph, morphProgress)
                clip = true
            }
            .background(color.copy(alpha = 0.16f)),
        contentAlignment = Alignment.Center,
    ) {
        if (motif !=
            null
        ) {
            Canvas(Modifier.fillMaxSize()) { drawGlyphAccent(motif.accent, color, foam) }
        }
        Icon(
            motif?.typeIcon() ?: icon,
            contentDescription = contentDescription,
            tint = color,
            modifier = Modifier.size(size / 2),
        )
    }
}

/**
 * [morph] at [progress] (0 = start shape, 1 = end shape) as a [Shape]. `MaterialShapes` are normalized to a
 * unit square, so the path is scaled to the layout size. The spring may overshoot slightly past 0..1; the
 * morph is clamped there.
 */
private class MorphShape(private val morph: Morph, private val progress: Float) : Shape {
    override fun createOutline(
        size: Size,
        layoutDirection: LayoutDirection,
        density: Density,
    ): Outline {
        val path = morph.toPath(progress.coerceIn(0f, 1f))
        path.transform(Matrix().apply { scale(size.width, size.height) })
        return Outline.Generic(path)
    }
}

/**
 * Small shape badge (e.g. "goal met"): [content] on [containerColor] in an expressive [shape].
 * It scales in with the motion scheme's fast spatial spec when [visible] turns true (also on first show) and
 * then fires one `Confirm` haptic if [confirmHaptic]. The caller decides when it is shown (e.g. once per day).
 */
@Composable
fun SaltboardShapeBadge(
    visible: Boolean,
    modifier: Modifier = Modifier,
    shape: SaltboardShape = SaltboardShape.SoftBurst,
    size: Dp = 32.dp,
    containerColor: Color = MaterialTheme.colorScheme.primaryContainer,
    confirmHaptic: Boolean = true,
    content: @Composable BoxScope.() -> Unit,
) {
    val motion = MaterialTheme.motionScheme
    val haptics = LocalHapticFeedback.current
    val transition = remember { MutableTransitionState(false) }
    transition.targetState = visible
    LaunchedEffect(visible) {
        if (visible && confirmHaptic) haptics.performHapticFeedback(HapticFeedbackType.Confirm)
    }
    AnimatedVisibility(
        visibleState = transition,
        modifier = modifier,
        enter =
            scaleIn(motion.fastSpatialSpec<Float>()) + fadeIn(motion.defaultEffectsSpec<Float>()),
        exit =
            scaleOut(motion.fastSpatialSpec<Float>()) + fadeOut(motion.defaultEffectsSpec<Float>()),
    ) {
        val contentColor = contentColorFor(containerColor)
        Box(
            Modifier.size(size).clip(saltboardShape(shape)).background(containerColor),
            contentAlignment = Alignment.Center,
        ) {
            CompositionLocalProvider(LocalContentColor provides contentColor) { content() }
        }
    }
}

/**
 * Illustration of an empty or error state: a 56 dp [icon] in `onSecondaryContainer` inside a
 * 120 dp `Cookie12Sided` in `secondaryContainer`, the M3E "shape as illustration" tactic.
 */
@Composable
fun SaltboardStateIcon(icon: ImageVector, modifier: Modifier = Modifier) {
    Box(
        modifier
            .size(120.dp)
            .clip(saltboardShape(SaltboardShape.Cookie12))
            .background(MaterialTheme.colorScheme.secondaryContainer),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSecondaryContainer,
            modifier = Modifier.size(56.dp),
        )
    }
}

// ---------------------------------------------------------------- menus

/** One entry of [SaltboardOverflowMenu]: [label] with a leading [icon]; the menu closes before [onClick] runs. */
data class SaltboardMenuItem(val label: String, val icon: ImageVector, val onClick: () -> Unit)

/**
 * Overflow menu in the M3E style: the expressive menu popup with one rounded group
 * (`MenuDefaults.groupShape`) whose items take the segmented item shapes (`MenuDefaults.itemShape`), so
 * the first and last items follow the group's large corners. Anchor it next to the button that opens it.
 */
@Composable
fun SaltboardOverflowMenu(
    expanded: Boolean,
    onDismissRequest: () -> Unit,
    items: List<SaltboardMenuItem>,
) {
    DropdownMenuPopup(expanded = expanded, onDismissRequest = onDismissRequest) {
        val corners = SaltboardTheme.corners
        val group = MenuDefaults.groupShape(0, 1)
        DropdownMenuGroup(
            shapes = MenuGroupShapes(
                shape = corners.follow(group.shape),
                inactiveShape = corners.follow(group.inactiveShape),
            ),
        ) {
            items.forEachIndexed { index, item ->
                DropdownMenuItem(
                    onClick = {
                        onDismissRequest()
                        item.onClick()
                    },
                    text = { Text(item.label) },
                    shape = corners.follow(MenuDefaults.itemShape(index, items.size).shape),
                    leadingIcon = { Icon(item.icon, contentDescription = null) },
                )
            }
        }
    }
}

/**
 * [this] type scale with every one of its 30 roles changed: the 15 baseline roles and the 15
 * `*Emphasized` roles M3 Expressive components use (the full `copy` is an experimental M3E API,
 * so it is only called here). [heading] gets display, headline and title roles, [body] the body
 * roles and [label] the label roles. Used for per-language text settings (locale, line breaking:
 * `typographyFor` in `Type.kt`).
 */
fun Typography.mapRoles(
    heading: (TextStyle) -> TextStyle,
    body: (TextStyle) -> TextStyle,
    label: (TextStyle) -> TextStyle,
): Typography = copy(
    displayLarge = heading(displayLarge),
    displayMedium = heading(displayMedium),
    displaySmall = heading(displaySmall),
    headlineLarge = heading(headlineLarge),
    headlineMedium = heading(headlineMedium),
    headlineSmall = heading(headlineSmall),
    titleLarge = heading(titleLarge),
    titleMedium = heading(titleMedium),
    titleSmall = heading(titleSmall),
    bodyLarge = body(bodyLarge),
    bodyMedium = body(bodyMedium),
    bodySmall = body(bodySmall),
    labelLarge = label(labelLarge),
    labelMedium = label(labelMedium),
    labelSmall = label(labelSmall),
    displayLargeEmphasized = heading(displayLargeEmphasized),
    displayMediumEmphasized = heading(displayMediumEmphasized),
    displaySmallEmphasized = heading(displaySmallEmphasized),
    headlineLargeEmphasized = heading(headlineLargeEmphasized),
    headlineMediumEmphasized = heading(headlineMediumEmphasized),
    headlineSmallEmphasized = heading(headlineSmallEmphasized),
    titleLargeEmphasized = heading(titleLargeEmphasized),
    titleMediumEmphasized = heading(titleMediumEmphasized),
    titleSmallEmphasized = heading(titleSmallEmphasized),
    bodyLargeEmphasized = body(bodyLargeEmphasized),
    bodyMediumEmphasized = body(bodyMediumEmphasized),
    bodySmallEmphasized = body(bodySmallEmphasized),
    labelLargeEmphasized = label(labelLargeEmphasized),
    labelMediumEmphasized = label(labelMediumEmphasized),
    labelSmallEmphasized = label(labelSmallEmphasized),
)
