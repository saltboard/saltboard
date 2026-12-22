// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.today

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.saltboard.R
import io.github.saltboard.core.metric.DetailMetric
import io.github.saltboard.core.ui.CompactLayout
import io.github.saltboard.core.ui.Format
import io.github.saltboard.core.ui.art.MetricGlyph
import io.github.saltboard.core.ui.components.AutoSizeNumber
import io.github.saltboard.core.ui.components.ChangeDirection
import io.github.saltboard.core.ui.components.ChangeIndicator
import io.github.saltboard.core.ui.components.HrvStatus
import io.github.saltboard.core.ui.components.SaltboardCard
import io.github.saltboard.core.ui.components.TrendChevron
import io.github.saltboard.core.ui.components.numberWithUnit
import io.github.saltboard.core.ui.components.viewTrendClickable
import io.github.saltboard.core.ui.currentFontScale
import io.github.saltboard.core.ui.spokenBpm
import io.github.saltboard.core.ui.spokenWhole
import io.github.saltboard.core.ui.theme.SaltboardSpacing
import io.github.saltboard.core.ui.theme.SaltboardTheme
import io.github.saltboard.core.ui.theme.metricNumber
import io.github.saltboard.core.ui.windowWidthDp
import kotlin.math.abs

/** The three tiles of the vitals row, in order; the vitals skeleton lays out one block per tile. */
internal enum class VitalTile { RestingHr, Hrv, Stress }

/**
 * Vitals row (docs/ux-home.md section 5.4): resting HR, HRV and stress as equal tiles, each its own
 * clickable with a trend colour + arrow + word. All three tiles always stay
 * (docs/ux-empty-states.md section 4): a missing value shows "—" with the [missing] reason, and
 * still opens its metric. At large font scales the row becomes 2 + 1.
 */
