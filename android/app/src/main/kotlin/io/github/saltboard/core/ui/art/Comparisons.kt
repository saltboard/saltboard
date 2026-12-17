// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.ui.art

import io.github.saltboard.core.ui.Format
import io.github.saltboard.core.ui.Measure
import io.github.saltboard.core.units.UnitSystem
import kotlin.math.roundToInt

/**
 * Playful comparison units (docs/ux-activity-extras.md 1.4). Each is an honest, familiar unit of the same kind as
 * the value: [amount] is one unit in the value's own unit (m).
 */
enum class ComparisonUnit(val amount: Double) {
    /** Elevation gain: a tall coconut palm is about 25 m. */
    Palm(25.0),

    /** Open-water swim distance: one Olympic pool length is 50 m. */
    PoolLength(50.0),
    ;

    /**
     * One unit as the info sheet's "For scale" text gives it, in the locale's digits and unit
     * symbols: a palm in the user's height unit (`25 m` / `82 ft`, like the elevation gain it
     * compares), a pool length always in meters (`50 m`, like the swim distance it compares).
     */
    fun size(units: UnitSystem): Measure = when (this) {
        Palm -> Format.elevationMeasure(amount, units)
        PoolLength -> Format.metersMeasure(amount)
    }
}

/**
 * A value expressed in [unit]s, rounded per docs/ux-activity-extras.md 1.3: to the nearest quarter below 2 units,
 * the nearest half from 2 to 10, a whole number above 10. [quarters] is the rounded amount in quarter units
 * (13 = 3¼). Always shown after the plain number, never instead of it.
 */
data class Comparison(val unit: ComparisonUnit, val quarters: Int) {
    /** The rounded amount, e.g. 3.25. */
    val value: Double get() = quarters / 4.0

    /** Whole units (3 for 3¼). */
    val whole: Int get() = quarters / 4

    /** The fraction in quarters, 0..3 (1 for 3¼). */
    val fractionQuarters: Int get() = quarters % 4

    /**
     * "3¼", "½", "12": the number with a vulgar-fraction character, without the unit word; the
     * whole part in the locale's digits ([Format.integer]: `٣¼` with Arabic-Indic digits).
     */
    val numberText: String
        get() {
            val fraction = FRACTIONS[fractionQuarters]
            return if (whole == 0 && fraction.isNotEmpty()) {
                fraction
            } else {
                "${Format.integer(whole)}$fraction"
            }
        }

    /** Whether the unit word takes its singular form (exactly 1 unit). */
    val isOne: Boolean get() = quarters == 4

    companion object {
        private val FRACTIONS = listOf("", "¼", "½", "¾")

        /**
         * [amount] (in the unit's own unit) as a comparison, or null when missing or below half a unit
         * (10 m of climbing shows just "10 m").
         */
        fun of(amount: Double?, unit: ComparisonUnit): Comparison? {
            val units = (amount ?: return null) / unit.amount
            if (units.isNaN() || units < 0.5) return null
            val quarters = when {
                units < 2.0 -> (units * 4).roundToInt()
                units <= 10.0 -> (units * 2).roundToInt() * 2
                else -> units.roundToInt() * 4
            }
            return Comparison(unit, quarters)
        }
    }
}
