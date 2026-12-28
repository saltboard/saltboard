// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.qa

import io.github.saltboard.R
import io.github.saltboard.core.metric.SessionRow
import io.github.saltboard.core.metric.sessionRows
import io.github.saltboard.core.ui.rowMetric
import io.github.saltboard.core.ui.session.SessionMetricKind
import io.github.saltboard.core.units.UnitSystem
import io.github.saltboard.data.model.Outings
import io.github.saltboard.data.repository.JoinedSession
import io.github.saltboard.data.repository.SessionLoad
import io.github.saltboard.feature.activitydetail.buildActivityDetailUi
import io.github.saltboard.feature.joined.JoinedCell
import io.github.saltboard.feature.joined.JoinedUi
import io.github.saltboard.feature.joined.joinedUi
import io.github.saltboard.feature.share.buildShareContent
import io.github.saltboard.feature.share.joinedShareContent
import io.github.saltboard.feature.today.activityRow
import io.github.saltboard.testing.LocaleRule
import java.time.LocalDateTime
import java.time.ZoneOffset
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

/**
 * One activity has one average pace or speed: a synthetic activity with stops, 50 minutes of which
 * 45 in motion, in the list, on Today, in its details, as a joined session and on the share image.
 */
class OnePacePerActivityTest {
    @get:Rule
    val locales = LocaleRule(Locale.US)

    private fun activity(kind: SyntheticActivityKind, id: Long = 1, startHour: Int = 8) =
        SyntheticActivity(
            id = id,
            type = kind,
            start = LocalDateTime.of(2031, 3, 5, startHour, 0),
            durationSeconds = 3_000.0,
            distanceMeters = 9_000.0,
        )

    private fun list(activity: SyntheticActivity) = activity.listItem(ZoneOffset.UTC)

    private fun details(activity: SyntheticActivity) = activity.model(ZoneOffset.UTC)

    /** The number of the row of [activity] in the list and on Today. */
    private fun rows(activity: SyntheticActivity): List<String?> {
        val today = activityRow(list(activity))
        val metric = rowMetric(
            today.typeKey,
            today.averageSpeedMps,
            today.maxSpeedMps,
            today.averageHr?.toDouble(),
            UnitSystem.Metric,
        )
        return listOf(rowMetric(list(activity))?.number, metric?.number)
    }

    private fun stat(activity: SyntheticActivity, label: Int): String =
        buildActivityDetailUi(details(activity), null, null).stats
            .single { it.label == label }.value.number

    /** The numbers of the strong card, of the share image and of [activity] in a joined view. */
    private fun metrics(activity: SyntheticActivity, kind: SessionMetricKind): List<String?> {
        val ui = buildActivityDetailUi(details(activity), null, null)
        val shared = buildShareContent(details(activity), null, null)
        val listed = JoinedSession(SessionLoad.Loading, list(activity))
        val loaded = JoinedSession(SessionLoad.Ready(details(activity), null, null))
        val joined = joinedUi(listOf(listed, loaded), UnitSystem.Metric)
        return listOf(ui.metrics[kind]?.number, shared.metrics.find { it.kind == kind }?.number) +
            joined.parts.map { it.metrics[kind]?.number }
    }

    /** 45 min of motion over 9 km are 5:00 per km; the whole 50 min would be 5:33. */
    @Test
    fun aRunHasOnePace() {
        listOf(SyntheticActivityKind.Running, SyntheticActivityKind.Walking).forEach { kind ->
            val run = activity(kind)
            assertEquals(List(2) { "5:00" }, rows(run))
            assertEquals("5:00", stat(run, R.string.act_stat_avg_pace))
            assertEquals(List(4) { "5:00" }, metrics(run, SessionMetricKind.AvgPace))
        }
    }

    @Test
    fun aRideHasOneSpeed() {
        val ride = activity(SyntheticActivityKind.Cycling)
        assertEquals(List(2) { "12.0" }, rows(ride))
        assertEquals("12.0", stat(ride, R.string.act_stat_avg_speed))
        assertEquals(List(4) { "12.0" }, metrics(ride, SessionMetricKind.AvgSpeed))
    }

    /** Its row shows the top speed; the average is on its other screens. */
    @Test
    fun aWakesurfSessionHasOneSpeed() {
        val surf = activity(SyntheticActivityKind.Wakesurfing)
        assertEquals("12.0", stat(surf, R.string.act_stat_avg_speed))
        assertEquals(List(4) { "12.0" }, metrics(surf, SessionMetricKind.AvgSpeed))
    }

    @Test
    fun aSwimHasOnePacePer100Meters() {
        listOf(SyntheticActivityKind.LapSwimming, SyntheticActivityKind.OpenWater).forEach { kind ->
            val swim = activity(kind)
            assertEquals(List(2) { "0:30" }, rows(swim))
            assertEquals("0:30", stat(swim, R.string.act_stat_avg_pace))
            assertEquals(List(4) { "0:30" }, metrics(swim, SessionMetricKind.Pace100))
        }
    }

