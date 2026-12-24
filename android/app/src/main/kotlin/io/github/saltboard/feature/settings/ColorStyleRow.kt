// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import io.github.saltboard.R
import io.github.saltboard.core.ui.components.ConnectedChoiceRow
import io.github.saltboard.core.ui.theme.SaltboardSpacing
import io.github.saltboard.data.model.ColorStyle

/**
 * "Colors: Calm | Vivid" (android/docs/design.md §2.1), item [index] of a segmented group of
 * [count]. Two named choices and no switch, as "off" would name no look. Where a label is too long
 * for half of the row, the buttons stand under each other, so both stay in sight.
 */
@Composable
internal fun ColorStyleRow(
    selected: ColorStyle,
    onSelect: (ColorStyle) -> Unit,
    index: Int,
    count: Int,
) {
    SegmentedListItem(
        shapes = ListItemDefaults.segmentedShapes(index, count),
        supportingContent = {
            Column(verticalArrangement = Arrangement.spacedBy(SaltboardSpacing.s)) {
                Text(stringResource(R.string.settings_color_style_hint))
                ConnectedChoiceRow(
                    options = ColorStyle.entries,
                    selected = selected,
                    label = { stringResource(it.labelRes()) },
                    onSelect = onSelect,
                    maxLines = 1,
                    wraps = true,
                )
            }
        },
    ) { Text(stringResource(R.string.settings_color_style)) }
}

private fun ColorStyle.labelRes(): Int = when (this) {
    ColorStyle.Calm -> R.string.color_style_calm
    ColorStyle.Vivid -> R.string.color_style_vivid
}
