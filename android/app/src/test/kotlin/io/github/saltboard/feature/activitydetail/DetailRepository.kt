// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.activitydetail

import io.github.saltboard.core.time.DateRange
import io.github.saltboard.data.error.GarminException
import io.github.saltboard.data.model.Activity
import io.github.saltboard.data.model.ActivityDetails
import io.github.saltboard.data.model.ActivityListItem
import io.github.saltboard.data.model.ActivitySummary
import io.github.saltboard.data.model.ActivityType
import io.github.saltboard.data.repository.ActivityFileDownload
import io.github.saltboard.data.repository.GarminRepository
import io.github.saltboard.testing.FakeGarminRepository
import java.io.File
import java.io.IOException
import kotlinx.coroutines.CompletableDeferred

/** A repository with one wakesurf activity of today and a scriptable FIT download. */
internal class DetailRepository(val fake: FakeGarminRepository = FakeGarminRepository()) :
    GarminRepository by fake {
    var activity: Activity? = Activity(
        activityId = 7L,
        activityName = "Wakesurf",
        activityTypeDTO = ActivityType(typeKey = "wakesurfing"),
        summaryDTO = ActivitySummary(
            startTimeLocal = "2026-12-05T08:00:00.0",
            duration = 1800.0,
        ),
    )
    var activityError: GarminException? = null
    val activityRefreshes = mutableListOf<Boolean>()
    var download: (File) -> Boolean = { throw GarminException.Network(IOException("offline")) }
    var downloads = 0
    var details: ActivityDetails? = null
    var detailsError: GarminException? = null

    /** Details calls wait for this gate (the large download still in flight). */
    var detailsGate: CompletableDeferred<Unit>? = null
    val detailsRefreshes = mutableListOf<Boolean>()

    override suspend fun activity(id: Long, refresh: Boolean): Activity? {
        activityRefreshes += refresh
        activityError?.let { throw it }
        return activity
    }

    /** The sessions' same-day list waits for this gate (a slow sessions request). */
    var sessionsGate: CompletableDeferred<Unit>? = null

    override suspend fun activitiesIn(
        range: DateRange,
        refresh: Boolean,
    ): List<ActivityListItem> {
        sessionsGate?.await()
        return fake.activitiesIn(range, refresh)
    }

    override suspend fun activityDetails(id: Long, refresh: Boolean): ActivityDetails? {
        detailsRefreshes += refresh
        detailsGate?.await()
        detailsError?.let { throw it }
        return details
    }

    /** The activity with a start position and an average heart rate: a map and a chart. */
    fun withGpsAndHeartRate() {
        activity = activity!!.copy(
            summaryDTO = activity!!.summaryDTO!!.copy(
                startLatitude = -33.05,
                startLongitude = 68.25,
                averageHR = 120.0,
            ),
        )
    }

    override suspend fun downloadActivityFile(id: Long, target: File): ActivityFileDownload {
        downloads++
        target.parentFile?.mkdirs()
        return if (download(target)) ActivityFileDownload.Saved else ActivityFileDownload.NoFile
    }
}
