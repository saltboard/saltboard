// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.activities

import io.github.saltboard.core.metric.LengthPace
import io.github.saltboard.core.metric.PaceLength
import io.github.saltboard.core.metric.SessionRow
import io.github.saltboard.core.ui.Bidi
import io.github.saltboard.core.ui.FormatSymbols
import io.github.saltboard.core.ui.lengthPace
import io.github.saltboard.core.ui.rowDistance
import io.github.saltboard.core.ui.rowMetric
import io.github.saltboard.core.units.MeasureUnit
import io.github.saltboard.core.units.UnitSymbols
import io.github.saltboard.core.units.UnitSystem
import io.github.saltboard.data.model.ActivityListItem
import io.github.saltboard.data.model.ActivityType
import java.time.YearMonth
import java.util.Locale
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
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
    fun tearDown() {
        Locale.setDefault(savedLocale)
        UnitSymbols.use(emptyMap())
        FormatSymbols.use()
    }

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
            ).map(SessionRow::Single),
        )
        assertEquals(
            listOf(YearMonth.of(2031, 3), YearMonth.of(2031, 2), YearMonth.of(2031, 1)),
            sections.map {
                it.month
            },
        )
        assertEquals(listOf(4L, 3L), sections[0].rows.map { it.first.activityId })
        assertEquals(emptyList<MonthSection>(), groupByMonth(emptyList()))
    }

    /** An item without a start time parts a month; the keys of the list stay apart and stable. */
    @Test
    fun everyMonthHasAKeyOfItsOwn() {
        val rows = listOf(
            item(4, "walking", "2031-03-04 18:06:51"),
            item(3, "running", null),
            item(2, "running", "2031-03-01 07:00:00"),
            item(1, "running", "2031-02-01 07:00:00"),
        ).map(SessionRow::Single)
        val keys = groupByMonth(rows).map { it.key }
        val expected = listOf("month-2031-03", "month-null", "month-2031-03-1", "month-2031-02")
        assertEquals(expected, keys)
        val newer = SessionRow.Single(item(5, "walking", "2031-04-01 08:00:00"))
        val withNewer = groupByMonth(listOf(newer) + rows).map { it.key }
        assertEquals(listOf("month-2031-04") + expected, withNewer)
    }

    /** A walk between two wakesurfs parts them: the line of the offer would tie the wrong rows. */
    @Test
    fun anOfferIsTiedOnlyToItsOwnSessions() {
        val newest = item(3, "wakesurfing", "2031-03-04 17:24:00")
        val walk = SessionRow.Single(item(2, "walking", "2031-03-04 17:00:00"))
        val first = SessionRow.Single(item(1, "wakesurfing", "2031-03-04 16:10:00"))
        val offer = SessionRow.Offer(newest, ids = listOf(1, 3), breakSeconds = 1_800.0)
        val single = SessionRow.Single(newest)

        val tied = listOf(single, offer, first)
        assertEquals(listOf(false, true, false), tied.indices.map(tied::isOfferBetweenItsRows))
        val parted = listOf(single, offer, walk, first)
        assertTrue(parted.indices.none(parted::isOfferBetweenItsRows))
        assertFalse(listOf(single, offer).isOfferBetweenItsRows(1))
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
    fun keyMetricFollowsTheActivityGroup() {
        // Rowing without an average speed shows average HR, never the max speed of a water sport.
        assertEquals(
            "141 bpm",
            keyMetric(item(1, "indoor_rowing", null, maxSpeed = 3.4, hr = 141.0)),
        )
        assertEquals("141 bpm", keyMetric(item(2, "rowing_v2", null, maxSpeed = 3.4, hr = 141.0)))
        assertNull(keyMetric(item(2, "rowing_v2", null, maxSpeed = 3.4)))
        assertEquals("12.2 km/h", keyMetric(item(3, "kiteboarding_v2", null, maxSpeed = 3.4)))
        assertEquals(
            "120 bpm",
            keyMetric(item(4, "paddle_tennis", null, maxSpeed = 3.4, hr = 120.0)),
        )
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
            rowDistance(item(6, "running", null).copy(distance = 8046.72), imperial)?.text,
        )
        assertEquals(
            "1,200 m",
            rowDistance(item(7, "lap_swimming", null).copy(distance = 1200.0), imperial)?.text,
        )
        assertEquals("8.0 km", rowDistance(item(6, "running", null).copy(distance = 8046.72))?.text)
    }

    /**
     * Distances of a walk (1,700 m) and a pool swim (1,500 m) in the locale's decimal and grouping
     * separators and digits, with the unit symbol of the app's language (#159): `1,7 km` in
     * German, never `1.7 km`.
     */
    @Test
    fun rowDistancesFollowTheLocale() {
        val walk = item(8, "walking", null).copy(distance = 1_700.0)
        val swim = item(9, "lap_swimming", null).copy(distance = 1_500.0)
        val nbsp = '\u00A0'
        val narrowNbsp = '\u202F'
        val expected = mapOf(
            "de-DE" to ("1,7 km" to "1.500 m"),
            "pl-PL" to ("1,7 km" to "1${nbsp}500 m"),
            "fr-FR" to ("1,7 km" to "1${narrowNbsp}500 m"),
            "en-US" to ("1.7 km" to "1,500 m"),
        )
        for ((tag, distances) in expected) {
            Locale.setDefault(Locale.forLanguageTag(tag))
            assertEquals(tag, distances.first, rowDistance(walk)?.text)
            assertEquals(tag, distances.second, rowDistance(swim)?.text)
        }
    }

    /**
     * Arabic (Egypt): Arabic-Indic digits, the Arabic decimal and grouping separators, the
     * translated unit symbols and one bidi isolate per value, also for the swim's meters.
     */
    @Test
    fun rowDistancesInArabicUseItsDigitsAndUnitSymbols() {
        Locale.setDefault(Locale.forLanguageTag("ar-EG"))
        UnitSymbols.use(
            mapOf(MeasureUnit.Kilometer to "\u0643\u0645", MeasureUnit.Meter to "\u0645"),
        )
        val walk = item(8, "walking", null).copy(distance = 1_700.0)
        val swim = item(9, "lap_swimming", null).copy(distance = 1_500.0)
        val fsi = Bidi.FSI
        val pdi = Bidi.PDI
        assertEquals("${fsi}\u0661\u066B\u0667 \u0643\u0645$pdi", rowDistance(walk)?.text)
        assertEquals("${fsi}\u0661\u066C\u0665\u0660\u0660 \u0645$pdi", rowDistance(swim)?.text)
    }

    /** The trailing metric in German and Arabic: decimal comma, Arabic-Indic digits. */
    @Test
    fun keyMetricFollowsTheLocale() {
        val board = item(2, "wakesurfing", null, maxSpeed = 5.957)
        Locale.setDefault(Locale.GERMANY)
        assertEquals("21,4 km/h", keyMetric(board))
        Locale.setDefault(Locale.forLanguageTag("ar-EG"))
        assertEquals("\u0662\u0661\u066B\u0664 km/h", Bidi.strip(keyMetric(board).orEmpty()))
    }

    /** The rowing split (#214): time per 500 m on the water and on the machine, in both units. */
    @Test
    fun rowingShowsTheSplitPer500m() {
        // 4 m/s = 125 s per 500 m; 2.1 m/s = 238.1 s.
        val machine = item(1, "indoor_rowing", null, speed = 4.0, maxSpeed = 5.0, hr = 141.0)
        val water = item(2, "rowing_v2", null, speed = 2.1, maxSpeed = 3.4, hr = 141.0)
        assertEquals("2:05 /500 m", Bidi.strip(keyMetric(machine).orEmpty()))
        assertEquals("3:58 /500 m", Bidi.strip(keyMetric(water).orEmpty()))
        // Meters in both unit systems, as rowers use them.
        assertEquals(keyMetric(machine), keyMetric(machine, UnitSystem.Imperial))
        assertEquals(keyMetric(water), keyMetric(water, UnitSystem.Imperial))
        assertEquals(LengthPace(125.0, PaceLength.Rowing500m), pace(machine))
        assertEquals(
            LengthPace(100.0 / 0.5, PaceLength.Swim100m),
            pace(item(3, "lap_swimming", null, 0.5)),
        )
        assertNull(pace(item(4, "running", null, speed = 4.0)))
        assertNull(pace(item(5, "indoor_rowing", null, speed = 0.0, hr = 141.0)))
    }

    /** Whole seconds, rounded: 124.6 s is 2:05, 124.4 s is 2:04, 59.6 s is 1:00, never 0:60. */
    @Test
    fun theSplitRoundsToWholeSeconds() {
        fun split(seconds: Double) =
            Bidi.strip(keyMetric(item(1, "indoor_rowing", null, speed = 500.0 / seconds)).orEmpty())
        assertEquals("2:05 /500 m", split(124.6))
        assertEquals("2:04 /500 m", split(124.4))
        assertEquals("1:00 /500 m", split(59.6))
    }

    /** The split in Polish, European Portuguese and Arabic, in the locale's digits. */
    @Test
    fun theSplitFollowsTheLocale() {
        val machine = item(1, "indoor_rowing", null, speed = 4.0)
        Locale.setDefault(Locale.forLanguageTag("pl-PL"))
        assertEquals("2:05 /500 m", Bidi.strip(keyMetric(machine).orEmpty()))
        Locale.setDefault(Locale.forLanguageTag("pt-PT"))
        assertEquals("2:05 /500 m", Bidi.strip(keyMetric(machine).orEmpty()))
        Locale.setDefault(Locale.forLanguageTag("ar-EG"))
        FormatSymbols.use(FormatSymbols(perMeters = "\u200F/%1\$s \u0645"))
        val arabic = keyMetric(machine).orEmpty()
        assertEquals(
            "\u0662:\u0660\u0665 \u200F/\u0665\u0660\u0660 \u0645",
            Bidi.strip(arabic),
        )
        // One bidi isolate around the whole value, so the time and unit keep their order in RTL.
        assertEquals(Bidi.isolate(Bidi.strip(arabic)), arabic)
    }

    private fun pace(item: ActivityListItem) = lengthPace(item.typeKey, item.averageSpeed)

    /** The key metric of [item]'s row as drawn. */
    private fun keyMetric(item: ActivityListItem, units: UnitSystem = UnitSystem.Metric) =
        rowMetric(item, units)?.text
}
