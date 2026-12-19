// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.ui

import android.icu.text.DateIntervalFormat
import android.icu.text.DateTimePatternGenerator
import android.icu.util.DateInterval
import io.github.saltboard.core.units.MeasureUnit
import io.github.saltboard.core.units.UnitSystem
import java.text.DecimalFormatSymbols
import java.text.FieldPosition
import java.text.NumberFormat
import java.text.ParsePosition
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.time.chrono.IsoChronology
import java.time.format.DateTimeFormatter
import java.time.format.DateTimeFormatterBuilder
import java.time.format.DecimalStyle
import java.time.format.FormatStyle
import java.time.format.TextStyle
import java.time.temporal.TemporalAccessor
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.roundToLong

/**
 * Formatting helpers. Words belong in strings.xml; this file only adds unit symbols (km, m, bpm,
 * h, m) in the app's language ([FormatSymbols]). Numbers, digits and dates follow [AppLocale]: the
 * language the screen is shown in, with the phone's region (docs/ux-i18n.md 3). Every measured
 * value is converted and labelled here, in the user's [UnitSystem] (docs/ux-units.md): screens
 * never convert units themselves.
 */
object Format {
    /** The formatting locale ([AppLocale.current]). */
    fun locale(): Locale = AppLocale.current()

    private fun symbols(): FormatSymbols = FormatSymbols.current

    /**
     * A formatter for [pattern] in [locale] that also writes the locale's digits: java.time
     * prints Latin digits unless told otherwise, which would put `6 ديسمبر` next to `١٢٣` on an
     * Arabic phone that uses Arabic-Indic digits (docs/ux-i18n.md 3.4).
     */
    private fun formatterOf(pattern: String, locale: Locale = locale()): DateTimeFormatter =
        DateTimeFormatter.ofPattern(pattern, locale).withDecimalStyle(DecimalStyle.of(locale))

    fun integer(value: Number?): String =
        value?.let { NumberFormat.getIntegerInstance(locale()).format(it.toDouble().roundToLong()) }
            ?: "–"

    fun decimal(value: Double?, digits: Int = 1): String = value?.let {
        NumberFormat.getNumberInstance(locale()).apply {
            minimumFractionDigits = digits
            maximumFractionDigits = digits
        }.format(it)
    } ?: "–"

    /**
     * Seconds -> `7h 32m`, `42m`, `1h 05m` (Polish `7h 32min`): the symbols of
     * [FormatSymbols], the digits of the locale.
     */
    fun duration(seconds: Number?): String {
        val total = seconds?.toDouble()?.roundToLong() ?: return "–"
        return hoursMinutesText(total / 3600, (total % 3600) / 60)
    }

    /**
     * Whole [hours] and [minutes] -> `7h 05m` / `42m` (minutes padded after hours); one bidi
     * isolate in right-to-left languages ([Bidi.isolate]).
     */
    fun hoursMinutesText(hours: Long, minutes: Long): String =
        Bidi.isolate(hoursMinutesRaw(hours, minutes))

    /**
     * [hoursMinutesText] split into its hours and its minutes (`7h`, `05m`; only `42m` under an
     * hour), each one bidi isolate, for a narrow place that sets the minutes on a second line
     * rather than cutting them off (#178).
     */
    fun hoursMinutesParts(hours: Long, minutes: Long): List<String> =
        hoursMinutesRawParts(hours, minutes).map { Bidi.isolate(it) }

    /** [hoursMinutesText] without the isolate, for values that wrap it in a larger run. */
    private fun hoursMinutesRaw(hours: Long, minutes: Long): String =
        hoursMinutesRawParts(hours, minutes).joinToString(" ")

    private fun hoursMinutesRawParts(hours: Long, minutes: Long): List<String> {
        val sym = symbols()
        return if (hours > 0) {
            listOf("${digits(hours)}${sym.hour}", "${digits(minutes, 2)}${sym.minute}")
        } else {
            listOf("${digits(minutes)}${sym.minute}")
        }
    }

