// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.ui.chart

import io.github.saltboard.core.ui.Bidi
import io.github.saltboard.core.ui.Format
import io.github.saltboard.core.ui.unitGap
import java.text.NumberFormat
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.log10
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.roundToLong

/**
 * [count] evenly spaced "clean" axis values covering [dataMin]..[dataMax]. The step is a clean
 * multiple of a power of ten and the first value a multiple of that power (e.g. HR 44..139 ->
 * 40, 90, 140). With [includeZero] the first value is 0 (bars). Always returns [count] (>= 2)
 * values.
 */
fun niceTicks(
    dataMin: Double,
    dataMax: Double,
    count: Int = 3,
    includeZero: Boolean = false,
): List<Double> {
    val intervals = (count - 1).coerceAtLeast(1)
    var lo = if (includeZero) minOf(0.0, dataMin) else dataMin
    var hi = if (includeZero) maxOf(0.0, dataMax) else dataMax
    if (!lo.isFinite() || !hi.isFinite()) return (0..intervals).map { it.toDouble() }
    if (hi <= lo) {
        if (lo == 0.0) {
            hi = 1.0
        } else {
            val pad = maxOf(abs(lo) * 0.1, 1.0)
            lo = if (includeZero && dataMin >= 0) 0.0 else lo - pad
            hi += pad
        }
    }
    val rawStep = (hi - lo) / intervals
    val magnitude = 10.0.pow(floor(log10(rawStep)))
    val start = if (includeZero && lo >= 0) 0.0 else floor(lo / magnitude + 1e-9) * magnitude
    for (m in NICE_MULTIPLIERS) {
        val step = m * magnitude
        if (start + intervals * step >= hi - 1e-9 * step) {
            return (0..intervals).map { cleanDouble(start + it * step) }
        }
    }
    return (0..intervals).map { lo + it * rawStep }
}

/**
 * Three whole axis values for a level that moves little: the middle of [values] and as far below as
 * above it, at least [minSpan] apart in all, so that small ups and downs look small. Null without
 * a value.
 */
fun levelTicks(values: List<Double>, minSpan: Int): List<Double>? {
    val known = values.filter { it.isFinite() }.ifEmpty { return null }
    val low = known.min()
    val high = known.max()
    val middle = floor((low + high) / 2 + 0.5)
    val half = maxOf(ceil(middle - low), ceil(high - middle), ceil(minSpan / 2.0))
    return listOf(middle - half, middle, middle + half)
}

private val NICE_MULTIPLIERS =
    listOf(1.0, 1.5, 2.0, 2.5, 3.0, 4.0, 5.0, 6.0, 8.0, 10.0) +
        listOf(15.0, 20.0, 25.0, 30.0, 40.0, 50.0, 60.0, 80.0, 100.0)

/** Axis label: `8`, `2.5`, `6k`, `12.5k`. */
fun chartAxisNumber(value: Double): String =
    if (abs(value) >= 1_000) Format.thousands(trimNumber(value / 1000)) else trimNumber(value)

/** Tooltip value: integer with grouping, or 1 decimal for small fractional values. */
fun chartValueNumber(value: Double): String {
    val nf = NumberFormat.getNumberInstance(Format.locale())
    val isWhole = abs(value - value.roundToLong()) < 1e-6
    nf.maximumFractionDigits = if (isWhole || abs(value) >= 100) 0 else 1
    return nf.format(value)
}

/** [value] with at most one decimal and no grouping, in the locale's digits and separator. */
private fun trimNumber(value: Double): String {
    val rounded = (value * 10).roundToInt() / 10.0
    return NumberFormat.getNumberInstance(Format.locale()).apply {
        isGroupingUsed = false
        maximumFractionDigits = 1
    }.format(rounded)
}

private fun cleanDouble(v: Double): Double = (v * 1e6).roundToLong() / 1e6

/** [value] with its [unit] as a chart's marker writes it, beside the label of its place. */
internal fun withUnit(value: String, unit: String): String =
    if (unit.isEmpty()) value else Bidi.inSentence(value + unitGap(unit) + unit)

/**
 * Three to five whole axis values covering [min]..[max] in steps a reader counts in ([ROUND_STEPS])
 * and on multiples of the step, so a heart rate of 48 to 150 reads 40, 80, 120, 160 and never 50,
 * 130, 210. The axis that reaches least beyond the data wins, then the one with fewer values. For
 * metrics in whole numbers.
 */
fun roundTicks(min: Double, max: Double): List<Double> {
    if (!min.isFinite() || !max.isFinite()) return listOf(0.0, 1.0, 2.0)
    val high = maxOf(max, min + 1)
    var decade = 1
    while (true) {
        val axes = ROUND_STEPS.mapNotNull { roundAxis(min, high, it * decade) }
        if (axes.isNotEmpty()) {
            return axes.minWith(
                compareBy({
                    it.last() - it.first()
                }, { it.size }),
            )
        }
        decade *= 10
    }
}

/**
 * The smallest span of the value axis of each kind of curve, in its display unit, so that small ups
 * and downs look small: a heart rate that keeps to 145 to 152 bpm is calm, not a storm
 * (android/docs/design.md 5).
 */
enum class CurveSpan(val smallest: Double) {
    HeartRate(20.0),

    /** Minutes per km or mile. */
    Pace(1.0),

    /** km/h or mph. */
    Speed(4.0),

    /** Meters or feet. */
    Elevation(30.0),

    /** Steps or turns per minute. */
    Cadence(20.0),
    ;

    /** [min]..[max], widened around its middle to the [smallest] span; never below 0 for it. */
    fun around(min: Double, max: Double): ClosedFloatingPointRange<Double> {
        val missing = smallest - (max - min)
        if (!missing.isFinite() || missing <= 0) return min..max
        val low = (min - missing / 2).let { if (min >= 0) maxOf(it, 0.0) else it }
        return low..low + smallest
    }
}

/** [roundTicks] of a curve from [min] to [max] over at least the smallest span of its [kind]. */
fun curveTicks(min: Double, max: Double, kind: CurveSpan): List<Double> =
    kind.around(min, max).let { roundTicks(it.start, it.endInclusive) }

/** The multiples of [step] around [min]..[max], at least three; null when they are too many. */
private fun roundAxis(min: Double, max: Double, step: Int): List<Double>? {
    val first = floor(min / step)
    val count = (maxOf(ceil(max / step), first + 2) - first).toInt() + 1
    return if (count > MAX_ROUND_TICKS) null else List(count) { (first + it) * step }
}

private val ROUND_STEPS = listOf(1, 2, 5, 10, 20, 25, 30, 40, 50, 60)

private const val MAX_ROUND_TICKS = 5
