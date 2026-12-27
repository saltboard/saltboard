// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.me

import androidx.compose.runtime.Immutable
import io.github.saltboard.core.metric.FitnessAgeTile
import io.github.saltboard.core.metric.FitnessMath
import io.github.saltboard.core.metric.Vo2Blocks
import io.github.saltboard.core.metric.Vo2Estimate
import io.github.saltboard.core.metric.Vo2Medians
import io.github.saltboard.core.metric.Vo2Sport
import io.github.saltboard.core.metric.Vo2Trend
import io.github.saltboard.core.metric.Vo2Year
import io.github.saltboard.core.metric.Vo2YearsChange
import io.github.saltboard.core.metric.WeighInAge
import io.github.saltboard.core.metric.WornDays
import io.github.saltboard.core.stats.TrendMath
import io.github.saltboard.core.time.DateRange
import io.github.saltboard.core.ui.Section
import io.github.saltboard.core.ui.components.WeightModel
import io.github.saltboard.data.activities.PastSport
import io.github.saltboard.data.error.GarminException
import io.github.saltboard.data.model.WeightEntry
import io.github.saltboard.data.repository.Part
import io.github.saltboard.data.repository.ScreenRequests
import java.time.LocalDate

/*
 * What Me shows (docs/ux-me.md), built from the parts that have arrived. Pure Kotlin; unit-tested in
 * MeModelTest.
 */

/**
 * The cards of Me. Each is a [Section], so it loads, fails and hides on its own.
 *
 * @property since the first day with data, where the phone knows it ([MeModelBuilder.since]).
 * @property fitnessAge Garmin's fitness age.
 * @property restingHr the resting heart rate of the last 28 full days.
 * @property sleep the last 28 nights: beside the resting heart rate while there is no fitness age,
 *   or no VO2max.
 * @property changes the last weeks against the time before them.
 * @property belowReference what lies below the reference for adults; empty when nothing does.
 * @property ownMonths the last month among the person's own.
 * @property learning what the watch still has to learn; null once it knows the person.
 * @property pastSports the sports without an activity in the last weeks; empty while not known.
 */
@Immutable
data class MeModel(
    val since: LocalDate? = null,
    val hero: Section<MeHero> = Section.Loading,
    val fitnessAge: Section<FitnessAgeTile> = Section.Loading,
    val restingHr: Section<DailyAverage> = Section.Loading,
    val sleep: Section<DailyAverage> = Section.Loading,
    val changes: Section<MeChanges> = Section.Loading,
    val belowReference: List<BelowReference> = emptyList(),
    val ownMonths: Section<OwnMonths> = Section.Loading,
    val learning: Learning? = null,
    val weight: Section<WeightModel> = Section.Loading,
    val pastSports: List<PastSport> = emptyList(),
) {
    private val cards: List<Section<*>>
        get() = listOf(hero, fitnessAge, restingHr, sleep, weight)

    /** Why no card has a value; null while one still loads, has a value, or simply has no data. */
    val unreachable: GarminException?
        get() = cards.takeIf { all -> all.none { it is Section.Shown || it is Section.Loading } }
            ?.firstNotNullOfOrNull { (it as? Section.Failed)?.error }
}

/** The strong card: VO2max, or the steps while there is no estimate. */
sealed interface MeHero

/**
 * VO2max of the sport the person does ([Vo2Trend.shownSport]).
 *
 * @property latest Garmin's latest estimate.
 * @property stale no new estimate for more than [FitnessMath.STALE_DAYS] days: dated and muted.
 * @property recent the last 90 days against the 90 before; null when either has too few estimates.
 * @property history the chart; null below [MeModelBuilder.CHART_FROM_DAYS] days of estimates.
 */
@Immutable
data class Vo2Hero(
    val latest: Vo2Estimate,
    val stale: Boolean,
    val recent: Vo2Medians?,
    val history: Vo2Years?,
) : MeHero

/**
 * The estimates over the years that are on the phone.
 *
 * @property window from the first of the [estimates] to today.
 * @property years the typical value of each year that was read from its first day on.
 * @property change the first of [years] against the last.
 * @property hasEarlier there can be estimates before those shown, which the detail can load.
 */
