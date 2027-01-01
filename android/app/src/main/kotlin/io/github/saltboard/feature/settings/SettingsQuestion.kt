// SPDX-FileCopyrightText: 2027 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.settings

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import io.github.saltboard.R
import io.github.saltboard.core.ui.Format
import io.github.saltboard.core.ui.components.saltboardButtonShapes
import io.github.saltboard.core.ui.theme.SaltboardSpacing
import io.github.saltboard.data.repository.KeyChangeEffect
import io.github.saltboard.data.repository.SetAsideSessions

/**
 * What Settings asks before it removes something: the [title], the [text] that names what goes and
 * what stays, and the button that does it, [confirm].
 */
enum class SettingsQuestion(
    @param:StringRes val title: Int,
    @param:StringRes val text: Int,
    @param:StringRes val confirm: Int,
) {
    /** Removes the same as [LogOut] but the joined sessions, which its dialog names too. */
    ReplaceKey(
        R.string.settings_replace_key_title,
        R.string.settings_replace_key_text,
        R.string.settings_replace_key,
    ),
    ClearSavedData(
        R.string.settings_clear_cache_title,
        R.string.settings_clear_cache_text,
        R.string.settings_clear_cache_confirm,
    ),
    Reset(
        R.string.settings_reset_title,
        R.string.settings_reset_text,
        R.string.settings_reset_confirm,
    ),
    LogOut(
        R.string.settings_log_out_title,
        R.string.settings_log_out_text,
        R.string.settings_log_out,
    ),
    ;

    /** Test tag of the row or button that opens the question; the QA screenshots tap it. */
    val opensTag: String get() = "question-$name"
}

/**
 * Asks [question]. Replacing the key also says what happens to the [joined] sessions, if there are
 * any: they come back, or they go. With [weightHidden] the reset also says that the weight is shown
 * again, which somebody may have hidden for a reason. The text scrolls where the window is too
 * small for it.
 */
@Composable
internal fun SettingsQuestionDialog(
    question: SettingsQuestion,
    weightHidden: Boolean,
    joined: KeyChangeEffect,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) = AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text(stringResource(question.title)) },
    text = {
        Column(
            Modifier.verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(SaltboardSpacing.s),
        ) {
            Text(stringResource(question.text))
            if (question == SettingsQuestion.ReplaceKey) JoinedOnKeyChange(joined)
            if (question == SettingsQuestion.Reset && weightHidden) {
                Text(stringResource(R.string.settings_reset_weight))
            }
        }
    },
    confirmButton = {
        TextButton(onClick = onConfirm, shapes = saltboardButtonShapes()) {
            Text(stringResource(question.confirm))
        }
    },
    dismissButton = {
        TextButton(onClick = onDismiss, shapes = saltboardButtonShapes()) {
            Text(stringResource(R.string.action_cancel))
        }
    },
)

/** The sentence on the joined sessions; none without them. */
@Composable
private fun JoinedOnKeyChange(effect: KeyChangeEffect) = when (effect) {
    KeyChangeEffect.NoneJoined -> Unit

    KeyChangeEffect.Wait -> {
        val days = Format.integer(SetAsideSessions.DAYS)
        Text(stringResource(R.string.settings_replace_key_joined, days))
    }

    KeyChangeEffect.Deleted -> Text(stringResource(R.string.settings_replace_key_joined_deleted))
}
