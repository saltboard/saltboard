// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import io.github.saltboard.R
import io.github.saltboard.core.ui.AppLanguage
import io.github.saltboard.core.ui.chosenTag
import io.github.saltboard.core.ui.components.SaltboardTopAppBar
import io.github.saltboard.core.ui.haptics.SaltboardHaptic
import io.github.saltboard.core.ui.haptics.perform
import io.github.saltboard.core.ui.theme.SaltboardSpacing
import io.github.saltboard.core.ui.translucent.SaltboardScreenContent
import io.github.saltboard.core.ui.translucent.saltboardScaffoldInsets
import io.github.saltboard.core.ui.translucent.withTranslucentChrome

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
    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    Scaffold(
        modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        contentWindowInsets = saltboardScaffoldInsets(),
        topBar = {
            SaltboardTopAppBar(
                title = stringResource(R.string.settings_app_language),
                onBack = onBack,
                scrollBehavior = scrollBehavior,
            )
        },
    ) { padding ->
        SaltboardScreenContent(padding) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(PaddingValues(SaltboardSpacing.gutter).withTranslucentChrome())
                    .selectableGroup(),
                verticalArrangement = Arrangement.spacedBy(SaltboardSpacing.cardGap),
            ) {
                LanguageOption(
                    selected = selected == null,
                    onSelect = { select(null) },
                    index = 0,
                    count = 1,
                    hint = stringResource(R.string.settings_language_automatic_hint),
                ) { Text(automaticLanguageLabel(language)) }
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap),
                ) {
                    LanguageNames.ORDERED.forEachIndexed { index, (tag, _) ->
                        LanguageOption(
                            selected = selected == tag,
                            onSelect = { select(tag) },
                            index = index,
                            count = LanguageNames.ORDERED.size,
                        ) { Text(languageName(tag)) }
                    }
                }
            }
        }
    }
}

/**
 * One radio row: item [index] of a segmented group of [count], with an optional [hint] under its
 * [label]. The whole row is the radio button for TalkBack (role and selected state).
 */
@Composable
private fun LanguageOption(
    selected: Boolean,
    onSelect: () -> Unit,
    index: Int,
    count: Int,
    hint: String? = null,
    label: @Composable () -> Unit,
) {
    SegmentedListItem(
        selected = selected,
        onClick = onSelect,
        shapes = ListItemDefaults.segmentedShapes(index, count),
        leadingContent = { RadioButton(selected = selected, onClick = null) },
        supportingContent = if (hint != null) {
            { Text(hint) }
        } else {
            null
        },
        content = label,
    )
}