@Immutable
data class Vo2Years(
    val window: DateRange,
    val estimates: List<Vo2Estimate>,
    val years: List<Vo2Year>,
    val change: Vo2YearsChange?,
    val hasEarlier: Boolean,
)

/** The mean steps of the last full days with data. */
@Immutable
data class StepsHero(val steps: DailyAverage) : MeHero

/**
 * The [mean] of a daily value over the days that have one, and the [values] themselves for a small
 * chart: one per day of [range], null where the day has none.
 */
@Immutable
data class DailyAverage(val mean: Double, val range: DateRange, val values: List<Double?>) {
    /** How many days have a value. */
    val count: Int = values.count { it != null }

    /** The first and the last day with a value. */
    val first: Pair<LocalDate, Double> get() = checkNotNull(known().firstOrNull())
    val last: Pair<LocalDate, Double> get() = checkNotNull(known().lastOrNull())

    private fun known() = range.days().zip(values).mapNotNull { (day, v) -> v?.let { day to it } }
}

/** [done] of the [needed] days or nights. */
data class Progress(val done: Int, val needed: Int)

/**
 * What the watch still has to learn (docs/ux-me.md section 7). A row goes when its item is there,
 * and the card once the person's usual and the HRV status are.
 *
 * @property usual days towards "higher or lower than your usual".
 * @property hrvStatus nights towards Garmin's HRV status.
 * @property vo2Max there is no estimate yet.
 * @property fitnessAge there is no fitness age yet.
 */
@Immutable
data class Learning(
    val usual: Progress?,
    val hrvStatus: Progress?,
    val vo2Max: Boolean,
    val fitnessAge: Boolean,
)

object MeModelBuilder {
    /** Days of the averages and their small charts: the usual (docs/health.md section 2). */
    const val DAYS = TrendMath.BASELINE_DAYS

    /** Full days of the steps in the first weeks. */
    const val STEP_DAYS = 14

    /**
     * The nights the bar of the HRV status counts to: the three weeks of sleep data Garmin names
     * (docs/health.md §2.5). The row goes with the first status, however many nights there are.
     */
    const val HRV_STATUS_NIGHTS = 21

    /** So many nights without one HRV value: the watch does not measure it. */
    const val HRV_PROOF_NIGHTS = 3

    /** Days without data that must lie before the first one for it to be the first ever. */
    const val EMPTY_DAYS_BEFORE_START = 7L

    /** Estimates over fewer days than this are a number and a date, not a course over time. */
    const val CHART_FROM_DAYS = Vo2Trend.HALF_DAYS

    /** The cards from [parts]; without [showWeight] the weight is hidden. */
    fun build(parts: MeParts, showWeight: Boolean): MeModel {
        val vo2 = parts.vo2?.valueOrNull
        val hero = hero(parts)
        val fitnessAge = fitnessAge(parts)
        val withSleep = hero !is Section.Loading && fitnessAge !is Section.Loading &&
            (hero.valueOrNull !is Vo2Hero || fitnessAge is Section.Hidden)
        val changes = MeChangesBuilder(parts)
        return MeModel(
            since = since(parts),
            hero = hero,
            fitnessAge = fitnessAge,
            restingHr = average(parts.days, restingHrDays(parts), fullDays(parts.today, DAYS)),
            sleep = if (withSleep) sleep(parts) else Section.Hidden,
            changes = changes.changes((hero.valueOrNull as? Vo2Hero)?.recent),
            belowReference = changes.belowReference(),
            ownMonths = OwnMonthsBuilder.build(parts),
            learning = learning(parts, hasVo2 = vo2?.hasEstimate, fitnessAge),
            weight = if (showWeight) weight(parts) else Section.Hidden,
            pastSports = parts.pastSports,
        )
    }

    /** The [count] days before [today]: today is not over, and would pull an average down. */
    private fun fullDays(today: LocalDate, count: Int): DateRange =
        DateRange.lastDays(today.minusDays(1), count)

