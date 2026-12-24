// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.activities

import androidx.compose.runtime.Composable
import io.github.saltboard.core.metric.ActivityTotals
import io.github.saltboard.core.ui.session.ConnectedSessionOffer
import io.github.saltboard.data.model.ActivityListItem
import io.github.saltboard.data.model.ActivityType
import io.github.saltboard.feature.today.TodayFitTest
import java.time.YearMonth
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.ParameterizedRobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The rows, offers and month headers of the list show every text whole ([TodayFitTest]). */
@RunWith(ParameterizedRobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = android.app.Application::class)
class ActivityListFitTest(language: String) : TodayFitTest(language) {
    private fun activity(type: String, name: String? = null) = ActivityListItem(
        activityId = 1,
        activityName = name,
        activityType = ActivityType(typeKey = type),
        startTimeLocal = "2026-09-30 22:58:00",
        duration = 12 * 3_600.0 + 58 * 60,
        distance = 123_400.0,
        averageSpeed = 2.8,
        maxSpeed = 11.4,
        averageHR = 158.0,
    )

    @Test
    fun theRowsAreWhole() = assertWhole(
        mapOf(
            "swim" to { ActivityRow(activity("open_water_swimming"), onClick = {}) },
            "ride" to { ActivityRow(activity("road_biking"), onClick = {}) },
            "strength" to { ActivityRow(activity("strength_training"), onClick = {}) },
            "long name" to {
                ActivityRow(activity("hiking", "Sunday hike around the whole lake"), onClick = {})
            },
            "joined" to { ActivityRow(activity("wakesurfing"), onClick = {}, parts = 3) },
            "bare" to { ActivityRow(ListItemWithoutNumbers, onClick = {}) },
        ),
    )

    @Test
    fun theOffersAndTheMonthsAreWhole() = assertWhole(
        mapOf(
            "offer" to { Offer(count = 2, breakSeconds = 1_800.0) },
            "in a row" to { Offer(count = 3, breakSeconds = null) },
            "month" to { MonthHeader(YearMonth.of(2026, 9), MonthTotals) },
            "month without totals" to { MonthHeader(YearMonth.of(2026, 9), totals = null) },
        ),
    )

    @Composable
    private fun Offer(count: Int, breakSeconds: Double?) = ConnectedSessionOffer(
        "open_water_swimming",
        count,
        breakSeconds,
        onJoin = {},
        onKeepApart = {},
        lineStart = BADGE_MIDDLE,
    )

    companion object {
        private val ListItemWithoutNumbers = ActivityListItem(
            activityId = 2,
            activityType = ActivityType(typeKey = "resort_skiing_snowboarding"),
        )

        private val MonthTotals = ActivityTotals(
            count = 128,
            durationS = 123 * 3_600.0 + 58 * 60,
            waterS = 0.0,
            allInWater = false,
            distanceM = null,
            activeKcal = null,
        )

        @JvmStatic
        @ParameterizedRobolectricTestRunner.Parameters(name = "{0}")
        fun languages(): List<Array<Any>> = shippedLanguages()
    }
}
