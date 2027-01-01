// SPDX-FileCopyrightText: 2027 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.settings

import androidx.annotation.StringRes
import androidx.compose.material3.ListItemShapes
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import io.github.saltboard.R
import io.github.saltboard.core.ui.components.SegmentedGroup

/**
 * Settings → Clear and reset: "Clear saved data" and "Reset to defaults". Both ask first
 * ([SettingsQuestion]).
 */
@Composable
internal fun ClearAndResetGroup(onClear: () -> Unit, onReset: () -> Unit) = SegmentedGroup {
    row { shapes ->
        QuestionRow(
            SettingsQuestion.ClearSavedData,
            R.string.settings_clear_cache,
            R.string.settings_clear_cache_hint,
            shapes,
            onClear,
        )
    }
    row { shapes ->
        QuestionRow(
            SettingsQuestion.Reset,
            R.string.settings_reset,
            R.string.settings_reset_hint,
            shapes,
            onReset,
        )
    }
}

/** A row that asks [question] before it acts; its [hint] says what goes and what stays. */
@Composable
internal fun QuestionRow(
    question: SettingsQuestion,
    @StringRes title: Int,
    @StringRes hint: Int,
    shapes: ListItemShapes,
    onClick: () -> Unit,
) = SegmentedListItem(
    onClick = onClick,
    shapes = shapes,
    modifier = Modifier.testTag(question.opensTag).semantics { role = Role.Button },
    supportingContent = { Text(stringResource(hint)) },
) { Text(stringResource(title)) }
