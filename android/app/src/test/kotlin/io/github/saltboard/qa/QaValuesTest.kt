// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.qa

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

/** The `seed`, `values` and `scroll_to` inputs of the QA screenshots job (#187, #219). */
class QaValuesTest {
    private fun failure(block: () -> Unit): String =
        assertThrows(QaInputException::class.java) { block() }.message.orEmpty()

    @Test
    fun seedIsEmptyOrANumber() {
        assertEquals(0L, QaSeed.parse(""))
        assertEquals(0L, QaSeed.parse(" 0 "))
        assertEquals(42L, QaSeed.parse("42"))
        assertEquals(QaSeed.MAX, QaSeed.parse("999999999"))
        assertTrue(failure { QaSeed.parse("1000000000") }.contains("0 to 999999999"))
        assertTrue(failure { QaSeed.parse("-1") }.contains("0 to 999999999"))
        assertTrue(failure { QaSeed.parse("abc") }.contains("random"))
        // The workflow picks a random seed before the render, so all images share it.
        assertTrue(failure { QaSeed.parse("random") }.contains("picked by the workflow"))
    }

    @Test
    fun valuesAreReadByKey() {
        val values = QaValues.parse("steps=123456, resting_hr=38 sleep_score=0;weight_kg=72.5")
        assertEquals(123_456, values.int(QaValue.Steps))
        assertEquals(38, values.int(QaValue.RestingHr))
        assertEquals(0, values.int(QaValue.SleepScore))
        assertEquals(72.5, values[QaValue.WeightKg]!!, 0.0)
        assertEquals(QaValues.NONE, QaValues.parse(" "))
    }

    @Test
    fun everyValueKeyIsUniqueAndSnakeCase() {
        val keys = QaValue.entries.map { it.key }
        assertEquals(keys.size, keys.toSet().size)
        keys.forEach { assertTrue(it, Regex("[a-z][a-z0-9_]*").matches(it)) }
    }

    @Test
    fun unknownKeysFailWithAHint() {
        val message = failure { QaValues.parse("rest_hr=40") }
        assertTrue(message, message.contains("Unknown value 'rest_hr'"))
        assertTrue(message, message.contains("Did you mean 'resting_hr'?"))
        assertTrue(message, message.contains("steps (steps)"))
        assertTrue(failure { QaValues.parse("step=1") }.contains("Did you mean 'steps'?"))
        assertTrue(failure { QaValues.parse("steps") }.contains("not key=value"))
    }

    @Test
    fun valuesStayWithinWhatGarminReturns() {
        assertTrue(failure { QaValues.parse("steps=300001") }.contains("0 to 300000 (steps)"))
        assertTrue(failure { QaValues.parse("resting_hr=10") }.contains("25 to 200"))
        assertTrue(failure { QaValues.parse("steps=12.5") }.contains("a whole number"))
        assertTrue(failure { QaValues.parse("spo2=NaN") }.contains("50 to 100"))
        val message = failure { QaValues.parse("body_battery_high=20, body_battery_low=40") }
        assertTrue(message, message.contains("above body_battery_high"))
        QaValue.entries.forEach {
            QaValues.parse("${it.key}=${it.range.start.toLong()}")
            QaValues.parse("${it.key}=${it.range.endInclusive.toLong()}")
        }
    }

    @Test
    fun scrollPositionsAreTopEndOffsetsAndKeys() {
        assertEquals(listOf(QaScroll.Top), QaScroll.parseList(""))
        assertEquals(
            listOf(
                QaScroll.Top,
                QaScroll.Item("body-battery"),
                QaScroll.End,
                QaScroll.Offset(1800),
            ),
            QaScroll.parseList("top, body-battery end,1800dp, end"),
        )
        assertEquals(QaScroll.Offset(20_000), QaScroll.parse("20000dp"))
        // Digits are always an offset: out of range fails as an offset, never as a card key.
        listOf("0", "20001", "123456", "99999999999", "0dp").forEach {
            assertTrue(it, failure { QaScroll.parse(it) }.contains("an offset is 1 to 20000 dp"))
        }
        assertTrue(failure { QaScroll.parse("Body_Battery") }.contains("lower case with hyphens"))
        val many = (1..11).joinToString(",") { "${it}00" }
        assertTrue(failure { QaScroll.parseList(many) }.contains("at most 10"))
    }

    @Test
    fun cardKeysMatchAsWrittenAndAsEnumNames() {
        assertEquals(
            listOf("body-battery-change", "BodyBatteryChange"),
            QaScroll.candidateKeys("body-battery-change"),
        )
        assertEquals(listOf("weight", "Weight"), QaScroll.candidateKeys("weight"))
        assertEquals(
            listOf("recovery-title", "RecoveryTitle"),
            QaScroll.candidateKeys("recovery-title"),
        )
    }

    /** Arranged by hand, a half of Today stands before, behind or without the other one. */
    @Test
    fun aHalfOfTodayIsFoundInWhateverRowItStands() {
        val rows = listOf("body-battery-intensity", "intensity-body-battery")
        listOf("body-battery", "intensity").forEach { half ->
            val keys = QaScroll.candidateKeys(half)
            assertEquals(half, half, keys.first())
            assertTrue(half, keys.containsAll(rows))
        }
        val pair = QaScroll.candidateKeys("body-battery-intensity")
        assertTrue("$pair", pair.containsAll(rows + "body-battery"))
        assertFalse("the other half alone: $pair", "intensity" in pair)
    }

    @Test
    fun scrollPositionsMultiplyTheCasesAndNameTheFiles() {
        val request = QaRequest.parse(
            mapOf(
                "screen" to "week",
                "languages" to "en, ar",
                "scroll_to" to "top, weight, end, 1800",
                "seed" to "7",
                "values" to "steps=0",
            ),
        )
        assertEquals(7L, request.seed)
        assertEquals(0, request.values.int(QaValue.Steps))
        val names = request.cases().map { it.fileName }
        assertEquals(2 * 4, names.size)
        assertTrue(names.contains("week_typical-day_loaded_en_fs100_411x914_light.png"))
        assertTrue(names.contains("week_typical-day_loaded_ar_fs100_411x914_light_at-weight.png"))
        assertTrue(names.contains("week_typical-day_loaded_en_fs100_411x914_light_at-end.png"))
        assertTrue(names.contains("week_typical-day_loaded_en_fs100_411x914_light_at-1800dp.png"))
        // Without scroll_to the names stay as they are.
        val plain = QaRequest.parse(mapOf("screen" to "week", "languages" to "en")).cases()
        assertEquals(
            listOf("week_typical-day_loaded_en_fs100_411x914_light.png"),
            plain.map { it.fileName },
        )
    }
}
