// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.snapshot

import io.github.saltboard.core.metric.Vo2Step
import io.github.saltboard.core.time.DateRange
import io.github.saltboard.core.time.SnapshotWindow
import io.github.saltboard.data.model.DailySleep
import io.github.saltboard.data.model.DailySummaryV2
import io.github.saltboard.data.model.FitnessAge
import io.github.saltboard.data.model.HeartRateV2
import io.github.saltboard.data.model.HrvBaseline
import io.github.saltboard.data.model.HrvSummary
import io.github.saltboard.data.model.MaxMetDay
import io.github.saltboard.data.model.MaxMetValue
import io.github.saltboard.data.model.WeightEntry
import io.github.saltboard.data.model.WeightHistory
import io.github.saltboard.data.network.GarminException
import io.github.saltboard.data.repository.Part
import io.github.saltboard.data.repository.SnapshotData
import io.github.saltboard.data.repository.SnapshotFitness
import io.github.saltboard.data.repository.SnapshotHistory
import io.github.saltboard.data.repository.SnapshotRecovery
import io.github.saltboard.data.repository.SnapshotWeight
import io.github.saltboard.data.repository.WeighInLookup
import java.io.IOException
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneOffset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Snapshot rules (ux-snapshot-tab.md §1 S2) on synthetic series. */
class SnapshotAggregationTest {
    private val today = LocalDate.parse("2026-12-06")
    private val eps = 1e-9

    private fun d(text: String) = LocalDate.parse(text)

    private fun rhrDays(values: Map<LocalDate, Int>) = values.map { (day, bpm) ->
        DailySummaryV2(calendarDate = day.toString(), heartRate = HeartRateV2(restingValue = bpm))
    }

    /** A 7-hour night that ends on [day]. */
    private fun sleepNight(day: LocalDate) =
        DailySleep(calendarDate = day.toString(), sleepTimeSeconds = 7 * 3600)

    /** Local wall-clock time as Garmin writes it: epoch millis read as UTC. */
    private fun local(time: LocalDateTime) = time.toInstant(ZoneOffset.UTC).toEpochMilli()

    // ------------------------------------------------------------ shared rules

    @Test
    fun stableDataStaysTheSameAndNeverFlipsOver30Days() {
        // 49/51 alternating around 50: well inside ±3 bpm whatever the day.
        val start = today.minusDays(400)
        val values = (0..400).associate {
            start.plusDays(it.toLong()) to if (it % 2 == 0) 49 else 51
        }
        for (window in SnapshotWindow.entries) {
            for (back in 0 until 30) {
                val day = today.minusDays(back.toLong())
                val tile = SnapshotAggregation.restingHr(window, rhrDays(values), day)!!
                assertEquals("$window $day", DirectionKind.SAME, tile.direction!!.kind)
                assertNull(tile.direction!!.since)
            }
        }
    }

    @Test
    fun stepChangeGivesADirectionAndItsSinceDate() {
        // Resting HR ends yesterday; from `step` on it is 56 instead of 50.
        val end = today.minusDays(1)
        val step = end.minusDays(20)
        val values = (0..200).associate {
            val day = end.minusDays(it.toLong())
            day to if (day.isBefore(step)) 50 else 56
        }
        val tile = SnapshotAggregation.restingHr(SnapshotWindow.MONTHS, rhrDays(values), today)!!
        val direction = tile.direction!!
        assertEquals(DirectionKind.UP, direction.kind)
        // Recent 30 days: 9 × 50 + 21 × 56.
        assertEquals((9 * 50 + 21 * 56) / 30.0 - 50.0, direction.delta, eps)
        // The 7-day mean reaches 53 (50 + 3) with 4 of 7 days at 56.
        assertEquals(step.plusDays(3), direction.since)
    }

    @Test
    fun sinceResetsWhenTheWeekIsBackInTheBand() {
        val end = today.minusDays(1)
        val values = (0..200).associate {
            val day = end.minusDays(it.toLong())
            // Raised for days 30..10 before the end, back to 50 for the last 9 days.
            day to if (it in 10..30) 58 else 50
        }.mapValues { it.value.toDouble() }
        val stats = SnapshotAggregation.windowStats(values, SnapshotWindow.MONTHS, end, 3.0)
        assertEquals(DirectionKind.UP, stats.direction!!.kind)
        assertNull(stats.direction!!.since)
    }

