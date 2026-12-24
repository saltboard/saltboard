// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.ui.art

import io.github.saltboard.R
import io.github.saltboard.core.metric.DetailMetric
import io.github.saltboard.core.ui.session.SessionMetricKind
import io.github.saltboard.core.ui.session.glyph
import io.github.saltboard.feature.activitydetail.statGlyph
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The metric icon family (design.md 10.1): no metric without an icon, no icon without a metric. */
class MetricGlyphsTest {
    /** Every `act_stat_*` label, read from R so a new stat cannot be added without an icon. */
    private val statLabels: Map<String, Int> =
        R.string::class.java.fields
            // Stat labels only: act_stat_info_action is the tiles' click label, not a stat.
            .filter { it.name.startsWith("act_stat_") && !it.name.endsWith("_action") }
            .associate { it.name to it.getInt(null) }

    @Test
    fun everyDetailMetricHasItsOwnGlyph() {
        val glyphs = DetailMetric.entries.map { it.glyph }
        assertEquals(DetailMetric.entries.size, glyphs.toSet().size)
        assertEquals(MetricGlyph.Calories, DetailMetric.ActiveKcal.glyph)
        assertEquals(MetricGlyph.HeartRate, DetailMetric.HeartRate.glyph)
    }

    @Test
    fun everyActivityStatHasAGlyph() {
        assertTrue("found no act_stat_ labels", statLabels.size >= 20)
        statLabels.forEach { (name, id) -> assertNotNull("$name has no icon", statGlyph(id)) }
        assertEquals(MetricGlyph.Speed, statGlyph(R.string.act_stat_avg_pace))
        assertEquals(MetricGlyph.Steps, statGlyph(R.string.act_stat_cadence))
        assertEquals(MetricGlyph.Waves, statGlyph(R.string.act_stat_total_runs))
        assertEquals(MetricGlyph.SweatLoss, statGlyph(R.string.act_sweat_loss))
        assertNull(statGlyph(R.string.act_laps_title))
    }

    @Test
    fun everyShareMetricHasAGlyphMatchingItsStatTile() {
        SessionMetricKind.entries.forEach { assertNotNull(it.glyph) }
        assertEquals(statGlyph(R.string.act_stat_avg_hr), SessionMetricKind.AvgHr.glyph)
        assertEquals(statGlyph(R.string.act_stat_elevation_gain), SessionMetricKind.ElevGain.glyph)
        assertEquals(statGlyph(R.string.act_stat_calories), SessionMetricKind.Calories.glyph)
    }

    @Test
    fun everyGlyphIsUsedAndDescribed() {
        val used = DetailMetric.entries.map { it.glyph } +
            statLabels.values.mapNotNull { statGlyph(it) } +
            SessionMetricKind.entries.map { it.glyph } +
            listOfNotNull(statGlyph(R.string.act_sweat_loss))
        assertEquals(emptySet<MetricGlyph>(), MetricGlyph.entries.toSet() - used.toSet())
        val descriptions = MetricGlyph.entries.map { it.contentDescriptionRes }
        assertEquals(MetricGlyph.entries.size, descriptions.toSet().size)
    }
}
