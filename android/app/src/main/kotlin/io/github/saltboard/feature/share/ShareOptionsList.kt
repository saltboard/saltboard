// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.share

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import io.github.saltboard.R
import io.github.saltboard.core.ui.Format
import io.github.saltboard.core.ui.art.ScenePlace
import io.github.saltboard.core.ui.art.SurferFilledIcon
import io.github.saltboard.core.ui.art.SurferOutlinedIcon
import io.github.saltboard.core.ui.components.ChoiceChip
import io.github.saltboard.core.ui.components.SwitchListItem
import io.github.saltboard.core.ui.theme.SaltboardSpacing
import io.github.saltboard.core.ui.translucent.withTranslucentChrome

/**
 * Everything the user can choose about the image, in one scrolling list under the preview (3.1):
 * sessions, format, style, map and what the image gives away. [mapFailed] explains a map that
 * could not be loaded; [sceneChanges] says whether "Surf mode" would change the image;
 * [places] are the ones to choose from beside the automatic one ([place] null), empty without a row
 * for them; [showSessionsBand] puts the [SessionsBand] first, where it has no room above the
 * preview.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ShareOptionsList(
    content: ShareContent,
    state: ShareUiState,
    mapFailed: Boolean,
    formatLabels: List<String>,
    sceneChanges: Boolean,
    places: List<ScenePlace>,
    place: ScenePlace?,
    showSessionsBand: Boolean,
    actions: ShareActions,
    modifier: Modifier = Modifier,
) {
    val options = state.options
    val onOptions = actions.onOptions
    Column(
        modifier
            .verticalScroll(rememberScrollState())
            .padding(
                PaddingValues(
                    start = SaltboardSpacing.gutter,
                    top = SaltboardSpacing.s,
                    end = SaltboardSpacing.gutter,
                    bottom = SaltboardSpacing.m,
                ).withTranslucentChrome(),
            ),
        verticalArrangement = Arrangement.spacedBy(SaltboardSpacing.s),
    ) {
        if (showSessionsBand) {
            SessionsBand(state.sessions, parts = content.parts.size, actions = actions.sessions)
        }
        SessionsSection(state.sessions, actions.sessions)
        FormatChoice(formatLabels, options.format) { format ->
            onOptions { it.copy(format = format) }
        }
        SectionLabel(stringResource(R.string.share_style))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(SaltboardSpacing.xs)) {
            ShareStyle.entries.forEach { s ->
                ChoiceChip(
                    selected = options.style == s,
                    onClick = { onOptions { it.copy(style = s) } },
                    label = { StyleLabel(s, content.timeOfDay) },
                    canUndo = false,
                )
            }
        }
        if (places.isNotEmpty()) {
            SectionLabel(stringResource(R.string.share_scene))
            PlaceChoice(places, place, actions.onPlace)
        }
        // The Garmin line always stays (attribution rule); only icon and name go.
        SwitchListItem(
            title = stringResource(R.string.share_show_brand),
            hint = stringResource(R.string.share_show_brand_hint),
            checked = state.showBrand,
            onCheckedChange = actions.onShowBrand,
        )
        // Local scenes (docs/ux-art.md §4): only for a non-surf scene.
        if (sceneChanges) {
            SwitchListItem(
                title = stringResource(R.string.surf_mode),
                hint = if (state.surfMode) {
                    stringResource(R.string.share_surf_mode_hint_on)
                } else {
                    stringResource(
                        R.string.share_surf_mode_hint_off,
                        stringResource(sceneSettingLabel(content.sceneSetting)),
                    )
                },
                checked = state.surfMode,
                onCheckedChange = actions.onSurfMode,
                icon = if (state.surfMode) SurferFilledIcon else SurferOutlinedIcon,
            )
        }
        if (content.hasTrack) {
            SectionLabel(stringResource(R.string.share_map))
            MapChoice(options.mapMode) { mode -> onOptions { it.copy(mapMode = mode) } }
            if (mapFailed && options.mapMode == ShareMapMode.Map) {
                Text(
                    stringResource(R.string.share_map_offline),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            SwitchListItem(
                title = stringResource(R.string.share_hide_ends),
                hint = stringResource(
                    R.string.share_hide_ends_hint,
                    Format.integer(200),
                ),
                checked = options.hideEnds,
                onCheckedChange = { v -> onOptions { it.copy(hideEnds = v) } },
            )
        }
        content.name?.let { name ->
            SwitchListItem(
                title = stringResource(R.string.share_show_name),
                hint = stringResource(R.string.share_show_name_hint, name),
                checked = options.showName,
                onCheckedChange = { v -> onOptions { it.copy(showName = v) } },
            )
        }
        content.place?.let { place ->
            SwitchListItem(
                title = stringResource(R.string.share_show_place),
                hint = stringResource(R.string.share_show_place_hint, place),
                checked = options.showPlace,
                onCheckedChange = { v -> onOptions { it.copy(showPlace = v) } },
            )
        }
        Text(
            stringResource(
                R.string.share_privacy_note,
                stringResource(R.string.share_style_time),
            ),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