    @Test
    fun exactlyAtTheThresholdCountsAsAChange() {
        val end = today
        fun series(recent: Double) = (0..119).associate {
            val day = end.minusDays(it.toLong())
            day to if (it < 30) recent else 7 * 3600.0
        }
        val atThreshold = SnapshotAggregation.windowStats(
            series(7 * 3600.0 + 20 * 60),
            SnapshotWindow.MONTHS,
            end,
            SnapshotAggregation.SLEEP_THRESHOLD_SECONDS,
        )
        assertEquals(DirectionKind.UP, atThreshold.direction!!.kind)
        val below = SnapshotAggregation.windowStats(
            series(7 * 3600.0 + 19 * 60),
            SnapshotWindow.MONTHS,
            end,
            SnapshotAggregation.SLEEP_THRESHOLD_SECONDS,
        )
        assertEquals(DirectionKind.SAME, below.direction!!.kind)
        assertEquals(DirectionKind.DOWN, SnapshotAggregation.kindOf(-3.0, 3.0))
    }

    @Test
    fun validityPerWindow() {
        val window = SnapshotWindow.WEEKS
        val recent = window.recent(today).days()
        val baseline = window.baseline(today).days()
        // Baseline 13 of 28 days: building, with the baseline's count.
        val building = (recent + baseline.take(13)).associateWith { 50.0 }
        val stats = SnapshotAggregation.windowStats(building, window, today, 3.0)
        assertEquals(Validity(13, 14, ValidityState.BUILDING), stats.validity)
        assertNull(stats.direction)
        assertEquals(50.0, stats.recentMean!!, eps)
        // 14 of 28: counts.
        val ok = (recent + baseline.take(14)).associateWith { 50.0 }
        val okStats = SnapshotAggregation.windowStats(ok, window, today, 3.0)
        assertEquals(ValidityState.OK, okStats.validity.state)
        // Recent 3 of 7: too few, no hero number.
        val tooFew = (recent.take(3) + baseline).associateWith { 50.0 }
        val few = SnapshotAggregation.windowStats(tooFew, window, today, 3.0)
        assertEquals(ValidityState.TOO_FEW, few.validity.state)
        assertNull(few.recentMean)
        // Months: 15 of 30 and 45 of 90.
        val months = SnapshotWindow.MONTHS
        val m = (months.recent(today).days().take(15) + months.baseline(today).days().take(45))
            .associateWith { 50.0 }
        val monthStats = SnapshotAggregation.windowStats(m, months, today, 3.0)
        assertEquals(ValidityState.OK, monthStats.validity.state)
    }

    @Test
    fun hotSeasonNoteOnlyWhenTheWindowsDifferByHalf() {
        val months = SnapshotWindow.MONTHS
        // 15 Oct: recent 16 Sep–15 Oct is half hot, the baseline (18 Jun–15 Sep) all hot.
        assertTrue(SnapshotAggregation.hotSeason(months, d("2026-10-15")))
        // 30 Apr: neither window has a hot day.
        assertFalse(SnapshotAggregation.hotSeason(months, d("2026-04-30")))
        assertFalse(SnapshotAggregation.hotSeason(SnapshotWindow.WEEKS, d("2026-04-30")))
        // 31 May: recent all hot, baseline almost none.
        assertTrue(SnapshotAggregation.hotSeason(months, d("2026-05-31")))
        // Mid-July: both windows hot.
        assertFalse(SnapshotAggregation.hotSeason(months, d("2026-07-15")))
    }

    @Test
    fun chartHasOnePointPerBucketAndTheCurrentOneIsPartial() {
        val values = (0..400).associate { today.minusDays(it.toLong()) to 10.0 }
        val months = SnapshotAggregation.chart(values, SnapshotWindow.MONTHS, today)
        assertEquals(12, months.size)
        assertEquals(d("2026-01-01"), months.first().date)
        assertTrue(months.last().partial)
        assertFalse(months.first().partial)
        val weeks = SnapshotAggregation.chart(values, SnapshotWindow.WEEKS, today)
        assertEquals(12, weeks.size)
        assertEquals(DateRange.isoWeek(today).start, weeks.last().date)
        // Missing days are left out, not zero.
        val sparse = mapOf(today to 8.0, today.minusDays(40) to 6.0)
        val sparseChart = SnapshotAggregation.chart(sparse, SnapshotWindow.MONTHS, today)
        assertEquals(listOf(6.0, 8.0), sparseChart.map { it.value })
    }

