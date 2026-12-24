// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.trends

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.rounded.Watch
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import io.github.saltboard.R
import io.github.saltboard.core.time.DateRange
import io.github.saltboard.core.ui.PeriodTitles
import io.github.saltboard.core.ui.components.SaltboardHintActionButton
import io.github.saltboard.core.ui.components.SaltboardHintCard
import io.github.saltboard.core.ui.components.SaltboardHintTone
import io.github.saltboard.core.ui.components.SaltboardOpenGarminConnectButton
import io.github.saltboard.core.ui.components.SaltboardRateLimitedHintCard
import io.github.saltboard.core.ui.components.SaltboardRetryIcon
import java.time.LocalDate
import java.time.YearMonth

/*
 * Trends without data (docs/ux-empty-states.md section 5): the hint card under the attribution. The
 * cards under it keep their frames, so a period never turns into an empty screen.
 */

/**
 * The hint card of a page of Trends for [hint]: copy per period, one action. [range] names a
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
