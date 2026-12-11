// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.today

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.saltboard.core.metric.ClockWindow
import io.github.saltboard.core.ui.CompactLayout
import io.github.saltboard.core.ui.components.SaltboardCard
import io.github.saltboard.core.ui.components.TrendChevron
import io.github.saltboard.core.ui.components.viewTrendClickable
import io.github.saltboard.core.ui.currentFontScale
import io.github.saltboard.core.ui.theme.SaltboardSpacing
import io.github.saltboard.core.ui.theme.SaltboardTheme
import io.github.saltboard.core.ui.vibe.LocalSurfArt
import io.github.saltboard.core.ui.vibe.cardDecorationInset
import io.github.saltboard.core.ui.windowWidthDp
import java.time.LocalTime

/*
 * Cards of the Today screen (docs/ux-home.md). Above the fold, in a fixed order: the hero (three rings with an
 * identity + the calories bar), sleep, the vitals row and the activities. Below it: insights, heart rate, Body
 * Battery & stress, Fitness, more vitals and weight. Composables only render the models of TodayModel.kt.
 * Each card lives in its own file (TodayHeroCard.kt, TodaySleepCard.kt, …); this file holds
 * the shared card frame, the skeletons and the page previews.
 */

// ---------------------------------------------------------------- shared bits

/** Card with a title (design.md: filled Card, surfaceContainerLow, 16 dp padding), one TalkBack node. */
@Composable
internal fun TodayCard(
    title: String,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    icon: ImageVector? = null,
    iconTint: Color = Color.Unspecified,
    trailing: @Composable () -> Unit = {},
    content: @Composable () -> Unit,
) {
    // Tappable cards open the metric's trend (docs/ux-metric-detail.md): ripple in the card shape + chevron.
    SaltboardCard(modifier = modifier.viewTrendClickable(MaterialTheme.shapes.large, onClick)) {
        Column(
            Modifier.padding(SaltboardSpacing.cardPadding).semantics(mergeDescendants = true) {},
            verticalArrangement = Arrangement.spacedBy(SaltboardSpacing.s),
        ) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                if (icon != null) {
                    Icon(
                        icon,
                        contentDescription = null,
                        tint = iconTint,
                        modifier = Modifier.size(20.dp),
                    )
                    Spacer(Modifier.width(SaltboardSpacing.xs))
                }
                Text(
                    title,
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.weight(1f),
                )
                trailing()
                if (onClick != null) TrendChevron()
            }
            content()
        }
    }
}

// ---------------------------------------------------------------- skeleton

/**
 * The page skeleton while nothing of the day has arrived (docs/ux-home.md section 7): the card
 * skeletons in the final layout, so nothing shifts when the data arrives.
 */
@Composable
internal fun TodaySkeleton(modifier: Modifier = Modifier) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(SaltboardSpacing.cardGap)) {
        HeroSkeleton()
        SleepSkeleton()
        VitalsSkeleton()
        ActivitiesSkeleton()
    }
}

/**
 * The hero while its parts load: ring tracks in their hues, grey blocks for the numbers and the
 * calories bar. It mirrors [HeroCard] and [RingMetric] (same paddings, gaps and text line heights
 * through [SkeletonLine]), so the rings sit exactly where the loaded rings will.
 */
@Composable
internal fun HeroSkeleton(modifier: Modifier = Modifier) {
    val block = MaterialTheme.colorScheme.surfaceContainerHighest
    val series = SaltboardTheme.colors
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.extraLarge,
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainer,
        ),
    ) {
        // Same padding and decoration inset as the loaded hero, but no wave: the heights match.
        Column(
            Modifier
                .fillMaxWidth()
                .cardDecorationInset(
                    heroDecoration(LocalSurfArt.current),
                    HeroPadding.calculateBottomPadding(),
                )
                .padding(HeroPadding),
            verticalArrangement = Arrangement.spacedBy(SaltboardSpacing.m),
        ) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
                val hues = listOf(
                    series.seriesSteps,
                    series.seriesIntensity,
                    series.seriesBattery,
                )
                hues.forEach { color ->
                    Column(
                        Modifier.weight(1f).padding(SaltboardSpacing.xxs),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(SaltboardSpacing.xxs),
                    ) {
                        val track = series.seriesTrack(
                            color,
                            MaterialTheme.colorScheme.surfaceContainerHighest,
                        )
                        RingCanvas(
                            track,
                            color,
                            0f,
                            RingStroke,
                            Modifier.widthIn(max = RingSize).fillMaxWidth().aspectRatio(1f),
                        )
                        SkeletonLine(block, MaterialTheme.typography.titleSmall, 64.dp)
                        SkeletonLine(block, MaterialTheme.typography.labelMedium, 48.dp)
                    }
                }
            }
            Column(
                Modifier.padding(horizontal = SaltboardSpacing.xxs),
                verticalArrangement = Arrangement.spacedBy(SaltboardSpacing.xs),
            ) {
                Box(Modifier.heightIn(min = 48.dp), contentAlignment = Alignment.CenterStart) {
                    SkeletonLine(block, MaterialTheme.typography.titleLarge, 180.dp)
                }
                SkeletonBlock(block, null, 10.dp)
                SkeletonLine(block, MaterialTheme.typography.labelLarge, 220.dp)
            }
        }
    }
}

