// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.activities

import androidx.annotation.StringRes
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import io.github.saltboard.R
import io.github.saltboard.core.metric.ActivityGroup
import io.github.saltboard.core.time.DateRange
import io.github.saltboard.core.ui.Format
import io.github.saltboard.core.ui.LocalAppClock
import io.github.saltboard.core.ui.PeriodTitles
import io.github.saltboard.core.ui.activityTypeLabel
import io.github.saltboard.core.ui.components.ChoiceChip
import io.github.saltboard.core.ui.haptics.choosing
import io.github.saltboard.core.ui.haptics.rememberScrollHaptics
import io.github.saltboard.core.ui.motion.edgeSpring
import io.github.saltboard.core.ui.motion.rememberEdgeSpring
import io.github.saltboard.core.ui.spokenActivityDuration
import io.github.saltboard.core.ui.spokenParts
import io.github.saltboard.core.ui.sportName
import io.github.saltboard.core.ui.theme.SaltboardSpacing
import io.github.saltboard.core.ui.theme.SaltboardTheme
import io.github.saltboard.core.ui.theme.activityTypeIcon
import io.github.saltboard.core.ui.theme.icon
import io.github.saltboard.core.ui.theme.tabularNumbers
import io.github.saltboard.core.ui.translucent.SidewaysScroll
import io.github.saltboard.core.ui.translucent.chipColorOnBar
import java.time.YearMonth

/*
 * The filters of the activity list: a row of chips under the top bar and the sheets "Period" and
 * "More sports". Sports, types and years come from the person's own history (the local index,
 * [ActivityFacets]); nothing they never did is offered.
 */

/** Which filter sheet is open. */
internal enum class FilterSheet { Sports, Period }

/** What the chips do; [showSport] with null shows every sport. */
internal class FilterActions(
    val open: (FilterSheet) -> Unit,
    val showSport: (ActivityGroup?) -> Unit,
    val clearAll: () -> Unit,
)

/**
 * The chips: the period, every sport, each sport of the last weeks with its time in the period, and
 * "More sports" for the rest, for several at once and for single types. A tap on a sport shows it
 * alone, a tap on the shown one every sport again. "More sports" names what was chosen in its sheet
 * as long as no other chip does. The chip of the choice is scrolled into view, also when the list
 * opens with it; without a sport the row goes back to its start, where "All" is.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun ActivityFilterBar(
    filter: ActivityFilter,
    facets: ActivityFacets?,
    actions: FilterActions,
    modifier: Modifier = Modifier,
) {
    val sports = facets?.sports.orEmpty()
    val rest = filter.copy(groups = filter.groups - sports.map { it.group }.toSet())
    val chosen = remember { BringIntoViewRequester() }
    val chipScroll = rememberScrollState()
    LaunchedEffect(filter, facets == null) {
        // The chips of this composition have their places only after its layout.
        withFrameNanos {}
        if (filter.hasTypes) chosen.bringIntoView() else chipScroll.animateScrollTo(0)
    }
    // A drag against either end of the row: one "wall" double click (design.md §8) and the
    // pager's stretch and spring-back (§2.4).
    val edgeHaptics = rememberScrollHaptics(chipScroll.interactionSource)
    val edge = rememberEdgeSpring(chipScroll.interactionSource)
    SidewaysScroll {
        Row(
            modifier
                .fillMaxWidth()
                .edgeSpring(edge, edgeHaptics)
                .horizontalScroll(chipScroll, overscrollEffect = null)
                .padding(horizontal = SaltboardSpacing.gutter),
            horizontalArrangement = Arrangement.spacedBy(SaltboardSpacing.xs),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            PeriodChip(filter) { actions.open(FilterSheet.Period) }
            SportChip(
                name = stringResource(R.string.act_sports_all),
                seconds = facets?.allSeconds,
                selected = !filter.hasTypes,
                onClick = { actions.showSport(null) },
            )
            sports.forEach { sport ->
                val selected = sport.group in filter.groups
                SportChip(
                    name = sportName(sport.group),
                    seconds = sport.seconds,
                    selected = selected,
                    onClick = { actions.showSport(sport.group) },
                    modifier = if (selected) Modifier.bringIntoViewRequester(chosen) else Modifier,
                    group = sport.group,
                )
            }
            MoreSportsChip(
                rest,
                onClick = { actions.open(FilterSheet.Sports) },
                if (rest.hasTypes) Modifier.bringIntoViewRequester(chosen) else Modifier,
            )
            if (!filter.isEmpty) ClearChip(actions.clearAll)
        }
    }
}

/**
 * "Run 1h 27m": a sport ([group], null for every sport) and its time; TalkBack reads it in words.
 */
