// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.me

import io.github.saltboard.core.metric.ChangeRow
import io.github.saltboard.core.metric.DetailMetric
import io.github.saltboard.core.metric.DetailRange
import io.github.saltboard.core.metric.FitnessMath
import io.github.saltboard.core.metric.HrvStatusShare
import io.github.saltboard.core.metric.MetricChange
import io.github.saltboard.core.ui.Section
import io.github.saltboard.data.error.GarminException
import io.github.saltboard.data.model.DailySleep
import io.github.saltboard.data.model.DailySummaryV2
import io.github.saltboard.data.model.HrvSummary
import io.github.saltboard.data.repository.Part
import io.github.saltboard.data.repository.ScreenRequests
import io.github.saltboard.feature.me.MeFixtures.activeDay
import io.github.saltboard.feature.me.MeFixtures.daysUpTo
import io.github.saltboard.feature.me.MeFixtures.drawerDay
import io.github.saltboard.feature.me.MeFixtures.hrv
import io.github.saltboard.feature.me.MeFixtures.night
import io.github.saltboard.feature.me.MeFixtures.run
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The rules of "Over the last months" and "Below the reference" (docs/health.md section 2.4) on
 * synthetic accounts. Today is a Monday, so the full weeks end yesterday, unless a test says so.
 */
class MeChangesTest {
    private val monday = LocalDate.parse("2026-12-21")

    /**
     * The parts of an account on [today], each day by how many days ago it was; the last weeks are
     * those less than five weeks back.
     */
    private fun parts(
        today: LocalDate = monday,
        accountDays: Long = 200,
        hrv: (Long) -> HrvSummary? = { hrv(today.minusDays(it)) },
        night: (Long) -> DailySleep? = { night(today.minusDays(it)) },
        day: (Long) -> DailySummaryV2? = { activeDay(today.minusDays(it)) },
    ): MeParts {
        val context = ScreenRequests.dayContext(today)
        val before = ScreenRequests.comparedBefore(today)
        fun <T> List<LocalDate>.read(value: (Long) -> T?): Part<List<T>> = Part.Loaded(
            map { ChronoUnit.DAYS.between(it, today) }.filter { it <= accountDays }
                .mapNotNull(value),
        )
        return MeParts(
            today = today,
            days = context.days().read(day),
            nights = context.days().read(night),
            hrv = context.days().read(hrv),
            vo2 = Part.Loaded(Vo2Read(emptyList(), today.minusDays(200))),
            fitnessAge = Part.Loaded(DatedAge(MeFixtures.AGE, today)),
            daysBefore = before.days().read(day),
            nightsBefore = before.days().read(night),
        )
    }

    private fun MeParts.model() = MeModelBuilder.build(this, showWeight = false)

    private fun MeParts.changes(): MeChanges = checkNotNull(model().changes.valueOrNull)

    private fun MeChanges.group(metric: DetailMetric): ChangeGroup? =
        groups.entries.firstOrNull { (_, rows) -> rows.any { it.metric == metric } }?.key

    private fun MeChanges.row(metric: DetailMetric): ChangeRow =
        groups.values.flatten().single { it.metric == metric }

    // ------------------------------------------------------------------ groups

    @Test
    fun aLevelAccountIsSteady() {
        val changes = parts().changes()
        val metrics =
            listOf(
                DetailMetric.Intensity,
                DetailMetric.Steps,
                DetailMetric.Sleep,
                DetailMetric.HeartRate,
            )
        assertEquals(setOf(ChangeGroup.Steady), changes.groups.keys)
        assertEquals(metrics, changes.groups.getValue(ChangeGroup.Steady).map { it.metric })
        assertFalse(changes.partial)
    }

    /** Whichever way they go: what is better for them depends on the person. */
    @Test
    fun stepsSleepAndRestingHeartRateAreNeverImproving() {
        listOf(1, -1).forEach { way ->
            val changes = parts(
                night = { night(monday.minusDays(it), 27_000 + if (it < 28) way * 1_800 else 0) },
                day = {
                    val more = if (it < 29) way * 1_200 else 0
                    val day = activeDay(monday.minusDays(it), 6_000 + more)
                    day.copy(
                        heartRate = day.heartRate!!.copy(
                            restingValue = 50 + if (it < 29) way * 4 else 0,
                        ),
                    )
                },
            ).changes()
            val expected = if (way > 0) ChangeGroup.Higher else ChangeGroup.Lower
            listOf(DetailMetric.Steps, DetailMetric.Sleep, DetailMetric.HeartRate).forEach {
                assertEquals("$it", expected, changes.group(it))
            }
            assertEquals(way * 20.0, changes.row(DetailMetric.Steps).change.delta, 1e-9)
            assertEquals(way * 1_800.0, changes.row(DetailMetric.Sleep).change.delta, 1e-9)
        }
    }

