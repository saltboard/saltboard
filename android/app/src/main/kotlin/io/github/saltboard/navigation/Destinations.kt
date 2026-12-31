// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.navigation

import androidx.compose.runtime.Composable
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
import androidx.navigation.compose.composable
import androidx.navigation.toRoute
import io.github.saltboard.feature.devoptions.DeveloperOptionsScreen
import io.github.saltboard.feature.devoptions.NetworkLogEntryScreen
import io.github.saltboard.feature.devoptions.NetworkLogScreen

/**
 * A `composable<T>` destination inside [SaltboardDestinationFrame] (predictive-back card,
 * shared-element scope).
 */
internal inline fun <reified T : Any> NavGraphBuilder.destination(
    controller: PredictiveBackController,
    noinline content: @Composable (NavBackStackEntry) -> Unit,
) {
    composable<T> { entry -> SaltboardDestinationFrame(entry, controller) { content(entry) } }
}

/**
 * The hidden developer options (#224): their screen, the network log and one entry of it, pushed
 * from Settings on the current stack.
 */
internal fun NavGraphBuilder.developerOptionsDestinations(
    controller: PredictiveBackController,
    navController: NavHostController,
    taps: TapNavigator,
) {
    destination<DeveloperOptionsRoute>(controller) {
        DeveloperOptionsScreen(
            onBack = { navController.popBackStack() },
            onOpenLog = { taps.open(NetworkLogRoute) },
        )
    }
    destination<NetworkLogRoute>(controller) {
        NetworkLogScreen(
            onBack = { navController.popBackStack() },
            onOpenEntry = { id -> taps.open(NetworkLogEntryRoute(id)) },
        )
    }
    destination<NetworkLogEntryRoute>(controller) { entry ->
        NetworkLogEntryScreen(
            entryId = entry.toRoute<NetworkLogEntryRoute>().entryId,
            onBack = { navController.popBackStack() },
        )
    }
}
