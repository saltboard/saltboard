// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.ToggleButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import io.github.saltboard.R
import io.github.saltboard.core.ui.DateSkeleton
import io.github.saltboard.core.ui.Format
import io.github.saltboard.core.ui.theme.tabularNumbers
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneOffset
import java.time.format.TextStyle

/*
 * Period pickers (docs/ux-period-navigation.md section 3). Both block future dates and anything before [min].
 */

/**
 * Month picker: a year row "‹ 2026 ›" and a 3×4 grid of months. A tap applies the month at once.
 * Months are M3E ToggleButtons (the selected one is checked and morphs); future months and months before [min] are disabled.
 */
@Composable
fun SaltboardMonthPicker(
    selected: YearMonth,
    min: YearMonth,
    max: YearMonth,
    onPick: (YearMonth) -> Unit,
    onCurrent: () -> Unit,
    onDismiss: () -> Unit,
) {
    var year by rememberSaveable { mutableIntStateOf(selected.year) }
    val locale = Format.locale()
    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(onClick = onCurrent, shapes = saltboardButtonShapes()) {
                Text(stringResource(R.string.period_this_month))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, shapes = saltboardButtonShapes()) {
                Text(stringResource(R.string.action_cancel))
            }
        },
        title = {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = {
                    year--
                }, enabled = year > min.year, shapes = saltboardIconButtonShapes()) {
                    Icon(
                        Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                        contentDescription = stringResource(R.string.period_previous_year),
                    )
                }
                Text(
                    Format.digits(year.toLong()),
                    style = MaterialTheme.typography.titleLarge.tabularNumbers(),
                    textAlign = TextAlign.Center,
                    modifier = Modifier.weight(1f),
                )
                IconButton(onClick = {
                    year++
                }, enabled = year < max.year, shapes = saltboardIconButtonShapes()) {
                    Icon(
                        Icons.AutoMirrored.Filled.KeyboardArrowRight,
                        contentDescription = stringResource(R.string.period_next_year),
                    )
                }
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                (1..12).chunked(3).forEach { row ->
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        row.forEach { m ->
                            val month = YearMonth.of(year, m)
                            val enabled = month in min..max
                            val isSelected = month == selected
                            val shortName = month.month.getDisplayName(
                                TextStyle.SHORT_STANDALONE,
                                locale,
                            )
                            val fullName = Format.date(month, DateSkeleton.MONTH_YEAR)
                            val description = if (isSelected) {
                                stringResource(
                                    R.string.period_selected,
                                    fullName,
                                )
                            } else {
                                fullName
                            }
                            Box(
                                Modifier.weight(1f).heightIn(min = 48.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                // M3E toggle: round when unchecked, morphs to a rounded square when checked.
                                ToggleButton(
                                    checked = isSelected,
                                    onCheckedChange = { onPick(month) },
                                    enabled = enabled,
                                    shapes = saltboardToggleButtonShapes(),
                                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                                ) {
                                    // On the label, not the button: TalkBack would read both.
                                    Text(
                                        shortName,
                                        maxLines = 1,
                                        modifier = Modifier.clearAndSetSemantics {
                                            contentDescription = description
                                        },
                                    )
                                }
                            }
                        }
                    }
                }
            }
        },
    )
}

/**
 * Single-date picker for Day and Week (Week opens the Mon–Sun week of the chosen date).
 * [currentLabel] is the "Today" / "This week" shortcut.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SaltboardDatePickerDialog(
    selected: LocalDate,
    min: LocalDate,
    max: LocalDate,
    currentLabel: String,
    onPick: (LocalDate) -> Unit,
    onCurrent: () -> Unit,
    onDismiss: () -> Unit,
) {
    fun millis(date: LocalDate) = date.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
    val minMillis = millis(min)
    val maxMillis = millis(max)
    val pickerState = rememberDatePickerState(
        initialSelectedDateMillis = millis(selected),
        selectableDates = object : SelectableDates {
            override fun isSelectableDate(utcTimeMillis: Long): Boolean =
                utcTimeMillis in minMillis..maxMillis
            override fun isSelectableYear(year: Int): Boolean = year in min.year..max.year
        },
    )
    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(onClick = {
                val picked = pickerState.selectedDateMillis
                if (picked ==
                    null
                ) {
                    onDismiss()
                } else {
                    onPick(Instant.ofEpochMilli(picked).atZone(ZoneOffset.UTC).toLocalDate())
                }
            }, shapes = saltboardButtonShapes()) { Text(stringResource(R.string.period_ok)) }
        },
        dismissButton = {
            Row {
                TextButton(onClick = onCurrent, shapes = saltboardButtonShapes()) {
                    Text(currentLabel)
                }
                TextButton(onClick = onDismiss, shapes = saltboardButtonShapes()) {
                    Text(stringResource(R.string.action_cancel))
                }
            }
        },
    ) {
        DatePicker(state = pickerState)
    }
}
