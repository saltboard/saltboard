// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.ui.chart

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.saltboard.R
import io.github.saltboard.core.ui.Format
import io.github.saltboard.core.ui.components.WholeWordsText
import io.github.saltboard.core.ui.components.saltboardShape
import io.github.saltboard.core.ui.currentFontScale
import io.github.saltboard.core.ui.theme.CardTone
import io.github.saltboard.core.ui.theme.SaltboardShape
import io.github.saltboard.core.ui.theme.SaltboardSpacing
import io.github.saltboard.core.ui.theme.SaltboardTheme
import io.github.saltboard.core.ui.theme.tabularNumbers
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.format.TextStyle as JavaTextStyle

/**
 * One day of the [MonthCalendar].
 *
 * @property share of the goal, 1 and more = reached; null = no steps that day, or no goal.
 * @property recorded the day has steps: without a goal it is a plain ring.
 * @property dot an activity that day.
 * @property description what TalkBack reads.
 */
@Immutable
data class CalendarDay(
    val date: LocalDate,
    val share: Float?,
    val recorded: Boolean,
    val dot: Boolean,
    val description: String,
)

/**
 * A month from Monday to Sunday (docs/ux-period-navigation.md section 5). A day at the goal is a
 * filled shape with a light number, any other day a ring whose thick part is its share of the goal,
 * so the two differ in shape and weight and not by colour alone; a day without steps has only its
 * number. A dot marks an activity, a frame [today]. It stands on the hero: a day at the goal has
 * the colours of `DataTones.heroDay`, every other shape the text colour of [tone].
 *
 * Days up to [today] open [onOpenDay]; each is a TalkBack stop of its own, at least 48 dp high and
 * as wide as a seventh of the card. The weekday initials are not read: TalkBack would read them as
 * letters, and each day says its weekday (#161).
 */
