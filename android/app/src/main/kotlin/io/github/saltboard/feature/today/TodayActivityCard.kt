// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.today

import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.Measurable
import androidx.compose.ui.layout.MeasurePolicy
import androidx.compose.ui.layout.MeasureResult
import androidx.compose.ui.layout.MeasureScope
import androidx.compose.ui.layout.Placeable
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.saltboard.R
import io.github.saltboard.core.metric.ActivityGroup
import io.github.saltboard.core.ui.Bidi
import io.github.saltboard.core.ui.CompactLayout
import io.github.saltboard.core.ui.DateSkeleton
import io.github.saltboard.core.ui.Format
import io.github.saltboard.core.ui.LocalUnitSystem
import io.github.saltboard.core.ui.RowMetric
import io.github.saltboard.core.ui.activityTypeLabel
import io.github.saltboard.core.ui.art.SportMotif
import io.github.saltboard.core.ui.components.ActivityGlyph
import io.github.saltboard.core.ui.components.AutoSizeNumber
import io.github.saltboard.core.ui.components.CardSkeleton
import io.github.saltboard.core.ui.components.SaltboardCard
import io.github.saltboard.core.ui.components.StatusLine
import io.github.saltboard.core.ui.components.TrendChevron
import io.github.saltboard.core.ui.components.WholeWordsText
import io.github.saltboard.core.ui.components.activityContainerKey
import io.github.saltboard.core.ui.components.numberWithUnit
import io.github.saltboard.core.ui.components.saltboardIconButtonShapes
import io.github.saltboard.core.ui.components.saltboardSharedContainer
import io.github.saltboard.core.ui.currentFontScale
import io.github.saltboard.core.ui.is24HourClock
import io.github.saltboard.core.ui.loadingText
import io.github.saltboard.core.ui.rowMetric
import io.github.saltboard.core.ui.session.sessionTitle
import io.github.saltboard.core.ui.spokenDuration
import io.github.saltboard.core.ui.spokenList
import io.github.saltboard.core.ui.spokenMeasure
import io.github.saltboard.core.ui.spokenParts
import io.github.saltboard.core.ui.spokenRowMetric
import io.github.saltboard.core.ui.theme.SaltboardSpacing
import io.github.saltboard.core.ui.theme.SaltboardTheme
import io.github.saltboard.core.ui.theme.activityTypeIcon
import io.github.saltboard.core.ui.theme.metricNumber
import io.github.saltboard.core.ui.theme.tabularNumbers
import io.github.saltboard.core.ui.windowWidthDp
import java.time.LocalDateTime
import kotlin.math.roundToLong

/** What the activity card opens. */
internal data class ActivityActions(
    val open: (Long) -> Unit,
    val share: (Long) -> Unit,
    /** The list of the shown day. */
    val openDay: () -> Unit,
)

/**
 * The day's activity directly under the steps (docs/ux-home.md section 5.2): the newest one with its
 * sport's key value and a share button, then "+2 more" to the list of the day. TalkBack stops on the
 * activity, on Share and on "+2 more". Joined sessions are one row with their totals; it opens and
 * shares them together.
 *
 * @param rows newest first, at least one.
 * @param latest today without an activity: [rows] holds the newest one of an earlier day, which the
 *   card names and dates.
 * @param actions null = not tappable (the shape of the loading card).
 */
@Composable
internal fun ActivityCard(
    rows: List<ActivityRowModel>,
    actions: ActivityActions?,
    modifier: Modifier = Modifier,
    latest: Boolean = false,
    insight: Insight? = null,
) {
    val newest = rows.first()
    SaltboardCard(modifier.saltboardSharedContainer(activityContainerKey(newest.id))) {
        Row(
            Modifier.fillMaxWidth().padding(end = SaltboardSpacing.s),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            NewestActivity(newest, latest, actions, Modifier.weight(1f))
            FilledIconButton(
                onClick = { actions?.share?.invoke(newest.id) },
                shapes = saltboardIconButtonShapes(),
                modifier = Modifier.size(48.dp),
                enabled = actions != null,
            ) {
                Icon(
                    Icons.Filled.Share,
                    contentDescription = stringResource(R.string.share_action),
                )
            }
        }
        if (insight != null) {
            StatusLine(
                insightText(insight),
                Modifier.padding(horizontal = SaltboardSpacing.m, vertical = SaltboardSpacing.xs),
            )
        }
        if (rows.size > 1) MoreOfTheDay(rows.size - 1, actions)
    }
}

