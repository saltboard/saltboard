// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.snapshot

import io.github.saltboard.core.metric.BodyCompositionMath
import io.github.saltboard.core.metric.WeighInAge
import io.github.saltboard.core.stats.TrendMath
import io.github.saltboard.core.time.DateRange
import io.github.saltboard.core.time.SnapshotWindow
import io.github.saltboard.data.model.DailySleep
import io.github.saltboard.data.model.DailySummaryV2
import io.github.saltboard.data.model.FitnessAge
import io.github.saltboard.data.model.HrvSummary
import io.github.saltboard.data.model.MaxMetDay
import io.github.saltboard.data.model.WeightEntry
import io.github.saltboard.data.model.WeightHistory
import io.github.saltboard.data.network.GarminException
import io.github.saltboard.data.repository.LatestWeighIn
import io.github.saltboard.data.repository.Part
import io.github.saltboard.data.repository.SnapshotData
import io.github.saltboard.data.repository.SnapshotWeight
import io.github.saltboard.data.repository.WeighInLookup
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.Month
import java.time.ZoneOffset
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Pure aggregation of the Snapshot tab (docs/ux-snapshot-tab.md §1.2, §1.3): windows,
 * validity, means, fixed thresholds, "since" dates, the VO2max last change, the HRV status run,
 * sleep timing, weight states and the hot-season flag. Unit-tested in SnapshotAggregationTest.
 */
object SnapshotAggregation {
    /** Resting HR: a change of 3 bpm or more counts (health.md). */
    const val RHR_THRESHOLD_BPM = 3.0

    /** Sleep duration: 20 minutes, in seconds. */
    const val SLEEP_THRESHOLD_SECONDS = 20 * 60.0

    /** Sleep score: 5 points. */
    const val SCORE_THRESHOLD = 5.0

    /** VO2max: 1 ml/kg/min. */
    const val VO2_THRESHOLD = 1.0

    /** Weight: 0.5 kg (neutral, no colour). */
    const val WEIGHT_THRESHOLD_KG = 0.5

    /** A VO2max estimate older than this is "No new estimate since". */
    const val VO2_STALE_DAYS = 60L

    /** Days of weigh-ins the composition line compares, whatever the window (§E.3). */
    const val COMPOSITION_DAYS = 90

    /** Weigh-ins each window needs before window means are compared. */
    const val WEIGHT_MIN_WEIGH_INS = 3

    /** A night of at least 7 h counts as long enough (AASM/SRS, health.md §3). */
    const val LONG_NIGHT_SECONDS = 7 * 3600

    /** Days a 7-day mean needs to count for a "since" date (as the Weeks window: 4 of 7). */
    const val SINCE_MIN_DAYS = 4

    /** Hot-season note: the two windows' shares of May–Sep days differ by this much or more. */
    const val HOT_SHARE_DIFFERENCE = 0.5

    /** The hot season (health.md R8, Gulf summer); same months as the activity heat note. */
    val HOT_SEASON = Month.MAY..Month.SEPTEMBER

    private const val MINUTES_PER_DAY = 24 * 60
    private const val TIMING_ROUND_MINUTES = 5

    /**
     * The whole model for [window] from [data] on [today]; [showWeight] = the app-wide setting.
     * A card whose own load has not answered is [CardLoad.Loading]; each card's lists are its
     * first-paint days merged with the back-filled older ones.
     */
    fun build(
        window: SnapshotWindow,
        data: SnapshotData,
        today: LocalDate,
        chartSpan: ChartSpan,
        showWeight: Boolean = true,
    ): SnapshotModel {
        val history = data.history
        val fitness = data.fitness?.let { f ->
            val maxMet = merged(f.maxMet.valueOrNull, history.maxMet) {
                (it.generic ?: it.cycling)?.calendarDate
            }
            val row = FitnessRow(
                vo2 = vo2Max(window, maxMet, today),
                // "Never estimated" only when Garmin answered: a failed request says nothing.
                vo2Never = f.maxMet is Part.Loaded && estimates(maxMet).isEmpty(),
                fitnessAge = fitnessAge(window, f.now.valueOrNull, f.start.valueOrNull, today),
            )
            loaded(row.takeIf { it.vo2 != null || it.fitnessAge != null || it.vo2Never }, f.errors)
        } ?: CardLoad.Loading
        val sleepCard = data.sleep?.let { part ->
            val nights = merged(part.valueOrNull, history.sleep) { it.calendarDate }
            loaded(sleep(window, nights, today), listOfNotNull(part.errorOrNull))
        } ?: CardLoad.Loading
        val recovery = data.recovery?.let { r ->
            val days = merged(r.days.valueOrNull, history.days) { it.calendarDate }
            val rhr = restingHr(window, days, today)
            val hrv = hrv(window, merged(r.hrv.valueOrNull, history.hrv) { it.calendarDate }, today)
            loaded(RecoveryRow(rhr, hrv).takeIf { rhr != null || hrv != null }, r.errors)
        } ?: CardLoad.Loading
        return SnapshotModel(
            window = window,
            fitness = fitness,
            sleep = sleepCard,
            recovery = recovery,
            weight = if (showWeight) weight(window, data.weight, today, history.weight) else null,
            hotSeason = hotSeason(window, today),
            chartSpan = chartSpan,
        )
    }

