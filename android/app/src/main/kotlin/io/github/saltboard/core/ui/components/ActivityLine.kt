// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.Measurable
import androidx.compose.ui.layout.MeasurePolicy
import androidx.compose.ui.layout.MeasureResult
import androidx.compose.ui.layout.MeasureScope
import androidx.compose.ui.layout.Placeable
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.sp
import io.github.saltboard.core.ui.Bidi
import io.github.saltboard.core.ui.CompactLayout
import io.github.saltboard.core.ui.DateSkeleton
import io.github.saltboard.core.ui.Format
import io.github.saltboard.core.ui.RowMetric
import io.github.saltboard.core.ui.currentFontScale
import io.github.saltboard.core.ui.theme.SaltboardSpacing
import io.github.saltboard.core.ui.theme.metricNumber
import io.github.saltboard.core.ui.theme.tabularNumbers
import io.github.saltboard.core.ui.unbroken
import io.github.saltboard.core.ui.windowWidthDp
import java.time.LocalDateTime
import kotlin.math.roundToLong

/**
 * An activity as one line of a card or list, the same on Today and in the activity list: its
 * [glyph], the [title] over the [facts] (start, duration, distance), and the [key] value of its
 * sport with the value's name at the end. Built from the width that text really has: with large
 * text the value goes under the facts where it does not fit beside them, with very large text every
 * item has the whole width: the glyph, the title, each line of the facts, the value and its name.
 *
 * @param facts one line of text each.
 * @param quiet the card's quieter text colour, for the facts and units.
 * @param caption a line over the title.
 */
@Composable
internal fun ActivityLine(
    title: String,
    facts: List<String>,
    key: RowMetric?,
    quiet: Color,
    modifier: Modifier = Modifier,
    caption: String? = null,
    glyph: @Composable () -> Unit,
) {
    val onePerLine = CompactLayout.oneItemPerLine(windowWidthDp(), currentFontScale())
    GlyphAndText(onePerLine, modifier, glyph) {
        Layout(
            content = {
                Column {
                    if (caption != null) FactLine(caption, quiet)
                    WholeWordsText(title, MaterialTheme.typography.titleMedium, words = title)
                }
                Column { facts.forEach { FactLine(it, quiet) } }
                if (key != null) {
                    KeyNumber(key, quiet)
                    // On two lines it ends where its number does.
                    FactLine(stringResource(key.label), quiet, TextAlign.End)
                }
            },
            measurePolicy = ActivityTextPolicy(onePerLine),
        )
    }
}

/**
 * The texts of an activity: its title, its facts and, where it has one, the number of its key value
 * and that number's name. The value stands at the end beside title and facts; a title too long for
 * that goes over both, so the card stays low on a narrow phone. The facts go first: the name of the
 * value takes a second line before one of them does. Only where large text leaves the facts no room
 * for a date, or for a duration and a little more, does the value go under them, and always with
 * [onePerLine].
 */
private data class ActivityTextPolicy(private val onePerLine: Boolean) : MeasurePolicy {
    override fun MeasureScope.measure(
        measurables: List<Measurable>,
        constraints: Constraints,
    ): MeasureResult {
        val gap = SaltboardSpacing.xs.roundToPx()
        val title = measurables[0]
        val facts = measurables[1]
        val value = measurables.drop(2)
        // The name of the value may wrap between its words, its number stays whole.
        val number = value.firstOrNull()?.maxIntrinsicWidth(Constraints.Infinity) ?: 0
        val word = value.lastOrNull()?.minIntrinsicWidth(Constraints.Infinity) ?: 0
        val name = value.lastOrNull()?.maxIntrinsicWidth(Constraints.Infinity) ?: 0
        val factsWidth = facts.maxIntrinsicWidth(Constraints.Infinity)
        val titleWidth = title.maxIntrinsicWidth(Constraints.Infinity)
        // A parent that asks for the height without a width gets everything on whole lines.
        val width = if (constraints.hasBoundedWidth) {
            constraints.maxWidth
        } else {
            maxOf(titleWidth, factsWidth) + gap + maxOf(number, name)
        }
        val needed = maxOf(
            facts.minIntrinsicWidth(Constraints.Infinity),
            minOf(factsWidth, (FactsTextSize.toPx() * FACTS_CHARACTERS).toInt()),
        )
        val narrowest = maxOf(number, word)
        val valueWidth = (width - gap - factsWidth).coerceIn(narrowest, maxOf(narrowest, name))
        val rest = if (value.isEmpty()) width else width - gap - valueWidth
        val beside = value.isEmpty() || (!onePerLine && needed <= rest)
        val over = beside && titleWidth > rest
        val first = title.measure(Constraints(maxWidth = if (over || !beside) width else rest))
        val second = facts.measure(Constraints(maxWidth = if (beside) rest else width))
        val shown = value.map {
            it.measure(Constraints(maxWidth = if (beside) valueWidth else width))
        }
        return if (beside) {
            placeBeside(width, first, second, shown, over)
        } else {
            placeBelow(width, listOf(first, second), shown, gap)
        }
    }

