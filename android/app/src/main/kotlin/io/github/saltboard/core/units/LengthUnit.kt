// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.units

/**
 * The unit of the lengths that never follow [UnitSystem] (docs/ux-units.md 1): a swim is measured
 * in its pool's unit, open water and rowing in meters.
 *
 * @property measureUnit the unit as the app writes and speaks it.
 * @property meters meters in one unit.
 */
enum class LengthUnit(val measureUnit: MeasureUnit, val meters: Double) {
    Meters(MeasureUnit.Meter, 1.0),
    Yards(MeasureUnit.Yard, Units.METERS_PER_YARD),
}