    /** Exactly at the threshold of docs/health.md counts, one less does not. */
    @Test
    fun everyMetricHasItsThreshold() {
        fun sleep(minutes: Int) = parts(
            night = { night(monday.minusDays(it), 27_000 + if (it < 28) minutes * 60 else 0) },
        ).changes().group(DetailMetric.Sleep)
        assertEquals(ChangeGroup.Steady, sleep(19))
        assertEquals(ChangeGroup.Higher, sleep(20))

        fun steps(recent: Int) = parts(
            day = { activeDay(monday.minusDays(it), if (it < 29) recent else 10_000) },
        ).changes().group(DetailMetric.Steps)
        assertEquals(ChangeGroup.Steady, steps(10_999))
        assertEquals(ChangeGroup.Higher, steps(11_000))
        assertEquals(ChangeGroup.Lower, steps(9_000))

        fun restingHr(recent: Int) = parts(
            day = {
                activeDay(monday.minusDays(it)).copy(
                    heartRate = MeFixtures.day(monday, restingHr = if (it < 29) recent else 50)
                        .heartRate,
                )
            },
        ).changes().group(DetailMetric.HeartRate)
        assertEquals(ChangeGroup.Steady, restingHr(52))
        assertEquals(ChangeGroup.Higher, restingHr(53))
    }

    @Test
    fun intensityImprovesOnlyFromUnderTheReference() {
        fun group(before: Int, recent: (Long) -> Int) = parts(
            day = {
                activeDay(
                    monday.minusDays(it),
                    intensity = if (it <= 28) recent(it) else before,
                )
            },
        ).changes().group(DetailMetric.Intensity)
        // 105 to 140 minutes a week.
        assertEquals(ChangeGroup.Improving, group(15) { 20 })
        // 210 to 280: more than the reference already, so more is only more.
        assertEquals(ChangeGroup.Higher, group(30) { 40 })
        assertEquals(ChangeGroup.Lower, group(30) { 20 })
        // One strong week, then as before.
        assertEquals(ChangeGroup.Higher, group(15) { if (it <= 7) 60 else 15 })
    }

    // ------------------------------------------------------------------ VO2max and fitness age

    /** The strong card and the row say the same, from the same function. */
    @Test
    fun vo2MaxIsTheChangeOfTheStrongCard() {
        val estimates = daysUpTo(monday.minusDays(90), 90).map { run(it, 46.2) } +
            daysUpTo(monday, 90).map { run(it, 47.4) }
        val model = parts()
            .copy(vo2 = Part.Loaded(Vo2Read(estimates, monday.minusDays(200)))).model()
        val hero = (model.hero.valueOrNull as Vo2Hero).recent!!
        val changes = model.changes.valueOrNull!!
        val row = changes.row(DetailMetric.Vo2Max)
        assertEquals(ChangeGroup.Improving, changes.group(DetailMetric.Vo2Max))
        assertEquals(hero.recent, row.recent, 0.0)
        assertEquals(hero.before, row.before, 0.0)
        assertEquals(hero.change, row.change)
        assertEquals(DetailRange.D90, row.range)
        // Without a change on the card there is no row either.
        assertNull(parts().changes().group(DetailMetric.Vo2Max))
    }

    private fun ages(recent: Double, before: Double, count: Int = 7) =
        FitnessMath.comparedSampleDates(monday).take(count).associateWith {
            if (it.isAfter(monday.minusDays(90))) recent else before
        }

    @Test
    fun aLowerFitnessAgeIsAnImprovement() {
        fun changes(ages: Map<LocalDate, Double>) = parts().copy(pastAges = ages).changes()
        val younger = changes(ages(34.6, 35.6))
        assertEquals(ChangeGroup.Improving, younger.group(DetailMetric.FitnessAge))
        assertEquals(-1.0, younger.row(DetailMetric.FitnessAge).change.delta, 1e-9)
        assertEquals(
            ChangeGroup.Higher,
            changes(ages(36.0, 34.6)).group(DetailMetric.FitnessAge),
        )
        assertEquals(
            ChangeGroup.Steady,
            changes(ages(35.0, 35.9)).group(DetailMetric.FitnessAge),
        )
        // Two values of the time before are too few.
        val recent = ages(34.6, 35.6).keys.count { it.isAfter(monday.minusDays(90)) }
        assertNull(changes(ages(34.6, 35.6, recent + 2)).group(DetailMetric.FitnessAge))
    }

