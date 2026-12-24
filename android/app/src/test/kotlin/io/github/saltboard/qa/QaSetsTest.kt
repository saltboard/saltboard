// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.qa

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

/** The `sets` input: several sets of settings in one run, told apart by their number. */
class QaSetsTest {
    private val shared = mapOf("languages" to "en, ar", "system" to "theme=light,dark")

    private fun parse(sets: String, inputs: Map<String, String> = shared) =
        QaSets.parse(inputs + (QaSets.INPUT to sets))

    private fun failure(sets: String): String =
        assertThrows(QaInputException::class.java) { parse(sets) }.message.orEmpty()

    @Test
    fun aRunWithoutSetsIsTheRequestOfItsInputs() {
        val names = QaRequest.parse(shared).cases().map { it.fileName }
        val explicit = listOf("", " ", "[{}]").map { parse(it).single() }
        val requests = explicit + QaSets.parse(shared).single()
        requests.forEach { request ->
            assertNull(request.set)
            assertEquals(names, request.cases().map { it.fileName })
        }
    }

    @Test
    fun aSetTakesTheOtherInputsAndReplacesWhatItNames() {
        val (first, second, third) = parse(
            """[{}, {"screen":"week","system":""}, {"state":"loading","languages":"pl"}]""",
        )
        assertEquals(listOf(1, 2, 3), listOf(first.set, second.set, third.set))
        assertEquals("today", first.screen.key)
        assertEquals(QaRequest.parse(shared).system, first.system)
        assertEquals("week", second.screen.key)
        assertEquals(listOf("en", "ar"), second.languages)
        assertEquals("an empty value is the default", QaSystemSettings(), second.system)
        assertEquals(QaState.Loading, third.state)
        assertEquals(listOf("pl"), third.languages)
        assertEquals(listOf(false, true), third.system.darkThemes)
    }

    @Test
    fun theNumberKeepsTheFileNamesOfTheSetsApart() {
        val requests =
            parse("""[{"app_settings":"units=metric"},{"app_settings":"units=imperial"}]""")
        val names = requests.flatMap { it.cases() }.map { it.fileName }
        assertEquals(2 * 2 * 2, names.toSet().size)
        assertEquals("set1_today_typical-day_loaded_en_fs100_411x914_light.png", names.first())
        assertEquals("set2_today_typical-day_loaded_ar_fs100_411x914_dark.png", names.last())
    }

    /** The number of joined sessions is an app setting: only the set tells the images apart. */
    @Test
    fun eachSetJoinsItsOwnNumberOfSessions() {
        val requests = parse(
            """[{"screen":"activities"},
                {"screen":"activities","app_settings":"share_parts=2"},
                {"screen":"today","app_settings":"share_parts=3"},
                {"screen":"joined-session","app_settings":"share_parts=3","scroll_to":"end"}]""",
            mapOf("languages" to "en", "data_set" to "three-wakesurf-sessions"),
        )
        val cases = requests.map { it.cases().single() }
        assertEquals(listOf(null, 2, 3, 3), cases.map { it.share?.parts })
        val rest = "three-wakesurf-sessions_loaded_en_fs100_411x914_light"
        assertEquals(
            listOf(
                "set1_activities_$rest.png",
                "set2_activities_$rest.png",
                "set3_today_$rest.png",
                "set4_joined-session_${rest}_at-end.png",
            ),
            cases.map { it.fileName },
        )
    }

    @Test
    fun aSingleSetHasTheNamesOfARunWithoutSets() {
        val request = parse("""[{"screen":"week","languages":"en"}]""").single()
        assertEquals(
            "week_typical-day_loaded_en_fs100_411x914_light.png",
            request.cases().first().fileName,
        )
    }

    @Test
    fun aBadSetIsNamed() {
        val message = failure("""[{"screen":"week"},{"screen":"home"}]""")
        assertTrue(message, message.startsWith("Set 2: Unknown screen 'home'"))
    }

    @Test
    fun whatIsNoListOfSetsFails() {
        val tooMany = List(QaSets.MAX_SETS + 1) { "{}" }.joinToString(",", "[", "]")
        listOf("week", "[", "{}", "[]", tooMany).forEach {
            assertTrue(it, failure(it).contains("sets: not such a list"))
        }
        assertTrue(failure("""["week"]""").contains("set 1 is not an object"))
        assertTrue(failure("""[{},{"zoom":"2"}]""").contains("set 2 has the unknown key zoom"))
        assertTrue(failure("""[{"sets":"[]"}]""").contains("unknown key sets"))
        assertTrue(failure("""[{"seed":7}]""").contains("seed of set 1 is not a string"))
    }

    @Test
    fun theLimitCountsAllSets() {
        val windows = "font_scale=1.0,1.1,1.2 screen=320x640,360x800,411x914"
        val set = """{"languages":"all","system":"$windows"}"""
        val one = QaRequest.MAX_CASES / 2 + 1
        val size = parse("[$set]").single().cases().size
        assertTrue("$size", size in one..QaRequest.MAX_CASES)
        assertTrue(failure("[$set,$set]").contains("at most ${QaRequest.MAX_CASES}"))
    }
}
