// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.metric

import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** [WeighInAge]: a weigh-in is out of date when it is more than 30 days old. */
class WeighInAgeTest {
    @Test
    fun outOfDateAfterThirtyDays() {
        val day = LocalDate.parse("2026-12-06")
        assertEquals(30L, WeighInAge.WEIGHT_HINT_DAYS)
        assertFalse(WeighInAge.isOutOfDate(day, day))
        assertFalse(WeighInAge.isOutOfDate(day.minusDays(30), day))
        assertTrue(WeighInAge.isOutOfDate(day.minusDays(31), day))
        assertTrue(WeighInAge.isOutOfDate(LocalDate.parse("2025-03-03"), day))
    }
}
