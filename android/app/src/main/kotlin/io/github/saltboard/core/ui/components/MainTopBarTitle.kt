// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.foundation.text.modifiers.TextAutoSizeLayoutScope
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.Hyphens
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.saltboard.core.ui.listText
import io.github.saltboard.core.ui.theme.tabularNumbers

/** The two lines of the top bar; [order] says which way they slide when the period changes. */
internal data class BarText(val title: String, val subtitle: String?, val order: Long)

/** The title's style at the size it starts from ([WholeTitleSize] makes it smaller). */
@Composable
@ReadOnlyComposable
internal fun barTitleStyle(): TextStyle = MaterialTheme.typography.titleLarge.tabularNumbers()

/** The style of the date under the title. */
@Composable
@ReadOnlyComposable
private fun barDateStyle(): TextStyle = MaterialTheme.typography.bodyMedium

/** What [title] takes on one line at the full size, px. */
@Composable
internal fun fullTitle(title: String): IntSize =
    rememberTextMeasurer().measure(title, barTitleStyle(), softWrap = false).size

/** What the widest of [titles] takes on one line at the smallest size of a title, px. */
@Composable
internal fun widestSmallTitle(titles: List<String>): Int {
    val measurer = rememberTextMeasurer()
    val style = barTitleStyle().copy(fontSize = smallestTitleSize())
    return remember(measurer, style, titles) {
        titles.maxOf { measurer.measure(it, style, softWrap = false).size.width }
    }
}

/** The size a long title gets smaller to before it wraps. */
@Composable
@ReadOnlyComposable
private fun smallestTitleSize(): TextUnit = MaterialTheme.typography.titleMedium.fontSize

/** What the line under the title takes on one line, px. */
@Composable
internal fun fullDate(date: String): IntSize =
    rememberTextMeasurer().measure(date, barDateStyle(), softWrap = false).size

/**
 * Title and date of the top bar: one touch target and one TalkBack stop, a heading that opens the
 * picker. TalkBack reads both lines once, and again (politely) when the period changes.
 *
 * @param period null when there is nothing to pick.
 * @param currentAction TalkBack offers "Go to today" here, because no button shows it.
 * @param titleEnd the width at the end of the title's row that buttons cover.
 */
@Composable
internal fun BarTitleBlock(
    text: BarText,
    period: BarPeriod?,
    currentAction: Boolean,
    modifier: Modifier = Modifier,
    titleEnd: Dp = 0.dp,
    titleMinHeight: Dp = 0.dp,
) {
    // As written: the title can be the name of an activity, which a person chose.
    val spoken = listText(listOfNotNull(text.title, text.subtitle))
    val opensPicker = if (period == null) {
        Modifier
    } else {
        Modifier.clickable(
            role = Role.Button,
            onClickLabel = period.labels.openPicker,
            onClick = period.actions.onOpenPicker,
        )
    }
    Column(
        modifier
            .then(opensPicker)
            // After the click, which it would clear.
            .clearAndSetSemantics {
                contentDescription = spoken
                heading()
                if (period != null) {
                    liveRegion = LiveRegionMode.Polite
                    if (currentAction && !period.isCurrent) {
                        customActions = listOf(
                            CustomAccessibilityAction(period.labels.goToCurrent) {
                                period.actions.onGoToCurrent()
                                true
                            },
                        )
                    }
                }
            },
        verticalArrangement = Arrangement.Center,
    ) {
        // A title that had to get smaller keeps the height of the full size: no step moves the
        // page.
        val fullLine = with(LocalDensity.current) { fullTitle(text.title).height.toDp() }
        Row(
            Modifier
                .heightIn(min = maxOf(titleMinHeight, fullLine))
                .padding(end = titleEnd),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            SlidingLine(text, { it.title }, Modifier.weight(1f, fill = false)) { title ->
                BasicText(
                    text = title,
                    // A word wider than the bar is hyphenated, never cut.
                    style = barTitleStyle()
                        .copy(color = LocalContentColor.current, hyphens = Hyphens.Auto),
                    autoSize = WholeTitleSize(
                        max = barTitleStyle().fontSize,
                        min = smallestTitleSize(),
                    ),
                )
            }
            if (period != null) {
                Icon(
                    Icons.Filled.ArrowDropDown,
                    contentDescription = null,
                    modifier = Modifier.size(PICKER_ICON_SIZE),
                )
            }
        }
        if (text.subtitle != null) {
            SlidingLine(text, { it.subtitle.orEmpty() }) { subtitle ->
                Text(subtitle, style = barDateStyle())
            }
        }
    }
}

/**
 * One line of the bar. When what it says changes, the new text slides in from the side the period
 * lies on: a newer one from the end, an older one from the start, like the pager under the bar.
 */
@Composable
private fun SlidingLine(
    text: BarText,
    line: (BarText) -> String,
    modifier: Modifier = Modifier,
    content: @Composable (String) -> Unit,
) {
    AnimatedContent(
        targetState = text,
        transitionSpec = periodTransition(),
        contentKey = line,
        modifier = modifier.clipToBounds(),
        label = "topBarLine",
    ) { content(line(it)) }
}

@Composable
private fun periodTransition(): AnimatedContentTransitionScope<BarText>.() -> ContentTransform {
    val motion = MaterialTheme.motionScheme
    return {
        val newer = targetState.order > initialState.order
        val enter =
            slideInHorizontally(motion.fastSpatialSpec<IntOffset>()) { w -> if (newer) w else -w } +
                fadeIn(motion.defaultEffectsSpec<Float>())
        val exit =
            slideOutHorizontally(motion.fastSpatialSpec<IntOffset>()) { w ->
                if (newer) -w else w
            } +
                fadeOut(motion.defaultEffectsSpec<Float>())
        enter togetherWith exit
    }
}

/**
 * The largest size from [max] down to [min] at which the title takes one line; a title that is
 * longer even at [min] keeps that size and wraps, so the bar grows and the title stays whole.
 */
private data class WholeTitleSize(val max: TextUnit, val min: TextUnit) : TextAutoSize {
    override fun TextAutoSizeLayoutScope.getFontSize(
        constraints: Constraints,
        text: AnnotatedString,
    ): TextUnit {
        var size = max.value
        while (size > min.value) {
            if (performLayout(constraints, text, size.sp).lineCount == 1) return size.sp
            size -= SIZE_STEP
        }
        return min
    }
}

/** The step in which a long title gets smaller, sp. */
private const val SIZE_STEP = 1f

/** The ▾ behind the title. */
internal val PICKER_ICON_SIZE = 24.dp
