// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.qa

import io.github.saltboard.data.model.HrvBaseline

/**
 * A value of the synthetic data that the `values` input can set (android/docs/qa-screenshots.md):
 * its [key], its [unit] and the [range] Garmin's API can return for it. An explicit value may go
 * outside the plausible ranges of [SyntheticProfile] on purpose (edge cases), never outside
 * [range]. [whole] values take integers only.
 */
enum class QaValue(
    val key: String,
    val unit: String,
    val range: ClosedFloatingPointRange<Double>,
    val whole: Boolean = true,
) {
    Steps("steps", "steps", 0.0..300_000.0),
    RestingHr("resting_hr", "bpm", 25.0..200.0),
    SleepMinutes("sleep_minutes", "minutes", 0.0..1_440.0),
    SleepScore("sleep_score", "points", 0.0..100.0),
    HrvMs("hrv_ms", "ms", 1.0..300.0),
    BodyBatteryHigh("body_battery_high", "points", 0.0..100.0),
    BodyBatteryLow("body_battery_low", "points", 0.0..100.0),
    Stress("stress", "points", 0.0..100.0),
    ActiveKcal("active_kcal", "kcal", 0.0..15_000.0),
    IntensityModerate("intensity_moderate", "minutes", 0.0..1_440.0),
    IntensityVigorous("intensity_vigorous", "minutes", 0.0..1_440.0),
    Spo2("spo2", "%", 50.0..100.0),
    Vo2Max("vo2max", "ml/kg/min", 10.0..95.0, whole = false),
    WeightKg("weight_kg", "kg", 20.0..350.0, whole = false),
}

/**
 * The `values` input: explicit values of the synthetic data as `key=value` items separated by
 * commas or spaces, e.g. `steps=123456, resting_hr=38, sleep_score=0`. Each one replaces the
 * computed value on every day of the data set, today included (today's value is not scaled by
 * the time of day), so the screens show it as given.
 */
data class QaValues(val values: Map<QaValue, Double> = emptyMap()) {
    operator fun get(value: QaValue): Double? = values[value]

    /** The value of [value] as a whole number, when it is set. */
    fun int(value: QaValue): Int? = values[value]?.toInt()

    companion object {
        val NONE = QaValues()

        fun parse(text: String): QaValues {
            val values = mutableMapOf<QaValue, Double>()
            text.split(',', ' ', ';', '\n', '\t').map(String::trim).filter(String::isNotEmpty)
                .forEach { item ->
                    val raw = item.substringAfter('=', "").trim()
                    val value = key(item)
                    values[value] = number(value, raw)
                }
            checkBodyBattery(values)
            return QaValues(values)
        }

        /** The [QaValue] of a `key=value` [item]. */
        private fun key(item: String): QaValue {
            val key = item.substringBefore('=', "").trim()
            if (key.isEmpty() || item.substringAfter('=', "").isBlank()) {
                throw QaInputException("Value '$item' is not key=value. ${keyList()}")
            }
            return QaValue.entries.firstOrNull { it.key == key }
                ?: throw QaInputException("Unknown value '$key'.${hint(key)} ${keyList()}")
        }

        /** Garmin never reports a day's lowest Body Battery above its highest. */
        private fun checkBodyBattery(values: Map<QaValue, Double>) {
            val high = values[QaValue.BodyBatteryHigh] ?: return
            val low = values[QaValue.BodyBatteryLow] ?: return
            if (low > high) {
                throw QaInputException(
                    "body_battery_low=${low.toInt()} is above body_battery_high=${high.toInt()}: " +
                        "Garmin never reports a day's lowest Body Battery above its highest.",
                )
            }
        }

        private fun number(value: QaValue, raw: String): Double {
            val number = raw.toDoubleOrNull()?.takeIf { it.isFinite() }
            val ok = number != null && number in value.range &&
                (!value.whole || number == Math.floor(number))
            if (!ok) {
                val kind = if (value.whole) "a whole number" else "a number"
                throw QaInputException(
                    "${value.key}=$raw: expected $kind " +
                        "from ${show(value.range.start)} to ${show(value.range.endInclusive)} " +
                        "(${value.unit}).",
                )
            }
            return checkNotNull(number)
        }

        private fun show(number: Double): String =
            if (number == Math.floor(number)) number.toLong().toString() else number.toString()

        /** The key that contains [key] or is contained in it, else the nearest by a few edits. */
        internal fun hint(key: String): String {
            val keys = QaValue.entries.map { it.key }
            val close = keys.firstOrNull { it in key || key in it }
                ?: keys.minBy { distance(it, key) }.takeIf { distance(it, key) <= MAX_HINT_EDITS }
            return close?.let { " Did you mean '$it'?" }.orEmpty()
        }

        /** Levenshtein distance between [a] and [b]. */
        private fun distance(a: String, b: String): Int {
            var previous = IntArray(b.length + 1) { it }
            for (i in a.indices) {
                val current = IntArray(b.length + 1)
                current[0] = i + 1
                for (j in b.indices) {
                    val cost = if (a[i] == b[j]) 0 else 1
                    current[j + 1] = minOf(current[j] + 1, previous[j + 1] + 1, previous[j] + cost)
                }
                previous = current
            }
            return previous[b.length]
        }

        private fun keyList(): String = "Values: " +
            QaValue.entries.joinToString { "${it.key} (${it.unit})" }

        private const val MAX_HINT_EDITS = 3
    }
}

