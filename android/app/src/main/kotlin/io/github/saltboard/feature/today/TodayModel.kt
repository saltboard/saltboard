// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.today

import io.github.saltboard.core.metric.ActivityTotals
import io.github.saltboard.core.metric.ClockWindow
import io.github.saltboard.core.metric.SleepCoachMath
import io.github.saltboard.core.metric.WeighInAge
import io.github.saltboard.core.metric.toSummaryActivity
import io.github.saltboard.core.ui.Format
import io.github.saltboard.core.ui.theme.ActivityGroup
import io.github.saltboard.data.model.ActivityListItem
import io.github.saltboard.data.model.DailySleep
import io.github.saltboard.data.model.DailySummaryV2
import io.github.saltboard.data.model.WeightEntry
import io.github.saltboard.data.model.WeightHistory
import io.github.saltboard.data.network.GarminException
import io.github.saltboard.data.repository.LatestWeighIn
import io.github.saltboard.data.repository.Part
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.temporal.TemporalAdjusters
import kotlin.math.roundToInt

/*
 * Display models of the Today screen, built from the parts of a day that have arrived (+ 28 days of
 * context for baselines and insights). Pure Kotlin: composables only render these. Unit-tested in
 * TodayModelTest.
 */

/**
 * One card of the screen: loading, hidden (no data), failed (show inline retry) or shown
 * (android/docs/architecture.md section 3 "Per-card loading").
 */
sealed interface Section<out T> {
    /**
     * A part the card reads has not arrived yet: above the fold the card's own skeleton, below
     * the fold nothing until it loads.
     */
    data object Loading : Section<Nothing>

    data object Hidden : Section<Nothing>
    data class Failed(val error: GarminException) : Section<Nothing>
    data class Shown<T>(val value: T) : Section<T>

    val valueOrNull: T? get() = (this as? Shown<T>)?.value
}

/**
 * Calories of the day for the hero's stacked bar (docs/ux-home.md section 5.2). [total] is what the row shows;
 * [active] + [resting] add up to it exactly when both are present (the bar is drawn only then).
 */
data class CaloriesModel(val total: Int, val active: Int?, val resting: Int?) {
    val hasBar: Boolean get() = active != null && resting != null
}

/**
 * The hero card (docs/ux-home.md sections 5.1–5.2). Counters ([steps], [intensityMinutes],
 * [distanceMeters], [calories]) are 0 when the day loaded without data and null only when the day
 * did not load, so the card shows "—" with a reason (docs/ux-empty-states.md section 2).
 * [bodyBattery] is a measurement: null means no reading, never 0.
 */
data class HeroModel(
    val steps: Int?,
    /** The day's step goal, else the latest goal of the 28-day context; null hides "of 10,000". */
    val stepGoal: Int?,
    val stepsTrend: Trend?,
    val intensityMinutes: Int?,
    val intensityGoal: Int,
    /** True when [intensityMinutes] is the ISO-week total (Monday .. the day); false = the day only. */
    val intensityIsWeekly: Boolean,
    val bodyBattery: Int?,
    val distanceMeters: Double?,
    val activeKcal: Int?,
    /** Today's calories (active + resting); null when Garmin has no total. */
    val calories: CaloriesModel? = null,
    /** Body Battery high and low of the day, the ring's sub-line. */
    val bodyBatteryHigh: Int? = null,
    val bodyBatteryLow: Int? = null,
)

