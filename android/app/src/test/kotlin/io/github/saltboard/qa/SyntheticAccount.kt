// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.qa

import io.github.saltboard.core.time.AppClock
import io.github.saltboard.core.time.DateRange
import io.github.saltboard.core.time.localTime
import io.github.saltboard.data.model.Activity
import io.github.saltboard.data.model.ActivityListItem
import io.github.saltboard.data.model.BodyBatteryDay
import io.github.saltboard.data.model.BodyBatteryDescriptor
import io.github.saltboard.data.model.BodyBatteryEventV2
import io.github.saltboard.data.model.BodyBatteryV2
import io.github.saltboard.data.model.CaloriesV2
import io.github.saltboard.data.model.DailySleep
import io.github.saltboard.data.model.DailySummary
import io.github.saltboard.data.model.DailySummaryV2
import io.github.saltboard.data.model.FitnessAge
import io.github.saltboard.data.model.GoalValueV2
import io.github.saltboard.data.model.HeartRateDay
import io.github.saltboard.data.model.HeartRateV2
import io.github.saltboard.data.model.HrvDay
import io.github.saltboard.data.model.HrvSummary
import io.github.saltboard.data.model.IndexedKey
import io.github.saltboard.data.model.IntensityMinutesV2
import io.github.saltboard.data.model.MaxMetDay
import io.github.saltboard.data.model.MovementV2
import io.github.saltboard.data.model.SleepScore
import io.github.saltboard.data.model.SleepScores
import io.github.saltboard.data.model.StressV2
import io.github.saltboard.data.model.ValueStatsV2
import io.github.saltboard.data.model.WeightEntry
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import kotlin.math.roundToInt
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonPrimitive

/**
 * A made-up Garmin account for one [QaDataSet], seen on [now] in [zone]: every value is computed
 * from the date and the [seed] (the same date and seed always give the same numbers), relative to
 * today, so the screens always show recent data. Seed 0 is the account the date alone gives; any
 * other seed gives another plausible person ([SyntheticProfile]) and other day-to-day values.
 * [values] replace computed values on every day ([QaValues]). Nothing comes from a real person: no
 * names, no locations, no GPS tracks, and activity ids are small made-up numbers
 * ([FIRST_ACTIVITY_ID] on). With [inTown] the newest activity, a wakesurf session, is the one off the
 * invented town ([QaPlace]).
 */
