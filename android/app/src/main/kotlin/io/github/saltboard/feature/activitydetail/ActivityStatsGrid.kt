// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.activitydetail

import androidx.activity.compose.PredictiveBackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.Crossfade
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.InlineTextContent
import androidx.compose.foundation.text.appendInlineContent
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.FloatingToolbarDefaults
import androidx.compose.material3.FloatingToolbarExitDirection
import androidx.compose.material3.HorizontalFloatingToolbar
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.Placeholder
import androidx.compose.ui.text.PlaceholderVerticalAlign
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.saltboard.R
import io.github.saltboard.core.ui.AutoRefreshEffect
import io.github.saltboard.core.ui.Format
import io.github.saltboard.core.ui.LocalAppContainer
import io.github.saltboard.core.ui.LocalUnitSystem
import io.github.saltboard.core.ui.Measure
import io.github.saltboard.core.ui.art.CardDecoration
import io.github.saltboard.core.ui.art.CardDecorationStrategy
import io.github.saltboard.core.ui.art.SportHeaderCard
import io.github.saltboard.core.ui.art.SportMotif
import io.github.saltboard.core.ui.art.cardDecoration
import io.github.saltboard.core.ui.art.effectiveSceneSetting
import io.github.saltboard.core.ui.chart.SaltboardLineChart
import io.github.saltboard.core.ui.components.ActivityGlyph
import io.github.saltboard.core.ui.components.ChannelBadge
import io.github.saltboard.core.ui.components.ChartSkeleton
import io.github.saltboard.core.ui.components.FullScreenState
import io.github.saltboard.core.ui.components.GarminSourceLabel
import io.github.saltboard.core.ui.components.SaltboardCard
import io.github.saltboard.core.ui.components.SaltboardHintActionButton
import io.github.saltboard.core.ui.components.SaltboardHintCard
import io.github.saltboard.core.ui.components.SaltboardHintTone
import io.github.saltboard.core.ui.components.SaltboardPullToRefreshBox
import io.github.saltboard.core.ui.components.SaltboardRefreshBar
import io.github.saltboard.core.ui.components.SaltboardRetryIcon
import io.github.saltboard.core.ui.components.SkeletonCards
import io.github.saltboard.core.ui.components.SkeletonText
import io.github.saltboard.core.ui.components.loadingCard
import io.github.saltboard.core.ui.components.saltboardIconButtonShapes
import io.github.saltboard.core.ui.components.stateIcon
import io.github.saltboard.core.ui.fullScreenMessageRes
import io.github.saltboard.core.ui.haptics.rememberScrollHaptics
import io.github.saltboard.core.ui.is24HourClock
import io.github.saltboard.core.ui.map.TrackMap
import io.github.saltboard.core.ui.map.TrackMapDefaults
import io.github.saltboard.core.ui.map.TrackRun
import io.github.saltboard.core.ui.messageRes
import io.github.saltboard.core.ui.motion.edgeSpring
import io.github.saltboard.core.ui.motion.rememberEdgeSpring
import io.github.saltboard.core.ui.openActivityInGarminConnect
import io.github.saltboard.core.ui.saltboardViewModel
import io.github.saltboard.core.ui.spokenMeasure
import io.github.saltboard.core.ui.spokenValue
import io.github.saltboard.core.ui.theme.SaltboardCorners
import io.github.saltboard.core.ui.theme.SaltboardSizes
import io.github.saltboard.core.ui.theme.SaltboardSpacing
import io.github.saltboard.core.ui.theme.SaltboardTheme
import io.github.saltboard.core.ui.theme.activityTypeIcon
import io.github.saltboard.core.ui.theme.metricNumber
import io.github.saltboard.core.ui.theme.tabularNumbers
import io.github.saltboard.core.units.UnitSystem
import kotlin.coroutines.cancellation.CancellationException
import kotlin.math.min
import kotlinx.coroutines.launch

/**
 * 3-column grid of stat tiles (2 columns at large font scales, design.md 8). [decoration] is drawn
 * along the card's bottom edge with its own inset below the last row (docs/ux-art.md §6.1):
 * the wave for water sports, nothing otherwise ([CardDecorationStrategy]).
 */
