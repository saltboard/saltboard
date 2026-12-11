// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.trends

import io.github.saltboard.data.network.GarminException
import java.io.IOException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Week and Month hint cards (docs/ux-empty-states.md section 5). */
class PeriodHintTest {
    private fun hint(
        hasSummary: Boolean = true,
        isEmpty: Boolean = true,
        isCurrent: Boolean = true,
        loading: Boolean = false,
        error: GarminException? = null,
        failedAny: Boolean = false,
        newUser: Boolean = false,
        settled: Boolean = true,
    ) = PeriodHint.classify(
        hasSummary,
        isEmpty,
        isCurrent,
        loading,
        error,
        failedAny,
        newUser,
        settled,
    )

    private val offline = GarminException.Network(IOException("offline"))

    @Test
    fun anEmptyCurrentPeriodIsNotSyncedYetAndAPastOneHasNoWatchData() {
        assertEquals(PeriodHint.NothingSyncedYet, hint(isCurrent = true))
        assertEquals(PeriodHint.NoWatchData, hint(isCurrent = false))
    }

    @Test
    fun aPeriodWithDataHasNoHint() {
        assertNull(hint(isEmpty = false))
        // Partly failed but with data: the partial note covers it, no hint card.
        assertNull(hint(isEmpty = false, failedAny = true, error = offline))
    }

    @Test
    fun withoutASummaryTheSkeletonOrTheErrorCardShows() {
        assertNull(hint(hasSummary = false, loading = true))
        assertNull(hint(hasSummary = false, loading = true, error = offline))
        assertEquals(PeriodHint.Offline, hint(hasSummary = false, error = offline))
        assertEquals(
            PeriodHint.RateLimited,
            hint(hasSummary = false, error = GarminException.RateLimited(30)),
        )
        assertEquals(
            PeriodHint.Failed,
            hint(hasSummary = false, error = GarminException.Http(500, "/x")),
        )
    }

    @Test
    fun anEmptySummaryWithFailedPartsShowsTheErrorCard() {
        assertEquals(PeriodHint.Offline, hint(failedAny = true, error = offline))
        assertEquals(PeriodHint.Failed, hint(failedAny = true, error = null))
    }

    @Test
    fun aCachedEmptyPeriodWithARefreshErrorStaysAnEmptyPeriod() {
        assertEquals(PeriodHint.NoWatchData, hint(isCurrent = false, error = offline))
    }

    @Test
    fun aLoginErrorShowsNoHint() {
        assertNull(hint(hasSummary = false, error = GarminException.InvalidApiKey(401)))
    }

    @Test
    fun aNewUsersEmptyCurrentPeriodShowsTheWelcomeCard() {
        assertEquals(PeriodHint.Welcome, hint(isCurrent = true, newUser = true))
        // A past period, a period with data or an error keeps its own card.
        assertEquals(PeriodHint.NoWatchData, hint(isCurrent = false, newUser = true))
        assertNull(hint(isEmpty = false, newUser = true))
        assertEquals(PeriodHint.Offline, hint(failedAny = true, error = offline, newUser = true))
    }

    @Test
    fun aNewUserNeedsBothAnswersToBeNo() {
        assertTrue(PeriodHint.isNewUser(baselineHasData = false, anyActivityEver = false))
        assertFalse(PeriodHint.isNewUser(baselineHasData = true, anyActivityEver = false))
        assertFalse(PeriodHint.isNewUser(baselineHasData = false, anyActivityEver = true))
        // Unknown never shows the Welcome card.
        assertFalse(PeriodHint.isNewUser(baselineHasData = null, anyActivityEver = false))
        assertFalse(PeriodHint.isNewUser(baselineHasData = false, anyActivityEver = null))
    }

    /** A summary whose parts have not settled decides no hint yet: it would flash. */
    @Test
    fun noHintWhileTheSummaryHasNotSettled() {
        assertNull(hint(settled = false))
        assertNull(hint(settled = false, failedAny = true, error = offline))
        assertNull(hint(settled = false, isCurrent = false))
        // Before any summary, an error with nothing cached still shows its card.
        assertEquals(PeriodHint.Offline, hint(hasSummary = false, error = offline, settled = false))
    }
}
