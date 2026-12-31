// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.ui.theme

import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.CornerBasedShape
import androidx.compose.foundation.shape.CornerSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Shapes
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.toRect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection

/**
 * How rounded corners are drawn: [Circular] arcs (Material 3 Expressive) or [Smooth]
 * continuous-curvature corners ("Smooth corners (experimental)" in Settings, #42, on by default).
 */
enum class CornerStyle { Circular, Smooth }

/**
 * The one source of rounded shapes in the app (android/docs/design.md §2.3 "Smooth corners"):
 * every rounded corner — the theme's shape scale, component shapes, clips, sheets, chart bars,
 * tooltips, the floating tab bar and the share image — is built here. Read the style of the
 * setting with [LocalSaltboardCorners]; `ArchitectureRulesTest` forbids building rounded shapes
 * anywhere else.
 *
 * Only rounded rectangles follow the setting. What is fully rounded (buttons, toggles, pills, bars
 * with round ends) always has half circles: [Full], or [Circular] where the radius is a fixed
 * size or the element morphs. A corner of half the shorter side is a half circle in [Smooth], too
 * ([SmoothCorners]).
 *
 * [Circular] returns exactly what the code drew without the option (`RoundedCornerShape`,
 * `drawRoundRect`), so with the switch off nothing changes. [Smooth] keeps every radius and builds
 * the corner with [SmoothCorners] instead.
 */
@Immutable
class SaltboardCorners private constructor(val style: CornerStyle) {
    val isSmooth: Boolean get() = style == CornerStyle.Smooth

    /** A shape with these corner sizes (start/end follow the layout direction). */
    fun shape(
        topStart: CornerSize,
        topEnd: CornerSize,
        bottomEnd: CornerSize,
        bottomStart: CornerSize,
    ): CornerBasedShape = if (isSmooth) {
        SmoothCornerShape(topStart, topEnd, bottomEnd, bottomStart)
    } else {
        RoundedCornerShape(topStart, topEnd, bottomEnd, bottomStart)
    }

    /** A shape with all four corners [radius]. */
    fun shape(radius: Dp): CornerBasedShape = CornerSize(radius).let { shape(it, it, it, it) }

    /** A shape with these corner radii (0 dp: a square corner). */
    fun shape(topStart: Dp, topEnd: Dp, bottomEnd: Dp, bottomStart: Dp): CornerBasedShape = shape(
        CornerSize(topStart),
        CornerSize(topEnd),
        CornerSize(bottomEnd),
        CornerSize(bottomStart),
    )

    /** A shape with all four corners [radiusPx] px (animated radii, e.g. predictive back). */
    fun shapePx(radiusPx: Float): CornerBasedShape =
        CornerSize(radiusPx).let { shape(it, it, it, it) }

    /**
     * [shape] in this style: a rounded shape of the other style is rebuilt with the same corner
     * sizes; any other shape (rectangles, `MaterialShapes`) is returned as is.
     */
    fun follow(shape: Shape): Shape = when (shape) {
        is RoundedCornerShape -> followCorners(shape)
        is SmoothCornerShape -> followCorners(shape)
        else -> shape
    }

    /** Every step of [shapes] in this style ([follow]). */
    fun follow(shapes: Shapes): Shapes = if (!isSmooth) {
        shapes
    } else {
        Shapes(
            extraSmall = followCorners(shapes.extraSmall),
            small = followCorners(shapes.small),
            medium = followCorners(shapes.medium),
            large = followCorners(shapes.large),
            extraLarge = followCorners(shapes.extraLarge),
            largeIncreased = followCorners(shapes.largeIncreased),
            extraLargeIncreased = followCorners(shapes.extraLargeIncreased),
            extraExtraLarge = followCorners(shapes.extraExtraLarge),
        )
    }

    private fun followCorners(source: CornerBasedShape): CornerBasedShape =
        if ((source is SmoothCornerShape) == isSmooth) {
            source
        } else {
            shape(source.topStart, source.topEnd, source.bottomEnd, source.bottomStart)
        }

    /**
     * A closed path of [rect] (px) with [radii] (px, physical corners), for charts and other
     * drawing that fills, strokes or clips a rounded rectangle.
     */
    fun roundRectPath(rect: Rect, radii: RectRadii): Path = Path().apply {
        if (isSmooth) {
            addSmooth(rect.left, rect.top, rect.width, rect.height, radii)
        } else {
            addRoundRect(
                RoundRect(
                    rect = rect,
                    topLeft = CornerRadius(radii.topLeft),
                    topRight = CornerRadius(radii.topRight),
                    bottomRight = CornerRadius(radii.bottomRight),
                    bottomLeft = CornerRadius(radii.bottomLeft),
                ),
            )
        }
    }

    /**
     * Fills a rounded rectangle at [topLeft] of [size] (px) with all corners [radius] px: the
     * drawing counterpart of [shape] for canvases (chart bars, tooltips, chips, tracks).
     */
    fun fillRoundRect(
        scope: DrawScope,
        color: Color,
        topLeft: Offset = Offset.Zero,
        size: Size = scope.size,
        radius: Float,
    ) {
        if (isSmooth) {
            scope.drawPath(roundRectPath(Rect(topLeft, size), RectRadii(radius)), color)
        } else {
            scope.drawRoundRect(color, topLeft, size, CornerRadius(radius))
        }
    }