    // ------------------------------------------------------------------ hero

    private fun hero(parts: MeParts): Section<MeHero> = when (val part = parts.vo2) {
        null -> Section.Loading
        is Part.Failed -> Section.Failed(part.error)
        is Part.Loaded -> vo2(part.value, parts.today)?.let { Section.Shown(it) } ?: steps(parts)
    }

    /**
     * VO2max from what was [read], in the sport that is current, running before cycling; the two
     * are never mixed. Null without an estimate in the last [Vo2Trend.CURRENT_DAYS] days.
     */
    internal fun vo2(read: Vo2Read, today: LocalDate): Vo2Hero? {
        val bySport = Vo2Sport.entries.associateWith { FitnessMath.vo2Estimates(read.days, it) }
        val days = bySport.mapValues { (_, estimates) -> estimates.map { it.date } }
        if (Vo2Trend.currentSports(days, today).isEmpty()) return null
        val sport = Vo2Trend.shownSport(days, today, choice = null, allYears = false)
        val estimates = bySport.getValue(sport).filter { !it.date.isAfter(today) }
        val latest = estimates.lastOrNull() ?: return null
        val stale = FitnessMath.isStale(latest.date, today)
        return Vo2Hero(
            latest = latest,
            stale = stale,
            recent = if (stale) null else Vo2Trend.recentChange(estimates, today),
            history = history(estimates, read, today),
        )
    }

    private fun history(estimates: List<Vo2Estimate>, read: Vo2Read, today: LocalDate): Vo2Years? {
        val first = estimates.first().date
        val window = DateRange(first, today)
        if (window.dayCount <= CHART_FROM_DAYS) return null
        val years = Vo2Trend.yearMedians(estimates, read.readFrom, today)
        return Vo2Years(
            window = window,
            estimates = estimates,
            years = years,
            change = Vo2Trend.yearsChange(years),
            hasEarlier = !read.isFirstEver(first) && read.readFrom.isAfter(Vo2Blocks.OLDEST),
        )
    }

    private fun steps(parts: MeParts): Section<StepsHero> {
        val byDay = WornDays.of(parts.days?.valueOrNull.orEmpty())
            .byDay({ it.calendarDate }) { it.movement?.steps?.value }
        val section = average(parts.days, byDay, fullDays(parts.today, STEP_DAYS))
        return when (section) {
            is Section.Shown -> Section.Shown(StepsHero(section.value))
            is Section.Failed -> section
            Section.Hidden -> Section.Hidden
            Section.Loading -> Section.Loading
        }
    }

    // ------------------------------------------------------------------ tiles

    private fun fitnessAge(parts: MeParts): Section<FitnessAgeTile> =
        when (val part = parts.fitnessAge) {
            null -> Section.Loading

            is Part.Failed -> Section.Failed(part.error)

            is Part.Loaded -> {
                val (age, date) = part.value
                FitnessMath.fitnessAgeTile(age, from = date.takeIf { it.isBefore(parts.today) })
                    ?.let { Section.Shown(it) } ?: Section.Hidden
            }
        }

    private fun restingHrDays(parts: MeParts): Map<LocalDate, Double> =
        parts.days?.valueOrNull.orEmpty()
            .byDay({ it.calendarDate }, ::restingHrOf)

    /** The nights up to the last one, which is over: today's counts. */
    private fun sleep(parts: MeParts): Section<DailyAverage> {
        val byDay = parts.nights?.valueOrNull.orEmpty()
            .byDay({ it.calendarDate }) { it.sleepTimeSeconds?.takeIf { s -> s > 0 }?.toDouble() }
        return average(parts.nights, byDay, DateRange.lastDays(parts.today, DAYS))
    }

    private fun average(
        part: Part<*>?,
        byDay: Map<LocalDate, Double>,
        range: DateRange,
    ): Section<DailyAverage> {
        val values = range.days().map { byDay[it] }
        val mean = TrendMath.mean(values)
        return when {
            part == null -> Section.Loading
            part is Part.Failed -> Section.Failed(part.error)
            mean == null -> Section.Hidden
            else -> Section.Shown(DailyAverage(mean, range, values))
        }
    }