    /**
     * [value] at the end, in the middle of title and facts, or of the facts under a title [over].
     */
    private fun MeasureScope.placeBeside(
        width: Int,
        title: Placeable,
        facts: Placeable,
        value: List<Placeable>,
        over: Boolean,
    ): MeasureResult {
        val above = if (over) title.height else 0
        val texts = title.height + facts.height - above
        val valueHeight = value.sumOf { it.height }
        val row = maxOf(texts, valueHeight)
        return layout(width, above + row) {
            val top = if (over) 0 else (row - texts) / 2
            title.placeRelative(0, top)
            facts.placeRelative(0, top + title.height)
            var y = above + (row - valueHeight) / 2
            value.forEach {
                it.placeRelative(width - it.width, y)
                y += it.height
            }
        }
    }

    private fun MeasureScope.placeBelow(
        width: Int,
        texts: List<Placeable>,
        value: List<Placeable>,
        gap: Int,
    ): MeasureResult {
        val top = texts.sumOf { it.height } + gap
        return layout(width, top + value.sumOf { it.height }) {
            var y = 0
            texts.forEach {
                it.placeRelative(0, y)
                y += it.height
            }
            y = top
            value.forEach {
                it.placeRelative(0, y)
                y += it.height
            }
        }
    }
}

/** The size of the facts' text, and how much of it they keep beside the value: about "7:30 AM,". */
private val FactsTextSize = 14.sp
private const val FACTS_CHARACTERS = 4.6f

/** The glyph beside the text; above it with [onePerLine], where the text has the whole width. */
@Composable
private fun GlyphAndText(
    onePerLine: Boolean,
    modifier: Modifier,
    glyph: @Composable () -> Unit,
    text: @Composable () -> Unit,
) {
    if (onePerLine) {
        Column(modifier, verticalArrangement = Arrangement.spacedBy(SaltboardSpacing.xs)) {
            glyph()
            text()
        }
    } else {
        Row(
            modifier,
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(SaltboardSpacing.xs),
        ) {
            glyph()
            text()
        }
    }
}

/**
 * `12:41 PM`; when [dated] after its day (`Wed, Dec 23`). A line may end between the two, never
 * inside one of them ([unbroken]); [spoken] are the same texts for TalkBack.
 */
internal fun startFacts(
    start: LocalDateTime,
    dated: Boolean,
    is24Hour: Boolean,
    spoken: Boolean = false,
): List<String> = listOfNotNull(
    Format.date(start, DateSkeleton.DAY_TITLE).takeIf { dated },
    Format.timeOfDay(start.toLocalTime(), is24Hour),
).map { if (spoken) it else unbroken(it) }

/**
 * An activity's duration in hours and minutes (`22m`, `1h 05m`), never `22:26`: beside a start
 * time, `mm:ss` reads like a 24-hour time of day (#354). Under a minute it is `<1m`, not `0m`.
 * One line, like the start time.
 */
internal fun durationFact(seconds: Double): String {
    val text = if (seconds.roundToLong() < SECONDS_PER_MINUTE) {
        "<${Bidi.strip(Format.hoursMinutesText(0, 1))}"
    } else {
        Format.activityDuration(seconds)
    }
    return unbroken(text)
}

private const val SECONDS_PER_MINUTE = 60L

/** A line of quieter text: "12:41 PM, 58m". */
@Composable
private fun FactLine(text: String, color: Color, align: TextAlign = TextAlign.Unspecified) =
    WholeWordsText(
        text,
        MaterialTheme.typography.bodyMedium.tabularNumbers().copy(textAlign = align),
        color = color,
    )

/** `22.4 km/h`, the unit small and light beside the number. */
@Composable
private fun KeyNumber(key: RowMetric, unitColor: Color) {
    val style = MaterialTheme.typography.titleLarge.metricNumber()
    AutoSizeNumber(
        numberWithUnit(
            key.number,
            key.unit,
            style,
            unitStyle = MaterialTheme.typography.bodyMedium,
            unitColor = unitColor,
        ),
        style = style,
    )
}