    /**
     * A loaded card: [card], or [CardLoad.Failed] when it has nothing to show and a source failed
     * (its inline Retry), never "no data" for a failed request.
     */
    private fun <T> loaded(card: T?, errors: List<GarminException>): CardLoad<T> {
        val error = errors.firstOrNull()
        return if (card == null && error != null) CardLoad.Failed(error) else CardLoad.Ready(card)
    }

    /**
     * A card's first-paint [recent] days merged with the back-filled [older] ones by day (the
     * recent value kept), oldest first. A failed part ([recent] null) gives nothing: older days
     * alone would describe the recent window as empty.
     */
    private fun <T> merged(recent: List<T>?, older: List<T>, day: (T) -> String?): List<T> =
        recent?.let { (it + older).distinctBy(day).sortedBy { d -> day(d).orEmpty() } }.orEmpty()

    // ---------------------------------------------------------------- shared rules

    /**
     * Direction of [delta] by [threshold]: exactly at the threshold counts as a change (§D.6.3).
     */
    fun kindOf(delta: Double, threshold: Double): DirectionKind = when {
        abs(delta) < threshold -> DirectionKind.SAME
        delta > 0 -> DirectionKind.UP
        else -> DirectionKind.DOWN
    }

    /** Recent window, baseline and their comparison for one daily series. */
    data class WindowStats(
        val validity: Validity,
        val recentMean: Double?,
        val baselineMean: Double?,
        val direction: Direction?,
    )

    /**
     * Compares the recent window ending on [end] with its baseline: means of the days with a value
     * (missing ≠ zero), validity per §D.6.1, a direction only when both windows count, and its
     * "since" date. The recent mean is null when the recent window does not count.
     */
    fun windowStats(
        values: Map<LocalDate, Double>,
        window: SnapshotWindow,
        end: LocalDate,
        threshold: Double,
    ): WindowStats {
        val recent = window.recent(end).days().mapNotNull { values[it] }
        val baseline = window.baseline(end).days().mapNotNull { values[it] }
        val validity = when {
            recent.size < window.recentMinDays ->
                Validity(recent.size, window.recentMinDays, ValidityState.TOO_FEW)

            baseline.size < window.baselineMinDays ->
                Validity(baseline.size, window.baselineMinDays, ValidityState.BUILDING)

            else -> Validity(recent.size, window.recentMinDays, ValidityState.OK)
        }
        val recentMean = recent.takeIf { validity.state != ValidityState.TOO_FEW }?.average()
        val baselineMean = baseline.takeIf { it.isNotEmpty() }?.average()
        val ok = validity.state == ValidityState.OK
        val direction = if (ok && recentMean != null && baselineMean != null) {
            val delta = recentMean - baselineMean
            val kind = kindOf(delta, threshold)
            val since = if (kind == DirectionKind.SAME) {
                null
            } else {
                since(values, kind, baselineMean, threshold, window.baseline(end).start, end)
            }
            Direction(kind, delta, since)
        } else {
            null
        }
        return WindowStats(validity, recentMean, baselineMean, direction)
    }

