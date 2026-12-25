// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.navigation

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.navigation.NavHostController
import androidx.navigation.NavOptionsBuilder
import io.github.saltboard.core.ui.haptics.SaltboardHaptic
import io.github.saltboard.core.ui.haptics.perform

/**
 * Opens the page a tap leads to, with the click of such a tap (android/docs/design.md §8): the one
 * place where it plays, whatever was tapped. Navigation without a tap (sign-in, sign-out, a page
 * that closes itself) calls the [controller] and stays silent; `HapticRulesTest` lists those calls.
 */
internal class TapNavigator(
    private val controller: NavHostController,
    private val haptics: HapticFeedback,
) {
    /** Opens [route]. */
    fun open(route: Any, options: NavOptionsBuilder.() -> Unit = {}) {
        haptics.perform(SaltboardHaptic.Open)
        controller.navigate(route, options)
    }

    /** Opens the page right below the shown one, by going back to it. */
    fun openBelow() {
        haptics.perform(SaltboardHaptic.Open)
        controller.popBackStack()
    }
}

@Composable
internal fun rememberTapNavigator(controller: NavHostController): TapNavigator {
    val haptics = LocalHapticFeedback.current
    return remember(controller, haptics) { TapNavigator(controller, haptics) }
}

/**
 * [onTab] for a tap on a tab: it clicks when the tab is not the [shown] one. A tab chosen by
 * dragging along the floating bar has ticked on release and calls [onTab] itself. A tap on the
 * [shown] tab clicks in its screen, and only when it changes the period.
 */
@Composable
internal fun tabTap(
    shown: TopLevelDestination?,
    onTab: (TopLevelDestination) -> Unit,
): (TopLevelDestination) -> Unit {
    val haptics = LocalHapticFeedback.current
    return { tab ->
        if (tab != shown) haptics.perform(SaltboardHaptic.Open)
        onTab(tab)
    }
}
