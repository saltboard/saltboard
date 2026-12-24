// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.today

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.layout
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.constrainHeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.saltboard.R
import io.github.saltboard.core.metric.DetailMetric
import io.github.saltboard.core.ui.CompactLayout
import io.github.saltboard.core.ui.Format
import io.github.saltboard.core.ui.LocalUnitSystem
import io.github.saltboard.core.ui.art.LocalSurfArt
import io.github.saltboard.core.ui.art.MetricGlyph
import io.github.saltboard.core.ui.art.SurfScene
import io.github.saltboard.core.ui.art.SurfSceneVariant
import io.github.saltboard.core.ui.components.AutoSizeNumber
import io.github.saltboard.core.ui.components.CardSkeleton
import io.github.saltboard.core.ui.components.GoalBar
import io.github.saltboard.core.ui.components.HeaderDetail
import io.github.saltboard.core.ui.components.SaltboardCard
import io.github.saltboard.core.ui.components.TrendChevron
import io.github.saltboard.core.ui.components.WholeWordsText
import io.github.saltboard.core.ui.components.WideCardHeader
import io.github.saltboard.core.ui.components.rememberCountUp
import io.github.saltboard.core.ui.components.viewTrendClickable
import io.github.saltboard.core.ui.currentFontScale
import io.github.saltboard.core.ui.loadingText
import io.github.saltboard.core.ui.spokenMeasure
import io.github.saltboard.core.ui.spokenParts
import io.github.saltboard.core.ui.theme.SaltboardCorners
import io.github.saltboard.core.ui.theme.SaltboardSpacing
import io.github.saltboard.core.ui.theme.SaltboardTheme
import io.github.saltboard.core.ui.theme.Topic
import io.github.saltboard.core.ui.theme.metricNumber
import io.github.saltboard.core.ui.theme.tabularNumbers
import io.github.saltboard.core.ui.windowWidthDp
import io.github.saltboard.core.ui.withSentence

/** What the steps card moves when it appears or its data arrives. */
internal data class HeroMotion(
    /** The bar fills once: the day's first show of today. */
    val fill: Boolean = false,
    /** The number counts up: a refresh has just replaced the hint card with data. */
    val countUp: Boolean = false,
)

/**
 * The steps, the one strong card of the screen (docs/ux-home.md section 5.1): the day's largest
 * number, "of 8,000" or "Goal of 8,000 met", the goal bar, the distance on foot, and the app's one
 * scene at the bottom end corner. The scene never stands under text: where the window is narrow for
 * its text size it goes first ([CompactLayout.heroHasScene]). The card opens the steps, the distance
 * its own metric ([DistanceLink]): TalkBack stops on both.
 *
 * @param missing why the count is "—".
 * @param zeroDay a day without watch data: a 0 is read with its reason.
 * @param syncing the count lags behind a new activity (section 5.9).
 * @param onOpen null = not tappable (the shape of the loading card).
 */
