// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.ui.components

import androidx.annotation.StringRes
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
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import io.github.saltboard.R
import io.github.saltboard.core.ui.Format
import io.github.saltboard.core.ui.art.MetricGlyph
import io.github.saltboard.core.ui.haptics.SaltboardHaptic
import io.github.saltboard.core.ui.haptics.perform
import io.github.saltboard.core.ui.theme.CardTone
import io.github.saltboard.core.ui.theme.SaltboardSpacing
import io.github.saltboard.core.ui.theme.SaltboardTheme
import io.github.saltboard.core.ui.theme.Topic
import io.github.saltboard.core.ui.theme.metricNumber

/**
 * One value on a card: badge, label, number and what it means in words. A tap clicks and opens the
 * metric. TalkBack stops on the tile once and reads [spoken].
 *
 * @param spoken everything the tile shows, units in words.
 * @param onClick null = not tappable (the shape of a loading tile).
 * @param muted draws the number in the quieter text colour: there is no value ("—").
 * @param tone the card: neutral, or the topic's block within the colour budget.
 * @param footer a small chart along the bottom edge, as wide as the card; it brings its own padding.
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
    onClick: (() -> Unit)?,
    modifier: Modifier = Modifier,
    muted: Boolean = false,
    tone: CardTone = SaltboardTheme.topics.neutral,
    footer: (@Composable () -> Unit)? = null,
    status: @Composable ColumnScope.() -> Unit,
) = TopicTile(topic, glyph, label, spoken, onClick, modifier, tone, footer) {
    TileNumber(
        value,
        unit,
        color = if (muted) tone.secondaryContent else tone.content,
        unitColor = tone.secondaryContent,
    )
    status()
}

/**
 * The card of a tile with its badge and label over any [content]; else as [MetricTile].
 *
 * @param clickLabel what a tap opens, when it is not the metric's trend.
 */
@Composable
fun TileRowScope.TopicTile(
    topic: Topic,
    glyph: MetricGlyph,
    label: String,
    spoken: String,
    onClick: (() -> Unit)?,
    modifier: Modifier = Modifier,
    tone: CardTone = SaltboardTheme.topics.neutral,
    footer: (@Composable () -> Unit)? = null,
    @StringRes clickLabel: Int = R.string.metric_view_trend,
    content: @Composable ColumnScope.() -> Unit,
) {
    val haptics = LocalHapticFeedback.current
    val click = onClick?.let { open ->
        {
            haptics.perform(SaltboardHaptic.CardTap)
            open()
        }
    }
    TileCard(
        modifier
            .viewTrendClickable(MaterialTheme.shapes.large, click, clickLabel)
            // After the click, which it would clear: the tile is read once, in words.
            .clearAndSetSemantics { contentDescription = spoken },
        tone,
        footer,
    ) {
        CardHeader(
            topic = topic,
            glyph = glyph,
            title = label,
            titleBelow = form.titleBelow,
            chevron = form.chevron,
            chevronTint = tone.secondaryContent,
            // Only labels on a line of their own differ in height.
            titleModifier = if (form.titleBelow) Modifier.sharedLabelHeight() else Modifier,
            badgeSize = if (large) TopicBadgeLargeSize else TopicBadgeSize,
        )
        content()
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
            Box(
                Modifier
                    .matchParentSize()
                    .padding(vertical = SKELETON_LINE_INSET)
                    .clip(SaltboardTheme.corners.capsule)
                    .background(block),
            )
        }
        status.forEach { SkeletonText(it, statusLineStyle()) }
    }
}

/** The tile's number and its smaller [unit] on one line, shrinking when they do not fit. */
@Composable
fun TileRowScope.TileNumber(value: String, unit: String?, color: Color, unitColor: Color) {
    val type = MaterialTheme.typography
    val style = (if (large) type.displaySmall else type.headlineMedium).metricNumber()
    AutoSizeNumber(
        numberWithUnit(
            value,
            unit,
            style,
            unitStyle = if (large) type.bodyLarge else type.bodyMedium,
            unitColor = unitColor,
        ),
        style = style.copy(color = color),
    )
}

/** Two digits, as most values of a tile have: the size of the loading block. */
private const val SAMPLE_NUMBER = 50

/**
 * The card of a tile, with less padding in a shared row: there the width goes to text. The [footer]
 * stands at the bottom edge, also in a tile made taller by its neighbour.
 */
@Composable
private fun TileRowScope.TileCard(
    modifier: Modifier,
    tone: CardTone = SaltboardTheme.topics.neutral,
    footer: (@Composable () -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    SaltboardCard(modifier, tone) {
        val padding = when {
            form.ownRow ->
                PaddingValues(
                    horizontal = SaltboardSpacing.cardPadding,
                    vertical = SaltboardSpacing.s,
                )

            large -> PaddingValues(SaltboardSpacing.s)

            else -> PaddingValues(SaltboardSpacing.xs)
        }
        Column(Modifier.padding(padding), content = content)
        if (footer != null) {
            Spacer(Modifier.weight(1f))
            footer()
        }
    }
}