    /** Seconds -> `1:12:04` / `42:10` (activity durations). */
    fun clock(seconds: Number?): String {
        val total = seconds?.toDouble()?.roundToLong() ?: return "–"
        val h = total / 3600
        val m = (total % 3600) / 60
        val s = total % 60
        return if (h > 0) "%d:%02d:%02d".format(locale(), h, m, s) else minutesSeconds(total)
    }

    /** Whole seconds -> `m:ss` (`5:32`, `75:04`): paces and short splits, in the locale's digits. */
    fun minutesSeconds(totalSeconds: Long): String =
        "%d:%02d".format(locale(), totalSeconds / 60, totalSeconds % 60)

    /**
     * [value] in the locale's digits without grouping, zero-padded to [minDigits]: `05`, `٠٥` with
     * Arabic-Indic digits.
     */
    fun digits(value: Long, minDigits: Int = 1): String =
        NumberFormat.getIntegerInstance(locale()).apply {
            isGroupingUsed = false
            minimumIntegerDigits = minDigits
        }.format(value)

    /**
     * Wall-clock [time] in the phone's 12/24-hour setting ([is24Hour], from [is24HourClock] in the
     * UI), written the locale's way: `01:00` or `1:00 AM` in English, `13.05` in Finnish,
     * `오후 1:05` in Korean.
     */
    fun timeOfDay(time: LocalTime, is24Hour: Boolean): String =
        time.format(formatterOf(timePattern(is24Hour)))

    /**
     * Fractional local hours since midnight (may be negative or above 24 for overnight chart data,
     * wrapped onto the clock) -> [timeOfDay] to the minute, for chart tooltips and event rows.
     */
    fun hourOfDay(hours: Double, is24Hour: Boolean): String {
        val minutes = Math.floorMod((hours * 60).roundToLong(), MINUTES_PER_DAY)
        return timeOfDay(LocalTime.MIDNIGHT.plusMinutes(minutes), is24Hour)
    }

    /**
     * A compact hour for chart axes, where `13:00` does not fit: `13` (24-hour) or `1 PM`
     * (12-hour, the locale's marker and order). [hour] wraps onto the clock (24 -> midnight).
     */
    fun axisHour(hour: Int, is24Hour: Boolean): String {
        val time = LocalTime.of(Math.floorMod(hour, 24), 0)
        val pattern = withoutMinutes(timePattern(is24Hour)).let {
            if (is24Hour) it.replace("HH", "H") else it
        }
        return time.format(formatterOf(pattern))
    }

    /**
     * A wall-clock window: `01:00–01:20`, `1:00–1:20 AM` (one AM/PM marker when both ends share
     * it, kept on the side where the locale writes it) or `11:40 PM–12:20 AM`.
     */
    fun timeWindow(start: LocalTime, end: LocalTime, is24Hour: Boolean): String {
        val pattern = timePattern(is24Hour)
        val sameHalf = (start.hour < 12) == (end.hour < 12)
        val markerAt = markerIndex(pattern)
        if (is24Hour || !sameHalf || markerAt < 0) {
            return Bidi.isolate("${timeOfDay(start, is24Hour)}–${timeOfDay(end, is24Hour)}")
        }
        val full = formatterOf(pattern)
        val bare = formatterOf(withoutMarker(pattern))
        val markerFirst = markerAt < pattern.indexOfFirst { it == 'h' || it == 'K' }
        return Bidi.isolate(
            if (markerFirst) {
                "${start.format(full)}–${end.format(bare)}"
            } else {
                "${start.format(bare)}–${end.format(full)}"
            },
        )
    }

    /**
     * The locale's short time pattern with its hour cycle switched to the phone's setting: the
     * locale decides separators, padding and where the AM/PM marker goes; the phone decides 12 or
     * 24 hours (as Android's own `DateFormat.getTimeFormat` does).
     */
    internal fun timePattern(is24Hour: Boolean): String =
        withHourCycle(localizedPattern(null, FormatStyle.SHORT), is24Hour)

