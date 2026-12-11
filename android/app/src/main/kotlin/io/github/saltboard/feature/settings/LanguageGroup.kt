// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.outlined.Language
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.tooling.preview.Preview
import io.github.saltboard.R
import io.github.saltboard.core.ui.theme.SaltboardSpacing
import io.github.saltboard.core.ui.theme.SaltboardTheme

/** The first Android version with per-app languages (API 33), named in the Android 12 note. */
private const val PER_APP_LANGUAGE_ANDROID_VERSION = 13

/**
 * The rows of Settings → Language (docs/ux-i18n.md 1, 1.1).
 *
 * **App language** always shows, with the [current] choice as supporting text ("Automatic
 * (English)", "Polski"). With [canChoose] (Android 13+) it opens the picker ([onOpenLanguage]);
 * on Android 12 it is text with the note that choosing needs Android 13.
 *
 * Only when the strings on screen are a translation ([translated],
 * [io.github.saltboard.core.ui.AppLocale.translationTag]): the note "Translated with AI" while the
 * translation is machine-made ([machineMade], the `translation_machine_made` resource of the
 * language's folder), and "Report a translation mistake" ([onReport]). The note and the link are
 * two rows, so TalkBack reads the note as text and only the link as an action. Every row wraps
 * (no `maxLines`) for long languages and 200 % font.
 */
@Composable
internal fun LanguageGroup(
    current: AnnotatedString,
    canChoose: Boolean,
    translated: Boolean,
    machineMade: Boolean,
    onOpenLanguage: () -> Unit,
    onReport: () -> Unit,
) {
    val showNote = translated && machineMade
    val count = 1 + (if (showNote) 1 else 0) + (if (translated) 1 else 0)
    val globe: @Composable () -> Unit = {
        Icon(Icons.Outlined.Language, contentDescription = null)
    }
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap),
    ) {
        if (canChoose) {
            SegmentedListItem(
                onClick = onOpenLanguage,
                shapes = ListItemDefaults.segmentedShapes(0, count),
                leadingContent = globe,
                supportingContent = { Text(current) },
                trailingContent = {
                    Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null)
                },
            ) { Text(stringResource(R.string.settings_app_language)) }
        } else {
            SegmentedListItem(
                shapes = ListItemDefaults.segmentedShapes(0, count),
                // Title, choice and note are one statement: read them together.
                modifier = Modifier.semantics(mergeDescendants = true) {},
                leadingContent = globe,
                supportingContent = {
                    Column {
                        Text(current)
                        Text(
                            stringResource(
                                R.string.settings_language_needs_android,
                                PER_APP_LANGUAGE_ANDROID_VERSION,
                            ),
                        )
                    }
                },
            ) { Text(stringResource(R.string.settings_app_language)) }
        }
        if (showNote) {
            SegmentedListItem(
                shapes = ListItemDefaults.segmentedShapes(1, count),
                // Headline and supporting text are one statement: read them together.
                modifier = Modifier.semantics(mergeDescendants = true) {},
                supportingContent = {
                    Text(stringResource(R.string.settings_translation_note_hint))
                },
            ) { Text(stringResource(R.string.settings_translation_note)) }
        }
        if (translated) {
            SegmentedListItem(
                onClick = onReport,
                shapes = ListItemDefaults.segmentedShapes(count - 1, count),
                supportingContent = {
                    Text(stringResource(R.string.settings_translation_report_hint))
                },
                trailingContent = {
                    Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null)
                },
            ) { Text(stringResource(R.string.settings_translation_report)) }
        }
    }
}

/**
 * The group as Settings shows it: a machine-made translation by default; [translated] off shows
 * English (the row alone), [machineMade] off a reviewed translation, [canChoose] off Android 12.
 */
@Composable
private fun PreviewLanguageGroup(
    dark: Boolean = false,
    translated: Boolean = true,
    machineMade: Boolean = true,
    canChoose: Boolean = true,
) {
    SaltboardTheme(darkTheme = dark, dynamicColor = false) {
        Column(
            Modifier
                .background(MaterialTheme.colorScheme.surface)
                .padding(SaltboardSpacing.gutter),
        ) {
            LanguageGroup(
                current = languageName("pl"),
                canChoose = canChoose,
                translated = translated,
                machineMade = machineMade,
                onOpenLanguage = {},
                onReport = {},
            )
        }
    }
}

@Preview(name = "Language section", widthDp = 412)
@Composable
private fun LanguageGroupPreview() = PreviewLanguageGroup()

@Preview(name = "Language section dark", widthDp = 412)
@Composable
private fun LanguageGroupPreviewDark() = PreviewLanguageGroup(dark = true)

@Preview(name = "Language section, English", widthDp = 412)
@Composable
private fun LanguageGroupPreviewEnglish() = PreviewLanguageGroup(translated = false)

@Preview(name = "Language section, reviewed translation", widthDp = 412)
@Composable
private fun LanguageGroupPreviewReviewed() = PreviewLanguageGroup(machineMade = false)

@Preview(name = "Language section, Android 12", widthDp = 412)
@Composable
private fun LanguageGroupPreviewAndroid12() = PreviewLanguageGroup(canChoose = false)

@Preview(name = "Language section pl, font 2.0", widthDp = 360, fontScale = 2f, locale = "pl")
@Composable
private fun LanguageGroupPreviewPolish() = PreviewLanguageGroup()

@Preview(name = "Language section de, font 2.0", widthDp = 360, fontScale = 2f, locale = "de")
@Composable
private fun LanguageGroupPreviewGerman() = PreviewLanguageGroup()

@Preview(name = "Language section ar (RTL), font 2.0", widthDp = 360, fontScale = 2f, locale = "ar")
@Composable
private fun LanguageGroupPreviewArabic() = PreviewLanguageGroup()

@Preview(name = "Language section ja, font 2.0", widthDp = 360, fontScale = 2f, locale = "ja")
@Composable
private fun LanguageGroupPreviewJapanese() = PreviewLanguageGroup()
