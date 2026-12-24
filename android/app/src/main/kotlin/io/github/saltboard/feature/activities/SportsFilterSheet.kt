// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.activities

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SheetState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.unit.dp
import io.github.saltboard.R
import io.github.saltboard.core.metric.ActivityGroup
import io.github.saltboard.core.ui.Format
import io.github.saltboard.core.ui.activityTypeLabel
import io.github.saltboard.core.ui.components.SaltboardContainedLoadingIndicator
import io.github.saltboard.core.ui.components.saltboardButtonShapes
import io.github.saltboard.core.ui.sportName
import io.github.saltboard.core.ui.theme.SaltboardSpacing
import io.github.saltboard.core.ui.theme.activityTypeIcon
import io.github.saltboard.core.ui.theme.icon
import io.github.saltboard.core.ui.theme.saltboardSheetShape
import io.github.saltboard.core.ui.theme.tabularNumbers
import kotlinx.coroutines.launch

/**
 * The sheet "More sports": multi-select `FilterChip`s with counts for the chosen period. The sports
 * without an activity in the last weeks first, as they have no chip on the screen, then the sports
 * that bundle several types and the types (most frequent first); types with fewer than 3 activities
 * wait under "More". Changes apply at once; "Done" closes.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun SportsFilterSheet(
    filter: ActivityFilter,
    facets: ActivityFacets?,
    onToggleGroup: (ActivityGroup) -> Unit,
    onToggleType: (String) -> Unit,
    onClear: () -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val hide = rememberHide(sheetState, onDismiss)
    val haptics = LocalHapticFeedback.current
    fun tick(selected: Boolean) = haptics.performHapticFeedback(
        if (selected) HapticFeedbackType.ToggleOff else HapticFeedbackType.ToggleOn,
    )
    fun toggle(group: ActivityGroup) {
        tick(group in filter.groups)
        onToggleGroup(group)
    }
    fun toggle(type: String) {
        tick(type in filter.types)
        onToggleType(type)
    }
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = saltboardSheetShape(),
    ) {
        SheetColumn(title = stringResource(R.string.act_sports_more)) {
            when {
                facets == null -> Reading()

                facets.groups.isEmpty() && facets.types.isEmpty() && facets.moreTypes.isEmpty() ->
                    Text(
                        stringResource(R.string.act_filter_no_types),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )

                else -> {
                    Groups(R.string.sports_not_recently, facets.past, filter) { toggle(it) }
                    Groups(R.string.act_filter_groups, facets.groups, filter) { toggle(it) }
                    if (facets.types.isNotEmpty()) SectionTitle(R.string.act_filter_types)
                    Types(facets.types, filter) { toggle(it) }
                    RareTypes(facets.moreTypes, filter) { toggle(it) }
                    if (!facets.complete) StillReading()
                }
            }
            Row(
                Modifier.fillMaxWidth().padding(top = SaltboardSpacing.m),
                horizontalArrangement = Arrangement.spacedBy(SaltboardSpacing.xs, Alignment.End),
            ) {
                if (filter.hasTypes) {
                    TextButton(onClick = onClear, shapes = saltboardButtonShapes()) {
                        Text(stringResource(R.string.act_filter_clear_all))
                    }
                }
                Button(onClick = hide, shapes = saltboardButtonShapes()) {
                    Text(stringResource(R.string.act_filter_done))
                }
            }
        }
    }
}

/** The chips of [options] under their [title]; nothing without any. */
@Composable
private fun Groups(
    @StringRes title: Int,
    options: List<GroupOption>,
    filter: ActivityFilter,
    onToggle: (ActivityGroup) -> Unit,
) {
    if (options.isEmpty()) return
    SectionTitle(title)
    ChipFlow {
        options.forEach { option ->
            CountChip(
                label = sportName(option.group),
                count = option.count,
                icon = option.group.icon(),
                selected = option.group in filter.groups,
                onClick = { onToggle(option.group) },
            )
        }
    }
}

@Composable
private fun Types(options: List<TypeOption>, filter: ActivityFilter, onToggle: (String) -> Unit) {
    if (options.isEmpty()) return
    ChipFlow {
        options.forEach { option ->
            CountChip(
                label = activityTypeLabel(option.type),
                count = option.count,
                icon = activityTypeIcon(option.type),
                selected = option.type in filter.types,
                onClick = { onToggle(option.type) },
            )
        }
    }
}

/** The types with one or two activities, behind "More (5)". */
@Composable
private fun RareTypes(
    options: List<TypeOption>,
    filter: ActivityFilter,
    onToggle: (String) -> Unit,
) {
    if (options.isEmpty()) return
    var shown by rememberSaveable { mutableStateOf(false) }
    TextButton(onClick = { shown = !shown }, shapes = saltboardButtonShapes()) {
        Text(
            if (shown) {
                stringResource(R.string.act_filter_less)
            } else {
                stringResource(R.string.act_filter_more, options.size)
            },
        )
    }
    if (shown) Types(options, filter, onToggle)
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ChipFlow(content: @Composable () -> Unit) {
    FlowRow(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(SaltboardSpacing.xs),
        verticalArrangement = Arrangement.spacedBy(SaltboardSpacing.xxs),
    ) {
        content()
    }
}

/**
 * "Wakesurf · 142" with [icon] (the group's, or the type's own from `activityTypeIcon`); TalkBack
 * reads "Wakesurf, 142 activities".
 */
@Composable
private fun CountChip(
    label: String,
    count: Int,
    icon: ImageVector,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val text = stringResource(R.string.act_filter_option, label, Format.integer(count))
    val cd = pluralStringResource(R.plurals.act_filter_option_cd, count, label, count)
    FilterChip(
        selected = selected,
        onClick = onClick,
        label = {
            // On the label, not the chip: TalkBack would read both.
            Text(
                text,
                style = MaterialTheme.typography.labelLarge.tabularNumbers(),
                maxLines = 1,
                modifier = Modifier.clearAndSetSemantics { contentDescription = cd },
            )
        },
        leadingIcon = {
            Icon(
                icon,
                contentDescription = null,
                modifier = Modifier.size(FilterChipDefaults.IconSize),
            )
        },
    )
}

@Composable
internal fun Reading() {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(SaltboardSpacing.s),
    ) {
        SaltboardContainedLoadingIndicator(Modifier.size(40.dp))
        Text(
            stringResource(R.string.act_filter_reading),
            style = MaterialTheme.typography.bodyMedium,
        )
    }
}

@Composable
private fun StillReading() {
    Text(
        stringResource(R.string.act_filter_still_reading),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(top = SaltboardSpacing.xs),
    )
}

/** Hides [state] with its animation, then calls [onHidden]. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun rememberHide(state: SheetState, onHidden: () -> Unit): () -> Unit {
    val scope = rememberCoroutineScope()
    return {
        scope.launch { state.hide() }.invokeOnCompletion { if (!state.isVisible) onHidden() }
    }
}
