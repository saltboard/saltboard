// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner

/**
 * Calls [onVisible] when the screen starts (app in the foreground, screen shown) and [onHidden]
 * when it stops or leaves the composition (tab switch, pushed screen, app in the background).
 * Prefetch uses it, so nothing is fetched for a screen nobody looks at
 * (android/docs/architecture.md section 10.2, rule 7).
 */
@Composable
fun VisibilityEffect(onVisible: () -> Unit, onHidden: () -> Unit) {
    val owner = LocalLifecycleOwner.current
    val visible by rememberUpdatedState(onVisible)
    val hidden by rememberUpdatedState(onHidden)
    DisposableEffect(owner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START -> visible()
                Lifecycle.Event.ON_STOP -> hidden()
                else -> Unit
            }
        }
        owner.lifecycle.addObserver(observer)
        onDispose {
            owner.lifecycle.removeObserver(observer)
            hidden()
        }
    }
}
