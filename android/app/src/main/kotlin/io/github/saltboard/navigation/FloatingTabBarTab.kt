// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.navigation

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.indication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import io.github.saltboard.core.ui.theme.SaltboardCorners
import io.github.saltboard.core.ui.theme.SaltboardTheme

// One tab of the floating tab bar and the fit of its label (docs/translucent-bars.md 2).

/**
 * A tab's label at rest: its [inset] from each end of the tab ([FloatingTabBarDefaults.labelInset])
 * and whether it [fits] whole between the insets.
 */
@Immutable
internal data class TabLabel(val inset: Dp, val fits: Boolean)

/**
 * The [TabLabel] of the tab labelled [label] in [style] on a tab [tabWidth] wide. The icon and
 * label are centred together, so the label spans (icon − h) / 2 to (icon + h) / 2 from the pill's
 * centre line. It fits when its one-line width is at most the tab's width minus both insets, in
 * whole px as the tab lays it out.
 */
internal fun Density.tabLabelOf(
    label: String,
    style: TextStyle,
    measurer: TextMeasurer,
    corners: SaltboardCorners,
    tabWidth: Dp,
): TabLabel {
    val size = measurer.measure(label, style, softWrap = false, maxLines = 1, density = this).size
    val height = size.height.toDp()
    val inset = FloatingTabBarDefaults.labelInset(
        radius = FloatingTabBarDefaults.LensHeight / 2,
        labelOffset = (FloatingTabBarDefaults.IconSize - height) / 2,
        labelHeight = height,
        corners = corners,
        width = tabWidth,
    )
    val room = tabWidth.roundToPx() - inset.roundToPx() * 2
    return TabLabel(inset, fits = size.width <= room)
}

/**
 * One tab. [selected] is the navigation state (semantics); [underLens] is the look (filled icon,
 * `onSecondaryContainer` on the lens with the emphasized label style), switched at once with the
 * lens, never crossfaded, so only one tab looks selected. Other tabs use full-strength `onSurface`
 * (vibrancy). TranslucentMaterialTest checks both against the glass and the lens. Only the press
 * ripple is clipped to the pill's capsule; the icon and label are not, so at large fonts a label
 * may sit slightly over the curve ([FloatingTabBarDefaults.LabelMaxInset]) but its glyphs are never
 * cut.
 *
 * The icon and label are always laid out at the tab's [restingWidth], centred, and the tab's own
 * width (animated while the bar minimises or expands) only clips them: the label is revealed or
 * covered whole, never laid out again at a narrower width, so it never shows an ellipsis mid-way
 * (#231). [showLabel] is true only for a label that fits whole
 * ([FloatingTabBarDefaults.shownLabels]); [labelInset] is its room from each end. Its height
 * follows the bar's size motion ([FloatingTabBarDefaults.resizeSpec]).
 */
@Composable
internal fun TranslucentTab(
    destination: TopLevelDestination,
    selected: Boolean,
    underLens: Boolean,
    showLabel: Boolean,
    onClick: () -> Unit,
    restingWidth: Dp,
    labelInset: Dp,
    reduceMotion: Boolean,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val motion = MaterialTheme.motionScheme
    val corners = SaltboardTheme.corners
    val label = stringResource(destination.label)
    val emphasized = MaterialTheme.typography.labelMediumEmphasized
    val resize = FloatingTabBarDefaults.resizeSpec<IntSize>(motion, reduceMotion)
    val content = if (underLens) colors.onSecondaryContainer else colors.onSurface
    val interactions = remember { MutableInteractionSource() }
    Box(
        modifier
            // The tab's own rectangle: content never spills into a neighbour while the bar
            // minimises (tab widths shrink to 0).
            .clipToBounds()
            .selectable(
                selected = selected,
                interactionSource = interactions,
                indication = null,
                role = Role.Tab,
                onClick = onClick,
            )
            // Without its label (minimised, or a label that does not fit whole): keep the tab's
            // name for screen readers and Switch Access.
            .then(if (showLabel) Modifier else Modifier.semantics { contentDescription = label }),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            // Centred in the tab and clipped by it while the tab's width animates.
            modifier = Modifier.requiredWidth(restingWidth),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Icon(
                if (underLens) destination.selectedIcon else destination.icon,
                contentDescription = null,
                tint = content,
                modifier = Modifier.size(FloatingTabBarDefaults.IconSize),
            )
            AnimatedVisibility(
                visible = showLabel,
                enter = fadeIn(motion.defaultEffectsSpec()) + expandVertically(resize),
                exit = fadeOut(motion.defaultEffectsSpec()) + shrinkVertically(resize),
            ) {
                Text(
                    label,
                    style = if (underLens) {
                        emphasized
                    } else {
                        MaterialTheme.typography.labelMedium
                    },
                    color = content,
                    // Shown only when it fits whole (shownLabels): one line, never ellipsized.
                    softWrap = false,
                    maxLines = 1,
                    overflow = TextOverflow.Clip,
                    // Only the label is inset: the icon sits in the pill's straight middle.
                    modifier = Modifier.padding(horizontal = labelInset),
                )
            }
        }
        // The press ripple, alone clipped to the pill's capsule.
        Box(
            Modifier
                .matchParentSize()
                .clip(corners.capsule)
                .indication(interactions, LocalIndication.current),
        )
    }
}