    /**
     * Enough values in both halves on every day, from fixed days: one new request in four weeks.
     */
    @Test
    fun theComparedFitnessAgesAreFewAndFixed() {
        val days = (0L..400L).map { monday.plusDays(it) }
        days.forEach { today ->
            val dates = FitnessMath.comparedSampleDates(today)
            val (recent, before) = dates.partition { it.isAfter(today.minusDays(90)) }
            assertTrue("$today: $dates", recent.size in 3..4 && before.size in 3..4)
        }
        days.zipWithNext().forEach { (yesterday, today) ->
            val new = FitnessMath.comparedSampleDates(today) -
                FitnessMath.comparedSampleDates(yesterday).toSet()
            assertTrue("$today: $new", new.isEmpty() || new == listOf(yesterday))
        }
        val all = days.flatMap(FitnessMath::comparedSampleDates).distinct().sorted()
        all.zipWithNext().forEach { (a, b) -> assertEquals(28, ChronoUnit.DAYS.between(a, b)) }
    }

    // ------------------------------------------------------------------ days that count

    /** Today is not over: a few steps in the morning are no fall. */
    @Test
    fun todayDoesNotCount() {
        val changes = parts(
            day = { activeDay(monday.minusDays(it), if (it == 0L) 0 else 8_000) },
        ).changes()
        assertEquals(8_000.0, changes.row(DetailMetric.Steps).recent, 0.0)
        assertEquals(ChangeGroup.Steady, changes.group(DetailMetric.Steps))
    }

    /** Ten days in a drawer change neither the steps nor the minutes. */
    @Test
    fun aWatchInADrawerIsNoQuietTime() {
        val changes = parts(
            night = { n -> night(monday.minusDays(n)).takeIf { n !in 5L..11L } },
            day = {
                val date = monday.minusDays(it)
                if (it in 5L..11L) drawerDay(date) else activeDay(date)
            },
        ).changes()
        assertEquals(6_000.0, changes.row(DetailMetric.Steps).recent, 0.0)
        assertEquals(140.0, changes.row(DetailMetric.Intensity).recent, 0.0)
        assertEquals(setOf(ChangeGroup.Steady), changes.groups.keys)
    }

    /** Each side needs its days; a row without them is not there. */
    @Test
    fun tooFewDaysOnEitherSideGiveNoRow() {
        fun metrics(day: (Long) -> Boolean) = parts(
            night = { n -> night(monday.minusDays(n)).takeIf { day(n) } },
            day = { n -> activeDay(monday.minusDays(n)).takeIf { day(n) } },
        ).changes().groups.values.flatten().map { it.metric }
        val daily = listOf(DetailMetric.Steps, DetailMetric.Sleep, DetailMetric.HeartRate)
        // 14 of the last 28 days are enough for the days, not for the weeks.
        assertEquals(daily, metrics { it > 28 || it in 1L..14L })
        // 45 of the 90 days before, not 44; the weeks before need 56 days.
        assertEquals(daily, metrics { it <= 28 + 45 })
        assertEquals(emptyList<DetailMetric>(), metrics { it <= 27 + 44 })
    }

    /** A Thursday: the running week does not count, and the year may change in between. */
    @Test
    fun theWeeksAreFullOnesAlsoOverNewYear() {
        val thursday = LocalDate.parse("2027-01-07")
        val changes = parts(
            today = thursday,
            day = {
                val date = thursday.minusDays(it)
                val running = !date.isBefore(LocalDate.parse("2027-01-04"))
                activeDay(date, intensity = if (running) 0 else 20)
            },
        ).changes()
        assertEquals(140.0, changes.row(DetailMetric.Intensity).recent, 0.0)
        assertEquals(140.0, changes.row(DetailMetric.Intensity).before, 0.0)
    }

    // ------------------------------------------------------------------ HRV

    @Test
    fun hrvSaysHowOftenGarminCalledItBalanced() {
        fun share(day: (Long) -> String?) = parts(
            hrv = { n -> day(n)?.let { hrv(monday.minusDays(n), it) } },
        ).changes().hrv
        assertEquals(
            HrvStatusShare("BALANCED", 23, 28),
            share { if (it < 5) "UNBALANCED" else "BALANCED" },
        )
        // A night without the watch is no unbalanced one.
        assertEquals(HrvStatusShare("BALANCED", 20, 20), share { if (it < 8) null else "BALANCED" })
        assertEquals(HrvStatusShare("BALANCED", 0, 28), share { "LOW" })
        assertNull("14 days", share { if (it < 14) "BALANCED" else "NONE" })
    }

    // ------------------------------------------------------------------ waiting and failing

