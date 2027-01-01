// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.ui.translucent

import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.RenderEffect as PlatformRenderEffect
import android.graphics.Shader
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ScaffoldDefaults
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.neverEqualPolicy
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.RenderEffect
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.traversalIndex
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import io.github.saltboard.core.ui.theme.LocalSaltboardLook
import io.github.saltboard.core.ui.theme.SaltboardSpacing
import kotlin.math.roundToInt

/*
 * Translucent bars (the default look of the bars, docs/translucent-bars.md). A backdrop blur
 * without a library:
 *
 * - Screen content is a backdrop *source* ([SaltboardScreenContent]): it records its drawing into
 *   a GraphicsLayer and registers it in the shell's [TranslucentBackdrop], tagged with the
 *   destination it belongs to ([LocalTranslucentScope]).
 * - Chrome (top bars, bottom bars, the floating tab bar) draws a translucent *background*
 *   ([TranslucentBackground]): it records the sources of its own destination again, shifted to its
 *   own position, into its own backdrop layer with a blur + colour (saturation, luminosity)
 *   RenderEffect, then a tint on top.
 * - What sticks under the top bar (chips, a month) is drawn by the bar while it is stuck
 *   ([StuckStrips]), so the two are one.
 *
 * Chrome never sits inside a source (top and bottom bars are Scaffold siblings of the content, the
 * tab bar is outside the NavHost), so nothing draws itself. With the Expressive look none of this
 * exists: [LocalSaltboardLook] gates every entry.
 */

/**
 * The screen layers that translucent chrome may sample. One per app shell, provided through
 * [LocalTranslucentBackdrop].
 *
 * During a navigation transition the NavHost keeps the outgoing destination composed (and its
 * source registered) until its exit animation ends, and a recorded layer has none of the
 * transition's fade or slide. So chrome never samples every source: a screen's bar samples only its
 * own destination's sources and the shell's tab bar only the [current] destination's
 * ([sourcesFor]); otherwise a new screen's bar would show the previous screen's content for a
 * moment (#117).
 */
@Stable
class TranslucentBackdrop {
    internal val sources = mutableStateListOf<TranslucentSource>()

    /**
     * The destination on top of the back stack (its [LocalTranslucentScope] key), set by the shell;
     * chrome outside every destination samples it.
     */
    internal var current by mutableStateOf<Any?>(null)

    /**
     * The sources that chrome in [scope] samples, in registration order: those of [scope] itself
     * inside a destination, those of [current] for chrome outside every destination ([scope]
     * null). With neither (a screen shown without a NavHost), the sources outside every
     * destination.
     */
    internal fun sourcesFor(scope: Any?): List<TranslucentSource> {
        val key = scope ?: current
        return sources.filter { it.scope == key }
    }
}

/**
 * One recorded content layer, the destination it belongs to ([scope], the key of
 * [LocalTranslucentScope]) and where it sits, so chrome can draw it aligned.
 */
@Stable
class TranslucentSource internal constructor(
    internal val layer: GraphicsLayer,
    internal val scope: Any?,
) {
    /** The same object after every move, so each one counts as a change and chrome draws again. */
    internal var coordinates by mutableStateOf<LayoutCoordinates?>(null, neverEqualPolicy())

    /** What of this content is stuck under the top bar. */
    internal val strips = StuckStrips()

    /**
     * Where the layer starts for chrome at [chrome] (px), in the chrome's own pixels: a screen that
     * a back gesture shrinks shrinks its bar and its content alike. Null before both are placed.
     */
    internal fun startIn(chrome: LayoutCoordinates?): Offset? {
        val own = coordinates?.takeIf { it.isAttached } ?: return null
        return chrome?.takeIf { it.isAttached }?.localPositionOf(own, Offset.Zero)
    }
}

/**
 * The destination that the content and chrome below belong to: each NavHost destination provides
 * its own key (its back stack entry id). Sources register under it and chrome samples only it
 * ([TranslucentBackdrop.sourcesFor]); null outside every destination (the shell's tab bar).
 */
