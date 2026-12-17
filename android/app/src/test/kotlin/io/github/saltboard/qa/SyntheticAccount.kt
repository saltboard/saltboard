// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.qa

import io.github.saltboard.core.time.DateRange
import io.github.saltboard.data.model.Activity
import io.github.saltboard.data.model.ActivityListItem
import io.github.saltboard.data.model.ActivitySummary
import io.github.saltboard.data.model.ActivityType
import io.github.saltboard.data.model.BodyBatteryDay
import io.github.saltboard.data.model.BodyBatteryDescriptor
import io.github.saltboard.data.model.BodyBatteryEventV2
import io.github.saltboard.data.model.BodyBatteryV2
import io.github.saltboard.data.model.CaloriesV2
import io.github.saltboard.data.model.DailySleep
import io.github.saltboard.data.model.DailySummary
import io.github.saltboard.data.model.DailySummaryV2
import io.github.saltboard.data.model.FirstDayOfWeek
import io.github.saltboard.data.model.FitnessAge
import io.github.saltboard.data.model.GoalValueV2
import io.github.saltboard.data.model.HeartRateDay
import io.github.saltboard.data.model.HeartRateV2
import io.github.saltboard.data.model.HeartRateZones
import io.github.saltboard.data.model.HrvBaseline
import io.github.saltboard.data.model.HrvDay
import io.github.saltboard.data.model.HrvSummary
import io.github.saltboard.data.model.HydrationDay
import io.github.saltboard.data.model.HydrationDayValues
import io.github.saltboard.data.model.IndexedKey
import io.github.saltboard.data.model.IntensityMinutesV2
import io.github.saltboard.data.model.MaxMetDay
import io.github.saltboard.data.model.MaxMetValue
import io.github.saltboard.data.model.MovementV2
import io.github.saltboard.data.model.SleepScore
import io.github.saltboard.data.model.SleepScores
import io.github.saltboard.data.model.Spo2Day
import io.github.saltboard.data.model.StepsDay
import io.github.saltboard.data.model.StressDay
import io.github.saltboard.data.model.StressDayValues
import io.github.saltboard.data.model.StressV2
import io.github.saltboard.data.model.TimeZoneUnit
import io.github.saltboard.data.model.UserSettings
import io.github.saltboard.data.model.ValueStatsV2
import io.github.saltboard.data.model.WeightEntry
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import kotlin.math.roundToInt
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonPrimitive

/**
 * A made-up Garmin account for one [QaDataSet], seen on [now] in [zone]: every value is computed
 * from the date (the same date always gives the same numbers), relative to today, so the screens
 * always show recent data. Nothing comes from a real person: no names, no locations, no GPS
 * tracks, and activity ids are small made-up numbers ([FIRST_ACTIVITY_ID] on).
 */
