// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.ui.session

import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import io.github.saltboard.R
import io.github.saltboard.core.ui.Format
import io.github.saltboard.data.model.OutingsChange
import io.github.saltboard.data.model.OutingsEdit
import io.github.saltboard.data.model.OutingsNotice
import kotlinx.coroutines.launch

/**
 * Says in [snackbar] what the last edit of the joined sessions did ([notice]), with "Undo".
 *
 * @param onJoined opens the joined view, which then says it; null on the joined view itself, which
 *   leaves the message about separating to the screen it goes back to.
 * @param onShown the notice is taken: no other screen shows it.
 */
@Composable
fun SessionNotices(
    notice: OutingsNotice?,
    snackbar: SnackbarHostState,
    onUndo: (OutingsChange) -> Unit,
    onShown: () -> Unit,
    onJoined: ((Long) -> Unit)? = null,
) {
    val scope = rememberCoroutineScope()
    val change = (notice as? OutingsNotice.Done)?.change
    // The newest session: the row of joined sessions stands where it stood.
    val joinedId = change?.takeIf { it.edit == OutingsEdit.Joined }?.ids?.maxOrNull()
    val text = when {
        notice == OutingsNotice.NotStored -> stringResource(R.string.sessions_not_stored)
        change == null -> null
        else -> noticeText(change)
    }
    val undo = stringResource(R.string.share_sessions_undo)
    val currentUndo by rememberUpdatedState(onUndo)
    LaunchedEffect(notice) {
        val leaving = onJoined == null && change?.edit == OutingsEdit.Separated
        if (text == null || leaving) return@LaunchedEffect
        if (joinedId != null && onJoined != null) {
            onJoined(joinedId)
            return@LaunchedEffect
        }
        onShown()
        // Outside this effect, which taking the notice restarts.
        scope.launch {
            val result = snackbar.showSnackbar(
                text,
                actionLabel = undo.takeIf { change != null },
                duration = if (change == null) SnackbarDuration.Short else SnackbarDuration.Long,
            )
            if (result == SnackbarResult.ActionPerformed && change != null) currentUndo(change)
        }
    }
}

@Composable
private fun noticeText(change: OutingsChange): String = when (change.edit) {
    OutingsEdit.Joined -> {
        val parts = change.after.partsOf(change.ids.first()).size
        pluralStringResource(R.plurals.sessions_joined_only_here, parts, Format.integer(parts))
    }

    OutingsEdit.Separated -> stringResource(R.string.share_sessions_separated)

    OutingsEdit.KeptApart -> stringResource(R.string.sessions_kept_apart)
}
