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

/** The rows of [LanguageGroup]: App language, the AI note and the report link. */
private const val LANGUAGE_ROWS = 3

/**
 * The rows of Settings → Language (docs/ux-i18n.md 1, 1.1).
 *
 * **App language** shows the [current] choice as supporting text ("Automatic (English)",
 * "Polski"). With [canChoose] (Android 13+) it opens the picker ([onOpenLanguage]); on Android 12
 * it is text with the note that choosing needs Android 13.
 *
 * Then, in every language, the AI note and the report link ([onReport]). All UI text is made by
 * AI, and each language's own strings say how: "Written with AI" and "Report a text mistake" in
 * English, the source; "Translated with AI" and "Report a translation mistake" in a translation.
 * The note and the link are two rows, so TalkBack reads the note as text and only the link as an
 * action. Every row wraps (no `maxLines`) for long languages and 200 % font.
 */
@Composable
internal fun LanguageGroup(
    current: AnnotatedString,
    canChoose: Boolean,
    onOpenLanguage: () -> Unit,
    onReport: () -> Unit,
) {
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
                shapes = ListItemDefaults.segmentedShapes(0, LANGUAGE_ROWS),
                leadingContent = globe,
                supportingContent = { Text(current) },
                trailingContent = {
                    Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null)
                },
            ) { Text(stringResource(R.string.settings_app_language)) }
        } else {
            SegmentedListItem(
                shapes = ListItemDefaults.segmentedShapes(0, LANGUAGE_ROWS),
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
        SegmentedListItem(
            shapes = ListItemDefaults.segmentedShapes(1, LANGUAGE_ROWS),
            // Headline and supporting text are one statement: read them together.
            modifier = Modifier.semantics(mergeDescendants = true) {},
            supportingContent = { Text(stringResource(R.string.settings_ai_note_hint)) },
        ) { Text(stringResource(R.string.settings_ai_note)) }
        SegmentedListItem(
            onClick = onReport,
            shapes = ListItemDefaults.segmentedShapes(2, LANGUAGE_ROWS),
            supportingContent = { Text(stringResource(R.string.settings_report_mistake_hint)) },
            trailingContent = {
                Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null)
            },
        ) { Text(stringResource(R.string.settings_report_mistake)) }
    }
}

/**
 * The group as Settings shows it, in the preview's locale (English by default); [canChoose] off
 * shows Android 12.
 */
@Composable
private fun PreviewLanguageGroup(dark: Boolean = false, canChoose: Boolean = true) {
    SaltboardTheme(darkTheme = dark, dynamicColor = false) {
        Column(
            Modifier
                .background(MaterialTheme.colorScheme.surface)
                .padding(SaltboardSpacing.gutter),
        ) {
            LanguageGroup(
                current = languageName("pl"),
                canChoose = canChoose,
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
