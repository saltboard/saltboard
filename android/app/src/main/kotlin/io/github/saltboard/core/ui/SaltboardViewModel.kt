// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import io.github.saltboard.di.AppContainer

/** The app's [AppContainer], provided at the root of the composition (MainActivity). */
val LocalAppContainer =
    staticCompositionLocalOf<AppContainer> { error("AppContainer not provided") }

/**
 * Creates (or returns) a ViewModel scoped to the current NavBackStackEntry, built from the container:
 * ```
 * val vm = saltboardViewModel { TodayViewModel(it.repository) }
 * ```
 */
@Composable
inline fun <reified VM : ViewModel> saltboardViewModel(
    key: String? = null,
    crossinline create: (AppContainer) -> VM,
): VM {
    val container = LocalAppContainer.current
    return viewModel(
        key = key,
        factory = viewModelFactory { initializer { create(container) } },
    )
}
