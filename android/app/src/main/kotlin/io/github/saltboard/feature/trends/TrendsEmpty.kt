// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.trends

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.rounded.Watch
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import io.github.saltboard.R
import io.github.saltboard.core.metric.DetailMetric
import io.github.saltboard.core.time.DateRange
import io.github.saltboard.core.ui.Format
import io.github.saltboard.core.ui.PeriodTitles
import io.github.saltboard.core.ui.components.SaltboardCard
import io.github.saltboard.core.ui.components.SaltboardHintActionButton
import io.github.saltboard.core.ui.components.SaltboardHintCard
import io.github.saltboard.core.ui.components.SaltboardHintTone
import io.github.saltboard.core.ui.components.SaltboardOpenGarminConnectButton
import io.github.saltboard.core.ui.components.SaltboardRateLimitedHintCard
import io.github.saltboard.core.ui.components.SaltboardRetryIcon
import io.github.saltboard.core.ui.theme.SaltboardSpacing
import java.time.LocalDate
import java.time.YearMonth

/*
 * Week and Month without data (docs/ux-empty-states.md section 5): the hint card under the
 * attribution and the frames of the totals, steps and sleep cards, so a period never turns into an
 * empty screen.
 */

/**
 * The hint card of a Week or Month page for [hint]: copy per period, one action. [range] names a
 * past period ("Your watch sent nothing for 2–8 Nov"); [onCurrent] jumps to the current one.
 */
@Composable
internal fun PeriodHintCard(
    hint: PeriodHint,
    period: TrendsPeriod,
    range: DateRange,
    today: LocalDate,
    rateLimitedUntilMillis: Long?,
    onOpenGarminConnect: () -> Unit,
    onRetry: () -> Unit,
    onCurrent: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val isWeek = period == TrendsPeriod.Week
    val retry = @Composable {
        SaltboardHintActionButton(
            stringResource(R.string.action_retry),
            onRetry,
            icon = SaltboardRetryIcon,
        )
    }
    when (hint) {
        PeriodHint.NothingSyncedYet -> SaltboardHintCard(
            title = stringResource(
                if (isWeek) {
                    R.string.trends_hint_week_not_synced_title
                } else {
                    R.string.trends_hint_month_not_synced_title
                },
            ),
            body = stringResource(
                if (isWeek) {
                    R.string.trends_hint_week_not_synced_body
                } else {
                    R.string.trends_hint_month_not_synced_body
                },
            ),
            icon = Icons.Rounded.Watch,
            modifier = modifier,
        ) { SaltboardOpenGarminConnectButton(onOpenGarminConnect) }

        PeriodHint.Welcome -> SaltboardHintCard(
            title = stringResource(R.string.hint_welcome_title),
            body = stringResource(R.string.hint_welcome_body),
            icon = Icons.Rounded.Watch,
            postcard = true,
            modifier = modifier,
        ) { SaltboardOpenGarminConnectButton(onOpenGarminConnect) }

        PeriodHint.NoWatchData -> {
            val name = if (isWeek) {
                PeriodTitles.week(range.start, range.endInclusive, today)
            } else {
                PeriodTitles.month(YearMonth.from(range.start), today)
            }
            SaltboardHintCard(
                title = stringResource(
                    if (isWeek) {
                        R.string.trends_hint_week_no_data_title
                    } else {
                        R.string.trends_hint_month_no_data_title
                    },
                ),
                body = stringResource(R.string.trends_hint_no_data_body, name),
                icon = Icons.Rounded.Watch,
                modifier = modifier,
            ) {
                SaltboardHintActionButton(
                    stringResource(
                        if (isWeek) {
                            R.string.trends_go_to_this_week
                        } else {
                            R.string.trends_go_to_this_month
                        },
                    ),
                    onCurrent,
                )
            }
        }

        PeriodHint.Offline -> SaltboardHintCard(
            title = stringResource(R.string.hint_offline_title),
            body = stringResource(
                if (isWeek) R.string.hint_offline_body_week else R.string.hint_offline_body_month,
            ),
            icon = Icons.Outlined.CloudOff,
            tone = SaltboardHintTone.Neutral,
            modifier = modifier,
            action = retry,
        )

        PeriodHint.Failed -> SaltboardHintCard(
            title = stringResource(R.string.hint_failed_title),
            body = stringResource(R.string.hint_failed_body),
            icon = Icons.Outlined.ErrorOutline,
            tone = SaltboardHintTone.Neutral,
            modifier = modifier,
            action = retry,
        )

        PeriodHint.RateLimited -> SaltboardRateLimitedHintCard(
            rateLimitedUntilMillis,
            onRetry,
            modifier,
        )
    }
}

