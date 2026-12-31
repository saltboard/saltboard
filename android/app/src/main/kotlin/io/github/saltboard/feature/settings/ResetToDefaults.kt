// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.settings

import androidx.activity.compose.LocalActivity
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ListItemShapes
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.withResumed
import io.github.saltboard.R
import io.github.saltboard.core.ui.AppLocale
import io.github.saltboard.core.ui.components.saltboardButtonShapes
import io.github.saltboard.core.ui.theme.SaltboardSpacing
import io.github.saltboard.data.reset.AppReset
import io.github.saltboard.data.reset.ResetMessagePlace
import io.github.saltboard.data.reset.ResetOutcome

/** The row "Reset to defaults", which the QA screenshots tap to show its dialog. */
const val RESET_ROW_TAG = "reset-to-defaults"

/** A row that does something with what the app has stored; [hint] says what goes and what stays. */
@Composable
internal fun StoredDataRow(
    @StringRes title: Int,
    @StringRes hint: Int,
    shapes: ListItemShapes,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) = SegmentedListItem(
    onClick = onClick,
    shapes = shapes,
    modifier = modifier.semantics { role = Role.Button },
    supportingContent = { Text(stringResource(hint)) },
) { Text(stringResource(title)) }

/** Settings → "Reset to defaults" ([onClick] asks first). */
@Composable
internal fun ResetRow(shapes: ListItemShapes, onClick: () -> Unit) = StoredDataRow(
    R.string.settings_reset,
    R.string.settings_reset_hint,
    shapes,
    Modifier.testTag(RESET_ROW_TAG),
    onClick,
)

/**
 * Asks before "Reset to defaults", as it cannot be undone. With [weightHidden] it also says that
 * the weight is shown again, which somebody may have hidden for a reason. The text scrolls where
 * the window is too small for it.
 */
@Composable
internal fun ResetDialog(weightHidden: Boolean, onReset: () -> Unit, onDismiss: () -> Unit) =
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.settings_reset_title)) },
        text = {
            Column(
                Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(SaltboardSpacing.s),
            ) {
                Text(stringResource(R.string.settings_reset_text))
                if (weightHidden) Text(stringResource(R.string.settings_reset_weight))
            }
        },
        confirmButton = {
            TextButton(onClick = onReset, shapes = saltboardButtonShapes()) {
                Text(stringResource(R.string.settings_reset_confirm))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, shapes = saltboardButtonShapes()) {
                Text(stringResource(R.string.action_cancel))
            }
        },
    )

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
