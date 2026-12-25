// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.activitydetail

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.InlineTextContent
import androidx.compose.foundation.text.appendInlineContent
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.Placeholder
import androidx.compose.ui.text.PlaceholderVerticalAlign
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.saltboard.R
import io.github.saltboard.core.ui.CompactLayout
import io.github.saltboard.core.ui.Format
import io.github.saltboard.core.ui.chart.SaltboardStackSegment
import io.github.saltboard.core.ui.chart.SaltboardStackedBar
import io.github.saltboard.core.ui.chart.SegmentSwatch
import io.github.saltboard.core.ui.components.AutoSizeNumber
import io.github.saltboard.core.ui.components.EvenColumns
import io.github.saltboard.core.ui.components.SaltboardCard
import io.github.saltboard.core.ui.components.numberWithUnit
import io.github.saltboard.core.ui.currentFontScale
import io.github.saltboard.core.ui.spokenPacePerLength
import io.github.saltboard.core.ui.spokenParts
import io.github.saltboard.core.ui.spokenValue
import io.github.saltboard.core.ui.spokenWhole
import io.github.saltboard.core.ui.theme.SaltboardSpacing
import io.github.saltboard.core.ui.theme.SaltboardTheme
import io.github.saltboard.core.ui.theme.metricNumber
import io.github.saltboard.core.ui.theme.tabularNumbers
import io.github.saltboard.core.ui.windowWidthDp

/**
 * The numbers that are not on the strong card, in a neutral card: a grid of stat tiles by the width
 * that text really has, three in a row, two, or one with very large text, and the calories across the
 * whole card at the end.
 */
@Composable
internal fun StatsGrid(
    stats: List<StatItem>,
    calories: CaloriesBreakdown?,
    activityColor: Color,
    surfArt: Boolean,
    modifier: Modifier = Modifier,
) {
    if (stats.isEmpty() && calories == null) return
    val columns = statColumns(CompactLayout.effectiveWidthDp(windowWidthDp(), currentFontScale()))
    SaltboardCard(modifier) {
        Column(
            Modifier.fillMaxWidth().padding(SaltboardSpacing.xs),
            verticalArrangement = Arrangement.spacedBy(SaltboardSpacing.xxs),
        ) {
            statRows(stats, columns).forEach { row ->
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(SaltboardSpacing.xxs),
                ) {
                    row.forEach { StatTile(it, Modifier.weight(1f), surfArt) }
                    repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
                }
            }
            // Calories always come last, spanning the whole row (ux-activity-extras.md §6).
            calories?.takeIf { it.hasParts }?.let { CaloriesTile(it, activityColor) }
        }
    }
}

/** How many stat tiles share a row at an effective width of [width] dp ([CompactLayout]). */
internal fun statColumns(width: Float): Int = when {
    width < CompactLayout.SIDE_BY_SIDE_FROM_DP -> 1
    width < CompactLayout.TILE_CHEVRON_FROM_DP -> 2
    else -> 3
}

/** Full-width Calories tile: the total, a bar of its active and resting parts and their legend (ux-activity-extras.md §6). */
@Composable
private fun CaloriesTile(calories: CaloriesBreakdown, activeColor: Color) {
    val active = calories.active ?: return
    val resting = calories.resting ?: return
    val restingColor = SaltboardTheme.topics.data.caloriesResting
    val quiet = SaltboardTheme.topics.neutral.secondaryContent
    val description = stringResource(
        R.string.today_calories_a11y,
        stringResource(R.string.act_stat_calories),
        spokenWhole(R.plurals.unit_spoken_kcal, Format.integer(calories.total)),
        Format.integer(active),
        Format.integer(resting),
    )
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(SaltboardSpacing.xs)
            .clearAndSetSemantics { contentDescription = description },
        verticalArrangement = Arrangement.spacedBy(SaltboardSpacing.xs),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(SaltboardSpacing.numberToLabel)) {
            val numberStyle = MaterialTheme.typography.titleLarge.metricNumber()
            AutoSizeNumber(
                numberWithUnit(
                    Format.integer(calories.total),
                    Format.kcalSymbol(),
                    numberStyle,
                    MaterialTheme.typography.bodyMedium,
                    quiet,
                ),
                numberStyle,
            )
            Text(
                stringResource(R.string.act_stat_calories),
                style = MaterialTheme.typography.bodyMedium,
                color = quiet,
            )
        }
        SaltboardStackedBar(
            listOf(
                SaltboardStackSegment(active.toDouble(), activeColor),
                SaltboardStackSegment(resting.toDouble(), restingColor, level = 0.6f),
            ),
        )
        EvenColumns(gap = SaltboardSpacing.m, rowGap = SaltboardSpacing.xxs) {
            LegendEntry(active, stringResource(R.string.act_calories_active), activeColor)
            LegendEntry(resting, stringResource(R.string.act_calories_resting), restingColor)
        }
    }
}

@Composable
private fun LegendEntry(value: Long, word: String, color: Color) {
    val quiet = SaltboardTheme.topics.neutral.secondaryContent
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(SaltboardSpacing.xxs),
    ) {
        SegmentSwatch(color)
        Text(
            buildAnnotatedString {
                append(Format.integer(value))
                append(" ")
                withStyle(SpanStyle(color = quiet)) { append(word) }
            },
            style = MaterialTheme.typography.bodyMedium.tabularNumbers(),
        )
    }
}

