// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.ui.session

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.saltboard.R
import io.github.saltboard.core.metric.ActivityGroup
import io.github.saltboard.core.ui.CompactLayout
import io.github.saltboard.core.ui.components.AutoSizeNumber
import io.github.saltboard.core.ui.components.SportBadge
import io.github.saltboard.core.ui.components.WholeWordsText
import io.github.saltboard.core.ui.components.numberWithUnit
import io.github.saltboard.core.ui.currentFontScale
import io.github.saltboard.core.ui.spokenList
import io.github.saltboard.core.ui.theme.CardTone
import io.github.saltboard.core.ui.theme.SaltboardSizes
import io.github.saltboard.core.ui.theme.SaltboardSpacing
import io.github.saltboard.core.ui.theme.SaltboardTheme
import io.github.saltboard.core.ui.theme.metricNumber
import io.github.saltboard.core.ui.windowWidthDp

/**
 * One number of the strong card.
 *
 * @property label null where the unit says it all ("17 waves").
 * @property spoken the number with its label, in words.
 * @property note a line under it: the part that a maximum comes from. Empty keeps the line, so the
 *   card stays as tall while a part without one is shown; null has none.
 * @property onInfo opens what there is to know about the number; the label then has an ⓘ.
 */
class HeroValue(
    val label: String?,
    val number: String,
    val unit: String,
    val spoken: String,
    val note: String? = null,
    val onInfo: (() -> Unit)? = null,
)

/**
 * What the numbers of the strong card belong to: its first line beside the badge.
 *
 * @property detail a second line, or null.
 * @property spoken read when the choice changes ("Lap 3 of 9, fastest. Stats show this lap only.").
 */
class HeroScope(val title: String, val detail: String?, val spoken: String)

/**
 * The strong card at the top of an activity and of joined sessions, in the sport's colour
 * (`SaltboardTopicColors.heroOf`): the badge and the [scope], the first of [values] large, then the
 * others two in a row, or one with very large text. The places stay the same for the whole and for
 * a part of it with as many values, so a choice moves nothing. TalkBack stops on it once; where
 * numbers open an explanation it stops on the scope and on each number.
 *
 * @param joined draws the double badge of joined sessions.
 */
@Composable
fun SessionHero(
    typeKey: String,
    scope: HeroScope,
    values: List<HeroValue>,
    modifier: Modifier = Modifier,
    joined: Boolean = false,
) {
    val tone = SaltboardTheme.topics.heroOf(ActivityGroup.fromTypeKey(typeKey))
    val single = values.none { it.onInfo != null }
    val spoken = spokenList(listOf(scope.spoken) + values.map { it.spoken })
    val onePerLine = CompactLayout.oneItemPerLine(windowWidthDp(), currentFontScale())
    val columns = if (onePerLine) 1 else 2
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .then(if (single) Modifier.announced(spoken) else Modifier),
        shape = MaterialTheme.shapes.extraLarge,
        color = tone.container,
        contentColor = tone.content,
        border = SaltboardTheme.cardBorder,
    ) {
        Column(
            Modifier.padding(SaltboardSpacing.m),
            verticalArrangement = Arrangement.spacedBy(SaltboardSpacing.s),
        ) {
            ScopeHeader(
                typeKey,
                scope,
                tone,
                joined,
                onePerLine,
                if (single) Modifier else Modifier.announced(scope.spoken),
            )
            values.firstOrNull()?.let {
                ValueCell(
                    it,
                    tone,
                    MaterialTheme.typography.displayLarge.metricNumber(),
                    MaterialTheme.typography.titleMedium,
                )
            }
            values.drop(1).chunked(columns).forEach { row ->
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(SaltboardSpacing.s),
                ) {
                    row.forEach {
                        ValueCell(
                            it,
                            tone,
                            MaterialTheme.typography.headlineMedium.metricNumber(),
                            MaterialTheme.typography.bodyMedium,
                            Modifier.weight(1f),
                        )
                    }
                    repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
    }
}

/** Read as [text], and again when a choice changes it. */
private fun Modifier.announced(text: String): Modifier = clearAndSetSemantics {
    liveRegion = LiveRegionMode.Polite
    contentDescription = text
}

@Composable
private fun ScopeHeader(
    typeKey: String,
    scope: HeroScope,
    tone: CardTone,
    joined: Boolean,
    onePerLine: Boolean,
    modifier: Modifier,
) {
    val texts = @Composable { textModifier: Modifier ->
        Column(textModifier) {
            WholeWordsText(scope.title, MaterialTheme.typography.titleMedium)
            scope.detail?.let {
                WholeWordsText(
                    it,
                    MaterialTheme.typography.bodyMedium,
                    color = tone.secondaryContent,
                )
            }
        }
    }
    if (onePerLine) {
        Column(modifier, verticalArrangement = Arrangement.spacedBy(SaltboardSpacing.xs)) {
            SportBadge(typeKey, joined, hero = true)
            texts(Modifier)
        }
        return
    }
    Row(
        modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(SaltboardSpacing.s),
    ) {
        SportBadge(typeKey, joined, hero = true)
        texts(Modifier.weight(1f))
    }
}

@Composable
private fun ValueCell(
    value: HeroValue,
    tone: CardTone,
    numberStyle: TextStyle,
    unitStyle: TextStyle,
    modifier: Modifier = Modifier,
) {
    val tap = value.onInfo?.let {
        Modifier
            .heightIn(min = SaltboardSizes.minTouchTarget)
            .clip(MaterialTheme.shapes.small)
            .clickable(
                onClickLabel = stringResource(R.string.act_stat_info_action),
                role = Role.Button,
                onClick = it,
            )
    }
    Column(
        modifier
            .then(tap ?: Modifier)
            // After the click, which it would clear.
            .clearAndSetSemantics { contentDescription = value.spoken },
    ) {
        value.label?.let { label ->
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(SaltboardSpacing.xxs),
            ) {
                WholeWordsText(
                    label,
                    MaterialTheme.typography.bodyMedium,
                    Modifier.weight(1f, fill = false),
                    color = tone.secondaryContent,
                )
                if (value.onInfo != null) {
                    Icon(
                        Icons.Outlined.Info,
                        contentDescription = null,
                        tint = tone.secondaryContent,
                        modifier = Modifier.size(INFO_SIZE),
                    )
                }
            }
        }
        AutoSizeNumber(
            numberWithUnit(
                value.number,
                value.unit.replace(' ', '\u00A0'),
                numberStyle,
                unitStyle = unitStyle,
                unitColor = tone.content,
            ),
            style = numberStyle.copy(color = tone.content),
            minFontSize = 16.sp,
        )
        value.note?.let {
            Text(
                it,
                style = MaterialTheme.typography.bodyMedium,
                color = tone.secondaryContent,
            )
        }
    }
}

private val INFO_SIZE = 16.dp
