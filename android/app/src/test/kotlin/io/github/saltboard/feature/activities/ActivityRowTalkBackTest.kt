// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.activities

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onFirst
import io.github.saltboard.R
import io.github.saltboard.core.ui.LocalUnitSystem
import io.github.saltboard.core.units.UnitSystem
import io.github.saltboard.data.model.ActivityListItem
import io.github.saltboard.data.model.ActivityType
import io.github.saltboard.testing.LocaleRule
import io.github.saltboard.testing.exposedTexts
import io.github.saltboard.testing.talkBackText
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * What TalkBack reads for a whole Activities row ([ActivityRow]), from the row's own node as
 * accessibility gets it (#268, #278): the duration, the distance and the key metric of every sport
 * in words ("3:04 per 100 meters", "28.8 kilometers per hour", "154 beats per minute"), and the
 * visible symbol ("3:04 /100 m") nowhere in the row, so a screen reader cannot pick it instead of
 * the spoken form.
 */
@RunWith(RobolectricTestRunner::class)
@Config(
    sdk = [35],
    qualifiers = "en-rUS-w411dp-h914dp-mdpi",
    application = android.app.Application::class,
)
class ActivityRowTalkBackTest {
    @get:Rule
    val locales = LocaleRule(phone = "en-US")

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun aSwimRowReadsItsPacePer100Meters() {
        // 100 m in 184 s: 3:04 /100 m.
        assertRowReads(item(1, "open_water_swimming", 100.0 / 184), "3:04 per 100 meters", "/100 m")
    }

    @Test
    fun aRowingRowReadsItsSplitPer500Meters() {
        // 4 m/s: 125 s per 500 m.
        assertRowReads(item(2, "rowing_v2", 4.0), "2:05 per 500 meters", "/500 m")
    }

    @Test
    fun aRunRowReadsItsPacePerMile() {
        // 1,609.344 m in 480 s, in imperial units.
        val run = item(5, "running", 1_609.344 / 480)
        assertRowReads(run, "8:00 per mile", "/mi")
    }

    /** 5 km in 25 min of motion; the other 5 min are stops. */
    @Test
    fun aRowReadsThePaceOfTheMovingTime() {
        val walk = item(9, "walking", 5_000.0 / 1_800).copy(movingDuration = 1_500.0)
        assertRowReads(walk, "5:00 per kilometer", "/km")
    }

    @Test
    fun aRideRowReadsItsSpeedAndDistanceInWords() {
        assertRowReads(item(6, "cycling", 8.0), "28.8 kilometers per hour", "km")
    }

    @Test
    fun aHeartRateRowReadsBeatsPerMinute() {
        val cardio = item(7, "indoor_cardio", 0.0).copy(distance = null, averageHR = 154.0)
        assertRowReads(cardio, "154 beats per minute", "bpm")
    }

    @Test
    fun theDurationAndTheDistanceAreReadInWords() {
        assertRowReads(item(8, "walking", 1.3), "30 minutes, 2.3 kilometers", "km")
    }

    private fun assertRowReads(item: ActivityListItem, spoken: String, symbol: String) {
        compose.setContent {
            val units = if ("run" in item.typeKey) UnitSystem.Imperial else UnitSystem.Metric
            CompositionLocalProvider(LocalUnitSystem provides units) {
                MaterialTheme {
                    Column { ActivityRow(item, onClick = {}) }
                }
            }
        }
        val row = compose.onAllNodes(
            hasClickAction() and hasContentDescription(item.activityName!!, substring = true),
            useUnmergedTree = true,
        ).onFirst().fetchSemanticsNode()
        // The row stays one tappable item: clearing the texts' semantics keeps the row's click.
        assertNotNull(row.config.getOrNull(SemanticsActions.OnClick))
        val announced = row.talkBackText()
        assertTrue(announced, spoken in announced)
        assertFalse(announced, symbol in announced)
        // The name is read first, the pace after it.
        val name = announced.indexOf(item.activityName)
        assertTrue(announced, name >= 0 && name < announced.indexOf(spoken))
        val texts = row.exposedTexts()
        assertFalse(texts.toString(), texts.any { symbol in it })
    }

    /**
     * The type is read in words, once: after the name of a named activity ("Rowing", never the raw
     * key "rowing v2"), and as the name of an unnamed one.
     */
    @Test
    fun theTypeIsReadOnceByItsName() {
        val named = item(3, "rowing_v2", 4.0)
        val unnamed = item(4, "rowing_v2", 4.0).copy(activityName = null)
        compose.setContent {
            MaterialTheme {
                Column {
                    ActivityRow(named, onClick = {})
                    ActivityRow(unnamed, onClick = {})
                }
            }
        }
        val type = compose.activity.getString(R.string.act_type_rowing)
        val rows = compose.onAllNodes(hasClickAction(), useUnmergedTree = true)
            .fetchSemanticsNodes()
            .map { it.talkBackText() }
            .filter { "per 500 meters" in it }
        assertEquals(rows.toString(), 2, rows.size)
        rows.forEach { row ->
            assertFalse(row, "rowing v2" in row)
            assertEquals(row, 1, Regex(Regex.escape(type)).findAll(row).count())
        }
        assertTrue(rows.toString(), rows.any { "Activity 3" in it })
    }

    /** "Max" is the name a person gave, not the short label of a maximum. */
    @Test
    fun aNameIsReadAsWritten() {
        val named = item(5, "walking", 1.3).copy(activityName = "Max")
        compose.setContent { MaterialTheme { Column { ActivityRow(named, onClick = {}) } } }
        val row = compose.onAllNodes(hasClickAction(), useUnmergedTree = true).onFirst()
        val spoken = row.fetchSemanticsNode().talkBackText()
        assertTrue(spoken, spoken.startsWith("Max, "))
        assertTrue(spoken, "Average pace, " in spoken)
    }

    private fun item(id: Long, type: String, speed: Double) = ActivityListItem(
        activityId = id,
        activityName = "Activity $id",
        activityType = ActivityType(typeKey = type),
        duration = 1_800.0,
        distance = 1_800.0 * speed,
        averageSpeed = speed,
    )
}
