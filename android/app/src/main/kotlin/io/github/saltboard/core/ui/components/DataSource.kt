// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Watch
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.takeOrElse
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import io.github.saltboard.R
import io.github.saltboard.core.ui.theme.SaltboardSpacing

/**
 * Data-source attribution (AGENTS.md "Product rules", docs/product.md "Attributed"):
 * "Data from Garmin [device model]", or "Data from Garmin" when the model is not known (yet). Shown in
 * plain text right under a screen's title in every state of the screen (loaded, loading, offline,
 * failed, empty; docs/ux-empty-states.md section 1), never only in a tooltip or footnote (Garmin API
 * Brand Guidelines). No Garmin logo, only the name.
 *
 * The line never waits for the network: until the model is known it says "Data from Garmin", the
 * source being known from the start. It keeps the lines of that text, so a model that arrives later
 * (from the FIT file) never moves what is below (#191). A model that does not fit those lines leaves
 * the screen at "Data from Garmin", whole and never cut; TalkBack still reads the line with the
 * model, once.
 *
 * [viaConnectOnly] = the item was recorded by a non-Garmin device or entered by hand, so it is attributed to
 * Garmin Connect (where it came from) rather than to a Garmin device. [color] overrides the
 * `onSurfaceVariant` ink, e.g. on the fixed dark sea of the sport header card.
 */
@Composable
fun GarminSourceLabel(
    modifier: Modifier = Modifier,
    deviceModel: String? = null,
    viaConnectOnly: Boolean = false,
    color: Color = Color.Unspecified,
) {
    val ink = color.takeOrElse { MaterialTheme.colorScheme.onSurfaceVariant }
    val generic = stringResource(R.string.source_garmin)
    val text = when {
        viaConnectOnly -> stringResource(R.string.source_garmin_connect)
        !deviceModel.isNullOrBlank() -> stringResource(R.string.source_garmin_device, deviceModel)
        else -> generic
    }
    // Before the model is known the line is the generic text: its lines are the line's height.
    val heightText = if (viaConnectOnly) text else generic
    val style = MaterialTheme.typography.labelMedium
    val measurer = rememberTextMeasurer()
    BoxWithConstraints(modifier) {
        val iconWidth = with(LocalDensity.current) {
            (SOURCE_ICON_SIZE + SaltboardSpacing.xxs).roundToPx()
        }
        val textWidth = if (constraints.hasBoundedWidth) {
            constraints.maxWidth - iconWidth
        } else {
            Constraints.Infinity
        }
        val lines = remember(measurer, heightText, style, textWidth) {
            sourceLines(measurer, heightText, style, textWidth)
        }
        val fits = remember(measurer, text, style, textWidth, lines) {
            sourceLines(measurer, text, style, textWidth) <= lines
        }
        val shown = if (fits) text else generic
        Row(
            modifier = Modifier.semantics(mergeDescendants = true) {
                // The screen shows the generic line: TalkBack still gets the model.
                if (!fits) contentDescription = text
            },
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(SaltboardSpacing.xxs),
        ) {
            Icon(
                Icons.Outlined.Watch,
                contentDescription = null,
                tint = ink,
                modifier = Modifier.size(SOURCE_ICON_SIZE),
            )
            Text(shown, style = style, color = ink, minLines = lines, maxLines = lines)
        }
    }
}

/** Lines [text] takes at [widthPx] in [style]; one line when the width is not bounded. */
private fun sourceLines(
    measurer: TextMeasurer,
    text: String,
    style: TextStyle,
    widthPx: Int,
): Int {
    if (widthPx <= 0 || widthPx >= Constraints.Infinity) return 1
    return measurer.measure(text, style, constraints = Constraints(maxWidth = widthPx)).lineCount
}

/** Size of the watch glyph in front of the attribution text. */
private val SOURCE_ICON_SIZE = 16.dp