    private fun localizedPattern(date: FormatStyle?, time: FormatStyle?): String =
        DateTimeFormatterBuilder.getLocalizedDateTimePattern(
            date,
            time,
            IsoChronology.INSTANCE,
            locale(),
        )

    /**
     * Rewrites the hour fields of a date/time [pattern] (quoted literals untouched) to 24-hour
     * `HH` without a day-period marker, or to 12-hour `h` with one (appended when missing). A
     * pattern already in the wanted cycle is returned as is.
     */
    internal fun withHourCycle(pattern: String, is24Hour: Boolean): String {
        val fields = unquoted(pattern)
        val has12 = fields.any { it == 'h' || it == 'K' }
        val has24 = fields.any { it == 'H' || it == 'k' }
        return when {
            is24Hour && has12 -> withoutMarker(mapFields(pattern, ::toTwentyFourHour))

            !is24Hour && has24 -> {
                val twelve = mapFields(pattern, ::toTwelveHour)
                if (markerIndex(twelve) >= 0) twelve else "$twelve a"
            }

            else -> pattern
        }
    }

    /** A 12-hour field (`h`, `K`) as zero-padded 24-hour `HH`; other fields unchanged. */
    private fun toTwentyFourHour(field: String): String = if (field[0] in "hK") "HH" else field

    /** A 24-hour field (`H`, `k`) as 12-hour `h`; other fields unchanged. */
    private fun toTwelveHour(field: String): String = if (field[0] in "Hk") "h" else field

    /** The pattern letters of [pattern] outside quoted literals (quotes become spaces). */
    private fun unquoted(pattern: String): String {
        val out = StringBuilder()
        var quoted = false
        for (c in pattern) {
            if (c == '\'') quoted = !quoted
            out.append(if (quoted || c == '\'') ' ' else c)
        }
        return out.toString()
    }

    /** Replaces each run of one pattern letter outside quotes with [transform] of it. */
    private fun mapFields(pattern: String, transform: (String) -> String): String {
        val out = StringBuilder()
        var quoted = false
        var i = 0
        while (i < pattern.length) {
            val c = pattern[i]
            if (c == '\'') {
                quoted = !quoted
                out.append(c)
                i++
            } else if (!quoted && c.isLetter()) {
                var j = i
                while (j < pattern.length && pattern[j] == c) j++
                out.append(transform(pattern.substring(i, j)))
                i = j
            } else {
                out.append(c)
                i++
            }
        }
        return out.toString()
    }

    /** Index of the AM/PM (or day-period) field outside quotes, or -1. */
    private fun markerIndex(pattern: String): Int = unquoted(pattern).indexOfFirst {
        it in
            DAY_PERIOD
    }

    /** [pattern] without its day-period field and the spaces that tied it to the time. */
    private fun withoutMarker(pattern: String): String {
        val at = markerIndex(pattern)
        if (at < 0) return pattern
        var start = at
        var end = at
        while (end < pattern.length && pattern[end] == pattern[at]) end++
        if (start > 0 && pattern[start - 1].isWhitespace()) {
            while (start > 0 && pattern[start - 1].isWhitespace()) start--
        } else {
            while (end < pattern.length && pattern[end].isWhitespace()) end++
        }
        return withoutMarker(pattern.removeRange(start, end))
    }

    /** [pattern] without its minutes field and the separator before it (`h:mm a` -> `h a`). */
    private fun withoutMinutes(pattern: String): String {
        val at = unquoted(pattern).indexOf('m')
        if (at < 0) return pattern
        var start = at
        var end = at
        while (end < pattern.length && pattern[end] == 'm') end++
        while (start > 0 && !pattern[start - 1].isLetter() && pattern[start - 1] != '\'' &&
            !pattern[start - 1].isWhitespace()
        ) {
            start--
        }
        return pattern.removeRange(start, end)
    }

    private const val MINUTES_PER_DAY = 24L * 60
    private const val DAY_PERIOD = "abB"

