// SPDX-FileCopyrightText: 2027 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.login

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import io.github.saltboard.R
import io.github.saltboard.core.ui.Format
import io.github.saltboard.core.ui.components.saltboardButtonShapes
import io.github.saltboard.core.ui.theme.SaltboardSpacing
import io.github.saltboard.data.repository.SetAsideSessions

/**
 * Login after a change of the key (ADR 0026): joined sessions are still on the phone, and until
 * when they wait. The button asks first, as nobody can bring them back, and then calls [onRemove].
 */
@Composable
internal fun JoinedSessionsNote(onRemove: () -> Unit) {
    var asking by rememberSaveable { mutableStateOf(false) }
    Column(
        Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(SaltboardSpacing.xs),
    ) {
        Text(
            stringResource(R.string.login_joined_note, Format.integer(SetAsideSessions.DAYS)),
            style = MaterialTheme.typography.bodyMedium,
        )
        TextButton(onClick = { asking = true }, shapes = saltboardButtonShapes()) {
            Text(stringResource(R.string.login_joined_remove))
        }
    }
    if (asking) {
        RemoveDialog(
            onConfirm = {
                asking = false
                onRemove()
            },
            onDismiss = { asking = false },
        )
    }
}

/** The text scrolls where the window is too small for it. */
@Composable
private fun RemoveDialog(onConfirm: () -> Unit, onDismiss: () -> Unit) = AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text(stringResource(R.string.login_joined_remove_title)) },
    text = {
        Column(Modifier.verticalScroll(rememberScrollState())) {
            Text(stringResource(R.string.login_joined_remove_text))
        }
    },
    confirmButton = {
        TextButton(onClick = onConfirm, shapes = saltboardButtonShapes()) {
            Text(stringResource(R.string.login_joined_remove_confirm))
        }
    },
    dismissButton = {
        TextButton(onClick = onDismiss, shapes = saltboardButtonShapes()) {
            Text(stringResource(R.string.action_cancel))
        }
    },
)
