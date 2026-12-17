// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.ui.translucent

import android.content.Context
import android.graphics.Bitmap
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.RenderEffect as PlatformRenderEffect
import android.graphics.Shader
import android.os.PowerManager
import android.provider.Settings
import android.view.accessibility.AccessibilityManager
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.add
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ScaffoldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.RenderEffect
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.currentStateAsState
import io.github.saltboard.core.ui.theme.LocalSaltboardLook
import io.github.saltboard.core.ui.theme.SaltboardTheme
import io.github.saltboard.core.ui.theme.rememberDisplayCornerRadius
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.delay

/*
 * Translucent bars (experimental look, docs/translucent-bars.md). A backdrop blur without a
 * library:
 *
 * - Screen content is a backdrop *source* ([SaltboardScreenContent]): it records its drawing into
 *   a GraphicsLayer and registers it in the shell's [TranslucentBackdrop], tagged with the
 *   destination it belongs to ([LocalTranslucentScope]).
 * - Chrome (top bars, the floating tab bar) draws a translucent *background*
 *   ([TranslucentBackground]): it records the sources of its own destination again, shifted to its
 *   own position, into its own backdrop layer with a blur + colour (saturation, luminosity)
 *   RenderEffect, then a tint on top (flat: no rim or bevel on the floating tab bar).
 *
 * Chrome never sits inside a source (top bars are Scaffold siblings of the content, the tab bar is
 * outside the NavHost), so nothing draws itself. With the Expressive look none of this exists:
 * [LocalSaltboardLook] gates every entry.
 */

/**
 * The screen layers that translucent chrome may sample. One per app shell, provided through
 * [LocalTranslucentBackdrop].
 *
 * During a navigation transition the NavHost keeps the outgoing destination composed (and its
 * source registered) until its exit animation ends, and a recorded layer has none of the
 * transition's fade or slide. So chrome never samples every source: a top bar samples only its own
 * destination's sources and the shell's tab bar only the [current] destination's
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
 * [LocalTranslucentScope]) and where it sits in the root (px), so chrome can draw it aligned.
 */