@Composable
fun MonthCalendar(
    days: List<CalendarDay>,
    today: LocalDate,
    tone: CardTone,
    onOpenDay: ((LocalDate) -> Unit)?,
    modifier: Modifier = Modifier,
) {
    if (days.isEmpty()) return
    val leading = days.first().date.dayOfWeek.value - 1
    val cells: List<CalendarDay?> = List(leading) { null } + days
    val goal = saltboardShape(SaltboardShape.Sunny)
    BoxWithConstraints(modifier.fillMaxWidth()) {
        val cell = maxWidth / DAYS_A_WEEK
        // The shapes grow with the text until they fill the width of a day.
        val side = minOf(cell - 2.dp, SHAPE_SIDE * currentFontScale().coerceAtLeast(1f))
        val height = maxOf(MIN_TARGET, side + SaltboardSpacing.xs)
        val style = numberStyle(side)
        val data = SaltboardTheme.topics.data
        val look = CellLook(side, goal, style, tone, data.heroDay, data.onHeroDay, today)
        Column {
            WeekdayHeader(tone, cell)
            cells.chunked(DAYS_A_WEEK).forEach { week ->
                Row(Modifier.fillMaxWidth()) {
                    week.forEach { day ->
                        val box = Modifier.weight(1f).height(height)
                        if (day == null) {
                            Spacer(box)
                        } else {
                            DayCell(
                                day,
                                look,
                                onOpenDay.takeIf { !day.date.isAfter(today) },
                                box,
                            )
                        }
                    }
                    repeat(DAYS_A_WEEK - week.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
    }
}

/** The number of a day: 14 sp, but never wider than its shape of [side]. */
@Composable
private fun numberStyle(side: Dp): TextStyle {
    val style = MaterialTheme.typography.bodyMedium.tabularNumbers()
    val largest = with(LocalDensity.current) { (side * NUMBER_SHARE).toSp() }
    val size = minOf(style.fontSize.value, largest.value).sp
    return style.copy(fontSize = size, lineHeight = size, letterSpacing = 0.sp)
}

/**
 * The style of the weekdays: all smaller where one is wider than its [cell] (Tamil "வெ" at 200 %).
 */
@Composable
private fun weekdayStyle(names: List<String>, cell: Dp): TextStyle {
    val style = MaterialTheme.typography.labelMedium
    val measurer = rememberTextMeasurer()
    val widest = names.maxOf { measurer.measure(it, style).size.width }
    val room = with(LocalDensity.current) { cell.toPx() }
    if (widest <= room) return style
    return style.copy(fontSize = style.fontSize * (room / widest), letterSpacing = 0.sp)
}

@Composable
private fun WeekdayHeader(tone: CardTone, cell: Dp) {
    val names = DayOfWeek.entries.map { Format.weekday(it, JavaTextStyle.NARROW) }
    val style = weekdayStyle(names, cell)
    Row(Modifier.fillMaxWidth().clearAndSetSemantics {}) {
        names.forEach { name ->
            Text(
                name,
                modifier = Modifier.weight(1f),
                style = style,
                color = tone.content,
                textAlign = TextAlign.Center,
                maxLines = 1,
            )
        }
    }
}

/** What all days of one calendar share. */
@Immutable
private data class CellLook(
    val side: Dp,
    val goal: Shape,
    val number: TextStyle,
    val tone: CardTone,
    /** The fill of a day at the goal, and its number and dot. */
    val goalFill: Color,
    val goalInk: Color,
    val today: LocalDate,
)

@Composable
private fun DayCell(
    day: CalendarDay,
    look: CellLook,
    onOpen: ((LocalDate) -> Unit)?,
    modifier: Modifier,
) {
    val label = stringResource(R.string.period_open_day)
    val tone = look.tone
    val future = day.date.isAfter(look.today)
    val isToday = day.date == look.today
    val reached = day.share != null && day.share >= 1f
    val frame = MaterialTheme.shapes.small
    val ink = when {
        reached -> look.goalInk
        future -> tone.secondaryContent
        else -> tone.content
    }
    // Read once, in words. A day to come has nothing to say, and would say it as a part of the
    // card.
    val opens = if (onOpen != null) {
        Modifier.clip(frame)
            .clickable(onClickLabel = label, role = Role.Button) { onOpen(day.date) }
            .semantics { contentDescription = day.description }
    } else {
        Modifier
    }
    Box(
        modifier
            .then(opens)
            .then(if (isToday) Modifier.border(2.dp, tone.content, frame) else Modifier)
            .drawWithCache {
                val side = minOf(look.side.toPx(), size.width - 2.dp.toPx())
                val area =
                    Rect(
                        Offset((size.width - side) / 2, (size.height - side) / 2),
                        Size(side, side),
                    )
                val outline = look.goal.createOutline(area.size, layoutDirection, this)
                onDrawBehind {
                    val fill = if (reached) look.goalFill else tone.content
                    drawDay(day, area, outline, reached, fill)
                    if (day.dot) {
                        val y = area.bottom - side * DOT_FROM_BOTTOM
                        drawCircle(ink, DOT_RADIUS.toPx(), Offset(area.center.x, y))
                    }
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        Text(
            Format.integer(day.date.dayOfMonth),
            // Room for the dot under the number.
            modifier = Modifier.clearAndSetSemantics {}
                .padding(bottom = if (day.dot) DOT_RADIUS * 2 else 0.dp),
            style = look.number,
            fontWeight = if (day.recorded || isToday) FontWeight.SemiBold else null,
            color = ink,
            maxLines = 1,
            softWrap = false,
        )
    }
}

/** The filled shape of a day at the goal, or the ring of the others with its share. */
private fun DrawScope.drawDay(
    day: CalendarDay,
    area: Rect,
    goal: Outline,
    reached: Boolean,
    color: Color,
) {
    if (!day.recorded) return
    if (reached) {
        translate(area.left, area.top) { drawOutline(goal, color) }
        return
    }
    val thin = 1.dp.toPx()
    val thick = 3.5.dp.toPx()
    val ring = area.deflate(thick / 2 + 1.dp.toPx())
    drawCircle(color, ring.width / 2, ring.center, style = Stroke(thin))
    // From the top in the reading direction.
    val sweep = 360f * (day.share ?: return).coerceIn(0f, 1f)
    drawArc(
        color,
        startAngle = -90f,
        sweepAngle = if (layoutDirection == LayoutDirection.Rtl) -sweep else sweep,
        useCenter = false,
        topLeft = ring.topLeft,
        size = ring.size,
        style = Stroke(thick),
    )
}

/** What a mark of the calendar or the bars means, in the legend under them. */
enum class PeriodMark { Goal, Share, Activity, GoalLine }

/** [mark] with its [text], in the colours of [tone], the hero's, and of a day at the goal. */
@Composable
fun PeriodLegendItem(mark: PeriodMark, text: String, tone: CardTone) {
    val goal = saltboardShape(SaltboardShape.Sunny)
    val goalFill = SaltboardTheme.topics.data.heroDay
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(SaltboardSpacing.xxs),
    ) {
        Canvas(Modifier.size(if (mark == PeriodMark.Activity) 6.dp else 18.dp)) {
            val area = Rect(Offset.Zero, size)
            when (mark) {
                PeriodMark.Goal, PeriodMark.Share -> drawDay(
                    LEGEND_DAY,
                    area,
                    goal.createOutline(size, layoutDirection, this),
                    reached = mark == PeriodMark.Goal,
                    if (mark == PeriodMark.Goal) goalFill else tone.content,
                )

                PeriodMark.Activity -> drawCircle(tone.content)

                PeriodMark.GoalLine -> drawLine(
                    tone.content,
                    Offset(0f, center.y),
                    Offset(size.width, center.y),
                    strokeWidth = 1.5.dp.toPx(),
                    pathEffect = PathEffect.dashPathEffect(FloatArray(2) { 4.dp.toPx() }),
                )
            }
        }
        WholeWordsText(text, MaterialTheme.typography.bodyMedium, color = tone.content)
    }
}

/** A day at two thirds of the goal: the ring of the legend. */
private val LEGEND_DAY =
    CalendarDay(LocalDate.ofEpochDay(0), 0.66f, recorded = true, dot = false, "")

private const val DAYS_A_WEEK = 7

/** The side of a day's shape at 100 % font. */
private val SHAPE_SIDE = 38.dp

/** The largest number in its shape: two digits fit inside the ring. */
private const val NUMBER_SHARE = 0.42f

private val DOT_RADIUS = 2.dp

/** How high the dot stands in the shape, clear of the ring. */
private const val DOT_FROM_BOTTOM = 0.2f

private val MIN_TARGET = 48.dp