data class SleepModel(
    val score: Int?,
    /** EXCELLENT, GOOD, FAIR, POOR (Garmin's qualifier). */
    val qualifier: String?,
    val scoreTrend: Trend?,
    val sleepSeconds: Int,
    val deepSeconds: Int,
    val lightSeconds: Int,
    val remSeconds: Int,
    val awakeSeconds: Int,
    /** Wall-clock bedtime and wake time (from Garmin's `*Local` timestamps). */
    val bedtime: LocalTime? = null,
    val wake: LocalTime? = null,
    /** Garmin's sleep need for this night in minutes (`sleepNeed.actual`); null = not shown. */
    val needMinutes: Int? = null,
    /** Garmin's sleep need for the coming night in minutes (`nextSleepNeed.actual`), the evening "Tonight" line. */
    val tonightNeedMinutes: Int? = null,
    /** Garmin's suggested bedtime for the coming night (`nextSleepNeed`), on the "Tonight" line. */
    val tonightBedtime: ClockWindow? = null,
) {
    /** Minutes asleep, rounded like the duration shown. */
    val sleepMinutes: Int get() = (sleepSeconds / 60.0).roundToInt()

    /** True when the night met Garmin's sleep need; null without a need. */
    val needMet: Boolean? get() = needMinutes?.let { sleepMinutes >= it }

    /** Minutes short of Garmin's sleep need (0 when met); null without a need. */
    val needShortMinutes: Int? get() = needMinutes?.let { (it - sleepMinutes).coerceAtLeast(0) }
}

data class HrvTile(
    val lastNight: Int?,
    val weeklyAvg: Int?,
    /** BALANCED, UNBALANCED, LOW, POOR; null/NONE = building baseline. */
    val status: String?,
    val balancedLow: Int?,
    val balancedUpper: Int?,
)

data class BodyBatteryTile(
    val high: Int?,
    val low: Int?,
    val charged: Int?,
    val drained: Int?,
    val highTrend: Trend?,
)

enum class StressBand { Rest, Low, Medium, High }

data class StressTile(
    val average: Int,
    val band: StressBand,
    val trend: Trend?,
    val restPercent: Double?,
    val lowPercent: Double?,
    val mediumPercent: Double?,
    val highPercent: Double?,
)

/** The vitals row above the fold: resting HR, HRV and stress tiles (docs/ux-home.md section 5.4). */
data class VitalsModel(
    val restingHr: Int?,
    val restingHrTrend: Trend?,
    val restingHr7DayAvg: Int?,
    val hrv: HrvTile?,
    val stress: StressTile?,
    /** A request behind the tiles failed: a missing value reads "Not loaded", not "No reading". */
    val failed: Boolean = false,
)

/** Below the fold: Body Battery charged / drained / high–low and the stress proportions. */
data class BodyBatteryStressModel(val bodyBattery: BodyBatteryTile?, val stress: StressTile?)

/** Below the fold: SpO2 average and lowest of the day (percent). */
data class MoreVitalsModel(val spo2Average: Int, val spo2Lowest: Int?)

data class HeartRateModel(
    /** Local hours since midnight of the day (0..24). */
    val hours: List<Double>,
    val bpm: List<Double>,
    val min: Int?,
    val max: Int?,
    val resting: Int?,
)

data class ActivityRowModel(
    val id: Long,
    val name: String?,
    val typeKey: String,
    val group: ActivityGroup,
    val start: LocalDateTime?,
    val durationSeconds: Double?,
    val distanceMeters: Double?,
    val averageHr: Int?,
)

/**
 * The start of an activity row: `07:12` / `7:12 AM`, with the weekday (`Sun 7:12 AM`) when the
 * list spans several days ([showDay]); [is24Hour] comes from `is24HourClock()`.
 */
internal fun activityRowTime(start: LocalDateTime, showDay: Boolean, is24Hour: Boolean): String =
    if (showDay) {
        Format.weekdayTime(start, is24Hour)
    } else {
        Format.timeOfDay(start.toLocalTime(), is24Hour)
    }

private fun LocalTime.minuteOnly(): LocalTime = withSecond(0).withNano(0)

/**
 * Today's Weight card (docs/ux-home.md §5.6): the latest weigh-in on or before the shown day
 * ([LatestWeighIn]), taken on [date]. [time] is its local clock time, set only when it is from the
 * shown day and that day has two or more weigh-ins, so the card says which one it shows.
 */
data class WeightModel(
    val kg: Double,
    val bodyFatPercent: Double?,
    val bmi: Double?,
    val date: LocalDate,
    val time: LocalTime? = null,
    /**
     * Taken before the shown day: the card says "Last weigh-in ‹date›" and mutes the value, so it
     * never reads as that day's weigh-in.
     */
    val earlier: Boolean = false,
    /** Out of date for the shown day ([WeighInAge]): the history icon marks the date line. */
    val outOfDate: Boolean = false,
)

