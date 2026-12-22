// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.ui

import androidx.annotation.PluralsRes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.res.booleanResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import io.github.saltboard.R
import io.github.saltboard.core.units.MeasureUnit
import io.github.saltboard.core.units.UnitSystem
import kotlin.math.roundToLong

/**
 * The user's [UnitSystem] (Settings → Units, docs/ux-units.md), provided at the root of the
 * composition from the preferences; changing the setting recomposes every screen at once.
 */
val LocalUnitSystem = compositionLocalOf { UnitSystem.Metric }

/**
 * [measure] for screen readers, with the unit as words: "6.4 kilometers", "1 mile",
 * "5:32 per mile", "77.2 fluid ounces". TalkBack reads symbols such as "mi" or "fl oz" letter by
 * letter or not at all, so every spoken value goes through here.
 *
 * Whole numbers pick their plural form from the number itself (Polish "2 kilometry", "5
 * kilometrów"); numbers with decimals use the `_fraction` text, because Android plurals only take
 * whole counts and many languages have a separate form for fractions (Polish "6,4 kilometra").
 * Zero uses the `_fraction` text too in languages whose CLDR "one" covers 0 but that say 0 in the
 * plural (`unit_spoken_zero_plural`: Portuguese "0 metros", not "0 metro"; docs/ux-i18n.md 4).
 */
@Composable
fun spokenMeasure(measure: Measure): String {
    val n = measure.number
    val zeroPlural = booleanResource(R.bool.unit_spoken_zero_plural)
    val q = Format.pluralQuantity(n)?.takeUnless { it == 0 && zeroPlural }
    return when (measure.unit) {
        MeasureUnit.Kilometer -> spokenCount(
            q,
            n,
            R.plurals.unit_spoken_km,
            R.string.unit_spoken_km_fraction,
        )

        MeasureUnit.Mile -> spokenCount(
            q,
            n,
            R.plurals.unit_spoken_mi,
            R.string.unit_spoken_mi_fraction,
        )

        MeasureUnit.Meter -> spokenCount(
            q,
            n,
            R.plurals.unit_spoken_m,
            R.string.unit_spoken_m_fraction,
        )

        MeasureUnit.Foot -> spokenCount(
            q,
            n,
            R.plurals.unit_spoken_ft,
            R.string.unit_spoken_ft_fraction,
        )

        MeasureUnit.KilometerPerHour ->
            spokenCount(q, n, R.plurals.unit_spoken_kmh, R.string.unit_spoken_kmh_fraction)

        MeasureUnit.MilePerHour ->
            spokenCount(q, n, R.plurals.unit_spoken_mph, R.string.unit_spoken_mph_fraction)

        MeasureUnit.PerKilometer -> stringResource(R.string.unit_spoken_per_km, n)

        MeasureUnit.PerMile -> stringResource(R.string.unit_spoken_per_mi, n)

        MeasureUnit.Kilogram -> spokenCount(
            q,
            n,
            R.plurals.unit_spoken_kg,
            R.string.unit_spoken_kg_fraction,
        )

        MeasureUnit.Pound -> spokenCount(
            q,
            n,
            R.plurals.unit_spoken_lb,
            R.string.unit_spoken_lb_fraction,
        )

        MeasureUnit.Milliliter -> spokenCount(
            q,
            n,
            R.plurals.unit_spoken_ml,
            R.string.unit_spoken_ml_fraction,
        )

        MeasureUnit.FluidOunce ->
            spokenCount(q, n, R.plurals.unit_spoken_floz, R.string.unit_spoken_floz_fraction)

        MeasureUnit.Celsius ->
            spokenCount(q, n, R.plurals.unit_spoken_celsius, R.string.unit_spoken_celsius_fraction)

        MeasureUnit.Fahrenheit ->
            spokenCount(
                q,
                n,
                R.plurals.unit_spoken_fahrenheit,
                R.string.unit_spoken_fahrenheit_fraction,
            )
    }
}

/** [plural] for a whole count [q], else the [fraction] text; both get [number] as `%1$s`. */
@Composable
private fun spokenCount(q: Int?, number: String, plural: Int, fraction: Int): String =
    if (q != null) pluralStringResource(plural, q, number) else stringResource(fraction, number)