@Composable
internal fun StepsCard(
    steps: StepsModel,
    onOpen: ((DetailMetric) -> Unit)?,
    modifier: Modifier = Modifier,
    missing: MissingReason = MissingReason.NoReading,
    zeroDay: Boolean = false,
    syncing: Boolean = false,
    motion: HeroMotion = HeroMotion(),
) {
    val tone = SaltboardTheme.topics.hero
    val shape = MaterialTheme.shapes.extraLarge
    val scene = LocalSurfArt.current &&
        CompactLayout.heroHasScene(windowWidthDp(), currentFontScale())
    val spoken = spokenSteps(steps, missing, syncing)
        .withSentence(if (zeroDay && steps.count == 0) zeroSentenceText(missing) else null)
    SaltboardCard(
        modifier
            .viewTrendClickable(shape, onOpen?.let { open -> { open(DetailMetric.Steps) } })
            // The card's own texts are cleared below; the distance keeps its place in the tree.
            .semantics { contentDescription = spoken },
        tone = tone,
        shape = shape,
    ) {
        Box {
            Column(
                Modifier.padding(horizontal = SaltboardSpacing.m, vertical = SaltboardSpacing.s),
            ) {
                WideCardHeader(
                    topic = Topic.Activity,
                    glyph = MetricGlyph.Steps,
                    title = stringResource(R.string.today_steps_title),
                    tone = tone,
                    titleModifier = Modifier.clearAndSetSemantics {},
                    detail = steps.distanceMeters?.takeIf { it > 0 }
                        ?.let { { DistanceLink(it, onOpen) } },
                    hero = true,
                )
                // Beside the scene, which starts under the header.
                val beside = if (scene) {
                    Modifier
                        .heightIn(min = StepsSceneSize.height - SaltboardSpacing.s)
                        .padding(end = StepsSceneSize.width + SaltboardSpacing.m)
                } else {
                    Modifier
                }
                StepsCount(steps, missing, syncing, motion, beside.clearAndSetSemantics {})
            }
            if (scene) {
                SurfScene(
                    SurfSceneVariant.Hero,
                    Modifier
                        .align(Alignment.BottomEnd)
                        .padding(end = SaltboardSpacing.m)
                        .size(StepsSceneSize)
                        .clip(stepsSceneWindow(SaltboardTheme.corners)),
                )
            }
        }
    }
}

/**
 * "3.1 km on foot", which opens the distance: a line of text with a chevron of its own. Its target
 * is [MIN_TARGET] high and reaches over the lines around it, which keep their place.
 */
@Composable
private fun DistanceLink(meters: Double, onOpen: ((DetailMetric) -> Unit)?) {
    val distance = Format.longDistanceMeasure(meters, LocalUnitSystem.current)
    val spoken = stringResource(R.string.today_on_foot, spokenMeasure(distance))
    Row(
        Modifier
            .overlappingTarget()
            .viewTrendClickable(
                MaterialTheme.shapes.small,
                onOpen?.let { open -> { open(DetailMetric.Distance) } },
            )
            // After the click, which it would clear: the line is read once, in words.
            .clearAndSetSemantics { contentDescription = spoken },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        HeaderDetail(
            stringResource(R.string.today_on_foot, distance.text),
            Modifier.weight(1f, fill = false),
        )
        TrendChevron(size = 16.dp, tint = SaltboardTheme.topics.hero.secondaryContent)
    }
}

/** At least [MIN_TARGET] high to a finger, but as high as its content to the layout around it. */
private fun Modifier.overlappingTarget(): Modifier = layout { measurable, constraints ->
    val height = measurable.minIntrinsicHeight(constraints.maxWidth)
    val tall = constraints.constrainHeight(maxOf(height, MIN_TARGET.roundToPx()))
    val target = measurable.measure(constraints.copy(minHeight = tall))
    layout(target.width, height) { target.place(0, (height - target.height) / 2) }
}

/** The number, the line about the goal and the bar. */
@Composable
private fun StepsCount(
    steps: StepsModel,
    missing: MissingReason,
    syncing: Boolean,
    motion: HeroMotion,
    modifier: Modifier,
) {
    val tone = SaltboardTheme.topics.hero
    // The count-up plays once per hint replaced, not again when the card scrolls back into view.
    var counted by rememberSaveable(motion.countUp) { mutableStateOf(false) }
    val count = remember(motion.countUp) { motion.countUp && !counted }
    LaunchedEffect(motion.countUp) { if (motion.countUp) counted = true }
    val shown = rememberCountUp(steps.count, count)
    val goal = steps.goal?.takeIf { it > 0 }
    Column(modifier) {
        AutoSizeNumber(
            shown?.let { Format.integer(it) } ?: stringResource(R.string.today_value_missing),
            style = MaterialTheme.typography.displayLarge.metricNumber().copy(color = tone.content),
            minFontSize = 24.sp,
        )
        GoalLine(steps, missing, syncing)
        if (goal != null) {
            val fill = rememberFill((shown ?: 0).toFloat() / goal, motion.fill)
            GoalBar(
                progress = { fill.value },
                color = tone.content,
                trackColor = lerp(tone.container, tone.content, TRACK_STRENGTH),
                modifier = Modifier.padding(vertical = SaltboardSpacing.xs),
            )
        }
    }
}