/**
 * Everything Today shows for one day. The hero and the vitals row are always there
 * (docs/ux-empty-states.md section 1: never an empty screen); the other cards are [Section]s. A
 * card is loading until every part it reads has arrived ([TodayModelBuilder.build]).
 * [sleepMissing], [summaryError], [hasWellness], [contextHasWellness] and [hintReady] feed
 * [DayDataState.classify].
 */
data class TodayModel(
    val date: LocalDate,
    val hero: HeroModel,
    val sleep: Section<SleepModel>,
    val vitals: VitalsModel,
    val heartRate: Section<HeartRateModel>,
    val activities: Section<List<ActivityRowModel>>,
    val weight: Section<WeightModel>,
    val insights: List<Insight>,
    val bodyBatteryStress: Section<BodyBatteryStressModel> = Section.Hidden,
    val moreVitals: Section<MoreVitalsModel> = Section.Hidden,
    /** True when the sleep request worked but Garmin has no night yet (the morning "not synced" card). */
    val sleepMissing: Boolean = false,
    /** The day's summary request failed: the counters are unknown ("—"), not 0. */
    val summaryError: GarminException? = null,
    /** Garmin's summary holds watch data for the day ([DayDataState.hasWellnessData]). */
    val hasWellness: Boolean = false,
    /** Any day of the 28-day context has watch data; null when the context did not load. */
    val contextHasWellness: Boolean? = null,
    /**
     * Totals of the day's activities for the line under the "Activities" title; null with fewer
     * than [TodayModelBuilder.ACTIVITY_SUMMARY_MIN] activities, where the rows already say it all
     * (ux-activity-summaries.md 2).
     */
    val activityTotals: ActivityTotals? = null,
    /** The hero's parts are still loading: it shows its own skeleton in its final size. */
    val heroLoading: Boolean = false,
    /** The vitals row's parts are still loading: it shows its own skeleton. */
    val vitalsLoading: Boolean = false,
    /**
     * Summary, sleep, context and activities have settled, so the hint card can be decided
     * (docs/ux-empty-states.md section 3): a late part never flashes a wrong hint.
     */
    val hintReady: Boolean = true,
) {
    /** Garmin has a night of sleep for the day. */
    val hasSleep: Boolean get() = sleep is Section.Shown

    /** The day has at least one activity. */
    val hasActivities: Boolean get() = activities is Section.Shown
}

/** Extra data for baselines and insights: the 28 days before the day plus the day itself. */
data class TodayContext(val days: List<DailySummaryV2>, val sleep: List<DailySleep>)

object TodayModelBuilder {
    /** HR samples further apart than this break the line (watch off the wrist). */
    const val HR_GAP_HOURS = 0.25