    /** Signed minutes -> `−20m`, `+1h 05m`, `0m` (a true minus sign, like Garmin Connect). */
    fun signedMinutes(minutes: Int): String {
        val total = kotlin.math.abs(minutes).toLong()
        val magnitude = hoursMinutesRaw(total / 60, total % 60)
        return Bidi.isolate(
            when {
                minutes > 0 -> "+$magnitude"
                minutes < 0 -> "\u2212$magnitude"
                else -> magnitude
            },
        )
    }

    /** Meters -> `6.4 km` / `4.0 mi` (or `850 m` / `300 ft` for short distances). */
    fun distance(meters: Double?, units: UnitSystem): String =
        meters?.let { distanceMeasure(it, units).text } ?: "–"

    /**
     * The number and unit [distance] shows for [meters]: km or mi with one decimal (none from
     * 100 up), below [UnitSystem.shortDistanceBelowMeters] whole meters or feet. The single place
     * that picks the unit, so text and screen-reader speech ("6.4 kilometers") always agree.
     */
    fun distanceMeasure(meters: Double, units: UnitSystem): Measure =
        if (meters >= units.shortDistanceBelowMeters) {
            val value = units.distance(meters)
            Measure(decimal(value, if (value >= 100) 0 else 1), units.distanceUnit)
        } else {
            Measure(integer(units.short(meters)), units.shortUnit)
        }

    /**
     * Meters always in km or mi with [digits] decimals ("0.3 km", "4.0 mi"): totals that should
     * not switch to meters for small values (Today's distance, period totals).
     */
    fun longDistanceMeasure(meters: Double, units: UnitSystem, digits: Int = 1): Measure =
        Measure(decimal(units.distance(meters), digits), units.distanceUnit)

    /** m/s -> `21.4 km/h` / `13.3 mph`. */
    fun speed(mps: Double?, units: UnitSystem): String =
        mps?.let { speedMeasure(it, units).text } ?: "–"

    /** m/s -> km/h or mph with one decimal. */
    fun speedMeasure(mps: Double, units: UnitSystem): Measure =
        Measure(decimal(units.speed(mps)), units.speedUnit)

    /** m/s -> `5:32 /km` / `8:55 /mi`; "–" for a missing or non-positive speed. */
    fun pace(mps: Double?, units: UnitSystem): String =
        mps?.let { paceMeasure(it, units)?.text } ?: "–"

    /** m/s -> minutes:seconds per km or mile; null for a non-positive speed. */
    fun paceMeasure(mps: Double, units: UnitSystem): Measure? {
        if (mps <= 0.0) return null
        val seconds = units.paceSeconds(mps).roundToLong()
        return Measure(minutesSeconds(seconds), units.paceUnit)
    }

    /** kg -> `72.4 kg` / `159.6 lb`, one decimal. */
    fun weightMeasure(kg: Double, units: UnitSystem): Measure =
        Measure(decimal(units.weight(kg)), units.weightUnit)

    /** kg -> `72.4 kg` / `159.6 lb`. */
    fun weight(kg: Double?, units: UnitSystem): String =
        kg?.let { weightMeasure(it, units).text } ?: "–"

    /**
     * ml -> `2,283 ml` (whole ml) / `77.2 fl oz` (one decimal below 100 fl oz, whole above): a
     * coconut of 330 ml is 11.2 fl oz.
     */
    fun volumeMeasure(ml: Double, units: UnitSystem): Measure {
        val value = units.volume(ml)
        val whole = units == UnitSystem.Metric || value >= 100
        val number = if (whole) integer(value) else decimal(value)
        return Measure(number, units.volumeUnit)
    }

    /** °C -> whole `°C` / `°F` (water temperature). */
    fun temperatureMeasure(celsius: Double, units: UnitSystem): Measure =
        Measure(integer(units.temperature(celsius)), units.temperatureUnit)

    /** Meters of elevation -> whole `m` / `ft` (a 25 m palm is 82 ft). */
    fun elevationMeasure(meters: Double, units: UnitSystem): Measure =
        Measure(integer(units.short(meters)), units.shortUnit)

