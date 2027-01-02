// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.metricdetail

import io.github.saltboard.core.metric.DetailMetric
import io.github.saltboard.core.metric.DetailRange
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Metric detail empty and zero rules (docs/ux-empty-states.md section 6). */
class MetricEmptyRulesTest {
    private val today = LocalDate.parse("2026-12-04")

    @Test
    fun countersShowZeroOnceTheDayLoadedAndMeasurementsNever() {
        assertEquals(
            0.0,
            MetricEmptyRules.heroValue(DetailMetric.Steps, null, dayLoaded = true)!!,
            0.0,
        )
        assertNull(MetricEmptyRules.heroValue(DetailMetric.Steps, null, dayLoaded = false))
        assertNull(MetricEmptyRules.heroValue(DetailMetric.Hrv, null, dayLoaded = true))
        assertNull(MetricEmptyRules.heroValue(DetailMetric.BodyBattery, null, dayLoaded = true))
        assertNull(MetricEmptyRules.heroValue(DetailMetric.Calories, null, dayLoaded = true))
        assertEquals(
            5.0,
            MetricEmptyRules.heroValue(DetailMetric.Hrv, 5.0, dayLoaded = false)!!,
            0.0,
        )
        assertTrue(MetricEmptyRules.isCounter(DetailMetric.Distance))
        assertFalse(MetricEmptyRules.isCounter(DetailMetric.Weight))
    }

    @Test
    fun heroGapReasons() {
        fun gap(
            metric: DetailMetric,
            date: LocalDate = today,
            offline: Boolean = false,
            incomplete: Boolean = false,
        ) = MetricEmptyRules.heroGap(metric, date, today, offline, incomplete)
        val yesterday = today.minusDays(1)
        assertEquals(HeroGap.NotSyncedYet, gap(DetailMetric.Hrv))
        assertEquals(HeroGap.NoReadingNight, gap(DetailMetric.Hrv, yesterday))
        assertEquals(HeroGap.NoReadingDay, gap(DetailMetric.Stress, yesterday))
        assertEquals(HeroGap.NotLoaded, gap(DetailMetric.Hrv, incomplete = true))
        assertEquals(HeroGap.NotLoaded, gap(DetailMetric.Stress, yesterday, incomplete = true))
        assertEquals(
            HeroGap.Offline,
            gap(DetailMetric.Stress, offline = true, incomplete = true),
        )
    }

    @Test
    fun whyCardOnlyForAYearWithoutAnyValue() {
        fun why(
            metric: DetailMetric = DetailMetric.Hrv,
            range: DetailRange = DetailRange.Y1,
            loading: Boolean = false,
            failed: Int = 0,
            any: Boolean = false,
        ) = MetricEmptyRules.showWhyEmpty(metric, range, loading, failed, any)
        assertTrue(why())
        assertTrue(why(range = DetailRange.All))
        assertFalse(why(range = DetailRange.D30))
        assertFalse(why(loading = true))
        assertFalse(why(failed = 1))
        assertFalse(why(any = true))
        // Steps come from any Garmin watch: no "why" card.
        assertFalse(why(metric = DetailMetric.Steps))
    }
}