/**
 * A [number] and a unit [symbol] as screen readers should hear them: spelled out when the symbol
 * is a [MeasureUnit] ("3.84 miles"), otherwise as written ("158 bpm", "12").
 */
@Composable
fun spokenValue(number: String, symbol: String): String =
    MeasureUnit.fromSymbol(symbol)?.let { spokenMeasure(Measure(number, it)) }
        ?: "$number $symbol".trim()

/**
 * A pace of [time] per [meters] meters for screen readers: "2:05 per 500 meters", "3:31 per 100
 * meters" (TalkBack reads `/500 m` as a slash and letters); [meters] in the locale's digits.
 */
@Composable
fun spokenPacePerMeters(time: String, meters: Long): String =
    stringResource(R.string.unit_spoken_per_meters, time, Format.digits(meters))

/** A heart rate for screen readers: "158 beats per minute", never the symbol "bpm". */
@Composable
fun spokenBpm(value: Number): String = spokenWhole(R.plurals.unit_spoken_bpm, value)

/** A power for screen readers: "162 watts", never the symbol "W". */
@Composable
fun spokenWatts(value: Number): String = spokenWhole(R.plurals.unit_spoken_watts, value)

/** [value] as a whole number in the words of [plural]. */
@Composable
private fun spokenWhole(@PluralsRes plural: Int, value: Number): String {
    val number = Format.integer(value)
    return pluralStringResource(plural, Format.pluralQuantity(number) ?: 0, number)
}

/**
 * [seconds] for screen readers, in whole hours and minutes as words: "6 hours 40 minutes",
 * "40 minutes", "2 hours" (TalkBack reads "40m" or "40 min" differently per engine). With
 * [withSeconds] the seconds follow, for times drawn as a clock: `8:32` is "8 minutes 32 seconds",
 * not a time of day. Zero parts are left out; a time without any reads as [spokenNoMinutes].
 */
@Composable
fun spokenDuration(seconds: Double, withSeconds: Boolean = false): String {
    val (hours, minutes) = Format.hoursMinutes(seconds)
    val rest = if (withSeconds) seconds.roundToLong() % SECONDS_PER_MINUTE else 0L
    val parts = listOfNotNull(
        spokenPart(R.plurals.unit_spoken_hours, hours),
        spokenPart(R.plurals.unit_spoken_minutes, minutes),
        spokenPart(R.plurals.unit_spoken_seconds, rest),
    )
    return if (parts.isEmpty()) spokenNoMinutes(seconds) else parts.joinToString(" ")
}

private const val SECONDS_PER_MINUTE = 60L

/** [count] in the words of [plural]; null for 0. */
@Composable
private fun spokenPart(@PluralsRes plural: Int, count: Long): String? =
    if (count == 0L) null else pluralStringResource(plural, count.toInt(), count.toInt())

/**
 * A time of [seconds] that rounds to 0 whole minutes, for screen readers: "no time" when it is 0,
 * otherwise "under a minute". Never "0 minutes": in Portuguese and French CLDR "one" covers 0, so
 * the plural would read "0 minuto" (#67, docs/ux-i18n.md 4).
 */
@Composable
fun spokenNoMinutes(seconds: Double): String = stringResource(
    if (seconds > 0.0) R.string.unit_spoken_under_a_minute else R.string.unit_spoken_no_time,
)

/** The unit as a plain word for chart and metric descriptions ("kilometers", "pounds"). */
@Composable
fun unitWord(unit: MeasureUnit): String = when (unit) {
    MeasureUnit.Kilometer -> stringResource(R.string.metric_unit_km_spoken)
    MeasureUnit.Mile -> stringResource(R.string.unit_word_mi)
    MeasureUnit.Kilogram -> stringResource(R.string.metric_unit_kg_spoken)
    MeasureUnit.Pound -> stringResource(R.string.unit_word_lb)
    MeasureUnit.MilePerHour -> stringResource(R.string.unit_word_mph)
    else -> unit.symbol
}