@Composable
private fun SportChip(
    name: String,
    seconds: Double?,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    group: ActivityGroup? = null,
) {
    val time = seconds?.takeIf { it > 0.0 }
    val spoken = spokenParts(name, time?.let { spokenActivityDuration(it) })
    ChoiceChip(
        selected = selected,
        onClick = onClick,
        modifier = modifier,
        // "All" stays chosen; a tap on the shown sport shows every sport again.
        canUndo = group != null,
        label = {
            Row(
                // On the label, not the chip: TalkBack would read both.
                Modifier.clearAndSetSemantics { contentDescription = spoken },
                horizontalArrangement = Arrangement.spacedBy(SaltboardSpacing.xxs),
            ) {
                Text(name, maxLines = 1)
                if (time != null) {
                    Text(
                        Format.activityDuration(time),
                        style = LocalTextStyle.current.tabularNumbers(),
                        fontWeight = FontWeight.Normal,
                        maxLines = 1,
                    )
                }
            }
        },
        leadingIcon = group?.let {
            @Composable {
                val accent = SaltboardTheme.colors.forActivity(it)
                ChipIcon(it.icon(), if (selected) LocalContentColor.current else accent)
            }
        },
        container = chipColorOnBar(),
    )
}

/** "Period", or the chosen one. */
@Composable
private fun PeriodChip(filter: ActivityFilter, onClick: () -> Unit) {
    val text = filter.period?.let { periodLabel(it) }
    val spoken = stringResource(
        R.string.act_filter_period_cd,
        text ?: stringResource(R.string.act_filter_none),
    )
    SheetChip(
        text = text ?: stringResource(R.string.act_filter_period),
        spoken = spoken,
        icon = Icons.Filled.DateRange,
        selected = filter.period != null,
        onClick = onClick,
    )
}

/** "More sports", or what of the filter no other chip names ([rest]). */
@Composable
private fun MoreSportsChip(rest: ActivityFilter, onClick: () -> Unit, modifier: Modifier) {
    val chosen = typeChipText(rest)
    val more = stringResource(R.string.act_sports_more)
    SheetChip(
        text = chosen ?: more,
        spoken = chosen?.let { stringResource(R.string.act_filter_type_cd, it) } ?: more,
        icon = singleIconOf(rest),
        selected = chosen != null,
        onClick = onClick,
        modifier = modifier,
    )
}

/** A chip that opens a sheet: its arrow points down. */
@Composable
private fun SheetChip(
    text: String,
    spoken: String,
    icon: ImageVector?,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) = FilterChip(
    selected = selected,
    onClick = onClick,
    modifier = modifier,
    label = {
        // On the label, not the chip: TalkBack would read both.
        Text(
            text,
            maxLines = 1,
            modifier = Modifier.clearAndSetSemantics { contentDescription = spoken },
        )
    },
    leadingIcon = icon?.let { { ChipIcon(it) } },
    trailingIcon = { ChipIcon(Icons.Filled.ArrowDropDown) },
    colors = FilterChipDefaults.filterChipColors(containerColor = chipColorOnBar()),
)

@Composable
private fun ClearChip(onClick: () -> Unit) = AssistChip(
    onClick = choosing(action = onClick),
    label = { Text(stringResource(R.string.act_filter_clear_all)) },
    leadingIcon = { ChipIcon(Icons.Filled.Close) },
    colors = AssistChipDefaults.assistChipColors(containerColor = chipColorOnBar()),
)

@Composable
private fun ChipIcon(icon: ImageVector, tint: Color = LocalContentColor.current) = Icon(
    icon,
    contentDescription = null,
    modifier = Modifier.size(FilterChipDefaults.IconSize),
    tint = tint,
)

/** The icon of the one group or type that [filter] selects; null for none or several. */
private fun singleIconOf(filter: ActivityFilter): ImageVector? = when {
    filter.groups.size == 1 && filter.types.isEmpty() -> filter.groups.first().icon()
    filter.groups.isEmpty() && filter.types.size == 1 -> activityTypeIcon(filter.types.first())
    else -> null
}

/** "Wakesurf", "Wakesurf +2", or null when no type is selected. */
@Composable
private fun typeChipText(filter: ActivityFilter): String? {
    val names =
        filter.groups.sortedBy { it.ordinal }.map { sportName(it) } +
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
