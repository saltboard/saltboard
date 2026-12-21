// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.activities

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.hasAnyDescendant
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onFirst
import io.github.saltboard.core.ui.AppLocale
import io.github.saltboard.data.model.ActivityListItem
import io.github.saltboard.data.model.ActivityType
import io.github.saltboard.testing.FakeAppLanguage
import io.github.saltboard.testing.exposedTexts
import io.github.saltboard.testing.talkBackText
import org.junit.After
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * What TalkBack reads for a whole Activities row ([ActivityRow]), from the row's own node as
 * accessibility gets it (#268): the trailing pace of a swim and the split of a rowing session in
 * words ("3:04 per 100 meters"), and the visible symbol ("3:04 /100 m") nowhere in the row, so a
 * screen reader cannot pick it instead of the spoken form.
 */
@RunWith(RobolectricTestRunner::class)
@Config(
    sdk = [35],
    qualifiers = "en-rUS-w411dp-h914dp-mdpi",
    application = android.app.Application::class,
)
class ActivityRowTalkBackTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    @Before
    fun setUp() {
        AppLocale.load(FakeAppLanguage(system = listOf("en-US")))
    }

    @After
    fun tearDown() {
        AppLocale.unload()
    }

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

    private fun assertRowReads(item: ActivityListItem, spoken: String, symbol: String) {
        compose.setContent {
            MaterialTheme {
                Column { ActivityRow(item, index = 0, count = 1, onClick = {}) }
            }
        }
        val row = compose.onAllNodes(
            hasClickAction() and hasAnyDescendant(hasText(item.activityName!!)),
            useUnmergedTree = true,
        ).onFirst().fetchSemanticsNode()
        val announced = row.talkBackText()
        assertTrue(announced, spoken in announced)
        assertFalse(announced, symbol in announced)
        val texts = row.exposedTexts()
        assertFalse(texts.toString(), texts.any { symbol in it })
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