    /**
     * The model of the day from the [parts] that have arrived. A card is [Section.Loading] (the
     * hero and the vitals row: their loading flag) until every part it reads has settled, so it
     * never shows a half-built value: hero = summary, Body Battery, context, and on a day without
     * watch data also the parts of the hint ([TodayModel.hintReady]: its calories caption and
     * zero sentences follow the day's state); sleep = sleep, context; vitals = summary, HRV,
     * heart rate, context; heart rate = heart rate, summary; Body Battery & stress = summary, Body
     * Battery, context; more vitals = summary; activities = its own part; weight = its own part
     * and, without a weigh-in in it, the backwards search ([weight]). Insights wait for summary,
     * sleep, HRV, heart rate, activities and context.
     */
    fun build(parts: TodayParts, zone: ZoneId = ZoneId.systemDefault()): TodayModel {
        val date = parts.date
        val summaryPart = parts.summary
        val summary = summaryPart?.valueOrNull
        val context = parts.context?.valueOrNull
        val v2ByDate = context?.days.orEmpty().mapNotNull { d ->
            d.calendarDate?.let { runCatching { LocalDate.parse(it) }.getOrNull()?.to(d) }
        }.toMap()
        val before = (1..Baselines.WINDOW_DAYS).map { date.minusDays(it.toLong()) }
        fun v2(d: LocalDate) = v2ByDate[d]

        // ---- baselines (28 days before the day, the day excluded)
        val rhrBaseline = if (context ==
            null
        ) {
            null
        } else {
            Baselines.mean(
                before.map {
                    v2(it)?.heartRate?.restingValue?.positiveOrNull()?.toDouble()
                },
            )
        }
        val stressBaseline = if (context ==
            null
        ) {
            null
        } else {
            Baselines.mean(
                before.map {
                    v2(it)?.stress?.avgLevel?.nonNegativeOrNull()?.toDouble()
                },
            )
        }
        val bbHighBaseline = if (context ==
            null
        ) {
            null
        } else {
            Baselines.mean(
                before.map {
                    v2(it)?.bodyBattery?.maxValue?.positiveOrNull()?.toDouble()
                },
            )
        }
        val stepsBaseline = if (context ==
            null
        ) {
            null
        } else {
            Baselines.mean(
                before.map {
                    v2(it)?.movement?.steps?.value?.takeIf { s ->
                        s >
                            0
                    }
                },
            )
        }

        val sleepByDate = context?.sleep.orEmpty().filter { it.hasData }
            .mapNotNull { s ->
                s.calendarDate?.let { runCatching { LocalDate.parse(it) }.getOrNull()?.to(s) }
            }.toMap()
        val sleepScoreBaseline = if (context ==
            null
        ) {
            null
        } else {
            Baselines.mean(before.map { sleepByDate[it]?.score?.toDouble() })
        }

        // ---- hero
        val weekIntensity: Int? = if (context == null) {
            null
        } else {
            val monday = date.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
            val earlier = generateSequence(monday) {
                it.plusDays(1)
            }.takeWhile { it.isBefore(date) }
                .sumOf { v2(it)?.intensityMinutes?.total ?: 0 }
            val day = summary?.intensityMinutes ?: v2(date)?.intensityMinutes?.total
            when {
                day != null -> earlier + day
                summaryPart is Part.Loaded -> earlier
                else -> null
            }
        }
        // Counters are 0 once Garmin answered for the day, null (shown as "—") only when it did
        // not.
        val loaded = summaryPart is Part.Loaded
        val latestGoal = (1..Baselines.WINDOW_DAYS).firstNotNullOfOrNull { back ->
            v2(date.minusDays(back.toLong()))?.movement?.steps?.goal?.roundToInt()?.positiveOrNull()
        }
        val steps = summary?.totalSteps ?: if (loaded) 0 else null
        val hero = HeroModel(
            steps = steps,
            stepGoal = summary?.dailyStepGoal?.positiveOrNull() ?: latestGoal,
            stepsTrend = Trends.comparePercent(
                summary?.totalSteps?.toDouble(),
                stepsBaseline,
                10.0,
                higherIsBetter = true,
            ),
            intensityMinutes =
                weekIntensity ?: summary?.intensityMinutes ?: if (loaded) 0 else null,
            intensityGoal =
                summary?.intensityMinutesGoal?.positiveOrNull()
                    ?: TodayInsights.WEEKLY_INTENSITY_TARGET,
            intensityIsWeekly = weekIntensity != null,
            bodyBattery = summary?.bodyBatteryMostRecentValue?.nonNegativeOrNull(),
            distanceMeters = summary?.totalDistanceMeters?.toDouble() ?: if (loaded) 0.0 else null,
            activeKcal = summary?.activeKilocalories?.toInt(),
            calories = calories(
                summary?.activeKilocalories,
                summary?.bmrKilocalories,
                summary?.totalKilocalories,
            ) ?: if (loaded) CaloriesModel(0, null, null) else null,
            bodyBatteryHigh =
                summary?.bodyBatteryHighestValue?.nonNegativeOrNull()
                    ?: parts.bodyBattery?.valueOrNull?.highest,
            bodyBatteryLow =
                summary?.bodyBatteryLowestValue?.nonNegativeOrNull()
                    ?: parts.bodyBattery?.valueOrNull?.lowest,
        )

        // ---- sleep
        val sleepNight = parts.sleep?.valueOrNull?.takeIf { it.hasData }
        val sleepPart = parts.sleep.takeIf { parts.settled(DayPart.Context) }
        val sleep: Section<SleepModel> = when (val part = sleepPart) {
            null -> Section.Loading

            is Part.Failed -> Section.Failed(part.error)

            is Part.Loaded -> sleepNight?.let { n ->
                Section.Shown(
                    SleepModel(
                        score = n.score,
                        qualifier = n.scoreQualifier,
                        scoreTrend = Trends.compare(
                            n.score?.toDouble(),
                            sleepScoreBaseline,
                            5.0,
                            higherIsBetter = true,
                        ),
                        sleepSeconds = n.sleepTimeSeconds ?: 0,
                        deepSeconds = n.deepSleepSeconds ?: 0,
                        lightSeconds = n.lightSleepSeconds ?: 0,
                        remSeconds = n.remSleepSeconds ?: 0,
                        awakeSeconds = n.awakeSleepSeconds ?: 0,
                        bedtime = wallClock(n.sleepStartTimestampLocal),
                        wake = wallClock(n.sleepEndTimestampLocal),
                        needMinutes = n.sleepNeed?.actual?.positiveOrNull(),
                        tonightNeedMinutes = n.nextSleepNeed?.actual?.positiveOrNull(),
                        tonightBedtime = SleepCoachMath.bedtime(n.nextSleepNeed),
                    ),
                )
            } ?: Section.Hidden
        }

        // ---- vitals, Body Battery and stress, more vitals
        val hrvSummary = parts.hrv?.valueOrNull?.hrvSummary
        val hrvTile = hrvSummary?.takeIf { it.lastNightAvg != null || it.weeklyAvg != null }?.let {
            HrvTile(
                it.lastNightAvg,
                it.weeklyAvg,
                it.status?.takeUnless { s ->
                    s.equals("NONE", ignoreCase = true)
                },
                it.baseline?.balancedLow,
                it.baseline?.balancedUpper,
            )
        }
        val bbDay = parts.bodyBattery?.valueOrNull
        val bbHigh = summary?.bodyBatteryHighestValue?.nonNegativeOrNull() ?: bbDay?.highest
        val bbLow = summary?.bodyBatteryLowestValue?.nonNegativeOrNull() ?: bbDay?.lowest
        val bbTile = if (bbHigh == null && bbLow == null) {
            null
        } else {
            BodyBatteryTile(
                high = bbHigh,
                low = bbLow,
                charged = summary?.bodyBatteryChargedValue ?: bbDay?.charged,
                drained = summary?.bodyBatteryDrainedValue ?: bbDay?.drained,
                highTrend = Trends.compare(
                    bbHigh?.toDouble(),
                    bbHighBaseline,
                    10.0,
                    higherIsBetter = true,
                ),
            )
        }
        val stressAvg = summary?.averageStressLevel?.nonNegativeOrNull()
        val stressTile = stressAvg?.let {
            StressTile(
                average = it,
                band = stressBand(it),
                trend = Trends.compare(it.toDouble(), stressBaseline, 5.0, higherIsBetter = false),
                restPercent = summary.restStressPercentage,
                lowPercent = summary.lowStressPercentage,
                mediumPercent = summary.mediumStressPercentage,
                highPercent = summary.highStressPercentage,
            )
        }
        val rhr =
            summary?.restingHeartRate?.positiveOrNull()
                ?: parts.heartRate?.valueOrNull?.restingHeartRate?.positiveOrNull()
        val vitalsModel = VitalsModel(
            restingHr = rhr,
            restingHrTrend = Trends.compare(
                rhr?.toDouble(),
                rhrBaseline,
                3.0,
                higherIsBetter = false,
            ),
            restingHr7DayAvg = summary?.lastSevenDaysAvgRestingHeartRate?.positiveOrNull(),
            hrv = hrvTile,
            stress = stressTile,
        )
        val vitalsError = listOf(parts.summary, parts.hrv, parts.heartRate).firstNotNullOfOrNull {
            it?.errorOrNull
        }
        val vitals = vitalsModel.copy(failed = vitalsError != null)
        val bbStressError = listOf(parts.summary, parts.bodyBattery).firstNotNullOfOrNull {
            it?.errorOrNull
        }
        val bodyBatteryStress: Section<BodyBatteryStressModel> = when {
            !parts.settled(DayPart.Summary, DayPart.BodyBattery, DayPart.Context) ->
                Section.Loading

            bbTile != null || stressTile?.restPercent != null -> Section.Shown(
                BodyBatteryStressModel(bbTile, stressTile),
            )

            bbStressError != null -> Section.Failed(bbStressError)

            else -> Section.Hidden
        }
        val spo2 = summary?.averageSpo2?.roundToInt()?.positiveOrNull()
        val moreVitals: Section<MoreVitalsModel> = when {
            summaryPart == null -> Section.Loading

            spo2 != null -> Section.Shown(
                MoreVitalsModel(spo2, summary?.lowestSpo2?.positiveOrNull()),
            )

            else -> Section.Hidden
        }

        // ---- heart rate
        val heartRatePart = parts.heartRate.takeIf { parts.settled(DayPart.Summary) }
        val heartRate: Section<HeartRateModel> = when (val part = heartRatePart) {
            null -> Section.Loading

            is Part.Failed -> Section.Failed(part.error)

            is Part.Loaded -> {
                val day = part.value
                val midnight = date.atStartOfDay(zone).toInstant().toEpochMilli()
                val points = day?.samples().orEmpty()
                    .filter { it.value > 0 }
                    .map { (it.timestampMs - midnight) / 3_600_000.0 to it.value }
                    .filter { it.first in 0.0..24.0 }
                    .sortedBy { it.first }
                if (points.size < 2) {
                    Section.Hidden
                } else {
                    Section.Shown(
                        HeartRateModel(
                            hours = points.map { it.first },
                            bpm = points.map { it.second },
                            min = day?.minHeartRate ?: points.minOf { it.second }.toInt(),
                            max = day?.maxHeartRate ?: points.maxOf { it.second }.toInt(),
                            resting = day?.restingHeartRate ?: rhr,
                        ),
                    )
                }
            }
        }

        // ---- activities (newest first, like the Activities list; no time = last)
        val activityItems = parts.activities?.valueOrNull.orEmpty()
        val activities: Section<List<ActivityRowModel>> = when (val part = parts.activities) {
            null -> Section.Loading

            is Part.Failed -> Section.Failed(part.error)

            is Part.Loaded -> if (activityItems.isEmpty()) {
                Section.Hidden
            } else {
                Section.Shown(
                    activityItems.sortedByDescending {
                        it.beginTimestamp ?: Long.MIN_VALUE
                    }.map { activityRow(it) },
                )
            }
        }

        // ---- weight
        val weight = weight(parts.weighIns, parts.weighInSearch, date)

        // ---- insights
        val sleepLast7 =
            (6 downTo 1).mapNotNull { sleepByDate[date.minusDays(it.toLong())]?.sleepTimeSeconds } +
                listOfNotNull(sleepNight?.sleepTimeSeconds)
        // Every hint state but the error ones (decided from the failed summary alone) needs a day
        // without watch data, so a day with it never waits for the hint (ux-empty-states.md 3).
        val hintReady =
            parts.settled(DayPart.Summary, DayPart.Sleep, DayPart.Activities, DayPart.Context)
        val hasWellness = DayDataState.hasWellnessData(summary)
        val insightsReady = parts.settled(
            DayPart.Summary,
            DayPart.Sleep,
            DayPart.Hrv,
            DayPart.HeartRate,
            DayPart.Activities,
            DayPart.Context,
        )
        val insightInput = InsightInput(
            date = date,
            restingHrRecent = listOf(
                v2(date.minusDays(2))?.heartRate?.restingValue?.positiveOrNull(),
                v2(date.minusDays(1))?.heartRate?.restingValue?.positiveOrNull(),
                rhr,
            ),
            restingHrBaseline = rhrBaseline,
            hrvStatus = hrvTile?.status,
            hrvLastNight = hrvTile?.lastNight,
            hrvBalancedLow = hrvTile?.balancedLow,
            sleepSecondsLastNight = sleepNight?.sleepTimeSeconds,
            sleepSecondsLast7 = if (context == null) emptyList() else sleepLast7,
            weekIntensityMinutes = weekIntensity,
            stressRecent = listOf(
                v2(date.minusDays(2))?.stress?.avgLevel?.nonNegativeOrNull(),
                v2(date.minusDays(1))?.stress?.avgLevel?.nonNegativeOrNull(),
                stressAvg,
            ),
            stressBaseline = stressBaseline,
            activities = activityItems.map {
                InsightActivity(ActivityGroup.fromTypeKey(it.typeKey), it.startLocalDateTime)
            },
        )
        val insights = if (insightsReady) TodayInsights.evaluate(insightInput) else emptyList()

        return TodayModel(
            date = date,
            hero = hero,
            sleep = sleep,
            vitals = vitals,
            heartRate = heartRate,
            activities = activities,
            weight = weight,
            insights = insights,
            bodyBatteryStress = bodyBatteryStress,
            moreVitals = moreVitals,
            sleepMissing = parts.sleep is Part.Loaded && sleepNight == null,
            summaryError = summaryPart?.errorOrNull,
            hasWellness = hasWellness,
            contextHasWellness = context?.days?.any { DayDataState.hasWellnessData(it) },
            activityTotals = activityTotals(activityItems),
            heroLoading = !parts.settled(DayPart.Summary, DayPart.BodyBattery, DayPart.Context) ||
                (!hintReady && !hasWellness && summaryPart !is Part.Failed),
            vitalsLoading =
                !parts.settled(DayPart.Summary, DayPart.Hrv, DayPart.HeartRate, DayPart.Context),
            hintReady = hintReady,
        )
    }

