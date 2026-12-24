// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.joined

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.unit.sp
import io.github.saltboard.R
import io.github.saltboard.core.metric.ActivityGroup
import io.github.saltboard.core.ui.CompactLayout
import io.github.saltboard.core.ui.Format
import io.github.saltboard.core.ui.components.AutoSizeNumber
import io.github.saltboard.core.ui.components.numberWithUnit
import io.github.saltboard.core.ui.currentFontScale
import io.github.saltboard.core.ui.session.SessionMetricKind
import io.github.saltboard.core.ui.session.metricUnit
import io.github.saltboard.core.ui.session.partName
import io.github.saltboard.core.ui.theme.CardTone
import io.github.saltboard.core.ui.theme.SaltboardSpacing
import io.github.saltboard.core.ui.theme.SaltboardTheme
import io.github.saltboard.core.ui.theme.Topic
import io.github.saltboard.core.ui.theme.metricNumber
import io.github.saltboard.core.ui.windowWidthDp

/**
 * The numbers of the whole, or of the part at [selected], on the sport's colour: the large one,
 * then up to four more, a maximum of the whole with the part it comes from. TalkBack stops on it
 * once. The places stay the same for the whole and for each part, so switching moves nothing.
 */
@Composable
internal fun JoinedHero(ui: JoinedUi, selected: Int?, modifier: Modifier = Modifier) {
    val values = ui.values(selected)
    val tone = SaltboardTheme.topics.of(topicOf(ui.typeKey)).block
    val scope = selected?.let { partName(it) } ?: stringResource(R.string.joined_whole)
    val spoken = (listOf(scope) + values.map { spoken(it, ui.hasWaves) }).joinToString(", ")
    val width = CompactLayout.effectiveWidthDp(windowWidthDp(), currentFontScale())
    val columns = if (width < CompactLayout.SIDE_BY_SIDE_FROM_DP) 1 else 2
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .clearAndSetSemantics { contentDescription = spoken },
        shape = MaterialTheme.shapes.extraLarge,
        color = tone.container,
        contentColor = tone.content,
    ) {
        Column(
            Modifier.padding(SaltboardSpacing.m),
            verticalArrangement = Arrangement.spacedBy(SaltboardSpacing.s),
        ) {
            values.firstOrNull()?.let { LargeValue(it, tone) }
            // Every maximum keeps the line that names its part, also while a part is shown.
            values.drop(1).withIndex().chunked(columns).forEach { row ->
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(SaltboardSpacing.s),
                ) {
                    row.forEach { (i, value) ->
                        val named = ui.whole.getOrNull(i + 1)?.part != null
                        SmallValue(value, ui.hasWaves, named, tone, Modifier.weight(1f))
                    }
                    repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
    }
}

/** The sport's topic: its colour is the hero's. */
private fun topicOf(typeKey: String): Topic = when (ActivityGroup.fromTypeKey(typeKey)) {
    ActivityGroup.WaterSports, ActivityGroup.Swim -> Topic.Water
    else -> Topic.Activity
}

/** The first number; "17 waves" says itself what it is, a distance or time has its label. */
@Composable
private fun LargeValue(value: JoinedValue, tone: CardTone) {
    val unit = metricUnit(value.metric)
    Column {
        if (value.metric.kind != SessionMetricKind.Waves) {
            Text(
                stringResource(joinedLabel(value.metric.kind, waves = false)),
                style = MaterialTheme.typography.titleSmall,
                color = tone.secondaryContent,
            )
        }
        val style = MaterialTheme.typography.displayLarge.metricNumber()
        AutoSizeNumber(
            numberWithUnit(
                value.metric.number,
                unit,
                style,
                unitStyle = MaterialTheme.typography.titleMedium,
                unitColor = tone.content,
            ),
            style = style.copy(color = tone.content),
        )
    }
}

@Composable
private fun SmallValue(
    value: JoinedValue,
    waves: Boolean,
    named: Boolean,
    tone: CardTone,
    modifier: Modifier,
) {
    Column(modifier) {
        Text(
            stringResource(joinedLabel(value.metric.kind, waves)),
            style = MaterialTheme.typography.bodyMedium,
            color = tone.secondaryContent,
        )
        val style = MaterialTheme.typography.headlineMedium.metricNumber()
        AutoSizeNumber(
            numberWithUnit(
                value.metric.number,
                metricUnit(value.metric),
                style,
                unitStyle = MaterialTheme.typography.bodyMedium,
                unitColor = tone.content,
            ),
            style = style.copy(color = tone.content),
            minFontSize = 16.sp,
        )
        if (named) {
            Text(
                value.part?.let { inPart(it) }.orEmpty(),
                style = MaterialTheme.typography.bodyMedium,
                color = tone.secondaryContent,
            )
        }
    }
}

@Composable
private fun inPart(index: Int): String =
    stringResource(R.string.joined_in_part, Format.integer(index + 1))

/** "Fastest wave 22.4 kilometers per hour in part 2"; "17 waves" needs no label before it. */
@Composable
private fun spoken(value: JoinedValue, waves: Boolean): String = listOfNotNull(
    stringResource(joinedLabel(value.metric.kind, waves))
        .takeUnless { value.known && value.metric.kind == SessionMetricKind.Waves },
    spokenValue(value),
    value.part?.let { inPart(it) },
).joinToString(" ")
