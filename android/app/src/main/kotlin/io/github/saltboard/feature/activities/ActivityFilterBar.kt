// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.activities

import androidx.annotation.StringRes
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DateRangePicker
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.SheetState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.ToggleButton
import androidx.compose.material3.rememberDateRangePickerState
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
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.github.saltboard.R
import io.github.saltboard.core.metric.ActivityGroup
import io.github.saltboard.core.time.DateRange
import io.github.saltboard.core.ui.Format
import io.github.saltboard.core.ui.LocalAppClock
import io.github.saltboard.core.ui.PeriodTitles
import io.github.saltboard.core.ui.activityTypeLabel
import io.github.saltboard.core.ui.components.ActivityTotalsLine
import io.github.saltboard.core.ui.components.SaltboardContainedLoadingIndicator
import io.github.saltboard.core.ui.components.saltboardButtonShapes
import io.github.saltboard.core.ui.components.saltboardToggleButtonShapes
import io.github.saltboard.core.ui.haptics.rememberScrollHaptics
import io.github.saltboard.core.ui.motion.edgeSpring
import io.github.saltboard.core.ui.motion.rememberEdgeSpring
import io.github.saltboard.core.ui.theme.SaltboardSpacing
import io.github.saltboard.core.ui.theme.activityTypeIcon
import io.github.saltboard.core.ui.theme.icon
import io.github.saltboard.core.ui.theme.tabularNumbers
import io.github.saltboard.core.ui.translucent.saltboardSheetContainerColor
import io.github.saltboard.core.ui.translucent.saltboardSheetShape
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneOffset
import kotlinx.coroutines.launch

/*
 * Smart filters of the Activities list: a chip row under the top bar (Type, Period, Clear), a
 * summary line, and the Type / Period bottom sheets. Options come from the owner's own history
 * (the local index, [ActivityFacets]); nothing they never did is offered.
 */

/** Which filter sheet is open. */
internal enum class FilterSheet { Type, Period }

/**
 * Chip row: "Type" and "Period" `FilterChip`s (selected when set, labelled with the choice) that open their
 * sheets, and a "Clear" chip when anything is set. Below it the summary line of the filtered set.
 */
@Composable
internal fun ActivityFilterBar(
    filter: ActivityFilter,
    facets: ActivityFacets?,
    onOpen: (FilterSheet) -> Unit,
    onClearAll: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val chipScroll = rememberScrollState()
    // A drag against either end of the row: one "wall" double click (design.md §8) and the
    // pager's stretch and spring-back (§2.4).
    val edgeHaptics = rememberScrollHaptics(chipScroll.interactionSource)
    val edge = rememberEdgeSpring(chipScroll.interactionSource)
    Column(modifier.fillMaxWidth()) {
        Row(
            Modifier
                .fillMaxWidth()
                .edgeSpring(edge, edgeHaptics)
                .horizontalScroll(chipScroll, overscrollEffect = null)
                .padding(horizontal = SaltboardSpacing.gutter),
            horizontalArrangement = Arrangement.spacedBy(SaltboardSpacing.xs),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val typeText = typeChipText(filter)
            val typeCd = stringResource(
                R.string.act_filter_type_cd,
                typeText ?: stringResource(R.string.act_filter_none),
            )
            val singleIcon = singleIconOf(filter)
            FilterChip(
                selected = filter.hasTypes,
                onClick = { onOpen(FilterSheet.Type) },
                label = {
                    Text(typeText ?: stringResource(R.string.act_filter_type), maxLines = 1)
                },
                leadingIcon = singleIcon?.let { icon ->
                    @Composable {
                        Icon(
                            icon,
                            contentDescription = null,
                            modifier = Modifier.size(FilterChipDefaults.IconSize),
                        )
                    }
                },
                trailingIcon = {
                    Icon(
                        Icons.Filled.ArrowDropDown,
                        contentDescription = null,
                        modifier = Modifier.size(FilterChipDefaults.IconSize),
                    )
                },
                modifier = Modifier.semantics { contentDescription = typeCd },
            )
            val periodText = filter.period?.let { periodLabel(it) }
            val periodCd = stringResource(
                R.string.act_filter_period_cd,
                periodText ?: stringResource(R.string.act_filter_none),
            )
            FilterChip(
                selected = filter.period != null,
                onClick = { onOpen(FilterSheet.Period) },
                label = {
                    Text(periodText ?: stringResource(R.string.act_filter_period), maxLines = 1)
                },
                leadingIcon = {
                    Icon(
                        Icons.Filled.DateRange,
                        contentDescription = null,
                        modifier = Modifier.size(FilterChipDefaults.IconSize),
                    )
                },
                trailingIcon = {
                    Icon(
                        Icons.Filled.ArrowDropDown,
                        contentDescription = null,
                        modifier = Modifier.size(FilterChipDefaults.IconSize),
                    )
                },
                modifier = Modifier.semantics { contentDescription = periodCd },
            )
            if (!filter.isEmpty) {
                AssistChip(
                    onClick = onClearAll,
                    label = { Text(stringResource(R.string.act_filter_clear_all)) },
                    leadingIcon = {
                        Icon(
                            Icons.Filled.Close,
                            contentDescription = null,
                            modifier = Modifier.size(FilterChipDefaults.IconSize),
                        )
                    },
                )
            }
        }
        facets?.summary?.let { summary ->
            ActivityTotalsLine(
                summary,
                withCount = true,
                modifier = Modifier.padding(
                    start = SaltboardSpacing.gutter,
                    end = SaltboardSpacing.gutter,
                    bottom = SaltboardSpacing.xs,
                ),
            )
        }
    }
}