/**
 * The totals frame: steps per day, intensity and activities in one row, for a period without
 * day values (docs/ux-empty-states.md section 5) or whose daily summaries or activities failed.
 * Counters of a loaded but empty part are 0 and the average is unknown ("—", "no days yet"); a
 * tile whose part failed shows "—" with "Couldn't load", never 0 (#144).
 */
@Composable
internal fun TotalsFrameCard(summary: TrendsSummary) {
    val isWeek = summary.period == TrendsPeriod.Week
    val daysFailed = summary.failed.any(TrendsInput.Days)
    val activitiesFailed = summary.failed.any(TrendsInput.Activities)
    val missing = stringResource(R.string.today_value_missing)
    val failed = stringResource(R.string.trends_tile_failed)
    SaltboardCard {
        Column(
            Modifier.padding(SaltboardSpacing.cardPadding),
            verticalArrangement = Arrangement.spacedBy(SaltboardSpacing.xs),
        ) {
            Text(
                stringResource(R.string.trends_totals_title),
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.padding(bottom = SaltboardSpacing.xxs),
            )
            Row(
                Modifier.fillMaxWidth().height(IntrinsicSize.Min),
                horizontalArrangement = Arrangement.spacedBy(SaltboardSpacing.xs),
            ) {
                val tile = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .clip(MaterialTheme.shapes.medium)
                    .background(MaterialTheme.colorScheme.surfaceContainer)
                    .padding(SaltboardSpacing.s)
                    .semantics(mergeDescendants = true) {}
                EmptyTotal(
                    label = stringResource(R.string.trends_steps_per_day),
                    value = missing,
                    note = if (daysFailed) failed else stringResource(R.string.trends_no_days_yet),
                    modifier = tile,
                )
                EmptyTotal(
                    label = stringResource(
                        if (isWeek) {
                            R.string.metric_intensity_minutes
                        } else {
                            R.string.trends_intensity_per_week
                        },
                    ),
                    value = if (daysFailed) missing else Format.integer(0),
                    note = if (daysFailed) {
                        failed
                    } else {
                        stringResource(
                            R.string.trends_of_goal,
                            Format.integer(summary.intensity.weeklyGoal),
                        )
                    },
                    modifier = tile,
                )
                EmptyTotal(
                    label = stringResource(R.string.trends_activities_count_title),
                    value = if (activitiesFailed) {
                        missing
                    } else {
                        Format.integer(summary.activities.count)
                    },
                    note = if (activitiesFailed) {
                        failed
                    } else {
                        stringResource(
                            if (isWeek) {
                                R.string.trends_this_week_lower
                            } else {
                                R.string.trends_this_month_lower
                            },
                        )
                    },
                    modifier = tile,
                )
            }
        }
    }
}

@Composable
private fun EmptyTotal(label: String, value: String, note: String, modifier: Modifier) {
    Box(modifier) {
        Column(verticalArrangement = Arrangement.spacedBy(SaltboardSpacing.numberToLabel)) {
            Text(
                label,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
            )
            HeroValue(value = value, unit = null, label = null, large = false)
            Text(
                note,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/**
 * The steps card of a period without data: the chart frame with its day labels and goal line, no
 * bars, and on the current period "Today so far: 0 steps. Later days fill in as they come."
 */
@Composable
internal fun EmptyStepsCard(summary: TrendsSummary, isCurrent: Boolean) {
    val metric = stringResource(R.string.metric_steps)
    TrendCard(
        title = metric,
        trailing = stringResource(R.string.trends_daily_average) + " " +
            stringResource(R.string.today_value_missing),
    ) {
        StepsChart(summary, metric)
        if (isCurrent) {
            Text(
                stringResource(R.string.trends_today_so_far_steps, Format.integer(0)),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/** The sleep card of a period without nights: "—" + "per night · no nights synced yet". */
@Composable
internal fun EmptySleepCard(isCurrent: Boolean) {
    EmptyMeasurementCard(
        title = stringResource(R.string.trends_sleep_title),
        reason = stringResource(
            if (isCurrent) {
                R.string.trends_sleep_per_night_none_yet
            } else {
                R.string.trends_sleep_per_night_none
            },
        ),
        metric = DetailMetric.Sleep,
    )
}

/**
 * A measurement card (sleep, resting HR, HRV, Body Battery, stress) of a period without a single
 * reading: the card stays, with "—" in the number style and [reason] next to it ("no readings
 * this week"), instead of disappearing (docs/ux-empty-states.md section 5). TalkBack reads the
 * reason, never "dash". [metric] keeps the card tappable: the detail may have older history.
 */
@Composable
internal fun EmptyMeasurementCard(title: String, reason: String, metric: DetailMetric?) {
    TrendCard(title = title, metric = metric) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(SaltboardSpacing.s),
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.clearAndSetSemantics { contentDescription = reason },
        ) {
            Text(
                stringResource(R.string.today_value_missing),
                style = heroStyle(large = false),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                reason,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