val LocalTranslucentScope = staticCompositionLocalOf<Any?> { null }

/** The shell's backdrop; null when the Expressive look is on (nothing translucent anywhere). */
val LocalTranslucentBackdrop = staticCompositionLocalOf<TranslucentBackdrop?> { null }

/** Current rendering ([rememberTranslucentQuality]); provided by the translucent bars shell. */
val LocalTranslucentQuality = compositionLocalOf { TranslucentQuality.Opaque }

/**
 * The place the app's tab bar takes on a tab, whether or not it is drawn there right now; null on
 * pushed screens and outside the app's shell, which provides it in both looks. Through
 * [saltboardScaffoldInsets] lists end above the bar and snackbars float over it.
 */
val LocalTabBarInsets = compositionLocalOf<WindowInsets?> { null }

/**
 * Space taken by chrome that content scrolls under: the top bar, and at the bottom the system's
 * bar, the tab bar or the screen's own bar. Lists add it to their content padding
 * ([withTranslucentChrome]). With the Expressive look that is only the tab bar.
 */
@Immutable
data class TranslucentChrome(val top: Dp = 0.dp, val bottom: Dp = 0.dp)

val LocalTranslucentChrome = compositionLocalOf { TranslucentChrome() }

/**
 * The translucent material behind chrome ([TranslucentMaterial]): a blurred, saturated,
 * luminosity-compressed copy of the content underneath under a milky `surface` tint, flat as
 * Material 3 Expressive is. It is the same for the top and bottom bars and the floating tab bar;
 * what differs is the [shape], and the edge and shadow that the tab bar draws itself
 * (`FloatingTabBarDefaults`). It takes no parameter for the material: [TranslucentMaterial] is the
 * one place to change it, for every bar at once. Give it the chrome's size (e.g.
 * `Modifier.matchParentSize()`) and draw the chrome's content on top. Plain `surface` when
 * [LocalTranslucentQuality] is [TranslucentQuality.Opaque] or there is no backdrop.
 *
 * The backdrop is drawn into its own [GraphicsLayer] (a copy of the recorded content layers,
 * shifted to this element's position), and the `RenderEffect` is set on that layer, so the blur
 * applies to the captured content, never to the chrome drawn on top.
 */
@Composable
fun TranslucentBackground(shape: Shape, modifier: Modifier = Modifier) {
    val material = rememberBarMaterial()
    Box(
        modifier
            .clip(shape)
            .onGloballyPositioned { material.place.coordinates = it }
            .drawBehind { drawMaterial(material) },
    )
}

/** Where a bar sits; the same object after every move, so each one counts as a change. */
@Stable
internal class BarPlace {
    var coordinates by mutableStateOf<LayoutCoordinates?>(null, neverEqualPolicy())
}

/** What [drawMaterial] needs to draw one bar; without [effect] the bar is opaque. */
@Stable
internal class BarMaterial(
    val place: BarPlace,
    val layer: GraphicsLayer,
    val surface: Color,
    val effect: RenderEffect?,
    private val backdrop: TranslucentBackdrop?,
    private val scope: Any?,
) {
    /** The content that this bar may show ([TranslucentBackdrop.sourcesFor]). */
    val sources: List<TranslucentSource> get() = backdrop?.sourcesFor(scope).orEmpty()
}

@Composable
internal fun rememberBarMaterial(): BarMaterial {
    val backdrop = LocalTranslucentBackdrop.current
    val scope = LocalTranslucentScope.current
    val surface = MaterialTheme.colorScheme.surface
    val dark = surface.luminance() < 0.5f
    val blur = LocalTranslucentQuality.current == TranslucentQuality.Blur && backdrop != null
    val layer = rememberGraphicsLayer()
    val place = remember { BarPlace() }
    val density = LocalDensity.current
    val effect = remember(density, dark, blur) {
        if (blur) {
            translucentRenderEffect(
                blurPx = with(density) { TranslucentMaterial.BLUR_RADIUS_DP.dp.toPx() },
                matrix = TranslucentMaterial.backdropMatrix(dark),
            )
        } else {
            null
        }
    }
    return remember(place, layer, surface, effect, backdrop, scope) {
        BarMaterial(place, layer, surface, effect, backdrop, scope)
    }
}

