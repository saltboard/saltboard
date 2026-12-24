// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.ui.components

import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import io.github.saltboard.R
import io.github.saltboard.core.ui.art.MetricGlyph
import io.github.saltboard.core.ui.art.MetricIcon
import io.github.saltboard.core.ui.theme.SaltboardSpacing
import io.github.saltboard.core.ui.theme.SaltboardTheme
import io.github.saltboard.core.ui.theme.Topic
import io.github.saltboard.core.ui.theme.metricNumber
import io.github.saltboard.core.ui.theme.tabularNumbers

/**
 * A value that changes slowly or matters less, as an outlined row on the page's colour: the
 * metric's [glyph] in the topic's accent, its [title] over [details], the number, a chevron. The
 * number moves under the text where both do not fit. A tap opens the metric; TalkBack stops on the
 * row once and reads [spoken].
 *
 * @param muted the number is of an earlier day: it takes the quieter text colour.
 * @param details short lines in [quietRowDetailStyle]: the date of the value, its range.
 */
@Composable
fun QuietRow(
    topic: Topic,
    glyph: MetricGlyph,
    title: String,
    value: String,
    unit: String,
    spoken: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    muted: Boolean = false,
    details: @Composable ColumnScope.() -> Unit,
) {
    val quiet = MaterialTheme.colorScheme.onSurfaceVariant
    OutlinedRow(
        spoken = spoken,
        onClick = onClick,
        clickLabel = stringResource(R.string.metric_view_trend),
        modifier = modifier,
        icon = { MetricIcon(glyph, tint = SaltboardTheme.topics.of(topic).accent) },
    ) {
        BesideOrBelow(
            wide = WidePart.Main,
            gap = SaltboardSpacing.xs,
            main = {
                Column {
                    WholeWordsText(title, MaterialTheme.typography.titleSmall)
                    details()
                }
            },
            aside = {
                val style = MaterialTheme.typography.titleLarge.metricNumber()
                AutoSizeNumber(
                    numberWithUnit(value, unit, style, MaterialTheme.typography.bodyMedium),
                    style = if (muted) style.copy(color = quiet) else style,
                )
            },
            modifier = Modifier.weight(1f),
        )
    }
}

/** A [QuietRow] that leads to a screen instead of a value: [title] over one line of [detail]. */
@Composable
fun QuietLink(
    icon: ImageVector,
    title: String,
    detail: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val quiet = MaterialTheme.colorScheme.onSurfaceVariant
    OutlinedRow(
        spoken = stringResource(R.string.today_list_join, title, detail),
        onClick = onClick,
        clickLabel = null,
        modifier = modifier,
        icon = { Icon(icon, contentDescription = null, tint = quiet) },
    ) {
        Column(Modifier.weight(1f)) {
            WholeWordsText(title, MaterialTheme.typography.titleSmall)
            WholeWordsText(detail, quietRowDetailStyle(), color = quiet)
        }
    }
}

/**
 * The outline, the tap and the chevron of the quiet rows; TalkBack reads [spoken] once, and what a
 * double tap does with a [clickLabel].
 */
@Composable
private fun OutlinedRow(
    spoken: String,
    onClick: () -> Unit,
    clickLabel: String?,
    modifier: Modifier,
    icon: @Composable () -> Unit,
    content: @Composable RowScope.() -> Unit,
) {
    val shape = MaterialTheme.shapes.large
    Row(
        modifier
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, shape)
            .clip(shape)
            .clickable(onClickLabel = clickLabel, role = Role.Button, onClick = onClick)
            .heightIn(min = 64.dp)
            .padding(
                start = SaltboardSpacing.m,
                end = SaltboardSpacing.xs,
                top = SaltboardSpacing.xs,
                bottom = SaltboardSpacing.xs,
            )
            // After the click, which it would clear: the row is read once, in words.
            .clearAndSetSemantics { contentDescription = spoken },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(SaltboardSpacing.xs),
    ) {
        icon()
        content()
        TrendChevron()
    }
}

/** The style of the details of a [QuietRow]. */
@Composable
fun quietRowDetailStyle(): TextStyle = MaterialTheme.typography.bodyMedium.tabularNumbers()
