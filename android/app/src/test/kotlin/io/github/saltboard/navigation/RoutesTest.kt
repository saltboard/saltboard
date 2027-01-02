// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.navigation

import io.github.saltboard.R
import io.github.saltboard.core.metric.CaloriesView
import kotlinx.serialization.KSerializer
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Navigation routes are serialized by navigation-compose into the back stack (and restored after
 * process death): every route must survive the round trip with its arguments.
 */
class RoutesTest {
    private fun <T> roundTrip(serializer: KSerializer<T>, route: T): T =
        Json.decodeFromString(serializer, Json.encodeToString(serializer, route))

    @Test
    fun routesWithArgumentsSurviveTheRoundTrip() {
        val detail = ActivityDetailRoute(activityId = 42L)
        assertEquals(detail, roundTrip(ActivityDetailRoute.serializer(), detail))
        val share = ShareRoute(activityId = 7L)
        assertEquals(share, roundTrip(ShareRoute.serializer(), share))
        val day = DayRoute(date = "2026-11-02")
        assertEquals(day, roundTrip(DayRoute.serializer(), day))
        val metric = MetricDetailRoute(metric = "Hrv", date = "2026-11-02", range = "Week")
        assertEquals(metric, roundTrip(MetricDetailRoute.serializer(), metric))
        assertEquals(CaloriesView.All.name, metric.caloriesView)
        val active = metric.copy(caloriesView = CaloriesView.Active.name)
        assertEquals(active, roundTrip(MetricDetailRoute.serializer(), active))
        val filtered = FilteredActivitiesRoute(group = "Run", start = "2026-11-01", end = null)
        val back = roundTrip(FilteredActivitiesRoute.serializer(), filtered)
        assertEquals(filtered, back)
        assertNotSame(filtered, back)
        val license = LicenseTextRoute(license = "Apache2")
        assertEquals(license, roundTrip(LicenseTextRoute.serializer(), license))
        val logEntry = NetworkLogEntryRoute(entryId = 12L)
        assertEquals(logEntry, roundTrip(NetworkLogEntryRoute.serializer(), logEntry))
    }

    @Test
    fun objectRoutesStaySingletons() {
        assertEquals(LoginRoute, roundTrip(LoginRoute.serializer(), LoginRoute))
        assertEquals(TodayRoute, roundTrip(TodayRoute.serializer(), TodayRoute))
        assertEquals(TrendsRoute, roundTrip(TrendsRoute.serializer(), TrendsRoute))
        assertEquals(ActivitiesRoute, roundTrip(ActivitiesRoute.serializer(), ActivitiesRoute))
        assertEquals(MeRoute, roundTrip(MeRoute.serializer(), MeRoute))
        assertEquals(AllMetricsRoute, roundTrip(AllMetricsRoute.serializer(), AllMetricsRoute))
        assertEquals(SettingsRoute, roundTrip(SettingsRoute.serializer(), SettingsRoute))
        val arrange = roundTrip(ArrangeTodayRoute.serializer(), ArrangeTodayRoute)
        assertEquals(ArrangeTodayRoute, arrange)
        assertEquals(LicensesRoute, roundTrip(LicensesRoute.serializer(), LicensesRoute))
        assertEquals(LanguageRoute, roundTrip(LanguageRoute.serializer(), LanguageRoute))
        assertEquals(
            DeveloperOptionsRoute,
            roundTrip(DeveloperOptionsRoute.serializer(), DeveloperOptionsRoute),
        )
        assertEquals(NetworkLogRoute, roundTrip(NetworkLogRoute.serializer(), NetworkLogRoute))
    }

    @Test
    fun navigationBarHasTheProductDestinations() {
        val bar = TopLevelDestination.entries
        assertEquals(
            listOf(TodayRoute, TrendsRoute, ActivitiesRoute, MeRoute),
            bar.map {
                it.route
            },
        )
        assertEquals(R.string.nav_activities, TopLevelDestination.Activities.label)
        // Filled icon when selected, outlined otherwise: always two different vectors.
        assertTrue(bar.all { it.icon != it.selectedIcon })
        assertTrue(bar.all { it.icon.defaultWidth.value > 0f })
    }
}