@Stable
class TranslucentSource internal constructor(
    internal val layer: GraphicsLayer,
    internal val scope: Any?,
) {
    internal var positionInRoot by mutableStateOf(Offset.Zero)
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
val LocalTranslucentQuality = compositionLocalOf { TranslucentQuality.Frosted }

/**
 * Extra bottom space the floating tab bar needs above the navigation bar (0 when no tab bar is
 * shown). The translucent bars shell provides it; [saltboardScaffoldInsets] adds it to each
 * screen's insets so lists end above the bar and snackbars float over it.
 */
val LocalTranslucentBottomBarClearance = compositionLocalOf { 0.dp }

/**
 * Space taken by chrome that content scrolls under: the top bar and the system/tab bars at the
 * bottom. Lists add it to their content padding ([withTranslucentChrome]); it is zero with the
 * Expressive look.
 */
@Immutable
data class TranslucentChrome(val top: Dp = 0.dp, val bottom: Dp = 0.dp)

val LocalTranslucentChrome = compositionLocalOf { TranslucentChrome() }

/** How a translucent background is outlined. */
enum class TranslucentStyle {
    /** Full-width bar at the top: a hairline at its bottom edge instead of a rim. */
    Bar,

    /**
     * Floating element (tab bar, toolbar): a flat milky capsule, no rim or sheen. Its soft shadow
     * is the element's own (the floating tab bar's `FloatingTabBarDefaults.ambientShadow`), drawn
     * outside the capsule.
     */
    Floating,
}

/**
 * The translucent material behind chrome: a blurred, saturated, luminosity-compressed copy of the
 * content underneath ([TranslucentMaterial]) under a surface tint. Top bars are "regular" material:
 * strong blur, a calm tint and a sheen. Floating elements are a flat milky material (Material 3
 * Expressive: no rim, bevel, sheen or refraction): a 24 dp blur under a translucent milky `surface`
 * tint ([TranslucentPalette.tint]) that rises where the labels need it
 * ([TranslucentMaterial.floatingTint], read from a coarse sample of the content every
 * [SAMPLE_INTERVAL_MS] while the app is resumed). Give it the chrome's size (e.g.
 * `Modifier.matchParentSize()`) and draw the chrome's content on top. Falls back to a frosted tint
 * ([TranslucentQuality.Frosted]) when blur is off or there is no backdrop.
 *
 * The backdrop is drawn into its own [GraphicsLayer] (a copy of the recorded content layers,
 * shifted to this element's position), and the `RenderEffect` is set on that layer, so the blur
 * applies to the captured content, never to the chrome drawn on top.
 */
@Composable
fun TranslucentBackground(
    shape: Shape,
    modifier: Modifier = Modifier,
    style: TranslucentStyle = TranslucentStyle.Floating,
) {
    val backdrop = LocalTranslucentBackdrop.current
    val scope = LocalTranslucentScope.current
    val quality = LocalTranslucentQuality.current
    val colors = MaterialTheme.colorScheme
    val motion = MaterialTheme.motionScheme
    val dark = colors.surface.luminance() < 0.5f
    val blur = quality == TranslucentQuality.Blur && backdrop != null
    val floating = style == TranslucentStyle.Floating
    val surface = colors.surface
    // Milky `surface` tint on every kind of translucent material.
    val tintColor = surface
    val palette = TranslucentPalette(
        surface = surface.toArgb() and 0xFFFFFF,
        onSurface = colors.onSurface.toArgb() and 0xFFFFFF,
        tint = tintColor.toArgb() and 0xFFFFFF,
        lens = colors.secondaryContainer.toArgb() and 0xFFFFFF,
        onLens = colors.onSecondaryContainer.toArgb() and 0xFFFFFF,
    )
    val density = LocalDensity.current
    val layoutDirection = LocalLayoutDirection.current
    val backdropLayer = rememberGraphicsLayer()
    val sampleLayer = rememberGraphicsLayer()
    var origin by remember { mutableStateOf(Offset.Zero) }
    var elementSize by remember { mutableStateOf(IntSize.Zero) }
    var sample by remember(dark) { mutableStateOf<BackdropSample?>(null) }
    val lifecycleState by LocalLifecycleOwner.current.lifecycle.currentStateAsState()
    val sampling = blur && floating && elementSize != IntSize.Zero &&
        lifecycleState.isAtLeast(Lifecycle.State.RESUMED)
    // The destination this element samples: a new one restarts the loop, so the adaptive tint reads
    // the new screen at once instead of keeping the previous screen's sample for up to
    // SAMPLE_INTERVAL_MS.
    val sampled = scope ?: backdrop?.current
    LaunchedEffect(sampling, backdrop, sampled, dark, elementSize) {
        if (!sampling || backdrop == null) return@LaunchedEffect
        while (true) {
            captureBackdrop(
                layer = sampleLayer,
                sources = backdrop.sourcesFor(scope),
                origin = origin,
                size = elementSize,
                density = density,
                layoutDirection = layoutDirection,
                background = surface,
            )?.let {
                sample = TranslucentMaterial.sampleBackdrop(it, SAMPLE_WIDTH, SAMPLE_HEIGHT, dark)
            }
            delay(SAMPLE_INTERVAL_MS)
        }
    }
    val targetTint = when {
        !blur -> TranslucentMaterial.tintAlpha(TranslucentQuality.Frosted, dark, floating)
        floating -> TranslucentMaterial.floatingTint(sample, palette, dark)
        else -> TranslucentMaterial.tintAlpha(TranslucentQuality.Blur, dark, floating = false)
    }
    val tintAlpha by animateFloatAsState(
        targetTint,
        motion.slowEffectsSpec(),
        label = "translucentTint",
    )
    // Rebuilt only when the element's size changes.
    val effects = remember(density, dark, floating) { TranslucentEffectCache() }

    Box(modifier.clip(shape)) {
        if (blur && backdrop != null) {
            Box(
                Modifier
                    .matchParentSize()
                    .onGloballyPositioned {
                        origin = it.positionInRoot()
                        elementSize = it.size
                    }
                    .drawBehind {
                        val effect = effects.get(size) {
                            translucentRenderEffect(
                                blurPx = TranslucentMaterial.blurRadiusDp(floating).dp.toPx(),
                                matrix = TranslucentMaterial.backdropMatrix(dark, floating),
                            )
                        }
                        backdropLayer.record {
                            // The app background first, so the copy is opaque and the sharp content
                            // never shows through.
                            drawRect(surface)
                            backdrop.sourcesFor(scope).forEach { source ->
                                val shift = source.positionInRoot - origin
                                translate(shift.x, shift.y) { drawLayer(source.layer) }
                            }
                        }
                        backdropLayer.clip = true
                        backdropLayer.renderEffect = effect
                        drawLayer(backdropLayer)
                    },
            )
        }
        val sheen = Color.White.copy(alpha = TranslucentMaterial.sheen(dark, floating))
        Box(
            Modifier
                .matchParentSize()
                .drawBehind {
                    drawRect(tintColor.copy(alpha = tintAlpha))
                    if (!floating) {
                        // Sheen on top bars: light falls from the top. The floating tab bar stays
                        // flat (M3E).
                        drawRect(Brush.verticalGradient(0f to sheen, 0.45f to Color.Transparent))
                    }
                },
        )
        if (style == TranslucentStyle.Bar) {
            Box(
                Modifier
                    .matchParentSize()
                    .drawBehind {
                        val y = size.height - 0.5.dp.toPx()
                        drawLine(
                            colors.outlineVariant.copy(alpha = 0.6f),
                            Offset(0f, y),
                            Offset(size.width, y),
                            1.dp.toPx(),
                        )
                    },
            )
        }
    }
}

/** Size of the coarse capture the adaptive tint reads, px (each pixel a few dp of the bar). */
private const val SAMPLE_WIDTH = 64
private const val SAMPLE_HEIGHT = 10

/** How often the adaptive tint re-reads the content under the material, ms. */
private const val SAMPLE_INTERVAL_MS = 400L

/**
 * Records the content under a translucent element of [size] px at [origin] (root px) into [layer],
 * scaled down to [SAMPLE_WIDTH] × [SAMPLE_HEIGHT] px, and reads it back as ARGB pixels; null when
 * the capture fails (the tint then keeps its last value).
 */
private suspend fun captureBackdrop(
    layer: GraphicsLayer,
    sources: List<TranslucentSource>,
    origin: Offset,
    size: IntSize,
    density: Density,
    layoutDirection: LayoutDirection,
    background: Color,
): IntArray? {
    if (size.width <= 0 || size.height <= 0) return null
    return try {
        val scaleX = SAMPLE_WIDTH / size.width.toFloat()
        val scaleY = SAMPLE_HEIGHT / size.height.toFloat()
        layer.record(density, layoutDirection, IntSize(SAMPLE_WIDTH, SAMPLE_HEIGHT)) {
            drawRect(background)
            scale(scaleX, scaleY, pivot = Offset.Zero) {
                sources.forEach { source ->
                    val shift = source.positionInRoot - origin
                    translate(shift.x, shift.y) { drawLayer(source.layer) }
                }
            }
        }
        val bitmap = layer.toImageBitmap().asAndroidBitmap()
        val readable = if (bitmap.config == Bitmap.Config.HARDWARE) {
            bitmap.copy(Bitmap.Config.ARGB_8888, false)
        } else {
            bitmap
        }
        val width = minOf(SAMPLE_WIDTH, readable.width)
        val height = minOf(SAMPLE_HEIGHT, readable.height)
        if (width < SAMPLE_WIDTH || height < SAMPLE_HEIGHT) return null
        IntArray(SAMPLE_WIDTH * SAMPLE_HEIGHT).also {
            readable.getPixels(it, 0, SAMPLE_WIDTH, 0, 0, SAMPLE_WIDTH, SAMPLE_HEIGHT)
        }
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        null
    }
}

/** The last backdrop effect and what it was built for, so it is rebuilt only on a change. */
private class TranslucentEffectCache {
    private var size: Size? = null
    private var effect: RenderEffect? = null

    fun get(size: Size, build: () -> RenderEffect): RenderEffect {
        val cached = effect
        if (cached != null && size == this.size) return cached
        return build().also {
            this.size = size
            effect = it
        }
    }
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
 * The content area of a screen's Scaffold. Expressive look: exactly
 * `Box(Modifier.fillMaxSize().padding(padding))`. Translucent bars: content fills the whole window
 * so it scrolls under the top bar and the floating tab bar, is recorded as a backdrop source, and the
 * top/bottom [padding] is handed to the lists as [LocalTranslucentChrome].
 */
@Composable
fun SaltboardScreenContent(
    padding: PaddingValues,
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit,
) {
    if (!LocalSaltboardLook.current.isTranslucentBars) {
        Box(modifier.fillMaxSize().padding(padding), content = content)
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
            .onGloballyPositioned { source.positionInRoot = it.positionInRoot() }
            .drawWithContent {
                layer.record { this@drawWithContent.drawContent() }
                drawLayer(layer)
            },
    ) {
        CompositionLocalProvider(LocalTranslucentChrome provides chrome) { content() }
    }
}

/**
 * These padding values plus the chrome that content scrolls under ([LocalTranslucentChrome]);
 * unchanged with M3E.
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
 * Scaffold `contentWindowInsets` for screens: the default, plus room for the floating tab bar
 * when it is shown ([LocalTranslucentBottomBarClearance]). With M3E this is exactly
 * `ScaffoldDefaults.contentWindowInsets`.
 */
@Composable
fun saltboardScaffoldInsets(): WindowInsets {
    val base = ScaffoldDefaults.contentWindowInsets
    val clearance = LocalTranslucentBottomBarClearance.current
    return if (clearance > 0.dp) base.add(WindowInsets(bottom = clearance)) else base
}

/**
 * Wraps a top app bar: with the translucent bars look it sits on a translucent band; with M3E as
 * is.
 */
@Composable
fun TranslucentTopBarContainer(content: @Composable () -> Unit) {
    if (!LocalSaltboardLook.current.isTranslucentBars) {
        content()
        return
    }
    Box {
        TranslucentBackground(
            shape = RectangleShape,
            modifier = Modifier.matchParentSize(),
            style = TranslucentStyle.Bar,
        )
        content()
    }
}

/**
 * Bottom sheet container color: M3 default, or a frosted surface with the translucent bars look.
 * Sheets are separate windows, so they cannot sample the app content; the scrim behind them
 * already dims it.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun saltboardSheetContainerColor(): Color = if (LocalSaltboardLook.current.isTranslucentBars) {
    MaterialTheme.colorScheme.surfaceContainerLow.copy(
        alpha = TranslucentMaterial.FROSTED_ALPHA,
    )
} else {
    BottomSheetDefaults.ContainerColor
}

/**
 * Bottom sheet shape: M3 default, or concentric with the display corners with the translucent bars
 * look (larger radius).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun saltboardSheetShape(): Shape = if (LocalSaltboardLook.current.isTranslucentBars) {
    val corner = rememberDisplayCornerRadius()
    SaltboardTheme.corners.shape(corner, corner, 0.dp, 0.dp)
} else {
    BottomSheetDefaults.ExpandedShape
}

/**
 * Translucent rendering from the live system state ([translucentQuality]); re-read on every resume
 * (Battery Saver and the accessibility settings can change while the app is in the background).
 */
@Composable
fun rememberTranslucentQuality(): TranslucentQuality {
    val context = LocalContext.current
    val lifecycleState by LocalLifecycleOwner.current.lifecycle.currentStateAsState()
    return remember(lifecycleState) {
        translucentQuality(
            powerSave = context.getSystemService(PowerManager::class.java)?.isPowerSaveMode == true,
            reduceTransparency = context.secureOrSystemFlag(REDUCE_TRANSPARENCY_KEY),
            highContrastText = context.secureOrSystemFlag(HIGH_CONTRAST_TEXT_KEY),
        )
    }
}

/**
 * True while TalkBack (touch exploration) is on: the tab bar then never minimises, so every tab
 * stays reachable.
 */
@Composable
fun rememberTouchExplorationEnabled(): Boolean {
    val context = LocalContext.current
    val manager = remember(context) { context.getSystemService(AccessibilityManager::class.java) }
    var enabled by remember(manager) { mutableStateOf(manager?.isTouchExplorationEnabled == true) }
    DisposableEffect(manager) {
        val listener = AccessibilityManager.TouchExplorationStateChangeListener { enabled = it }
        manager?.addTouchExplorationStateChangeListener(listener)
        onDispose { manager?.removeTouchExplorationStateChangeListener(listener) }
    }
    return enabled
}

/** Samsung One UI "Reduce transparency and blur"; absent (0) elsewhere. */
private const val REDUCE_TRANSPARENCY_KEY = "accessibility_reduce_transparency"

/** AOSP "High contrast text" (Settings.Secure, hidden constant name). */
private const val HIGH_CONTRAST_TEXT_KEY = "high_text_contrast_enabled"

private fun Context.secureOrSystemFlag(key: String): Boolean =
    runCatching { Settings.Secure.getInt(contentResolver, key, 0) == 1 }.getOrDefault(false) ||
        runCatching { Settings.System.getInt(contentResolver, key, 0) == 1 }.getOrDefault(false)