/** The glyph, the name with time, duration and distance, and the key value of [activity]. */
@Composable
private fun NewestActivity(
    activity: ActivityRowModel,
    latest: Boolean,
    actions: ActivityActions?,
    modifier: Modifier,
) {
    val name = sessionTitle(activity.name ?: activityTypeLabel(activity.typeKey), activity.parts)
    val units = LocalUnitSystem.current
    val key = rowMetric(
        activity.typeKey,
        activity.averageSpeedMps,
        activity.maxSpeedMps,
        activity.averageHr?.toDouble(),
        units,
    )
    val is24Hour = is24HourClock()
    val start = activity.start?.let { startFact(it, latest, is24Hour) }
    val distance = activity.distanceMeters?.let { Format.distanceMeasure(it, units) }
    val duration = activity.durationSeconds?.let { durationFact(it) }
    // "7:30 AM, 1h 11m" over "1.5 km"; an earlier day's date takes a line of its own.
    val facts = if (latest) {
        listOf(listOfNotNull(start), listOfNotNull(duration, distance?.text))
    } else {
        listOf(listOfNotNull(start, duration), listOfNotNull(distance?.text))
    }
    val caption = stringResource(R.string.today_latest_activity).takeIf { latest }
    val spoken = spokenParts(
        caption,
        name,
        start,
        // Read as shown: minutes, no seconds.
        activity.durationSeconds?.let { spokenDuration(it) },
        distance?.let { spokenMeasure(it) },
        key?.let { "${stringResource(it.label)} ${spokenRowMetric(it)}" },
    )
    // The glyph morphs to a circle while the row is pressed; the card grows into the detail.
    val interactions = remember { MutableInteractionSource() }
    val pressed by interactions.collectIsPressedAsState()
    val click = if (actions != null) {
        Modifier.clickable(interactions, ripple(), role = Role.Button) { actions.open(activity.id) }
    } else {
        Modifier
    }
    GlyphAndText(
        modifier
            .clip(MaterialTheme.shapes.large)
            .then(click)
            .padding(vertical = SaltboardSpacing.s)
            .padding(start = SaltboardSpacing.s, end = SaltboardSpacing.xs)
            // After the click, which it would clear: the activity is read once, in words.
            .clearAndSetSemantics { contentDescription = spoken },
        glyph = {
            ActivityGlyph(
                activity.group,
                pressed = pressed,
                motif = SportMotif.fromTypeKey(activity.typeKey),
                icon = activityTypeIcon(activity.typeKey),
            )
        },
    ) {
        val lines = facts.filter { it.isNotEmpty() }.map { spokenList(it) }
        Layout(
            content = {
                Column {
                    if (caption != null) FactLine(caption)
                    WholeWordsText(name, MaterialTheme.typography.titleMedium)
                }
                Column { lines.forEach { FactLine(it) } }
                if (key != null) {
                    KeyNumber(key)
                    FactLine(stringResource(key.label))
                }
            },
            measurePolicy = ActivityTextPolicy,
        )
    }
}

/**
 * The texts of an activity: its title, its facts and, where it has one, the number of its key value
 * and that number's name. The value stands at the end beside title and facts; a title too long for
 * that goes over both, so the card stays low on a narrow phone. Only where large text leaves the
 * facts no room for a duration and a little more does the value go under them.
 */
private object ActivityTextPolicy : MeasurePolicy {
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
        val valueWidth = maxOf(number, minOf(name, width - gap - needed), word)
        val rest = if (value.isEmpty()) width else width - gap - valueWidth
        val beside = needed <= rest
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

