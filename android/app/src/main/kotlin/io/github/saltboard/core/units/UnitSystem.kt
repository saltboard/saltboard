// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.units

/**
 * The measurement system the user reads numbers in (docs/ux-units.md). Garmin's data is always
 * metric (meters, m/s, kg, ml, °C); only the display converts, through `core.ui.Format`.
 *
 * Swims and rowing are the exception: their lengths and paces have a [LengthUnit] of their own in
 * both systems, because the pool (25 m, 25 yd) or the sport defines it, not the user's preference.
 *
 * @property key the value stored in the preferences; never rename it.
 */
enum class UnitSystem(val key: String) {
    /** Kilometers, meters, kg, ml, °C. */
    Metric("metric"),

    /** Miles, feet, pounds, US fluid ounces, °F. */
    Imperial("imperial"),
    ;

    /** Long distances (activities, daily distance) and the base of pace and speed. */
    val distanceUnit: MeasureUnit get() = pick(MeasureUnit.Kilometer, MeasureUnit.Mile)

    /** Short lengths: distances below [shortDistanceBelowMeters], elevation, stride. */
    val shortUnit: MeasureUnit get() = pick(MeasureUnit.Meter, MeasureUnit.Foot)

    val speedUnit: MeasureUnit get() = pick(MeasureUnit.KilometerPerHour, MeasureUnit.MilePerHour)

    val paceUnit: MeasureUnit get() = pick(MeasureUnit.PerKilometer, MeasureUnit.PerMile)

    val weightUnit: MeasureUnit get() = pick(MeasureUnit.Kilogram, MeasureUnit.Pound)

    val volumeUnit: MeasureUnit get() = pick(MeasureUnit.Milliliter, MeasureUnit.FluidOunce)

    val temperatureUnit: MeasureUnit get() = pick(MeasureUnit.Celsius, MeasureUnit.Fahrenheit)

    /** Meters in one [distanceUnit]: 1,000 or 1,609.344. Also the length of a computed split. */
    val metersPerDistanceUnit: Double get() = if (this == Metric) 1000.0 else Units.METERS_PER_MILE

    /**
     * Distances shorter than this are shown in [shortUnit] (850 m; 300 ft): 1 km, or 0.1 mi
     * (161 m), where a tenth of a mile is the smallest step a mile number shows.
     */
    val shortDistanceBelowMeters: Double
        get() = if (this == Metric) 1000.0 else Units.METERS_PER_MILE / 10

    /** Meters -> [distanceUnit]. */
    fun distance(meters: Double): Double = meters / metersPerDistanceUnit

    /** Meters -> [shortUnit] (elevation, stride, short distances). */
    fun short(meters: Double): Double = if (this ==
        Metric
    ) {
        meters
    } else {
        meters / Units.METERS_PER_FOOT
    }

    /** m/s -> km/h or mph. */
    fun speed(metersPerSecond: Double): Double = metersPerSecond * 3600.0 / metersPerDistanceUnit

    /** m/s -> seconds per km or per mile. Positive speeds only. */
    fun paceSeconds(metersPerSecond: Double): Double = metersPerDistanceUnit / metersPerSecond

    /** kg -> kg or lb. */
    fun weight(kilograms: Double): Double =
        if (this == Metric) kilograms else kilograms * Units.POUNDS_PER_KILOGRAM

    /** ml -> ml or US fl oz. */
    fun volume(milliliters: Double): Double =
        if (this == Metric) milliliters else milliliters / Units.MILLILITERS_PER_FLUID_OUNCE

    /** °C -> °C or °F. Not for differences of temperatures (no offset there). */
    fun temperature(celsius: Double): Double =
        if (this == Metric) celsius else celsius * 9.0 / 5.0 + 32.0

    private fun pick(metric: MeasureUnit, imperial: MeasureUnit) =
        if (this == Metric) metric else imperial

    companion object {
        /**
         * Regions (ISO 3166-1 alpha-2) that measure in miles and pounds: the United States, Liberia
         * and Myanmar. Everything else defaults to metric.
         */
        val IMPERIAL_REGIONS: Set<String> = setOf("US", "LR", "MM")

        /** The stored [key] back as a system; null for a missing or unknown key. */
        fun fromKey(key: String?): UnitSystem? = entries.firstOrNull { it.key == key }

        /**
         * Default for a phone in [region] (the locale's country, e.g. "US", "GB"): imperial in
         * [IMPERIAL_REGIONS], metric everywhere else.
         *
         * The United Kingdom gets metric on purpose: it mixes miles (roads) and stones (body
         * weight) with metric for everything else (°C, ml, gym and race distances such as 5K),
         * and neither preset matches that mix exactly; metric matches more of it. UK users who
         * think in miles switch in Settings (docs/ux-units.md 2).
         */
        fun defaultFor(region: String?): UnitSystem =
            if (region != null && region.uppercase() in IMPERIAL_REGIONS) Imperial else Metric
    }
}

/**
 * A unit a number is shown in. [symbol] is the short form drawn after the number ("km", "/mi") in
 * the app's language ([UnitSymbols]); screen readers get a spoken form instead
 * (`core.ui.spokenMeasure`).
 *
 * @property defaultSymbol the English symbol, used until the app's own are loaded and in tests.
 */
enum class MeasureUnit(val defaultSymbol: String) {
    Kilometer("km"),
    Mile("mi"),
    Meter("m"),
    Foot("ft"),
    Yard("yd"),
    KilometerPerHour("km/h"),
    MilePerHour("mph"),
    PerKilometer("/km"),
    PerMile("/mi"),
    Kilogram("kg"),
    Pound("lb"),
    Milliliter("ml"),
    FluidOunce("fl oz"),
    Celsius("°C"),
    Fahrenheit("°F"),
    ;

    /** The symbol drawn after the number, in the app's language ("km"; "км" in Russian). */
    val symbol: String get() = UnitSymbols.of(this)

    companion object {
        /** The unit drawn as [symbol]; null for symbols that are not a [MeasureUnit] ("bpm"). */
        fun fromSymbol(symbol: String): MeasureUnit? = entries.firstOrNull { it.symbol == symbol }
    }
}

/**
 * The unit symbols in the app's language (docs/ux-i18n.md 3.2), set by `core.ui.FormatSymbols`
 * from the string resources when the activity starts; English ([MeasureUnit.defaultSymbol])
 * until then, in JVM tests and for any symbol a translation leaves out.
 */
object UnitSymbols {
    @Volatile
    private var table: Map<MeasureUnit, String> = emptyMap()

    /** The symbol of [unit] in the current table, else its English default. */
    fun of(unit: MeasureUnit): String = table[unit] ?: unit.defaultSymbol

    /** Replaces the table (an empty map restores the English defaults). */
    fun use(symbols: Map<MeasureUnit, String>) {
        table = symbols
    }
}

/** Exact conversion factors (international yard and pound, US customary fluid ounce). */
object Units {
    /** Meters in one international mile. */
    const val METERS_PER_MILE = 1609.344

    /** Meters in one international foot. */
    const val METERS_PER_FOOT = 0.3048

    /** Meters in one international yard. */
    const val METERS_PER_YARD = 0.9144

    /** Kilograms in one avoirdupois pound. */
    const val KILOGRAMS_PER_POUND = 0.45359237

    /** Pounds in one kilogram (about 2.2046). */
    const val POUNDS_PER_KILOGRAM = 1.0 / KILOGRAMS_PER_POUND

    /** Milliliters in one US customary fluid ounce. */
    const val MILLILITERS_PER_FLUID_OUNCE = 29.5735295625
}