    override fun toString() = "SaltboardCorners($style)"

    companion object {
        /** Circular arcs: the Material 3 Expressive default. */
        val Circular = SaltboardCorners(CornerStyle.Circular)

        /** Smooth, continuous-curvature corners. */
        val Smooth = SaltboardCorners(CornerStyle.Smooth)

        /** The corners for [style]. */
        fun of(style: CornerStyle): SaltboardCorners = when (style) {
            CornerStyle.Circular -> Circular
            CornerStyle.Smooth -> Smooth
        }

        /**
         * Fully rounded, whatever the setting: a circle on a square (discs, dots, icon
         * containers), else a pill with half circles at its ends.
         */
        val Full: CornerBasedShape = CircleShape
    }
}

/** The corner style of the app; [SaltboardTheme] provides it from the setting. */
val LocalSaltboardCorners = staticCompositionLocalOf { SaltboardCorners.Circular }

/**
 * A [CornerBasedShape] with smooth corners ([SmoothCorners]): the same corner sizes as a
 * `RoundedCornerShape`, so M3 components can `copy` it (top-only sheet shapes, segmented list
 * items) and animate between its sizes (the press morph of a list item, through [lerp]).
 */
@Immutable
class SmoothCornerShape(
    topStart: CornerSize,
    topEnd: CornerSize,
    bottomEnd: CornerSize,
    bottomStart: CornerSize,
) : CornerBasedShape(topStart, topEnd, bottomEnd, bottomStart) {
    override fun createOutline(
        size: Size,
        topStart: Float,
        topEnd: Float,
        bottomEnd: Float,
        bottomStart: Float,
        layoutDirection: LayoutDirection,
    ): Outline {
        if (topStart + topEnd + bottomEnd + bottomStart == 0f) {
            return Outline.Rectangle(size.toRect())
        }
        val ltr = layoutDirection == LayoutDirection.Ltr
        val path = Path().apply {
            addSmooth(
                left = 0f,
                top = 0f,
                width = size.width,
                height = size.height,
                radii = RectRadii(
                    topLeft = if (ltr) topStart else topEnd,
                    topRight = if (ltr) topEnd else topStart,
                    bottomRight = if (ltr) bottomEnd else bottomStart,
                    bottomLeft = if (ltr) bottomStart else bottomEnd,
                ),
            )
        }
        return Outline.Generic(path)
    }

    override fun copy(
        topStart: CornerSize,
        topEnd: CornerSize,
        bottomEnd: CornerSize,
        bottomStart: CornerSize,
    ): CornerBasedShape = SmoothCornerShape(topStart, topEnd, bottomEnd, bottomStart)

    override fun lerp(other: Any?, t: Float): Any? = if (other is SmoothCornerShape) {
        SmoothCornerShape(
            LerpCornerSize(topStart, other.topStart, t),
            LerpCornerSize(topEnd, other.topEnd, t),
            LerpCornerSize(bottomEnd, other.bottomEnd, t),
            LerpCornerSize(bottomStart, other.bottomStart, t),
        )
    } else {
        null
    }

    override fun equals(other: Any?): Boolean = other is SmoothCornerShape &&
        topStart == other.topStart && topEnd == other.topEnd &&
        bottomEnd == other.bottomEnd && bottomStart == other.bottomStart

    override fun hashCode(): Int {
        var result = topStart.hashCode()
        result = 31 * result + topEnd.hashCode()
        result = 31 * result + bottomEnd.hashCode()
        result = 31 * result + bottomStart.hashCode()
        return result
    }

    override fun toString(): String =
        "SmoothCornerShape(topStart = $topStart, topEnd = $topEnd, bottomEnd = $bottomEnd, " +
            "bottomStart = $bottomStart)"
}

/** A corner size between [from] and [to] at [t]; resolved against the shape's size. */
@Immutable
private data class LerpCornerSize(val from: CornerSize, val to: CornerSize, val t: Float) :
    CornerSize {
    override fun toPx(shapeSize: Size, density: Density): Float {
        val a = from.toPx(shapeSize, density)
        return a + (to.toPx(shapeSize, density) - a) * t
    }
}

/** Appends the cached smooth outline ([SmoothCorners.outline]) moved to ([left], [top]). */
private fun Path.addSmooth(left: Float, top: Float, width: Float, height: Float, radii: RectRadii) {
    val c = SmoothCorners.outline(width, height, radii)
    if (c.isEmpty()) return
    moveTo(left + c[0], top + c[1])
    var o = 0
    while (o + SmoothCorners.FLOATS_PER_CUBIC <= c.size) {
        cubicTo(
            left + c[o + 2],
            top + c[o + 3],
            left + c[o + 4],
            top + c[o + 5],
            left + c[o + 6],
            top + c[o + 7],
        )
        o += SmoothCorners.FLOATS_PER_CUBIC
    }
    close()
}
