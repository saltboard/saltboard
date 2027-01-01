// SPDX-FileCopyrightText: 2027 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.settings

import androidx.compose.runtime.Composable
import io.github.saltboard.R
import io.github.saltboard.core.ui.components.SegmentedGroup
import io.github.saltboard.core.ui.components.SwitchListItem

/**
 * Settings → Appearance: how the app looks, the experimental switches last. "Surf mode"
 * (docs/ux-art.md §4) is there only with [surfArt], the background scenes and playful comparisons,
 * on; the numbers always stay.
 */
@Composable
internal fun AppearanceGroup(
    state: SettingsUiState,
    viewModel: SettingsViewModel,
    surfArt: Boolean,
) = SegmentedGroup {
    row { shapes -> ThemeRow(state.theme, viewModel::setTheme, shapes) }
    row { shapes -> ColorStyleRow(state.colorStyle, viewModel::setColorStyle, shapes) }
    row { shapes ->
        SwitchListItem(
            title = R.string.settings_dynamic_color,
            hint = R.string.settings_dynamic_color_hint,
            checked = state.useDynamicColor,
            onCheckedChange = viewModel::setUseDynamicColor,
            shapes = shapes,
        )
    }
    row { shapes ->
        SwitchListItem(
            title = R.string.settings_surf_art,
            hint = R.string.settings_surf_art_hint,
            checked = surfArt,
            onCheckedChange = viewModel::setSurfArt,
            shapes = shapes,
        )
    }
    if (surfArt) {
        row { shapes ->
            SwitchListItem(
                title = R.string.surf_mode,
                hint = R.string.settings_surf_mode_hint,
                checked = state.surfMode,
                onCheckedChange = viewModel::setSurfMode,
                shapes = shapes,
            )
        }
    }
    row { shapes ->
        SwitchListItem(
            title = R.string.settings_translucent_bars,
            hint = R.string.settings_translucent_bars_hint,
            checked = state.useTranslucentBars,
            onCheckedChange = viewModel::setUseTranslucentBars,
            shapes = shapes,
        )
    }
    row { shapes ->
        SwitchListItem(
            title = R.string.settings_smooth_corners,
            hint = R.string.settings_smooth_corners_hint,
            checked = state.useSmoothCorners,
            onCheckedChange = viewModel::setUseSmoothCorners,
            shapes = shapes,
        )
    }
}
