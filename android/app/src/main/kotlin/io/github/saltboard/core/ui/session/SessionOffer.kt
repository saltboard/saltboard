// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.ui.session

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Link
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.saltboard.R
import io.github.saltboard.core.metric.ActivityGroup
import io.github.saltboard.core.ui.Bidi
import io.github.saltboard.core.ui.CompactLayout
import io.github.saltboard.core.ui.Format
import io.github.saltboard.core.ui.activityTypeLabel
import io.github.saltboard.core.ui.components.saltboardButtonShapes
import io.github.saltboard.core.ui.currentFontScale
import io.github.saltboard.core.ui.spokenMinuteCount
import io.github.saltboard.core.ui.startCased
import io.github.saltboard.core.ui.theme.SaltboardSpacing
import io.github.saltboard.core.ui.theme.SaltboardTheme
import io.github.saltboard.core.ui.unitGap
import io.github.saltboard.core.ui.windowWidthDp
import kotlin.math.ceil

/**
 * The quiet offer to join sessions of one outing (docs/ux-activity-extras.md 3.6): "2 wakesurf
 * sessions, 30 min apart" with "Keep separate" and "Join". The text and each button are a TalkBack
 * stop of their own. Below an effective width of 340 dp the buttons take full-width lines.
 *
 * @param count how many sessions "Join" makes one.
 * @param breakSeconds the break between two sessions; null for more, whose breaks differ.
 */
@Composable
fun SessionOffer(
    typeKey: String,
    count: Int,
    breakSeconds: Double?,
    onJoin: () -> Unit,
    onKeepApart: () -> Unit,
    modifier: Modifier = Modifier,
) = Surface(
    modifier = modifier.fillMaxWidth(),
    shape = MaterialTheme.shapes.large,
    color = MaterialTheme.colorScheme.surfaceContainerHigh,
    border = SaltboardTheme.cardBorder,
) {
    OfferContent(
        offerText(typeKey, count, breakSeconds, spoken = false),
        offerText(typeKey, count, breakSeconds, spoken = true),
        onJoin,
        onKeepApart,
        Modifier.padding(horizontal = SaltboardSpacing.m, vertical = SaltboardSpacing.xs),
    )
}

/**
 * [SessionOffer] between two rows of a list, on the page itself: a dotted line in the sport's
 * colour runs from the badge of the row above to that of the row below and ties the two together.
 * The caller leaves no gap between the three.
 *
 * @param lineStart from the start of a row to the middle of its badge.
 */
@Composable
fun ConnectedSessionOffer(
    typeKey: String,
    count: Int,
    breakSeconds: Double?,
    onJoin: () -> Unit,
    onKeepApart: () -> Unit,
    lineStart: Dp,
    modifier: Modifier = Modifier,
) {
    val color = SaltboardTheme.colors.forActivity(ActivityGroup.fromTypeKey(typeKey))
    val large = CompactLayout.oneItemPerLine(windowWidthDp(), currentFontScale())
    // Under the names of the rows; with very large text only clear of the line.
    val textStart = lineStart + if (large) SaltboardSpacing.m else TEXT_AFTER_LINE
    Box(modifier.fillMaxWidth()) {
        Box(Modifier.matchParentSize().padding(start = lineStart - DOT_SIZE / 2)) {
            Canvas(Modifier.width(DOT_SIZE).fillMaxHeight()) {
                val dot = size.width
                drawLine(
                    color,
                    start = Offset(dot / 2, dot),
                    end = Offset(dot / 2, size.height - dot),
                    strokeWidth = dot,
                    cap = StrokeCap.Round,
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(0f, 2 * dot)),
                )
            }
        }
        OfferContent(
            offerText(typeKey, count, breakSeconds, spoken = false),
            offerText(typeKey, count, breakSeconds, spoken = true),
            onJoin,
            onKeepApart,
            Modifier
                .padding(start = textStart)
                .padding(vertical = SaltboardSpacing.xs),
        )
    }
}

/** From the line to the start of the rows' text: half a badge and the gap after it. */
private val TEXT_AFTER_LINE = 32.dp

/** The dots of the line; twice as far from middle to middle. */
private val DOT_SIZE = 4.dp

/** The [text] of an offer, read as [spoken], over its two buttons. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun OfferContent(
    text: String,
    spoken: String,
    onJoin: () -> Unit,
    onKeepApart: () -> Unit,
    modifier: Modifier,
) {
    val stacked = CompactLayout.tileForm(windowWidthDp(), currentFontScale()).ownRow
    Column(modifier, verticalArrangement = Arrangement.spacedBy(SaltboardSpacing.xxs)) {
        Text(
            text,
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier
                .padding(top = SaltboardSpacing.xxs)
                .clearAndSetSemantics { contentDescription = spoken },
        )
        val keepApart = @Composable { width: Modifier ->
            TextButton(
                onClick = onKeepApart,
                shapes = saltboardButtonShapes(),
                modifier = width,
            ) {
                Text(stringResource(R.string.sessions_keep_apart))
            }
        }
        val join = @Composable { width: Modifier ->
            FilledTonalButton(
                onClick = onJoin,
                shapes = saltboardButtonShapes(),
                modifier = width,
            ) {
                Icon(
                    Icons.Filled.Link,
                    contentDescription = null,
                    modifier = Modifier.size(ButtonDefaults.IconSize),
                )
                Text(
                    stringResource(R.string.sessions_join),
                    modifier = Modifier.padding(start = ButtonDefaults.IconSpacing),
                )
            }
        }
        if (stacked) {
            keepApart(Modifier.fillMaxWidth())
            join(Modifier.fillMaxWidth())
        } else {
            FlowRow(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(SaltboardSpacing.xs, Alignment.End),
            ) {
                keepApart(Modifier)
                join(Modifier)
            }
        }
    }
}

/** "2 wakesurf sessions, 30 min apart", or "3 wakesurf sessions in a row". */
@Composable
private fun offerText(
    typeKey: String,
    count: Int,
    breakSeconds: Double?,
    spoken: Boolean,
): String {
    val sport = insideSentence(activityTypeLabel(typeKey))
    val number = Format.integer(count)
    val text = if (breakSeconds == null) {
        pluralStringResource(R.plurals.sessions_offer_in_a_row, count, sport, number)
    } else {
        val minutes = Format.integer(breakMinutes(breakSeconds))
        val pause = if (spoken) {
            spokenMinuteCount(minutes)
        } else {
            Format.minutesSymbol().let { Bidi.inSentence(minutes + unitGap(it) + it) }
        }
        pluralStringResource(R.plurals.sessions_offer_apart, count, sport, number, pause)
    }
    return startCased(text)
}

/** A break in whole minutes; a shorter one counts as one. */
internal fun breakMinutes(seconds: Double): Int = ceil(seconds / SECONDS_PER_MINUTE).toInt()
    .coerceAtLeast(1)

private const val SECONDS_PER_MINUTE = 60

/** A [label] as a word inside a sentence: "Wakesurf" → "wakesurf", "Today" → "today"; "HIIT" stays. */
internal fun insideSentence(label: String): String {
    val word = label.getOrNull(1)?.isLowerCase() == true
    return if (word) label.replaceFirstChar { it.lowercase(Format.locale()) } else label
}