    private fun <T> List<T>.byDay(
        date: (T) -> String?,
        value: (T) -> Double?,
    ): Map<LocalDate, Double> = mapNotNull { item ->
        val day = TrendMath.parseDate(date(item)) ?: return@mapNotNull null
        value(item)?.let { day to it }
    }.toMap()

    // ------------------------------------------------------------------ learning, weight, since

    /**
     * What is still missing, known only from parts that have loaded: a part that is pending or
     * failed has no row. The card is there while the person's usual or the HRV status is missing. A
     * watch without HRV has nights but not one value: after [HRV_PROOF_NIGHTS] of them it gets no
     * row, which could never go.
     */
    private fun learning(
        parts: MeParts,
        hasVo2: Boolean?,
        fitnessAge: Section<FitnessAgeTile>,
    ): Learning? {
        val restingHr = restingHrDays(parts)
        val usualDays = fullDays(parts.today, DAYS).days().count { it in restingHr }
        val usual = Progress(usualDays, TrendMath.BASELINE_MIN_VALID_DAYS)
            .takeIf { parts.days is Part.Loaded && it.done < it.needed }
        val hrv = parts.hrv?.valueOrNull
        val measured = hrv.orEmpty().count { (it.lastNightAvg ?: 0) > 0 }
        val nights = parts.nights?.valueOrNull?.count { (it.sleepTimeSeconds ?: 0) > 0 }
        val canMeasure = measured > 0 || (nights != null && nights < HRV_PROOF_NIGHTS)
        val hrvStatus = Progress(minOf(measured, HRV_STATUS_NIGHTS), HRV_STATUS_NIGHTS)
            .takeIf { hrv != null && canMeasure && hrv.none { it.hasStatus } }
        if (usual == null && hrvStatus == null) return null
        return Learning(
            usual = usual,
            hrvStatus = hrvStatus,
            vo2Max = hasVo2 == false,
            fitnessAge = fitnessAge is Section.Hidden,
        )
    }

    private fun weight(parts: MeParts): Section<WeightModel> = when (val part = parts.weighIn) {
        null -> Section.Loading

        is Part.Failed -> Section.Failed(part.error)

        is Part.Loaded -> weight(part.value, parts.today)?.let { Section.Shown(it) }
            ?: Section.Hidden
    }

    /** The row of [weighIn] on [today]; null without a real one. */
    internal fun weight(weighIn: WeightEntry?, today: LocalDate): WeightModel? {
        val day = weighIn?.localDate ?: return null
        val kg = weighIn.weightKg ?: return null
        return WeightModel(
            kg = kg,
            bodyFatPercent = weighIn.bodyFat?.takeIf { it > 0 },
            date = day,
            outOfDate = WeighInAge.isOutOfDate(day, today),
        )
    }

    /**
     * The first day with data: the earliest activity, VO2max estimate or day of the last weeks. Null
     * unless it is known, as the earliest day on the phone would pass for the first of all, and
     * Garmin is not asked for it: the activity index must have been read to its end, and where the
     * first day lies within the last weeks, days without data must have been seen before it. A
     * first estimate proves nothing: there can be days without any before it.
     */
    internal fun since(parts: MeParts): LocalDate? {
        val index = parts.activities?.takeIf { it.complete }
        if (index == null || parts.vo2 == null) return null
        val days = parts.days?.valueOrNull
        val worn = days.orEmpty().filter { it.hasWellnessData }
            .mapNotNull { TrendMath.parseDate(it.calendarDate) }.minOrNull()
        val first = listOfNotNull(
            index.entries.mapNotNull { it.localDate }.minOrNull(),
            parts.vo2.valueOrNull?.firstEstimate,
            worn,
        ).minOrNull() ?: return null
        val readFrom = ScreenRequests.dayContext(parts.today).start
        val known = first.isBefore(readFrom) ||
            (days != null && !first.isBefore(readFrom.plusDays(EMPTY_DAYS_BEFORE_START)))
        return first.takeIf { known }
    }
}