class SyntheticAccount(
    val dataSet: QaDataSet,
    private val now: LocalDateTime,
    private val zone: ZoneId,
    private val seed: Long = 0,
    private val values: QaValues = QaValues.NONE,
    private val inTown: Boolean = false,
) {
    /** The account seen at the time of [clock], the one the app under test reads too. */
    constructor(
        dataSet: QaDataSet,
        clock: AppClock,
        seed: Long = 0,
        values: QaValues = QaValues.NONE,
        inTown: Boolean = false,
    ) : this(
        dataSet,
        clock.today().atTime(clock.localTime()),
        clock.zone,
        seed,
        values,
        inTown,
    )

    val today: LocalDate = now.toLocalDate()

    /** The moment the account is seen at, in epoch milliseconds. */
    val nowMillis: Long = now.atZone(zone).toInstant().toEpochMilli()

    /** The person behind the account: the base values of [seed]. */
    val profile: SyntheticProfile = SyntheticProfile.of(seed)

    /** The first day with data ([QaDataSet.firstDay]). */
    val firstDay: LocalDate = dataSet.firstDay(today)

    private val changes = SyntheticChanges(dataSet, today)

    /** Whether the account has wellness data on [date]. */
    fun hasDay(date: LocalDate): Boolean =
        !date.isBefore(firstDay) && !date.isAfter(today) && !dataSet.isGap(date, today)

    // ------------------------------------------------------------------ daily values

    /** A stable pseudo-random number in 0..1 for [date], [salt] and the [seed]. */
    private fun noise(date: LocalDate, salt: Int): Double {
        var x = date.toEpochDay() * MIX_A + salt * MIX_B + seed * MIX_C
        x = x xor (x ushr SHIFT_A)
        x *= MIX_C
        x = x xor (x ushr SHIFT_B)
        return (x and MASK).toDouble() / MASK
    }

    /** Share of [date] gone by: 1 for past days, the time of day for today. */
    private fun dayShare(date: LocalDate): Double =
        if (date == today) now.toLocalTime().toSecondOfDay() / SECONDS_PER_DAY else 1.0

    fun steps(date: LocalDate): Int = values.int(QaValue.Steps) ?: run {
        val weekend = if (date.dayOfWeek.value >= WEEKEND) WEEKEND_STEPS else 0
        val base = profile.baseSteps + weekend + STEP_SPREAD * noise(date, 1)
        (base * changes.steps(date) * dayShare(date)).roundToInt()
    }

    fun restingHr(date: LocalDate): Int = values.int(QaValue.RestingHr) ?: run {
        val insight = dataSet == QaDataSet.RestingHrInsight &&
            !date.isBefore(today.minusDays(INSIGHT_DAYS - 1))
        profile.baseRestingHr + (RHR_SPREAD * noise(date, 2)).roundToInt() +
            if (insight) RHR_RISE else 0
    }

    private fun effort(date: LocalDate) = SyntheticEffort(activityOn(date), date, restingHr(date))

    /** Two-minute samples up to now: lowest just after midnight, highest in the day's [effort]. */
    private fun heartRates(date: LocalDate): List<Pair<LocalDateTime, Int>> {
        val effort = effort(date)
        return List((dayShare(date) * SAMPLES_PER_DAY).toInt()) { i ->
            val time = date.atStartOfDay().plusMinutes(i * SAMPLE_MINUTES)
            val rise = if (time.hour in 7..22) {
                AWAKE_RISE + (AWAKE_SPREAD * noise(date, 100 + i)).roundToInt()
            } else {
                (time.hour - NIGHT_DIP).coerceAtMost(2)
            }
            time to (effort.at(time) ?: (restingHr(date) + rise))
        }
    }

    private fun minHr(date: LocalDate): Int = restingHr(date) - NIGHT_DIP

    /** The highest of [heartRates], in every answer that names it. */
    private fun maxHr(date: LocalDate): Int = effort(date).let { effort ->
        if (effort.isOver(now)) {
            effort.peak
        } else {
            heartRates(date).maxOfOrNull { it.second } ?: minHr(date)
        }
    }

    fun sleepSeconds(date: LocalDate): Int = values.int(QaValue.SleepMinutes)?.let { it * 60 }
        ?: (profile.baseSleepSeconds + SLEEP_SPREAD * noise(date, 3)).roundToInt()
            .plus(changes.sleep(date))

    private fun sleepScore(date: LocalDate): Int =
        values.int(QaValue.SleepScore) ?: (60 + (35 * noise(date, 14)).roundToInt())

    private fun hrvMs(date: LocalDate): Int = values.int(QaValue.HrvMs)
        ?: (profile.baseHrvMs + (HRV_SPREAD * noise(date, 4)).roundToInt())

    fun bodyBatteryHigh(date: LocalDate): Int {
        val computed = 70 + (25 * noise(date, 5)).roundToInt()
        return values.int(QaValue.BodyBatteryHigh)
            ?: values.int(QaValue.BodyBatteryLow)?.let { maxOf(computed, it) }
            ?: computed
    }

    fun bodyBatteryLow(date: LocalDate): Int {
        val computed = 10 + (20 * noise(date, 6)).roundToInt()
        return values.int(QaValue.BodyBatteryLow)
            ?: values.int(QaValue.BodyBatteryHigh)?.let { minOf(computed, it) }
            ?: computed
    }

    /** The Body Battery charged during the night that ends on [date]: 35 to 65. */
    private fun overnightCharge(date: LocalDate): Int = 35 + (30 * noise(date, 20)).roundToInt()

    private fun stress(date: LocalDate): Int =
        values.int(QaValue.Stress) ?: (18 + (22 * noise(date, 7)).roundToInt())

    /** The day's highest stress level: 50 above the average, at most 100. */
    private fun maxStress(date: LocalDate): Int = minOf(MAX_LEVEL, stress(date) + 50)

    private fun moderate(date: LocalDate): Int = values.int(QaValue.IntensityModerate)
        ?: (45 * noise(date, 8) * changes.intensity(date) * dayShare(date)).roundToInt()

    private fun vigorous(date: LocalDate): Int = values.int(QaValue.IntensityVigorous)
        ?: (25 * noise(date, 9) * changes.intensity(date) * dayShare(date)).roundToInt()

    private fun activeKcal(date: LocalDate): Double = values[QaValue.ActiveKcal]
        ?: ((250 + 600 * noise(date, 10)) * dayShare(date))

    /** SpO2 average and lowest in %: 96 and 91, or around the given average. */
    private val spo2Average: Double = values[QaValue.Spo2] ?: SPO2_AVERAGE
    private val spo2Lowest: Int = values.int(QaValue.Spo2)?.let { maxOf(0, it - 5) } ?: SPO2_LOWEST

    private fun distance(date: LocalDate): Int = (steps(date) * STRIDE_M).roundToInt()

    /** The level now, or at the end of a past day. */
    private fun bodyBatteryLatest(date: LocalDate): Int = bodyBatteryLow(date).let {
        if (date == today) BB_NOW.coerceIn(it, bodyBatteryHigh(date)) else it
    }

    // ------------------------------------------------------------------ one day

    fun dailySummary(date: LocalDate): DailySummary? = date.takeIf(::hasDay)?.let {
        DailySummary(
            calendarDate = "$date",
            totalSteps = steps(date),
            dailyStepGoal = dataSet.stepGoal(date),
            totalDistanceMeters = distance(date),
            activeKilocalories = activeKcal(date),
            bmrKilocalories = BMR * dayShare(date),
            totalKilocalories = activeKcal(date) + BMR * dayShare(date),
            moderateIntensityMinutes = moderate(date),
            vigorousIntensityMinutes = vigorous(date),
            intensityMinutesGoal = INTENSITY_GOAL,
            restingHeartRate = restingHr(date),
            minHeartRate = minHr(date),
            maxHeartRate = maxHr(date),
            bodyBatteryHighestValue = bodyBatteryHigh(date),
            bodyBatteryLowestValue = bodyBatteryLow(date),
            bodyBatteryMostRecentValue = bodyBatteryLatest(date),
            bodyBatteryChargedValue = 60,
            bodyBatteryDrainedValue = 65,
            averageStressLevel = stress(date),
            maxStressLevel = maxStress(date),
            stressQualifier = "BALANCED",
            restStressPercentage = 45.0,
            lowStressPercentage = 30.0,
            mediumStressPercentage = 15.0,
            highStressPercentage = 5.0,
            averageSpo2 = spo2Average.takeIf { dataSet.hasSpo2 },
            lowestSpo2 = spo2Lowest.takeIf { dataSet.hasSpo2 },
            floorsAscended = (12 * noise(date, 12) * dayShare(date)),
            includesWellnessData = true,
            wellnessEndTimeGmt = gmt(if (date == today) now else date.plusDays(1).atStartOfDay()),
        )
    }

    fun sleep(date: LocalDate): DailySleep? = date.takeIf(::hasDay)
        ?.takeIf { dataSet != QaDataSet.PartlyLoadedPeriod }
        ?.let {
            val start = date.minusDays(
                1,
            ).atTime(BEDTIME).plusMinutes((40 * noise(date, 13)).toLong())
            val asleep = sleepSeconds(date)
            val end = start.plusSeconds(asleep + AWAKE_SECONDS.toLong())
            val score = sleepScore(date)
            DailySleep(
                calendarDate = "$date",
                sleepTimeSeconds = asleep,
                deepSleepSeconds = asleep * 18 / 100,
                lightSleepSeconds = asleep * 55 / 100,
                // The rest, so the stages add up to the sleep time.
                remSleepSeconds = asleep - asleep * 18 / 100 - asleep * 55 / 100,
                awakeSleepSeconds = AWAKE_SECONDS,
                sleepStartTimestampGMT = epochMillis(start),
                sleepStartTimestampLocal = start.toInstant(ZoneOffset.UTC).toEpochMilli(),
                sleepEndTimestampLocal = end.toInstant(ZoneOffset.UTC).toEpochMilli(),
                avgHeartRate = restingHr(date) + 4.0,
                averageSpO2Value = spo2Average - 1,
                lowestSpO2Value = spo2Lowest - 1,
                sleepScores = SleepScores(
                    overall = SleepScore(value = score, qualifierKey = sleepQualifier(score)),
                ),
            )
        }

    fun hrv(date: LocalDate): HrvDay? = hrvSummary(date)?.let { HrvDay(hrvSummary = it) }

    private fun hrvSummary(date: LocalDate): HrvSummary? = date.takeIf(::hasDay)
        ?.takeIf { dataSet.hasHrv }
        ?.let {
            val weekly = values.int(QaValue.HrvMs) ?: (profile.baseHrvMs + HRV_SPREAD / 2)
            HrvSummary(
                calendarDate = "$date",
                weeklyAvg = weekly,
                lastNightAvg = hrvMs(date),
                status = hrvStatus(date, weekly),
                baseline = profile.hrvBaseline,
            )
        }

    /** Nights of a new account before its synthetic HRV has a status. */
    private fun hrvStatus(date: LocalDate, weekly: Int): String =
        if (date.isBefore(firstDay.plusDays(HRV_STATUS_NIGHTS - 1))) {
            "NONE"
        } else {
            changes.hrvStatus(date, profile.hrvStatus(weekly))
        }

    fun heartRate(date: LocalDate): HeartRateDay? = date.takeIf(::hasDay)?.let {
        val samples = heartRates(date).map { (time, bpm) ->
            JsonArray(listOf(JsonPrimitive(epochMillis(time)), JsonPrimitive(bpm)))
        }
        HeartRateDay(
            calendarDate = "$date",
            restingHeartRate = restingHr(date),
            minHeartRate = minHr(date),
            maxHeartRate = maxHr(date),
            heartRateValueDescriptors = listOf(
                IndexedKey(0, "timestamp"),
                IndexedKey(1, "heartrate"),
            ),
            heartRateValues = samples,
        )
    }

    fun fitnessAge(date: LocalDate): FitnessAge? =
        date.takeIf { hasDay(it) && !dataSet.isNew }?.let {
            FitnessAge(
                fitnessAge = 35.4 + changes.fitnessAge(date),
                chronologicalAge = 41,
                achievableFitnessAge = 32.0,
                components = body.fitnessComponents(date, restingHr(date), WEIGH_EVERY),
            )
        }

    // ------------------------------------------------------------------ ranges

    private fun days(range: DateRange): List<LocalDate> =
        generateSequence(range.start) { it.plusDays(1) }
            .takeWhile { !it.isAfter(range.endInclusive) }
            .filter(::hasDay)
            .toList()

    fun dailySummaries(range: DateRange): List<DailySummaryV2> = days(range).map { date ->
        DailySummaryV2(
            calendarDate = "$date",
            bodyBattery = BodyBatteryV2(
                maxValue = bodyBatteryHigh(date),
                minValue = bodyBatteryLow(date),
                latestValue = bodyBatteryLatest(date),
                // The night ending on the day: its charge, and a nap that never counts as one.
                activityEvents = listOf(
                    BodyBatteryEventV2("SLEEP", overnightCharge(date)),
                    BodyBatteryEventV2("NAP", 6),
                ),
            ),
            calories = CaloriesV2(
                burnedActive = activeKcal(date),
                burnedTotal = activeKcal(date) + BMR * dayShare(date),
            ),
            heartRate = HeartRateV2(
                maxValue = maxHr(date),
                restingValue = restingHr(date),
            ),
            intensityMinutes = IntensityMinutesV2(
                goal = INTENSITY_GOAL,
                moderate = moderate(date),
                vigorous = vigorous(date),
            ),
            movement = MovementV2(
                steps = GoalValueV2(
                    value = steps(date).toDouble(),
                    goal = dataSet.stepGoal(date)?.toDouble(),
                    distanceInMeters = distance(date).toDouble(),
                ),
                floorsAscended = changes.floors(noise(date, 12)),
            ),
            pulseOx = ValueStatsV2(
                avgValue = spo2Average,
                minValue = spo2Lowest.toDouble(),
            ).takeIf { dataSet.hasSpo2 },
            stress = StressV2(avgLevel = stress(date), maxLevel = maxStress(date)),
            includesWellnessData = true,
        )
    }

    fun sleepSummaries(range: DateRange): List<DailySleep> = days(range).mapNotNull(::sleep)

    fun hrvSummaries(range: DateRange): List<HrvSummary> = days(range).mapNotNull(::hrvSummary)

    fun bodyBattery(range: DateRange): List<BodyBatteryDay> = days(range).map { date ->
        val values = (0 until (dayShare(date) * HOURS_PER_DAY).toInt()).map { hour ->
            val time = date.atStartOfDay().plusHours(hour.toLong())
            val level = if (hour < 7) {
                bodyBatteryLow(date) + (bodyBatteryHigh(date) - bodyBatteryLow(date)) * hour / 7
            } else {
                bodyBatteryHigh(date) -
                    (bodyBatteryHigh(date) - bodyBatteryLow(date)) * (hour - 7) / 17
            }
            JsonArray(listOf(JsonPrimitive(epochMillis(time)), JsonPrimitive(level)))
        }
        BodyBatteryDay(
            date = "$date",
            charged = 60,
            drained = 65,
            bodyBatteryValueDescriptorDTOList = listOf(
                BodyBatteryDescriptor(0, "timestamp"),
                BodyBatteryDescriptor(1, "bodyBatteryLevel"),
            ),
            bodyBatteryValuesArray = values,
        )
    }

    /** The VO2max estimates ([SyntheticVo2]); the `vo2max` value replaces every running one. */
    fun maxMetrics(range: DateRange): List<MaxMetDay> =
        SyntheticVo2(dataSet, today, firstDay, profile.vo2Max, values[QaValue.Vo2Max], ::noise)
            .days(range)

    /**
     * A weigh-in every fourth day; one only, 2.5 years back, for [QaDataSet.WeighInYearsBack], and
     * the three of [THREE_WEIGH_INS_DAYS] for [QaDataSet.ThreeWeighIns].
     */
    fun weighIns(range: DateRange): List<WeightEntry> = days(range)
        .filter {
            when (dataSet) {
                QaDataSet.WeighInYearsBack -> it == today.minusDays(WEIGH_IN_YEARS_BACK_DAYS)
                QaDataSet.ThreeWeighIns -> it in threeWeighInDays
                else -> it.toEpochDay() % WEIGH_EVERY == 0L
            }
        }
        .map {
            val time = it.atTime(WEIGH_IN_TIME)
            WeightEntry(
                calendarDate = "$it",
                date = time.toInstant(ZoneOffset.UTC).toEpochMilli(),
                timestampGMT = epochMillis(time),
                weight = weight(it),
                bmi = body.bmi,
                bodyFat = body.fat + noise(it, 18),
                bodyWater = body.water + 2 * noise(it, 21),
                muscleMass = body.muscleGrams + 400 * noise(it, 22),
            )
        }

    private val threeWeighInDays = THREE_WEIGH_INS_DAYS.map(today::minusDays)

    /** The usual weight in grams: the profile's, or the given one. */
    private val usualWeightGrams: Double =
        values[QaValue.WeightKg]?.let { it * GRAMS_PER_KG } ?: profile.weightGrams

    /** The body composition at the usual weight. */
    private val body = SyntheticBody(usualWeightGrams)

    /** The weigh-in of [date] in grams: up to 800 g above the usual weight, or the given one. */
    private fun weight(date: LocalDate): Double =
        values[QaValue.WeightKg]?.let { it * GRAMS_PER_KG }
            ?: (profile.weightGrams + 800 * noise(date, 17))

    // ------------------------------------------------------------------ activities

    /** Every activity, newest first. */
    val activities: List<SyntheticActivity> by lazy {
        generateSequence(today) { it.minusDays(1) }
            .takeWhile(::hasDay)
            .mapNotNull(::activityOn)
            .flatMap {
                val outing = newestSessions(dataSet) > 1 && it.start.toLocalDate() == newestDay
                if (outing) it.asOuting(newestSessions(dataSet)) else listOf(it)
            }
            .toList()
    }

    /** The day of the newest activity: today once the morning's sessions are over, else yesterday. */
    private val newestDay: LocalDate = today.atTime(ACTIVITY_START)
        .plusHours(newestSessions(dataSet) + 1L)
        .let { over -> if (now.isAfter(over)) today else today.minusDays(1) }

    /** The FIT file of the newest activity when it is not its sport's own. */
    private val newestFile: String? =
        if (inTown) TOWN_SESSION_FIXTURE else newestFitFixture(dataSet)

    /** The activity of [date], if any (every other day); the newest is the data set's own sport. */
    private fun activityOn(date: LocalDate): SyntheticActivity? {
        val daysAgo = ChronoUnit.DAYS.between(date, newestDay)
        val newest = daysAgo == 0L
        val shown = dataSet.shownSports.getOrNull(daysAgo.toInt())
        val pause = !newest && shown == null && date.toEpochDay() % 2 != 0L
        if (!hasDay(date) || daysAgo < 0 || pause) return null
        val turn = KINDS[(date.toEpochDay() / 2 % KINDS.size).toInt()]
        val kind = shown ?: newestKind(dataSet).takeIf { newest } ?: dataSet.sportOn(daysAgo, turn)
        val fit = newestFile.takeIf { newest } ?: kind.fitFixture
        val file = fileTotals(kind, fit)
        // The activity a data set is about is as long as its file, any other one has its speed.
        val whole = file?.takeIf { newest && kind == newestKind(dataSet) }
        val moving = whole?.seconds
            ?: ((1_800.0 + 3_600 * noise(date, 19)) * SyntheticActivity.MOVING_SHARE)
        val duration = moving / SyntheticActivity.MOVING_SHARE
        val distance = distanceOf(kind, moving, file, newest)
        val id = FIRST_ACTIVITY_ID + (date.toEpochDay() - firstDay.toEpochDay())
        val usual =
            SyntheticActivity(id, kind, date.atTime(ACTIVITY_START), duration, distance, fit)
        return dataSet.unusual(daysAgo, usual)
    }

    /** Meters of an activity of [kind] with [moving] seconds in motion, at the speed of its [file]. */
    private fun distanceOf(
        kind: SyntheticActivityKind,
        moving: Double,
        file: FileTotals?,
        newest: Boolean,
    ): Double? = when (kind) {
        SyntheticActivityKind.Strength -> null

        SyntheticActivityKind.LapSwimming -> dataSet.poolSwimMeters(newest)

        SyntheticActivityKind.OpenWater -> moving * 0.94

        // A split of 2:05 /500 m.
        SyntheticActivityKind.IndoorRowing -> moving * 4.0

        else -> moving * (file?.speedMps ?: 2.9)
    }

    fun activity(id: Long): SyntheticActivity? = activities.firstOrNull { it.id == id }

    fun listItem(activity: SyntheticActivity): ActivityListItem = activity.listItem(zone)

    fun activityModel(activity: SyntheticActivity): Activity = activity.model(zone)

    // ------------------------------------------------------------------ helpers

    private fun epochMillis(time: LocalDateTime): Long =
        time.atZone(zone).toInstant().toEpochMilli()

    private fun gmt(time: LocalDateTime): String =
        time.atZone(zone).withZoneSameInstant(ZoneOffset.UTC).toLocalDateTime().format(GARMIN_GMT)

    companion object {
        /** Activity ids start here: small, obviously made-up numbers. */
        const val FIRST_ACTIVITY_ID = 1_000L

        private val KINDS = SyntheticActivityKind.ROTATION
        private const val SECONDS_PER_DAY = 86_400.0
        private const val WEEKEND = 6
        private const val WEEKEND_STEPS = 2_500
        private const val STEP_SPREAD = 6_000
        private const val STRIDE_M = 0.76
        private const val RHR_SPREAD = 3
        private const val RHR_RISE = 8
        private const val INSIGHT_DAYS = 3L
        private const val SLEEP_SPREAD = 5_400
        private const val AWAKE_SECONDS = 1_500
        private const val HRV_SPREAD = 12
        private const val HRV_STATUS_NIGHTS = 21L
        private const val BMR = 1_720.0
        private const val INTENSITY_GOAL = 150
        private const val SAMPLES_PER_DAY = 720
        private const val HOURS_PER_DAY = 24
        private const val WEIGH_EVERY = 4L
        private const val WEIGH_IN_YEARS_BACK_DAYS = 912L

        /** Days before today: two on 7D, three within the 14 days of the latest one's average. */
        private val THREE_WEIGH_INS_DAYS = setOf(1L, 5L, 10L)

        private const val GRAMS_PER_KG = 1_000.0
        private const val NIGHT_DIP = 3
        private const val MAX_LEVEL = 100

        /** Today's latest Body Battery, inside the day's lowest and highest. */
        private const val BB_NOW = 55
        private const val SPO2_AVERAGE = 96.0
        private const val SPO2_LOWEST = 91
        private val BEDTIME: LocalTime = LocalTime.of(22, 50)
        private val WEIGH_IN_TIME: LocalTime = LocalTime.of(7, 10)
        private val ACTIVITY_START: LocalTime = LocalTime.of(7, 30)
        private val GARMIN_GMT = DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss.0")
        private const val MIX_A = 6_364_136_223_846_793_005L
        private const val MIX_B = 1_442_695_040_888_963_407L
        private const val MIX_C = -7_046_029_254_386_353_131L
        private const val SHIFT_A = 33
        private const val SHIFT_B = 29
        private const val MASK = 0xFFFFFL
    }
}
