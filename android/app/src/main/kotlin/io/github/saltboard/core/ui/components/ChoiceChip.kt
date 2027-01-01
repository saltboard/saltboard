// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.ui.components

import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import io.github.saltboard.core.ui.haptics.choosing

/**
 * A [FilterChip] that is a choice: a tap that changes it ticks (android/docs/design.md §8). A chip
 * that opens a sheet is a plain [FilterChip].
 *
 * @param canUndo a tap on the [selected] chip takes the choice back; without it, it changes
 *   nothing.
 * @param container the fill while it is not [selected]; unspecified: none.
 */
@Composable
fun ChoiceChip(
    selected: Boolean,
    onClick: () -> Unit,
    label: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    canUndo: Boolean = true,
    leadingIcon: (@Composable () -> Unit)? = null,
    trailingIcon: (@Composable () -> Unit)? = null,
    container: Color = Color.Unspecified,
) = FilterChip(
    selected = selected,
    onClick = choosing(changes = canUndo || !selected, onClick),
    label = label,
    modifier = modifier,
    leadingIcon = leadingIcon,
    trailingIcon = trailingIcon,
    colors = FilterChipDefaults.filterChipColors(containerColor = container),
)
