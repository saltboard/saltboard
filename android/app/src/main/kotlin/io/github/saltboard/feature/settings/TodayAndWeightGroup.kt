// SPDX-FileCopyrightText: 2027 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.settings

import androidx.compose.runtime.Composable
import io.github.saltboard.R
import io.github.saltboard.core.ui.components.PageRow
import io.github.saltboard.core.ui.components.SegmentedGroup
import io.github.saltboard.core.ui.components.SwitchListItem

/**
 * Settings → Today and weight: what the app shows. [onArrangeToday] opens the page that moves and
 * hides the cards of Today (docs/ux-home.md §4.1); [showWeight] off hides every weigh-in in the app
 * (docs/product.md §3 Settings).
 */
@Composable
internal fun TodayAndWeightGroup(
    showWeight: Boolean,
    onShowWeight: (Boolean) -> Unit,
    onArrangeToday: () -> Unit,
) = SegmentedGroup {
    row { shapes ->
        PageRow(R.string.arrange_title, R.string.arrange_settings_hint, shapes, onArrangeToday)
    }
    row { shapes ->
        SwitchListItem(
            title = R.string.settings_show_weight,
            hint = R.string.settings_show_weight_hint,
            checked = showWeight,
            onCheckedChange = onShowWeight,
            shapes = shapes,
        )
    }
}
