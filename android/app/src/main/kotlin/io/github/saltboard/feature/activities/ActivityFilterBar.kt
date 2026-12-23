// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.activities

import androidx.annotation.StringRes
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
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
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import io.github.saltboard.R
import io.github.saltboard.core.metric.ActivityGroup
import io.github.saltboard.core.time.DateRange
import io.github.saltboard.core.ui.Format
import io.github.saltboard.core.ui.LocalAppClock
import io.github.saltboard.core.ui.PeriodTitles
import io.github.saltboard.core.ui.activityTypeLabel
import io.github.saltboard.core.ui.components.ActivityTotalsLine
import io.github.saltboard.core.ui.haptics.rememberScrollHaptics
import io.github.saltboard.core.ui.motion.edgeSpring
import io.github.saltboard.core.ui.motion.rememberEdgeSpring
import io.github.saltboard.core.ui.theme.SaltboardSpacing
import io.github.saltboard.core.ui.theme.activityTypeIcon
import io.github.saltboard.core.ui.theme.icon
import java.time.YearMonth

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
                    // On the label, not the chip: TalkBack would read both.
                    Text(
                        typeText ?: stringResource(R.string.act_filter_type),
                        maxLines = 1,
                        modifier = Modifier.clearAndSetSemantics { contentDescription = typeCd },
                    )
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
                    // On the label, not the chip: TalkBack would read both.
                    Text(
                        periodText ?: stringResource(R.string.act_filter_period),
                        maxLines = 1,
                        modifier = Modifier.clearAndSetSemantics { contentDescription = periodCd },
                    )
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

// ---------------------------------------------------------------- pieces

@Composable
internal fun SheetColumn(title: String, content: @Composable ColumnScope.() -> Unit) {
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
internal fun SectionTitle(@StringRes text: Int) {
    Text(
        stringResource(text),
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(top = SaltboardSpacing.s).semantics { heading() },
    )
}