/**
 * Draws [material] over the width of this bar and [height] px down from its top, with one blur.
 * [over] is drawn into the blurred copy, above the content.
 */
internal fun DrawScope.drawMaterial(
    material: BarMaterial,
    height: Float = size.height,
    over: DrawScope.() -> Unit = {},
) {
    val area = Size(size.width, height)
    if (material.effect == null) {
        drawRect(material.surface, size = area)
        return
    }
    val layer = material.layer
    layer.record(size = IntSize(area.width.roundToInt(), area.height.roundToInt())) {
        // The app background first, so the copy is opaque and the sharp content never shows
        // through.
        drawRect(material.surface)
        material.sources.forEach { source ->
            source.startIn(material.place.coordinates)?.let { start ->
                translate(start.x, start.y) { drawLayer(source.layer) }
            }
        }
        over()
    }
    layer.clip = true
    layer.renderEffect = material.effect
    drawLayer(layer)
    drawRect(material.surface.copy(alpha = TranslucentMaterial.TINT), size = area)
}

/**
 * Blur, then the colour [matrix] (saturation + luminosity band); chains run the inner effect
 * first.
 */
private fun translucentRenderEffect(blurPx: Float, matrix: FloatArray): RenderEffect {
    val blur = PlatformRenderEffect.createBlurEffect(blurPx, blurPx, Shader.TileMode.CLAMP)
    val color = PlatformRenderEffect.createColorFilterEffect(
        ColorMatrixColorFilter(ColorMatrix(matrix)),
    )
    return PlatformRenderEffect.createChainEffect(color, blur).asComposeRenderEffect()
}

/**
 * The content area of a screen's Scaffold. Expressive look:
 * `Box(Modifier.fillMaxSize().padding(padding))`, but on a tab the content runs on behind the tab
 * bar, so nothing under a detail that opens or closes changes its size while the bar leaves or
 * returns; the lists get the bar's place as [LocalTranslucentChrome]. Translucent bars: content
 * fills the whole window so it scrolls under the top bar and the bar at the bottom, is recorded as
 * a backdrop source, and the top/bottom [padding] is handed to the lists as
 * [LocalTranslucentChrome]. In both looks a focused item stays clear of what the content runs on
 * behind ([ClearOfBars]).
 */
@Composable
fun SaltboardScreenContent(
    padding: PaddingValues,
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit,
) {
    if (!LocalSaltboardLook.current.isTranslucentBars) {
        ExpressiveContent(padding, modifier, content)
        return
    }
    val backdrop = LocalTranslucentBackdrop.current
    val scope = LocalTranslucentScope.current
    val layoutDirection = LocalLayoutDirection.current
    val layer = rememberGraphicsLayer()
    val source = remember(layer, scope) { TranslucentSource(layer, scope) }
    DisposableEffect(backdrop, source) {
        backdrop?.sources?.add(source)
        onDispose { backdrop?.sources?.remove(source) }
    }
    val chrome =
        TranslucentChrome(
            top = padding.calculateTopPadding(),
            bottom = padding.calculateBottomPadding(),
        )
    Box(
        modifier
            .fillMaxSize()
            .padding(
                start = padding.calculateStartPadding(layoutDirection),
                end = padding.calculateEndPadding(layoutDirection),
            )
            .onGloballyPositioned { source.coordinates = it }
            .drawWithContent {
                layer.record { this@drawWithContent.drawContent() }
                drawLayer(layer)
            },
    ) {
        CompositionLocalProvider(
            LocalTranslucentChrome provides chrome,
            LocalStuckStrips provides source.strips.takeIf { backdrop != null },
        ) {
            ClearOfBars { content() }
        }
    }
}

