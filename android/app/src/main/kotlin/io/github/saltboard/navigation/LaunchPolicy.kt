// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.navigation

import io.github.saltboard.feature.trends.TrendsPeriod

/**
 * Which tab the app opens on (docs/ux-period-navigation.md 6). Pure, so the rules are unit-tested.
 *
 * - A cold start opens the tab that was shown last, at its current period: Today on today, Trends
 *   on the current week or month, whichever length was shown last (the period lives in each
 *   screen's ViewModel and is never restored), Activities with its stored filter. Pushed screens
 *   are not restored.
 * - An explicit request (a future widget, notification or shortcut) wins over the stored tab.
 * - Recreating the activity (rotation, language change, process death while in Recents) is not a
 *   launch: the system restores the back stack as it was, and this policy is not asked. That back
 *   stack always comes from the running build: installing an update force-stops the app and
 *   finishes its activities, so a route a later build removes is never restored. Only the stored
 *   tab name outlives an update, and [startTab] decodes it tolerantly.
 * - The tab the app opened on is the root of the session's back stack: Back from another tab
 *   returns to it, Back on it leaves the app.
 */
internal object LaunchPolicy {
    /**
     * The tab to open on a cold start: [requested] when set, else the stored [lastTab] (a
     * [TopLevelDestination] name), else Today. The name of a [TrendsPeriod] is Trends: a build with
     * a tab for each length stores it. An unknown name (a tab renamed or removed in a later build)
     * falls back to Today.
     */
    fun startTab(lastTab: String?, requested: TopLevelDestination? = null): TopLevelDestination =
        requested
            ?: TopLevelDestination.entries.firstOrNull { it.name == lastTab }
            ?: TopLevelDestination.Trends.takeIf { length(lastTab) != null }
            ?: TopLevelDestination.Today

    /**
     * The length Trends opens with: the one [lastTab] names (see [startTab]), which is newer than
     * any [stored] one, else the [stored] length, else the week.
     */
    fun trendsLength(stored: String?, lastTab: String?): TrendsPeriod =
        length(lastTab) ?: length(stored) ?: TrendsPeriod.Week

    private fun length(name: String?): TrendsPeriod? =
        TrendsPeriod.entries.firstOrNull { it.name == name }

    /**
     * The name to store while [current] is shown, or null to keep the stored one: Login and screens
     * pushed on a tab (details, Settings) do not change the remembered tab.
     */
    fun tabToStore(current: TopLevelDestination?): String? = current?.name
}
