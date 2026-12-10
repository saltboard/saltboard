// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.ui.glass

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
import androidx.compose.foundation.shape.RoundedCornerShape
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
import io.github.saltboard.core.ui.theme.rememberDisplayCornerRadius
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.delay

/*
 * Floating bar (experimental look, docs/floating-bar.md). A backdrop blur without a library:
 *
 * - Screen content is a glass *source* ([SaltboardScreenContent]): it records its drawing into a
 * GraphicsLayer and
 *   registers it in the shell's [GlassBackdrop].
 * - Chrome (top bars, the floating tab bar) draws a glass *background* ([GlassBackground]): it
 * records every
 *   registered source layer again, shifted to its own position, into its own backdrop layer with a
 *   blur + colour (saturation, luminosity) RenderEffect, then a tint on top (flat: no rim or bevel
 *   on floating glass).
 *
 * Chrome never sits inside a source (top bars are Scaffold siblings of the content, the tab bar is
 * outside the NavHost), so nothing draws itself. With the Expressive look none of this exists:
 * [LocalSaltboardLook] gates every entry.
 */

/**
 * The screen layers that floating chrome may sample. One per app shell, provided through
 * [LocalGlassBackdrop].
 */
@Stable
class GlassBackdrop {
    internal val sources = mutableStateListOf<GlassSource>()
}

/** One recorded content layer and where it sits in the root (px), so chrome can draw it aligned. */
@Stable
class GlassSource internal constructor(internal val layer: GraphicsLayer) {
    internal var positionInRoot by mutableStateOf(Offset.Zero)
}

/** The shell's backdrop; null when the Expressive look is on (no glass anywhere). */
val LocalGlassBackdrop = staticCompositionLocalOf<GlassBackdrop?> { null }

/** Current rendering ([rememberGlassQuality]); provided by the glass shell. */
val LocalGlassQuality = compositionLocalOf { GlassQuality.Frosted }

/**
 * Extra bottom space the floating tab bar needs above the navigation bar (0 when no tab bar is
 * shown). The glass shell provides it; [saltboardScaffoldInsets] adds it to each screen's insets so lists
 * end above the bar and snackbars float over it.
 */
val LocalGlassBottomBarClearance = compositionLocalOf { 0.dp }

/**
 * Space taken by chrome that content scrolls under: the top bar and the system/tab bars at the
 * bottom. Lists add it to their content padding ([withGlassChrome]); it is zero with the Expressive
 * look.
 */
@Immutable
data class GlassChrome(val top: Dp = 0.dp, val bottom: Dp = 0.dp)

val LocalGlassChrome = compositionLocalOf { GlassChrome() }

/** How a glass background is outlined. */
enum class GlassStyle {
    /** Full-width bar at the top: a hairline at its bottom edge instead of a rim. */
    Bar,

    /** Floating element (tab bar, toolbar): a flat milky capsule, no rim, sheen or shadow. */
    Floating,
}

/**
 * The glass material behind chrome: a blurred, saturated, luminosity-compressed copy of the content
 * underneath ([GlassMaterial]) under a surface tint. Top bars are "regular" glass: strong blur, a
 * calm tint and a sheen. Floating elements are flat milky glass (Material 3 Expressive:
 * no rim, bevel, sheen or refraction): a 24 dp blur under a translucent milky `surface` tint
 * ([GlassPalette.tint]) that rises where the labels need it
 * ([GlassMaterial.floatingTint], read from a coarse sample of the content every
 * [SAMPLE_INTERVAL_MS] while the app is resumed). Give it the chrome's size (e.g.
 * `Modifier.matchParentSize()`) and draw the chrome's content on top. Falls back to a frosted tint
 * ([GlassQuality.Frosted]) when blur is off or there is no backdrop.
 *
 * The backdrop is drawn into its own [GraphicsLayer] (a copy of the recorded content layers,
 * shifted to this element's position), and the `RenderEffect` is set on that layer, so the blur
 * applies to the captured content, never to the chrome drawn on top.
 */
