// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.today

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.Hyphens
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.saltboard.R
import io.github.saltboard.core.metric.ActivityTotals
import io.github.saltboard.core.metric.ClockWindow
import io.github.saltboard.core.metric.DetailMetric
import io.github.saltboard.core.ui.CompactLayout
import io.github.saltboard.core.ui.Format
import io.github.saltboard.core.ui.LocalUnitSystem
import io.github.saltboard.core.ui.activityTypeLabel
import io.github.saltboard.core.ui.chart.ChartLabel
import io.github.saltboard.core.ui.chart.ChartReferenceLine
import io.github.saltboard.core.ui.chart.SaltboardLineChart
import io.github.saltboard.core.ui.chart.SaltboardStackSegment
import io.github.saltboard.core.ui.chart.SaltboardStackedBar
import io.github.saltboard.core.ui.components.ActivityGlyph
import io.github.saltboard.core.ui.components.ActivityTotalsLine
import io.github.saltboard.core.ui.components.AutoSizeNumber
import io.github.saltboard.core.ui.components.ChangeDirection
import io.github.saltboard.core.ui.components.ChangeIndicator
import io.github.saltboard.core.ui.components.HrvStatus
import io.github.saltboard.core.ui.components.SaltboardCard
import io.github.saltboard.core.ui.components.SaltboardHintCard
import io.github.saltboard.core.ui.components.SaltboardOpenGarminConnectButton
import io.github.saltboard.core.ui.components.SaltboardShape
import io.github.saltboard.core.ui.components.SaltboardShapeBadge
import io.github.saltboard.core.ui.components.TrendChevron
import io.github.saltboard.core.ui.components.activityContainerKey
import io.github.saltboard.core.ui.components.durationText
import io.github.saltboard.core.ui.components.numberWithUnit
import io.github.saltboard.core.ui.components.rememberCountUp
import io.github.saltboard.core.ui.components.saltboardSharedContainer
import io.github.saltboard.core.ui.components.viewTrendClickable
import io.github.saltboard.core.ui.currentFontScale
import io.github.saltboard.core.ui.is24HourClock
import io.github.saltboard.core.ui.spokenMeasure
import io.github.saltboard.core.ui.theme.SaltboardSpacing
import io.github.saltboard.core.ui.theme.SaltboardTheme
import io.github.saltboard.core.ui.theme.metricNumber
import io.github.saltboard.core.ui.theme.tabularNumbers
import io.github.saltboard.core.ui.vibe.CardDecoration
import io.github.saltboard.core.ui.vibe.CardDecorationStrategy
import io.github.saltboard.core.ui.vibe.CardWaveSize
import io.github.saltboard.core.ui.vibe.CrossedBoardsIcon
import io.github.saltboard.core.ui.vibe.LocalSurfArt
import io.github.saltboard.core.ui.vibe.MetricGlyph
import io.github.saltboard.core.ui.vibe.SportMotif
import io.github.saltboard.core.ui.vibe.cardDecoration
import io.github.saltboard.core.ui.vibe.cardDecorationInset
import io.github.saltboard.core.ui.vibe.rememberAnimatorDurationScale
import io.github.saltboard.core.ui.windowWidthDp
import java.time.LocalTime
import kotlin.math.abs
import kotlin.math.min
import kotlin.math.roundToInt

/*
 * Cards of the Today screen (docs/ux-home.md). Above the fold, in a fixed order: the hero (three rings with an
 * identity + the calories bar), sleep, the vitals row and the activities. Below it: insights, heart rate, Body
 * Battery & stress, Fitness, more vitals and weight. Composables only render the models of TodayModel.kt.
 */

/** Above this font scale the legends and the vitals row re-flow (docs/ux-home.md section 9). */
private const val LARGE_FONT_SCALE = 1.3f

// ---------------------------------------------------------------- shared bits

/** Card with a title (design.md: filled Card, surfaceContainerLow, 16 dp padding), one TalkBack node. */
@Composable
private fun TodayCard(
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

/** Plain `7h 20m` for legends and lines. */
private fun shortDuration(seconds: Int): String {
    val totalMinutes = (seconds / 60.0).roundToInt()
    return Format.hoursMinutesText(totalMinutes / 60L, totalMinutes % 60L)
}

private fun minutesText(minutes: Int): String = shortDuration(minutes * 60)

@Composable
private fun isLargeFont(): Boolean = LocalDensity.current.fontScale >= LARGE_FONT_SCALE

/** A card for a part that failed to load: title, message and Retry (the rest of the screen stays). */
@Composable
internal fun FailedCard(title: String, onRetry: () -> Unit) {
    OutlinedCard(Modifier.fillMaxWidth()) {
        Row(
            Modifier.padding(
                start = SaltboardSpacing.cardPadding,
                end = SaltboardSpacing.xs,
                top = SaltboardSpacing.xs,
                bottom = SaltboardSpacing.xs,
            ),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                stringResource(R.string.today_part_failed, title),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f),
            )
            TextButton(onClick = onRetry) { Text(stringResource(R.string.action_retry)) }
        }
    }
}

// ---------------------------------------------------------------- insights

@Composable
internal fun InsightsCard(insights: List<Insight>) {
    // Insights are messages, not metrics: secondaryContainer, extraLarge corners; icons keep their trend color.
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.extraLarge,
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.secondaryContainer,
            contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
        ),
    ) {
        Column(
            Modifier.padding(SaltboardSpacing.cardPadding),
            verticalArrangement = Arrangement.spacedBy(SaltboardSpacing.s),
        ) {
            insights.forEach { insight ->
                val colors = SaltboardTheme.colors
                val (icon, tint) = when (insight.severity) {
                    InsightSeverity.Attention -> Icons.Filled.Warning to colors.trendWarn
                    InsightSeverity.Positive -> Icons.Filled.CheckCircle to colors.trendGood
                    InsightSeverity.Info -> Icons.Filled.Info to colors.trendNeutral
                }
                Row(
                    Modifier.semantics(mergeDescendants = true) {
                    },
                    horizontalArrangement = Arrangement.spacedBy(SaltboardSpacing.s),
                ) {
                    Icon(
                        icon,
                        contentDescription = null,
                        tint = tint,
                        modifier = Modifier.size(20.dp),
                    )
                    Text(insightText(insight), style = MaterialTheme.typography.bodyMedium)
                }
            }
        }
    }
}

@Composable
private fun insightText(insight: Insight): String = when (insight.rule) {
    InsightRule.R1 -> stringResource(R.string.today_insight_r1)
    InsightRule.R2 -> stringResource(R.string.today_insight_r2)
    InsightRule.R3 -> stringResource(R.string.today_insight_r3)
    InsightRule.R4 -> stringResource(R.string.today_insight_r4)
    InsightRule.R5 -> stringResource(R.string.today_insight_r5)
    InsightRule.R6 -> stringResource(R.string.today_insight_r6, insight.minutesToGo ?: 0)
    InsightRule.R7 -> stringResource(R.string.today_insight_r7)
    InsightRule.R8 -> stringResource(R.string.today_insight_r8)
    InsightRule.R10 -> stringResource(R.string.today_insight_r10)
}

// ---------------------------------------------------------------- hero

/** Ring diameter (docs/ux-home.md section 5.1); on narrow screens the ring shrinks with its column, square. */
private val RingSize = RingTextLayout.DESIGN_DIAMETER_DP.dp
private val RingStroke = 11.dp

/** Smallest size of a ring's number when it auto-sizes to fit the inner circle. */
private val RING_TEXT_MIN_SIZE = 12.sp

/** Smallest size of a ring's unit line and of the sub-line under a ring. */
private val RING_UNIT_MIN_SIZE = 8.sp

/**
 * Hero card (docs/ux-home.md sections 5.1–5.2): three equal rings, each with an icon, its value and unit inside,
 * a label with a chevron and a sub-line under it; then the calories row with its stacked active/resting bar and
 * Distance. The one tonal card of the screen (surfaceContainer, extraLarge corners, no shadow).
 *
 * @param countUp a refresh has just replaced the day's hint card with data: the ring numbers and
 *   the calories total count up from 0 and the arcs fill again (docs/ux-empty-states.md section 3).
 */
