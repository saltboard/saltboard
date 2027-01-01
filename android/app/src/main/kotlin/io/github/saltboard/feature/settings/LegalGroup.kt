// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import io.github.saltboard.R
import io.github.saltboard.core.ui.components.LinkRow
import io.github.saltboard.core.ui.components.PageRow
import io.github.saltboard.core.ui.components.SegmentedGroup
import io.github.saltboard.core.ui.haptics.linkOut
import io.github.saltboard.core.ui.openInBrowser
import io.github.saltboard.core.ui.theme.SaltboardSpacing
import io.github.saltboard.core.ui.theme.SaltboardTheme

/**
 * Settings → Data and privacy (AGENTS.md "Product rules", PRIVACY.md, docs/health.md): the
 * "Unofficial app" disclaimer, where the data comes from, the privacy summary (the app itself, then
 * one row for each server it asks: maps, GitHub, profile picture) with the link to the full policy
 * right under it, trademarks, Garmin Connect and the open-source licences.
 *
 * "Full privacy policy" opens `PRIVACY.md` ([AboutLinks.PRIVACY_POLICY_URL]) in the browser,
 * [onOpenConnect] opens the Garmin Connect app or website, [onOpenLicenses] the licence screen.
 * Each text row is one TalkBack node (headline and text read together) without a click action, so
 * TalkBack reads only the three links as buttons. Every row wraps (no `maxLines`) for long
 * languages and 200 % font.
 */
@Composable
internal fun LegalGroup(onOpenConnect: () -> Unit, onOpenLicenses: () -> Unit) {
    SegmentedGroup {
        row { shapes ->
            TextRow(R.string.settings_unofficial_title, R.string.settings_unofficial_text, shapes)
        }
        row { shapes ->
            TextRow(R.string.settings_source_title, R.string.settings_source_text, shapes)
        }
        row { shapes ->
            TextRow(R.string.settings_privacy_title, R.string.settings_privacy_text, shapes)
        }
        row { shapes ->
            TextRow(R.string.settings_maps_title, R.string.settings_maps_text, shapes)
        }
        row { shapes ->
            TextRow(R.string.settings_github_title, R.string.settings_github_text, shapes)
        }
        row { shapes ->
            TextRow(R.string.settings_picture_title, R.string.settings_picture_text, shapes)
        }
        row { shapes ->
            LinkRow(
                title = R.string.settings_privacy_policy,
                hint = R.string.settings_privacy_policy_hint,
                shapes = shapes,
                onClick = linkOut { openInBrowser(it, AboutLinks.PRIVACY_POLICY_URL) },
            )
        }
        row { shapes ->
            TextRow(R.string.settings_trademarks_title, R.string.settings_trademarks_text, shapes)
        }
        row { shapes -> LinkRow(R.string.settings_open_connect, shapes, onOpenConnect) }
        row { shapes ->
            PageRow(
                R.string.settings_licenses,
                R.string.settings_licenses_hint,
                shapes,
                onOpenLicenses,
            )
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
