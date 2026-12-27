// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.metricdetail

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.unit.dp
import io.github.saltboard.R
import io.github.saltboard.core.metric.DetailMetric
import io.github.saltboard.core.ui.art.MetricIcon
import io.github.saltboard.core.ui.art.glyph
import io.github.saltboard.core.ui.components.saltboardShape
import io.github.saltboard.core.ui.theme.SaltboardShape
import io.github.saltboard.core.ui.theme.SaltboardSpacing
import io.github.saltboard.core.ui.theme.metricNumber

/**
 * The head of a metric's page: the metric's glyph, the [DetailHero] of its kind and, when the
 * Weight hero's backwards search failed, its Retry ([onRetryWeighIn]) at the end. Retry is its own
 * button beside the hero's merged node, and no taller than the hero, so the hero keeps its height.
 */
@Composable
internal fun HeroRow(state: MetricDetailUiState, onRetryWeighIn: () -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(SaltboardSpacing.m),
    ) {
        HeroGlyph(state.metric)
        Box(Modifier.weight(1f)) {
            when {
                state.metric.isFitnessEstimate -> FitnessHero(state)
                state.metric == DetailMetric.BodyBattery -> BodyBatteryHero(state)
                else -> DailyHero(state)
            }
        }
        if (state.weightHeroLine == WeightHeroLine.Failed) WeighInRetryButton(onRetryWeighIn)
    }
}

/**
 * The metric's icon (design.md 10.1) at the start of the hero: the duo-tone glyph in
 * `onSecondaryContainer` on a 48 dp `Cookie9Sided` in `secondaryContainer`, like the activity
 * glyph. Decorative: the hero's own description names the metric.
 */
@Composable
private fun HeroGlyph(metric: DetailMetric) {
    Box(
        Modifier
            .size(48.dp)
            .clip(saltboardShape(SaltboardShape.Cookie9))
            .background(MaterialTheme.colorScheme.secondaryContainer),
        contentAlignment = Alignment.Center,
    ) {
        MetricIcon(metric.glyph, tint = MaterialTheme.colorScheme.onSecondaryContainer, duo = true)
    }
}

/**
 * The value of the shown day and its lines ([content]: a [HeroValue], then [HeroNote]s or a change)
 * as one polite live region that reads [spoken]: the symbols of its children are never read (#278).
 * A button beside it ([action]) keeps its own TalkBack stop.
 */
@Composable
internal fun DetailHero(
    spoken: String,
    action: @Composable () -> Unit = {},
    content: @Composable () -> Unit,
) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom) {
        Column(
            Modifier.weight(1f).clearAndSetSemantics {
                liveRegion = LiveRegionMode.Polite
                contentDescription = spoken
            },
            verticalArrangement = Arrangement.spacedBy(SaltboardSpacing.numberToLabel),
        ) { content() }
        action()
    }
}

/**
 * The large number of the hero in [color], or `—` without one ([value] null), with its unit or its
 * time ([beside]). An unknown or an out-of-date value is [muted]: never a value of today.
 */
@Composable
internal fun HeroValue(
    value: String?,
    beside: String?,
    muted: Boolean = false,
    color: Color = MaterialTheme.colorScheme.onSurface,
) {
    Row(horizontalArrangement = Arrangement.spacedBy(SaltboardSpacing.xxs)) {
        Text(
            value ?: stringResource(R.string.today_value_missing),
            style = MaterialTheme.typography.displaySmall.metricNumber(),
            color = if (value == null || muted) {
                MaterialTheme.colorScheme.onSurfaceVariant
            } else {
                color
            },
            modifier = Modifier.alignByBaseline(),
        )
        beside?.takeIf { value != null }?.let {
            Text(
                it,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.alignByBaseline(),
            )
        }
    }
}

/** A quiet line under the number. */
@Composable
internal fun HeroNote(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}
