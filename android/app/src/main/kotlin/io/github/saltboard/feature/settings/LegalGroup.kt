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
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import io.github.saltboard.R
import io.github.saltboard.core.ui.openInBrowser
import io.github.saltboard.core.ui.theme.SaltboardSpacing
import io.github.saltboard.core.ui.theme.SaltboardTheme

/** The rows of Settings → Data and privacy, top to bottom (the order of the segmented shapes). */
private enum class LegalRow {
    Unofficial,
    Source,
    Privacy,
    PrivacyPolicy,
    Trademarks,
    OpenConnect,
    Licenses,
}

/**
 * Settings → Data and privacy (AGENTS.md "Product rules", PRIVACY.md, docs/health.md): the
 * "Unofficial app" disclaimer, where the data comes from, the privacy summary with the link to the
 * full policy right under it, trademarks, Garmin Connect and the open-source licences.
 *
 * "Full privacy policy" opens `PRIVACY.md` ([AboutLinks.PRIVACY_POLICY_URL]) in the browser,
 * [onOpenConnect] opens the Garmin Connect app or website, [onOpenLicenses] the licence screen.
 * Each text row is one TalkBack node (headline and text read together) without a click action, so
 * TalkBack reads only the three links as buttons. Every row wraps (no `maxLines`) for long
 * languages and 200 % font.
 */
@Composable
internal fun LegalGroup(onOpenConnect: () -> Unit, onOpenLicenses: () -> Unit) {
    val context = LocalContext.current
    val rows = LegalRow.entries
    // Headline and text of a text row are one statement: read them together.
    val textRow = Modifier.semantics(mergeDescendants = true) {}
    val openIcon: @Composable () -> Unit = {
        Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null)
    }
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap),
    ) {
        rows.forEachIndexed { index, row ->
            val shapes = ListItemDefaults.segmentedShapes(index, rows.size)
            when (row) {
                LegalRow.Unofficial -> SegmentedListItem(
                    shapes = shapes,
                    modifier = textRow,
                    supportingContent = { Text(stringResource(R.string.settings_unofficial_text)) },
                ) { Text(stringResource(R.string.settings_unofficial_title)) }

                LegalRow.Source -> SegmentedListItem(
                    shapes = shapes,
                    modifier = textRow,
                    supportingContent = { Text(stringResource(R.string.settings_source_text)) },
                ) { Text(stringResource(R.string.settings_source_title)) }

                LegalRow.Privacy -> SegmentedListItem(
                    shapes = shapes,
                    modifier = textRow,
                    supportingContent = { Text(stringResource(R.string.settings_privacy_text)) },
                ) { Text(stringResource(R.string.settings_privacy_title)) }

                LegalRow.PrivacyPolicy -> SegmentedListItem(
                    onClick = { openInBrowser(context, AboutLinks.PRIVACY_POLICY_URL) },
                    shapes = shapes,
                    supportingContent = {
                        Text(stringResource(R.string.settings_privacy_policy_hint))
                    },
                    trailingContent = openIcon,
                ) { Text(stringResource(R.string.settings_privacy_policy)) }

                LegalRow.Trademarks -> SegmentedListItem(
                    shapes = shapes,
                    modifier = textRow,
                    supportingContent = { Text(stringResource(R.string.settings_trademarks_text)) },
                ) { Text(stringResource(R.string.settings_trademarks_title)) }

                LegalRow.OpenConnect -> SegmentedListItem(
                    onClick = onOpenConnect,
                    shapes = shapes,
                    trailingContent = openIcon,
                ) { Text(stringResource(R.string.settings_open_connect)) }

                LegalRow.Licenses -> SegmentedListItem(
                    onClick = onOpenLicenses,
                    shapes = shapes,
                    supportingContent = { Text(stringResource(R.string.settings_licenses_hint)) },
                    trailingContent = {
                        Icon(
                            Icons.AutoMirrored.Filled.KeyboardArrowRight,
                            contentDescription = null,
                        )
                    },
                ) { Text(stringResource(R.string.settings_licenses)) }
            }
        }
    }
}

/** The group as Settings shows it. */
@Composable
private fun PreviewLegalGroup(dark: Boolean = false) {
    SaltboardTheme(darkTheme = dark, dynamicColor = false) {
        Column(
            Modifier
                .background(MaterialTheme.colorScheme.surface)
                .padding(SaltboardSpacing.gutter),
        ) {
            LegalGroup(onOpenConnect = {}, onOpenLicenses = {})
        }
    }
}

@Preview(name = "Data and privacy", widthDp = 412, heightDp = 1400)
@Composable
private fun LegalGroupPreview() = PreviewLegalGroup()

@Preview(name = "Data and privacy dark", widthDp = 412, heightDp = 1400)
@Composable
private fun LegalGroupPreviewDark() = PreviewLegalGroup(dark = true)

@Preview(
    name = "Data and privacy de, font 2.0",
    widthDp = 360,
    heightDp = 3000,
    fontScale = 2f,
    locale = "de",
)
@Composable
private fun LegalGroupPreviewGerman() = PreviewLegalGroup()

@Preview(
    name = "Data and privacy ar (RTL), font 2.0",
    widthDp = 360,
    heightDp = 3000,
    fontScale = 2f,
    locale = "ar",
)
@Composable
private fun LegalGroupPreviewArabic() = PreviewLegalGroup()
