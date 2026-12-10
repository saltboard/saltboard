// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.activities

import io.github.saltboard.core.units.UnitSystem
import io.github.saltboard.data.model.ActivityListItem
import io.github.saltboard.data.model.ActivityType
import java.time.YearMonth
import java.util.Locale
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test

class ActivityListModelTest {
    private lateinit var savedLocale: Locale

    @Before
    fun setUp() {
        savedLocale = Locale.getDefault()
        Locale.setDefault(Locale.US)
    }

    @After
    fun tearDown() = Locale.setDefault(savedLocale)

    private fun item(
        id: Long,
        type: String,
        start: String?,
        speed: Double? = null,
        maxSpeed: Double? = null,
        hr: Double? = null,
    ) = ActivityListItem(
        activityId = id,
        activityType = ActivityType(typeKey = type),
        startTimeLocal = start,
        averageSpeed = speed,
        maxSpeed = maxSpeed,
        averageHR = hr,
    )

    @Test
    fun groupsConsecutiveItemsByMonth() {
        val sections = groupByMonth(
            listOf(
                item(4, "walking", "2031-03-04 18:06:51"),
                item(3, "running", "2031-03-01 07:00:00"),
                item(2, "wakesurfing", "2031-02-26 16:27:09"),
                item(1, "running", "2031-01-31 07:00:00"),
            ),
        )
        assertEquals(
            listOf(YearMonth.of(2031, 3), YearMonth.of(2031, 2), YearMonth.of(2031, 1)),
            sections.map {
                it.month
            },
        )
        assertEquals(listOf(4L, 3L), sections[0].items.map { it.activityId })
        assertEquals(emptyList<MonthSection>(), groupByMonth(emptyList()))
    }

    @Test
    fun keyMetricPerType() {
        assertEquals(
            "3:31 /100 m",
            keyMetric(item(1, "open_water_swimming", null, speed = 0.4730815)),
        )
        assertEquals("21.4 km/h", keyMetric(item(2, "wakesurfing", null, maxSpeed = 5.957)))
        assertEquals("9:25 /km", keyMetric(item(3, "running", null, speed = 1.770394)))
        assertEquals("154 bpm", keyMetric(item(4, "indoor_cardio", null, speed = 0.0, hr = 154.0)))
        assertNull(keyMetric(item(5, "indoor_cardio", null)))
    }

    @Test
    fun keyMetricAndDistanceInImperialUnits() {
        val imperial = UnitSystem.Imperial
        // 1.770394 m/s = 909 s per mile; 5.957 m/s = 13.3 mph.
        assertEquals("15:09 /mi", keyMetric(item(3, "running", null, speed = 1.770394), imperial))
        assertEquals(
            "13.3 mph",
            keyMetric(item(2, "wakesurfing", null, maxSpeed = 5.957), imperial),
        )
        // Swims keep the pool's meters.
        assertEquals(
            "3:31 /100 m",
            keyMetric(item(1, "lap_swimming", null, speed = 0.4730815), imperial),
        )
        assertEquals(
            "5.0 mi",
            rowDistance(item(6, "running", null).copy(distance = 8046.72), imperial),
        )
        assertEquals(
            "1,200 m",
            rowDistance(item(7, "lap_swimming", null).copy(distance = 1200.0), imperial),
        )
        assertEquals("8.0 km", rowDistance(item(6, "running", null).copy(distance = 8046.72)))
    }
}
