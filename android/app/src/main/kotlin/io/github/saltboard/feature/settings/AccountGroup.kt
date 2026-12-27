// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.Hyphens
import io.github.saltboard.R
import io.github.saltboard.core.ui.CompactLayout
import io.github.saltboard.core.ui.components.PersonPicture
import io.github.saltboard.core.ui.components.SwitchListItem
import io.github.saltboard.core.ui.currentFontScale
import io.github.saltboard.core.ui.haptics.linkOut
import io.github.saltboard.core.ui.openInBrowser
import io.github.saltboard.core.ui.theme.SaltboardSpacing
import io.github.saltboard.core.ui.windowWidthDp
import io.github.saltboard.data.auth.SessionManager

private const val ACCOUNT_ROWS = 4

/**
 * Settings → API key: the account the app shows, with the person's picture and the note on its
 * key, the ways to a new key ([onReplaceKey] asks first), and the switch for the own Garmin profile
 * picture (off by default, ADR 0022), whose hint says who learns what.
 */
@Composable
internal fun AccountGroup(
    showPicture: Boolean,
    onShowPicture: (Boolean) -> Unit,
    onReplaceKey: () -> Unit,
) {
    SegmentedGroup {
        KeyNote()
        SegmentedListItem(
            onClick = linkOut { openInBrowser(it, SessionManager.CREATE_KEY_URL) },
            shapes = ListItemDefaults.segmentedShapes(1, ACCOUNT_ROWS),
            trailingContent = {
                Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null)
            },
        ) { Text(stringResource(R.string.login_create_key)) }
        SegmentedListItem(
            // Replacing the key wipes it: confirm first (same dialog as Log out).
            onClick = onReplaceKey,
            shapes = ListItemDefaults.segmentedShapes(2, ACCOUNT_ROWS),
            supportingContent = { Text(stringResource(R.string.settings_replace_key_hint)) },
        ) { Text(stringResource(R.string.settings_replace_key)) }
        SwitchListItem(
            title = R.string.settings_profile_picture,
            hint = R.string.settings_profile_picture_hint,
            checked = showPicture,
            onCheckedChange = onShowPicture,
            index = 3,
            count = ACCOUNT_ROWS,
        )
    }
}

/**
 * The person's picture beside the note on the key; above it below the effective width at which other
 * cards stop sharing a row, so that long words keep room for all their letters. Where even the whole
 * row is too narrow for one ("Personal-API-Schlüssel" at 200 %), it breaks at its hyphen.
 */
@Composable
private fun KeyNote() {
    val above = CompactLayout.tileForm(windowWidthDp(), currentFontScale()).ownRow
    val picture: @Composable () -> Unit = { PersonPicture() }
    SegmentedListItem(
        shapes = ListItemDefaults.segmentedShapes(0, ACCOUNT_ROWS),
        leadingContent = picture.takeUnless { above },
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(SaltboardSpacing.s)) {
            if (above) picture()
            Text(
                stringResource(R.string.settings_key_note),
                style = LocalTextStyle.current.copy(
                    hyphens = if (above) Hyphens.Auto else Hyphens.None,
                ),
            )
        }
    }
}