/** "of 8,000", or what matters more at the moment; nothing without a goal. */
@Composable
private fun GoalLine(steps: StepsModel, missing: MissingReason, syncing: Boolean) {
    val goal = steps.goal?.takeIf { it > 0 }
    val line = when {
        steps.count == null -> reasonText(missing)
        syncing -> stringResource(R.string.today_steps_syncing)
        goal == null -> return
        steps.goalMet -> stringResource(R.string.today_goal_met, Format.integer(goal))
        else -> stringResource(R.string.today_of_goal, Format.integer(goal))
    }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(SaltboardSpacing.xxs),
    ) {
        if (steps.goalMet && !syncing) {
            Icon(Icons.Rounded.Check, contentDescription = null, Modifier.size(20.dp))
        }
        WholeWordsText(line, MaterialTheme.typography.bodyLarge.tabularNumbers())
    }
}

/**
 * The bar's progress: with [play] it fills once from empty to the first [target]; later changes, and
 * a card that scrolls back into view, are shown at once.
 */
@Composable
private fun rememberFill(target: Float, play: Boolean): Animatable<Float, AnimationVector1D> {
    var played by rememberSaveable { mutableStateOf(false) }
    val fill = remember { Animatable(if (play && !played) 0f else target) }
    val spec = MaterialTheme.motionScheme.slowSpatialSpec<Float>()
    LaunchedEffect(target) {
        if (play && !played) {
            played = true
            fill.animateTo(target, spec)
        } else {
            fill.snapTo(target)
        }
    }
    return fill
}

/** "Steps, 4,026 of 8,000". */
@Composable
private fun spokenSteps(steps: StepsModel, missing: MissingReason, syncing: Boolean): String {
    val goal = steps.goal?.takeIf { it > 0 }?.let { Format.integer(it) }
    val count = steps.count?.let { Format.integer(it) }
    return spokenParts(
        stringResource(R.string.today_steps_title),
        when {
            count == null -> spokenReasonText(missing)
            goal == null -> count
            else -> stringResource(R.string.today_a11y_of_goal, count, goal)
        },
        goal?.takeIf { steps.goalMet }?.let { stringResource(R.string.today_goal_met, it) },
        stringResource(R.string.today_steps_syncing).takeIf { syncing },
    )
}

/** The steps card while its parts load, in its size and colour. */
@Composable
internal fun StepsSkeleton(modifier: Modifier = Modifier) {
    CardSkeleton(
        label = loadingText(stringResource(R.string.today_steps_title)),
        tone = SaltboardTheme.topics.hero,
        modifier = modifier,
        shape = MaterialTheme.shapes.extraLarge,
        lines = 3,
    ) {
        StepsCard(StepsModel(count = 8_000, goal = 10_000, distanceMeters = 6_000.0), onOpen = null)
    }
}

/** The scene's window of [StepsSceneSize]: straight sides under a round top, in the style of [corners]. */
internal fun stepsSceneWindow(corners: SaltboardCorners): Shape = (StepsSceneSize.width / 2).let {
    corners.shape(topStart = it, topEnd = it, bottomEnd = 0.dp, bottomStart = 0.dp)
}

/** The size of the scene beside the steps. */
internal val StepsSceneSize = DpSize(112.dp, 120.dp)

/** The smallest height of a tap target. */
private val MIN_TARGET = 48.dp

/** How far the empty part of the bar goes from the card's colour to its text colour. */
private const val TRACK_STRENGTH = 0.24f