    /**
     * Meters as whole `m` in both unit systems (`1,500 m`): swims, whose distance is in the pool's
     * unit.
     */
    fun metersMeasure(meters: Double): Measure = Measure(integer(meters), MeasureUnit.Meter)

    /** A short length (stride) in `m` / `ft` with [digits] decimals: 1.12 m is 3.67 ft. */
    fun shortLengthMeasure(meters: Double, units: UnitSystem, digits: Int = 2): Measure =
        Measure(decimal(units.short(meters), digits), units.shortUnit)

    /**
     * Seconds -> whole hours and the remaining minutes, rounded like [duration]: the parts of a
     * spoken duration ("6 hours 40 minutes").
     */
    fun hoursMinutes(seconds: Double): Pair<Long, Long> {
        val total = seconds.roundToLong()
        return total / 3600 to (total % 3600) / 60
    }

    /**
     * The whole count a formatted [number] stands for, to pick a plural form ("1,000" -> 1000,
     * "٣" -> 3); null when it has decimals ("6.4", "1.0") or is not a plain number, where the
     * caller uses its fraction text instead (docs/ux-i18n.md 4).
     */
    fun pluralQuantity(number: String): Int? {
        val text = number.trim()
        val locale = locale()
        if (DecimalFormatSymbols.getInstance(locale).decimalSeparator in text) return null
        val position = ParsePosition(0)
        val parsed = NumberFormat.getIntegerInstance(locale).parse(text, position) ?: return null
        if (text.isEmpty() || position.index != text.length) return null
        return parsed.toLong().coerceIn(Int.MIN_VALUE.toLong(), Int.MAX_VALUE.toLong()).toInt()
    }

    /** Heart rate -> `132 bpm` (one bidi isolate in RTL languages). */
    fun bpm(value: Number?): String =
        value?.let { Bidi.isolate("${integer(it)} ${symbols().bpm}") } ?: "–"

    /** Energy -> `640 kcal` (one bidi isolate in RTL languages). */
    fun kcal(value: Number?): String =
        value?.let { Bidi.isolate("${integer(it)} ${symbols().kcal}") } ?: "–"

    /** The kcal symbol alone, for stat tiles that draw the unit smaller ("kcal"). */
    fun kcalSymbol(): String = symbols().kcal

    /** Whole hours for chart axes: `8h` (the [FormatSymbols.hour] symbol). */
    fun hours(value: Number): String = "${integer(value)}${symbols().hour}"

    /** The unit of a count of minutes alone ("min"). */
    fun minutesSymbol(): String = symbols().minutes

    /** The bpm symbol alone, for stat tiles that draw the unit smaller ("bpm"). */
    fun bpmSymbol(): String = symbols().bpm

    /**
     * The unit of a pace per [meters] meters, in the locale's words and digits: `/100 m` for swims,
     * `/500 m` for the rowing split (`/١٠٠ م`, `/500米`). Meters in both unit systems: the pool's
     * and the rower's (docs/ux-units.md 1).
     */
    fun perMetersSymbol(meters: Long): String = symbols().perMeters.format(locale(), digits(meters))

    /** A chart axis number in thousands: [number] already scaled and formatted ("12" -> "12k"). */
    fun thousands(number: String): String = symbols().thousands.format(locale(), number)

    fun date(date: LocalDate): String = date.format(
        DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(locale())
            .withDecimalStyle(DecimalStyle.of(locale())),
    )

    /**
     * A date (or month) written the locale's way for a CLDR [skeleton] (docs/ux-i18n.md 3.3):
     * [DateSkeleton.DAY_MONTH] is `6 Dec` in British English, `Dec 6` in American English, `6 gru`
     * in Polish and `12月6日` in Japanese. Screens never hard-code `d MMM`: the order of day and
     * month, the separators and the month form differ per language.
     */
    fun date(date: TemporalAccessor, skeleton: String, locale: Locale = locale()): String =
        formatter(skeleton, locale).format(date)