    /** Fewest activities of a day that get a summary line. */
    const val ACTIVITY_SUMMARY_MIN = 2

    /** Totals of a day's [items], or null below [ACTIVITY_SUMMARY_MIN] activities. */
    fun activityTotals(items: List<ActivityListItem>): ActivityTotals? = items
        .takeIf { it.size >= ACTIVITY_SUMMARY_MIN }
        ?.let { list -> ActivityTotals.of(list.map { it.toSummaryActivity() }) }

    /**
     * The Weight card of [date] from its [part]: the latest weigh-in on or before the day, its own
     * or, without one, the latest earlier one the same request names (Garmin's
     * `previousDateWeight`, about 31 days before the day's 28-day bucket), else the one the
     * backwards [search] found ([io.github.saltboard.data.repository.WeighInSearch], up to five
     * years back). Hidden when the search found none or has not answered (the card appears when
     * it does); a failed search with nothing found shows Retry.
     */
    fun weight(
        part: Part<WeightHistory>?,
        search: Part<WeightEntry?>?,
        date: LocalDate,
    ): Section<WeightModel> = when (part) {
        null -> Section.Loading

        is Part.Failed -> Section.Failed(part.error)

        is Part.Loaded -> {
            val found = weightModel(part.value, date)
                ?: search?.valueOrNull?.let { weightModel(WeightHistory(emptyList(), it), date) }
            when {
                found != null -> Section.Shown(found)
                search is Part.Failed -> Section.Failed(search.error)
                else -> Section.Hidden
            }
        }
    }

