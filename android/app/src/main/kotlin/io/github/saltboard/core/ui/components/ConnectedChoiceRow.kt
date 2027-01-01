// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.ui.components

import android.os.Build
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.ToggleButton
import androidx.compose.material3.ToggleButtonColors
import androidx.compose.material3.ToggleButtonDefaults
import androidx.compose.material3.ToggleButtonShapes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import io.github.saltboard.core.ui.Format
import io.github.saltboard.core.ui.haptics.choosing
import io.github.saltboard.core.ui.haptics.rememberScrollHaptics
import io.github.saltboard.core.ui.inWords
import io.github.saltboard.core.ui.motion.edgeSpring
import io.github.saltboard.core.ui.motion.rememberEdgeSpring
import io.github.saltboard.core.ui.spokenParts
import io.github.saltboard.core.ui.theme.SaltboardSpacing
import io.github.saltboard.core.ui.translucent.SidewaysScroll
import java.text.BreakIterator
import java.util.Locale
import kotlin.math.roundToInt
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first

/**
 * A single-select M3E connected button group (android/docs/design.md §12): the History card's range
 * selector (7D · 30D · 90D · 1Y) and its switch between what one chart shows (Weight · Body fat ·
 * Muscle · Body water; Body Battery's Daily range · Overnight charge), the length of the period
 * Trends shows (Week · Month), the parts of joined sessions (Whole · Part 1 · Part 2), the sport of
 * VO2max, and the choices of Settings, Login and the Share screen.
 * TalkBack reads the choices as radio buttons; a change plays a `SegmentTick`.
 *
 * Every label is shown whole (docs/ux-i18n.md §2.1, §2.9): when each label fits its equal share of
 * the row in at most [maxLines] lines, broken only between words, the buttons share the row and
 * keep one height. Otherwise (German, French, 200 % font) the group becomes a horizontally
 * scrolling row of buttons at their natural one-line width, with the edge stretch and edge haptics
 * of the other scrolling rows (§2.4, §8), and the selected choice is scrolled into view; it keeps
 * its drags, so a drag on it never pages the day ([KeepHorizontalScroll]). A word is never cut and
 * a label never ends in an ellipsis.
 *
 * [label] names each of [options]; [description], when given, is what TalkBack reads instead (the
 * range buttons' short "30D" reads "30 days"), else it reads the label in whole words ([inWords]).
 * With a [title], the name of the setting beside or above the group, TalkBack reads it before each
 * choice ("Theme, System"), as a label such as "System" says little by itself.
 * [maxLines] is 1 where a label must stay on one line (a number and its unit). [buttonHeight] is
 * the least height of the buttons: 40 dp inside a card (the touch target is 48 dp all the same),
 * more where the group steers a whole screen. [colors] are those of the buttons on a card in a
 * topic's colour. With [wraps] the group never scrolls: where one row is too narrow, the choices
 * stand two in a row, or one, so all of them are in sight.
 */
@Composable
fun <T> ConnectedChoiceRow(
    options: List<T>,
    selected: T,
    label: @Composable (T) -> String,
    onSelect: (T) -> Unit,
    description: (@Composable (T) -> String)? = null,
    title: String? = null,
    maxLines: Int = 2,
    buttonHeight: Dp = ToggleButtonDefaults.MinHeight,
    colors: ToggleButtonColors = ToggleButtonDefaults.colors(),
    wraps: Boolean = false,
) {
    val labels = options.map { label(it) }
    val choices = options.mapIndexed { i, option ->
        val words = description?.invoke(option) ?: labels[i].inWords()
        val spoken = if (title == null) words else spokenParts(title, words)
        Choice(option, labels[i], spoken.takeIf { it != labels[i] }, option == selected)
    }
    val style = MaterialTheme.typography.labelLarge
    val measurer = rememberTextMeasurer()
    val locale = Format.locale()
    val density = LocalDensity.current
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val width = maxWidth
        // How many choices share a row with every label whole; null when not even the fewest do.
        val inRow = remember(labels, width, style, density, locale, maxLines, wraps) {
            val counts = if (wraps) listOf(labels.size, 2, 1) else listOf(labels.size)
            counts.firstOrNull { count ->
                // A pixel to spare: a label that is a fraction too wide still measures as one line,
                // but is drawn with an ellipsis.
                val share =
                    with(density) { ChoiceLabelFit.shareWidth(width, count).toPx() }.toInt() - 1
                val room = Constraints(maxWidth = share.coerceAtLeast(0))
                share > 0 && labels.all { label ->
                    val layout = measurer.measure(label, style, constraints = room)
                    ChoiceLabelFit.fits(layout, maxLines, locale)
                }
            } ?: 1.takeIf { wraps }
        }
        if (inRow != null || !constraints.hasBoundedWidth) {
            Column(
                Modifier.selectableGroup(),
                verticalArrangement = Arrangement.spacedBy(
                    ButtonGroupDefaults.ConnectedSpaceBetween,
                ),
            ) {
                choices.chunked(inRow ?: choices.size).forEach { row ->
                    SharedRow(row, style, maxLines, buttonHeight, colors, onSelect)
                }
            }
        } else {
            SidewaysScroll { ScrollingRow(choices, style, buttonHeight, colors, onSelect) }
        }
    }
}

