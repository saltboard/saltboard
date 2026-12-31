// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.arrange

import androidx.annotation.StringRes
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.DragHandle
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.unit.dp
import io.github.saltboard.R
import io.github.saltboard.core.metric.ActivityGroup
import io.github.saltboard.core.ui.CompactLayout
import io.github.saltboard.core.ui.Format
import io.github.saltboard.core.ui.art.MetricGlyph
import io.github.saltboard.core.ui.components.ActivityGlyph
import io.github.saltboard.core.ui.components.SaltboardCard
import io.github.saltboard.core.ui.components.SaltboardMenuItem
import io.github.saltboard.core.ui.components.SaltboardOverflowMenu
import io.github.saltboard.core.ui.components.TopicBadge
import io.github.saltboard.core.ui.components.TopicBadgeLargeSize
import io.github.saltboard.core.ui.components.WholeWordsText
import io.github.saltboard.core.ui.components.quietRowDetailStyle
import io.github.saltboard.core.ui.components.saltboardIconButtonShapes
import io.github.saltboard.core.ui.currentFontScale
import io.github.saltboard.core.ui.haptics.switching
import io.github.saltboard.core.ui.spokenLabel
import io.github.saltboard.core.ui.spokenParts
import io.github.saltboard.core.ui.theme.SaltboardSpacing
import io.github.saltboard.core.ui.theme.SaltboardTheme
import io.github.saltboard.core.ui.theme.Topic
import io.github.saltboard.core.ui.windowWidthDp
import io.github.saltboard.data.model.TodayCard

/** A card in the list: its name and badge are the ones it has on Today. */
internal class CardLabel(@StringRes val name: Int, val topic: Topic, val glyph: MetricGlyph)

internal val TodayCard.label: CardLabel
    get() = when (this) {
        TodayCard.BodyBattery ->
            CardLabel(R.string.today_body_battery_title, Topic.Energy, MetricGlyph.BodyBattery)

        TodayCard.Intensity ->
            CardLabel(R.string.today_intensity_title, Topic.Fitness, MetricGlyph.Intensity)

        TodayCard.Calories ->
            CardLabel(R.string.today_calories, Topic.Activity, MetricGlyph.Calories)

        TodayCard.Sleep -> CardLabel(R.string.today_sleep_title, Topic.Sleep, MetricGlyph.Sleep)

        TodayCard.Vitals -> CardLabel(R.string.arrange_vitals, Topic.Heart, MetricGlyph.Hrv)

        TodayCard.HeartRate ->
            CardLabel(R.string.today_hr_title, Topic.Heart, MetricGlyph.HeartRate)

        TodayCard.ChangeAndStress ->
            CardLabel(R.string.today_bb_stress_title, Topic.Energy, MetricGlyph.Stress)

        TodayCard.Spo2 -> CardLabel(R.string.metric_title_spo2, Topic.Heart, MetricGlyph.Spo2)

        TodayCard.NewVo2Max ->
            CardLabel(R.string.today_vo2_new, Topic.Fitness, MetricGlyph.Vo2Max)
    }

/** The place of a row among all [count] movable ones, from 1. */
@Immutable
internal data class RowPlace(val position: Int, val count: Int) {
    val isFirst: Boolean get() = position == 1
    val isLast: Boolean get() = position == count
}

/**
 * The name of the card for TalkBack: the row of the three vitals by the names of its tiles, as its
 * own name shortens them.
 */
@Composable
private fun TodayCard.spokenName(): String = if (this == TodayCard.Vitals) {
    spokenParts(
        stringResource(R.string.today_vitals_rhr),
        stringResource(R.string.today_vitals_hrv),
        stringResource(R.string.today_vitals_stress),
    )
} else {
    spokenLabel(label.name)
}

/** "Sleep, 3 of 9": how TalkBack names a row. */
@Composable
internal fun spokenPlace(card: TodayCard, place: RowPlace): String = stringResource(
    R.string.arrange_position,
    card.spokenName(),
    Format.integer(place.position),
    Format.integer(place.count),
)

/**
 * A movable card: badge, name, the switch that shows it on Today, and the handle. The whole row but
 * the handle is the switch. The handle is a button as well: its menu moves the row for a keyboard,
 * Switch Access and anybody who does not drag; TalkBack has the same two as actions of the row.
 *
 * @param note why the card is not on Today although it is on; null for most.
 * @param lifted a finger holds the row: it stands out by its colour.
 * @param onStep moves the row by one place, up (-1) or down (1).
 * @param rowDrag lifts the row after a long press; [handleDrag] at once.
 */