class SyntheticAccount(
    val dataSet: QaDataSet,
    private val now: LocalDateTime,
    private val zone: ZoneId,
) {
    val today: LocalDate = now.toLocalDate()

    /** The first day with data: three years back, or after today for the empty account. */
    val firstDay: LocalDate =
        if (dataSet ==
            QaDataSet.EmptyAccount
        ) {
            today.plusDays(1)
        } else {
            today.minusYears(HISTORY_YEARS)
        }

    /** Whether the account has wellness data on [date]. */
    fun hasDay(date: LocalDate): Boolean = !date.isBefore(firstDay) && !date.isAfter(today)

    // ------------------------------------------------------------------ daily values

    /** A stable pseudo-random number in 0..1 for [date] and [salt]. */
    private fun noise(date: LocalDate, salt: Int): Double {
        var x = date.toEpochDay() * MIX_A + salt * MIX_B
        x = x xor (x ushr SHIFT_A)
        x *= MIX_C
        x = x xor (x ushr SHIFT_B)
        return (x and MASK).toDouble() / MASK
    }

    /** Share of [date] gone by: 1 for past days, the time of day for today. */
    private fun dayShare(date: LocalDate): Double =
        if (date == today) now.toLocalTime().toSecondOfDay() / SECONDS_PER_DAY else 1.0

    fun steps(date: LocalDate): Int {
        val weekend = if (date.dayOfWeek.value >= WEEKEND) WEEKEND_STEPS else 0
        return ((BASE_STEPS + weekend + STEP_SPREAD * noise(date, 1)) * dayShare(date)).roundToInt()
    }

    fun restingHr(date: LocalDate): Int {
        val insight = dataSet == QaDataSet.RestingHrInsight &&
            !date.isBefore(today.minusDays(INSIGHT_DAYS - 1))
        return BASE_RHR + (RHR_SPREAD * noise(date, 2)).roundToInt() + if (insight) RHR_RISE else 0
    }

    private fun sleepSeconds(date: LocalDate): Int =
        (BASE_SLEEP + SLEEP_SPREAD * noise(date, 3)).roundToInt()

    private fun hrvMs(date: LocalDate): Int = HRV_BASE + (HRV_SPREAD * noise(date, 4)).roundToInt()

    private fun bodyBatteryHigh(date: LocalDate): Int = 70 + (25 * noise(date, 5)).roundToInt()

    private fun bodyBatteryLow(date: LocalDate): Int = 10 + (20 * noise(date, 6)).roundToInt()

    /** The Body Battery charged during the night that ends on [date]: 35 to 65. */
    private fun overnightCharge(date: LocalDate): Int = 35 + (30 * noise(date, 20)).roundToInt()

    private fun stress(date: LocalDate): Int = 18 + (22 * noise(date, 7)).roundToInt()

    private fun moderate(date: LocalDate): Int = (45 * noise(date, 8) * dayShare(date)).roundToInt()

    private fun vigorous(date: LocalDate): Int = (25 * noise(date, 9) * dayShare(date)).roundToInt()

    private fun activeKcal(date: LocalDate): Double = (250 + 600 * noise(date, 10)) * dayShare(date)

    private fun distance(date: LocalDate): Int = (steps(date) * STRIDE_M).roundToInt()

    // ------------------------------------------------------------------ one day

    fun dailySummary(date: LocalDate): DailySummary? = date.takeIf(::hasDay)?.let {
        DailySummary(
            calendarDate = "$date",
            totalSteps = steps(date),
            dailyStepGoal = STEP_GOAL,
            totalDistanceMeters = distance(date),
            activeKilocalories = activeKcal(date),
            bmrKilocalories = BMR * dayShare(date),
            totalKilocalories = activeKcal(date) + BMR * dayShare(date),
            moderateIntensityMinutes = moderate(date),
            vigorousIntensityMinutes = vigorous(date),
            intensityMinutesGoal = INTENSITY_GOAL,
            restingHeartRate = restingHr(date),
            lastSevenDaysAvgRestingHeartRate = BASE_RHR + 1,
            minHeartRate = restingHr(date) - 3,
            maxHeartRate = 150 + (30 * noise(date, 11)).roundToInt(),
            bodyBatteryHighestValue = bodyBatteryHigh(date),
            bodyBatteryLowestValue = bodyBatteryLow(date),
            bodyBatteryMostRecentValue = if (date == today) 55 else bodyBatteryLow(date),
            bodyBatteryChargedValue = 60,
            bodyBatteryDrainedValue = 65,
            bodyBatteryAtWakeTime = bodyBatteryHigh(date),
            averageStressLevel = stress(date),
            maxStressLevel = stress(date) + 50,
            stressQualifier = "BALANCED",
            restStressPercentage = 45.0,
            lowStressPercentage = 30.0,
            mediumStressPercentage = 15.0,
            highStressPercentage = 5.0,
            activityStressPercentage = 5.0,
            averageSpo2 = 96.0,
            lowestSpo2 = 91,
            latestSpo2 = 95,
            avgWakingRespirationValue = 14.0,
            floorsAscended = (12 * noise(date, 12) * dayShare(date)),
            userFloorsAscendedGoal = 10,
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
            val score = 60 + (35 * noise(date, 14)).roundToInt()
            DailySleep(
                calendarDate = "$date",
                sleepTimeSeconds = asleep,
                deepSleepSeconds = asleep * 18 / 100,
                lightSleepSeconds = asleep * 55 / 100,
                remSleepSeconds = asleep * 27 / 100,
                awakeSleepSeconds = AWAKE_SECONDS,
                awakeCount = 2,
                sleepStartTimestampGMT = epochMillis(start),
                sleepEndTimestampGMT = epochMillis(end),
                sleepStartTimestampLocal = start.toInstant(ZoneOffset.UTC).toEpochMilli(),
                sleepEndTimestampLocal = end.toInstant(ZoneOffset.UTC).toEpochMilli(),
                avgHeartRate = restingHr(date) + 4.0,
                avgSleepStress = 14.0,
                averageSpO2Value = 95.0,
                lowestSpO2Value = 90,
                averageRespirationValue = 13.5,
                sleepScores = SleepScores(
                    overall = SleepScore(value = score, qualifierKey = qualifier(score)),
                ),
                deviceRemCapable = true,
            )
        }

    fun hrv(date: LocalDate): HrvDay? = hrvSummary(date)?.let { HrvDay(hrvSummary = it) }

    private fun hrvSummary(date: LocalDate): HrvSummary? = date.takeIf(::hasDay)
        ?.takeIf { dataSet != QaDataSet.PartlyLoadedPeriod }
        ?.let {
            HrvSummary(
                calendarDate = "$date",
                weeklyAvg = HRV_BASE + HRV_SPREAD / 2,
                lastNightAvg = hrvMs(date),
                lastNight5MinHigh = hrvMs(date) + 15,
                status = "BALANCED",
                baseline = HrvBaseline(lowUpper = 38, balancedLow = 42, balancedUpper = 60),
            )
        }

    fun heartRate(date: LocalDate): HeartRateDay? = date.takeIf(::hasDay)?.let {
        val samples = (0 until (dayShare(date) * SAMPLES_PER_DAY).toInt()).map { i ->
            val time = date.atStartOfDay().plusMinutes(i * SAMPLE_MINUTES)
            val awake = time.hour in 7..22
            val bpm =
                restingHr(date) + if (awake) 20 + (25 * noise(date, 100 + i)).roundToInt() else 2
            JsonArray(listOf(JsonPrimitive(epochMillis(time)), JsonPrimitive(bpm)))
        }
        HeartRateDay(
            calendarDate = "$date",
            restingHeartRate = restingHr(date),
            minHeartRate = restingHr(date) - 3,
            maxHeartRate = 150,
            lastSevenDaysAvgRestingHeartRate = BASE_RHR + 1,
            heartRateValueDescriptors = listOf(
                IndexedKey(0, "timestamp"),
                IndexedKey(1, "heartrate"),
            ),
            heartRateValues = samples,
        )
    }

    fun spo2(date: LocalDate): Spo2Day? = date.takeIf(::hasDay)?.let {
        Spo2Day(
            calendarDate = "$date",
            averageSpO2 = 96.0,
            lowestSpO2 = 91,
            latestSpO2 = 95,
            avgSleepSpO2 = 95.0,
            lastSevenDaysAvgSpO2 = 96.0,
        )
    }

    fun fitnessAge(date: LocalDate): FitnessAge? = date.takeIf(::hasDay)?.let {
        FitnessAge(
            fitnessAge = 35.4,
            chronologicalAge = 41,
            achievableFitnessAge = 32.0,
            previousFitnessAge = 35.9,
            lastUpdated = "${date}T00:00:00.0",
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
                latestValue = bodyBatteryLow(date),
                chargedValue = 60,
                drainedValue = 65,
                // The night ending on the day: its charge, and a nap that never counts as one.
                activityEvents = listOf(
                    BodyBatteryEventV2("SLEEP", overnightCharge(date)),
                    BodyBatteryEventV2("NAP", 6),
                ),
            ),
            calories = CaloriesV2(
                burnedActive = activeKcal(date),
                burnedResting = BMR * dayShare(date),
                burnedTotal = activeKcal(date) + BMR * dayShare(date),
            ),
            heartRate = HeartRateV2(
                maxValue = 160,
                minValue = restingHr(date) - 3,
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
                    goal = STEP_GOAL.toDouble(),
                    distanceInMeters = distance(date).toDouble(),
                ),
                floorsAscended = GoalValueV2(value = 8.0, goal = 10.0),
            ),
            pulseOx = ValueStatsV2(avgValue = 96.0, minValue = 91.0, latestValue = 95.0),
            respiration = ValueStatsV2(avgValue = 14.0, minValue = 10.0, maxValue = 20.0),
            stress = StressV2(avgLevel = stress(date), maxLevel = stress(date) + 50),
            includesWellnessData = true,
            includesActivityData = activityOn(date) != null,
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

    fun steps(range: DateRange): List<StepsDay> = days(range).map {
        StepsDay("$it", steps(it), distance(it), STEP_GOAL)
    }

    fun stress(range: DateRange): List<StressDay> = days(range).map {
        StressDay("$it", StressDayValues(stress(it), 40_000, 20_000, 6_000, 1_500))
    }

    fun hydration(range: DateRange): List<HydrationDay> = days(range).map {
        HydrationDay("$it", HydrationDayValues(1_500.0 + 1_000 * noise(it, 15), 2_500.0))
    }

    /** VO2max every third day; none in the last 75 days for [QaDataSet.Vo2MaxOlderThan60Days]. */
    fun maxMetrics(range: DateRange): List<MaxMetDay> = days(range)
        .filter { it.toEpochDay() % VO2_EVERY == 0L }
        .filter {
            dataSet != QaDataSet.Vo2MaxOlderThan60Days || it.isBefore(today.minusDays(VO2_GAP_DAYS))
        }
        .map {
            val value = VO2_BASE + noise(it, 16)
            MaxMetDay(generic = MaxMetValue("$it", vo2MaxPreciseValue = value, vo2MaxValue = value))
        }

    /** A weigh-in every fourth day; one only, 2.5 years back, for [QaDataSet.WeighInYearsBack]. */
    fun weighIns(range: DateRange): List<WeightEntry> = days(range)
        .filter {
            if (dataSet == QaDataSet.WeighInYearsBack) {
                it == today.minusDays(WEIGH_IN_YEARS_BACK_DAYS)
            } else {
                it.toEpochDay() % WEIGH_EVERY == 0L
            }
        }
        .map {
            val time = it.atTime(WEIGH_IN_TIME)
            WeightEntry(
                calendarDate = "$it",
                date = time.toInstant(ZoneOffset.UTC).toEpochMilli(),
                timestampGMT = epochMillis(time),
                weight = WEIGHT_GRAMS + 800 * noise(it, 17),
                bmi = 23.4,
                bodyFat = 18.0 + noise(it, 18),
                bodyWater = 55.0 + 2 * noise(it, 21),
                muscleMass = MUSCLE_GRAMS + 400 * noise(it, 22),
                sourceType = "INDEX_SCALE",
            )
        }

    // ------------------------------------------------------------------ activities

    /**
     * One made-up activity. No start position and no details with GPS: the map draws the made-up
     * track of its synthetic FIT file ([ActivityKind.fitFixture]), where that file has one.
     */
    data class SyntheticActivity(
        val id: Long,
        val type: ActivityKind,
        val start: LocalDateTime,
        val durationSeconds: Double,
        val distanceMeters: Double?,
    )

    /** The sports of the data sets, each with a synthetic FIT file of the test fixtures. */
    enum class ActivityKind(
        val typeKey: String,
        val typeId: Int,
        val title: String,
        val fitFixture: String,
        val parentTypeId: Int? = null,
    ) {
        Running("running", 1, "Morning run", "fit_run_laps_synthetic.zip"),
        Walking("walking", 9, "Evening walk", "fit_walk_laps_synthetic.zip"),
        Wakesurfing(
            "wakesurfing",
            244,
            "Wakesurf",
            "fit_wakesurf_synthetic.zip",
            parentTypeId = 228,
        ),
        LapSwimming("lap_swimming", 27, "Pool swim", "fit_pool_synthetic.zip"),
        Strength("strength_training", 13, "Strength", "fit_workout_synthetic.zip"),
        Hiking("hiking", 3, "Hike", "fit_hike_synthetic.zip"),
    }

    /** Every activity, newest first. */
    val activities: List<SyntheticActivity> by lazy {
        generateSequence(today) { it.minusDays(1) }
            .takeWhile(::hasDay)
            .mapNotNull(::activityOn)
            .toList()
    }

    /** The day of the newest activity: today once the morning's session is over, else yesterday. */
    private val newestActivityDay: LocalDate =
        if (now.isAfter(today.atTime(ACTIVITY_START).plusHours(2))) today else today.minusDays(1)

    /** The activity of [date], if any (every other day); the newest is the data set's own sport. */
    private fun activityOn(date: LocalDate): SyntheticActivity? {
        val newest = date == newestActivityDay
        val skipped = date.isAfter(newestActivityDay) || (!newest && date.toEpochDay() % 2 != 0L)
        if (!hasDay(date) || skipped) return null
        val kind = when {
            newest && dataSet == QaDataSet.RunWithLaps -> ActivityKind.Running
            newest && dataSet == QaDataSet.WakesurfSession -> ActivityKind.Wakesurfing
            else -> ActivityKind.entries[(date.toEpochDay() / 2 % KINDS).toInt()]
        }
        val duration = 1_800.0 + 3_600 * noise(date, 19)
        val distance = when (kind) {
            ActivityKind.Strength -> null
            ActivityKind.LapSwimming -> 1_500.0
            else -> duration * 2.6
        }
        val id = FIRST_ACTIVITY_ID + (date.toEpochDay() - firstDay.toEpochDay())
        return SyntheticActivity(id, kind, date.atTime(ACTIVITY_START), duration, distance)
    }

    fun activity(id: Long): SyntheticActivity? = activities.firstOrNull { it.id == id }

    fun listItem(activity: SyntheticActivity): ActivityListItem = with(activity) {
        ActivityListItem(
            activityId = id,
            activityName = type.title,
            activityType = ActivityType(type.typeKey, type.typeId, type.parentTypeId),
            startTimeLocal = start.format(GARMIN_LOCAL),
            startTimeGMT = start.atZone(
                zone,
            ).withZoneSameInstant(ZoneOffset.UTC).format(GARMIN_LOCAL),
            beginTimestamp = epochMillis(start),
            duration = durationSeconds,
            elapsedDuration = durationSeconds + 120,
            movingDuration = durationSeconds - 60,
            distance = distanceMeters,
            calories = durationSeconds / 6,
            averageHR = 138.0,
            maxHR = 171.0,
            averageSpeed = distanceMeters?.let { it / durationSeconds },
            maxSpeed = distanceMeters?.let { 1.6 * it / durationSeconds },
            elevationGain = distanceMeters?.let { 40.0 },
            elevationLoss = distanceMeters?.let { 38.0 },
            aerobicTrainingEffect = 3.1,
            anaerobicTrainingEffect = 1.2,
            moderateIntensityMinutes = 20,
            vigorousIntensityMinutes = 15,
        )
    }

    fun activityModel(activity: SyntheticActivity): Activity = with(listItem(activity)) {
        Activity(
            activityId = activityId,
            activityName = activityName,
            activityTypeDTO = activityType,
            timeZoneUnitDTO = TimeZoneUnit(zone.id),
            summaryDTO = ActivitySummary(
                startTimeLocal = startTimeLocal,
                startTimeGMT = startTimeGMT,
                distance = distance,
                duration = duration,
                movingDuration = movingDuration,
                elapsedDuration = elapsedDuration,
                elevationGain = elevationGain,
                elevationLoss = elevationLoss,
                averageSpeed = averageSpeed,
                averageMovingSpeed = averageSpeed,
                maxSpeed = maxSpeed,
                calories = calories,
                averageHR = averageHR,
                maxHR = maxHR,
                minHR = 92.0,
                trainingEffect = aerobicTrainingEffect,
                anaerobicTrainingEffect = anaerobicTrainingEffect,
                moderateIntensityMinutes = moderateIntensityMinutes,
                vigorousIntensityMinutes = vigorousIntensityMinutes,
            ),
        )
    }

    // ------------------------------------------------------------------ profile

    val heartRateZones: List<HeartRateZones> = listOf(
        HeartRateZones(
            sport = "DEFAULT",
            trainingMethod = "HR_MAX",
            maxHeartRateUsed = 186,
            zone1Floor = 93,
            zone2Floor = 112,
            zone3Floor = 130,
            zone4Floor = 149,
            zone5Floor = 167,
        ),
    )

    val userSettings: UserSettings = UserSettings(
        measurementSystem = "metric",
        timeZone = zone.id,
        firstDayOfWeek = FirstDayOfWeek("monday"),
    )

    // ------------------------------------------------------------------ helpers

    private fun epochMillis(time: LocalDateTime): Long =
        time.atZone(zone).toInstant().toEpochMilli()

    private fun gmt(time: LocalDateTime): String =
        time.atZone(zone).withZoneSameInstant(ZoneOffset.UTC).toLocalDateTime().format(GARMIN_GMT)

    private fun qualifier(score: Int): String = when {
        score >= 90 -> "EXCELLENT"
        score >= 80 -> "GOOD"
        score >= 60 -> "FAIR"
        else -> "POOR"
    }

    companion object {
        /** Activity ids start here: small, obviously made-up numbers. */
        const val FIRST_ACTIVITY_ID = 1_000L

        private val KINDS = ActivityKind.entries.size
        private const val HISTORY_YEARS = 3L
        private const val SECONDS_PER_DAY = 86_400.0
        private const val WEEKEND = 6
        private const val WEEKEND_STEPS = 2_500
        private const val BASE_STEPS = 6_000
        private const val STEP_SPREAD = 6_000
        private const val STEP_GOAL = 8_000
        private const val STRIDE_M = 0.76
        private const val BASE_RHR = 52
        private const val RHR_SPREAD = 3
        private const val RHR_RISE = 8
        private const val INSIGHT_DAYS = 3L
        private const val BASE_SLEEP = 23_400
        private const val SLEEP_SPREAD = 5_400
        private const val AWAKE_SECONDS = 1_500
        private const val HRV_BASE = 44
        private const val HRV_SPREAD = 12
        private const val BMR = 1_720.0
        private const val INTENSITY_GOAL = 150
        private const val SAMPLES_PER_DAY = 720
        private const val SAMPLE_MINUTES = 2L
        private const val HOURS_PER_DAY = 24
        private const val VO2_EVERY = 3L
        private const val VO2_GAP_DAYS = 75L
        private const val VO2_BASE = 47.0
        private const val WEIGH_EVERY = 4L
        private const val WEIGH_IN_YEARS_BACK_DAYS = 912L
        private const val WEIGHT_GRAMS = 78_000.0
        private const val MUSCLE_GRAMS = 36_000.0
        private val BEDTIME: LocalTime = LocalTime.of(22, 50)
        private val WEIGH_IN_TIME: LocalTime = LocalTime.of(7, 10)
        private val ACTIVITY_START: LocalTime = LocalTime.of(7, 30)
        private val GARMIN_LOCAL = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss")
        private val GARMIN_GMT = DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss.0")
        private const val MIX_A = 6_364_136_223_846_793_005L
        private const val MIX_B = 1_442_695_040_888_963_407L
        private const val MIX_C = -7_046_029_254_386_353_131L
        private const val SHIFT_A = 33
        private const val SHIFT_B = 29
        private const val MASK = 0xFFFFFL
    }
}