@Composable
fun GlassBackground(
    shape: Shape,
    modifier: Modifier = Modifier,
    style: GlassStyle = GlassStyle.Floating,
) {
    val backdrop = LocalGlassBackdrop.current
    val quality = LocalGlassQuality.current
    val colors = MaterialTheme.colorScheme
    val motion = MaterialTheme.motionScheme
    val dark = colors.surface.luminance() < 0.5f
    val blur = quality == GlassQuality.Blur && backdrop != null
    val floating = style == GlassStyle.Floating
    val surface = colors.surface
    // Milky `surface` tint on every kind of glass.
    val tintColor = surface
    val palette = GlassPalette(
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
    var glassSize by remember { mutableStateOf(IntSize.Zero) }
    var sample by remember(dark) { mutableStateOf<BackdropSample?>(null) }
    val lifecycleState by LocalLifecycleOwner.current.lifecycle.currentStateAsState()
    val sampling = blur && floating && glassSize != IntSize.Zero &&
        lifecycleState.isAtLeast(Lifecycle.State.RESUMED)
    LaunchedEffect(sampling, backdrop, dark, glassSize) {
        if (!sampling || backdrop == null) return@LaunchedEffect
        while (true) {
            captureBackdrop(
                layer = sampleLayer,
                sources = backdrop.sources.toList(),
                origin = origin,
                size = glassSize,
                density = density,
                layoutDirection = layoutDirection,
                background = surface,
            )?.let { sample = GlassMaterial.sampleBackdrop(it, SAMPLE_WIDTH, SAMPLE_HEIGHT, dark) }
            delay(SAMPLE_INTERVAL_MS)
        }
    }
    val targetTint = when {
        !blur -> GlassMaterial.tintAlpha(GlassQuality.Frosted, dark, floating)
        floating -> GlassMaterial.floatingTint(sample, palette, dark)
        else -> GlassMaterial.tintAlpha(GlassQuality.Blur, dark, floating = false)
    }
    val tintAlpha by animateFloatAsState(targetTint, motion.slowEffectsSpec(), label = "glassTint")
    // Rebuilt only when the element's size changes.
    val effects = remember(density, dark, floating) { GlassEffectCache() }

    Box(modifier.clip(shape)) {
        if (blur && backdrop != null) {
            Box(
                Modifier
                    .matchParentSize()
                    .onGloballyPositioned {
                        origin = it.positionInRoot()
                        glassSize = it.size
                    }
                    .drawBehind {
                        val effect = effects.get(size) {
                            glassRenderEffect(
                                blurPx = GlassMaterial.blurRadiusDp(floating).dp.toPx(),
                                matrix = GlassMaterial.backdropMatrix(dark, floating),
                            )
                        }
                        backdropLayer.record {
                            // The app background first, so the copy is opaque and the sharp content
                            // never shows through.
                            drawRect(surface)
                            backdrop.sources.forEach { source ->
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
        val sheen = Color.White.copy(alpha = GlassMaterial.sheen(dark, floating))
        Box(
            Modifier
                .matchParentSize()
                .drawBehind {
                    drawRect(tintColor.copy(alpha = tintAlpha))
                    if (!floating) {
                        // Sheen on top bars: light falls from the top. Floating glass stays flat
                        // (M3E).
                        drawRect(Brush.verticalGradient(0f to sheen, 0.45f to Color.Transparent))
                    }
                },
        )
        if (style == GlassStyle.Bar) {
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

/** How often the adaptive tint re-reads the content under the glass, ms. */
private const val SAMPLE_INTERVAL_MS = 400L

/**
 * Records the content under a glass element of [size] px at [origin] (root px) into [layer],
 * scaled down to [SAMPLE_WIDTH] × [SAMPLE_HEIGHT] px, and reads it back as ARGB pixels; null when
 * the capture fails (the tint then keeps its last value).
 */
private suspend fun captureBackdrop(
    layer: GraphicsLayer,
    sources: List<GlassSource>,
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
private class GlassEffectCache {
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
private fun glassRenderEffect(blurPx: Float, matrix: FloatArray): RenderEffect {
    val blur = PlatformRenderEffect.createBlurEffect(blurPx, blurPx, Shader.TileMode.CLAMP)
    val color = PlatformRenderEffect.createColorFilterEffect(
        ColorMatrixColorFilter(ColorMatrix(matrix)),
    )
    return PlatformRenderEffect.createChainEffect(color, blur).asComposeRenderEffect()
}

/**
 * The content area of a screen's Scaffold. Expressive look: exactly
 * `Box(Modifier.fillMaxSize().padding(padding))`. Floating bar: content fills the whole window so
 * it scrolls under the top bar and the floating tab bar, is recorded as a glass source, and the
 * top/bottom [padding] is handed to the lists as [LocalGlassChrome].
 */
@Composable
fun SaltboardScreenContent(
    padding: PaddingValues,
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit,
) {
    if (!LocalSaltboardLook.current.isGlass) {
        Box(modifier.fillMaxSize().padding(padding), content = content)
        return
    }
    val backdrop = LocalGlassBackdrop.current
    val layoutDirection = LocalLayoutDirection.current
    val layer = rememberGraphicsLayer()
    val source = remember(layer) { GlassSource(layer) }
    DisposableEffect(backdrop, source) {
        backdrop?.sources?.add(source)
        onDispose { backdrop?.sources?.remove(source) }
    }
    val chrome =
        GlassChrome(top = padding.calculateTopPadding(), bottom = padding.calculateBottomPadding())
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
        CompositionLocalProvider(LocalGlassChrome provides chrome) { content() }
    }
}

/**
 * These padding values plus the chrome that content scrolls under ([LocalGlassChrome]); unchanged
 * with M3E.
 */
@Composable
fun PaddingValues.withGlassChrome(): PaddingValues {
    val chrome = LocalGlassChrome.current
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
 * Scaffold `contentWindowInsets` for screens: the default, plus room for the floating glass tab bar
 * when it is shown ([LocalGlassBottomBarClearance]). With M3E this is exactly
 * `ScaffoldDefaults.contentWindowInsets`.
 */
@Composable
fun saltboardScaffoldInsets(): WindowInsets {
    val base = ScaffoldDefaults.contentWindowInsets
    val clearance = LocalGlassBottomBarClearance.current
    return if (clearance > 0.dp) base.add(WindowInsets(bottom = clearance)) else base
}

/** Wraps a top app bar: with the floating bar look it sits on a glass band; with M3E as is. */
@Composable
fun GlassTopBarContainer(content: @Composable () -> Unit) {
    if (!LocalSaltboardLook.current.isGlass) {
        content()
        return
    }
    Box {
        GlassBackground(
            shape = RoundedCornerShape(0.dp),
            modifier = Modifier.matchParentSize(),
            style = GlassStyle.Bar,
        )
        content()
    }
}

/**
 * Bottom sheet container color: M3 default, or a frosted surface with the floating bar look.
 * Sheets are separate windows, so they cannot sample the app content; the scrim behind them
 * already dims it.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun saltboardSheetContainerColor(): Color = if (LocalSaltboardLook.current.isGlass) {
    MaterialTheme.colorScheme.surfaceContainerLow.copy(
        alpha = GlassMaterial.FROSTED_ALPHA,
    )
} else {
    BottomSheetDefaults.ContainerColor
}

/**
 * Bottom sheet shape: M3 default, or concentric with the display corners with the floating bar look (larger
 * radius).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun saltboardSheetShape(): Shape = if (LocalSaltboardLook.current.isGlass) {
    val corner = rememberDisplayCornerRadius()
    RoundedCornerShape(topStart = corner, topEnd = corner)
} else {
    BottomSheetDefaults.ExpandedShape
}

/**
 * Glass rendering from the live system state ([glassQuality]); re-read on every resume (Battery
 * Saver and the accessibility settings can change while the app is in the background).
 */
@Composable
fun rememberGlassQuality(): GlassQuality {
    val context = LocalContext.current
    val lifecycleState by LocalLifecycleOwner.current.lifecycle.currentStateAsState()
    return remember(lifecycleState) {
        glassQuality(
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