    /**
     * First day of the current run outside the band (baseline ± [threshold]) on the side of [kind],
     * evaluated on the trailing 7-day mean (≥ [SINCE_MIN_DAYS] values) and searched back from [end]
     * to [from]. Null when the 7-day mean on [end] is back inside: the run was reset (§D.6.3).
     */
    fun since(
        values: Map<LocalDate, Double>,
        kind: DirectionKind,
        baselineMean: Double,
        threshold: Double,
        from: LocalDate,
        end: LocalDate,
    ): LocalDate? {
        fun outside(day: LocalDate): Boolean {
            val week = DateRange.lastDays(day, 7).days().mapNotNull { values[it] }
            if (week.size < SINCE_MIN_DAYS) return false
            val mean = week.average()
            return when (kind) {
                DirectionKind.UP -> mean >= baselineMean + threshold
                DirectionKind.DOWN -> mean <= baselineMean - threshold
                DirectionKind.SAME -> false
            }
        }
        if (!outside(end)) return null
        var first = end
        while (first.isAfter(from) && outside(first.minusDays(1))) first = first.minusDays(1)
        return first
    }

    /**
     * Hot-season note (§D.6.3, X8): the shares of hot-season days in the recent window and the
     * baseline (both ending on [end]) differ by 50 percentage points or more.
     */
    fun hotSeason(window: SnapshotWindow, end: LocalDate): Boolean {
        fun share(range: DateRange): Double =
            range.days().count { it.month in HOT_SEASON }.toDouble() / range.dayCount
        return abs(share(window.recent(end)) - share(window.baseline(end))) >= HOT_SHARE_DIFFERENCE
    }

    /**
     * One point per chart bucket (ISO week or calendar month) from the chart start to [today]: the
     * mean of the days with a value; buckets without any are left out; the current bucket is
     * partial.
     */
    fun chart(
        values: Map<LocalDate, Double>,
        window: SnapshotWindow,
        today: LocalDate,
    ): List<ChartPoint> {
        val start = window.chartStart(today)
        return values.filterKeys { !it.isBefore(start) && !it.isAfter(today) }
            .entries
            .groupBy { window.bucketOf(it.key).start }
            .toSortedMap()
            .map { (bucket, days) ->
                val mean = days.map { it.value }.average()
                ChartPoint(bucket, mean, partial = today in window.bucketOf(bucket))
            }
    }

    private fun band(mean: Double?, threshold: Double): ClosedFloatingPointRange<Double>? =
        mean?.let { (it - threshold)..(it + threshold) }

    // ---------------------------------------------------------------- 1a VO2max

    /** One VO2max estimate: [precise] value, Garmin's integer [value], from running or cycling. */
    data class Estimate(val date: LocalDate, val precise: Double, val value: Int, val run: Boolean)

    /** Running estimates; cycling ones only when there is no running value at all (§D.6.2 1a). */
    fun estimates(days: List<MaxMetDay>): List<Estimate> {
        fun pick(run: Boolean) = days.mapNotNull { day ->
            val v = (if (run) day.generic else day.cycling) ?: return@mapNotNull null
            val precise = v.vo2MaxPreciseValue ?: v.vo2MaxValue ?: return@mapNotNull null
            if (precise <= 0.0) return@mapNotNull null
            val date = TrendMath.parseDate(v.calendarDate) ?: return@mapNotNull null
            Estimate(date, precise, (v.vo2MaxValue ?: precise).roundToInt(), run)
        }.distinctBy { it.date }.sortedBy { it.date }
        return pick(run = true).ifEmpty { pick(run = false) }
    }

    /** VO2max tile, or null when there is no estimate in the loaded days. */
    fun vo2Max(window: SnapshotWindow, days: List<MaxMetDay>, today: LocalDate): Vo2MaxTile? {
        val all = estimates(days)
        val latest = all.lastOrNull() ?: return null
        val step = all.indices.reversed().drop(1).firstNotNullOfOrNull { i ->
            val before = all[i]
            val after = all[i + 1]
            Vo2Step(before.value, after.value, after.date).takeIf { before.value != after.value }
        }
        val windowStart = today.minusDays(window.baselineDays.toLong())
        val reference = all.lastOrNull { !it.date.isAfter(windowStart) }
        val direction = reference?.let { ref ->
            val delta = latest.precise - ref.precise
            val kind = kindOf(delta, VO2_THRESHOLD)
            val sameAsStep = step != null && step.date.isAfter(windowStart) &&
                delta.roundToInt() == step.to - step.from
            Direction(kind, delta).takeIf { kind != DirectionKind.SAME && !sameAsStep }
        }
        val points = chart(all.associate { it.date to it.precise }, window, today)
        val yearMean = points.map { it.value }.averageOrNull()
        return Vo2MaxTile(
            latest = latest.value,
            latestDate = latest.date,
            fromRun = latest.run,
            step = step,
            unchangedSince = if (step == null) all.first().date else null,
            stale = latest.date.isBefore(today.minusDays(VO2_STALE_DAYS)),
            direction = direction,
            directionSince = windowStart,
            chart = ChartSeries(points, band(yearMean, VO2_THRESHOLD)),
        )
    }

