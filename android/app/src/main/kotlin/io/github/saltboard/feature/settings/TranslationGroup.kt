// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import io.github.saltboard.R
import io.github.saltboard.core.ui.theme.SaltboardSpacing
import io.github.saltboard.core.ui.theme.SaltboardTheme

/**
 * The rows of Settings → Language (docs/ux-i18n.md 1), shown only when the strings on screen are
 * a translation ([io.github.saltboard.core.ui.AppLocale.translationTag]).
 *
 * The note "Translated with AI" shows while the translation is machine-made ([machineMade], the
 * `translation_machine_made` resource of the language's folder); "Report a translation mistake"
 * shows for every translation and calls [onReport]. Two rows, so TalkBack reads the note as text
 * and only the link as an action. Both wrap (no `maxLines`) for long languages and 200 % font.
 */
@Composable
internal fun TranslationGroup(machineMade: Boolean, onReport: () -> Unit) {
    val count = if (machineMade) 2 else 1
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap),
    ) {
        if (machineMade) {
            SegmentedListItem(
                shapes = ListItemDefaults.segmentedShapes(0, count),
                // Headline and supporting text are one statement: read them together.
                modifier = Modifier.semantics(mergeDescendants = true) {},
                supportingContent = {
                    Text(stringResource(R.string.settings_translation_note_hint))
                },
            ) { Text(stringResource(R.string.settings_translation_note)) }
        }
        SegmentedListItem(
            onClick = onReport,
            shapes = ListItemDefaults.segmentedShapes(count - 1, count),
            supportingContent = { Text(stringResource(R.string.settings_translation_report_hint)) },
            trailingContent = {
                Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null)
            },
        ) { Text(stringResource(R.string.settings_translation_report)) }
    }
}

/** The group as Settings shows it; [machineMade] forces the note on (default) or off. */
@Composable
private fun PreviewTranslationGroup(dark: Boolean = false, machineMade: Boolean = true) {
    SaltboardTheme(darkTheme = dark, dynamicColor = false) {
        Column(
            Modifier
                .background(MaterialTheme.colorScheme.surface)
                .padding(SaltboardSpacing.gutter),
        ) {
            TranslationGroup(machineMade = machineMade, onReport = {})
        }
    }
}

@Preview(name = "Language section", widthDp = 412)
@Composable
private fun TranslationGroupPreview() = PreviewTranslationGroup()

@Preview(name = "Language section dark", widthDp = 412)
@Composable
private fun TranslationGroupPreviewDark() = PreviewTranslationGroup(dark = true)

@Preview(name = "Language section, reviewed translation", widthDp = 412)
@Composable
private fun TranslationGroupPreviewReviewed() = PreviewTranslationGroup(machineMade = false)

@Preview(name = "Language section pl, font 2.0", widthDp = 360, fontScale = 2f, locale = "pl")
@Composable
private fun TranslationGroupPreviewPolish() = PreviewTranslationGroup()

@Preview(name = "Language section de, font 2.0", widthDp = 360, fontScale = 2f, locale = "de")
@Composable
private fun TranslationGroupPreviewGerman() = PreviewTranslationGroup()

@Preview(name = "Language section ar (RTL), font 2.0", widthDp = 360, fontScale = 2f, locale = "ar")
@Composable
private fun TranslationGroupPreviewArabic() = PreviewTranslationGroup()

@Preview(name = "Language section ja, font 2.0", widthDp = 360, fontScale = 2f, locale = "ja")
@Composable
private fun TranslationGroupPreviewJapanese() = PreviewTranslationGroup()
