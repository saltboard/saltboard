// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.login

import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputConnection
import androidx.annotation.StringRes
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.InterceptPlatformTextInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.PlatformTextInputMethodRequest
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import io.github.saltboard.R
import io.github.saltboard.core.ui.CompactLayout
import io.github.saltboard.core.ui.LocalClockFormat
import io.github.saltboard.core.ui.LocalUnitSystem
import io.github.saltboard.core.ui.components.ClockFormatToggle
import io.github.saltboard.core.ui.components.SaltboardLoadingIndicator
import io.github.saltboard.core.ui.components.UnitSystemToggle
import io.github.saltboard.core.ui.components.saltboardButtonShapes
import io.github.saltboard.core.ui.components.saltboardIconButtonShapes
import io.github.saltboard.core.ui.currentFontScale
import io.github.saltboard.core.ui.haptics.SaltboardHaptic
import io.github.saltboard.core.ui.haptics.linkOut
import io.github.saltboard.core.ui.haptics.perform
import io.github.saltboard.core.ui.openInBrowser
import io.github.saltboard.core.ui.theme.SaltboardSpacing
import io.github.saltboard.core.ui.windowWidthDp
import io.github.saltboard.core.units.ClockFormat
import io.github.saltboard.core.units.UnitSystem
import io.github.saltboard.data.auth.SessionManager

/**
 * The Login form, in the order of docs/ux-art.md 5.1: title, key field, Sign in, Create a key,
 * joined sessions that wait for their account ([JoinedSessionsNote], only then), units, time format
 * and the notes: where the key stays, the clipboard, "Unofficial, not affiliated with Garmin" and
 * "Built with AI. AI can make mistakes." (#157), each a plain text that TalkBack reads once.
 * Paste, show/hide, one shake + `Reject` haptic on error, and the loading indicator next to the
 * Sign in label.
 */