/**
 * The `seed` input: varies the synthetic values of the data set. 0 (an empty input) keeps the
 * values the date gives; any other number gives another plausible account ([SyntheticProfile])
 * and other day-to-day values, the same for the same number. `random` is picked by the workflow
 * (`qa-render.yml`) before the render, so every image of a run has the same seed and the run
 * records it.
 */
object QaSeed {
    const val MAX = 999_999_999L

    fun parse(text: String): Long {
        val value = text.trim()
        if (value.isEmpty()) return 0
        if (value == "random") {
            throw QaInputException(
                "seed=random is picked by the workflow before the render; give a number from 0 " +
                    "to $MAX here.",
            )
        }
        return value.takeIf { it.length <= MAX.toString().length && it.all(Char::isDigit) }
            ?.toLong()
            ?: throw QaInputException(
                "seed=$value: expected empty, random or a number from 0 to $MAX.",
            )
    }
}

/**
 * The person behind a synthetic account: the base values the daily values vary around. [DEFAULT]
 * is the account of seed 0; [of] gives every other seed its own account, each base inside the
 * plausible ranges below, chosen with the review panel (sports physician, sleep specialist,
 * personal trainer; #187):
 *
 * - [baseSteps] 3,000 to 10,000 (a day adds 0 to 6,000, a weekend day 2,500 more);
 * - [baseRestingHr] 44 to 64 bpm (a day adds 0 to 3); the minimum is 3 below, the average while
 *   asleep 4 above, the day's maximum at least 45 above, so resting < asleep average < maximum;
 * - [baseSleepSeconds] 5 h 30 to 7 h 30 asleep (a night adds 0 to 1 h 30), stages 18 % deep,
 *   55 % light, 27 % REM, adding up to the sleep time;
 * - [baseHrvMs] 25 to 70 ms (a night adds 0 to 12), the baseline band around it;
 * - [vo2Max] 32 to 56 ml/kg/min;
 * - [weightGrams] 62 to 105 kg, the BMI (18.6 to 31.5) following the weight at the same height,
 *   the body fat, body water and muscle mass following the BMI.
 */
data class SyntheticProfile(
    val baseSteps: Int,
    val baseRestingHr: Int,
    val baseSleepSeconds: Int,
    val baseHrvMs: Int,
    val vo2Max: Double,
    val weightGrams: Double,
) {
    /** The HRV baseline band around the usual HRV: 38, 42 and 60 ms around 44. */
    val hrvBaseline: HrvBaseline = HrvBaseline(
        lowUpper = baseHrvMs - 6,
        balancedLow = baseHrvMs - 2,
        balancedUpper = baseHrvMs + 16,
    )

    /**
     * Garmin's HRV status of a [weekly] average against [hrvBaseline]: below the band LOW, inside
     * its balanced part BALANCED, else UNBALANCED; so a given `hrv_ms` gets the status it means.
     */
    fun hrvStatus(weekly: Int): String = when {
        weekly < baseHrvMs - 6 -> "LOW"
        weekly in baseHrvMs - 2..baseHrvMs + 16 -> "BALANCED"
        else -> "UNBALANCED"
    }

    companion object {
        val DEFAULT = SyntheticProfile(6_000, 52, 23_400, 44, 47.0, 78_000.0)

        val STEPS = 3_000..10_000
        val RESTING_HR = 44..64
        val SLEEP_SECONDS = 19_800..27_000
        val HRV_MS = 25..70
        val VO2_MAX = 32.0..56.0
        val WEIGHT_GRAMS = 62_000.0..105_000.0

        fun of(seed: Long): SyntheticProfile {
            if (seed == 0L) return DEFAULT
            val random = java.util.Random(seed)
            fun int(range: IntRange) = range.first + random.nextInt(range.last - range.first + 1)
            fun double(range: ClosedFloatingPointRange<Double>) =
                range.start + random.nextDouble() * (range.endInclusive - range.start)
            return SyntheticProfile(
                baseSteps = int(STEPS),
                baseRestingHr = int(RESTING_HR),
                baseSleepSeconds = int(SLEEP_SECONDS),
                baseHrvMs = int(HRV_MS),
                vo2Max = Math.round(double(VO2_MAX) * 10) / 10.0,
                weightGrams = Math.round(double(WEIGHT_GRAMS) / 100) * 100.0,
            )
        }
    }
}

/**
 * The body composition of a weigh-in at [weightGrams] (#187), so a light person is not as fat or as
 * muscular as a heavy one: the default profile's values (BMI 23.4, 18 % fat, 55 % water, 36 kg
 * muscle at 78 kg), the BMI following the weight at the same height, the body fat [FAT_PER_BMI]
 * points more per BMI point (as BMI-based estimates rise) within what a scale reports, the water
 * falling as the fat rises and the muscle following the lean mass.
 */
class SyntheticBody(weightGrams: Double) {
    private val share = weightGrams / SyntheticProfile.DEFAULT.weightGrams

    val bmi: Double = BMI * share

    /** Body fat in %. */
    val fat: Double = (FAT + FAT_PER_BMI * (bmi - BMI)).coerceIn(MIN_FAT, MAX_FAT)

    /** Body water in %: water is in the lean mass. */
    val water: Double = WATER - WATER_PER_FAT * (fat - FAT)

    val muscleGrams: Double = MUSCLE_GRAMS * share * (100 - fat) / (100 - FAT)

    private companion object {
        const val BMI = 23.4
        const val FAT = 18.0
        const val FAT_PER_BMI = 1.2
        const val MIN_FAT = 5.0
        const val MAX_FAT = 60.0
        const val WATER = 55.0
        const val WATER_PER_FAT = 0.73
        const val MUSCLE_GRAMS = 36_000.0
    }
}
