// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.data.repository

import io.github.saltboard.data.model.ActivityRuns
import io.github.saltboard.data.model.FitFileResult

/**
 * The FIT extras of an activity (runs, laps, streams, heart-rate zones and the recording device),
 * read from its original FIT file: what Activity detail and Share use. The app's implementation
 * (`data.fit.ActivityRunsStore`) downloads, parses and caches the file; tests pass a fake.
 */
interface ActivityExtrasRepository {
    /**
     * The FIT extras of [activityId] already on the phone, never from the network and without
     * waiting for a download; null when there are none. They can be [ActivityRuns.isOutdated].
     */
    suspend fun cached(activityId: Long): ActivityRuns?

    /**
     * The parsed FIT extras of [activityId]: from the cache unless [refresh], else downloaded and
     * parsed. Throws [io.github.saltboard.data.error.GarminException] when the download fails
     * (offline, 429, 404, ...), so the screen can say why and offer Retry. Extras that are
     * [ActivityRuns.isOutdated] are downloaded again, and answered as they are when that brings
     * nothing.
     */
    suspend fun load(activityId: Long, refresh: Boolean = false): FitFileResult

    /**
     * Like [load], with "no file" and "unreadable" both as null (the share image does not tell them
     * apart).
     */
    suspend fun runs(activityId: Long, refresh: Boolean = false): ActivityRuns? =
        (load(activityId, refresh) as? FitFileResult.Loaded)?.runs
}
