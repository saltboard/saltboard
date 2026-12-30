// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.ui.components

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.ListItemShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import io.github.saltboard.core.ui.CompactLayout
import io.github.saltboard.core.ui.currentFontScale
import io.github.saltboard.core.ui.haptics.switching
import io.github.saltboard.core.ui.theme.SaltboardSpacing
import io.github.saltboard.core.ui.windowWidthDp

/**
 * A setting with a switch: the [title] string, the [hint] below it, a row of a [SegmentedGroup]
 * with its [shapes]; it applies at once, without a restart. [SwitchListItem] of texts has the rest.
 */
@Composable
fun SwitchListItem(
    @StringRes title: Int,
    @StringRes hint: Int,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    shapes: ListItemShapes,
) = SwitchListItem(
    title = stringResource(title),
    hint = stringResource(hint),
    checked = checked,
    onCheckedChange = onCheckedChange,
    groupShapes = shapes,
)

/**
 * A row with a switch: [title], the [hint] below it and an optional decorative [icon] before them.
 * It is part of a segmented group with [groupShapes], or stands alone on the page without them.
 * The whole row toggles, and TalkBack reads title, hint and state as one switch. Where the window
 * is narrow for its text size the switch stands under the hint, with the icon on its line, so long
 * words have the whole row ("(eksperymentalne)", "compartilhamentos").
 */
@Composable
fun SwitchListItem(
    title: String,
    hint: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    icon: ImageVector? = null,
    groupShapes: ListItemShapes? = null,
) {
    val below = CompactLayout.oneItemPerLine(windowWidthDp(), currentFontScale())
    val switch = @Composable { Switch(checked = checked, onCheckedChange = null) }
    val leading = icon?.let { @Composable { Icon(it, contentDescription = null) } }
    val supporting = @Composable { Hint(hint, below, leading, switch) }
    val besideStart = leading.takeUnless { below }
    val besideEnd = switch.takeUnless { below }
    val change = switching(onCheckedChange)
    if (groupShapes != null) {
        SegmentedListItem(
            checked = checked,
            onCheckedChange = change,
            shapes = groupShapes,
            leadingContent = besideStart,
            supportingContent = supporting,
            trailingContent = besideEnd,
        ) { Text(title) }
    } else {
        ListItem(
            modifier = Modifier
                .clip(MaterialTheme.shapes.large)
                .toggleable(value = checked, role = Role.Switch, onValueChange = change),
            leadingContent = besideStart?.let {
                { Box(Modifier.padding(end = SaltboardSpacing.xxs)) { it() } }
            },
            supportingContent = supporting,
            trailingContent = besideEnd?.let {
                { Box(Modifier.padding(start = SaltboardSpacing.xxs)) { it() } }
            },
            colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.surface),
            contentPadding = STANDALONE_PADDING,
        ) { Text(title) }
    }
}

/** Without a tile around it, the row has a little more air than one in a group. */
private val STANDALONE_PADDING =
    PaddingValues(horizontal = SaltboardSpacing.m, vertical = SaltboardSpacing.s)

/** The [hint]; with [below] also the line of the [icon] and the [switch] under it. */
@Composable
private fun Hint(
    hint: String,
    below: Boolean,
    icon: (@Composable () -> Unit)?,
    switch: @Composable () -> Unit,
) {
    if (!below) return Text(hint)
    Column(verticalArrangement = Arrangement.spacedBy(SaltboardSpacing.xs)) {
        Text(hint, Modifier.fillMaxWidth())
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            icon?.invoke()
            Spacer(Modifier.weight(1f))
            switch()
        }
    }
}
