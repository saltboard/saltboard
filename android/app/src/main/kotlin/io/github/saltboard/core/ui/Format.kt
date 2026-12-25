// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.ui

import android.icu.text.DateTimePatternGenerator
import io.github.saltboard.core.metric.MetricChange
import io.github.saltboard.core.metric.PaceLength
import io.github.saltboard.core.units.LengthUnit
import io.github.saltboard.core.units.MeasureUnit
import io.github.saltboard.core.units.UnitSystem
import java.text.DecimalFormatSymbols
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
import kotlin.math.abs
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
        patternFormatter(pattern, locale).withDecimalStyle(DecimalStyle.of(locale))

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
     * Seconds -> `7h 32m`, `42m`, `1h 05m` (Polish `7h 32min`): the symbols of [FormatSymbols], the
     * digits of the locale. To the nearest minute, as every sleep time, stage and average is shown
     * and spoken ([hoursMinutes]); the time of an activity is [activityDuration].
     */
    fun duration(seconds: Number?): String =
        seconds?.let { hoursMinutesText(hoursMinutes(it.toDouble())) } ?: "–"

    /**
     * The time of an activity, or of several, as [duration] writes it but in full minutes: beside
     * its clock 1:19:48 it is `1h 19m`, never `1h 20m` ([activityHoursMinutes]).
     */
    fun activityDuration(seconds: Number?): String =
        seconds?.let { hoursMinutesText(activityHoursMinutes(it.toDouble())) } ?: "–"

    private fun hoursMinutesText(parts: Pair<Long, Long>): String =
        hoursMinutesText(parts.first, parts.second)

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
    private fun hoursMinutesRaw(hours: Long, minutes: Long, sign: String = ""): String =
        hoursMinutesRawParts(hours, minutes, sign).joinToString(" ")

    /** The parts, with [sign] before the first number: `+1h`, `05m`. */
    private fun hoursMinutesRawParts(hours: Long, minutes: Long, sign: String = ""): List<String> {
        val sym = symbols()
        return if (hours > 0) {
            listOf(compact(sign + digits(hours), sym.hour), compact(digits(minutes, 2), sym.minute))
        } else {
            listOf(compact(sign + digits(minutes), sym.minute))
        }
    }

    /** `7h`, the unit right behind its [number], or `පැ 7` where it stands first ([unitStandsFirst]). */
    private fun compact(number: String, unit: String): String =
        if (unitStandsFirst(unit)) "$unit $number" else number + unit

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
     * `HH` without a day-period marker, or to 12-hour `h` with one (when missing, appended, or where
     * the language has it: [LEADING_PERIOD]). A pattern already in the wanted cycle is returned as is.
     */
    internal fun withHourCycle(pattern: String, is24Hour: Boolean): String {
        val fields = unquoted(pattern)
        val has12 = fields.any { it == 'h' || it == 'K' }
        val has24 = fields.any { it == 'H' || it == 'k' }
        return when {
            is24Hour && has12 -> withoutMarker(mapFields(pattern, ::toTwentyFourHour))

            !is24Hour && has24 -> {
                val twelve = mapFields(pattern, ::toTwelveHour)
                val leading = LEADING_PERIOD[locale().language]
                when {
                    markerIndex(twelve) >= 0 -> twelve
                    leading != null -> twelve.replaceFirst("h", leading)
                    else -> "$twelve a"
                }
            }

            else -> pattern
        }
    }

    /**
     * The 12-hour field of the languages that write the day period before the hour but have 24-hour
     * patterns: `ප.ව. 1.05`, `下午1:05`, and in Japanese `午後1:05` with noon as hour 0 (`午後0:05`).
     */
    private val LEADING_PERIOD = mapOf("si" to "a h", "ta" to "a h", "zh" to "ah", "ja" to "aK")

    private const val MINUTES_PER_DAY = 24L * 60

    /** Signed minutes -> `−20m`, `+1h 05m`, `0m` (a true minus sign, like Garmin Connect). */
    fun signedMinutes(minutes: Int): String {
        val total = abs(minutes).toLong()
        val sign = when {
            minutes > 0 -> "+"
            minutes < 0 -> "\u2212"
            else -> ""
        }
        return Bidi.isolate(hoursMinutesRaw(total / 60, total % 60, sign))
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
     * Meters as whole `m` or `yd` (`1,500 m`, `1,640 yd`) in both unit systems: swims, in the
     * pool's [unit], and rowing.
     */
    fun lengthMeasure(meters: Double, unit: LengthUnit = LengthUnit.Meters): Measure =
        Measure(integer(meters / unit.meters), unit.measureUnit)

    /** A short length (stride) in `m` / `ft` with [digits] decimals: 1.12 m is 3.67 ft. */
    fun shortLengthMeasure(meters: Double, units: UnitSystem, digits: Int = 2): Measure =
        Measure(decimal(units.short(meters), digits), units.shortUnit)

    /**
     * Seconds -> whole hours and the remaining minutes, to the nearest minute: the parts of
     * [duration], of the large numbers and of a spoken duration ("6 hours 40 minutes").
     */
    fun hoursMinutes(seconds: Double): Pair<Long, Long> =
        splitHours(MetricChange.wholeMinutes(seconds))

    /** [hoursMinutes] of the time of an activity: its full minutes, the seconds dropped. */
    fun activityHoursMinutes(seconds: Double): Pair<Long, Long> =
        splitHours(MetricChange.fullMinutes(seconds))

    private fun splitHours(wholeMinutes: Double): Pair<Long, Long> {
        val minutes = (wholeMinutes / 60).roundToLong()
        return minutes / 60 to minutes % 60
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

    /**
     * The value of a formatted [number] with decimals ("1,5" in French -> 1.5); null for whole
     * numbers, whose plural form [pluralQuantity] picks, and for anything else.
     */
    fun fraction(number: String): Double? {
        val text = number.trim()
        val locale = locale()
        if (DecimalFormatSymbols.getInstance(locale).decimalSeparator !in text) return null
        val position = ParsePosition(0)
        val parsed = NumberFormat.getNumberInstance(locale).parse(text, position) ?: return null
        return parsed.toDouble().takeIf { position.index == text.length }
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
    fun hours(value: Number): String = compact(integer(value), symbols().hour)

    /** The unit of a count of minutes alone ("min"). */
    fun minutesSymbol(): String = symbols().minutes

    /** The bpm symbol alone, for stat tiles that draw the unit smaller ("bpm"). */
    fun bpmSymbol(): String = symbols().bpm

    /**
     * The unit of a pace per [length], in the locale's words and digits: `/100 m` or `/100 yd` for
     * swims, `/500 m` for the rowing split (`/١٠٠ م`, `/500米`).
     */
    fun paceLengthSymbol(length: PaceLength): String {
        val pattern = when (length.unit) {
            LengthUnit.Meters -> symbols().perMeters
            LengthUnit.Yards -> symbols().perYards
        }
        return pattern.format(locale(), digits(length.count))
    }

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
     * `May 2022` inside a sentence ("Since May 2022"), the month in the form it takes there
     * (Polish `maja 2022`); [DateSkeleton.MONTH_YEAR] gives that of a title (`maj 2022`). One
     * isolated run in right-to-left text (Bidi).
     */
    fun monthYearInText(date: LocalDate, locale: Locale = locale()): String {
        // L is the month standing alone, M the month with other words.
        val pattern = datePattern(DateSkeleton.MONTH_YEAR, locale).replace('L', 'M')
        return Bidi.isolate(formatterOf(pattern, locale).format(date), locale)
    }

    /**
     * A day that may be of another year: `14 Jan` in [today]'s year, `14 Jan 2025` otherwise, so an
     * old weigh-in or estimate never reads as this year's; [long] spells the month out
     * (`14 January`) for TalkBack. One isolated run in right-to-left text (Bidi).
     */
    fun shortDate(
        day: LocalDate,
        today: LocalDate,
        locale: Locale = locale(),
        long: Boolean = false,
    ): String {
        val skeleton = when {
            day.year == today.year && long -> DateSkeleton.DAY_MONTH_LONG
            day.year == today.year -> DateSkeleton.DAY_MONTH
            long -> DateSkeleton.DAY_MONTH_YEAR_LONG
            else -> DateSkeleton.DAY_MONTH_YEAR
        }
        return Bidi.isolate(date(day, skeleton, locale), locale)
    }

    /**
     * A range of dates written the locale's way for a CLDR [skeleton] (docs/ux-i18n.md 3.3), by
     * ICU's `DateIntervalFormat`: the fields both ends share are written once, in the locale's
     * order and with its range separator: [DateSkeleton.DAY_MONTH] gives `1–7 Dec` (en-GB),
     * `Dec 1 – 7` (en-US), `1–7 gru` (pl), `12月1日～7日` (ja) and `12月1日至7日` (zh), each day as
     * [date] writes it ([icuDateRange]). Two dates joined in code would give `1 – 7 12月`. The
     * caller picks a skeleton with the year when the year must show. On the JVM (ICU is a stub)
     * [fallbackRange].
     */
    fun dateRange(
        start: LocalDate,
        end: LocalDate,
        skeleton: String,
        locale: Locale = locale(),
    ): String = runCatching { icuDateRange(start, end, skeleton, locale) }.getOrNull()
        ?.takeIf { it.isNotBlank() }
        ?: fallbackRange(start, end, skeleton, locale)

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
        if (skeleton ==
            DateSkeleton.WEEKDAY_SHORT
        ) {
            return f(start, full) + RANGE_DASH + f(end, full)
        }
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

    /** A weekday name ([style] SHORT "Sun", NARROW "S", FULL "Sunday") in the current locale. */
    fun weekday(day: java.time.DayOfWeek, style: TextStyle): String =
        day.getDisplayName(style, locale())

    /** A month name ([style] SHORT "Dec", FULL "December"; standalone forms) in the locale. */
    fun monthName(month: java.time.Month, style: TextStyle): String =
        month.getDisplayName(style, locale())

    /**
     * A day of this year and a time, `21 Dec, 09:12`, in the locale's order and the phone's
     * 12/24-hour setting ([is24Hour]); one isolated run in right-to-left text.
     */
    fun dayMonthTime(dateTime: LocalDateTime, is24Hour: Boolean): String {
        val skeleton =
            if (is24Hour) DateSkeleton.DAY_MONTH_TIME_24 else DateSkeleton.DAY_MONTH_TIME_12
        val pattern = withHourCycle(datePattern(skeleton), is24Hour)
        return Bidi.isolate(dateTime.format(formatterOf(pattern)))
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