    // ---------------------------------------------------------------- 1b fitness age

    /**
     * Fitness-age tile from Garmin's value [now] and on the window's start day; null without one.
     */
    fun fitnessAge(
        window: SnapshotWindow,
        now: FitnessAge?,
        start: FitnessAge?,
        today: LocalDate,
    ): FitnessAgeTile? {
        val age = now?.fitnessAge?.takeIf { it > 0 } ?: return null
        return FitnessAgeTile(
            age = age.roundToInt(),
            startAge = start?.fitnessAge?.takeIf { it > 0 }?.roundToInt(),
            startDate = today.minusDays(window.baselineDays.toLong()),
            actualAge = now.chronologicalAge,
        )
    }

    // ---------------------------------------------------------------- 2 sleep

    /** Sleep card, or null without any night in the loaded days. */
    fun sleep(window: SnapshotWindow, nights: List<DailySleep>, today: LocalDate): SleepCard? {
        val byDay = nights.mapNotNull { n ->
            val day = TrendMath.parseDate(n.calendarDate) ?: return@mapNotNull null
            val seconds = n.sleepTimeSeconds?.takeIf { it > 0 } ?: return@mapNotNull null
            day to n.copy(sleepTimeSeconds = seconds)
        }.toMap()
        if (byDay.isEmpty()) return null
        val durations = byDay.mapValues { it.value.sleepTimeSeconds!!.toDouble() }
        val scores = byDay.mapNotNull { (d, n) ->
            n.score?.takeIf { it > 0 }?.let { d to it.toDouble() }
        }.toMap()
        val stats = windowStats(durations, window, today, SLEEP_THRESHOLD_SECONDS)
        val scoreStats = windowStats(scores, window, today, SCORE_THRESHOLD)
        val recentNights = window.recent(today).days().mapNotNull { byDay[it] }
        return SleepCard(
            validity = stats.validity,
            meanSeconds = stats.recentMean,
            direction = stats.direction,
            nights = recentNights.size,
            longNights = recentNights.count { it.sleepTimeSeconds!! >= LONG_NIGHT_SECONDS },
            scoreMean = scoreStats.recentMean,
            scoreDirection = scoreStats.direction,
            timing = sleepTiming(recentNights, window.timingMinNights),
            hotSeasonNote = hotSeason(window, today),
            chart = ChartSeries(
                chart(durations, window, today),
                band(stats.baselineMean, SLEEP_THRESHOLD_SECONDS),
                reference = LONG_NIGHT_SECONDS.toDouble(),
            ),
        )
    }

    /**
     * Usual sleep times of [nights] (E5): circular medians of the local start and end times, and
     * the standard deviation of the sleep midpoint rounded to 5 minutes. Null below [minNights]
     * nights.
     */
    fun sleepTiming(nights: List<DailySleep>, minNights: Int): SleepTiming? {
        val spans = nights.mapNotNull { n ->
            val start = n.sleepStartTimestampLocal ?: return@mapNotNull null
            val end = n.sleepEndTimestampLocal ?: return@mapNotNull null
            (start to end).takeIf { end > start }
        }
        if (spans.size < minNights || spans.isEmpty()) return null
        val starts = spans.map { minuteOfDay(it.first) }
        val ends = spans.map { minuteOfDay(it.second) }
        val midpoints = spans.map { minuteOfDay(it.first + (it.second - it.first) / 2) }
        val spread = circularSd(midpoints)
        return SleepTiming(
            start = timeOf(circularMedian(starts)),
            end = timeOf(circularMedian(ends)),
            variationMinutes = (spread / TIMING_ROUND_MINUTES).roundToInt() * TIMING_ROUND_MINUTES,
        )
    }