/**
 * One stat tile: the value on top, then the icon and the label (wrapping to two lines under the
 * label's own start, so icons stay in one column). Its height never depends on extras: a
 * comparison or "Garmin estimate" lives in the info sheet, opened by tapping a tile with
 * [StatItem.hasInfoSheet]. One rule: an ⓘ, inline right after the label's last
 * word, always means the tile is tappable (ripple, TalkBack "double-tap to show details"); a tile
 * with nothing to explain has none.
 */
@Composable
internal fun StatTile(item: StatItem, modifier: Modifier = Modifier, surfArt: Boolean = false) {
    val label = stringResource(item.label)
    val spoken = spokenTile(item)
    val hasSheet = item.hasInfoSheet(surfArt)
    var showSheet by rememberSaveable(item.label) { mutableStateOf(false) }
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    Column(
        modifier = modifier
            .clip(MaterialTheme.shapes.small)
            .then(
                if (hasSheet) {
                    Modifier.clickable(
                        onClickLabel = stringResource(R.string.act_stat_info_action),
                        role = Role.Button,
                    ) { showSheet = true }
                } else {
                    Modifier
                },
            )
            .padding(horizontal = SaltboardSpacing.xs, vertical = SaltboardSpacing.xs)
            // The tile is read as one text: its label, the value in words and the caveat. Its
            // children's text is cleared, so TalkBack never reads the visible symbols ("/100 m")
            // after it (#260). Keep it after clickable: semantics after it on this node are lost.
            .clearAndSetSemantics {
                contentDescription = spoken
            },
        verticalArrangement = Arrangement.spacedBy(SaltboardSpacing.numberToLabel),
    ) {
        // Dimmed (water-sport HR) values use onSurfaceVariant instead of alpha, so text keeps 4.5:1 contrast.
        val valueColor = if (item.dimmed) muted else MaterialTheme.colorScheme.onSurface
        // One line that shrinks rather than cut: a long unit ("/500 m") in a narrow tile keeps
        // its "m", never wrapped onto a hidden line (design.md 8).
        val numberStyle =
            MaterialTheme.typography.titleLarge.metricNumber().copy(color = valueColor)
        AutoSizeNumber(
            numberWithUnit(
                item.value.number,
                item.value.unit.replace(' ', '\u00A0'),
                numberStyle,
                MaterialTheme.typography.bodyMedium,
            ),
            numberStyle,
        )
        // Top-aligned: a wrapping label grows downwards; the icon stays level with its first line.
        Row(
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.spacedBy(SaltboardSpacing.xxs),
        ) {
            statGlyph(item.label)?.let { StatTileIcon(it, surfArt) }
            Text(
                buildAnnotatedString {
                    append(label)
                    if (hasSheet) {
                        append("\u00A0")
                        appendInlineContent(INFO_MARK, "ⓘ")
                    }
                },
                inlineContent = if (hasSheet) infoMarkContent(muted) else emptyMap(),
                style = MaterialTheme.typography.bodyMedium,
                color = muted,
                modifier = Modifier.weight(1f, fill = false),
            )
        }
    }
    if (showSheet) StatInfoSheet(item, surfArt) { showSheet = false }
}

/** What there is to know before trusting [item]; the sheet behind its tap explains it. */
@Composable
internal fun statCaveat(item: StatItem): String? = when (item.info) {
    StatInfo.WaterHeartRate -> stringResource(R.string.act_water_hr_note)
    StatInfo.UnreliableElevation -> stringResource(R.string.act_elevation_unreliable_note)
    StatInfo.SweatLoss, null -> null
}

/** [item] as TalkBack reads it: its label, the value in words and the caveat. */
@Composable
internal fun spokenTile(item: StatItem): String =
    spokenParts(stringResource(item.label), spokenStat(item), statCaveat(item))

/**
 * The value of [item] in words. "spm" is steps or strokes per minute, which only the tile knows.
 */
@Composable
private fun spokenStat(item: StatItem): String {
    val value = item.value
    value.per?.let { return spokenPacePerLength(value.number, it) }
    if (value.unit != CADENCE_SYMBOL) return spokenValue(value.number, value.unit)
    return spokenWhole(
        if (item.label == R.string.act_stat_stroke_rate) {
            R.plurals.unit_spoken_strokes_per_minute
        } else {
            R.plurals.unit_spoken_steps_per_minute
        },
        value.number,
    )
}

/** Inline-content id of the ⓘ after a tappable tile's label. */
private const val INFO_MARK = "info"

/** The ⓘ as inline text content: 12 sp, centred on the label's line, in [tint]; decorative. */
private fun infoMarkContent(tint: Color): Map<String, InlineTextContent> = mapOf(
    INFO_MARK to InlineTextContent(
        Placeholder(12.sp, 12.sp, PlaceholderVerticalAlign.TextCenter),
    ) {
        Icon(
            Icons.Outlined.Info,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.fillMaxSize(),
        )
    },
)
