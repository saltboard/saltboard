// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.navigation

import androidx.annotation.StringRes
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Today
import androidx.compose.material.icons.outlined.Today
import androidx.compose.ui.graphics.vector.ImageVector
import io.github.saltboard.R
import io.github.saltboard.core.metric.CaloriesView
import io.github.saltboard.core.ui.art.MeFilledIcon
import io.github.saltboard.core.ui.art.MeOutlinedIcon
import io.github.saltboard.core.ui.art.SurferFilledIcon
import io.github.saltboard.core.ui.art.SurferOutlinedIcon
import io.github.saltboard.core.ui.art.TrendsFilledIcon
import io.github.saltboard.core.ui.art.TrendsOutlinedIcon
import kotlinx.serialization.Serializable

/*
 * Type-safe navigation routes (navigation-compose). One route per screen.
 * Add a route here, then a composable<Route> entry in SaltboardNavHost.
 */

@Serializable
data object LoginRoute

@Serializable
data object TodayRoute

/** One week or one month; which of the two is a choice kept outside the route (`SaltboardApp`). */
@Serializable
data object TrendsRoute

@Serializable
data object ActivitiesRoute

/** How the person is doing over the years (docs/ux-me.md); the way to the settings. */
@Serializable
data object MeRoute

/** The list of every metric with a detail (docs/ux-me.md section 8), pushed from Me. */
@Serializable
data object AllMetricsRoute

@Serializable
data class ActivityDetailRoute(val activityId: Long)

/**
 * The joined sessions that hold [activityId] (docs/ux-activity-extras.md 3.6), pushed from their
 * row and after "Join".
 */
@Serializable
data class JoinedRoute(val activityId: Long)

/** Share image of an activity (docs/ux-activity-extras.md 3), pushed from the activity detail. */
@Serializable
data class ShareRoute(val activityId: Long)

/**
 * One day (Today content for [date], ISO `YYYY-MM-DD`), pushed from the Month calendar of Trends.
 * Not a top-level destination, so the nav bar is hidden (docs/ux-period-navigation.md section 5).
 */
@Serializable
data class DayRoute(val date: String)

/**
 * Metric detail (docs/ux-metric-detail.md): [metric] is a `DetailMetric` name, [date] ISO
 * `YYYY-MM-DD`, [range] a `DetailRange` name and [caloriesView] the `CaloriesView` name that the
 * calories open with. Pushed on the current tab's stack; the nav bar is
 * hidden.
 */
@Serializable
data class MetricDetailRoute(
    val metric: String,
    val date: String,
    val range: String,
    val caloriesView: String = CaloriesView.All.name,
)

/**
 * Activities list filtered to a type group ([group] = `ActivityGroup` name) and a date range (ISO
 * dates), pushed from the sports and the activity time of Trends and from Me on the current tab's
 * stack. Null = no such filter.
 */
@Serializable
data class FilteredActivitiesRoute(val group: String?, val start: String?, val end: String?)

@Serializable
data object SettingsRoute

/** "Arrange Today" (docs/ux-home.md 4.1), pushed from the end of Today and from Settings. */
@Serializable
data object ArrangeTodayRoute

/** The app language picker, pushed from Settings → Language (docs/ux-i18n.md 1.1). */
@Serializable
data object LanguageRoute

/** Open-source licences, pushed from Settings → Data and privacy. */
@Serializable
data object LicensesRoute

/** Full text of one licence; [license] is an `OssLicense` name. */
@Serializable
data class LicenseTextRoute(val license: String)

/** The hidden developer options (#224), pushed from Settings once they are on. */
@Serializable
data object DeveloperOptionsRoute

/** The developer options' network log, pushed from Developer options. */
@Serializable
data object NetworkLogRoute

/**
 * One network log entry in full; [entryId] is its id in the in-memory log, so after a restart
 * (the log does not survive the process) the screen finds nothing and goes back.
 */
@Serializable
data class NetworkLogEntryRoute(val entryId: Long)

/**
 * Destinations of the navigation bar/rail (product.md: Today, Trends, Activities, Me).
 * M3E nav items change the icon style with the pill indicator: [selectedIcon] (filled) when
 * selected, [icon] (outlined) otherwise.
 */
enum class TopLevelDestination(
    val route: Any,
    @StringRes val label: Int,
    val icon: ImageVector,
    val selectedIcon: ImageVector,
) {
    Today(TodayRoute, R.string.nav_today, Icons.Outlined.Today, Icons.Filled.Today),
    Trends(TrendsRoute, R.string.nav_trends, TrendsOutlinedIcon, TrendsFilledIcon),
    Activities(
        ActivitiesRoute,
        R.string.nav_activities,
        SurferOutlinedIcon,
        SurferFilledIcon,
    ),
    Me(MeRoute, R.string.nav_me, MeOutlinedIcon, MeFilledIcon),
}
