// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.History
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import io.github.saltboard.R
import io.github.saltboard.core.ui.Bidi
import io.github.saltboard.core.ui.Format
import io.github.saltboard.core.ui.theme.SaltboardSpacing
import java.time.LocalDate

/*
 * The "Last weigh-in ‹date›" line under a weight that is not the shown day's own: the Weight
 * detail hero and Me's weight row (docs/ux-metric-detail.md "Weight", docs/ux-me.md section 2).
 */

/**
 * "Last weigh-in 14 Jan": the weigh-in's own day ([Format.shortDate]: its year when not
 * [today]'s), never the shown day. [long] spells the month out for TalkBack ("14 January").
 */
@Composable
fun lastWeighInText(weighIn: LocalDate, today: LocalDate, long: Boolean = false): String {
    val day = Format.shortDate(weighIn, today, long = long)
    return stringResource(
        R.string.composition_last_weigh_in,
        if (long) day else Bidi.inSentence(day),
    )
}

/**
 * [text] (a [lastWeighInText]) in [style] and `onSurfaceVariant`. An [outOfDate] weigh-in
 * (`WeighInAge`) gets the decorative history icon before it, so that state is never shown by
 * colour alone.
 */
@Composable
fun LastWeighInLine(
    text: String,
    outOfDate: Boolean,
    style: TextStyle,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(SaltboardSpacing.xxs),
    ) {
        if (outOfDate) {
            Icon(
                Icons.Outlined.History,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(18.dp),
            )
        }
        WholeWordsText(text, style, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
