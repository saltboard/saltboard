// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.share

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.ToggleButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.Hyphens
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import io.github.saltboard.R
import io.github.saltboard.core.ui.art.SceneSetting
import io.github.saltboard.core.ui.components.saltboardConnectedButtonShapes
import io.github.saltboard.core.ui.theme.SaltboardSpacing

/** M3E connected single-select group (design.md §12). */
@Composable
internal fun ConnectedChoice(labels: List<String>, selected: Int, onSelect: (Int) -> Unit) {
    val haptics = LocalHapticFeedback.current
    Row(
        Modifier.fillMaxWidth().selectableGroup(),
        horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween),
    ) {
        labels.forEachIndexed { i, label ->
            val isChecked = i == selected
            ToggleButton(
                checked = isChecked,
                onCheckedChange = {
                    if (!isChecked) {
                        haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
                        onSelect(i)
                    }
                },
                shapes = saltboardConnectedButtonShapes(i, labels.size),
                modifier = Modifier.weight(1f).semantics {
                    role = Role.RadioButton
                    this.selected = isChecked
                },
            ) {
                // Two lines before it ellipsizes (German, Russian; docs/ux-i18n.md 2.1).
                Text(
                    label,
                    style = LocalTextStyle.current.copy(hyphens = Hyphens.Auto),
                    textAlign = TextAlign.Center,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
internal fun SectionLabel(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.titleSmall,
        modifier = Modifier.padding(top = SaltboardSpacing.xs),
    )
}

/** A whole-row switch: TalkBack reads title, subtitle and state as one toggle. */
@Composable
internal fun SwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onChange: (Boolean) -> Unit,
    icon: ImageVector? = null,
) {
    val haptics = LocalHapticFeedback.current
    ListItem(
        headlineContent = { Text(title) },
        supportingContent = { Text(subtitle) },
        leadingContent = icon?.let { { Icon(it, contentDescription = null) } },
        trailingContent = { Switch(checked = checked, onCheckedChange = null) },
        colors = androidx.compose.material3.ListItemDefaults.colors(
            containerColor = MaterialTheme.colorScheme.surface,
        ),
        modifier = Modifier
            .clip(MaterialTheme.shapes.large)
            .toggleableRow(checked) {
                haptics.performHapticFeedback(
                    if (!checked) HapticFeedbackType.ToggleOn else HapticFeedbackType.ToggleOff,
                )
                onChange(!checked)
            },
    )
}

private fun Modifier.toggleableRow(checked: Boolean, onToggle: () -> Unit): Modifier =
    this.toggleable(value = checked, role = Role.Switch, onValueChange = { onToggle() })

/** Where a scene is set, as a phrase for the Surf mode hint ("snow", "the mountains"). */
internal fun sceneSettingLabel(setting: SceneSetting): Int = when (setting) {
    SceneSetting.Tropical -> R.string.scene_setting_tropical
    SceneSetting.Coast -> R.string.scene_setting_coast
    SceneSetting.Countryside -> R.string.scene_setting_countryside
    SceneSetting.Winter -> R.string.scene_setting_winter
    SceneSetting.Mountains -> R.string.scene_setting_mountains
    SceneSetting.Desert -> R.string.scene_setting_desert
}

@Composable
internal fun styleLabel(style: ShareStyle): String = stringResource(
    when (style) {
        ShareStyle.Sunset -> R.string.share_style_sunset
        ShareStyle.Night -> R.string.share_style_night
        ShareStyle.Lagoon -> R.string.share_style_lagoon
        ShareStyle.MatchTheme -> R.string.share_style_match
    },
)
