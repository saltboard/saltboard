// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.navigation

import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.adaptive.navigationsuite.NavigationSuiteType
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.takeOrElse
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * How the tabs' labels are sized, in both bars (android/docs/design.md §4.1): every tab always
 * shows its whole label, all four in one size, so a tab change moves nothing. The labels are single
 * words, which a second line cannot help, so a word too long for its tab at a large font makes all
 * of them smaller.
 */
internal object TabLabels {
    /**
     * The smallest a label gets, whatever the font size: M3's smallest text (`labelSmall` at
     * 100 %). Only the floating bar on a 320 dp phone comes near it; everywhere else the labels
     * keep at least `labelMedium` at 100 % (12 dp).
     */
    val SmallestSize = 11.dp

    /** What a tab of a bar with the label beside the icon needs besides it: icon, gap, padding. */
    private val BesideIcon = 60.dp

    /** The room for a label under its icon in the collapsed navigation rail (96 dp wide). */
    private val RailRoom = 80.dp

    /** The room for a label in a tab of the M3E bar or rail of [type], [count] tabs in [window]. */
    fun room(type: NavigationSuiteType, window: Dp, count: Int): Dp = when (type) {
        NavigationSuiteType.ShortNavigationBarCompact -> window / count
        NavigationSuiteType.ShortNavigationBarMedium -> window / count - BesideIcon
        else -> RailRoom
    }

    /**
     * The part of their full size at which labels whose widest takes [widest] fit [room]: 1 when it
     * fits as it is, and never less than [smallest] of [size] (all in px).
     */
    fun scale(room: Float, widest: Float, size: Float, smallest: Float): Float =
        if (widest <= room) 1f else maxOf(room / widest, smallest / size).coerceAtMost(1f)
}

/** The style of all tab labels where each has [room] on one line ([TabLabels]). */
@Composable
internal fun rememberTabLabelStyle(room: Dp): TextStyle {
    val labels = TopLevelDestination.entries.map { stringResource(it.label) }
    val style = MaterialTheme.typography.labelMedium
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    return remember(labels, style, room, measurer, density) {
        with(density) {
            val scale = TabLabels.scale(
                room = room.toPx(),
                widest = labels.maxOf { measurer.measure(it, style).size.width }.toFloat(),
                size = style.fontSize.toPx(),
                smallest = TabLabels.SmallestSize.toPx(),
            )
            style.copy(
                fontSize = style.fontSize * scale,
                lineHeight = style.lineHeight * scale,
                letterSpacing = style.letterSpacing * scale,
            )
        }
    }
}

/**
 * A tab's label in [style] ([rememberTabLabelStyle]) and the tab's content colour. Where the tab
 * has less room than its window promises (a display cutout beside the bar), this label alone gets
 * smaller, down to [TabLabels.SmallestSize].
 */
@Composable
internal fun TabLabel(text: String, style: TextStyle, modifier: Modifier = Modifier) {
    val color = LocalTextStyle.current.color.takeOrElse { LocalContentColor.current }
    val smallest = with(LocalDensity.current) { TabLabels.SmallestSize.toSp() }
    BasicText(
        text = text,
        modifier = modifier,
        style = style.copy(color = color),
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        autoSize = TextAutoSize.StepBased(
            minFontSize = minOf(smallest.value, style.fontSize.value).sp,
            maxFontSize = style.fontSize,
        ),
    )
}