    /** The card's weigh-in of [date] from [history]; null without one ([LatestWeighIn]). */
    fun weightModel(history: WeightHistory, date: LocalDate): WeightModel? {
        val latest = LatestWeighIn.of(history, date) ?: return null
        val day = checkNotNull(latest.localDate)
        val onDay = history.entries.count { LatestWeighIn.isReal(it) && it.localDate == day }
        val time = latest.localDateTime?.toLocalTime()?.minuteOnly()
        return WeightModel(
            kg = checkNotNull(latest.weightKg),
            bodyFatPercent = latest.bodyFat?.takeIf { it > 0 },
            bmi = latest.bmi?.takeIf { it > 0 },
            date = day,
            time = time?.takeIf { day == date && onDay >= 2 },
            earlier = day.isBefore(date),
            outOfDate = WeighInAge.isOutOfDate(day, date),
        )
    }

    /**
     * A day the app knows nothing about: the load failed with [error] and nothing is cached. Every
     * value is unknown ("—"), so the screen keeps its layout (docs/ux-empty-states.md section 4).
     */
    fun unknown(date: LocalDate, error: GarminException): TodayModel = TodayModel(
        date = date,
        hero = HeroModel(
            steps = null,
            stepGoal = null,
            stepsTrend = null,
            intensityMinutes = null,
            intensityGoal = TodayInsights.WEEKLY_INTENSITY_TARGET,
            intensityIsWeekly = true,
            bodyBattery = null,
            distanceMeters = null,
            activeKcal = null,
        ),
        sleep = Section.Hidden,
        vitals = VitalsModel(null, null, null, null, null, failed = true),
        heartRate = Section.Hidden,
        activities = Section.Hidden,
        weight = Section.Hidden,
        insights = emptyList(),
        summaryError = error,
    )