    // ------------------------------------------------------------ sleep

    @Test
    fun sleepTimingMedianAcrossMidnight() {
        val starts = listOf("23:30", "00:10", "23:50", "00:30", "23:40").map { LocalTime.parse(it) }
        val minutes = starts.map { it.hour * 60 + it.minute }
        assertEquals(23 * 60 + 50, SnapshotAggregation.circularMedian(minutes))
        // Late evening and early morning do not average to noon.
        assertEquals(0, SnapshotAggregation.circularMedian(listOf(23 * 60 + 50, 10)))
        assertEquals(10.0, SnapshotAggregation.circularSd(listOf(23 * 60 + 50, 10)), 1e-6)

        val nights = starts.mapIndexed { i, start ->
            val wake = today.minusDays(i.toLong())
            val bed = if (start.hour >= 12) wake.minusDays(1) else wake
            val from = LocalDateTime.of(bed, start)
            DailySleep(
                calendarDate = wake.toString(),
                sleepTimeSeconds = 7 * 3600,
                sleepStartTimestampLocal = local(from),
                sleepEndTimestampLocal = local(from.plusHours(7)),
            )
        }
        val timing = SnapshotAggregation.sleepTiming(nights, minNights = 5)!!
        assertEquals(LocalTime.parse("23:50"), timing.start)
        assertEquals(LocalTime.parse("06:50"), timing.end)
        // Midpoints spread ±20 min: SD ≈ 21.5 → 20 (5-minute steps).
        assertEquals(20, timing.variationMinutes)
        assertNull(SnapshotAggregation.sleepTiming(nights.take(4), minNights = 5))
    }

    @Test
    fun sleepCardCountsLongNightsAndComparesTheScore() {
        val nights = (0..119).map {
            val day = today.minusDays(it.toLong())
            val recent = it < 30
            DailySleep(
                calendarDate = day.toString(),
                sleepTimeSeconds = if (recent && it % 2 == 0) 7 * 3600 + 1800 else 6 * 3600 + 1800,
                sleepScores = null,
            )
        }
        val card = SnapshotAggregation.sleep(SnapshotWindow.MONTHS, nights, today)!!
        assertEquals(30, card.nights)
        assertEquals(15, card.longNights)
        assertEquals(DirectionKind.UP, card.direction!!.kind)
        assertEquals(30 * 60.0, card.direction!!.delta, eps)
        assertNull(card.scoreMean)
        assertEquals(7 * 3600.0, card.chart.reference!!, eps)
    }

    // ------------------------------------------------------------ fitness

    private fun vo2(day: LocalDate, precise: Double) = MaxMetDay(
        generic = MaxMetValue(
            calendarDate = day.toString(),
            vo2MaxPreciseValue = precise,
            vo2MaxValue = Math.round(precise).toDouble(),
        ),
    )

    @Test
    fun vo2MaxLastChangeStaleAndDirection() {
        val estimates = listOf(
            vo2(d("2026-08-01"), 40.2),
            vo2(d("2026-09-01"), 40.6),
            vo2(d("2026-11-12"), 42.1),
            vo2(d("2026-11-26"), 42.3),
        )
        val tile = SnapshotAggregation.vo2Max(SnapshotWindow.MONTHS, estimates, today)!!
        assertEquals(42, tile.latest)
        assertEquals(Vo2Step(41, 42, d("2026-11-12")), tile.step)
        assertFalse(tile.stale)
        assertTrue(tile.fromRun)
        // Window start 7 Sep: 40.6 → 42.3 = +1.7, rounds to 2 ≠ the single step (+1): shown.
        assertEquals(DirectionKind.UP, tile.direction!!.kind)
        assertEquals(1.7, tile.direction!!.delta, 1e-6)

        // The latest estimate is 61 days old: "No new estimate since".
        fun single(daysAgo: Long) = SnapshotAggregation.vo2Max(
            SnapshotWindow.MONTHS,
            listOf(vo2(today.minusDays(daysAgo), 42.0)),
            today,
        )!!
        val old = single(61)
        assertTrue(old.stale)
        assertNull(old.step)
        assertEquals(today.minusDays(61), old.unchangedSince)
        assertFalse(single(60).stale)

        // Cycling only when there is no running value at all; never estimated → no tile.
        val cycling = MaxMetDay(
            cycling = MaxMetValue(calendarDate = "2026-12-01", vo2MaxPreciseValue = 50.0),
        )
        val cyclingTile =
            SnapshotAggregation.vo2Max(SnapshotWindow.MONTHS, listOf(cycling), today)!!
        assertFalse(cyclingTile.fromRun)
        assertNull(SnapshotAggregation.vo2Max(SnapshotWindow.MONTHS, emptyList(), today))
    }