/** One choice of a [ConnectedChoiceRow]. */
private class Choice<T>(
    val option: T,
    val label: String,
    val description: String?,
    val checked: Boolean,
)

/** Every button an equal share of the row, labels on up to [maxLines] lines. */
@Composable
private fun <T> SharedRow(
    choices: List<Choice<T>>,
    style: TextStyle,
    maxLines: Int,
    buttonHeight: Dp,
    colors: ToggleButtonColors,
    onSelect: (T) -> Unit,
) {
    Row(
        Modifier.fillMaxWidth().height(IntrinsicSize.Min),
        horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween),
    ) {
        choices.forEachIndexed { i, choice ->
            ChoiceButton(
                choice = choice,
                shapes = saltboardConnectedButtonShapes(i, choices.size),
                padding = SHARED_PADDING_H,
                colors = colors,
                onSelect = onSelect,
                modifier = Modifier.weight(1f).fillMaxHeight().heightIn(min = buttonHeight),
            ) {
                Text(
                    choice.label,
                    style = style,
                    maxLines = maxLines,
                    // Never reached: the row is shared only when every label fits whole.
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center,
                )
            }
        }
    }
}

/** Buttons at their natural one-line width in a row that scrolls when they do not fit. */
@Composable
private fun <T> ScrollingRow(
    choices: List<Choice<T>>,
    style: TextStyle,
    buttonHeight: Dp,
    colors: ToggleButtonColors,
    onSelect: (T) -> Unit,
) {
    val scroll = rememberScrollState()
    // A drag against either end: the "wall" haptic (design.md §8) and the edge stretch (§2.4).
    val edgeHaptics = rememberScrollHaptics(scroll.interactionSource)
    val edge = rememberEdgeSpring(scroll.interactionSource)
    // Where each button sits in the row, from its last placement.
    val placed = remember { mutableStateMapOf<Int, Placement>() }
    val revealed = remember { Revealed() }
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val checked = choices.indexOfFirst { it.checked }
    LaunchedEffect(checked, rtl) {
        if (checked < 0) return@LaunchedEffect
        // The first reveal jumps (the row opens on the choice), a later one is animated.
        val animate = revealed.done
        revealed.done = true
        val button = snapshotFlow {
            placed[checked]?.takeIf { scroll.viewportSize > 0 && scroll.maxValue < Int.MAX_VALUE }
        }.filterNotNull().first()
        scroll.reveal(button.x, button.width, rtl, animate)
    }
    Row(
        Modifier
            .fillMaxWidth()
            .nestedScroll(KeepHorizontalScroll)
            .edgeSpring(edge, edgeHaptics)
            .horizontalScroll(scroll, overscrollEffect = null)
            .selectableGroup(),
        horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween),
    ) {
        choices.forEachIndexed { i, choice ->
            ChoiceButton(
                choice = choice,
                shapes = saltboardConnectedButtonShapes(i, choices.size),
                padding = SCROLLING_PADDING_H,
                colors = colors,
                onSelect = onSelect,
                modifier = Modifier.heightIn(min = buttonHeight).onPlaced { coordinates ->
                    val at = Placement(
                        x = coordinates.positionInParent().x.roundToInt(),
                        width = coordinates.size.width,
                    )
                    if (placed[i] != at) placed[i] = at
                },
            ) {
                Text(choice.label, style = style, softWrap = false)
            }
        }
    }
}

@Composable
private fun <T> ChoiceButton(
    choice: Choice<T>,
    shapes: ToggleButtonShapes,
    padding: Dp,
    colors: ToggleButtonColors,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val select = choosing { onSelect(choice.option) }
    ToggleButton(
        checked = choice.checked,
        onCheckedChange = { if (!choice.checked) select() },
        shapes = shapes,
        colors = colors,
        modifier = modifier.semantics {
            role = Role.RadioButton
            selected = choice.checked
        },
        contentPadding = PaddingValues(horizontal = padding, vertical = PADDING_V),
    ) {
        val description = choice.description
        if (description == null) {
            content()
        } else {
            // On the label, not the button: TalkBack would read the button's and then the label.
            Box(Modifier.clearAndSetSemantics { contentDescription = description }) { content() }
        }
    }
}

/**
 * Keeps a scrolling row's horizontal drags and flings to the row: what the row and its edge
 * stretch leave at an end goes no further, so a drag that starts on the row never pages the day
 * around it (docs/ux-metric-detail.md, "Gestures on one page"). This also holds with "Remove
 * animations", where there is no stretch to take the pull, and for the first move of a drag,
 * which can reach the stretch before it sees the drag start.
 */
