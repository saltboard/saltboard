// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.activities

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
import io.github.saltboard.core.ui.theme.SaltboardSpacing
import io.github.saltboard.core.ui.theme.activityTypeIcon
import io.github.saltboard.core.ui.theme.icon
import io.github.saltboard.core.ui.theme.tabularNumbers
import io.github.saltboard.core.ui.translucent.saltboardSheetContainerColor
import io.github.saltboard.core.ui.translucent.saltboardSheetShape
import kotlinx.coroutines.launch

/**
 * Type sheet: multi-select `FilterChip`s with counts for the chosen period. Groups that bundle several of his types
 * first, then his types (most frequent first); types with fewer than 3 activities wait under "More".
 * Changes apply at once; "Done" closes.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun TypeFilterSheet(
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
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = saltboardSheetShape(),
        containerColor = saltboardSheetContainerColor(),
    ) {
        SheetColumn(title = stringResource(R.string.act_filter_type)) {
            when {
                facets == null -> Reading()

                facets.groups.isEmpty() && facets.types.isEmpty() && facets.moreTypes.isEmpty() ->
                    Text(
                        stringResource(R.string.act_filter_no_types),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )

                else -> {
                    if (facets.groups.isNotEmpty()) {
                        SectionTitle(R.string.act_filter_groups)
                        ChipFlow {
                            facets.groups.forEach { option ->
                                val selected = option.group in filter.groups
                                CountChip(
                                    label = groupLabel(option.group),
                                    count = option.count,
                                    icon = option.group.icon(),
                                    selected = selected,
                                    onClick = {
                                        tick(selected)
                                        onToggleGroup(option.group)
                                    },
                                )
                            }
                        }
                    }
                    if (facets.types.isNotEmpty()) {
                        SectionTitle(R.string.act_filter_types)
                        ChipFlow {
                            facets.types.forEach { option ->
                                val selected = option.type in filter.types
                                CountChip(
                                    activityTypeLabel(
                                        option.type,
                                    ),
                                    option.count,
                                    activityTypeIcon(option.type),
                                    selected,
                                    onClick = {
                                        tick(selected)
                                        onToggleType(option.type)
                                    },
                                )
                            }
                        }
                    }
                    if (facets.moreTypes.isNotEmpty()) {
                        var showMore by rememberSaveable { mutableStateOf(false) }
                        TextButton(
                            onClick = { showMore = !showMore },
                            shapes = saltboardButtonShapes(),
                        ) {
                            Text(
                                if (showMore) {
                                    stringResource(R.string.act_filter_less)
                                } else {
                                    stringResource(R.string.act_filter_more, facets.moreTypes.size)
                                },
                            )
                        }
                        if (showMore) {
                            ChipFlow {
                                facets.moreTypes.forEach { option ->
                                    val selected = option.type in filter.types
                                    CountChip(
                                        activityTypeLabel(
                                            option.type,
                                        ),
                                        option.count,
                                        activityTypeIcon(option.type),
                                        selected,
                                        onClick = {
                                            tick(selected)
                                            onToggleType(option.type)
                                        },
                                    )
                                }
                            }
                        }
                    }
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