@Composable
internal fun HeroCard(
    hero: HeroModel,
    isToday: Boolean = true,
    animateFill: Boolean = false,
    onOpen: (DetailMetric) -> Unit = {},
    missing: MissingReason = if (isToday) MissingReason.NotSynced else MissingReason.NoReading,
    caloriesCaption: CaloriesCaption? = null,
    zeroDay: Boolean = false,
    stepsSyncing: Boolean = false,
    countUp: Boolean = false,
) {
    // A "—" reads its reason; a 0 on a day without data adds "Not synced yet." (ux-empty-states.md
    // 7).
    val ringReason = ringReasonText(missing)
    val spokenReason = spokenReasonText(missing)
    val zeroSentence = if (zeroDay) zeroSentenceText(missing) else null
    val series = SaltboardTheme.colors
    // Fill only on this card's first composition: the flag survives the LazyColumn scrolling the card out and back.
    var fillConsumed by rememberSaveable { mutableStateOf(false) }
    val fillNow = remember { animateFill && !fillConsumed }
    LaunchedEffect(Unit) { fillConsumed = true }
    // The count-up plays once per hint replaced, not again when the card scrolls back into view.
    var countConsumed by rememberSaveable(countUp) { mutableStateOf(false) }
    val countNow = remember(countUp) { countUp && !countConsumed }
    LaunchedEffect(countUp) { if (countUp) countConsumed = true }
    val surfArt = LocalSurfArt.current
    val heroShape = MaterialTheme.shapes.extraLarge
    val heroColor = MaterialTheme.colorScheme.surfaceContainer
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = heroShape,
        colors = CardDefaults.cardColors(containerColor = heroColor),
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                // The surf wave along the bottom edge (docs/ux-art.md §6.1), never under text:
                // the decoration adds its own bottom inset below the padding.
                .cardDecoration(
                    heroDecoration(surfArt),
                    heroShape,
                    heroColor,
                    HeroPadding.calculateBottomPadding(),
                )
                .padding(HeroPadding),
            verticalArrangement = Arrangement.spacedBy(SaltboardSpacing.m),
        ) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
                val steps = hero.steps
                val syncingText = stringResource(R.string.today_steps_syncing)
                val stepGoal = hero.stepGoal
                RingMetric(
                    icon = MetricGlyph.Steps.duo,
                    label = stringResource(R.string.today_ring_steps),
                    unit = stringResource(R.string.today_ring_unit_steps),
                    // While today's summary does not count a new activity yet (ux-home.md 5.7).
                    subLine = if (stepsSyncing) {
                        syncingText
                    } else {
                        stepGoal?.let {
                            stringResource(R.string.today_ring_of_goal, Format.integer(it))
                        }
                    },
                    value = steps,
                    goal = stepGoal,
                    color = series.seriesSteps,
                    missingUnit = ringReason,
                    description = when {
                        steps == null -> stringResource(
                            R.string.today_a11y_value_missing,
                            stringResource(R.string.today_ring_steps),
                            spokenReason,
                        )

                        stepGoal == null -> stringResource(
                            R.string.today_ring_a11y_no_goal,
                            stringResource(R.string.today_ring_steps),
                            Format.integer(steps),
                        )

                        steps >= stepGoal -> stringResource(
                            R.string.today_ring_a11y_steps_met,
                            Format.integer(steps),
                            Format.integer(stepGoal),
                        )

                        else -> stringResource(
                            R.string.today_ring_a11y_steps,
                            Format.integer(steps),
                            Format.integer(stepGoal),
                        )
                    }.withSentence(zeroSentence.takeIf { steps == 0 })
                        .withSentence("$syncingText.".takeIf { stepsSyncing }),
                    animateFill = fillNow,
                    countUp = countNow,
                    onClick = { onOpen(DetailMetric.Steps) },
                    modifier = Modifier.weight(1f),
                )
                val minutes = hero.intensityMinutes
                val intensityDescription = when {
                    minutes == null -> stringResource(
                        R.string.today_a11y_value_missing,
                        stringResource(R.string.today_ring_intensity),
                        spokenReason,
                    )

                    else -> stringResource(
                        if (hero.intensityIsWeekly) R.string.today_ring_a11y_intensity_week else R.string.today_ring_a11y_intensity_day,
                        Format.integer(minutes),
                        Format.integer(hero.intensityGoal),
                    ).let {
                        if (minutes >=
                            hero.intensityGoal
                        ) {
                            stringResource(R.string.today_ring_a11y_met, it)
                        } else {
                            it
                        }
                    }
                }
                RingMetric(
                    icon = MetricGlyph.Intensity.duo,
                    label = stringResource(R.string.today_ring_intensity),
                    unit = stringResource(R.string.today_ring_unit_min),
                    subLine = stringResource(
                        if (hero.intensityIsWeekly) R.string.today_ring_intensity_sub_week else R.string.today_ring_intensity_sub_day,
                        Format.integer(hero.intensityGoal),
                    ),
                    value = minutes,
                    goal = hero.intensityGoal,
                    missingUnit = ringReason,
                    color = series.seriesIntensity,
                    description = intensityDescription,
                    animateFill = fillNow,
                    countUp = countNow,
                    onClick = { onOpen(DetailMetric.Intensity) },
                    modifier = Modifier.weight(1f),
                )
                val bbUnit =
                    stringResource(
                        if (isToday) R.string.today_ring_bb_now else R.string.today_ring_bb_end_of_day,
                    )
                // The ring shows the short "day end"; TalkBack says "end of day".
                val bbSpokenUnit = if (isToday) {
                    bbUnit
                } else {
                    stringResource(R.string.today_ring_bb_end_of_day_spoken)
                }
                // Offline keeps the ring's usual "now" under the dash (ux-empty-states.md 4).
                val bbMissingUnit = if (missing == MissingReason.Offline) bbUnit else ringReason
                val high = hero.bodyBatteryHigh
                val low = hero.bodyBatteryLow
                RingMetric(
                    icon = MetricGlyph.BodyBattery.duo,
                    label = stringResource(R.string.today_ring_body_battery),
                    unit = bbUnit,
                    subLine = if (high != null && low != null) {
                        stringResource(
                            R.string.today_ring_bb_high_low,
                            Format.integer(high),
                            Format.integer(low),
                        )
                    } else {
                        null
                    },
                    value = hero.bodyBattery,
                    goal = 100,
                    missingUnit = bbMissingUnit,
                    color = series.seriesBattery,
                    description = hero.bodyBattery?.let {
                        stringResource(
                            R.string.today_ring_a11y_bb,
                            Format.integer(it),
                            bbSpokenUnit,
                        )
                    }
                        ?: stringResource(
                            R.string.today_a11y_value_missing,
                            stringResource(R.string.today_ring_body_battery),
                            spokenReason,
                        ),
                    animateFill = fillNow,
                    countUp = countNow,
                    showGoal = false,
                    onClick = { onOpen(DetailMetric.BodyBattery) },
                    modifier = Modifier.weight(1f),
                )
            }
            CaloriesRow(hero, isToday, onOpen, caloriesCaption, spokenReason, countNow)
        }
    }
}

/** The unit line of a ring that shows "—" (docs/ux-empty-states.md section 4.2). */
@Composable
private fun ringReasonText(reason: MissingReason): String = stringResource(
    when (reason) {
        MissingReason.NotSynced -> R.string.ring_reason_not_synced
        MissingReason.NoReading -> R.string.ring_reason_no_reading
        MissingReason.Offline -> R.string.ring_reason_offline
        MissingReason.NotLoaded -> R.string.ring_reason_not_loaded
    },
)

