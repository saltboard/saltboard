// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.ui.chart

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import io.github.saltboard.core.ui.theme.RectRadii
import io.github.saltboard.core.ui.theme.SaltboardTheme

/** How a segment of [SaltboardStackedBar] is filled, so its colour is never the only cue. */
enum class SegmentFill {
    Solid,

    /** Diagonal stripes in an outline of the colour. */
    Striped,

    /** An outline alone: a share nothing is known about. */
    Outlined,
}

/**
 * One segment of [SaltboardStackedBar].
 *
 * @property level its height as a part of the bar's (above 0, at most 1), standing on the bottom
 *   line: neighbours whose tones are close then differ in height.
 */
@Immutable
data class SaltboardStackSegment(
    val value: Double,
    val color: Color,
    val level: Float = 1f,
    val fill: SegmentFill = SegmentFill.Solid,
)

/**
 * Horizontal stacked proportion bar (design.md: sleep stages, stress proportions). Segments are
 * scaled to their total and separated by 2 dp gaps; the ends are fully rounded, or, where the
 * segments differ in height, every segment has small corners. Legend is the caller's
 * ([SegmentSwatch]).
 */
@Composable
fun SaltboardStackedBar(
    segments: List<SaltboardStackSegment>,
    modifier: Modifier = Modifier,
    height: Dp = 12.dp,
    contentDescription: String? = null,
) {
    val parts = segments.filter { it.value > 0.0 }
    val total = parts.sumOf { it.value }
    val steps = parts.any { it.level < 1f }
    val corners = SaltboardTheme.corners
    val described = if (contentDescription != null) {
        modifier.semantics { this.contentDescription = contentDescription }
    } else {
        modifier
    }
    Canvas(described.fillMaxWidth().height(height)) {
        if (total <= 0.0) return@Canvas
        val gap = 2.dp.toPx()
        val usable = size.width - gap * (parts.size - 1)
        val inner = if (steps) 4.dp.toPx() else 2.dp.toPx()
        val end = if (steps) inner else size.height / 2
        // Segments follow the reading direction: the first one at the start edge (right in RTL).
        val rtl = layoutDirection == LayoutDirection.Rtl
        var offset = 0f
        parts.forEachIndexed { i, segment ->
            val w = (segment.value / total * usable).toFloat()
            val leftEnd = if (rtl) i == parts.lastIndex else i == 0
            val rightEnd = if (rtl) i == 0 else i == parts.lastIndex
            val left = if (rtl) size.width - offset - w else offset
            val rect = Rect(left, size.height * (1f - segment.level), left + w, size.height)
            val radii = RectRadii(
                topLeft = if (leftEnd) end else inner,
                topRight = if (rightEnd) end else inner,
                bottomRight = if (rightEnd) end else inner,
                bottomLeft = if (leftEnd) end else inner,
            )
            drawSegment(segment.fill, segment.color, rect) { corners.roundRectPath(it, radii) }
            offset += w + gap
        }
    }
}

/** The sign of a segment in a legend: a small square with its [color] and [fill]. */
@Composable
fun SegmentSwatch(
    color: Color,
    modifier: Modifier = Modifier,
    fill: SegmentFill = SegmentFill.Solid,
) {
    val corners = SaltboardTheme.corners
    Canvas(modifier.size(10.dp)) {
        val radii = RectRadii(3.dp.toPx())
        drawSegment(fill, color, Rect(Offset.Zero, size)) { corners.roundRectPath(it, radii) }
    }
}

/** Draws one segment into [rect]; [outline] gives its rounded path for a rectangle. */
private fun DrawScope.drawSegment(
    fill: SegmentFill,
    color: Color,
    rect: Rect,
    outline: (Rect) -> Path,
) {
    if (fill == SegmentFill.Solid) {
        drawPath(outline(rect), color)
        return
    }
    val line = OUTLINE.toPx()
    // The outline stays inside the segment.
    val path = outline(rect.deflate(minOf(line, rect.width, rect.height) / 2))
    if (fill == SegmentFill.Striped) clipPath(path) { drawStripes(color, rect) }
    drawPath(path, color, style = Stroke(line))
}

private fun DrawScope.drawStripes(color: Color, rect: Rect) {
    val size: Size = rect.size
    var x = rect.left - size.height
    while (x < rect.right) {
        val foot = Offset(x, rect.bottom)
        drawLine(color, foot, Offset(x + size.height, rect.top), strokeWidth = 2.5.dp.toPx())
        x += 6.dp.toPx()
    }
}

private val OUTLINE = 1.5.dp