    @Test
    fun vo2MaxDirectionHiddenWhenItIsTheSingleStep() {
        val estimates = listOf(vo2(d("2026-08-01"), 41.0), vo2(d("2026-11-12"), 42.0))
        val tile = SnapshotAggregation.vo2Max(SnapshotWindow.MONTHS, estimates, today)!!
        assertEquals(Vo2Step(41, 42, d("2026-11-12")), tile.step)
        assertNull(tile.direction)
    }

    @Test
    fun fitnessAgeComparesTheWindowStartDay() {
        val tile = SnapshotAggregation.fitnessAge(
            SnapshotWindow.MONTHS,
            FitnessAge(fitnessAge = 34.6, chronologicalAge = 35),
            FitnessAge(fitnessAge = 35.6),
            today,
        )!!
        assertEquals(35, tile.age)
        assertEquals(36, tile.startAge)
        assertEquals(today.minusDays(90), tile.startDate)
        assertEquals(35, tile.actualAge)
        assertNull(SnapshotAggregation.fitnessAge(SnapshotWindow.WEEKS, FitnessAge(), null, today))
    }

    // ------------------------------------------------------------ recovery

    @Test
    fun hrvStatusRunAndShare() {
        val summaries = (0..40).map {
            val day = today.minusDays(it.toLong())
            HrvSummary(
                calendarDate = day.toString(),
                weeklyAvg = 60 + it % 3,
                status = if (it <= 8) "BALANCED" else "UNBALANCED",
                baseline = HrvBaseline(balancedLow = 55, balancedUpper = 70),
            )
        }
        val tile = SnapshotAggregation.hrv(SnapshotWindow.MONTHS, summaries, today)!!
        assertEquals("BALANCED", tile.status)
        assertEquals(today.minusDays(8), tile.statusSince)
        assertEquals(9, tile.statusDays)
        assertEquals(30, tile.windowDays)
        assertEquals(55.0..70.0, tile.chart.band)

        val noStatus = SnapshotAggregation.hrv(
            SnapshotWindow.WEEKS,
            listOf(HrvSummary(calendarDate = today.toString(), weeklyAvg = 60, status = "NONE")),
            today,
        )!!
        assertNull(noStatus.status)
        assertNull(SnapshotAggregation.hrv(SnapshotWindow.WEEKS, emptyList(), today))
    }

    // ------------------------------------------------------------ weight

    private fun weighIn(day: LocalDate, kg: Double, fat: Double? = null) = WeightEntry(
        calendarDate = day.toString(),
        date = local(day.atTime(7, 0)),
        weight = kg * 1000,
        bodyFat = fat,
    )

    private fun weight(window: SnapshotWindow, history: WeightHistory) =
        SnapshotAggregation.weight(window, history, today)

