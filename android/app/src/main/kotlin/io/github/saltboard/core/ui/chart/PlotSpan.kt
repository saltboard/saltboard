// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.ui.chart

/**
 * Horizontal geometry of a chart's plot area in the reading direction (docs/ux-i18n.md 2.2).
 *
 * Compose `Canvas` does not mirror by itself, so every chart in this package maps its x values
 * through a span: in left-to-right layouts time runs left → right and the value axis sits at the
 * right edge; in right-to-left layouts (Arabic) time runs right → left, older at the right like the
 * text, and the value axis moves to the left edge. Only geometry mirrors: text is drawn upright
 * and numbers stay left-to-right.
 *
 * @property left left edge of the plot, px.
 * @property right right edge of the plot, px (`>= left`).
 * @property rtl whether the layout reads right to left.
 */
data class PlotSpan(val left: Float, val right: Float, val rtl: Boolean) {
    /** Plot width, px (at least 1, so fractions never divide by zero). */
    val width: Float get() = (right - left).coerceAtLeast(1f)

    /** The start edge, where time begins: left in LTR, right in RTL. */
    val start: Float get() = if (rtl) right else left

    /** The x (px) of [fraction] (0 = the start of the time axis, 1 = its end). */
    fun xAt(fraction: Float): Float = if (rtl) right - fraction * width else left + fraction * width

    /** The fraction (0..1, clamped) of the time axis at the pixel [x]; inverse of [xAt]. */
    fun fractionAt(x: Float): Float =
        (if (rtl) (right - x) / width else (x - left) / width).coerceIn(0f, 1f)

    /** The slot (0 until [count]) under the pixel [x], the plot split into [count] equal slots. */
    fun slotAt(x: Float, count: Int): Int =
        (fractionAt(x) * count).toInt().coerceIn(0, (count - 1).coerceAtLeast(0))

    /**
     * The left x (px) of a value-axis label [labelWidth] wide, [gap] px outside the plot on its end
     * side: right of the plot in LTR, left of it (right-aligned to the plot edge) in RTL.
     */
    fun axisLabelX(labelWidth: Float, gap: Float): Float =
        if (rtl) left - gap - labelWidth else right + gap

    /**
     * The left x (px) of a label [labelWidth] wide placed at the start edge inside the plot (goal
     * labels, the "faster"/"slower" words).
     */
    fun startLabelX(labelWidth: Float): Float =
        if (rtl) (right - labelWidth).coerceAtLeast(left) else left

    /** The left and right px of a stretch between fractions [from] and [to], in either order. */
    fun between(from: Float, to: Float): Pair<Float, Float> {
        val a = xAt(from)
        val b = xAt(to)
        return minOf(a, b) to maxOf(a, b)
    }

    companion object {
        /**
         * The plot of a canvas [totalWidth] px wide that leaves [axisWidth] px for the value axis on
         * the end side and keeps at least [minPlotWidth] px for the plot.
         */
        fun of(
            totalWidth: Float,
            axisWidth: Float,
            rtl: Boolean,
            minPlotWidth: Float = 1f,
        ): PlotSpan {
            val plotWidth = (totalWidth - axisWidth).coerceAtLeast(minPlotWidth)
            val left = if (rtl) (totalWidth - plotWidth).coerceAtLeast(0f) else 0f
            return PlotSpan(left, left + plotWidth, rtl)
        }
    }
}