@Composable
internal fun ArrangeRow(
    card: TodayCard,
    place: RowPlace,
    shown: Boolean,
    note: String?,
    lifted: Boolean,
    onShow: (Boolean) -> Unit,
    onStep: (Int) -> Unit,
    modifier: Modifier = Modifier,
    rowDrag: Modifier = Modifier,
    handleDrag: Modifier = Modifier,
) {
    val name = stringResource(card.label.name)
    val spoken = spokenParts(spokenPlace(card, place), note)
    val moves = stepsFrom(place, onStep)
    val neutral = SaltboardTheme.topics.neutral
    val container by animateColorAsState(
        if (lifted) MaterialTheme.colorScheme.surfaceContainerHighest else neutral.container,
        MaterialTheme.motionScheme.fastEffectsSpec(),
        label = "lifted",
    )
    SaltboardCard(modifier, neutral.copy(container = container)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            CardLine(
                name = name,
                note = note,
                nameColor = if (shown) neutral.content else neutral.secondaryContent,
                badge = {
                    TopicBadge(card.label.topic, card.label.glyph, size = TopicBadgeLargeSize)
                },
                modifier = Modifier
                    .weight(1f)
                    .toggleable(
                        value = shown,
                        role = Role.Switch,
                        onValueChange = switching(onShow),
                    )
                    // Inside the switch, so letting go of the lifted row does not turn it over.
                    .then(rowDrag)
                    // After the switch, which it would clear: the row is read once, in words.
                    .clearAndSetSemantics {
                        contentDescription = spoken
                        customActions = moves.map { move ->
                            CustomAccessibilityAction(move.label) {
                                move.onClick()
                                true
                            }
                        }
                    },
                end = { Switch(checked = shown, onCheckedChange = null) },
            )
            Handle(card.spokenName(), moves, handleDrag)
        }
    }
}

/** "Move up" and "Move down", as far as [place] has room. */
@Composable
private fun stepsFrom(place: RowPlace, onStep: (Int) -> Unit): List<SaltboardMenuItem> {
    val up = stringResource(R.string.arrange_move_up)
    val down = stringResource(R.string.arrange_move_down)
    return listOfNotNull(
        SaltboardMenuItem(up, Icons.Filled.ArrowUpward) { onStep(-1) }.takeUnless { place.isFirst },
        SaltboardMenuItem(down, Icons.Filled.ArrowDownward) { onStep(1) }
            .takeUnless { place.isLast },
    )
}

/** The place to drag, by [modifier], and the button that opens the menu with [moves]. */
@Composable
private fun Handle(name: String, moves: List<SaltboardMenuItem>, modifier: Modifier) {
    var open by remember { mutableStateOf(false) }
    Box(modifier.padding(end = SaltboardSpacing.xxs)) {
        IconButton(onClick = { open = true }, shapes = saltboardIconButtonShapes()) {
            Icon(
                Icons.Filled.DragHandle,
                contentDescription = stringResource(R.string.arrange_move, name),
            )
        }
        SaltboardOverflowMenu(open, onDismissRequest = { open = false }, items = moves)
    }
}

/** A card that always stands on top of Today: no switch and no handle, and the reason in words. */
@Composable
internal fun FixedRow(name: String, badge: @Composable () -> Unit) {
    val note = stringResource(R.string.arrange_always_on_top)
    val spoken = spokenParts(name, note)
    SaltboardCard {
        CardLine(
            name = name,
            note = note,
            nameColor = SaltboardTheme.topics.neutral.content,
            badge = badge,
            modifier = Modifier
                .fillMaxWidth()
                .clearAndSetSemantics { contentDescription = spoken },
        )
    }
}

@Composable
internal fun StepsBadge() =
    TopicBadge(Topic.Activity, MetricGlyph.Steps, size = TopicBadgeLargeSize)

@Composable
internal fun ActivityBadge() = ActivityGlyph(ActivityGroup.WaterSports, size = TopicBadgeLargeSize)

/**
 * Badge, name over its [note], and what stands at the [end]. In a window that is narrow for its
 * text the name has the whole width under the badge.
 */
@Composable
private fun CardLine(
    name: String,
    note: String?,
    nameColor: Color,
    badge: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    end: @Composable () -> Unit = {},
) {
    val narrow = CompactLayout.tileForm(windowWidthDp(), currentFontScale()).ownRow
    val texts = @Composable {
        WholeWordsText(name, MaterialTheme.typography.titleSmall, color = nameColor)
        if (note != null) {
            WholeWordsText(
                note,
                quietRowDetailStyle(),
                color = SaltboardTheme.topics.neutral.secondaryContent,
            )
        }
    }
    Column(
        modifier
            .heightIn(min = 64.dp)
            .padding(
                start = SaltboardSpacing.s,
                top = SaltboardSpacing.xs,
                bottom = SaltboardSpacing.xs,
                end = SaltboardSpacing.xs,
            ),
        verticalArrangement = Arrangement.spacedBy(
            SaltboardSpacing.xxs,
            Alignment.CenterVertically,
        ),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(SaltboardSpacing.s),
        ) {
            badge()
            if (narrow) Spacer(Modifier.weight(1f)) else Column(Modifier.weight(1f)) { texts() }
            end()
        }
        if (narrow) texts()
    }
}
