// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.trends

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.github.saltboard.R
import io.github.saltboard.core.metric.ActivityGroup
import io.github.saltboard.core.ui.Format
import io.github.saltboard.core.ui.chart.ShareBar
import io.github.saltboard.core.ui.components.ActivityGlyph
import io.github.saltboard.core.ui.components.ActivityTotalsLine
import io.github.saltboard.core.ui.components.TrendChevron
import io.github.saltboard.core.ui.theme.SaltboardSpacing
import io.github.saltboard.core.ui.theme.SaltboardTheme
import io.github.saltboard.core.ui.theme.tabularNumbers

// ---------------------------------------------------------------- activities by type

@Composable
internal fun ActivityTypesCard(summary: TrendsSummary) {
    val stats = summary.activities
    if (stats.byType.isEmpty()) return
    val maxSeconds = stats.byType.maxOf { it.seconds }.coerceAtLeast(1.0)
    TrendCard(
        title = stringResource(R.string.trends_activities_title),
        trailing = pluralText(R.plurals.trends_activity_count, stats.count, stats.count),
    ) {
        // The period's totals above the type rows; the count is in the header
        // (ux-activity-summaries.md).
        ActivityTotalsLine(stats.totals, withCount = false)
        val openActivities = LocalOpenActivities.current
        val showLabel = stringResource(R.string.activities_show)
        stats.byType.forEach { type ->
            val color = SaltboardTheme.colors.forActivity(type.group)
            // Each row opens the Activities list filtered to this group and period (ripple + chevron).
            val rowClick = openActivities?.let { open ->
                Modifier.clip(
                    MaterialTheme.shapes.small,
                ).clickable(onClickLabel = showLabel, role = Role.Button) {
                    open(type.group)
                }
            } ?: Modifier
            Row(
                modifier = Modifier.fillMaxWidth().then(
                    rowClick,
                ).heightIn(min = 48.dp).semantics(mergeDescendants = true) {
                },
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(SaltboardSpacing.s),
            ) {
                ActivityGlyph(type.group, size = 36.dp)
                Column(
                    Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(SaltboardSpacing.xxs),
                ) {
                    Row(Modifier.fillMaxWidth()) {
                        Text(
                            groupName(type.group),
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.weight(1f),
                        )
                        Text(
                            "${Format.duration(
                                type.seconds,
                            )} · ${pluralText(
                                R.plurals.trends_activity_count,
                                type.count,
                                type.count,
                            )}",
                            style = MaterialTheme.typography.bodyMedium.tabularNumbers(),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    ShareBar(fraction = (type.seconds / maxSeconds).toFloat(), color = color)
                }
                if (openActivities != null) TrendChevron(20.dp)
            }
        }
        if (stats.timeChange != null || stats.changePending) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    stringResource(R.string.trends_activity_time),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.width(SaltboardSpacing.xs))
                ChangeLine(
                    stats.timeChange,
                    summary.period.previousReference(),
                    pending = stats.changePending,
                )
            }
        }
    }
}

@Composable
private fun groupName(group: ActivityGroup): String = stringResource(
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
