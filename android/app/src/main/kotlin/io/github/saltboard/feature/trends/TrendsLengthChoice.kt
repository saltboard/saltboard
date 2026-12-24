// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.trends

import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.saltboard.R
import io.github.saltboard.core.ui.components.ConnectedChoiceRow

/** Week | Month under the attribution line: the length of the period Trends shows. */
@Composable
internal fun TrendsLengthChoice(selected: TrendsPeriod, onSelect: (TrendsPeriod) -> Unit) {
    ConnectedChoiceRow(
        options = TrendsPeriod.entries,
        selected = selected,
        label = { stringResource(it.label) },
        onSelect = onSelect,
        maxLines = 1,
        buttonHeight = 48.dp,
    )
}

@get:StringRes
private val TrendsPeriod.label: Int
    get() = when (this) {
        TrendsPeriod.Week -> R.string.trends_length_week
        TrendsPeriod.Month -> R.string.trends_length_month
    }
