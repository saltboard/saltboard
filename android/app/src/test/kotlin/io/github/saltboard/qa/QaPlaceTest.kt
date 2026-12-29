// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.qa

import java.io.File
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** `activity_place=town`: which renders take it, and that the README's two pictures use it. */
class QaPlaceTest {
    private fun parse(screen: String, settings: String, dataSet: String = "typical-day") =
        QaRequest.parse(
            mapOf(
                "screen" to screen,
                "app_settings" to settings,
                "data_set" to dataSet,
                "languages" to "en",
            ),
        )

    private fun failure(screen: String, settings: String, dataSet: String = "typical-day") =
        runCatching { parse(screen, settings, dataSet) }.exceptionOrNull()?.message

    @Test
    fun theSessionAndTheRunTakeTheTown() {
        listOf("activity-detail", "activity-detail-lap-4", "activity-map").forEach { screen ->
            val request =
                parse(screen, "units=metric, activity_place=town", "wakesurf-session")
            assertTrue(screen, request.inTown)
            assertEquals("metric", request.appSettings["units"])
            assertFalse(screen, parse(screen, "units=metric", "wakesurf-session").inTown)
        }
        assertTrue(parse("share-image", "share_hour=12, activity_place=town").inTown)
        assertFalse(parse("share-image", "share_hour=12").inTown)
    }

    @Test
    fun whatHasNoTrackInTheTownFailsWithWhatHas() {
        listOf(
            failure("today", "activity_place=town"),
            failure("activity-detail", "activity_place=town", "run-with-laps"),
            failure("share-image", "activity_place=town, share_sport=bike"),
            failure("share-image", "activity_place=town, share_parts=2"),
            failure("share-screen", "activity_place=town", "wakesurf-session"),
        ).forEach { assertTrue("$it", it.orEmpty().contains("wakesurf-session")) }
        val wrong = failure("activity-detail", "activity_place=city", "wakesurf-session")
        assertTrue("$wrong", wrong.orEmpty().contains("expected activity_place=town"))
        assertNull(failure("activity-detail", "activity_place=town", "wakesurf-session"))
    }

    /** The two pictures with a map; every other one stays as the job renders it. */
    @Test
    fun theReadmeShowsTheTownOnItsTwoMaps() {
        val config =
            Json.parseToJsonElement(File("../../docs/screenshots/sets.json").readText()).jsonObject
        fun strings(name: JsonObject) = name.mapValues { it.value.jsonPrimitive.content }
        val shared = strings(config.getValue("inputs").jsonObject)
        val town = config.getValue("sets").jsonObject.filterValues {
            QaRequest.parse(shared + strings(it.jsonObject)).inTown
        }
        assertEquals(setOf("activity", "share-image"), town.keys)
    }
}
