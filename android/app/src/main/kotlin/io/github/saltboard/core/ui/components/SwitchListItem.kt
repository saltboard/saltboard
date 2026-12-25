// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.ui.components

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import io.github.saltboard.core.ui.CompactLayout
import io.github.saltboard.core.ui.currentFontScale
import io.github.saltboard.core.ui.haptics.switching
import io.github.saltboard.core.ui.theme.SaltboardSpacing
import io.github.saltboard.core.ui.windowWidthDp

/**
 * A setting with a switch: the [title] string, the [hint] below it, item [index] of a segmented
 * group of [count]; it applies at once, without a restart. The whole row toggles, and TalkBack reads
 * label, hint and state as one switch. Where the window is narrow for its text size the switch
 * stands under the hint, so long words of the title have the whole row ("(eksperymentalne)").
 */
@Composable
fun SwitchListItem(
    @StringRes title: Int,
    @StringRes hint: Int,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    index: Int,
    count: Int,
) {
    val below = CompactLayout.oneItemPerLine(windowWidthDp(), currentFontScale())
    val switch = @Composable { Switch(checked = checked, onCheckedChange = null) }
    SegmentedListItem(
        checked = checked,
        onCheckedChange = switching(onCheckedChange),
        shapes = ListItemDefaults.segmentedShapes(index, count),
        supportingContent = {
            Column(
                if (below) Modifier.fillMaxWidth() else Modifier,
                verticalArrangement = Arrangement.spacedBy(SaltboardSpacing.xs),
                horizontalAlignment = if (below) Alignment.End else Alignment.Start,
            ) {
                Text(
                    stringResource(hint),
                    if (below) Modifier.fillMaxWidth() else Modifier,
                )
                if (below) switch()
            }
        },
        trailingContent = switch.takeUnless { below },
    ) { Text(stringResource(title)) }
}