/** The Type chip's icon: of the one selected group or type; null for none or several. */
private fun singleIconOf(filter: ActivityFilter): ImageVector? = when {
    filter.groups.size == 1 && filter.types.isEmpty() -> filter.groups.first().icon()
    filter.groups.isEmpty() && filter.types.size == 1 -> activityTypeIcon(filter.types.first())
    else -> null
}

/** "Wakesurf", "Wakesurf +2", or null when no type is selected. */
@Composable
private fun typeChipText(filter: ActivityFilter): String? {
    val names =
        filter.groups.sortedBy { it.ordinal }.map { groupLabel(it) } +
            filter.types.map { activityTypeLabel(it) }.sorted()
    return when (names.size) {
        0 -> null
        1 -> names.first()
        else -> stringResource(R.string.act_filter_more_selected, names.first(), names.size - 1)
    }
}

/** The number of days of [ActivityPeriod.Last30Days], through [Format]. */
private fun last30Days(): String = Format.integer(ActivityPeriod.Last30Days.DAYS)

@Composable
internal fun periodLabel(period: ActivityPeriod): String = when (period) {
    ActivityPeriod.ThisWeek -> stringResource(R.string.period_this_week)
    ActivityPeriod.ThisMonth -> stringResource(R.string.period_this_month)
    ActivityPeriod.Last30Days -> stringResource(R.string.act_filter_last_30_days, last30Days())
    ActivityPeriod.ThisYear -> stringResource(R.string.act_filter_this_year)
    is ActivityPeriod.Year -> Format.digits(period.year.toLong())
    is ActivityPeriod.Custom -> rangeLabel(period.dates)
}

@Composable
internal fun groupLabel(group: ActivityGroup): String = stringResource(
    when (group) {
        ActivityGroup.Run -> R.string.trends_group_run
        ActivityGroup.Bike -> R.string.trends_group_bike
        ActivityGroup.Swim -> R.string.trends_group_swim
        ActivityGroup.WaterSports -> R.string.trends_group_water
        ActivityGroup.Walk -> R.string.trends_group_walk
        ActivityGroup.StrengthCardio -> R.string.trends_group_strength
        ActivityGroup.Other -> R.string.trends_group_other
    },
)

/** "1 – 7 Dec" for an ISO week, "December" for a calendar month, otherwise a plain date range. */
@Composable
internal fun rangeLabel(range: DateRange): String {
    val today = LocalAppClock.current.today()
    return when {
        range == DateRange.month(
            range.start,
        ) -> PeriodTitles.month(YearMonth.from(range.start), today)

        else -> PeriodTitles.week(range.start, range.endInclusive, today)
    }
}

// ---------------------------------------------------------------- sheets

/** Hides [state] with its animation, then calls [onHidden]. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun rememberHide(state: SheetState, onHidden: () -> Unit): () -> Unit {
    val scope = rememberCoroutineScope()
    return {
        scope.launch { state.hide() }.invokeOnCompletion { if (!state.isVisible) onHidden() }
    }
}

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
    val haptics = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    fun pick(period: ActivityPeriod?) {
        haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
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
        containerColor = saltboardSheetContainerColor(),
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
                        onPick(DateRange(date(start), date(maxOf(start, end))))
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

// ---------------------------------------------------------------- pieces

@Composable
private fun SheetColumn(title: String, content: @Composable ColumnScope.() -> Unit) {
    Column(
        Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(
                start = SaltboardSpacing.gutter,
                end = SaltboardSpacing.gutter,
                bottom = SaltboardSpacing.l,
            ),
        verticalArrangement = Arrangement.spacedBy(SaltboardSpacing.xs),
    ) {
        Text(
            title,
            style = MaterialTheme.typography.titleLargeEmphasized,
            modifier = Modifier.padding(bottom = SaltboardSpacing.xs).semantics { heading() },
        )
        content()
    }
}

@Composable
private fun SectionTitle(@StringRes text: Int) {
    Text(
        stringResource(text),
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(top = SaltboardSpacing.s).semantics { heading() },
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ChipFlow(content: @Composable () -> Unit) {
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
            Text(text, style = MaterialTheme.typography.labelLarge.tabularNumbers(), maxLines = 1)
        },
        leadingIcon = {
            Icon(
                icon,
                contentDescription = null,
                modifier = Modifier.size(FilterChipDefaults.IconSize),
            )
        },
        modifier = Modifier.semantics { contentDescription = cd },
    )
}

/** M3E toggle button: round when unchecked, morphs when checked. */
@Composable
private fun PeriodToggle(
    label: String,
    checked: Boolean,
    description: String? = null,
    onClick: () -> Unit,
) {
    ToggleButton(
        checked = checked,
        onCheckedChange = { onClick() },
        shapes = saltboardToggleButtonShapes(),
        modifier = if (description !=
            null
        ) {
            Modifier.semantics { contentDescription = description }
        } else {
            Modifier
        },
    ) {
        Text(label, style = MaterialTheme.typography.labelLarge.tabularNumbers(), maxLines = 1)
    }
}

@Composable
private fun Reading() {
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
