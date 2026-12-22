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
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.unit.dp
import io.github.saltboard.R
import io.github.saltboard.core.metric.DetailMetric
import io.github.saltboard.core.ui.Format
import io.github.saltboard.core.ui.art.MetricGlyph
import io.github.saltboard.core.ui.chart.SaltboardStackSegment
import io.github.saltboard.core.ui.chart.SaltboardStackedBar
import io.github.saltboard.core.ui.components.SaltboardCard
import io.github.saltboard.core.ui.components.TrendChevron
import io.github.saltboard.core.ui.components.viewTrendClickable
import io.github.saltboard.core.ui.theme.SaltboardSpacing
import io.github.saltboard.core.ui.theme.SaltboardTheme
import io.github.saltboard.core.ui.theme.metricNumber
import io.github.saltboard.core.ui.theme.tabularNumbers

/**
 * Below the fold (docs/ux-home.md section 5.6): Body Battery charged / drained / high–low, then the stress
 * proportion bar. Two clickable halves open the Body Battery and the Stress details.
 */
@Composable
internal fun BodyBatteryStressCard(
    model: BodyBatteryStressModel,
    onOpen: (DetailMetric) -> Unit = {},
) {
    val bb = model.bodyBattery
    val stress = model.stress?.takeIf { it.restPercent != null }
    val spoken = bodyBatteryDescription(bb)
    SaltboardCard {
        Column(Modifier.padding(vertical = SaltboardSpacing.xs)) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .viewTrendClickable(MaterialTheme.shapes.large) {
                        onOpen(DetailMetric.BodyBattery)
                    }
                    .padding(
                        horizontal = SaltboardSpacing.cardPadding,
                        vertical = SaltboardSpacing.xs,
                    )
                    // After the click, which it would clear: the figures are read once, in words.
                    .clearAndSetSemantics { contentDescription = spoken },
                verticalArrangement = Arrangement.spacedBy(SaltboardSpacing.s),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        MetricGlyph.BodyBattery.duo,
                        contentDescription = null,
                        tint = SaltboardTheme.colors.seriesBattery,
                        modifier = Modifier.size(20.dp),
                    )
                    Spacer(Modifier.width(SaltboardSpacing.xs))
                    Text(
                        stringResource(R.string.today_bb_stress_title),
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.weight(1f),
                    )
                    TrendChevron()
                }
                if (bb != null) {
                    Row(horizontalArrangement = Arrangement.spacedBy(SaltboardSpacing.l)) {
                        bb.charged?.let {
                            BigStat(
                                stringResource(R.string.today_bb_charged),
                                "+${Format.integer(it)}",
                            )
                        }
                        bb.drained?.let {
                            BigStat(
                                stringResource(R.string.today_bb_drained),
                                "−${Format.integer(it)}",
                            )
                        }
                        if (bb.high != null && bb.low != null) {
                            BigStat(
                                stringResource(R.string.today_bb_high_low),
                                "${Format.integer(bb.high)} / ${Format.integer(bb.low)}",
                            )
                        }
                    }
                }
            }
            if (stress != null) StressSplit(stress) { onOpen(DetailMetric.Stress) }
        }
    }
}

/** "Body Battery & stress, Charged 60, Drained 45, highest 88, lowest 31": all this half shows. */
@Composable
private fun bodyBatteryDescription(tile: BodyBatteryTile?): String = listOfNotNull(
    stringResource(R.string.today_bb_stress_title),
    tile?.charged?.let { "${stringResource(R.string.today_bb_charged)} ${Format.integer(it)}" },
    tile?.drained?.let { "${stringResource(R.string.today_bb_drained)} ${Format.integer(it)}" },
    spokenHighLow(tile?.high, tile?.low),
).joinToString(", ")

/** The day's Body Battery range for screen readers, "highest 88, lowest 31"; null without both. */
@Composable
internal fun spokenHighLow(high: Int?, low: Int?): String? = if (high != null && low != null) {
    stringResource(R.string.today_bb_high_low_spoken, Format.integer(high), Format.integer(low))
} else {
    null
}

@Composable
private fun BigStat(label: String, value: String) {
    Column(verticalArrangement = Arrangement.spacedBy(SaltboardSpacing.numberToLabel)) {
        Text(
            label,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(value, style = MaterialTheme.typography.headlineSmall.metricNumber(), maxLines = 1)
    }
}

@Composable
private fun StressSplit(stress: StressTile, onClick: () -> Unit) {
    val rest = stress.restPercent ?: return
    val low = stress.lowPercent ?: 0.0
    val medium = stress.mediumPercent ?: 0.0
    val high = stress.highPercent ?: 0.0
    val colors = MaterialTheme.colorScheme
    val battery = SaltboardTheme.colors.seriesBattery
    val warn = SaltboardTheme.colors.seriesIntensity
    val line = stringResource(
        R.string.today_stress_line,
        Format.integer(rest),
        Format.integer(low),
        Format.integer(medium),
        Format.integer(high),
    )
    Column(
        Modifier
            .fillMaxWidth()
            .viewTrendClickable(MaterialTheme.shapes.large, onClick)
            .padding(horizontal = SaltboardSpacing.cardPadding, vertical = SaltboardSpacing.xs)
            // After the click, which it would clear: the line is read once.
            .clearAndSetSemantics { contentDescription = line },
        verticalArrangement = Arrangement.spacedBy(SaltboardSpacing.xs),
    ) {
        SaltboardStackedBar(
            listOf(
                SaltboardStackSegment(rest, battery),
                SaltboardStackSegment(low, lerp(battery, colors.surface, 0.45f)),
                SaltboardStackSegment(medium, warn),
                SaltboardStackSegment(high, SaltboardTheme.colors.seriesCalories),
            ),
            height = 10.dp,
        )
        Text(
            line,
            style = MaterialTheme.typography.labelMedium.tabularNumbers(),
            color = colors.onSurfaceVariant,
        )
    }
}
