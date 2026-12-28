// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.activitydetail

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.github.saltboard.R
import io.github.saltboard.core.ui.components.SaltboardHintActionButton
import io.github.saltboard.core.ui.components.SaltboardHintCard
import io.github.saltboard.core.ui.components.SaltboardHintTone
import io.github.saltboard.core.ui.components.SaltboardRetryIcon
import io.github.saltboard.core.ui.readInWords
import io.github.saltboard.core.ui.theme.SaltboardSpacing

/**
 * Why runs, laps or the watch model are missing ([FitNotice]): a hint card with Retry for a failed
 * download (disabled while a retry runs), a quiet note when Garmin has no file or it cannot be
 * read.
 */
@Composable
internal fun FitNoticeView(notice: FitNotice, onRetry: () -> Unit) {
    if (!notice.retry) {
        NoteRow(stringResource(notice.bodyRes))
        return
    }
    SaltboardHintCard(
        title = stringResource(notice.titleRes),
        body = stringResource(notice.bodyRes),
        icon = notice.reason.noticeIcon(),
        tone = SaltboardHintTone.Neutral,
        action = {
            SaltboardHintActionButton(
                label = stringResource(R.string.action_retry),
                onClick = onRetry,
                icon = SaltboardRetryIcon,
                enabled = !notice.retrying,
            )
        },
    )
}

/**
 * Why the map and charts are missing ([DetailsNotice]): a hint card with Retry, disabled while a
 * retry runs.
 */
@Composable
internal fun DetailsNoticeView(notice: DetailsNotice, onRetry: () -> Unit) {
    SaltboardHintCard(
        title = stringResource(notice.titleRes),
        body = stringResource(notice.bodyRes),
        icon = notice.reason.noticeIcon(),
        tone = SaltboardHintTone.Neutral,
        action = {
            SaltboardHintActionButton(
                label = stringResource(R.string.action_retry),
                onClick = onRetry,
                icon = SaltboardRetryIcon,
                enabled = !notice.retrying,
            )
        },
    )
}

/** The icon of a notice that explains a failed download: offline or any other failure. */
internal fun FitReason.noticeIcon() =
    if (this == FitReason.Offline) Icons.Outlined.CloudOff else Icons.Outlined.ErrorOutline

@Composable
internal fun NoteRow(text: String) {
    Row(
        modifier = Modifier.fillMaxWidth().semantics(mergeDescendants = true) {},
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(SaltboardSpacing.xs),
    ) {
        Icon(
            Icons.Outlined.Info,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(18.dp),
        )
        Text(
            text,
            Modifier.readInWords(text),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
