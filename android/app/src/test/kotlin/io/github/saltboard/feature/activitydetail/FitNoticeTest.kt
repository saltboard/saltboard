// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.activitydetail

import io.github.saltboard.data.network.GarminException
import java.io.IOException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The FIT notice: which error says what, and when nothing is said. */
class FitNoticeTest {
    private val offline = GarminException.Network(IOException("offline"))

    private fun notice(state: FitExtrasState, typeKey: String = "running", other: Boolean = false) =
        FitNotice.of(state, typeKey, other)

    @Test
    fun loadingAndLoadedSayNothing() {
        assertNull(notice(FitExtrasState.Loading))
        assertNull(notice(FitExtrasState.Loaded))
    }

    @Test
    fun temporaryFailuresOfferRetry() {
        assertEquals(FitReason.Offline, notice(FitExtrasState.Failed(offline))?.reason)
        assertEquals(
            FitReason.RateLimited,
            notice(FitExtrasState.Failed(GarminException.RateLimited(30)))?.reason,
        )
        assertEquals(
            FitReason.Failed,
            notice(FitExtrasState.Failed(GarminException.Http(500, "file")))?.reason,
        )
        assertTrue(notice(FitExtrasState.Failed(offline))!!.retry)
    }

    @Test
    fun finalStatesAreQuietNotes() {
        assertFalse(notice(FitExtrasState.NoFile)!!.retry)
        assertFalse(notice(FitExtrasState.Unreadable)!!.retry)
    }

    @Test
    fun aMissingFileIsFinalAndOtherErrorsAreRetryable() {
        assertEquals(FitExtrasState.NoFile, FitExtrasState.of(GarminException.NotFound("file")))
        assertEquals(FitExtrasState.Failed(offline), FitExtrasState.of(offline))
    }

    @Test
    fun aLostLoginOrAnotherMakersDeviceSaysNothing() {
        assertNull(notice(FitExtrasState.Failed(GarminException.Unauthorized())))
        assertNull(notice(FitExtrasState.Failed(offline), other = true))
    }

    @Test
    fun aRetryInProgressKeepsTheNoticeWithRetryDisabled() {
        val n = notice(FitExtrasState.Failed(offline, retrying = true))!!
        assertTrue(n.retry)
        assertTrue(n.retrying)
    }

    @Test
    fun theSubjectFollowsTheSport() {
        assertEquals(FitSubject.Runs, FitNotice.subjectOf("wakesurfing"))
        assertEquals(FitSubject.Laps, FitNotice.subjectOf("trail_running"))
        assertEquals(FitSubject.Laps, FitNotice.subjectOf("lap_swimming"))
        assertEquals(FitSubject.Laps, FitNotice.subjectOf("road_biking"))
        assertEquals(FitSubject.Details, FitNotice.subjectOf("yoga"))
    }
}