/** The sleep card while its parts load: grey blocks for the title, the duration and the stages. */
@Composable
internal fun SleepSkeleton(modifier: Modifier = Modifier) {
    val block = MaterialTheme.colorScheme.surfaceContainerHighest
    SaltboardCard(modifier = modifier) {
        Column(
            Modifier.padding(SaltboardSpacing.cardPadding),
            verticalArrangement = Arrangement.spacedBy(SaltboardSpacing.m),
        ) {
            SkeletonBlock(block, 104.dp, 14.dp)
            SkeletonBlock(block, 190.dp, 30.dp)
            SkeletonBlock(block, null, 12.dp)
            SkeletonBlock(block, null, 24.dp)
        }
    }
}

/**
 * The vitals row while its parts load: three tiles laid out like [VitalsRow] (three in a row, or
 * 2 + 1 at a large font), so the row keeps its height when the values arrive.
 */
@Composable
internal fun VitalsSkeleton(modifier: Modifier = Modifier) {
    val block = MaterialTheme.colorScheme.surfaceContainerHighest
    val tiles = VitalTile.entries
    val perRow = CompactLayout.gridColumns(tiles.size, windowWidthDp(), currentFontScale())
    Column(modifier, verticalArrangement = Arrangement.spacedBy(SaltboardSpacing.xs)) {
        tiles.chunked(perRow).forEach { row ->
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(SaltboardSpacing.xs),
            ) {
                repeat(row.size) {
                    SaltboardCard(modifier = Modifier.weight(1f)) {
                        Column(
                            Modifier.padding(SaltboardSpacing.s),
                            verticalArrangement = Arrangement.spacedBy(SaltboardSpacing.xxs),
                        ) {
                            SkeletonLine(block, MaterialTheme.typography.labelMedium, 54.dp)
                            SkeletonLine(block, MaterialTheme.typography.headlineSmall, 44.dp)
                            SkeletonLine(block, MaterialTheme.typography.labelMedium, 64.dp)
                        }
                    }
                }
                repeat(perRow - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

/** The activities card while its part loads: a title block and one activity row. */
@Composable
internal fun ActivitiesSkeleton(modifier: Modifier = Modifier) {
    val block = MaterialTheme.colorScheme.surfaceContainerHighest
    SaltboardCard(modifier = modifier) {
        Column(
            Modifier.padding(SaltboardSpacing.cardPadding),
            verticalArrangement = Arrangement.spacedBy(SaltboardSpacing.m),
        ) {
            SkeletonBlock(block, 104.dp, 14.dp)
            SkeletonBlock(block, 190.dp, 30.dp)
        }
    }
}

@Composable
private fun SkeletonBlock(color: Color, width: Dp?, height: Dp) {
    Box(
        (if (width != null) Modifier.width(width) else Modifier.fillMaxWidth())
            .heightIn(min = height)
            .clip(CircleShape)
            .background(color),
    )
}

/**
 * A grey pill as tall as one line of [style] (measured with an invisible space, so it follows the
 * font scale): the skeleton's stand-in for a line of text, keeping the loaded layout's heights.
 */
@Composable
private fun SkeletonLine(color: Color, style: TextStyle, width: Dp) {
    Box(Modifier.width(width)) {
        Text(" ", style = style, color = Color.Transparent, maxLines = 1)
        Box(
            Modifier
                .matchParentSize()
                .padding(vertical = SKELETON_LINE_INSET)
                .clip(CircleShape)
                .background(color),
        )
    }
}

/** Space above and below a [SkeletonLine] pill inside its line, so it reads as text, not a bar. */
private val SKELETON_LINE_INSET = 3.dp

// ---------------------------------------------------------------- previews (412 / 360 dp, font 2.0, light / dark)

private val PreviewHero = HeroModel(
    steps = 10412,
    stepGoal = 10000,
    stepsTrend = null,
    intensityMinutes = 95,
    intensityGoal = 150,
    intensityIsWeekly = true,
    bodyBattery = 62,
    distanceMeters = 6400.0,
    activeKcal = 283,
    calories = CaloriesModel(total = 2032, active = 283, resting = 1749),
    bodyBatteryHigh = 94,
    bodyBatteryLow = 21,
)

private val PreviewSleep = SleepModel(
    score = 82,
    qualifier = "GOOD",
    scoreTrend = null,
    sleepSeconds = 26_160,
    deepSeconds = 6_240,
    lightSeconds = 14_100,
    remSeconds = 5_820,
    awakeSeconds = 1_320,
    bedtime = LocalTime.of(23, 38),
    wake = LocalTime.of(7, 19),
    needMinutes = 430,
    tonightNeedMinutes = 445,
    tonightBedtime = ClockWindow(LocalTime.of(0, 35), LocalTime.of(0, 55)),
)

@Composable
private fun PreviewAboveFold(dark: Boolean = false) {
    SaltboardTheme(darkTheme = dark, dynamicColor = false) {
        Column(
            Modifier.background(MaterialTheme.colorScheme.surface).padding(SaltboardSpacing.gutter),
            verticalArrangement = Arrangement.spacedBy(SaltboardSpacing.cardGap),
        ) {
            HeroCard(PreviewHero)
            SleepCard(PreviewSleep, showTonight = true)
            VitalsRow(
                VitalsModel(
                    restingHr = 52,
                    restingHrTrend = Trend(TrendDirection.Down, -3.0, true),
                    restingHr7DayAvg = 54,
                    hrv = HrvTile(61, 58, "BALANCED", 52, 70),
                    stress = StressTile(
                        28,
                        StressBand.Low,
                        Trend(TrendDirection.Same, 1.0, null),
                        46.0,
                        32.0,
                        16.0,
                        6.0,
                    ),
                ),
            )
        }
    }
}

@Preview(name = "Above the fold 412 dp", widthDp = 412)
@Composable
private fun AboveFoldPreview412() = PreviewAboveFold()

@Preview(name = "Above the fold 412 dp dark", widthDp = 412)
@Composable
private fun AboveFoldPreview412Dark() = PreviewAboveFold(dark = true)

@Preview(name = "Above the fold 360 dp", widthDp = 360)
@Composable
private fun AboveFoldPreview360() = PreviewAboveFold()

@Preview(name = "Above the fold 360 dp, font 2.0", widthDp = 360, fontScale = 2f)
@Composable
private fun AboveFoldPreview360Font20() = PreviewAboveFold()

@Preview(name = "Skeleton 412 dp", widthDp = 412)
@Composable
private fun SkeletonPreview() {
    SaltboardTheme(dynamicColor = false) {
        Box(Modifier.padding(SaltboardSpacing.gutter)) { TodaySkeleton() }
    }
}

/** Today before the first sync (docs/ux-empty-states.md 4): zeros, "—" with reasons, the hint. */
@Composable
private fun PreviewNotSynced(dark: Boolean = false) {
    SaltboardTheme(darkTheme = dark, dynamicColor = false) {
        Column(
            Modifier.background(MaterialTheme.colorScheme.surface).padding(SaltboardSpacing.gutter),
            verticalArrangement = Arrangement.spacedBy(SaltboardSpacing.cardGap),
        ) {
            HeroCard(
                PreviewHero.copy(
                    steps = 0,
                    intensityMinutes = 95,
                    bodyBattery = null,
                    distanceMeters = 0.0,
                    calories = CaloriesModel(0, null, null),
                    bodyBatteryHigh = null,
                    bodyBatteryLow = null,
                ),
                caloriesCaption = CaloriesCaption.AfterSync,
                zeroDay = true,
            )
            DayHintCard(
                hint = DayHint.NotSynced,
                date = java.time.LocalDate.now(),
                rateLimitedUntilMillis = null,
                onOpenGarminConnect = {},
                onRetry = {},
                onToday = {},
            )
            VitalsRow(VitalsModel(null, null, null, null, null), missing = MissingReason.NotSynced)
        }
    }
}

@Preview(name = "Not synced 412 dp", widthDp = 412)
@Composable
private fun NotSyncedPreview412() = PreviewNotSynced()

@Preview(name = "Not synced 412 dp dark", widthDp = 412)
@Composable
private fun NotSyncedPreview412Dark() = PreviewNotSynced(dark = true)

@Preview(name = "Not synced 360 dp, font 2.0", widthDp = 360, fontScale = 2f)
@Composable
private fun NotSyncedPreview360Font20() = PreviewNotSynced()