    @Test
    fun weightStates() {
        val window = SnapshotWindow.MONTHS
        val recent = listOf(1L, 5L, 9L).map { today.minusDays(it) }
        val baseline = listOf(40L, 60L, 80L).map { today.minusDays(it) }
        // 2 + 3 weigh-ins: vs the previous weigh-in.
        val baselineWeighIns = baseline.map { weighIn(it, 81.0) }
        val twoThree =
            (recent.take(2).map { weighIn(it, 80.0) } + baselineWeighIns).sortedBy { it.date }
        val previousOnly = weight(window, WeightHistory(twoThree, null))
        assertEquals(WeightState.PreviousOnly(WeighIn(recent[1], 80.0)), previousOnly.state)
        assertEquals(WeighIn(recent[0], 80.0), previousOnly.latest)
        assertFalse(previousOnly.hint)
        // 3 + 3: window means, −1 kg.
        val threeThree = (recent.map { weighIn(it, 80.0) } + baselineWeighIns).sortedBy { it.date }
        val windowed = weight(window, WeightHistory(threeThree, null)).state
        windowed as WeightState.Windowed
        assertEquals(DirectionKind.DOWN, windowed.direction.kind)
        assertEquals(-1.0, windowed.direction.delta, eps)
    }

    @Test
    fun weightLatestOfAnyAgeHintAndBodyFat() {
        // Only Garmin's previousDateWeight, 10 months old: shown, out of date, with the hint.
        val old = weighIn(d("2026-01-14"), 80.4, fat = 25.1)
        val card = weight(SnapshotWindow.MONTHS, WeightHistory(emptyList(), old))
        assertEquals(WeighIn(d("2026-01-14"), 80.4), card.latest)
        assertEquals(25.1, card.bodyFatPercent!!, eps)
        assertTrue(card.hint)
        assertTrue(card.outOfDate)
        assertEquals(WeightState.OutOfDate, card.state)
        // A scale without body fat sends 0.
        val noFat = weighIn(today, 80.0, fat = 0.0)
        val noFatCard = weight(SnapshotWindow.WEEKS, WeightHistory(listOf(noFat), null))
        assertNull(noFatCard.bodyFatPercent)
        // No weigh-in in the search's bounded look-back: "No weigh-ins in the last 5 years".
        val never = SnapshotAggregation.weight(
            SnapshotWindow.WEEKS,
            SnapshotWeight(nothing, WeighInLookup.None),
            today,
        )
        assertEquals(WeightState.None, never.state)
        assertNull(never.latest)
        assertTrue(never.hint)
    }

    @Test
    fun weighInsOnlyBeforeTheWindowStillShowTheLatest() {
        // Regression (#46): weigh-ins only outside the loaded window said "No weigh-ins yet".
        val window = SnapshotWindow.WEEKS
        val before = weighIn(d("2025-11-30"), 79.2, fat = 24.0)
        val card = weight(window, WeightHistory(emptyList(), before))
        assertFalse(card.state is WeightState.None)
        assertEquals(WeighIn(d("2025-11-30"), 79.2), card.latest)
        // The previous weigh-in counts only when it is real: with a placeholder the backwards
        // search decides, and the card waits for it.
        val placeholder = WeightEntry(calendarDate = null, date = null, weight = null)
        val waiting = SnapshotWeight(Part.Loaded(WeightHistory(emptyList(), placeholder)))
        assertEquals(
            WeightState.Loading,
            SnapshotAggregation.weight(window, waiting, today).state,
        )
    }

    private val nothing = Part.Loaded(WeightHistory(emptyList(), null))

    @Test
    fun theWeightCardLoadsOnItsOwnAndTheSearchDecidesWithoutRecentWeighIns() {
        val window = SnapshotWindow.MONTHS
        // Its own load has not answered: the skeleton.
        assertEquals(WeightState.Loading, SnapshotAggregation.weight(window, null, today).state)
        // Nothing in the loaded days: the search's weigh-in, out of date, with its body fat.
        val march = weighIn(d("2025-03-03"), 79.2, fat = 24.0)
        val found = SnapshotAggregation.weight(
            window,
            SnapshotWeight(nothing, WeighInLookup.Found(march)),
            today,
        )
        assertEquals(WeighIn(d("2025-03-03"), 79.2), found.latest)
        assertEquals(WeightState.OutOfDate, found.state)
        assertEquals(24.0, found.bodyFatPercent!!, eps)
        // The search failed (a 429): "Couldn't load", never "no weigh-ins".
        val failed = SnapshotAggregation.weight(
            window,
            SnapshotWeight(nothing, WeighInLookup.Failed(GarminException.RateLimited(30))),
            today,
        )
        assertEquals(WeightState.Failed, failed.state)
        // A weigh-in in the loaded days: the search's answer is not used.
        val recent = weighIn(today.minusDays(3), 80.0)
        val loaded = SnapshotAggregation.weight(
            window,
            SnapshotWeight(
                Part.Loaded(WeightHistory(listOf(recent), null)),
                WeighInLookup.Found(march),
            ),
            today,
        )
        assertEquals(WeighIn(today.minusDays(3), 80.0), loaded.latest)
        // Back-filled weigh-ins join the chart.
        val chart = SnapshotAggregation.weight(
            window,
            SnapshotWeight(Part.Loaded(WeightHistory(listOf(recent), null))),
            today,
            chart = listOf(weighIn(today.minusDays(200), 81.0)),
        )
        assertEquals(2, chart.points.size)
    }

