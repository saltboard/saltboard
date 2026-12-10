// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.trends

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import io.github.saltboard.core.ui.components.SaltboardCard
import io.github.saltboard.core.ui.components.SkeletonLine
import io.github.saltboard.core.ui.theme.SaltboardSizes
import io.github.saltboard.core.ui.theme.SaltboardSpacing
import java.time.LocalDate

/*
 * Week/Month cards while their own parts load (docs/ux-empty-states.md section 2): grey blocks
 * in the layout of the loaded card (same paddings, gaps and text line heights), so nothing shifts
 * when the data arrives. The callers give each one its TalkBack node ("Loading sleep").
 */

/**
 * A metric card ([TrendCard]) while it loads: title, the big number and its label, the change
 * line and, with [chart], the chart area.
 */
@Composable
internal fun TrendCardSkeleton(modifier: Modifier = Modifier, chart: Boolean = true) {
    val block = MaterialTheme.colorScheme.surfaceContainerHighest
    SaltboardCard(modifier = modifier.fillMaxWidth()) {
        Column(
            Modifier.padding(SaltboardSpacing.cardPadding),
            verticalArrangement = Arrangement.spacedBy(SaltboardSpacing.xs),
        ) {
            SkeletonLine(block, MaterialTheme.typography.titleMedium, 104.dp)
            SkeletonLine(block, heroStyle(), 120.dp)
            SkeletonLine(block, MaterialTheme.typography.labelMedium, 96.dp)
            ChangeLinePlaceholder()
            if (chart) {
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(SaltboardSizes.chartInCard)
                        .clip(MaterialTheme.shapes.medium)
                        .background(block),
                )
            }
        }
    }
}

/**
 * The totals card while it loads: its title and [TOTALS_SKELETON_TILES] tiles, two per row, laid
 * out like [TotalsCard].
 */
@Composable
internal fun TotalsSkeleton(modifier: Modifier = Modifier) {
    val block = MaterialTheme.colorScheme.surfaceContainerHighest
    SaltboardCard(modifier = modifier.fillMaxWidth()) {
        Column(
            Modifier.padding(SaltboardSpacing.cardPadding),
            verticalArrangement = Arrangement.spacedBy(SaltboardSpacing.xs),
        ) {
            SkeletonLine(
                block,
                MaterialTheme.typography.titleMedium,
                88.dp,
                Modifier.padding(bottom = SaltboardSpacing.xxs),
            )
            List(TOTALS_SKELETON_TILES) { it }.chunked(2).forEach { row ->
                Row(
                    Modifier.fillMaxWidth().height(IntrinsicSize.Min),
                    horizontalArrangement = Arrangement.spacedBy(SaltboardSpacing.xs),
                ) {
                    repeat(row.size) {
                        Column(
                            Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .clip(MaterialTheme.shapes.medium)
                                .background(MaterialTheme.colorScheme.surfaceContainer)
                                .heightIn(min = 48.dp)
                                .padding(SaltboardSpacing.s),
                            verticalArrangement =
                                Arrangement.spacedBy(SaltboardSpacing.numberToLabel),
                        ) {
                            SkeletonLine(block, MaterialTheme.typography.labelMedium, 72.dp)
                            SkeletonLine(block, heroStyle(large = false), 64.dp)
                            SkeletonLine(block, MaterialTheme.typography.bodySmall, 80.dp)
                        }
                    }
                    if (row.size == 1) Spacer(Modifier.weight(1f))
                }
            }
        }
    }
}

/**
 * The Month calendar while it loads: its title, the weekday row and one 48 dp row per week of
 * [days], laid out like [CalendarHeatGrid][io.github.saltboard.core.ui.chart.CalendarHeatGrid].
 */
@Composable
internal fun CalendarSkeleton(days: List<LocalDate>, modifier: Modifier = Modifier) {
    val block = MaterialTheme.colorScheme.surfaceContainerHighest
    val leading = days.firstOrNull()?.dayOfWeek?.value?.minus(1) ?: 0
    val weeks = (leading + days.size + DAYS_PER_WEEK - 1) / DAYS_PER_WEEK
    SaltboardCard(modifier = modifier.fillMaxWidth()) {
        Column(
            Modifier.padding(SaltboardSpacing.cardPadding),
            verticalArrangement = Arrangement.spacedBy(SaltboardSpacing.xs),
        ) {
            SkeletonLine(block, MaterialTheme.typography.titleMedium, 104.dp)
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                SkeletonLine(block, MaterialTheme.typography.labelSmall, 160.dp)
                repeat(weeks) {
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .clip(MaterialTheme.shapes.small)
                            .background(block),
                    )
                }
            }
            SkeletonLine(block, MaterialTheme.typography.labelSmall, 120.dp)
        }
    }
}

/** Tiles of the totals skeleton: steps, distance, calories, intensity and activity time. */
private const val TOTALS_SKELETON_TILES = 5

private const val DAYS_PER_WEEK = 7