@Composable
internal fun StatsGrid(
    stats: List<StatItem>,
    calories: CaloriesBreakdown?,
    activityColor: Color,
    surfArt: Boolean,
    decoration: CardDecoration,
) {
    if (stats.isEmpty() && calories == null) return
    val columns = if (LocalDensity.current.fontScale > 1.3f) 2 else 3
    SaltboardCard {
        Column(
            Modifier
                .fillMaxWidth()
                .cardDecoration(
                    decoration,
                    MaterialTheme.shapes.large,
                    MaterialTheme.colorScheme.surfaceContainerLow,
                    contentBottomPadding = SaltboardSpacing.xs,
                )
                .padding(SaltboardSpacing.xs),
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

/** Full-width Calories tile: total as the hero, a two-segment active/resting bar and a legend (ux-activity-extras.md §6). */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CaloriesTile(calories: CaloriesBreakdown, activeColor: Color) {
    val active = calories.active ?: return
    val resting = calories.resting ?: return
    val restingColor = MaterialTheme.colorScheme.outlineVariant
    val description = stringResource(
        R.string.act_calories_description,
        Format.integer(calories.total),
        Format.integer(active),
        Format.integer(resting),
    )
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(SaltboardSpacing.xs)
            .clearAndSetSemantics { contentDescription = description },
    ) {
        Row {
            Text(
                Format.integer(calories.total),
                style = MaterialTheme.typography.titleLarge.metricNumber(),
                maxLines = 1,
                modifier = Modifier.alignByBaseline(),
            )
            Text(
                " " + Format.kcalSymbol(),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                modifier = Modifier.alignByBaseline(),
            )
        }
        Spacer(Modifier.height(SaltboardSpacing.numberToLabel))
        Text(
            stringResource(R.string.act_stat_calories),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(SaltboardSpacing.xs))
        BoxWithConstraints(Modifier.fillMaxWidth().height(8.dp)) {
            val gap = 2.dp
            val barShape = SaltboardTheme.corners.shape(4.dp)
            val available = (maxWidth - gap).coerceAtLeast(0.dp)
            val total = (active + resting).toFloat()
            val restingWidth = (available * (resting / total)).coerceAtLeast(
                4.dp,
            ).coerceAtMost(available)
            Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(gap)) {
                Box(
                    Modifier.width(
                        available - restingWidth,
                    ).fillMaxHeight().clip(barShape).background(activeColor),
                )
                Box(
                    Modifier.width(
                        restingWidth,
                    ).fillMaxHeight().clip(barShape).background(restingColor),
                )
            }
        }
        Spacer(Modifier.height(SaltboardSpacing.xxs))
        FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            LegendEntry(
                active,
                stringResource(R.string.act_calories_active),
                activeColor,
                Modifier.padding(end = SaltboardSpacing.m),
            )
            LegendEntry(resting, stringResource(R.string.act_calories_resting), restingColor)
        }
    }
}

@Composable
private fun LegendEntry(value: Long, word: String, swatch: Color, modifier: Modifier = Modifier) {
    val numberColor = MaterialTheme.colorScheme.onSurface
    val wordColor = MaterialTheme.colorScheme.onSurfaceVariant
    Row(
        modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(SaltboardSpacing.xxs),
    ) {
        Box(Modifier.size(8.dp).clip(SaltboardTheme.corners.shape(2.dp)).background(swatch))
        Text(
            buildAnnotatedString {
                withStyle(SpanStyle(color = numberColor)) { append(Format.integer(value)) }
                append(" ")
                withStyle(SpanStyle(color = wordColor)) { append(word) }
            },
            style = MaterialTheme.typography.labelMedium.tabularNumbers(),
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
    // The caveat is read with the tile; the sheet behind the tap explains it.
    val note = when (item.info) {
        StatInfo.WaterHeartRate -> stringResource(R.string.act_water_hr_note)
        StatInfo.UnreliableElevation -> stringResource(R.string.act_elevation_unreliable_note)
        else -> null
    }
    val valueSpoken = spokenValue(item.value.number, item.value.unit)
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
                    ) { showSheet = true }
                } else {
                    Modifier
                },
            )
            .padding(horizontal = SaltboardSpacing.xs, vertical = SaltboardSpacing.xs)
            .semantics(mergeDescendants = true) {
                contentDescription = listOfNotNull(label, valueSpoken, note).joinToString(", ")
            },
        verticalArrangement = Arrangement.spacedBy(SaltboardSpacing.numberToLabel),
    ) {
        // Dimmed (water-sport HR) values use onSurfaceVariant instead of alpha, so text keeps 4.5:1 contrast.
        val valueColor = if (item.dimmed) muted else MaterialTheme.colorScheme.onSurface
        Row {
            Text(
                item.value.number,
                style = MaterialTheme.typography.titleLarge.metricNumber(),
                color = valueColor,
                maxLines = 1,
                modifier = Modifier.alignByBaseline(),
            )
            if (item.value.unit.isNotEmpty()) {
                Text(
                    " " + item.value.unit,
                    style = MaterialTheme.typography.labelMedium,
                    color = muted,
                    maxLines = 1,
                    modifier = Modifier.alignByBaseline(),
                )
            }
        }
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
                style = MaterialTheme.typography.labelMedium,
                color = muted,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false).padding(top = 1.dp),
            )
        }
    }
    if (showSheet) StatInfoSheet(item, surfArt) { showSheet = false }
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
