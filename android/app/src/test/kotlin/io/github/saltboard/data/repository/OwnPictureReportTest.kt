// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.data.repository

import io.github.saltboard.core.time.DateRange
import io.github.saltboard.data.picture.OwnPicture
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * Where the own profile picture's address comes from: the newest page of the account's own activity
 * lists, from Garmin or saved, with the time Garmin sent it; never from an activity's own answer, and
 * never with a request of its own.
 */
class OwnPictureReportTest : DefaultGarminRepositoryTestBase() {
    private val told = mutableListOf<Pair<String?, Long>>()

    /** Requests that were already sent when the repository asked where to report to. */
    private val sentBefore = mutableListOf<Int>()

    private fun repo() = repository(
        ownPictureReports = {
            sentBefore += requests.size;
            { own: OwnPicture, at -> told += own.address?.url?.encodedPath to at }
        },
    ) { request ->
        val path = request.url.encodedPath
        when {
            path.endsWith("/search/activities") -> {
                val name = if (request.url.queryParameter("limit") == "1") "first" else "own"
                Answer(
                    body = """[{"activityId":1,"ownerId":7,""" +
                        """"ownerProfileImageUrlLarge":"https://pictures.example/$name.png"}]""",
                )
            }

            else -> Answer(
                body = """{"activityId":1,"metadataDTO":{"userInfoDto":{""" +
                    """"profileImageUrlLarge":"https://pictures.example/else.png"}}}""",
            )
        }
    }

    @Test
    fun aListTellsTheAddressAndWhenItWasFetched() = runBlocking {
        val repo = repo()
        assertEquals(listOf(1L), repo.activities(0, 20).map { it.activityId })
        clock += 60_000
        // From the cache: the time stays that of Garmin's answer.
        repo.activities(0, 20)
        assertEquals(listOf("/own.png" to now, "/own.png" to now), told)
        assertEquals(1, requests.size)
        assertEquals("before the request, in the session that sends it", 0, sentBefore.first())
    }

    /** "The newest activity" can be saved from months ago and name a picture that is gone. */
    @Test
    fun aRecentDayIsReadAgainBeforeAnOldOpenList() = runBlocking {
        val repo = repo()
        repo.activities(0, 1)
        clock += 60_000
        repo.activitiesIn(DateRange.day(today.minusDays(3)))
        told.clear()
        repo.rereadSavedActivities(today)
        assertEquals(listOf("/own.png" to clock), told)
    }

    @Test
    fun theAgeOfTheScreensDataIsStillKnown() = runBlocking {
        val repo = repo()
        val fetched = repo.withDataAge { repo.activitiesIn(DateRange.day(today)) }
        assertEquals(now, fetched.updatedAtMillis)
        assertEquals(now, fetched.fetchedAtMillis)
    }

    @Test
    fun anActivityAndLaterPagesTellNothing() = runBlocking {
        val repo = repo()
        repo.activity(1)
        repo.activities(start = 20, limit = 20)
        assertEquals(emptyList<Pair<String?, Long>>(), told)
    }

    @Test
    fun theSavedListsAreReadAgainWithoutARequest() = runBlocking {
        val repo = repo()
        repo.rereadSavedActivities(today)
        assertEquals(0, requests.size)
        assertEquals(emptyList<Pair<String?, Long>>(), told)

        repo.activitiesIn(DateRange.day(today.minusDays(3)))
        told.clear()
        repo.rereadSavedActivities(today)
        assertEquals(listOf("/own.png" to now), told)
        assertEquals(1, requests.size)
        assertNull(repo.cachedOnly { repo.activities(0, 1) })
    }
}
