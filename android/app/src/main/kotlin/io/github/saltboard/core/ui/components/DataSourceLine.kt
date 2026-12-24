// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.ui.components

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.Watch
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.Measurable
import androidx.compose.ui.layout.MeasureResult
import androidx.compose.ui.layout.MeasureScope
import androidx.compose.ui.layout.MultiContentMeasurePolicy
import androidx.compose.ui.layout.Placeable
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.IntSize
import io.github.saltboard.R
import io.github.saltboard.core.ui.SourceStatus
import io.github.saltboard.core.ui.theme.SaltboardSpacing

/**
 * The attribution line under the title of a screen with live data: "Data from Garmin" in every
 * state (AGENTS.md "Product rules"), next to it what [status] says about the data ("as of 06:40",
 * "Offline · saved 06:40"), and at the end the build's channel. A tap reads the data from Garmin
 * again, as a pull does.
 *
 * What does not fit next to the source moves under it, and long text wraps: nothing is cut. A
 * change of height is animated, so the cards below never jump. TalkBack reads the line once.
 *
 * Joined sessions name their device here, too ([deviceModel], [viaConnectOnly]); a screen of one
 * recorded item, which has no status, does it with [GarminSourceLabel].
 */
@Composable
fun DataSourceLine(
    status: SourceStatus?,
    onRefresh: () -> Unit,
    modifier: Modifier = Modifier,
    deviceModel: String? = null,
    viaConnectOnly: Boolean = false,
) {
    val colors = MaterialTheme.colorScheme
    Layout(
        contents = listOf(
            {
                SourcePart(
                    Icons.Outlined.Watch,
                    sourceText(deviceModel, viaConnectOnly),
                    colors.onSurfaceVariant,
                )
            },
            {
                if (status != null) {
                    // Between the two on one row only; not read.
                    SourcePart(null, "·", colors.onSurface, Modifier.clearAndSetSemantics {})
                    val icon = if (status.offline) Icons.Outlined.CloudOff else null
                    SourcePart(icon, status.text, colors.onSurface)
                }
            },
            { ChannelBadge() },
        ),
        modifier = modifier
            .fillMaxWidth()
            .animateContentSize(MaterialTheme.motionScheme.defaultSpatialSpec<IntSize>())
            .clickable(
                role = Role.Button,
                onClickLabel = stringResource(R.string.freshness_refresh),
                onClick = onRefresh,
            ),
        measurePolicy = SourceLinePolicy,
    )
}

/** An optional icon and the text behind it, in the attribution's small type. */
@Composable
internal fun SourcePart(
    icon: ImageVector?,
    text: String,
    ink: Color,
    modifier: Modifier = Modifier,
    lines: IntRange = 1..Int.MAX_VALUE,
) {
    Row(
        modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(SaltboardSpacing.xxs),
    ) {
        if (icon != null) {
            Icon(
                icon,
                contentDescription = null,
                tint = ink,
                modifier = Modifier.size(SOURCE_ICON_SIZE),
            )
        }
        Text(
            text,
            style = MaterialTheme.typography.labelMedium,
            color = ink,
            minLines = lines.first,
            maxLines = lines.last,
        )
    }
}

/**
 * Lays out [DataSourceLine]: source, dot and status on one row while they fit whole; otherwise the
 * status goes under the source, without the dot. The channel badge ends the first row with room.
 */
private object SourceLinePolicy : MultiContentMeasurePolicy {
    override fun MeasureScope.measure(
        measurables: List<List<Measurable>>,
        constraints: Constraints,
    ): MeasureResult {
        val (sourcePart, statusParts, badgePart) = measurables
        val loose = constraints.copy(minWidth = 0, minHeight = 0)
        val width = constraints.maxWidth
        val gap = SaltboardSpacing.xxs.roundToPx()
        val badge = badgePart.firstOrNull()?.measure(loose)
        val badgeRoom = badge?.let { it.width + gap } ?: 0
        val source = sourcePart.first().measure(loose)

        val dot = statusParts.firstOrNull()?.measure(loose)
        val statusWidth = statusParts.lastOrNull()?.maxIntrinsicWidth(Constraints.Infinity) ?: 0
        val dotRoom = dot?.let { it.width + 2 * gap } ?: 0
        val oneRow = source.width + dotRoom + statusWidth + badgeRoom <= width
        val badgeOnFirstRow = oneRow || source.width + badgeRoom <= width
        val statusRoom = if (badgeOnFirstRow) width else width - badgeRoom
        val status = statusParts.lastOrNull()
            ?.measure(loose.copy(maxWidth = statusRoom.coerceAtLeast(0)))

        val first = listOfNotNull(source, badge.takeIf { badgeOnFirstRow }) +
            if (oneRow) listOfNotNull(dot, status) else emptyList()
        val second = listOfNotNull(status.takeIf { !oneRow }, badge.takeIf { !badgeOnFirstRow })
        val firstHeight = first.maxOf(Placeable::height)
        val height = firstHeight + (second.maxOfOrNull(Placeable::height) ?: 0)
        return layout(width, height) {
            fun Placeable.centred(x: Int, top: Int, rowHeight: Int) =
                placeRelative(x, top + (rowHeight - this.height) / 2)

            source.centred(0, 0, firstHeight)
            badge?.let {
                val x = width - it.width
                if (badgeOnFirstRow) {
                    it.centred(x, 0, firstHeight)
                } else {
                    it.centred(x, firstHeight, height - firstHeight)
                }
            }
            if (oneRow) {
                dot?.centred(source.width + gap, 0, firstHeight)
                status?.centred(source.width + dotRoom, 0, firstHeight)
            } else {
                status?.centred(0, firstHeight, height - firstHeight)
            }
        }
    }
}
