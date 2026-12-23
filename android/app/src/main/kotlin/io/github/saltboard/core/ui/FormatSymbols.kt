// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.ui

import android.content.res.Resources
import io.github.saltboard.R
import io.github.saltboard.core.units.MeasureUnit
import io.github.saltboard.core.units.UnitSymbols

/**
 * Compact unit symbols in the app's language (docs/ux-i18n.md 3.2): "7h 05m" is "7h 05min" in
 * Polish, "km" is "км" in Russian. [Format] also runs outside composition (view models, the share
 * image), so it cannot read string resources itself: `MainActivity` [load]s them on every start
 * (an activity restarts when the language changes); until then, and in JVM tests, the English
 * defaults apply.
 *
 * @property hour the hour symbol of a compact duration ("7h 05m").
 * @property minute the minute symbol of a compact duration.
 * @property bpm heart-rate unit.
 * @property kcal energy unit.
 * @property minutes the unit of a count of minutes ("42 min", intensity minutes).
 * @property thousands a chart axis number in thousands, `%1$s` the number ("12k").
 * @property perMeters the unit of a pace per a number of meters, `%1$s` that number in the
 *   locale's digits ("/100 m" for swims, "/500 m" for the rowing split).
 * @property perYards the same per a number of yards ("/100 yd", swims in yard pools).
 */
data class FormatSymbols(
    val hour: String = "h",
    val minute: String = "m",
    val bpm: String = "bpm",
    val kcal: String = "kcal",
    val minutes: String = "min",
    val thousands: String = "%1\$sk",
    val perMeters: String = "/%1\$s m",
    val perYards: String = "/%1\$s yd",
) {
    companion object {
        /** The symbols in use; replaced by [load], read by [Format]. */
        @Volatile
        var current: FormatSymbols = FormatSymbols()
            private set

        /**
         * Reads the symbols of the current configuration's language, including the
         * [MeasureUnit] symbols ([UnitSymbols]).
         */
        fun load(res: Resources) {
            UnitSymbols.use(
                mapOf(
                    MeasureUnit.Kilometer to res.getString(R.string.unit_symbol_km),
                    MeasureUnit.Mile to res.getString(R.string.unit_symbol_mi),
                    MeasureUnit.Meter to res.getString(R.string.unit_symbol_m),
                    MeasureUnit.Foot to res.getString(R.string.unit_symbol_ft),
                    MeasureUnit.Yard to res.getString(R.string.unit_symbol_yd),
                    MeasureUnit.KilometerPerHour to res.getString(R.string.unit_symbol_kmh),
                    MeasureUnit.MilePerHour to res.getString(R.string.unit_symbol_mph),
                    MeasureUnit.PerKilometer to res.getString(R.string.unit_symbol_per_km),
                    MeasureUnit.PerMile to res.getString(R.string.unit_symbol_per_mi),
                    MeasureUnit.Kilogram to res.getString(R.string.unit_symbol_kg),
                    MeasureUnit.Pound to res.getString(R.string.unit_symbol_lb),
                    MeasureUnit.Milliliter to res.getString(R.string.unit_symbol_ml),
                    MeasureUnit.FluidOunce to res.getString(R.string.unit_symbol_floz),
                    MeasureUnit.Celsius to res.getString(R.string.unit_symbol_celsius),
                    MeasureUnit.Fahrenheit to res.getString(R.string.unit_symbol_fahrenheit),
                ),
            )
            current = FormatSymbols(
                hour = res.getString(R.string.unit_h),
                minute = res.getString(R.string.unit_m),
                bpm = res.getString(R.string.unit_bpm),
                kcal = res.getString(R.string.unit_kcal),
                minutes = res.getString(R.string.unit_min),
                thousands = res.getString(R.string.format_thousands),
                perMeters = res.getString(R.string.unit_symbol_per_meters),
                perYards = res.getString(R.string.unit_symbol_per_yards),
            )
        }

        /** Sets [symbols] directly (tests); the default restores English. */
        internal fun use(symbols: FormatSymbols = FormatSymbols()) {
            current = symbols
        }
    }
}
