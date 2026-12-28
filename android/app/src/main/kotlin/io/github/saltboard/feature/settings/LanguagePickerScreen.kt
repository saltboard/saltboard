// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.settings

import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.ListItemShapes
import androidx.compose.material3.RadioButton
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import io.github.saltboard.R
import io.github.saltboard.core.ui.AppLanguage
import io.github.saltboard.core.ui.chosenTag
import io.github.saltboard.core.ui.components.SaltboardSubPage
import io.github.saltboard.core.ui.components.SegmentedGroup
import io.github.saltboard.core.ui.components.SubPageColumn
import io.github.saltboard.core.ui.haptics.SaltboardHaptic
import io.github.saltboard.core.ui.haptics.perform

/**
 * Settings → Language → App language (docs/ux-i18n.md 1.1, ADR 0014): Automatic, then every
 * shipped language in its own name ([LanguageNames.ORDERED]), as one radio list over [language].
 * A tap sets the platform per-app language at once; the platform
 * then recreates the activity in the new language, and the back stack keeps this screen open,
 * so it reappears in that language with the new choice checked (read again from [language]).
 */
@Composable
fun LanguagePickerScreen(language: AppLanguage, onBack: () -> Unit) {
    // Null = Automatic, also for a language the app no longer ships.
    var selected by remember(language) { mutableStateOf(language.chosenTag()) }
    val haptics = LocalHapticFeedback.current
    val select: (String?) -> Unit = { tag ->
        // Automatic over a stale per-app language (shown as Automatic) still clears it.
        if (tag != selected || (tag == null && language.choice() != null)) {
            haptics.perform(SaltboardHaptic.Choice)
            selected = tag
            language.set(tag)
        }
    }
    SaltboardSubPage(stringResource(R.string.settings_app_language), onBack) {
        SubPageColumn(Modifier.selectableGroup()) {
            SegmentedGroup {
                row { shapes ->
                    LanguageOption(
                        selected = selected == null,
                        onSelect = { select(null) },
                        shapes = shapes,
                        hint = stringResource(R.string.settings_language_automatic_hint),
                    ) { Text(automaticLanguageLabel(language)) }
                }
            }
            SegmentedGroup {
                LanguageNames.ORDERED.forEach { (tag, _) ->
                    row { shapes ->
                        LanguageOption(selected == tag, { select(tag) }, shapes) {
                            Text(languageName(tag))
                        }
                    }
                }
            }
        }
    }
}

/**
 * One radio row of a segmented group, with an optional [hint] under its [label]. The whole row is
 * the radio button for TalkBack (role and selected state).
 */
@Composable
private fun LanguageOption(
    selected: Boolean,
    onSelect: () -> Unit,
    shapes: ListItemShapes,
    hint: String? = null,
    label: @Composable () -> Unit,
) {
    SegmentedListItem(
        selected = selected,
        onClick = onSelect,
        shapes = shapes,
        leadingContent = { RadioButton(selected = selected, onClick = null) },
        supportingContent = if (hint != null) {
            { Text(hint) }
        } else {
            null
        },
        content = label,
    )
}