    @Test
    fun theCardWaitsForThePastAndKeepsWhatLoaded() {
        val whole = parts()
        val waiting = whole.copy(daysBefore = null).model()
        assertEquals(Section.Loading, waiting.changes)
        assertEquals(emptyList<BelowReference>(), waiting.belowReference)

        val error = GarminException.RateLimited(60)
        val nights = whole.copy(nightsBefore = Part.Failed(error)).changes()
        assertTrue(nights.partial)
        assertNull(nights.group(DetailMetric.Sleep))
        assertEquals(ChangeGroup.Steady, nights.group(DetailMetric.Steps))

        val nothing = whole.copy(
            hrv = Part.Loaded(emptyList()),
            daysBefore = Part.Failed(error),
            nightsBefore = Part.Failed(error),
        ).model()
        assertEquals(Section.Failed(error), nothing.changes)
        assertTrue("the rest of the page stays", nothing.restingHr is Section.Shown)
    }

    /** The first weeks have nothing to compare with, so nothing is waited for. */
    @Test
    fun aNewAccountHasNoCard() {
        val model = parts(accountDays = 9, hrv = { null })
            .copy(daysBefore = null, nightsBefore = null).model()
        assertEquals(Section.Hidden, model.changes)
        assertEquals(Section.Hidden, model.ownMonths)
        assertEquals(emptyList<BelowReference>(), model.belowReference)
    }

    // ------------------------------------------------------------------ references

    @Test
    fun onlyWhatIsBelowItsReferenceIsNamed() {
        fun below(minutes: Int, night: Int) = parts(
            night = { night(monday.minusDays(it), night) },
            day = { activeDay(monday.minusDays(it), intensity = minutes) },
        ).model().belowReference
        assertEquals(
            listOf(
                BelowReference(DetailMetric.Intensity, 147.0),
                BelowReference(DetailMetric.Sleep, 6 * 3_600 + 59 * 60.0),
            ),
            below(21, 7 * 3_600 - 60),
        )
        // Exactly at the reference is not below it; nor is 6 h 59 min 40 s, shown as 7 h.
        assertEquals(emptyList<BelowReference>(), below(22, 7 * 3_600))
        assertEquals(emptyList<BelowReference>(), below(22, 7 * 3_600 - 20))
    }

    @Test
    fun theReferencesAreForAdultsAndNeedEnoughDays() {
        val few = parts(
            night = { n -> night(monday.minusDays(n), 20_000).takeIf { n < 13 } },
            day = { n -> activeDay(monday.minusDays(n), intensity = 1).takeIf { n < 20 } },
        )
        assertEquals(emptyList<BelowReference>(), few.model().belowReference)
        val low = parts(night = { night(monday.minusDays(it), 20_000) })
        fun rows(age: Part<DatedAge>?) = low.copy(fitnessAge = age).model().belowReference.size
        assertEquals(2, rows(Part.Loaded(DatedAge(MeFixtures.AGE, monday, actualAge = 18))))
        assertEquals("Garmin gives no age", 2, rows(Part.Loaded(DatedAge(null, monday))))
        assertEquals(0, rows(Part.Loaded(DatedAge(MeFixtures.AGE, monday, actualAge = 17))))
        assertEquals("no fitness age", 0, rows(Part.Loaded(DatedAge(null, monday, actualAge = 17))))
        assertEquals("the age is not read", 0, rows(null))
        assertEquals(0, rows(Part.Failed(GarminException.RateLimited(60))))
    }

    /** One metric is never praised and found too low at once. */
    @Test
    fun improvingMinutesAreNotBelowTheReference() {
        fun model(recent: Int, before: Int) = parts(
            day = { activeDay(monday.minusDays(it), intensity = if (it <= 28) recent else before) },
        ).model()
        val better = model(recent = 18, before = 12)
        assertEquals(
            ChangeGroup.Improving,
            better.changes.valueOrNull!!.group(DetailMetric.Intensity),
        )
        assertEquals(emptyList<BelowReference>(), better.belowReference)
        assertEquals(1, model(recent = 12, before = 18).belowReference.size)
        assertEquals(1, model(recent = 18, before = 18).belowReference.size)
    }

    /** The steps decide on a watch without a heart rate: such an account is not new for ever. */
    @Test
    fun aWatchWithoutAHeartRateIsCompared() {
        val changes = parts(
            day = { activeDay(monday.minusDays(it)).copy(heartRate = null) },
        ).changes()
        assertEquals(ChangeGroup.Steady, changes.group(DetailMetric.Steps))
        assertNull(changes.group(DetailMetric.HeartRate))
    }

    /** The row, the tile and the usual of the detail are one number. */
    @Test
    fun theRestingHeartRateIsTheOneOfTheTile() {
        val model = parts(
            day = {
                val hr = 48 + (it % 5).toInt()
                MeFixtures.day(monday.minusDays(it), restingHr = hr)
            },
        ).model()
        val tile = model.restingHr.valueOrNull!!.mean
        val row = model.changes.valueOrNull!!.row(DetailMetric.HeartRate)
        assertEquals(MetricChange.whole(tile), row.recent, 0.0)
    }
}
