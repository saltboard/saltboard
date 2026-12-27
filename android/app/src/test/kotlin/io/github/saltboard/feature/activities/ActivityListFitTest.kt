// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.activities

import androidx.compose.runtime.Composable
import io.github.saltboard.core.metric.ActivityTotals
import io.github.saltboard.core.ui.components.ActivityTotalsLine
import io.github.saltboard.core.ui.session.ConnectedSessionOffer
import io.github.saltboard.data.model.ActivityListItem
import io.github.saltboard.data.model.ActivityType
import io.github.saltboard.feature.today.TodayFitTest
import io.github.saltboard.testing.WindowSize
import io.github.saltboard.testing.shippedLanguages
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
class ActivityListFitTest(private val language: String) : TodayFitTest(language) {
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

    /** An ordinary day; the name of its value is long in many languages. */
    private fun usual(type: String) = activity(type).copy(
        startTimeLocal = "2026-12-21 07:30:00",
        duration = 5_100.0,
        distance = 13_300.0,
        maxSpeed = 4.2,
    )

    @Test
    fun theRowsAreWhole() {
        assertWhole(rows)
        // The name of the value wraps before the facts do: at most one of them has a second line.
        // Chinese writes its units out ("15.0 公里/小时"), so each of the four facts has a line.
        val height = if (language.startsWith("zh")) 128 else 116
        assertLow(WindowSize(360, 1f), height, "usual surf", "usual ride", "usual run")
    }

    private val rows = mapOf<String, @Composable () -> Unit>(
        "swim" to { ActivityRow(activity("open_water_swimming"), onClick = {}) },
        "ride" to { ActivityRow(activity("road_biking"), onClick = {}) },
        "strength" to { ActivityRow(activity("strength_training"), onClick = {}) },
        "long name" to {
            ActivityRow(activity("hiking", "Sunday hike around the whole lake"), onClick = {})
        },
        "joined" to { ActivityRow(activity("wakesurfing"), onClick = {}, parts = 3) },
        "bare" to { ActivityRow(ListItemWithoutNumbers, onClick = {}) },
        "usual surf" to { ActivityRow(usual("wakesurfing"), onClick = {}) },
        "usual ride" to { ActivityRow(usual("road_biking"), onClick = {}) },
        "usual run" to { ActivityRow(usual("running"), onClick = {}) },
    )

    @Test
    fun theOffersAndTheMonthsAreWhole() = assertWhole(
        mapOf(
            "offer" to { Offer(count = 2, breakSeconds = 1_800.0) },
            "in a row" to { Offer(count = 3, breakSeconds = null) },
            "month" to { MonthHeader(YearMonth.of(2026, 9), MonthTotals) },
            "totals" to { ActivityTotalsLine(ListTotals) },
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

        /** The totals of some years. */
        private val ListTotals = MonthTotals.copy(
            waterS = 88 * 3_600.0 + 6 * 60,
            distanceM = 2_333_000.0,
            activeKcal = 98_450.0,
        )

        @JvmStatic
        @ParameterizedRobolectricTestRunner.Parameters(name = "{0}")
        fun languages(): List<Array<Any>> = shippedLanguages()
    }
}
