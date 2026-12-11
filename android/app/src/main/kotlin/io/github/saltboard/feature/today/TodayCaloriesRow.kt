// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.today

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.saltboard.R
import io.github.saltboard.core.metric.DetailMetric
import io.github.saltboard.core.ui.Format
import io.github.saltboard.core.ui.LocalUnitSystem
import io.github.saltboard.core.ui.chart.SaltboardStackSegment
import io.github.saltboard.core.ui.chart.SaltboardStackedBar
import io.github.saltboard.core.ui.components.numberWithUnit
import io.github.saltboard.core.ui.components.rememberCountUp
import io.github.saltboard.core.ui.components.viewTrendClickable
import io.github.saltboard.core.ui.spokenMeasure
import io.github.saltboard.core.ui.theme.SaltboardSpacing
import io.github.saltboard.core.ui.theme.SaltboardTheme
import io.github.saltboard.core.ui.theme.metricNumber
import io.github.saltboard.core.ui.theme.tabularNumbers
import io.github.saltboard.core.ui.vibe.MetricGlyph

/**
 * The hero's calories row (docs/ux-home.md section 5.2): flame + total + "Calories so far",
 * Distance at the end, each its own ≥ 48 dp clickable; then the active/resting bar (one hue, two
 * strengths) and its legend. Always drawn (docs/ux-empty-states.md section 4): an unknown value
 * shows "—" with no bar; 0 kcal on today shows a neutral track and the [caption].
 */