    /**
     * The day of a weigh-in, as the Weight detail hero and Today's Weight card write it:
     * `14 Jan` in [today]'s year, `14 Jan 2025` otherwise, so an old weigh-in never reads as this
     * year's; [long] spells the month out (`14 January`) for TalkBack. One isolated run in
     * right-to-left text (Bidi).
     */
    fun weighInDate(
        weighIn: LocalDate,
        today: LocalDate,
        locale: Locale = locale(),
        long: Boolean = false,
    ): String {
        val skeleton = when {
            weighIn.year == today.year && long -> DateSkeleton.DAY_MONTH_LONG
            weighIn.year == today.year -> DateSkeleton.DAY_MONTH
            long -> DateSkeleton.DAY_MONTH_YEAR_LONG
            else -> DateSkeleton.DAY_MONTH_YEAR
        }
        return Bidi.isolate(date(weighIn, skeleton, locale), locale)
    }

    /**
     * A range of dates written the locale's way for a CLDR [skeleton] (docs/ux-i18n.md 3.3), by
     * ICU's `DateIntervalFormat`: the fields both ends share are written once, in the locale's
     * order and with its range separator: [DateSkeleton.DAY_MONTH] gives `1–7 Dec` (en-GB),
     * `Dec 1 – 7` (en-US), `1–7 gru` (pl), `12月1日～7日` (ja) and `12月1日至7日` (zh). Two dates
     * joined in code would give `1 – 7 12月`. The caller picks a skeleton with the year when the
     * year must show. On the JVM (ICU is a stub) [fallbackRange].
     */
    fun dateRange(
        start: LocalDate,
        end: LocalDate,
        skeleton: String,
        locale: Locale = locale(),
    ): String = runCatching { icuRange(start, end, skeleton, locale) }.getOrNull()
        ?.takeIf { it.isNotBlank() }
        ?: fallbackRange(start, end, skeleton, locale)

    /** [dateRange] by ICU; null where ICU is a stub (JVM unit tests). */
    private fun icuRange(
        start: LocalDate,
        end: LocalDate,
        skeleton: String,
        locale: Locale,
    ): String? {
        val format = DateIntervalFormat.getInstance(skeleton, locale) ?: return null
        // Local dates as UTC midnights, formatted in UTC: no time zone can move a day.
        format.timeZone = android.icu.util.TimeZone.getTimeZone("UTC")
        val interval = DateInterval(epochMillis(start), epochMillis(end))
        return format.format(interval, StringBuffer(), FieldPosition(0))?.toString()
    }

    private fun epochMillis(date: LocalDate): Long = date.toEpochDay() * MILLIS_PER_DAY

    private const val MILLIS_PER_DAY = 86_400_000L

    /**
     * [dateRange] from the fixed patterns of [DateSkeleton] (JVM unit tests): the fields both ends
     * share are written once at the end (`1 – 7 Dec`, `30 Nov – 6 Dec`, `Sep – Dec`); ends in
     * different years both get the year (`29 Dec 2025 – 4 Jan 2026`).
     */
    internal fun fallbackRange(
        start: LocalDate,
        end: LocalDate,
        skeleton: String,
        locale: Locale,
    ): String {
        fun f(date: LocalDate, pattern: String) = date.format(formatterOf(pattern, locale))
        val full = DateSkeleton.fallback(skeleton)
        val hasDay = 'd' in skeleton
        val sameYear = start.year == end.year
        val sameMonth = sameYear && start.month == end.month
        if (sameMonth && (!hasDay || start.dayOfMonth == end.dayOfMonth)) return f(end, full)
        if (!sameYear) {
            val withYear = DateSkeleton.fallback(if ('y' in skeleton) skeleton else "y$skeleton")
            return f(start, withYear) + RANGE_DASH + f(end, withYear)
        }
        val startPattern =
            if (hasDay && sameMonth) "d" else DateSkeleton.fallback(skeleton.replace("y", ""))
        return f(start, startPattern) + RANGE_DASH + f(end, full)
    }

