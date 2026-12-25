// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.activities

import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DateRangePicker
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.ToggleButton
import androidx.compose.material3.rememberDateRangePickerState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.unit.dp
import io.github.saltboard.R
import io.github.saltboard.core.time.DateRange
import io.github.saltboard.core.ui.Format
import io.github.saltboard.core.ui.LocalAppClock
import io.github.saltboard.core.ui.components.saltboardButtonShapes
import io.github.saltboard.core.ui.components.saltboardToggleButtonShapes
import io.github.saltboard.core.ui.haptics.SaltboardHaptic
import io.github.saltboard.core.ui.haptics.choosing
import io.github.saltboard.core.ui.haptics.perform
import io.github.saltboard.core.ui.theme.SaltboardSpacing
import io.github.saltboard.core.ui.theme.saltboardSheetShape
import io.github.saltboard.core.ui.theme.tabularNumbers
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import kotlinx.coroutines.launch

/**
 * Period sheet: M3E `ToggleButton`s (the checked one morphs) for Any time, the quick periods and every year he has
 * data for (with counts for the selected types), plus "Custom range…". A choice applies and closes.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun PeriodFilterSheet(
    filter: ActivityFilter,
    facets: ActivityFacets?,
    onPick: (ActivityPeriod?) -> Unit,
    onCustom: () -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()
    fun pick(period: ActivityPeriod?) {
        onPick(period)
        scope.launch {
            sheetState.hide()
        }.invokeOnCompletion { if (!sheetState.isVisible) onDismiss() }
    }
    val currentYear = LocalAppClock.current.today().year
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = saltboardSheetShape(),
    ) {
        SheetColumn(title = stringResource(R.string.act_filter_period)) {
            ChipFlow {
                PeriodToggle(stringResource(R.string.act_filter_any_time), filter.period == null) {
                    pick(null)
                }
                ActivityPeriod.quick.forEach { period ->
                    PeriodToggle(periodLabel(period), filter.period == period) { pick(period) }
                }
            }
            val years = facets?.years.orEmpty().filter { it.year != currentYear }
            if (years.isNotEmpty()) {
                SectionTitle(R.string.act_filter_years)
                ChipFlow {
                    years.forEach { option ->
                        val checked = filter.period == ActivityPeriod.Year(option.year)
                        val label =
                            stringResource(
                                R.string.act_filter_option,
                                Format.digits(option.year.toLong()),
                                Format.integer(option.count),
                            )
                        val cd =
                            pluralStringResource(
                                R.plurals.act_filter_option_cd,
                                option.count,
                                Format.digits(option.year.toLong()),
                                option.count,
                            )
                        PeriodToggle(label, checked, description = cd) {
                            pick(ActivityPeriod.Year(option.year))
                        }
                    }
                }
            } else if (facets == null) {
                Reading()
            }
            val custom = filter.period as? ActivityPeriod.Custom
            OutlinedButton(
                onClick = {
                    scope.launch { sheetState.hide() }.invokeOnCompletion {
                        if (!sheetState.isVisible) {
                            onDismiss()
                            onCustom()
                        }
                    }
                },
                shapes = saltboardButtonShapes(),
                modifier = Modifier.padding(top = SaltboardSpacing.m),
            ) {
                Icon(
                    Icons.Filled.DateRange,
                    contentDescription = null,
                    modifier = Modifier.size(ButtonDefaults.IconSize),
                )
                Text(
                    custom?.let { rangeLabel(it.dates) }
                        ?: stringResource(R.string.act_filter_custom),
                    modifier = Modifier.padding(start = ButtonDefaults.IconSpacing),
                )
            }
        }
    }
}

/**
 * Custom period: the M3 date range picker in a dialog, days up to today. Opens on [current] (or the last 30 days
 * shown from this month); the earliest selectable year is [minYear] (his first activity).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun CustomRangeDialog(
    current: DateRange?,
    minYear: Int,
    onPick: (DateRange) -> Unit,
    onDismiss: () -> Unit,
) {
    val haptics = LocalHapticFeedback.current
    val today = LocalAppClock.current.today()
    fun millis(date: LocalDate) = date.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
    fun date(millis: Long) = Instant.ofEpochMilli(millis).atZone(ZoneOffset.UTC).toLocalDate()
    val maxMillis = millis(today)
    val state = rememberDateRangePickerState(
        initialSelectedStartDateMillis = current?.let { millis(it.start) },
        initialSelectedEndDateMillis = current?.let { millis(it.endInclusive) },
        yearRange = minOf(minYear, today.year)..today.year,
        selectableDates = object : SelectableDates {
            override fun isSelectableDate(utcTimeMillis: Long): Boolean = utcTimeMillis <= maxMillis
            override fun isSelectableYear(year: Int): Boolean = year <= today.year
        },
    )
    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(
                onClick = {
                    val start = state.selectedStartDateMillis
                    val end = state.selectedEndDateMillis ?: start
                    if (start == null ||
                        end == null
                    ) {
                        onDismiss()
                    } else {
                        val range = DateRange(date(start), date(maxOf(start, end)))
                        if (range != current) haptics.perform(SaltboardHaptic.Choice)
                        onPick(range)
                    }
                },
                enabled = state.selectedStartDateMillis != null,
                shapes = saltboardButtonShapes(),
            ) { Text(stringResource(R.string.period_ok)) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, shapes = saltboardButtonShapes()) {
                Text(stringResource(R.string.action_cancel))
            }
        },
    ) {
        DateRangePicker(
            state = state,
            title = {
                Text(
                    stringResource(R.string.act_filter_custom_title),
                    modifier = Modifier.padding(start = 24.dp, end = 12.dp, top = 16.dp),
                )
            },
            modifier = Modifier.weight(1f),
        )
    }
}

/** M3E toggle button: round when unchecked, morphs when checked. */
@Composable
private fun PeriodToggle(
    label: String,
    checked: Boolean,
    description: String? = null,
    onClick: () -> Unit,
) {
    val pick = choosing(changes = !checked, onClick)
    ToggleButton(
        checked = checked,
        onCheckedChange = { pick() },
        shapes = saltboardToggleButtonShapes(),
    ) {
        Text(
            label,
            style = MaterialTheme.typography.labelLarge.tabularNumbers(),
            maxLines = 1,
            // On the label, not the button: TalkBack would read both.
            modifier = if (description == null) {
                Modifier
            } else {
                Modifier.clearAndSetSemantics { contentDescription = description }
            },
        )
    }
}