@Composable
internal fun CaloriesRow(
    hero: HeroModel,
    isToday: Boolean,
    onOpen: (DetailMetric) -> Unit,
    caption: CaloriesCaption?,
    spokenReason: String,
    countUp: Boolean = false,
) {
    val calories = hero.calories
    val shownTotal = rememberCountUp(calories?.total, countUp)
    val distance = hero.distanceMeters
    val coral = SaltboardTheme.colors.seriesCalories
    val restingColor = coral.copy(
        alpha = 0.35f,
    ).compositeOver(MaterialTheme.colorScheme.surfaceContainerHighest)
    val captionText = when (caption) {
        CaloriesCaption.AfterSync -> stringResource(R.string.today_calories_caption_after_sync)
        CaloriesCaption.RestingOnly -> stringResource(R.string.today_calories_caption_resting_only)
        null -> null
    }
    val missing = stringResource(R.string.today_value_missing)
    Column(
        Modifier.padding(horizontal = SaltboardSpacing.xxs),
        verticalArrangement = Arrangement.spacedBy(SaltboardSpacing.xs),
    ) {
        // SpaceBetween instead of a weighted spacer: a spacer weighted next to the calories group
        // takes half the free width and cuts "Calories so far" short. The distance is measured
        // first and the calories group gets everything that is left.
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            val label =
                stringResource(
                    if (isToday) R.string.today_calories_so_far else R.string.today_calories,
                )
            val description = when {
                calories == null -> stringResource(
                    R.string.today_a11y_value_missing,
                    label,
                    spokenReason,
                )

                calories.hasBar -> stringResource(
                    R.string.today_calories_a11y,
                    label,
                    Format.integer(calories.total),
                    Format.integer(calories.active),
                    Format.integer(calories.resting),
                )

                else -> stringResource(
                    R.string.today_calories_a11y_total,
                    label,
                    Format.integer(calories.total),
                )
            }
            val spoken = captionText?.let {
                stringResource(R.string.today_a11y_with_reason, description, "$it.")
            } ?: description
            Row(
                Modifier
                    .weight(1f, fill = false)
                    .viewTrendClickable(MaterialTheme.shapes.small, {
                        onOpen(DetailMetric.ActiveKcal)
                    })
                    .heightIn(min = 48.dp)
                    .semantics(mergeDescendants = true) { contentDescription = spoken },
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(SaltboardSpacing.xs),
            ) {
                Icon(
                    MetricGlyph.Calories.duo,
                    contentDescription = null,
                    tint = coral,
                    modifier = Modifier.size(20.dp),
                )
                val style = MaterialTheme.typography.titleLarge.metricNumber()
                // The label on its own line above the total, so a narrow row never squeezes it out.
                Column {
                    // Two lines at most: at 200 % font the label wraps instead of losing words.
                    Text(
                        label,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (calories == null) {
                        Text(
                            missing,
                            style = style,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                        )
                    } else {
                        Text(
                            numberWithUnit(
                                Format.integer(shownTotal ?: calories.total),
                                stringResource(R.string.unit_kcal),
                                style,
                            ),
                            style = style,
                            maxLines = 1,
                        )
                    }
                }
            }
            val units = LocalUnitSystem.current
            val distanceDescription = if (distance == null) {
                stringResource(
                    R.string.today_a11y_value_missing,
                    stringResource(R.string.today_hero_distance),
                    spokenReason,
                )
            } else {
                stringResource(
                    R.string.today_distance_a11y,
                    spokenMeasure(Format.longDistanceMeasure(distance, units)),
                )
            }
            Row(
                Modifier
                    // The minimum gap to the calories group, outside the touch target.
                    .padding(start = SaltboardSpacing.xs)
                    .viewTrendClickable(MaterialTheme.shapes.small, {
                        onOpen(DetailMetric.Distance)
                    })
                    .heightIn(min = 48.dp)
                    .semantics(mergeDescendants = true) {
                        contentDescription = distanceDescription
                    },
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(SaltboardSpacing.xs),
            ) {
                val style = MaterialTheme.typography.titleMedium.metricNumber()
                if (distance == null) {
                    Text(
                        missing,
                        style = style,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                    )
                } else {
                    val measure = Format.longDistanceMeasure(distance, units)
                    Text(
                        numberWithUnit(measure.number, measure.unit.symbol, style),
                        style = style,
                        maxLines = 1,
                    )
                }
                Text(
                    stringResource(R.string.today_hero_distance),
                    style = MaterialTheme.typography.labelMedium,
                    maxLines = 1,
                )
            }
        }
        val active = calories?.active
        val resting = calories?.resting
        if (calories != null && active != null && resting != null) {
            // Each part keeps a visible sliver (≈ 4 dp on a phone) even when it is tiny next to the other.
            val floor = calories.total * MIN_SEGMENT_FRACTION
            Box(Modifier.clearAndSetSemantics {}) {
                SaltboardStackedBar(
                    listOf(
                        SaltboardStackSegment(maxOf(active.toDouble(), floor), coral),
                        SaltboardStackSegment(maxOf(resting.toDouble(), floor), restingColor),
                    ),
                    height = 10.dp,
                )
            }
            // Start / end on one line; stacked at large font scales so the legend never truncates.
            val activeEntry = @Composable {
                LegendEntry(
                    coral,
                    Format.integer(active),
                    stringResource(R.string.today_calories_active),
                )
            }
            val restingEntry = @Composable {
                LegendEntry(
                    restingColor,
                    Format.integer(resting),
                    stringResource(R.string.today_calories_resting),
                )
            }
            if (isLargeFont()) {
                Column(
                    Modifier.clearAndSetSemantics {
                    },
                    verticalArrangement = Arrangement.spacedBy(SaltboardSpacing.xxs),
                ) {
                    activeEntry()
                    restingEntry()
                }
            } else {
                Row(
                    Modifier.fillMaxWidth().clearAndSetSemantics {
                    },
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    activeEntry()
                    restingEntry()
                }
            }
        } else if (calories != null && calories.total == 0) {
            // Nothing counted yet: a neutral track keeps the card's shape (ux-empty-states.md 4).
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(10.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.surfaceContainerHighest)
                    .clearAndSetSemantics {},
            )
        }
        if (captionText != null) {
            Text(
                captionText,
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.clearAndSetSemantics {},
            )
        }
    }
}

/** Below this share of the total a calories segment is widened, so it never disappears (≈ 4 dp of ~370 dp). */
private const val MIN_SEGMENT_FRACTION = 0.012

/** An 8 dp swatch, the number (onSurface, tabular) and the word (onSurfaceVariant). */
@Composable
private fun LegendEntry(color: Color, number: String, word: String) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(SaltboardSpacing.xs),
    ) {
        Box(Modifier.size(8.dp).clip(MaterialTheme.shapes.extraSmall).background(color))
        Text(number, style = MaterialTheme.typography.labelLarge.tabularNumbers())
        Text(
            word,
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/** Above this font scale the legends and the vitals row re-flow (docs/ux-home.md section 9). */
private const val LARGE_FONT_SCALE = 1.3f

@Composable
private fun isLargeFont(): Boolean = LocalDensity.current.fontScale >= LARGE_FONT_SCALE