    /** The separator of [fallbackRange]: an en dash with spaces. */
    private const val RANGE_DASH = " – "

    /** The [DateTimeFormatter] for [skeleton] in [locale] (cached per locale). */
    fun formatter(skeleton: String, locale: Locale = locale()): DateTimeFormatter =
        FORMATTERS.getOrPut(locale.toLanguageTag() + "|" + skeleton) {
            runCatching { formatterOf(datePattern(skeleton, locale), locale) }
                .getOrElse { formatterOf(DateSkeleton.fallback(skeleton), locale) }
        }

    /**
     * The locale's best pattern for [skeleton] from ICU's `DateTimePatternGenerator`; on the JVM
     * (unit tests, where android.icu is a stub) a fixed English pattern.
     */
    internal fun datePattern(skeleton: String, locale: Locale = locale()): String =
        runCatching { DateTimePatternGenerator.getInstance(locale)?.getBestPattern(skeleton) }
            .getOrNull()
            ?.takeIf { it.isNotBlank() }
            ?: DateSkeleton.fallback(skeleton)

    private val FORMATTERS = ConcurrentHashMap<String, DateTimeFormatter>()

    /**
     * A date and time, `4 Dec 2026, 09:12`, in the phone's 12/24-hour setting ([is24Hour]); null
     * keeps the locale's own hour cycle.
     */
    fun dateTime(dateTime: LocalDateTime, is24Hour: Boolean? = null): String {
        val pattern = localizedPattern(FormatStyle.MEDIUM, FormatStyle.SHORT)
            .let { if (is24Hour == null) it else withHourCycle(it, is24Hour) }
        return dateTime.format(formatterOf(pattern))
    }

    /**
     * A weekday and time of day, `Sun 07:12` or `Sun 7:12 AM`, in the phone's 12/24-hour setting
     * ([is24Hour]): for rows that only need to tell the days of one week apart.
     */
    fun weekdayTime(dateTime: LocalDateTime, is24Hour: Boolean): String {
        val day = dateTime.dayOfWeek.getDisplayName(TextStyle.SHORT, locale())
        return "$day ${timeOfDay(dateTime.toLocalTime(), is24Hour)}"
    }

    /** A weekday name ([style] SHORT "Sun", NARROW "S", FULL "Sunday") in the current locale. */
    fun weekday(day: java.time.DayOfWeek, style: TextStyle): String =
        day.getDisplayName(style, locale())

    /** A month name ([style] SHORT "Dec", FULL "December"; standalone forms) in the locale. */
    fun monthName(month: java.time.Month, style: TextStyle): String =
        month.getDisplayName(style, locale())

    /**
     * A short date and time, `04/12/2026, 09:12`, in the phone's 12/24-hour setting ([is24Hour]).
     */
    fun shortDateTime(dateTime: LocalDateTime, is24Hour: Boolean): String {
        val pattern =
            withHourCycle(localizedPattern(FormatStyle.SHORT, FormatStyle.SHORT), is24Hour)
        return dateTime.format(formatterOf(pattern))
    }

    /**
     * When the app was built, in the phone's time zone with the zone's city:
     * "4 Dec 2026, 09:12 (Dubai)".
     *
     * @param builtAt the CI build time (an instant, stored in UTC in `BuildConfig`).
     * @param zone the phone's time zone ([ZoneId.systemDefault] in the app).
     * @param is24Hour the phone's 12/24-hour setting; null keeps the locale's hour cycle.
     */
    fun buildTime(builtAt: Instant, zone: ZoneId, is24Hour: Boolean? = null): String =
        "${dateTime(LocalDateTime.ofInstant(builtAt, zone), is24Hour)} (${zoneCity(zone)})"