    /**
     * Minute of the day of a local timestamp (Garmin writes local wall-clock time as epoch millis).
     */
    private fun minuteOfDay(localMillis: Long): Int {
        val time = Instant.ofEpochMilli(localMillis).atOffset(ZoneOffset.UTC).toLocalTime()
        return time.hour * 60 + time.minute
    }

    private fun timeOf(minute: Int): LocalTime = LocalTime.of(minute / 60, minute % 60)

    /** Circular mean of minutes of the day (0..1439), so 23:50 and 00:10 average to midnight. */
    private fun circularMean(minutes: List<Int>): Double {
        val angles = minutes.map { it * 2 * PI / MINUTES_PER_DAY }
        val mean = atan2(angles.sumOf { sin(it) }, angles.sumOf { cos(it) })
        return ((mean * MINUTES_PER_DAY / (2 * PI)) + MINUTES_PER_DAY) % MINUTES_PER_DAY
    }

    /** [minutes] unwrapped around their circular mean: no jump at midnight. */
    private fun unwrap(minutes: List<Int>): List<Double> {
        val mean = circularMean(minutes)
        return minutes.map { m ->
            var d = m - mean
            while (d >= MINUTES_PER_DAY / 2) d -= MINUTES_PER_DAY
            while (d < -MINUTES_PER_DAY / 2) d += MINUTES_PER_DAY
            mean + d
        }
    }

    /** Circular median of minutes of the day, as a minute of the day. */
    fun circularMedian(minutes: List<Int>): Int {
        val sorted = unwrap(minutes).sorted()
        val mid = sorted.size / 2
        val median = if (sorted.size % 2 == 1) sorted[mid] else (sorted[mid - 1] + sorted[mid]) / 2
        return ((median.roundToInt() % MINUTES_PER_DAY) + MINUTES_PER_DAY) % MINUTES_PER_DAY
    }

    /** Standard deviation in minutes of minutes of the day, across midnight. */
    fun circularSd(minutes: List<Int>): Double {
        val values = unwrap(minutes)
        val mean = values.average()
        return sqrt(values.sumOf { (it - mean) * (it - mean) } / values.size)
    }

    // ---------------------------------------------------------------- 3 recovery

    /** Resting-HR tile; days end yesterday (today's value is not final). Null without any value. */
    fun restingHr(
        window: SnapshotWindow,
        days: List<DailySummaryV2>,
        today: LocalDate,
    ): RestingHrTile? {
        val values = days.mapNotNull { d ->
            val day = TrendMath.parseDate(d.calendarDate) ?: return@mapNotNull null
            val bpm = d.heartRate?.restingValue?.takeIf { it > 0 } ?: return@mapNotNull null
            day to bpm.toDouble()
        }.toMap()
        if (values.isEmpty()) return null
        val end = today.minusDays(1)
        val stats = windowStats(values, window, end, RHR_THRESHOLD_BPM)
        return RestingHrTile(
            validity = stats.validity,
            meanBpm = stats.recentMean,
            direction = stats.direction,
            hotSeasonNote = hotSeason(window, end),
            chart = ChartSeries(
                chart(values, window, end),
                band(stats.baselineMean, RHR_THRESHOLD_BPM),
            ),
        )
    }

    /** HRV tile from Garmin's status (no direction of ours, X4); null without any 7-day average. */
    fun hrv(window: SnapshotWindow, summaries: List<HrvSummary>, today: LocalDate): HrvTile? {
        val byDay = summaries.mapNotNull { s ->
            TrendMath.parseDate(s.calendarDate)?.let { it to s }
        }.toMap().toSortedMap()
        val latest = byDay.entries.lastOrNull { it.value.weeklyAvg != null } ?: return null
        val status = latest.value.status?.takeIf { it.isNotBlank() && it != "NONE" }
        var since: LocalDate? = null
        if (status != null) {
            var day = latest.key
            while (byDay[day]?.status == status) {
                since = day
                day = day.minusDays(1)
            }
        }
        val recent = window.recent(today).days()
        val values = byDay.mapNotNull { (d, s) -> s.weeklyAvg?.let { d to it.toDouble() } }.toMap()
        val balanced = latest.value.baseline?.let { b ->
            val low = b.balancedLow ?: return@let null
            val high = b.balancedUpper ?: return@let null
            low.toDouble()..high.toDouble()
        }
        return HrvTile(
            weeklyAvg = latest.value.weeklyAvg!!,
            status = status,
            statusSince = since,
            statusDays = if (status == null) 0 else recent.count { byDay[it]?.status == status },
            windowDays = recent.size,
            chart = ChartSeries(chart(values, window, today), balanced),
        )
    }

