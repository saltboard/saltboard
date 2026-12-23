// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import io.github.saltboard.core.ui.Format
import io.github.saltboard.core.ui.art.MetricGlyph
import io.github.saltboard.core.ui.haptics.SaltboardHaptic
import io.github.saltboard.core.ui.haptics.perform
import io.github.saltboard.core.ui.theme.SaltboardSpacing
import io.github.saltboard.core.ui.theme.SaltboardTheme
import io.github.saltboard.core.ui.theme.Topic
import io.github.saltboard.core.ui.theme.metricNumber

/**
 * One value on a neutral card: badge, label, number and what it means in words. A tap clicks and
 * opens the metric. TalkBack stops on the tile once and reads [spoken].
 *
 * @param spoken everything the tile shows, units in words.
 * @param muted draws the number in the quieter text colour: there is no value ("—").
 * @param status what the number means: the [StatusLine]s under it.
 */
@Composable
fun TileRowScope.MetricTile(
    topic: Topic,
    glyph: MetricGlyph,
    label: String,
    value: String,
    unit: String?,
    spoken: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    muted: Boolean = false,
    status: @Composable ColumnScope.() -> Unit,
) {
    val quiet = SaltboardTheme.topics.neutral.secondaryContent
    val haptics = LocalHapticFeedback.current
    TileCard(
        modifier
            .viewTrendClickable(MaterialTheme.shapes.large) {
                haptics.perform(SaltboardHaptic.CardTap)
                onClick()
            }
            // After the click, which it would clear: the tile is read once, in words.
            .clearAndSetSemantics { contentDescription = spoken },
    ) {
        CardHeader(
            topic = topic,
            glyph = glyph,
            title = label,
            titleBelow = form.titleBelow,
            chevron = form.chevron,
            chevronTint = quiet,
            titleModifier = Modifier.sharedLabelHeight(),
        )
        TileNumber(value, unit, if (muted) quiet else LocalContentColor.current, unitColor = quiet)
        status()
    }
}

/**
 * A [MetricTile] while its value loads: blocks laid out like the tile. [label], [unit] and [status]
 * are what the tile usually shows, so the blocks take the lines they will take.
 */
@Composable
fun TileRowScope.MetricTileSkeleton(label: String, unit: String?, status: List<String>) {
    val block = MaterialTheme.colorScheme.surfaceContainerHighest
    TileCard(Modifier) {
        val title = MaterialTheme.typography.titleSmall
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(SaltboardSpacing.xs),
        ) {
            Box(
                Modifier
                    .size(TopicBadgeSize)
                    .clip(SaltboardTheme.corners.capsule)
                    .background(block),
            )
            if (!form.titleBelow) SkeletonText(label, title)
        }
        if (form.titleBelow) {
            Spacer(Modifier.height(SaltboardSpacing.xxs))
            SkeletonText(label, title, Modifier.sharedLabelHeight())
        }
        Box(Modifier.clearAndSetSemantics {}) {
            TileNumber(Format.integer(SAMPLE_NUMBER), unit, Color.Transparent, Color.Transparent)
            Box(Modifier.matchParentSize().clip(MaterialTheme.shapes.extraSmall).background(block))
        }
        status.forEach { SkeletonText(it, statusLineStyle()) }
    }
}

/** The tile's number and its smaller [unit] on one line, shrinking when they do not fit. */
@Composable
private fun TileNumber(value: String, unit: String?, color: Color, unitColor: Color) {
    val style = MaterialTheme.typography.headlineMedium.metricNumber()
    AutoSizeNumber(
        numberWithUnit(
            value,
            unit,
            style,
            unitStyle = MaterialTheme.typography.bodyMedium,
            unitColor = unitColor,
        ),
        style = style.copy(color = color),
    )
}

/** Two digits, as most values of a tile have: the size of the loading block. */
private const val SAMPLE_NUMBER = 50

/** The neutral card of a tile, with less padding in a shared row: there the width goes to text. */
@Composable
private fun TileRowScope.TileCard(modifier: Modifier, content: @Composable ColumnScope.() -> Unit) {
    val tone = SaltboardTheme.topics.neutral
    Card(
        modifier = modifier,
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(
            containerColor = tone.container,
            contentColor = tone.content,
        ),
    ) {
        val padding = if (form.ownRow) {
            PaddingValues(horizontal = SaltboardSpacing.cardPadding, vertical = SaltboardSpacing.s)
        } else {
            PaddingValues(SaltboardSpacing.xs)
        }
        Column(Modifier.padding(padding), content = content)
    }
}
