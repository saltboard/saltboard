// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.ui.components

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.ListItemShapes
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import io.github.saltboard.R

/** Collects the rows of a [SegmentedGroup]; a row that is not added leaves no trace. */
class SegmentedRows {
    internal val all = mutableListOf<@Composable (ListItemShapes) -> Unit>()

    /** Adds a row, which draws itself with the shapes of its place in the group. */
    fun row(content: @Composable (ListItemShapes) -> Unit) {
        all += content
    }
}

/**
 * An M3 Expressive segmented list (design.md §12): its [rows] 2 dp apart, the first and the last
 * one rounded more. The group counts its rows, so none of them knows its place.
 */
@Composable
fun SegmentedGroup(modifier: Modifier = Modifier, rows: SegmentedRows.() -> Unit) {
    val all = SegmentedRows().apply(rows).all
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap),
    ) {
        all.forEachIndexed { index, row -> row(ListItemDefaults.segmentedShapes(index, all.size)) }
    }
}

/** A row that opens a page of the app. */
@Composable
fun PageRow(
    @StringRes title: Int,
    @StringRes hint: Int,
    shapes: ListItemShapes,
    onClick: () -> Unit,
) = OpeningRow(title, hint, shapes, onClick) {
    Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null)
}

/**
 * A row that leaves the app: [onClick] is a `linkOut`. TalkBack hears once that it does: a [hint]
 * says what opens ("Opens GitHub"), and without one the icon speaks.
 */
@Composable
fun LinkRow(
    @StringRes title: Int,
    shapes: ListItemShapes,
    onClick: () -> Unit,
    @StringRes hint: Int? = null,
) = OpeningRow(title, hint, shapes, onClick) { OutsideIcon(spoken = hint == null) }

/**
 * The icon at the end of a row that leaves the app. [spoken], TalkBack reads "Opens outside the
 * app" after the texts of the row; otherwise one of them says it.
 */
@Composable
fun OutsideIcon(spoken: Boolean = true) = Icon(
    Icons.AutoMirrored.Filled.OpenInNew,
    contentDescription = if (spoken) stringResource(R.string.opens_outside_app) else null,
)

/** The [icon] says where the row leads. */
@Composable
private fun OpeningRow(
    @StringRes title: Int,
    @StringRes hint: Int?,
    shapes: ListItemShapes,
    onClick: () -> Unit,
    icon: @Composable () -> Unit,
) {
    val supporting = hint?.let { @Composable { Text(stringResource(it)) } }
    SegmentedListItem(
        onClick = onClick,
        shapes = shapes,
        supportingContent = supporting,
        trailingContent = icon,
    ) { Text(stringResource(title)) }
}