@Composable
internal fun VitalsRow(
    vitals: VitalsModel,
    onOpen: (DetailMetric) -> Unit = {},
    missing: MissingReason = MissingReason.NoReading,
) {
    val tiles = VitalTile.entries
    val perRow = CompactLayout.gridColumns(tiles.size, windowWidthDp(), currentFontScale())
    // A part that failed reads "Not loaded" (or "Offline") instead of the day's reason.
    val failedReason = if (missing == MissingReason.Offline) missing else MissingReason.NotLoaded
    val reason = if (vitals.failed) failedReason else missing
    // "Resting HR" may need two lines in a narrow tile: then every tile's label takes two, so the
    // numbers stay aligned across the row.
    var labelLines by remember(LocalDensity.current.fontScale) { mutableIntStateOf(1) }
    Column(verticalArrangement = Arrangement.spacedBy(SaltboardSpacing.xs)) {
        tiles.chunked(perRow).forEach { row ->
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(SaltboardSpacing.xs),
            ) {
                row.forEach { tile ->
                    VitalTileContent(
                        tile,
                        vitals,
                        reason,
                        onOpen,
                        Modifier.weight(1f),
                        labelLines = labelLines,
                        onLabelLines = { labelLines = maxOf(labelLines, it) },
                    )
                }
                repeat(perRow - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

@Composable
private fun VitalTileContent(
    tile: VitalTile,
    vitals: VitalsModel,
    missing: MissingReason,
    onOpen: (DetailMetric) -> Unit,
    modifier: Modifier,
    labelLines: Int,
    onLabelLines: (Int) -> Unit,
) {
    when (tile) {
        VitalTile.RestingHr -> VitalCard(
            icon = MetricGlyph.HeartRate.mono,
            label = stringResource(R.string.today_vitals_rhr),
            value = vitals.restingHr?.let { Format.integer(it) },
            unit = stringResource(R.string.unit_bpm),
            spokenValue = vitals.restingHr?.let { spokenBpm(it) },
            missing = missing,
            onClick = { onOpen(DetailMetric.HeartRate) },
            labelLines = labelLines,
            onLabelLines = onLabelLines,
            modifier = modifier,
        ) { RestingHrTrend(vitals.restingHrTrend) }

        VitalTile.Hrv -> {
            val hrv = vitals.hrv
            val ms = (hrv?.lastNight ?: hrv?.weeklyAvg)?.let { Format.integer(it) }
            VitalCard(
                icon = MetricGlyph.Hrv.mono,
                label = stringResource(R.string.today_vitals_hrv),
                value = ms,
                unit = stringResource(R.string.unit_ms),
                spokenValue = ms?.let { spokenWhole(R.plurals.unit_spoken_ms, it) },
                missing = missing,
                onClick = { onOpen(DetailMetric.Hrv) },
                labelLines = labelLines,
                onLabelLines = onLabelLines,
                modifier = modifier,
            ) { if (hrv != null) HrvStatus(hrv.status) }
        }

        VitalTile.Stress -> {
            val stress = vitals.stress
            VitalCard(
                icon = MetricGlyph.Stress.mono,
                label = stringResource(R.string.today_vitals_stress),
                value = stress?.let { Format.integer(it.average) },
                unit = stringResource(R.string.today_unit_avg),
                spokenValue = stress?.let {
                    "${stringResource(R.string.trends_average)} ${Format.integer(it.average)}"
                },
                missing = missing,
                onClick = { onOpen(DetailMetric.Stress) },
                labelLines = labelLines,
                onLabelLines = onLabelLines,
                modifier = modifier,
            ) { if (stress != null) StressTrend(stress) }
        }
    }
}

/**
 * One vitals tile; a null [value] shows "—" (no unit) with the [missing] reason line under it.
 *
 * @param spokenValue the [value] as TalkBack reads it, with its unit in words.
 * @param labelLines lines the label takes (1 or 2), shared by the row so the numbers line up.
 * @param onLabelLines reports how many lines this tile's label needs.
 */
@Composable
private fun VitalCard(
    icon: ImageVector,
    label: String,
    value: String?,
    unit: String,
    spokenValue: String?,
    missing: MissingReason,
    onClick: () -> Unit,
    modifier: Modifier,
    labelLines: Int = 1,
    onLabelLines: (Int) -> Unit = {},
    context: @Composable () -> Unit,
) {
    val reason = reasonText(missing)
    val spoken = stringResource(R.string.today_a11y_value_missing, label, spokenReasonText(missing))
    SaltboardCard(modifier = modifier.viewTrendClickable(MaterialTheme.shapes.large, onClick)) {
        Column(
            Modifier
                .padding(SaltboardSpacing.s)
                .then(
                    if (value == null) {
                        Modifier.clearAndSetSemantics { contentDescription = spoken }
                    } else {
                        Modifier.semantics(mergeDescendants = true) {}
                    },
                ),
            verticalArrangement = Arrangement.spacedBy(SaltboardSpacing.xxs),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(SaltboardSpacing.xxs),
            ) {
                Icon(
                    icon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp),
                )
                // Whole words on up to two lines ("Resting HR"), never "Restin…".
                Text(
                    label,
                    style = headingLabel(),
                    minLines = labelLines,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    onTextLayout = { onLabelLines(it.lineCount) },
                    modifier = Modifier.weight(1f, fill = false),
                )
                TrendChevron(14.dp)
            }
            val style = MaterialTheme.typography.headlineSmall.metricNumber()
            if (value == null) {
                Text(
                    stringResource(R.string.today_value_missing),
                    style = style,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    reason,
                    style = headingLabel(),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                AutoSizeNumber(
                    numberWithUnit(
                        value,
                        unit,
                        style,
                        unitStyle = MaterialTheme.typography.labelMedium,
                    ),
                    style = style,
                    // The unit in words, never the symbol (#285).
                    modifier = Modifier.clearAndSetSemantics {
                        contentDescription = spokenValue ?: value
                    },
                )
                context()
            }
        }
    }
}

private fun Trend.changeDirection(): ChangeDirection = when (direction) {
    TrendDirection.Up -> ChangeDirection.Up
    TrendDirection.Down -> ChangeDirection.Down
    TrendDirection.Same -> ChangeDirection.Same
}

@Composable
private fun Trend.color(): Color = when (favorable) {
    true -> SaltboardTheme.colors.trendGood
    false -> SaltboardTheme.colors.trendWarn
    null -> SaltboardTheme.colors.trendNeutral
}

/** `labelMedium` wrapping whole words evenly (`LineBreak.Heading`) instead of filling the line. */
@Composable
private fun headingLabel(): TextStyle =
    MaterialTheme.typography.labelMedium.copy(lineBreak = LineBreak.Heading)

/** `↓ 3 below usual` / `→ about usual` / `↑ 5 above usual` (health.md section 2: arrow + number + word). */
@Composable
private fun RestingHrTrend(trend: Trend?) {
    if (trend == null) return
    val amount = Format.integer(abs(trend.delta))
    val text = when (trend.direction) {
        TrendDirection.Up -> stringResource(R.string.today_vitals_above_usual, amount)
        TrendDirection.Down -> stringResource(R.string.today_vitals_below_usual, amount)
        TrendDirection.Same -> stringResource(R.string.today_vitals_about_usual)
    }
    ChangeIndicator(trend.changeDirection(), text, trend.color())
}

/**
 * The band on one line and how it compares with the usual on the next (`Medium` / `↑ above usual`):
 * in a third of the screen "Medium, above usual" broke after the comma or mid-phrase.
 */
@Composable
private fun StressTrend(stress: StressTile) {
    val band = stressBandLabel(stress.band)
    Text(
        band,
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
    )
    val trend = stress.trend ?: return
    val text = when (trend.direction) {
        TrendDirection.Up -> stringResource(R.string.today_vitals_trend_above)
        TrendDirection.Down -> stringResource(R.string.today_vitals_trend_below)
        TrendDirection.Same -> stringResource(R.string.today_vitals_trend_usual)
    }
    ChangeIndicator(trend.changeDirection(), text, trend.color())
}

@Composable
private fun stressBandLabel(band: StressBand): String = stringResource(
    when (band) {
        StressBand.Rest -> R.string.today_stress_rest
        StressBand.Low -> R.string.today_stress_low
        StressBand.Medium -> R.string.today_stress_medium
        StressBand.High -> R.string.today_stress_high
    },
)
