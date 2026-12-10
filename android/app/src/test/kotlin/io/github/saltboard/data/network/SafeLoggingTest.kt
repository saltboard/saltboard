// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.data.network

import org.junit.Assert.assertEquals
import org.junit.Test

class SafeLoggingTest {
    private fun redact(path: String) = SafeLoggingInterceptor.redactPath(path)

    @Test
    fun datesAndIdsAreReplaced() {
        assertEquals("/hrv-service/hrv/{date}", redact("/hrv-service/hrv/2026-12-01"))
        assertEquals(
            "/usersummary-service/stats/steps/daily/{date}/{date}",
            redact("/usersummary-service/stats/steps/daily/2026-11-04/2026-12-01"),
        )
        assertEquals(
            "/activity-service/activity/{id}/details",
            redact("/activity-service/activity/21234567890/details"),
        )
    }

    @Test
    fun keyLikeSegmentsAreReplacedButServiceNamesStay() {
        assertEquals("/x/{redacted}", redact("/x/AbCdEf0123456789xyzQWERTY"))
        assertEquals(
            "/wellnessactivity-service/activity/summary",
            redact("/wellnessactivity-service/activity/summary"),
        )
        assertEquals(
            "/personalapitoken-service/personal-api/personal-api-key/token",
            redact("/personalapitoken-service/personal-api/personal-api-key/token"),
        )
    }
}
