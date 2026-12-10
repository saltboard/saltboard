// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.activities

import io.github.saltboard.core.time.DateRange
import io.github.saltboard.core.ui.theme.ActivityGroup
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * What of the Activities filter survives a relaunch (docs/ux-period-navigation.md 6): types and
 * relative periods; never a fixed year or range, which would hide new activities.
 */
class ActivityFilterPersistenceTest {
    private fun roundTrip(filter: ActivityFilter): ActivityFilter =
        ActivityFilterPersistence.decode(ActivityFilterPersistence.encode(filter))

    @Test
    fun typesGroupsAndRelativePeriodsSurvive() {
        val relative = listOf(
            ActivityPeriod.ThisWeek,
            ActivityPeriod.ThisMonth,
            ActivityPeriod.Last30Days,
            ActivityPeriod.ThisYear,
        )
        relative.forEach { period ->
            val filter = ActivityFilter(
                groups = setOf(ActivityGroup.Run, ActivityGroup.Bike),
                types = setOf("open_water_swimming"),
                period = period,
            )
            assertEquals(filter, roundTrip(filter))
        }
    }

    @Test
    fun aFixedYearOrRangeIsNotStored() {
        val range = DateRange(LocalDate.parse("2026-11-01"), LocalDate.parse("2026-11-30"))
        val types = ActivityFilter(groups = setOf(ActivityGroup.Run))
        assertEquals(types, roundTrip(types.withPeriod(ActivityPeriod.Year(2026))))
        assertEquals(types, roundTrip(types.withPeriod(ActivityPeriod.Custom(range))))
        // Nothing else set: nothing is stored at all.
        val yearOnly = ActivityFilter(period = ActivityPeriod.Year(2025))
        assertNull(ActivityFilterPersistence.encode(yearOnly))
        assertNull(ActivityFilterPersistence.encode(ActivityFilter()))
    }

    @Test
    fun aMissingOrBrokenStoredFilterIsNoFilter() {
        assertEquals(ActivityFilter(), ActivityFilterPersistence.decode(null))
        assertEquals(ActivityFilter(), ActivityFilterPersistence.decode(""))
        assertEquals(ActivityFilter(), ActivityFilterPersistence.decode("{not json"))
        assertEquals(ActivityFilter(), ActivityFilterPersistence.decode("[]"))
    }

    @Test
    fun unknownGroupsPeriodsAndFieldsAreDropped() {
        val stored = """{"v":2,"groups":["Run","Teleport"],"types":["running",""],""" +
            """"period":"next_decade","sort":"oldest"}"""
        assertEquals(
            ActivityFilter(groups = setOf(ActivityGroup.Run), types = setOf("running")),
            ActivityFilterPersistence.decode(stored),
        )
    }
}
