// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.testing

import io.github.saltboard.data.model.ActivityRuns
import io.github.saltboard.data.model.FitFileResult
import io.github.saltboard.data.repository.ActivityExtrasRepository

/**
 * [ActivityExtrasRepository] in memory: every load answers [result] (no FIT file by default) or
 * throws what it throws; [loads] records each call as activity id and refresh flag.
 */
class FakeActivityExtras(
    var result: suspend (activityId: Long) -> FitFileResult = { FitFileResult.NoFile },
) : ActivityExtrasRepository {
    /** What [cached] answers: nothing on the phone by default. */
    var onPhone: ActivityRuns? = null
    val loads = mutableListOf<Pair<Long, Boolean>>()

    override suspend fun cached(activityId: Long): ActivityRuns? = onPhone

    override suspend fun load(activityId: Long, refresh: Boolean): FitFileResult {
        loads += activityId to refresh
        return result(activityId)
    }
}