@Composable
internal fun ColumnScope.LoginForm(
    state: LoginUiState,
    onKeyChange: (String) -> Unit,
    onPaste: () -> Unit,
    onSignIn: () -> Unit,
    onUnitSystem: (UnitSystem) -> Unit,
    onClockFormat: (ClockFormat) -> Unit,
    onRemoveJoined: () -> Unit,
) {
    var keyVisible by rememberSaveable { mutableStateOf(false) }
    val haptics = LocalHapticFeedback.current
    val motion = MaterialTheme.motionScheme
    val shake = remember { Animatable(0f) }
    val fieldError = state.error?.takeIf { it != LoginError.SessionExpired }
    LaunchedEffect(fieldError) {
        if (fieldError != null) {
            haptics.perform(SaltboardHaptic.Error)
            for (offset in SHAKE_OFFSETS_DP) shake.animateTo(offset, motion.fastSpatialSpec())
        }
    }

    Text(
        stringResource(R.string.login_sheet_title),
        style = MaterialTheme.typography.titleMedium,
        modifier = Modifier.semantics { heading() },
    )
    NoPersonalizedLearning {
        OutlinedTextField(
            value = state.key,
            onValueChange = onKeyChange,
            modifier = Modifier
                .fillMaxWidth()
                .graphicsLayer { translationX = shake.value.dp.toPx() },
            label = { Text(stringResource(R.string.login_key_label)) },
            singleLine = true,
            isError = fieldError != null,
            supportingText = { state.error?.let { Text(stringResource(it.messageRes())) } },
            visualTransformation = keyTransformation(keyVisible),
            keyboardOptions = KeyboardOptions(
                keyboardType = KeyboardType.Password,
                imeAction = ImeAction.Done,
                autoCorrectEnabled = false,
            ),
            keyboardActions = KeyboardActions(onDone = { onSignIn() }),
            trailingIcon = {
                Row {
                    IconButton(
                        onClick = onPaste,
                        shapes = saltboardIconButtonShapes(),
                    ) {
                        Icon(
                            Icons.Filled.ContentPaste,
                            contentDescription = stringResource(R.string.login_paste),
                        )
                    }
                    IconButton(
                        onClick = { keyVisible = !keyVisible },
                        shapes = saltboardIconButtonShapes(),
                    ) {
                        Icon(
                            if (keyVisible) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                            contentDescription = stringResource(
                                if (keyVisible) {
                                    R.string.login_hide_key
                                } else {
                                    R.string.login_show_key
                                },
                            ),
                        )
                    }
                }
            },
        )
    }

    Button(
        onClick = onSignIn,
        shapes = saltboardButtonShapes(),
        enabled = !state.isSigningIn,
        modifier = Modifier.fillMaxWidth(),
    ) {
        // The label stays while signing in; the loading indicator sits next to it.
        if (state.isSigningIn) {
            SaltboardLoadingIndicator(Modifier.size(24.dp), color = LocalContentColor.current)
            Spacer(Modifier.width(SaltboardSpacing.xs))
        }
        Text(stringResource(R.string.login_sign_in))
    }
    OutlinedButton(
        onClick = linkOut { openInBrowser(it, SessionManager.CREATE_KEY_URL) },
        shapes = saltboardButtonShapes(),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null)
        Text(
            stringResource(R.string.login_create_key),
            modifier = Modifier.padding(start = SaltboardSpacing.xs),
        )
    }
    if (state.joinedSetAside) JoinedSessionsNote(onRemoveJoined)
    UnitsRow(onUnitSystem)
    ClockFormatRow(onClockFormat)
    for (note in listOf(
        R.string.login_note,
        R.string.login_clipboard_note,
        R.string.login_unofficial,
        R.string.login_ai_note,
    )) {
        Text(
            stringResource(note),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/**
 * "Units [Metric | Imperial]" (docs/ux-units.md 3): preselected from the phone's region; a tap
 * goes to [onSelect], which saves it at once, so the first screen after sign-in already uses it.
 * Settings changes it later.
 */
@Composable
internal fun UnitsRow(onSelect: (UnitSystem) -> Unit) = LabelledChoice(R.string.login_units_label) {
    UnitSystemToggle(LocalUnitSystem.current, onSelect, title = it)
}

/**
 * "Time [System | 12-hour | 24-hour]" (docs/ux-units.md 6): System preselected (the phone's own
 * setting); a tap goes to [onSelect], which saves it at once. Settings changes it later.
 */
@Composable
internal fun ClockFormatRow(onSelect: (ClockFormat) -> Unit) =
    LabelledChoice(R.string.login_clock_format_label) {
        ClockFormatToggle(LocalClockFormat.current, onSelect, title = it)
    }

/**
 * [toggle] beside its [label], or under it with very large text, so its labels stay whole. It gets
 * the label to read.
 */
@Composable
private fun LabelledChoice(@StringRes label: Int, toggle: @Composable (String) -> Unit) {
    val text = stringResource(label)
    val name = @Composable {
        Text(
            text,
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
    if (CompactLayout.oneItemPerLine(windowWidthDp(), currentFontScale())) {
        Column(
            Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(SaltboardSpacing.xs),
        ) {
            name()
            toggle(text)
        }
        return
    }
    Row(
        Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(SaltboardSpacing.m),
    ) {
        name()
        Box(Modifier.weight(1f)) { toggle(text) }
    }
}

/**
 * Asks the keyboard not to learn or store what is typed or pasted in [content]'s text fields
 * (`IME_FLAG_NO_PERSONALIZED_LEARNING`). The password input type already turns off suggestions;
 * this also covers keyboards that learn from password fields.
 */
@OptIn(ExperimentalComposeUiApi::class)
@Composable
private fun NoPersonalizedLearning(content: @Composable () -> Unit) {
    InterceptPlatformTextInput(
        interceptor = { request, nextHandler ->
            val privateRequest = object : PlatformTextInputMethodRequest {
                override fun createInputConnection(outAttributes: EditorInfo): InputConnection {
                    val connection = request.createInputConnection(outAttributes)
                    outAttributes.imeOptions =
                        outAttributes.imeOptions or EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING
                    return connection
                }
            }
            nextHandler.startInputMethod(privateRequest)
        },
        content = content,
    )
}

/** Dots instead of the characters of the key, unless it is [visible]. */
@Suppress("DEPRECATION") // The secure text field never lets the shown key be copied or cut.
private fun keyTransformation(visible: Boolean): VisualTransformation =
    if (visible) VisualTransformation.None else PasswordVisualTransformation()

/** Horizontal offsets of the one-time error shake, in dp (design.md 4). */
private val SHAKE_OFFSETS_DP = listOf(12f, -10f, 6f, -3f, 0f)

private fun LoginError.messageRes(): Int = when (this) {
    LoginError.Empty -> R.string.login_error_empty
    LoginError.Rejected -> R.string.login_error_rejected
    LoginError.Offline -> R.string.error_offline_no_data
    LoginError.RateLimited -> R.string.error_rate_limited
    LoginError.Other -> R.string.login_error_other
    LoginError.SessionExpired -> R.string.login_error_session_expired
}