/** The reason a "—" is read with by TalkBack, never "dash" (docs/ux-empty-states.md section 7). */
@Composable
internal fun spokenReasonText(reason: MissingReason): String = stringResource(
    when (reason) {
        MissingReason.NotSynced -> R.string.reason_a11y_not_synced
        MissingReason.NoReading -> R.string.reason_a11y_no_reading
        MissingReason.Offline -> R.string.reason_a11y_offline
        MissingReason.NotLoaded -> R.string.reason_a11y_not_loaded
    },
)

/** The visible reason line under a "—" in a tile (docs/ux-empty-states.md section 4.2). */
@Composable
internal fun reasonText(reason: MissingReason): String = stringResource(
    when (reason) {
        MissingReason.NotSynced -> R.string.reason_not_synced
        MissingReason.NoReading -> R.string.reason_no_reading
        MissingReason.Offline -> R.string.reason_offline
        MissingReason.NotLoaded -> R.string.reason_not_loaded
    },
)

/**
 * "Not synced yet." after a 0 on a day without watch data; null when the 0 needs no explanation.
 */
@Composable
private fun zeroSentenceText(reason: MissingReason): String? = when (reason) {
    MissingReason.NotSynced -> stringResource(R.string.reason_sentence_not_synced)
    MissingReason.NoReading -> stringResource(R.string.reason_sentence_no_reading)
    MissingReason.Offline, MissingReason.NotLoaded -> null
}

/**
 * This description followed by [sentence] ("Steps, 0 of 10,000. Not synced yet."), or unchanged.
 */
@Composable
private fun String.withSentence(sentence: String?): String =
    if (sentence == null) this else stringResource(R.string.today_a11y_with_reason, this, sentence)

/**
 * One ring column: the ring with icon / value / unit inside, the label + chevron and the sub-line. Equal columns
 * keep three rings side by side down to 360 dp; values auto-size so they never truncate (section 9).
 */