@Composable
private fun ExpressiveContent(
    padding: PaddingValues,
    modifier: Modifier,
    content: @Composable BoxScope.() -> Unit,
) {
    if (LocalTabBarInsets.current == null) {
        Box(modifier.fillMaxSize().padding(padding), content = content)
        return
    }
    val layoutDirection = LocalLayoutDirection.current
    val around = PaddingValues(
        start = padding.calculateStartPadding(layoutDirection),
        top = padding.calculateTopPadding(),
        end = padding.calculateEndPadding(layoutDirection),
    )
    Box(modifier.fillMaxSize().padding(around)) {
        CompositionLocalProvider(
            LocalTranslucentChrome provides
                TranslucentChrome(bottom = padding.calculateBottomPadding()),
        ) { ClearOfBars { content() } }
    }
}

/**
 * These padding values plus the chrome that content scrolls under ([LocalTranslucentChrome]);
 * unchanged on a pushed screen with M3E.
 */
@Composable
fun PaddingValues.withTranslucentChrome(): PaddingValues {
    val chrome = LocalTranslucentChrome.current
    if (chrome.top == 0.dp && chrome.bottom == 0.dp) return this
    val layoutDirection = LocalLayoutDirection.current
    return PaddingValues(
        start = calculateStartPadding(layoutDirection),
        top = calculateTopPadding() + chrome.top,
        end = calculateEndPadding(layoutDirection),
        bottom = calculateBottomPadding() + chrome.bottom,
    )
}

/**
 * Scaffold `contentWindowInsets` for screens: the default and, on a tab, the place of the bar under
 * it ([LocalTabBarInsets]; a rail stands beside the whole page).
 */
@Composable
fun saltboardScaffoldInsets(): WindowInsets {
    val base = ScaffoldDefaults.contentWindowInsets
    val tabBar = LocalTabBarInsets.current ?: return base
    return base.union(tabBar.only(WindowInsetsSides.Bottom))
}

/**
 * Wraps a top app bar: with the translucent bars look it sits on a translucent band, which runs on
 * under what is stuck below the bar ([TopBarBand]); with M3E as is.
 */
@Composable
fun TranslucentTopBarContainer(content: @Composable () -> Unit) {
    if (!LocalSaltboardLook.current.isTranslucentBars) {
        content()
        return
    }
    Box {
        TopBarBand(Modifier.matchParentSize())
        content()
    }
}

/**
 * The bar of a screen whose actions stay in reach at the bottom, for its Scaffold's `bottomBar`: a
 * full-width band with [content] in its middle, [SaltboardSpacing.m] from every side. The band runs
 * on behind the system's navigation bar and a display cutout and the content stays clear of them,
 * so a screen adds no inset of its own. It is translucent with the translucent bars look and
 * `surfaceContainer` with M3E; in both it takes the touches beside its content, and TalkBack reads
 * it after the page.
 */
@Composable
fun TranslucentBottomBarContainer(content: @Composable () -> Unit) {
    val translucent = LocalSaltboardLook.current.isTranslucentBars
    Surface(
        modifier = Modifier.semantics {
            isTraversalGroup = true
            traversalIndex = 1f
        },
        color = if (translucent) {
            Color.Transparent
        } else {
            MaterialTheme.colorScheme.surfaceContainer
        },
        contentColor = MaterialTheme.colorScheme.onSurface,
    ) {
        Box {
            if (translucent) {
                TranslucentBackground(
                    shape = RectangleShape,
                    modifier = Modifier.matchParentSize(),
                )
            }
            Box(
                Modifier
                    .fillMaxWidth()
                    .windowInsetsPadding(
                        ScaffoldDefaults.contentWindowInsets.only(
                            WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom,
                        ),
                    )
                    .padding(SaltboardSpacing.m),
                contentAlignment = Alignment.Center,
            ) { content() }
        }
    }
}