    @Test
    fun aFailedWeightRequestIsNotNeverWeighed() {
        val failed = SnapshotAggregation.weight(
            SnapshotWindow.MONTHS,
            SnapshotWeight(Part.Failed(GarminException.Network(IOException("offline")))),
            today,
        )
        assertEquals(WeightState.Failed, failed.state)
        assertFalse(failed.state is WeightState.None)
        assertNull(failed.latest)
        assertFalse(failed.hint)
        assertTrue(failed.points.isEmpty())
        // Through build(), from SnapshotData.
        val data = SnapshotData(
            weight = SnapshotWeight(Part.Failed(GarminException.Network(IOException("offline")))),
        )
        val model = SnapshotAggregation.build(
            SnapshotWindow.MONTHS,
            data,
            today,
            ChartSpan.MONTHS_12,
        )
        assertEquals(WeightState.Failed, model.weight!!.state)
    }

    @Test
    fun anOutOfDateWeighInHasNoDirectionAndNoComposition() {
        // Six weigh-ins with body fat 40–88 days ago pass the composition rule (first three vs
        // last three, 44 days apart); the latest is 40 days old, so neither line shows.
        fun scale(daysAgo: Long, fat: Double) =
            weighIn(today.minusDays(daysAgo), 80.0 + daysAgo / 100.0, fat)
                .copy(muscleMass = 35_000.0)
        val history = WeightHistory(
            listOf(88L, 86L, 84L, 44L, 42L, 40L).map { scale(it, 25.0) }.sortedBy { it.date },
            null,
        )
        val card = weight(SnapshotWindow.MONTHS, history)
        assertEquals(WeightState.OutOfDate, card.state)
        assertNull(card.composition)
        assertEquals(today.minusDays(40), card.latest!!.date)
        assertEquals(25.0, card.bodyFatPercent!!, eps)
        assertTrue(card.hint)
        // 30 days is still fresh, 31 is out of date (> WEIGHT_HINT_DAYS).
        val thirty = weight(SnapshotWindow.MONTHS, WeightHistory(listOf(scale(30L, 25.0)), null))
        assertFalse(thirty.outOfDate)
        assertFalse(thirty.hint)
        val thirtyOne = WeightHistory(listOf(scale(31L, 25.0)), null)
        assertTrue(weight(SnapshotWindow.MONTHS, thirtyOne).outOfDate)
    }

    @Test
    fun weightCompositionChangeOverTheLastNinetyDays() {
        // 25 % → 23 % at 80 kg: fat mass 20 → 18.4 kg, muscle 35 → 36 kg (§E.3).
        fun scale(daysAgo: Long, fat: Double, muscle: Double) =
            weighIn(today.minusDays(daysAgo), 80.0, fat).copy(muscleMass = muscle * 1000)
        val early = listOf(80L, 78L, 76L).map { scale(it, 25.0, 35.0) }
        val late = listOf(6L, 4L, 2L).map { scale(it, 23.0, 36.0) }
        val card = weight(SnapshotWindow.WEEKS, WeightHistory(early + late, null))
        val change = card.composition!!
        assertEquals(today.minusDays(80), change.from)
        assertEquals(-1.6, change.fatMass.deltaKg, eps)
        assertEquals(1.0, change.muscle!!.deltaKg, eps)
        assertTrue(change.isRecomposition)
        // Weigh-ins older than 90 days do not count; manual entries (no body fat) neither.
        val tooOld = listOf(120L, 118L, 116L).map { scale(it, 25.0, 35.0) }
        assertNull(weight(SnapshotWindow.MONTHS, WeightHistory(tooOld + late, null)).composition)
        val manual = (early + late).map { it.copy(bodyFat = 0.0) }
        assertNull(weight(SnapshotWindow.MONTHS, WeightHistory(manual, null)).composition)
    }