@Composable
private fun RingMetric(
    icon: ImageVector,
    label: String,
    unit: String,
    subLine: String?,
    value: Int?,
    goal: Int?,
    color: Color,
    description: String,
    modifier: Modifier = Modifier,
    missingUnit: String = unit,
    animateFill: Boolean = false,
    countUp: Boolean = false,
    showGoal: Boolean = true,
    onClick: (() -> Unit)? = null,
) {
    val progress = if (value != null && goal != null && goal > 0) value.toFloat() / goal else 0f
    // A refresh that replaced the hint card: the number counts up and the arc fills again
    // (docs/ux-empty-states.md section 3); "Remove animations" snaps both.
    val shown = rememberCountUp(value, countUp)
    val motionOn = rememberAnimatorDurationScale() > 0f
    val refill = countUp && motionOn
    val goalMet = showGoal && goal != null && value != null && value >= goal
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(SaltboardSpacing.xxs),
        modifier = modifier
            .viewTrendClickable(MaterialTheme.shapes.medium, onClick)
            .padding(SaltboardSpacing.xxs)
            .semantics(mergeDescendants = true) { contentDescription = description },
    ) {
        // widthIn before fillMaxWidth: the cap applies to the incoming constraints, then the ring fills it.
        BoxWithConstraints(
            Modifier.widthIn(max = RingSize).fillMaxWidth().aspectRatio(1f),
            contentAlignment = Alignment.Center,
        ) {
            // Keyed on [refill]: a new ring starts from an empty arc when the data replaces the hint.
            key(refill) {
                GoalRing(
                    progress = progress,
                    color = color,
                    animateFill = animateFill || refill,
                    modifier = Modifier.fillMaxSize(),
                )
            }
            // Every row stays inside the inner circle with padding (RingTextLayout).
            val rows = RingTextLayout.rows(minOf(maxWidth, maxHeight).value, RingStroke.value)
            val muted = MaterialTheme.colorScheme.onSurfaceVariant
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Icon(
                    icon,
                    contentDescription = null,
                    tint = color,
                    modifier = Modifier.size(rows.iconDp.dp),
                )
                Box(
                    Modifier.height(rows.numberHeightDp.dp).widthIn(max = rows.numberWidthDp.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    // Unknown: "—" in the number style, onSurfaceVariant; the reason as unit line.
                    // Auto-sized so "12,345" never clips or touches the ring, even at font scale 2.
                    AutoSizeNumber(
                        if (shown == null) {
                            stringResource(R.string.today_value_missing)
                        } else {
                            Format.integer(shown)
                        },
                        style = MaterialTheme.typography.headlineSmall.metricNumber().let {
                            if (value == null) it.copy(color = muted) else it
                        },
                        minFontSize = RING_TEXT_MIN_SIZE,
                    )
                }
                Box(
                    Modifier.height(rows.unitHeightDp.dp).widthIn(max = rows.unitWidthDp.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    AutoSizeNumber(
                        if (value == null) missingUnit else unit,
                        style = MaterialTheme.typography.labelSmall.copy(color = muted),
                        minFontSize = RING_UNIT_MIN_SIZE,
                    )
                }
            }
            // Goal met: the crossed boards on a SoftBurst badge at the ring's top end; Confirm haptic only
            // on the day's first fill. TalkBack says "goal met" through the ring's description.
            if (goalMet) {
                SaltboardShapeBadge(
                    visible = true,
                    modifier = Modifier.align(Alignment.TopEnd),
                    shape = SaltboardShape.SoftBurst,
                    size = 30.dp,
                    confirmHaptic = animateFill,
                ) {
                    Icon(
                        CrossedBoardsIcon,
                        contentDescription = null,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
        }
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                label,
                style = MaterialTheme.typography.titleSmall,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false),
            )
            if (onClick != null) TrendChevron(16.dp)
        }
        // Always a one-line sub-line slot (blank without a goal), so the three columns line up; it
        // shrinks instead of wrapping ("this week · of 150").
        AutoSizeNumber(
            subLine ?: " ",
            style = MaterialTheme.typography.labelMedium.tabularNumbers().copy(
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            ),
            minFontSize = RING_UNIT_MIN_SIZE,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

/**
 * Goal ring (design.md 3): a round-cap arc from 12 o'clock on a track tinted with the series hue. Always a
 * centred circle of the smaller side. With [animateFill] the first value fills with the motion scheme's slow
 * spatial spec; later changes (refresh) and rings composed without it (swipes, scroll back) snap.
 */
@Composable
private fun GoalRing(
    progress: Float,
    color: Color,
    modifier: Modifier = Modifier,
    animateFill: Boolean = false,
    stroke: Dp = RingStroke,
) {
    val track = SaltboardTheme.colors.seriesTrack(
        color,
        MaterialTheme.colorScheme.surfaceContainerHighest,
    )
    val target = progress.coerceIn(0f, 1f)
    val spec = MaterialTheme.motionScheme.slowSpatialSpec<Float>()
    val fill = remember { Animatable(if (animateFill) 0f else target) }
    var played by remember { mutableStateOf(!animateFill) }
    LaunchedEffect(target) {
        if (!played) {
            played = true
            fill.animateTo(target, spec)
        } else {
            fill.snapTo(target)
        }
    }
    RingCanvas(track, color, fill.value, stroke, modifier)
}

/** The ring's drawing, shared with the skeleton (a 0-length arc draws only the track). */
@Composable
private fun RingCanvas(
    track: Color,
    color: Color,
    sweepFraction: Float,
    stroke: Dp,
    modifier: Modifier,
) {
    Canvas(modifier) {
        val w = stroke.toPx()
        val side = min(size.width, size.height)
        val diameter = side - w
        if (diameter <= 0f) return@Canvas
        val topLeft = Offset((size.width - diameter) / 2f, (size.height - diameter) / 2f)
        val arcSize = Size(diameter, diameter)
        val style = Stroke(width = w, cap = StrokeCap.Round)
        drawArc(
            track,
            startAngle = 0f,
            sweepAngle = 360f,
            useCenter = false,
            topLeft = topLeft,
            size = arcSize,
            style = style,
        )
        val sweep = sweepFraction.coerceIn(0f, 1f)
        if (sweep > 0f) {
            drawArc(
                color,
                startAngle = -90f,
                sweepAngle = 360f * sweep,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = style,
            )
        }
    }
}

/**
 * The hero's calories row (docs/ux-home.md section 5.2): flame + total + "Calories so far",
 * Distance at the end, each its own ≥ 48 dp clickable; then the active/resting bar (one hue, two
 * strengths) and its legend. Always drawn (docs/ux-empty-states.md section 4): an unknown value
 * shows "—" with no bar; 0 kcal on today shows a neutral track and the [caption].
 */
@Composable
private fun CaloriesRow(
    hero: HeroModel,
    isToday: Boolean,
    onOpen: (DetailMetric) -> Unit,
    caption: CaloriesCaption?,
    spokenReason: String,
    countUp: Boolean = false,
) {
    val calories = hero.calories
    val shownTotal = rememberCountUp(calories?.total, countUp)
    val distance = hero.distanceMeters
    val coral = SaltboardTheme.colors.seriesCalories
    val restingColor = coral.copy(
        alpha = 0.35f,
    ).compositeOver(MaterialTheme.colorScheme.surfaceContainerHighest)
    val captionText = when (caption) {
        CaloriesCaption.AfterSync -> stringResource(R.string.today_calories_caption_after_sync)
        CaloriesCaption.RestingOnly -> stringResource(R.string.today_calories_caption_resting_only)
        null -> null
    }
    val missing = stringResource(R.string.today_value_missing)
    Column(
        Modifier.padding(horizontal = SaltboardSpacing.xxs),
        verticalArrangement = Arrangement.spacedBy(SaltboardSpacing.xs),
    ) {
        // SpaceBetween instead of a weighted spacer: a spacer weighted next to the calories group
        // takes half the free width and cuts "Calories so far" short. The distance is measured
        // first and the calories group gets everything that is left.
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            val label =
                stringResource(
                    if (isToday) R.string.today_calories_so_far else R.string.today_calories,
                )
            val description = when {
                calories == null -> stringResource(
                    R.string.today_a11y_value_missing,
                    label,
                    spokenReason,
                )

                calories.hasBar -> stringResource(
                    R.string.today_calories_a11y,
                    label,
                    Format.integer(calories.total),
                    Format.integer(calories.active),
                    Format.integer(calories.resting),
                )

                else -> stringResource(
                    R.string.today_calories_a11y_total,
                    label,
                    Format.integer(calories.total),
                )
            }
            val spoken = captionText?.let {
                stringResource(R.string.today_a11y_with_reason, description, "$it.")
            } ?: description
            Row(
                Modifier
                    .weight(1f, fill = false)
                    .viewTrendClickable(MaterialTheme.shapes.small, {
                        onOpen(DetailMetric.ActiveKcal)
                    })
                    .heightIn(min = 48.dp)
                    .semantics(mergeDescendants = true) { contentDescription = spoken },
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(SaltboardSpacing.xs),
            ) {
                Icon(
                    MetricGlyph.Calories.duo,
                    contentDescription = null,
                    tint = coral,
                    modifier = Modifier.size(20.dp),
                )
                val style = MaterialTheme.typography.titleLarge.metricNumber()
                // The label on its own line above the total, so a narrow row never squeezes it out.
                Column {
                    // Two lines at most: at 200 % font the label wraps instead of losing words.
                    Text(
                        label,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (calories == null) {
                        Text(
                            missing,
                            style = style,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                        )
                    } else {
                        Text(
                            numberWithUnit(
                                Format.integer(shownTotal ?: calories.total),
                                stringResource(R.string.unit_kcal),
                                style,
                            ),
                            style = style,
                            maxLines = 1,
                        )
                    }
                }
            }
            val units = LocalUnitSystem.current
            val distanceDescription = if (distance == null) {
                stringResource(
                    R.string.today_a11y_value_missing,
                    stringResource(R.string.today_hero_distance),
                    spokenReason,
                )
            } else {
                stringResource(
                    R.string.today_distance_a11y,
                    spokenMeasure(Format.longDistanceMeasure(distance, units)),
                )
            }
            Row(
                Modifier
                    // The minimum gap to the calories group, outside the touch target.
                    .padding(start = SaltboardSpacing.xs)
                    .viewTrendClickable(MaterialTheme.shapes.small, {
                        onOpen(DetailMetric.Distance)
                    })
                    .heightIn(min = 48.dp)
                    .semantics(mergeDescendants = true) {
                        contentDescription = distanceDescription
                    },
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(SaltboardSpacing.xs),
            ) {
                val style = MaterialTheme.typography.titleMedium.metricNumber()
                if (distance == null) {
                    Text(
                        missing,
                        style = style,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                    )
                } else {
                    val measure = Format.longDistanceMeasure(distance, units)
                    Text(
                        numberWithUnit(measure.number, measure.unit.symbol, style),
                        style = style,
                        maxLines = 1,
                    )
                }
                Text(
                    stringResource(R.string.today_hero_distance),
                    style = MaterialTheme.typography.labelMedium,
                    maxLines = 1,
                )
            }
        }
        val active = calories?.active
        val resting = calories?.resting
        if (calories != null && active != null && resting != null) {
            // Each part keeps a visible sliver (≈ 4 dp on a phone) even when it is tiny next to the other.
            val floor = calories.total * MIN_SEGMENT_FRACTION
            Box(Modifier.clearAndSetSemantics {}) {
                SaltboardStackedBar(
                    listOf(
                        SaltboardStackSegment(maxOf(active.toDouble(), floor), coral),
                        SaltboardStackSegment(maxOf(resting.toDouble(), floor), restingColor),
                    ),
                    height = 10.dp,
                )
            }
            // Start / end on one line; stacked at large font scales so the legend never truncates.
            val activeEntry = @Composable {
                LegendEntry(
                    coral,
                    Format.integer(active),
                    stringResource(R.string.today_calories_active),
                )
            }
            val restingEntry = @Composable {
                LegendEntry(
                    restingColor,
                    Format.integer(resting),
                    stringResource(R.string.today_calories_resting),
                )
            }
            if (isLargeFont()) {
                Column(
                    Modifier.clearAndSetSemantics {
                    },
                    verticalArrangement = Arrangement.spacedBy(SaltboardSpacing.xxs),
                ) {
                    activeEntry()
                    restingEntry()
                }
            } else {
                Row(
                    Modifier.fillMaxWidth().clearAndSetSemantics {
                    },
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    activeEntry()
                    restingEntry()
                }
            }
        } else if (calories != null && calories.total == 0) {
            // Nothing counted yet: a neutral track keeps the card's shape (ux-empty-states.md 4).
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(10.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.surfaceContainerHighest)
                    .clearAndSetSemantics {},
            )
        }
        if (captionText != null) {
            Text(
                captionText,
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.clearAndSetSemantics {},
            )
        }
    }
}

/** Below this share of the total a calories segment is widened, so it never disappears (≈ 4 dp of ~370 dp). */
private const val MIN_SEGMENT_FRACTION = 0.012

/** An 8 dp swatch, the number (onSurface, tabular) and the word (onSurfaceVariant). */
@Composable
private fun LegendEntry(color: Color, number: String, word: String) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(SaltboardSpacing.xs),
    ) {
        Box(Modifier.size(8.dp).clip(MaterialTheme.shapes.extraSmall).background(color))
        Text(number, style = MaterialTheme.typography.labelLarge.tabularNumbers())
        Text(
            word,
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

// ---------------------------------------------------------------- sleep

/**
 * Sleep card (docs/ux-home.md section 5.3): bed–wake times in the header, the duration with Garmin's sleep-need
 * line, the score on the right, the stage bar (totals, not chronology) with a 4-column legend and, on today's
 * evening, Garmin's sleep need for tonight. Taps open the Sleep detail.
 */
@Composable
internal fun SleepCard(
    sleep: SleepModel,
    showTonight: Boolean = false,
    onOpen: (DetailMetric) -> Unit = {},
) {
    val colors = MaterialTheme.colorScheme
    val qualifier = sleepQualifier(sleep.qualifier)
    // Stage tones start from the fixed series teal, so they never go grey with a low-chroma wallpaper.
    val base = SaltboardTheme.colors.seriesSteps
    val stages = listOf(
        Triple(stringResource(R.string.today_sleep_stage_deep), sleep.deepSeconds, base),
        Triple(
            stringResource(R.string.today_sleep_stage_light),
            sleep.lightSeconds,
            lerp(base, colors.surface, 0.6f),
        ),
        Triple(
            stringResource(R.string.today_sleep_stage_rem),
            sleep.remSeconds,
            lerp(base, colors.surface, 0.35f),
        ),
        Triple(
            stringResource(R.string.today_sleep_stage_awake),
            sleep.awakeSeconds,
            SaltboardTheme.colors.seriesBattery,
        ),
    ).filter { it.second > 0 }
    val need = sleep.needMinutes
    val needLine = when {
        need == null -> null

        sleep.needMet == true -> stringResource(R.string.today_sleep_need_met, minutesText(need))

        else -> stringResource(
            R.string.today_sleep_need_short,
            minutesText(need),
            minutesText(sleep.needShortMinutes ?: 0),
        )
    }
    val is24Hour = is24HourClock()
    val tonight = sleep.tonightNeedMinutes?.takeIf { showTonight }?.let { need ->
        val bed = sleep.tonightBedtime
        if (bed == null) {
            stringResource(R.string.today_sleep_tonight, minutesText(need))
        } else {
            stringResource(
                R.string.today_sleep_tonight_bedtime,
                minutesText(need),
                Format.timeWindow(bed.start, bed.end, is24Hour),
            )
        }
    }
    val bedWake = if (sleep.bedtime != null && sleep.wake != null) {
        stringResource(
            R.string.today_sleep_bed_wake,
            Format.timeOfDay(sleep.bedtime, is24Hour),
            Format.timeOfDay(sleep.wake, is24Hour),
        )
    } else {
        null
    }
    val description = listOfNotNull(
        stringResource(R.string.today_sleep_card_a11y, Format.duration(sleep.sleepSeconds)),
        sleep.score?.let { "${stringResource(R.string.today_sleep_score)} $it" },
        qualifier,
        needLine,
        stages.joinToString(", ") {
            "${it.first} ${shortDuration(it.second)}"
        }.takeIf { it.isNotEmpty() },
        tonight,
    ).joinToString(". ")
    SaltboardCard(
        modifier = Modifier.viewTrendClickable(MaterialTheme.shapes.large) {
            onOpen(DetailMetric.Sleep)
        },
    ) {
        Column(
            Modifier.padding(SaltboardSpacing.cardPadding).semantics(mergeDescendants = true) {
                contentDescription =
                    description
            },
            verticalArrangement = Arrangement.spacedBy(SaltboardSpacing.s),
        ) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    MetricGlyph.Sleep.duo,
                    contentDescription = null,
                    tint = base,
                    modifier = Modifier.size(20.dp),
                )
                Spacer(Modifier.width(SaltboardSpacing.xs))
                Text(
                    stringResource(R.string.today_sleep_title),
                    style = MaterialTheme.typography.titleMedium,
                )
                if (bedWake != null) {
                    Spacer(Modifier.width(SaltboardSpacing.s))
                    Text(
                        bedWake,
                        style = MaterialTheme.typography.labelMedium.tabularNumbers(),
                        color = colors.onSurfaceVariant,
                    )
                }
                Spacer(Modifier.weight(1f))
                TrendChevron()
            }
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom) {
                Column(
                    Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(SaltboardSpacing.xxs),
                ) {
                    val durationStyle = MaterialTheme.typography.displaySmall.metricNumber()
                    AutoSizeNumber(
                        durationText(sleep.sleepSeconds, durationStyle),
                        style = durationStyle,
                    )
                    if (needLine != null) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(SaltboardSpacing.xxs),
                        ) {
                            // Met: a check in trendGood. Short: no icon, no warning colour; it states a fact (D5).
                            if (sleep.needMet == true) {
                                Icon(
                                    Icons.Rounded.Check,
                                    contentDescription = null,
                                    tint = SaltboardTheme.colors.trendGood,
                                    modifier = Modifier.size(16.dp),
                                )
                            }
                            Text(
                                needLine,
                                style = MaterialTheme.typography.labelMedium.tabularNumbers(),
                                color = colors.onSurfaceVariant,
                            )
                        }
                    }
                }
                Column(horizontalAlignment = Alignment.End) {
                    if (sleep.score != null) {
                        Text(
                            Format.integer(sleep.score),
                            style = MaterialTheme.typography.headlineLarge.metricNumber(),
                        )
                        if (qualifier != null) {
                            Text(
                                stringResource(R.string.today_sleep_score_qualifier, qualifier),
                                style = MaterialTheme.typography.labelLarge,
                                color = colors.onSurfaceVariant,
                            )
                        }
                    } else {
                        Text(
                            stringResource(R.string.today_sleep_no_score),
                            style = MaterialTheme.typography.labelMedium,
                            color = colors.onSurfaceVariant,
                        )
                    }
                }
            }
            if (stages.isNotEmpty()) {
                SaltboardStackedBar(
                    stages.map {
                        SaltboardStackSegment(it.second.toDouble(), it.third)
                    },
                )
                StageLegend(stages.map { Triple(it.first, shortDuration(it.second), it.third) })
            }
            if (tonight != null) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(SaltboardSpacing.xxs),
                ) {
                    Icon(
                        Icons.Rounded.Bedtime,
                        contentDescription = null,
                        tint = colors.onSurfaceVariant,
                        modifier = Modifier.size(16.dp),
                    )
                    Text(
                        tonight,
                        style = MaterialTheme.typography.labelMedium.tabularNumbers(),
                        color = colors.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

@Composable
private fun sleepQualifier(key: String?): String? = when (key?.uppercase()) {
    "EXCELLENT" -> stringResource(R.string.today_sleep_excellent)
    "GOOD" -> stringResource(R.string.today_sleep_good)
    "FAIR" -> stringResource(R.string.today_sleep_fair)
    "POOR" -> stringResource(R.string.today_sleep_poor)
    else -> null
}

/**
 * Stage legend: equal columns, the word over the duration (4 × 1; 2 × 2 at large font scales and
 * on narrow phones, [CompactLayout.gridColumns]).
 */
@Composable
private fun StageLegend(items: List<Triple<String, String, Color>>) {
    val perRow = CompactLayout.gridColumns(4, windowWidthDp(), currentFontScale())
    val labelStyle = MaterialTheme.typography.labelMedium.copy(hyphens = Hyphens.Auto)
    Column(verticalArrangement = Arrangement.spacedBy(SaltboardSpacing.xs)) {
        items.chunked(perRow).forEach { row ->
            Row(Modifier.fillMaxWidth()) {
                row.forEach { (label, value, color) ->
                    Column(Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                Modifier.size(
                                    8.dp,
                                ).clip(MaterialTheme.shapes.extraSmall).background(color),
                            )
                            Spacer(Modifier.width(SaltboardSpacing.xs))
                            // Wraps (hyphenated) before it ellipsizes: "Бодрствование" in a quarter row.
                            Text(
                                label,
                                style = labelStyle,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        Text(
                            value,
                            style = MaterialTheme.typography.labelLarge.tabularNumbers(),
                            modifier = Modifier.padding(
                                start =
                                    SaltboardSpacing.s + SaltboardSpacing.xxs,
                            ),
                            maxLines = 1,
                        )
                    }
                }
                repeat(perRow - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

/**
 * Today before noon without last night (docs/ux-home.md section 7, docs/ux-empty-states.md section
 * 4): the hint card's sleep variant, which opens Garmin Connect to sync.
 */
@Composable
internal fun SleepNotSyncedCard(onOpenGarminConnect: () -> Unit) {
    SaltboardHintCard(
        title = stringResource(R.string.hint_sleep_title),
        body = stringResource(R.string.today_sleep_not_synced),
        icon = Icons.Rounded.Bedtime,
    ) { SaltboardOpenGarminConnectButton(onOpenGarminConnect) }
}

/**
 * A 56 dp sleep card for a day with other data but no night (docs/ux-empty-states.md section 4):
 * moon, "Sleep", "No sleep recorded …" and a chevron to the Sleep detail. [isToday] picks "last
 * night".
 */
@Composable
internal fun NoSleepCard(isToday: Boolean, onOpen: (DetailMetric) -> Unit = {}) {
    SaltboardCard(
        modifier = Modifier.viewTrendClickable(MaterialTheme.shapes.large) {
            onOpen(DetailMetric.Sleep)
        },
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .heightIn(min = 56.dp)
                .padding(horizontal = SaltboardSpacing.cardPadding, vertical = SaltboardSpacing.xs)
                .semantics(mergeDescendants = true) {},
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(SaltboardSpacing.s),
        ) {
            Icon(
                MetricGlyph.Sleep.mono,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(20.dp),
            )
            Text(
                stringResource(R.string.today_sleep_title),
                style = MaterialTheme.typography.titleMedium,
            )
            Text(
                stringResource(
                    if (isToday) {
                        R.string.today_sleep_none_last_night
                    } else {
                        R.string.today_sleep_none_night
                    },
                ),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f),
            )
            TrendChevron()
        }
    }
}

// ---------------------------------------------------------------- vitals row

private enum class VitalTile { RestingHr, Hrv, Stress }

/**
 * Vitals row (docs/ux-home.md section 5.4): resting HR, HRV and stress as equal tiles, each its own
 * clickable with a trend colour + arrow + word. All three tiles always stay
 * (docs/ux-empty-states.md section 4): a missing value shows "—" with the [missing] reason, and
 * still opens its metric. At large font scales the row becomes 2 + 1.
 */
@Composable
internal fun VitalsRow(
    vitals: VitalsModel,
    onOpen: (DetailMetric) -> Unit = {},
    missing: MissingReason = MissingReason.NoReading,
) {
    val tiles = VitalTile.entries
    val perRow = CompactLayout.gridColumns(tiles.size, windowWidthDp(), currentFontScale())
    // A part that failed reads "Not loaded" (or "Offline") instead of the day's reason.
    val failedReason = if (missing == MissingReason.Offline) missing else MissingReason.NotLoaded
    val reason = if (vitals.failed) failedReason else missing
    // "Resting HR" may need two lines in a narrow tile: then every tile's label takes two, so the
    // numbers stay aligned across the row.
    var labelLines by remember(LocalDensity.current.fontScale) { mutableIntStateOf(1) }
    Column(verticalArrangement = Arrangement.spacedBy(SaltboardSpacing.xs)) {
        tiles.chunked(perRow).forEach { row ->
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(SaltboardSpacing.xs),
            ) {
                row.forEach { tile ->
                    VitalTileContent(
                        tile,
                        vitals,
                        reason,
                        onOpen,
                        Modifier.weight(1f),
                        labelLines = labelLines,
                        onLabelLines = { labelLines = maxOf(labelLines, it) },
                    )
                }
                repeat(perRow - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

@Composable
private fun VitalTileContent(
    tile: VitalTile,
    vitals: VitalsModel,
    missing: MissingReason,
    onOpen: (DetailMetric) -> Unit,
    modifier: Modifier,
    labelLines: Int,
    onLabelLines: (Int) -> Unit,
) {
    when (tile) {
        VitalTile.RestingHr -> VitalCard(
            icon = MetricGlyph.HeartRate.mono,
            label = stringResource(R.string.today_vitals_rhr),
            value = vitals.restingHr?.let { Format.integer(it) },
            unit = stringResource(R.string.unit_bpm),
            missing = missing,
            onClick = { onOpen(DetailMetric.HeartRate) },
            labelLines = labelLines,
            onLabelLines = onLabelLines,
            modifier = modifier,
        ) { RestingHrTrend(vitals.restingHrTrend) }

        VitalTile.Hrv -> {
            val hrv = vitals.hrv
            VitalCard(
                icon = MetricGlyph.Hrv.mono,
                label = stringResource(R.string.today_vitals_hrv),
                value = (hrv?.lastNight ?: hrv?.weeklyAvg)?.let { Format.integer(it) },
                unit = stringResource(R.string.unit_ms),
                missing = missing,
                onClick = { onOpen(DetailMetric.Hrv) },
                labelLines = labelLines,
                onLabelLines = onLabelLines,
                modifier = modifier,
            ) { if (hrv != null) HrvStatus(hrv.status) }
        }

        VitalTile.Stress -> {
            val stress = vitals.stress
            VitalCard(
                icon = MetricGlyph.Stress.mono,
                label = stringResource(R.string.today_vitals_stress),
                value = stress?.let { Format.integer(it.average) },
                unit = stringResource(R.string.today_unit_avg),
                missing = missing,
                onClick = { onOpen(DetailMetric.Stress) },
                labelLines = labelLines,
                onLabelLines = onLabelLines,
                modifier = modifier,
            ) { if (stress != null) StressTrend(stress) }
        }
    }
}

/**
 * One vitals tile; a null [value] shows "—" (no unit) with the [missing] reason line under it.
 *
 * @param labelLines lines the label takes (1 or 2), shared by the row so the numbers line up.
 * @param onLabelLines reports how many lines this tile's label needs.
 */
@Composable
private fun VitalCard(
    icon: ImageVector,
    label: String,
    value: String?,
    unit: String,
    missing: MissingReason,
    onClick: () -> Unit,
    modifier: Modifier,
    labelLines: Int = 1,
    onLabelLines: (Int) -> Unit = {},
    context: @Composable () -> Unit,
) {
    val reason = reasonText(missing)
    val spoken = stringResource(R.string.today_a11y_value_missing, label, spokenReasonText(missing))
    SaltboardCard(modifier = modifier.viewTrendClickable(MaterialTheme.shapes.large, onClick)) {
        Column(
            Modifier
                .padding(SaltboardSpacing.s)
                .then(
                    if (value == null) {
                        Modifier.clearAndSetSemantics { contentDescription = spoken }
                    } else {
                        Modifier.semantics(mergeDescendants = true) {}
                    },
                ),
            verticalArrangement = Arrangement.spacedBy(SaltboardSpacing.xxs),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(SaltboardSpacing.xxs),
            ) {
                Icon(
                    icon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp),
                )
                // Whole words on up to two lines ("Resting HR"), never "Restin…".
                Text(
                    label,
                    style = headingLabel(),
                    minLines = labelLines,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    onTextLayout = { onLabelLines(it.lineCount) },
                    modifier = Modifier.weight(1f, fill = false),
                )
                TrendChevron(14.dp)
            }
            val style = MaterialTheme.typography.headlineSmall.metricNumber()
            if (value == null) {
                Text(
                    stringResource(R.string.today_value_missing),
                    style = style,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    reason,
                    style = headingLabel(),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                AutoSizeNumber(
                    numberWithUnit(
                        value,
                        unit,
                        style,
                        unitStyle = MaterialTheme.typography.labelMedium,
                    ),
                    style = style,
                )
                context()
            }
        }
    }
}

private fun Trend.changeDirection(): ChangeDirection = when (direction) {
    TrendDirection.Up -> ChangeDirection.Up
    TrendDirection.Down -> ChangeDirection.Down
    TrendDirection.Same -> ChangeDirection.Same
}

@Composable
private fun Trend.color(): Color = when (favorable) {
    true -> SaltboardTheme.colors.trendGood
    false -> SaltboardTheme.colors.trendWarn
    null -> SaltboardTheme.colors.trendNeutral
}

/** `labelMedium` wrapping whole words evenly (`LineBreak.Heading`) instead of filling the line. */
@Composable
private fun headingLabel(): TextStyle =
    MaterialTheme.typography.labelMedium.copy(lineBreak = LineBreak.Heading)

/** `↓ 3 below usual` / `→ about usual` / `↑ 5 above usual` (health.md section 2: arrow + number + word). */
@Composable
private fun RestingHrTrend(trend: Trend?) {
    if (trend == null) return
    val amount = Format.integer(abs(trend.delta))
    val text = when (trend.direction) {
        TrendDirection.Up -> stringResource(R.string.today_vitals_above_usual, amount)
        TrendDirection.Down -> stringResource(R.string.today_vitals_below_usual, amount)
        TrendDirection.Same -> stringResource(R.string.today_vitals_about_usual)
    }
    ChangeIndicator(trend.changeDirection(), text, trend.color())
}

/**
 * The band on one line and how it compares with the usual on the next (`Medium` / `↑ above usual`):
 * in a third of the screen "Medium, above usual" broke after the comma or mid-phrase.
 */
@Composable
private fun StressTrend(stress: StressTile) {
    val band = stressBandLabel(stress.band)
    Text(
        band,
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
    )
    val trend = stress.trend ?: return
    val text = when (trend.direction) {
        TrendDirection.Up -> stringResource(R.string.today_vitals_trend_above)
        TrendDirection.Down -> stringResource(R.string.today_vitals_trend_below)
        TrendDirection.Same -> stringResource(R.string.today_vitals_trend_usual)
    }
    ChangeIndicator(trend.changeDirection(), text, trend.color())
}

@Composable
private fun stressBandLabel(band: StressBand): String = stringResource(
    when (band) {
        StressBand.Rest -> R.string.today_stress_rest
        StressBand.Low -> R.string.today_stress_low
        StressBand.Medium -> R.string.today_stress_medium
        StressBand.High -> R.string.today_stress_high
    },
)

// ---------------------------------------------------------------- heart rate

@Composable
internal fun HeartRateCard(hr: HeartRateModel, onOpen: (DetailMetric) -> Unit = {}) {
    val bpm = stringResource(R.string.unit_bpm)
    val description =
        stringResource(R.string.today_hr_a11y, Format.integer(hr.min), Format.integer(hr.max))
    val is24Hour = is24HourClock()
    TodayCard(
        title = stringResource(R.string.today_hr_title),
        onClick = { onOpen(DetailMetric.HeartRate) },
        icon = MetricGlyph.HeartRate.duo,
        iconTint = SaltboardTheme.colors.seriesSteps,
        trailing = {
            Text(
                listOfNotNull(
                    hr.min?.let { "${stringResource(R.string.today_hr_min).lowercase()} $it" },
                    hr.max?.let { "${stringResource(R.string.today_hr_max).lowercase()} $it" },
                ).joinToString(" · "),
                style = MaterialTheme.typography.labelMedium.tabularNumbers(),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        },
    ) {
        SaltboardLineChart(
            x = hr.hours,
            y = hr.bpm,
            areaFill = true,
            xRange = 0.0..24.0,
            xLabels = listOf(0, 6, 12, 18).map {
                ChartLabel(it.toDouble(), Format.axisHour(it, is24Hour))
            },
            unit = bpm,
            gapThreshold = TodayModelBuilder.HR_GAP_HOURS,
            referenceLines = listOfNotNull(hr.resting?.let { ChartReferenceLine(it.toDouble()) }),
            tooltip = { i ->
                "${Format.integer(hr.bpm[i])} $bpm · ${hourLabel(hr.hours[i], is24Hour)}"
            },
            contentDescription = description,
        )
    }
}

/** Hours since midnight of a day chart -> its time of day, the end of the day kept at 23:59. */
private fun hourLabel(hours: Double, is24Hour: Boolean): String {
    val totalMinutes = (hours * 60).roundToInt().coerceIn(0, 24 * 60 - 1)
    return Format.hourOfDay(totalMinutes / 60.0, is24Hour)
}

// ---------------------------------------------------------------- Body Battery & stress

/**
 * Below the fold (docs/ux-home.md section 5.6): Body Battery charged / drained / high–low, then the stress
 * proportion bar. Two clickable halves open the Body Battery and the Stress details.
 */
@Composable
internal fun BodyBatteryStressCard(
    model: BodyBatteryStressModel,
    onOpen: (DetailMetric) -> Unit = {},
) {
    val bb = model.bodyBattery
    val stress = model.stress?.takeIf { it.restPercent != null }
    SaltboardCard {
        Column(Modifier.padding(vertical = SaltboardSpacing.xs)) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .viewTrendClickable(MaterialTheme.shapes.large) {
                        onOpen(DetailMetric.BodyBattery)
                    }
                    .padding(
                        horizontal = SaltboardSpacing.cardPadding,
                        vertical = SaltboardSpacing.xs,
                    )
                    .semantics(mergeDescendants = true) {},
                verticalArrangement = Arrangement.spacedBy(SaltboardSpacing.s),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        MetricGlyph.BodyBattery.duo,
                        contentDescription = null,
                        tint = SaltboardTheme.colors.seriesBattery,
                        modifier = Modifier.size(20.dp),
                    )
                    Spacer(Modifier.width(SaltboardSpacing.xs))
                    Text(
                        stringResource(R.string.today_bb_stress_title),
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.weight(1f),
                    )
                    TrendChevron()
                }
                if (bb != null) {
                    Row(horizontalArrangement = Arrangement.spacedBy(SaltboardSpacing.l)) {
                        bb.charged?.let {
                            BigStat(
                                stringResource(R.string.today_bb_charged),
                                "+${Format.integer(it)}",
                            )
                        }
                        bb.drained?.let {
                            BigStat(
                                stringResource(R.string.today_bb_drained),
                                "−${Format.integer(it)}",
                            )
                        }
                        if (bb.high != null && bb.low != null) {
                            BigStat(
                                stringResource(R.string.today_bb_high_low),
                                "${Format.integer(bb.high)} / ${Format.integer(bb.low)}",
                            )
                        }
                    }
                }
            }
            if (stress != null) StressSplit(stress) { onOpen(DetailMetric.Stress) }
        }
    }
}

@Composable
private fun BigStat(label: String, value: String) {
    Column(verticalArrangement = Arrangement.spacedBy(SaltboardSpacing.numberToLabel)) {
        Text(
            label,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(value, style = MaterialTheme.typography.headlineSmall.metricNumber(), maxLines = 1)
    }
}

@Composable
private fun StressSplit(stress: StressTile, onClick: () -> Unit) {
    val rest = stress.restPercent ?: return
    val low = stress.lowPercent ?: 0.0
    val medium = stress.mediumPercent ?: 0.0
    val high = stress.highPercent ?: 0.0
    val colors = MaterialTheme.colorScheme
    val battery = SaltboardTheme.colors.seriesBattery
    val warn = SaltboardTheme.colors.seriesIntensity
    val line = stringResource(
        R.string.today_stress_line,
        rest.roundToInt().toString(),
        low.roundToInt().toString(),
        medium.roundToInt().toString(),
        high.roundToInt().toString(),
    )
    Column(
        Modifier
            .fillMaxWidth()
            .viewTrendClickable(MaterialTheme.shapes.large, onClick)
            .padding(horizontal = SaltboardSpacing.cardPadding, vertical = SaltboardSpacing.xs)
            .semantics(mergeDescendants = true) { contentDescription = line },
        verticalArrangement = Arrangement.spacedBy(SaltboardSpacing.xs),
    ) {
        SaltboardStackedBar(
            listOf(
                SaltboardStackSegment(rest, battery),
                SaltboardStackSegment(low, lerp(battery, colors.surface, 0.45f)),
                SaltboardStackSegment(medium, warn),
                SaltboardStackSegment(high, SaltboardTheme.colors.seriesCalories),
            ),
            height = 10.dp,
        )
        Text(
            line,
            style = MaterialTheme.typography.labelMedium.tabularNumbers(),
            color = colors.onSurfaceVariant,
        )
    }
}

// ---------------------------------------------------------------- more vitals

/** Below the fold: SpO2 average and lowest of the day; opens the SpO2 detail. */
@Composable
internal fun MoreVitalsCard(model: MoreVitalsModel, onOpen: (DetailMetric) -> Unit = {}) {
    TodayCard(
        title = stringResource(R.string.today_more_vitals_title),
        onClick = { onOpen(DetailMetric.Spo2) },
        icon = MetricGlyph.Spo2.mono,
        iconTint = MaterialTheme.colorScheme.onSurfaceVariant,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(SaltboardSpacing.s),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(SaltboardSpacing.numberToLabel)) {
                Text(
                    stringResource(R.string.today_spo2),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                val style = MaterialTheme.typography.headlineSmall.metricNumber()
                Text(numberWithUnit(Format.integer(model.spo2Average), "%", style), style = style)
            }
            model.spo2Lowest?.let {
                Text(
                    stringResource(R.string.today_spo2_lowest, Format.integer(it)),
                    style = MaterialTheme.typography.labelMedium.tabularNumbers(),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

// ---------------------------------------------------------------- activities

/**
 * The day's activities (docs/ux-home.md section 5.5), newest first, as M3E segmented list items with the shared
 * [ActivityGlyph]; with [subtitle] "Latest activity · Sat, 29 Nov" on today without activities.
 *
 * @param totals the day's totals, shown as one line under the title (ux-activity-summaries.md);
 *   null for none.
 */
@Composable
internal fun ActivitiesCard(
    activities: List<ActivityRowModel>,
    onOpenActivity: (Long) -> Unit,
    title: String = stringResource(R.string.today_activities_title),
    subtitle: String = stringResource(R.string.today_activities_newest_first),
    showDayInRow: Boolean = false,
    totals: ActivityTotals? = null,
) {
    Column(
        Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap),
    ) {
        Row(
            Modifier
                .padding(
                    start = SaltboardSpacing.xxs,
                    top = SaltboardSpacing.xxs,
                    bottom = SaltboardSpacing.xs,
                )
                .semantics(mergeDescendants = true) { heading() },
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(SaltboardSpacing.xs),
        ) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            Text(
                subtitle,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        totals?.let {
            ActivityTotalsLine(
                it,
                withCount = false,
                modifier = Modifier.padding(
                    start = SaltboardSpacing.xxs,
                    bottom = SaltboardSpacing.xs,
                ),
            )
        }
        activities.forEachIndexed { i, activity ->
            ActivityRow(activity, index = i, count = activities.size, showDay = showDayInRow, onClick = {
                onOpenActivity(activity.id)
            })
        }
    }
}

/**
 * A new user's activities slot (docs/ux-empty-states.md section 4): "No activities yet. Time to
 * catch a wave?"
 */
@Composable
internal fun NoActivitiesYetCard() {
    Column(
        Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(SaltboardSpacing.xs),
    ) {
        Text(
            stringResource(R.string.today_activities_title),
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier
                .padding(start = SaltboardSpacing.xxs, top = SaltboardSpacing.xxs)
                .semantics { heading() },
        )
        SaltboardCard {
            Text(
                stringResource(R.string.today_activities_none_yet),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(SaltboardSpacing.cardPadding),
            )
        }
    }
}

@Composable
private fun ActivityRow(
    activity: ActivityRowModel,
    index: Int,
    count: Int,
    showDay: Boolean,
    onClick: () -> Unit,
) {
    val is24Hour = is24HourClock()
    val time = activity.start?.let { activityRowTime(it, showDay, is24Hour) }
    val supporting = listOfNotNull(
        time,
        activity.durationSeconds?.let { Format.clock(it) },
        activity.distanceMeters?.let { Format.distance(it, LocalUnitSystem.current) },
    ).joinToString(" · ")
    // The glyph morphs to a circle while the row is pressed; the row grows into the detail.
    val interactions = remember { MutableInteractionSource() }
    val pressed by interactions.collectIsPressedAsState()
    val motif = SportMotif.fromTypeKey(activity.typeKey)
    val shapes = ListItemDefaults.segmentedShapes(index, count)
    // A faint wave along the bottom of a water sport's row (design.md 10).
    val decoration = CardDecorationStrategy.forActivityRow(motif, LocalSurfArt.current)
    SegmentedListItem(
        onClick = onClick,
        shapes = shapes,
        modifier = Modifier
            .fillMaxWidth()
            .saltboardSharedContainer(activityContainerKey(activity.id))
            .cardDecoration(
                decoration,
                shapes.shape,
                MaterialTheme.colorScheme.surfaceContainer,
                contentBottomPadding = 0.dp,
            ),
        interactionSource = interactions,
        leadingContent = {
            ActivityGlyph(
                activity.group,
                size = 40.dp,
                pressed = pressed,
                motif = motif,
            )
        },
        supportingContent = {
            if (supporting.isNotEmpty()) {
                Text(
                    supporting,
                    style = MaterialTheme.typography.bodyMedium.tabularNumbers(),
                )
            }
        },
        trailingContent = activity.averageHr?.let { hr ->
            @Composable {
                Text(
                    numberWithUnit(
                        Format.integer(hr),
                        stringResource(R.string.unit_bpm),
                        MaterialTheme.typography.titleMedium.metricNumber(),
                        unitStyle = MaterialTheme.typography.labelMedium,
                    ),
                    style = MaterialTheme.typography.titleMedium.metricNumber(),
                    maxLines = 1,
                )
            }
        },
    ) {
        Text(
            activity.name ?: activityTypeLabel(activity.typeKey),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

// ---------------------------------------------------------------- weight

@Composable
internal fun WeightCard(weight: WeightModel, onOpen: (DetailMetric) -> Unit = {}) {
    TodayCard(
        title = stringResource(R.string.today_weight_title),
        onClick = { onOpen(DetailMetric.Weight) },
        icon = MetricGlyph.Weight.mono,
        iconTint = MaterialTheme.colorScheme.onSurfaceVariant,
    ) {
        val weightStyle = MaterialTheme.typography.displaySmall.metricNumber()
        val shown = Format.weightMeasure(weight.kg, LocalUnitSystem.current)
        val spokenWeight = spokenMeasure(shown)
        AutoSizeNumber(
            numberWithUnit(shown.number, shown.unit.symbol, weightStyle),
            style = weightStyle,
            modifier = Modifier.semantics { contentDescription = spokenWeight },
        )
        val details = listOfNotNull(
            weight.bodyFatPercent?.let {
                stringResource(R.string.today_weight_body_fat, Format.decimal(it))
            },
            weight.bmi?.let { stringResource(R.string.today_weight_bmi, Format.decimal(it)) },
        )
        if (details.isNotEmpty()) {
            Text(
                details.joinToString(" · "),
                style = MaterialTheme.typography.labelMedium.tabularNumbers(),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        weight.time?.let { time ->
            val clock = Format.timeOfDay(time, is24HourClock())
            Text(
                stringResource(R.string.today_weight_latest_at, clock),
                style = MaterialTheme.typography.labelMedium.tabularNumbers(),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/** Inner padding of the hero card and its skeleton; the decoration's inset comes on top. */
private val HeroPadding = PaddingValues(
    start = SaltboardSpacing.s,
    end = SaltboardSpacing.s,
    top = SaltboardSpacing.m,
    bottom = SaltboardSpacing.m,
)

/**
 * The hero card's decoration: always the surf wave while "Surf art" is on. An explicit choice, not
 * [io.github.saltboard.core.ui.vibe.CardDecorationStrategy]: the wave is the app's surf identity
 * here, not an activity's sport (docs/ux-art.md §6.1).
 */
private fun heroDecoration(surfArt: Boolean): CardDecoration =
    if (surfArt) CardDecoration.Wave(CardWaveSize.Hero) else CardDecoration.None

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