    /**
     * A short, readable name of [zone]: the city of a region zone ("Asia/Dubai" → "Dubai",
     * "America/Argentina/Buenos_Aires" → "Buenos Aires"), else the zone's short name ("UTC",
     * "GMT+04:00") for fixed offsets and `Etc/` zones, which have no city.
     */
    fun zoneCity(zone: ZoneId): String {
        val id = zone.id
        val region = '/' in id && !id.startsWith("Etc/") && !id.startsWith("SystemV/")
        return if (region) {
            id.substringAfterLast('/').replace('_', ' ')
        } else {
            zone.getDisplayName(TextStyle.SHORT, locale())
        }
    }
}

/**
 * A formatted number ("6.4", "5:32") and its [unit]. [text] is what the screen draws; screen
 * readers use `spokenMeasure` so the unit is read as a word.
 */
data class Measure(val number: String, val unit: MeasureUnit) {
    /** "6.4 km", "5:32 /km"; one bidi isolate in RTL languages, so the pair never splits. */
    val text: String get() = Bidi.isolate("$number ${unit.symbol}")
}

/**
 * CLDR date skeletons the app uses (docs/ux-i18n.md 3.3), each with the fixed English pattern used
 * before the app followed the locale's own order (and still used on the JVM, where ICU is a stub).
 */
object DateSkeleton {
    /** `6 Dec`. */
    const val DAY_MONTH = "MMMd"

    /** `6 December`. */
    const val DAY_MONTH_LONG = "MMMMd"

    /** `6 Dec 2026`. */
    const val DAY_MONTH_YEAR = "yMMMd"

    /** `6 December 2026`. */
    const val DAY_MONTH_YEAR_LONG = "yMMMMd"

    /** `Sun 6 Dec`. */
    const val WEEKDAY_DAY_MONTH = "MMMEd"

    /**
     * `Sun, 6 Dec`: a day title. The same fields as [WEEKDAY_DAY_MONTH] in another order, which
     * ICU treats as the same skeleton; only the JVM fallback differs (it keeps the comma).
     */
    const val DAY_TITLE = "EMMMd"

    /** `Sun 6 Dec 2026`. */
    const val WEEKDAY_DAY_MONTH_YEAR = "yMMMEd"

    /** `Sun, 6 Dec 2026`: [DAY_TITLE] with the year (on the JVM the comma stays). */
    const val DAY_TITLE_YEAR = "yEMMMd"

    /** `Sunday 6 December`. */
    const val WEEKDAY_DAY_MONTH_LONG = "MMMMEEEEd"

    /** `Sun 6`. */
    const val WEEKDAY_DAY = "Ed"

    /** `December` (standalone month: `grudzień` in Polish, `12月` in Japanese). */
    const val MONTH = "MMMM"

    /** `Dec` (a month in a range: `Sep – Dec`). */
    const val MONTH_SHORT = "MMM"

    /** `December 2026` (standalone month: `grudzień 2026` in Polish). */
    const val MONTH_YEAR = "yMMMM"

    /** `Dec 2026`. */
    const val MONTH_YEAR_SHORT = "yMMM"

    private val FALLBACK = mapOf(
        DAY_MONTH to "d MMM",
        DAY_MONTH_LONG to "d MMMM",
        DAY_MONTH_YEAR to "d MMM yyyy",
        DAY_MONTH_YEAR_LONG to "d MMMM yyyy",
        WEEKDAY_DAY_MONTH to "EEE d MMM",
        DAY_TITLE to "EEE, d MMM",
        WEEKDAY_DAY_MONTH_YEAR to "EEE d MMM yyyy",
        DAY_TITLE_YEAR to "EEE, d MMM yyyy",
        MONTH to "LLLL",
        MONTH_SHORT to "MMM",
        WEEKDAY_DAY_MONTH_LONG to "EEEE d MMMM",
        WEEKDAY_DAY to "EEE d",
        MONTH_YEAR to "LLLL yyyy",
        MONTH_YEAR_SHORT to "MMM yyyy",
    )

    /** The fixed pattern for [skeleton] (the skeleton itself for one not listed here). */
    fun fallback(skeleton: String): String = FALLBACK[skeleton] ?: skeleton
}
