// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.Measurable
import androidx.compose.ui.layout.MeasurePolicy
import androidx.compose.ui.layout.MeasureResult
import androidx.compose.ui.layout.MeasureScope
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp

/** Which of the two parts of a [BesideOrBelow] takes the width that is left. */
enum class WidePart {
    /**
     * The main part: text, which may wrap between words while it has half the width or its lines
     * are whole. The aside keeps its lines whole.
     */
    Main,

    /** The aside: a bar with its legend. Both keep their lines whole. */
    Aside,
}

/**
 * [main] with [aside] at its end while both fit, else [aside] under it: measured, so it holds for
 * any language, font size and system font, and nothing is cut.
 *
 * @param gap between the two, across and down.
 */
@Composable
fun BesideOrBelow(
    wide: WidePart,
    gap: Dp,
    main: @Composable () -> Unit,
    aside: @Composable () -> Unit,
    modifier: Modifier = Modifier,
) = Layout(
    content = {
        Box(propagateMinConstraints = true) { main() }
        Box(propagateMinConstraints = true) { aside() }
    },
    modifier = modifier.fillMaxWidth(),
    measurePolicy = BesideOrBelowPolicy(wide, gap),
)

private data class BesideOrBelowPolicy(private val wide: WidePart, private val gap: Dp) :
    MeasurePolicy {
    override fun MeasureScope.measure(
        measurables: List<Measurable>,
        constraints: Constraints,
    ): MeasureResult {
        val (main, aside) = measurables
        val gapPx = gap.roundToPx()
        val mainWhole = main.maxIntrinsicWidth(Constraints.Infinity)
        val asideNeeds = aside.maxIntrinsicWidth(Constraints.Infinity)
        // A parent that asks for the height without a width gets both side by side.
        val width = if (constraints.hasBoundedWidth) {
            constraints.maxWidth
        } else {
            mainWhole + gapPx + asideNeeds
        }
        val mainNeeds = when (wide) {
            WidePart.Main ->
                maxOf(main.minIntrinsicWidth(Constraints.Infinity), minOf(mainWhole, width / 2))

            WidePart.Aside -> mainWhole
        }
        val beside = mainNeeds + gapPx + asideNeeds <= width
        val mainWidth = when {
            !beside -> width
            wide == WidePart.Main -> width - gapPx - asideNeeds
            else -> mainNeeds
        }
        val asideWidth = if (beside) width - gapPx - mainWidth else width
        val first = main.measure(Constraints.fixedWidth(mainWidth))
        val second = aside.measure(Constraints.fixedWidth(asideWidth))
        val height = if (beside) {
            maxOf(first.height, second.height)
        } else {
            first.height + gapPx + second.height
        }
        return layout(width, height) {
            if (beside) {
                first.placeRelative(0, (height - first.height) / 2)
                second.placeRelative(mainWidth + gapPx, (height - second.height) / 2)
            } else {
                first.placeRelative(0, 0)
                second.placeRelative(0, first.height + gapPx)
            }
        }
    }
}