    /** [value] at the end, in the middle of title and facts, or of the facts under a title [over]. */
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

/** The glyph beside the text; above it with very large text, which then has the whole width. */
@Composable
private fun GlyphAndText(
    modifier: Modifier,
    glyph: @Composable () -> Unit,
    text: @Composable () -> Unit,
) {
    if (CompactLayout.oneItemPerLine(windowWidthDp(), currentFontScale())) {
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
 * `12:41 PM`; for the latest activity its date and time (`Wed 23 Dec · 8:50 PM`). The time stays
 * on one line: the line may break after the date, never inside "8:50 PM".
 */
internal fun startFact(start: LocalDateTime, latest: Boolean, is24Hour: Boolean): String {
    val time = unbroken(Format.timeOfDay(start.toLocalTime(), is24Hour))
    if (!latest) return time
    return listOf(Format.date(start, DateSkeleton.DAY_TITLE), time).joinToString(" · ")
}

/**
 * An activity's duration in hours and minutes (`22m`, `1h 05m`), never `22:26`: beside a start
 * time, `mm:ss` reads like a 24-hour time of day (#354). Under a minute it is `<1m`, not `0m`.
 * One line, like the start time.
 */
internal fun durationFact(seconds: Double): String {
    val text = if (seconds.roundToLong() < SECONDS_PER_MINUTE) {
        Bidi.isolate("<${Bidi.strip(Format.hoursMinutesText(0, 1))}")
    } else {
        Format.duration(seconds)
    }
    return unbroken(text)
}

/** [text] with no-break spaces, so a line never ends inside it. */
private fun unbroken(text: String): String = text.replace(' ', '\u00A0')

private const val SECONDS_PER_MINUTE = 60L

/** A line of quieter text: "12:41 PM, 58m". */
@Composable
private fun FactLine(text: String) = WholeWordsText(
    text,
    MaterialTheme.typography.bodyMedium.tabularNumbers(),
    color = SaltboardTheme.topics.neutral.secondaryContent,
)

/** `22.4 km/h`, the unit small and light beside the number. */
@Composable
private fun KeyNumber(key: RowMetric) {
    val style = MaterialTheme.typography.titleLarge.metricNumber()
    AutoSizeNumber(
        numberWithUnit(
            key.number,
            key.unit,
            style,
            unitStyle = MaterialTheme.typography.bodyMedium,
            unitColor = SaltboardTheme.topics.neutral.secondaryContent,
        ),
        style = style,
    )
}

/** "+2 more" across the card's bottom edge, opening the list of the day. */
@Composable
private fun MoreOfTheDay(count: Int, actions: ActivityActions?) {
    val label = stringResource(R.string.today_activities_show_day)
    val click = if (actions != null) {
        Modifier.clickable(onClickLabel = label, role = Role.Button, onClick = actions.openDay)
    } else {
        Modifier
    }
    Row(
        Modifier
            .fillMaxWidth()
            .then(click)
            .heightIn(min = 48.dp)
            .padding(horizontal = SaltboardSpacing.m),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            pluralStringResource(R.plurals.today_activities_more, count, Format.integer(count)),
            Modifier.weight(1f),
            style = MaterialTheme.typography.titleSmall,
        )
        TrendChevron(tint = SaltboardTheme.topics.neutral.secondaryContent)
    }
}

/** A new user's card in the activity's place (docs/ux-empty-states.md section 4). */
@Composable
internal fun NoActivitiesYetCard() {
    SaltboardCard {
        Text(
            stringResource(R.string.today_activities_none_yet),
            style = MaterialTheme.typography.bodyMedium,
            color = SaltboardTheme.topics.neutral.secondaryContent,
            modifier = Modifier.padding(SaltboardSpacing.cardPadding),
        )
    }
}

/** The activity card while the day's activities load, in the size of one activity. */
@Composable
internal fun ActivitySkeleton(modifier: Modifier = Modifier) {
    CardSkeleton(
        label = loadingText(stringResource(R.string.activities_title)),
        tone = SaltboardTheme.topics.neutral,
        modifier = modifier,
        lines = 0,
    ) {
        ActivityCard(listOf(UsualActivity), actions = null)
    }
}

/** Usual values, for the size of the loading card. */
private val UsualActivity = ActivityRowModel(
    id = 0,
    name = null,
    typeKey = "running",
    group = ActivityGroup.Run,
    start = LocalDateTime.of(2026, 1, 1, 12, 0),
    durationSeconds = 3_600.0,
    distanceMeters = 10_000.0,
    averageHr = null,
    averageSpeedMps = 2.8,
)