    @Test
    fun buildHidesWeightWhenTheSettingIsOff() {
        val data = SnapshotData(
            fitness = SnapshotFitness(
                Part.Loaded(emptyList()),
                Part.Loaded(null),
                Part.Loaded(null),
            ),
            sleep = Part.Loaded(emptyList()),
            recovery = SnapshotRecovery(Part.Loaded(emptyList()), Part.Loaded(emptyList())),
            weight = SnapshotWeight(Part.Loaded(WeightHistory(listOf(weighIn(today, 80.0)), null))),
        )
        val shown =
            SnapshotAggregation.build(SnapshotWindow.MONTHS, data, today, ChartSpan.MONTHS_12)
        assertNotNull(shown.weight)
        val hidden = SnapshotAggregation.build(
            SnapshotWindow.MONTHS,
            data,
            today,
            ChartSpan.MONTHS_12,
            showWeight = false,
        )
        assertNull(hidden.weight)
        // No data at all: only the (never estimated) Fitness row and the Weight card remain.
        assertEquals(CardLoad.Ready(null), shown.sleep)
        assertEquals(CardLoad.Ready(null), shown.recovery)
        assertTrue(shown.fitness.cardOrNull!!.vo2Never)
    }

    @Test
    fun aCardIsLoadingUntilItsOwnSourcesAnswer() {
        val nights = (1L..30L).map { sleepNight(today.minusDays(it)) }
        val data = SnapshotData(sleep = Part.Loaded(nights))
        val model =
            SnapshotAggregation.build(SnapshotWindow.MONTHS, data, today, ChartSpan.MONTHS_12)
        assertNotNull(model.sleep.cardOrNull)
        assertEquals(CardLoad.Loading, model.fitness)
        assertEquals(CardLoad.Loading, model.recovery)
        assertEquals(WeightState.Loading, model.weight!!.state)
        assertFalse(model.allLoading)
        val nothing = SnapshotAggregation.build(
            SnapshotWindow.MONTHS,
            SnapshotData(),
            today,
            ChartSpan.MONTHS_12,
        )
        assertTrue(nothing.allLoading)
    }

    @Test
    fun aFailedPartIsAFailedCardNeverNeverEstimatedOrOlderDaysAlone() {
        val offline = Part.Failed(GarminException.Network(IOException("offline")))
        val older = SnapshotHistory(sleep = listOf(sleepNight(today.minusDays(200))))
        val data = SnapshotData(
            fitness = SnapshotFitness(offline, Part.Loaded(null), Part.Loaded(null)),
            sleep = offline,
            history = older,
        )
        val model =
            SnapshotAggregation.build(SnapshotWindow.MONTHS, data, today, ChartSpan.MONTHS_12)
        // A failed VO2max request is not "Garmin has never estimated VO2max": the card failed
        // (its inline Retry).
        assertEquals(CardLoad.Failed, model.fitness)
        // Back-filled nights alone would call the recent window empty: failed too.
        assertEquals(CardLoad.Failed, model.sleep)
    }

    @Test
    fun theBackFillAddsOlderDaysToItsCardOnly() {
        val recent = (1L..30L).map { sleepNight(today.minusDays(it)) }
        val older = SnapshotHistory(
            sleep = (200L..230L).map { sleepNight(today.minusDays(it)) } + recent.take(1),
        )
        val without = SnapshotAggregation.build(
            SnapshotWindow.MONTHS,
            SnapshotData(sleep = Part.Loaded(recent)),
            today,
            ChartSpan.MONTHS_12,
        )
        val filled = SnapshotAggregation.build(
            SnapshotWindow.MONTHS,
            SnapshotData(sleep = Part.Loaded(recent), history = older),
            today,
            ChartSpan.MONTHS_12,
        )
        val before = without.sleep.cardOrNull!!.chart.points.size
        assertTrue(filled.sleep.cardOrNull!!.chart.points.size > before)
        assertEquals(CardLoad.Loading, filled.fitness)
    }
}
