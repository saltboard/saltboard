// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.data.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The order and the hidden cards of Today, and their stored form (docs/ux-home.md section 4.1). */
class TodayArrangementTest {
    private val default = TodayArrangement.Default

    private fun rows(arrangement: TodayArrangement): List<String> =
        arrangement.rows.map { row -> row.joinToString("+") { it.id } }

    @Test
    fun theDefaultIsTheOrderOfThePage() = assertEquals(
        listOf("body-battery+intensity", "calories", "sleep", "vitals") +
            listOf("hr", "bb-stress", "spo2", "vo2-max"),
        rows(default),
    )

    @Test
    fun halvesShareARowOnlyWhenTheyFollowEachOther() {
        val apart = default.moved(TodayCard.Intensity, 3)
        assertEquals(listOf("body-battery", "calories", "sleep", "intensity"), rows(apart).take(4))
        val swapped = default.moved(TodayCard.Intensity, 0)
        assertEquals("intensity+body-battery", rows(swapped).first())
        // The hidden cards between them are not on the page.
        val hidden = apart.withCard(TodayCard.Calories, shown = false)
            .withCard(TodayCard.Sleep, shown = false)
        assertEquals("body-battery+intensity", rows(hidden).first())
        val alone = default.withCard(TodayCard.BodyBattery, shown = false)
        assertEquals(listOf("intensity", "calories"), rows(alone).take(2))
    }

    @Test
    fun aCardMovesToEveryPlaceAndNoFurther() {
        TodayCard.entries.indices.forEach { place ->
            val moved = default.moved(TodayCard.Sleep, place)
            assertEquals(place, moved.order.indexOf(TodayCard.Sleep))
            assertEquals(TodayCard.entries.toSet(), moved.order.toSet())
            assertEquals(TodayCard.entries.size, moved.order.size)
        }
        assertEquals(TodayCard.Sleep, default.moved(TodayCard.Sleep, -1).order.first())
        assertEquals(TodayCard.Sleep, default.moved(TodayCard.Sleep, 99).order.last())
    }

    @Test
    fun aHiddenCardComesBackWhereItWas() {
        val hidden = default.withCard(TodayCard.Vitals, shown = false)
        assertEquals(default.order, hidden.order)
        assertEquals(default.order - TodayCard.Vitals, hidden.shown)
        assertEquals(default, hidden.withCard(TodayCard.Vitals, shown = true))
    }

    @Test
    fun everyArrangementIsReadAsItWasStored() {
        val arrangements = TodayCard.entries.flatMap { card ->
            listOf(default.moved(card, 0), default.moved(card, 99).withCard(card, shown = false))
        }
        (arrangements + default + default.copy(hidden = TodayCard.entries.toSet())).forEach {
            assertEquals(it, TodayArrangement.read(it.storedOrder, it.storedHidden))
        }
    }

    @Test
    fun onlyWhatDiffersFromTheDefaultIsStored() {
        assertNull(default.storedOrder)
        assertNull(default.storedHidden)
        val hidden = default.withCard(TodayCard.Spo2, shown = false)
        assertNull(hidden.storedOrder)
        assertEquals("spo2", hidden.storedHidden)
    }

    /** What a later version or a damaged file can hold. */
    @Test
    fun unknownAndRepeatedIdsAreIgnored() {
        listOf(null, "", ".", "...", "steps", "SLEEP", "\u0000{}", "a.b.c").forEach {
            assertEquals("$it", default, TodayArrangement.read(it, it))
        }
        val read = TodayArrangement.read(
            "naps.vo2-max.sleep.sleep.body-battery.intensity.calories.vitals.hr.bb-stress.spo2",
            "naps.sleep.sleep",
        )
        assertEquals(TodayCard.NewVo2Max, read.order.first())
        assertEquals(TodayCard.entries.toSet(), read.order.toSet())
        assertEquals(TodayCard.entries.size, read.order.size)
        assertEquals(setOf(TodayCard.Sleep), read.hidden)
    }

    /** The stored text of an older version does not name a card that came later. */
    @Test
    fun aNewCardIsShownAfterTheOneItFollowsByDefault() {
        val before = default.moved(TodayCard.Sleep, 0).moved(TodayCard.Vitals, 1)
        TodayCard.entries.forEach { new ->
            val stored = (before.order - new).joinToString(TodayArrangement.SEPARATOR) { it.id }
            val read = TodayArrangement.read(stored, "calories")
            assertEquals("$new: the rest", before.order - new, read.order - new)
            val at = read.order.indexOf(new)
            val follows = TodayCard.entries.getOrNull(new.ordinal - 1)
            assertEquals("$new", follows, read.order.getOrNull(at - 1))
            assertTrue("$new", new == TodayCard.Calories || new in read.shown)
        }
    }

    /** Phones have them stored: a change would lose what people arranged. */
    @Test
    fun theIdsStayAsTheyAre() = assertEquals(
        listOf("body-battery", "intensity", "calories", "sleep", "vitals") +
            listOf("hr", "bb-stress", "spo2", "vo2-max"),
        TodayCard.entries.map { it.id },
    )
}
