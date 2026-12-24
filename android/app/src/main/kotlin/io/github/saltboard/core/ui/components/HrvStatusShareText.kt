// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import io.github.saltboard.R
import io.github.saltboard.core.metric.HrvStatusShare

/** "Balanced on 24 of 30 days": Garmin's word and how often it held (docs/health.md section 2). */
@Composable
fun hrvStatusShareText(share: HrvStatusShare): String = stringResource(
    R.string.trends_hrv_status_share,
    hrvStatusWord(share.status),
    pluralStringResource(R.plurals.trends_coverage_days, share.of, share.days, share.of),
)