    /**
     * Calories for the hero bar (docs/ux-home.md section 5.2, ux-activity-extras.md §6 arithmetic): total = active + resting
     * (BMR) when both exist, else Garmin's total; resting = round(total) − round(active), so the parts add up to
     * the shown total. No bar (parts null) when resting is missing or 0, active is negative or resting exceeds the
     * total. Null without any total.
     */
    fun calories(active: Double?, resting: Double?, total: Double?): CaloriesModel? {
        val sum = if (active != null && resting != null) active + resting else total
        val shown = sum?.roundToInt()?.takeIf { it > 0 } ?: return null
        val activeRounded = active?.roundToInt()
        val restingPart = activeRounded?.let { shown - it }
        val valid =
            activeRounded != null && activeRounded >= 0 && resting != null && resting > 0.0 &&
                restingPart != null && restingPart in 1..shown
        return if (valid) {
            CaloriesModel(
                shown,
                activeRounded,
                restingPart,
            )
        } else {
            CaloriesModel(shown, null, null)
        }
    }

    /**
     * The evening "Tonight: Garmin sleep need" line (ux-home.md section 5.3, D6): on today only, from 18:00 local
     * until midnight.
     */
    fun showTonightLine(isToday: Boolean, now: LocalTime): Boolean =
        isToday && now.hour >= TONIGHT_FROM_HOUR

