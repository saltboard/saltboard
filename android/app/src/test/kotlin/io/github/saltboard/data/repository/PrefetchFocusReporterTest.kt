// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.data.repository

import io.github.saltboard.core.time.DateRange
import java.time.LocalDate
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The screens' link to prefetch (#14): a hidden screen never reports a focus, and leaving a
 * screen clears only the focus it reported itself, never another screen's.
 */
class PrefetchFocusReporterTest {
    /** Records what screens tell prefetch. */
    private class RecordingSink : PrefetchFocusSink {
        val calls = mutableListOf<String>()
        override val completed: Flow<PrefetchItem> = emptyFlow()

        override fun focus(focus: PrefetchFocus) {
            calls += "focus $focus"
        }

        override fun clearFocus(focus: PrefetchFocus?) {
            calls += "clear $focus"
        }

        override fun pause() {
            calls += "pause"
        }
    }

    private val day = PrefetchFocus.Day(LocalDate.parse("2026-12-02"))
    private val nextDay = PrefetchFocus.Day(LocalDate.parse("2026-12-03"))

    @Test
    fun aVisibleScreenReportsItsFocus() {
        val sink = RecordingSink()
        val reporter = PrefetchFocusReporter(sink)
        assertTrue(reporter.visible)
        reporter.report(day)
        reporter.pause()
        reporter.report(nextDay)
        assertEquals(listOf("focus $day", "pause", "focus $nextDay"), sink.calls)
    }

    @Test
    fun aHiddenScreenNeverReports() {
        val sink = RecordingSink()
        val reporter = PrefetchFocusReporter(sink)
        reporter.onHidden()
        assertFalse(reporter.visible)
        reporter.report(day)
        reporter.pause()
        assertTrue(sink.calls.isEmpty())

        reporter.onVisible()
        reporter.report(day)
        assertEquals(listOf("focus $day"), sink.calls)
    }

    @Test
    fun leavingClearsOnlyTheScreensOwnFocus() {
        val sink = RecordingSink()
        val today = PrefetchFocusReporter(sink)
        val week = PrefetchFocusReporter(sink)
        today.report(day)
        val weekFocus = PrefetchFocus.Period(DateRange.isoWeek(day.date), PeriodKind.Week)
        week.report(weekFocus)

        today.onHidden()
        assertEquals("clear $day", sink.calls.last())

        // Hidden again without a new focus: nothing of another screen's is cleared.
        today.onHidden()
        assertEquals("clear $day", sink.calls.last())
        assertEquals(1, sink.calls.count { it.startsWith("clear") })
    }

    @Test
    fun aScreenThatNeverReportedClearsNothing() {
        val sink = RecordingSink()
        PrefetchFocusReporter(sink).onHidden()
        assertTrue(sink.calls.isEmpty())
    }

    @Test
    fun withoutASinkNothingIsReported() {
        val reporter = PrefetchFocusReporter(null)
        reporter.report(day)
        reporter.pause()
        reporter.onHidden()
        assertFalse(reporter.visible)
    }
}