    // ---------------------------------------------------------------- 4 weight

    /**
     * Weight card (§D.6.2 4) from its own load [card] (null while it runs:
     * [WeightState.Loading]) and the back-filled [chart] weigh-ins. Without a weigh-in in the
     * loaded days or the ~31 days before them, the backwards search's answer decides. A failure is
     * [WeightState.Failed] (`—`, "Couldn't load weigh-ins"), never "no weigh-ins".
     */
    fun weight(
        window: SnapshotWindow,
        card: SnapshotWeight?,
        today: LocalDate,
        chart: List<WeightEntry> = emptyList(),
    ): WeightCard {
        val load = card ?: return emptyCard(WeightState.Loading)
        val loaded = load.history.valueOrNull?.let { it.copy(entries = it.entries + chart) }
            ?: return emptyCard(WeightState.Failed)
        if (LatestWeighIn.of(loaded, today) != null) return weight(window, loaded, today)
        return when (val older = load.older) {
            is WeighInLookup.Found -> weight(window, loaded.copy(previous = older.weighIn), today)
            WeighInLookup.None -> emptyCard(WeightState.None)
            is WeighInLookup.Failed -> emptyCard(WeightState.Failed)
            null -> emptyCard(WeightState.Loading)
        }
    }

    private fun emptyCard(state: WeightState) =
        WeightCard(latest = null, bodyFatPercent = null, state = state, points = emptyList())

    /**
     * Weight card (§D.6.2 4) of a [history] that holds the latest weigh-in ([LatestWeighIn];
     * without one the card is still [WeightState.Loading], the search decides); out of date
     * ([WeighInAge]) it has no direction and no composition line; otherwise window means when both
     * windows have ≥ 3 weigh-ins, else the previous weigh-in, and the fat-mass / muscle change of
     * the last 90 days when [BodyCompositionMath.change] allows it (§E.3, overrides §D's "never a
     * body-fat direction"). Never a colour.
     */
    fun weight(window: SnapshotWindow, history: WeightHistory, today: LocalDate): WeightCard {
        val all = (history.entries + listOfNotNull(history.previous))
            .filter { LatestWeighIn.isReal(it) && !it.localDate!!.isAfter(today) }
            .distinctBy { it.date to it.weight }
            .sortedWith(LatestWeighIn.ORDER)
        val weighIns = all.map { WeighIn(it.localDate!!, it.weightKg!!) }
        val latestEntry = LatestWeighIn.of(history, today) ?: return emptyCard(WeightState.Loading)
        val latest = WeighIn(latestEntry.localDate!!, latestEntry.weightKg!!)
        val recentRange = window.recent(today)
        val baselineRange = window.baseline(today)
        val recent = weighIns.filter { it.date in recentRange }.map { it.kg }
        val baseline = weighIns.filter { it.date in baselineRange }.map { it.kg }
        val state = when {
            WeighInAge.isOutOfDate(latest.date, today) -> WeightState.OutOfDate

            recent.size >= WEIGHT_MIN_WEIGH_INS && baseline.size >= WEIGHT_MIN_WEIGH_INS -> {
                val delta = recent.average() - baseline.average()
                WeightState.Windowed(Direction(kindOf(delta, WEIGHT_THRESHOLD_KG), delta))
            }

            else -> WeightState.PreviousOnly(weighIns.getOrNull(weighIns.size - 2))
        }
        val chartStart = window.chartStart(today)
        return WeightCard(
            latest = latest,
            bodyFatPercent = latestEntry.bodyFat?.takeIf { it > 0.0 },
            state = state,
            points = weighIns.filter { !it.date.isBefore(chartStart) }
                .map { ChartPoint(it.date, it.kg) },
            composition = if (state == WeightState.OutOfDate) {
                null
            } else {
                BodyCompositionMath.changeOver(
                    BodyCompositionMath.readings(all),
                    today,
                    COMPOSITION_DAYS,
                )
            },
        )
    }

    private fun List<Double>.averageOrNull(): Double? = if (isEmpty()) null else average()
}