    @Test
    fun aRowingSessionHasOneSplit() {
        val rowing = activity(SyntheticActivityKind.IndoorRowing)
        assertEquals(List(2) { "2:30" }, rows(rowing))
        assertEquals("2:30", stat(rowing, R.string.act_stat_avg_split))
        assertEquals(List(4) { "2:30" }, metrics(rowing, SessionMetricKind.Pace500))
    }

    /** The row of joined sessions, their own screen and their image agree, too. */
    @Test
    fun joinedSessionsHaveOnePace() {
        val first = activity(SyntheticActivityKind.Running)
        val second = activity(SyntheticActivityKind.Running, id = 2, startHour = 9)
            .copy(distanceMeters = 6_000.0)
        val items = listOf(list(second), list(first))
        val row = sessionRows(items, items, Outings().join(listOf(1, 2)), complete = true)
            .filterIsInstance<SessionRow.Joined>().single()
        // 90 min of motion over 15 km.
        assertEquals("6:00", rowMetric(row.total)?.number)
        assertEquals(5_400.0, 15_000.0 / activityRow(row.total).averageSpeedMps!!, 1e-6)
        val sessions = listOf(first, second)
            .map { JoinedSession(SessionLoad.Ready(details(it), null, null)) }
        val joined = joinedUi(sessions, UnitSystem.Metric)
        assertEquals("6:00", joined.whole(R.string.act_stat_avg_pace))
        assertEquals("1:30:00", joined.whole(R.string.act_stat_moving_time))
        val image = joinedShareContent(sessions).metrics
        assertEquals("6:00", image.single { it.kind == SessionMetricKind.AvgPace }.number)
    }

    private fun JoinedUi.whole(label: Int): String =
        (rows.single { it.label == label }.whole as JoinedCell.Value).value.metric.number

    /** Distance over pace is the moving time, which stands beside the longer duration. */
    @Test
    fun theTimeOfThePaceIsShownWithTheDuration() {
        listOf(
            SyntheticActivityKind.Running,
            SyntheticActivityKind.Walking,
            SyntheticActivityKind.Cycling,
            SyntheticActivityKind.IndoorRowing,
            SyntheticActivityKind.LapSwimming,
        ).forEach { kind ->
            val activity = activity(kind)
            assertEquals("$kind", "50:00", stat(activity, R.string.act_stat_duration))
            assertEquals("$kind", "45:00", stat(activity, R.string.act_stat_moving_time))
            assertEquals(List(4) { "45:00" }, metrics(activity, SessionMetricKind.MovingTime))
        }
    }

    /** A run without a stop has one time, not the same one twice. */
    @Test
    fun withoutStopsThereIsNoMovingTime() {
        val run = details(activity(SyntheticActivityKind.Running))
        val summary = checkNotNull(run.summaryDTO)
        val steady = run.copy(summaryDTO = summary.copy(movingDuration = summary.duration))
        val ui = buildActivityDetailUi(steady, null, null)
        assertTrue(ui.stats.none { it.label == R.string.act_stat_moving_time })
        assertEquals(null, ui.metrics[SessionMetricKind.MovingTime])
        // Beside a part with a stop its whole duration counts as moving.
        val parts = listOf(steady, run).map { JoinedSession(SessionLoad.Ready(it, null, null)) }
        val cells = joinedUi(parts, UnitSystem.Metric).rows
            .single { it.label == R.string.act_stat_moving_time }
            .let { it.cells + it.whole }
            .map { (it as JoinedCell.Value).value.metric.number }
        assertEquals(listOf("50:00", "45:00", "1:35:00"), cells)
    }

    /** A moving time longer than the duration is none, on no screen. */
    @Test
    fun aMovingTimeAboveTheDurationIsNotShown() {
        SyntheticActivityKind.entries.filter { it != SyntheticActivityKind.Strength }.forEach {
            val activity = details(activity(it))
            val wrong = activity.copy(
                summaryDTO = checkNotNull(activity.summaryDTO).copy(movingDuration = 4_000.0),
            )
            val ui = buildActivityDetailUi(wrong, null, null)
            assertTrue("$it", ui.stats.none { s -> s.label == R.string.act_stat_moving_time })
            assertEquals("$it", null, ui.metrics[SessionMetricKind.MovingTime])
        }
    }

    /** The synthetic activities have stops, so a screen that takes another speed shows it. */
    @Test
    fun theSyntheticActivitiesHaveStops() {
        val item = list(activity(SyntheticActivityKind.Running))
        assertNotEquals(item.duration, item.movingDuration)
        assertEquals("5:33", rowMetric(item.copy(movingDuration = null))?.number)
    }
}
