// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.settings

import androidx.activity.compose.LocalActivity
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.withResumed
import io.github.saltboard.R
import io.github.saltboard.core.ui.AppLocale
import io.github.saltboard.data.reset.AppReset
import io.github.saltboard.data.reset.ResetMessagePlace
import io.github.saltboard.data.reset.ResetOutcome

/**
 * Shows once in [snackbar] how a "Reset to defaults" ended ([outcome]), then calls [onShown]. Today
 * has it, and Settings for a reset that is not complete, as the person is still there then; when
 * both are on screen, [mayShow] picks one. While the texts on screen are still in the language that
 * goes, it waits: the activity is about to be created again. One that is created again while the
 * message shows (a rotation, too) shows it anew.
 */
@Composable
fun ResetMessage(
    outcome: ResetOutcome?,
    snackbar: SnackbarHostState,
    mayShow: (ResetOutcome) -> Boolean,
    onShown: (ResetOutcome) -> Unit,
) {
    val activity = LocalActivity.current
    val message = stringResource(
        if (outcome?.complete == false) {
            R.string.settings_not_complete
        } else {
            R.string.settings_reset_done
        },
    )
    val locales = LocalConfiguration.current.locales
    val language = AppLocale.stringsTag(List(locales.size()) { locales[it] })
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val ready = outcome?.takeIf { it.applied && it.leavingLanguage != language }
    LaunchedEffect(ready?.number) {
        if (ready == null) return@LaunchedEffect
        // A screen that is on its way out would show it for a moment only.
        lifecycle.withResumed { }
        if (!mayShow(ready)) return@LaunchedEffect
        try {
            snackbar.showSnackbar(message)
        } finally {
            if (activity?.isChangingConfigurations != true) onShown(ready)
        }
    }
}

/**
 * Today's place for the message: a complete reset leads there, and the person may have gone there.
 */
fun resetMessageSlot(reset: AppReset): @Composable (SnackbarHostState) -> Unit = { snackbar ->
    val outcome by reset.outcome.collectAsStateWithLifecycle()
    ResetMessage(
        outcome,
        snackbar,
        mayShow = { reset.mayShow(it, ResetMessagePlace.Today) },
        onShown = reset::messageShown,
    )
}
