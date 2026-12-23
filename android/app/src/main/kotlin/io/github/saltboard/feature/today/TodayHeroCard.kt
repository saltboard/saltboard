// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.today

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.saltboard.R
import io.github.saltboard.core.metric.DetailMetric
import io.github.saltboard.core.ui.Format
import io.github.saltboard.core.ui.art.CardDecoration
import io.github.saltboard.core.ui.art.CardWaveSize
import io.github.saltboard.core.ui.art.CrossedBoardsIcon
import io.github.saltboard.core.ui.art.LocalSurfArt
import io.github.saltboard.core.ui.art.MetricGlyph
import io.github.saltboard.core.ui.art.cardDecoration
import io.github.saltboard.core.ui.art.rememberAnimatorDurationScale
import io.github.saltboard.core.ui.components.AutoSizeNumber
import io.github.saltboard.core.ui.components.SaltboardShape
import io.github.saltboard.core.ui.components.SaltboardShapeBadge
import io.github.saltboard.core.ui.components.TrendChevron
import io.github.saltboard.core.ui.components.rememberCountUp
import io.github.saltboard.core.ui.components.viewTrendClickable
import io.github.saltboard.core.ui.theme.SaltboardSpacing
import io.github.saltboard.core.ui.theme.SaltboardTheme
import io.github.saltboard.core.ui.theme.metricNumber
import io.github.saltboard.core.ui.theme.tabularNumbers
import kotlin.math.min

/** Ring diameter (docs/ux-home.md section 5.1); on narrow screens the ring shrinks with its column, square. */
internal val RingSize = RingTextLayout.DESIGN_DIAMETER_DP.dp

/** Stroke width of a ring's track and arc, shared with the hero skeleton. */
internal val RingStroke = 11.dp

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
                val bbHighLow = if (high != null && low != null) {
                    stringResource(
                        R.string.today_ring_bb_high_low,
                        Format.integer(high),
                        Format.integer(low),
                    )
                } else {
                    null
                }
                RingMetric(
                    icon = MetricGlyph.BodyBattery.duo,
                    label = stringResource(R.string.today_ring_body_battery),
                    unit = bbUnit,
                    subLine = bbHighLow,
                    value = hero.bodyBattery,
                    goal = 100,
                    missingUnit = bbMissingUnit,
                    color = series.seriesBattery,
                    // With the "high 88 · low 31" line under the ring, in whole words.
                    description = (
                        hero.bodyBattery?.let {
                            stringResource(
                                R.string.today_ring_a11y_bb,
                                Format.integer(it),
                                bbSpokenUnit,
                            )
                        } ?: stringResource(
                            R.string.today_a11y_value_missing,
                            stringResource(R.string.today_ring_body_battery),
                            spokenReason,
                        )
                        ).withSentence(spokenHighLow(high, low)),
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
    // Decided when the hint leaves, so a later change of the setting does not play it again.
    val refill = remember(countUp) { countUp && motionOn }
    val goalMet = showGoal && goal != null && value != null && value >= goal
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(SaltboardSpacing.xxs),
        modifier = modifier
            .viewTrendClickable(MaterialTheme.shapes.medium, onClick)
            .padding(SaltboardSpacing.xxs)
            // After the click, which it would clear: the ring is one text, read once (#278).
            .clearAndSetSemantics { contentDescription = description },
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
internal fun RingCanvas(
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

/** Inner padding of the hero card and its skeleton; the decoration's inset comes on top. */
internal val HeroPadding = PaddingValues(
    start = SaltboardSpacing.s,
    end = SaltboardSpacing.s,
    top = SaltboardSpacing.m,
    bottom = SaltboardSpacing.m,
)

/**
 * The hero card's decoration: always the surf wave while "Surf art" is on. An explicit choice, not
 * [io.github.saltboard.core.ui.art.CardDecorationStrategy]: the wave is the app's surf identity
 * here, not an activity's sport (docs/ux-art.md §6.1).
 */
internal fun heroDecoration(surfArt: Boolean): CardDecoration =
    if (surfArt) CardDecoration.Wave(CardWaveSize.Hero) else CardDecoration.None
