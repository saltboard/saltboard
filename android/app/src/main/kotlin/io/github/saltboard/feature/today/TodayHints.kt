// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.today

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.rounded.Watch
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import io.github.saltboard.R
import io.github.saltboard.core.ui.LocalAppClock
import io.github.saltboard.core.ui.PeriodTitles
import io.github.saltboard.core.ui.components.SaltboardHintActionButton
import io.github.saltboard.core.ui.components.SaltboardHintCard
import io.github.saltboard.core.ui.components.SaltboardHintTone
import io.github.saltboard.core.ui.components.SaltboardOpenGarminConnectButton
import io.github.saltboard.core.ui.components.SaltboardRateLimitedHintCard
import io.github.saltboard.core.ui.components.SaltboardRetryIcon
import java.time.LocalDate

/**
 * The one hint card of a Today page (docs/ux-empty-states.md section 4.2): its copy, icon and
 * single action for [hint] on [date]. "Open Garmin Connect" links out, Retry refreshes, "Go to
 * today" jumps to today. The rate-limit card keeps Retry disabled until [rateLimitedUntilMillis]
 * (epoch millis) and names that time.
 */
@Composable
internal fun DayHintCard(
    hint: DayHint,
    date: LocalDate,
    rateLimitedUntilMillis: Long?,
    onOpenGarminConnect: () -> Unit,
    onRetry: () -> Unit,
    onToday: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val today = LocalAppClock.current.today()
    val dayText = PeriodTitles.day(date, today).date
    val openGarminConnect = @Composable { SaltboardOpenGarminConnectButton(onOpenGarminConnect) }
    val retry = @Composable {
        SaltboardHintActionButton(
            stringResource(R.string.action_retry),
            onRetry,
            icon = SaltboardRetryIcon,
        )
    }
    when (hint) {
        DayHint.NotSynced -> SaltboardHintCard(
            title = stringResource(R.string.hint_not_synced_title),
            body = stringResource(R.string.hint_not_synced_body),
            icon = Icons.Rounded.Watch,
            caption = stringResource(R.string.hint_not_synced_caption),
            modifier = modifier,
            action = openGarminConnect,
        )

        DayHint.Welcome -> SaltboardHintCard(
            title = stringResource(R.string.hint_welcome_title),
            body = stringResource(R.string.hint_welcome_body),
            icon = Icons.Rounded.Watch,
            postcard = true,
            modifier = modifier,
            action = openGarminConnect,
        )

        DayHint.RecentDayNoData -> SaltboardHintCard(
            title = stringResource(R.string.hint_recent_day_title),
            body = stringResource(R.string.hint_recent_day_body, dayText),
            icon = Icons.Rounded.Watch,
            modifier = modifier,
            action = openGarminConnect,
        )

        DayHint.OldDayNoData -> SaltboardHintCard(
            title = stringResource(R.string.hint_old_day_title),
            body = stringResource(R.string.hint_old_day_body, dayText),
            icon = Icons.Rounded.Watch,
            modifier = modifier,
        ) {
            SaltboardHintActionButton(stringResource(R.string.today_go_to_today_long), onToday)
        }

        DayHint.Offline -> SaltboardHintCard(
            title = stringResource(R.string.hint_offline_title),
            body = stringResource(
                if (date == today) {
                    R.string.hint_offline_body_today
                } else {
                    R.string.hint_offline_body_day
                },
            ),
            icon = Icons.Outlined.CloudOff,
            tone = SaltboardHintTone.Neutral,
            modifier = modifier,
            action = retry,
        )

        DayHint.Failed -> SaltboardHintCard(
            title = stringResource(R.string.hint_failed_title),
            body = stringResource(R.string.hint_failed_body),
            icon = Icons.Outlined.ErrorOutline,
            tone = SaltboardHintTone.Neutral,
            modifier = modifier,
            action = retry,
        )

        DayHint.RateLimited -> SaltboardRateLimitedHintCard(
            rateLimitedUntilMillis,
            onRetry,
            modifier,
        )
    }
}