    /** Garmin's `*Local` sleep timestamps are epoch millis already shifted to local time: read them as UTC. */
    private fun wallClock(millis: Long?): LocalTime? =
        millis?.let { Instant.ofEpochMilli(it).atOffset(ZoneOffset.UTC).toLocalTime() }

    private const val TONIGHT_FROM_HOUR = 18

    /** One activities row (shared by the day's list and the "Latest activity" fallback). */
    fun activityRow(item: ActivityListItem) = ActivityRowModel(
        id = item.activityId,
        name = item.activityName?.takeIf { n -> n.isNotBlank() },
        typeKey = item.typeKey,
        group = ActivityGroup.fromTypeKey(item.typeKey),
        start = item.startLocalDateTime,
        durationSeconds = item.duration,
        distanceMeters = item.distance?.takeIf { d -> d > 0.0 },
        averageHr = item.averageHR?.toInt()?.positiveOrNull(),
    )

    /** health.md bands: 0–25 rest, 26–50 low, 51–75 medium, 76–100 high. */
    fun stressBand(level: Int): StressBand = when {
        level <= 25 -> StressBand.Rest
        level <= 50 -> StressBand.Low
        level <= 75 -> StressBand.Medium
        else -> StressBand.High
    }

    private fun Int.positiveOrNull(): Int? = takeIf { it > 0 }
    private fun Int.nonNegativeOrNull(): Int? = takeIf { it >= 0 }
}