private object KeepHorizontalScroll : NestedScrollConnection {
    override fun onPostScroll(
        consumed: Offset,
        available: Offset,
        source: NestedScrollSource,
    ): Offset = Offset(available.x, 0f)

    override suspend fun onPostFling(consumed: Velocity, available: Velocity): Velocity =
        Velocity(available.x, 0f)
}

/** A button's place in its row: [x] px from the row's left, [width] px wide. */
private data class Placement(val x: Int, val width: Int)

/** Whether a scrolling row has scrolled its choice into view once. */
private class Revealed {
    var done = false
}

/**
 * Scrolls the button at [x] (px from the row's left) and [width] px wide fully into view, at once
 * on the first layout and animated after a change.
 */
private suspend fun ScrollState.reveal(x: Int, width: Int, rtl: Boolean, animate: Boolean) {
    val content = maxValue + viewportSize
    val start = if (rtl) content - x - width else x
    val target = ChoiceLabelFit.scrollTarget(start, width, value, viewportSize) ?: return
    if (animate) animateScrollTo(target) else scrollTo(target)
}

/** The pure rules of [ConnectedChoiceRow]: whether a label fits whole and where to scroll. */
internal object ChoiceLabelFit {
    /** Width a label gets in one of [count] equal buttons of a row [rowWidth] wide. */
    fun shareWidth(rowWidth: Dp, count: Int): Dp {
        if (count <= 0) return rowWidth
        val gaps = ButtonGroupDefaults.ConnectedSpaceBetween * (count - 1)
        return ((rowWidth - gaps) / count - SHARED_PADDING_H * 2).coerceAtLeast(0.dp)
    }

    /**
     * Whether a label's [layout] takes at most [maxLines] lines broken only where [locale]'s line
     * breaking allows (between words; between characters in Chinese and Japanese, and in Korean
     * before Android 15, [KEEPS_KOREAN_WORDS]).
     */
    fun fits(layout: TextLayoutResult, maxLines: Int, locale: Locale): Boolean {
        if (layout.lineCount > maxLines) return false
        val lineStarts = (1 until layout.lineCount).map { layout.getLineStart(it) }
        return breaksBetweenWords(layout.layoutInput.text.text, lineStarts, locale)
    }

    /**
     * Whether every line of [text] that starts at one of [lineStarts] starts at a line break
     * opportunity of [locale] (after a space or a hyphen; anywhere between CJK characters), so no
     * word is split without a hyphen. After a space it always does, also where a direction mark
     * starts the next word, which the iterator takes as part of the space. With [koreanWords] a
     * Korean word stays whole too, which the iterator would end at any syllable.
     */
    fun breaksBetweenWords(
        text: String,
        lineStarts: List<Int>,
        locale: Locale,
        koreanWords: Boolean = KEEPS_KOREAN_WORDS,
    ): Boolean {
        if (lineStarts.isEmpty()) return true
        val breaks = BreakIterator.getLineInstance(locale).apply { setText(text) }
        return lineStarts.all {
            it <= 0 || it >= text.length || text[it - 1].isWhitespace() ||
                (breaks.isBoundary(it) && !(koreanWords && splitsHangul(text, it)))
        }
    }

    /**
     * Whether a line of [text] that starts at [index] splits a Korean word: between two letters or
     * digits, one of them Hangul ("평소보 / 다", "Garmin / 에서").
     */
    private fun splitsHangul(text: String, index: Int): Boolean {
        val before = text.getOrNull(index - 1) ?: return false
        val after = text.getOrNull(index) ?: return false
        return before.isLetterOrDigit() && after.isLetterOrDigit() &&
            (isHangul(before) || isHangul(after))
    }

    private fun isHangul(char: Char): Boolean =
        Character.UnicodeScript.of(char.code) == Character.UnicodeScript.HANGUL

    /**
     * The scroll position (px) that shows a button starting [start] px from the row's start and
     * [width] px wide in a viewport [viewport] px wide now scrolled to [scroll]; null when it is
     * already fully shown. A button wider than the viewport shows its start.
     */
    fun scrollTarget(start: Int, width: Int, scroll: Int, viewport: Int): Int? = when {
        start < scroll || width > viewport -> start.takeIf { it != scroll }
        start + width > scroll + viewport -> start + width - viewport
        else -> null
    }
}

/**
 * Whether the platform can end the lines of Korean only between words (`WordBreak.Phrase` of the
 * type scale). Where it cannot, no smaller text would help, so its breaks are taken as they come.
 */
private val KEEPS_KOREAN_WORDS = Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM

/** Side padding of a button that shares the row: every dp goes to its label. */
private val SHARED_PADDING_H = SaltboardSpacing.xxs

/** Side padding of a button in the scrolling row, sized to its label. */
private val SCROLLING_PADDING_H = SaltboardSpacing.m

/** Vertical padding of a button: 40 dp tall with one line of label text. */
private val PADDING_V = 10.dp
