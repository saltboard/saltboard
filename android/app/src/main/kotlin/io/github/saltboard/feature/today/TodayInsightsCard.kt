// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.today

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.github.saltboard.R
import io.github.saltboard.core.ui.Format
import io.github.saltboard.core.ui.GuideNumbers
import io.github.saltboard.core.ui.theme.SaltboardSpacing
import io.github.saltboard.core.ui.theme.SaltboardTheme

@Composable
internal fun InsightsCard(insights: List<Insight>) {
    // Insights are messages, not metrics: secondaryContainer, extraLarge corners; icons keep their trend color.
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.extraLarge,
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.secondaryContainer,
            contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
        ),
    ) {
        Column(
            Modifier.padding(SaltboardSpacing.cardPadding),
            verticalArrangement = Arrangement.spacedBy(SaltboardSpacing.s),
        ) {
            insights.forEach { insight ->
                val colors = SaltboardTheme.colors
                val (icon, tint) = when (insight.severity) {
                    InsightSeverity.Attention -> Icons.Filled.Warning to colors.trendWarn
                    InsightSeverity.Positive -> Icons.Filled.CheckCircle to colors.trendGood
                    InsightSeverity.Info -> Icons.Filled.Info to colors.trendNeutral
                }
                Row(
                    Modifier.semantics(mergeDescendants = true) {
                    },
                    horizontalArrangement = Arrangement.spacedBy(SaltboardSpacing.s),
                ) {
                    Icon(
                        icon,
                        contentDescription = null,
                        tint = tint,
                        modifier = Modifier.size(20.dp),
                    )
                    Text(insightText(insight), style = MaterialTheme.typography.bodyMedium)
                }
            }
        }
    }
}

@Composable
private fun insightText(insight: Insight): String = when (insight.rule) {
    InsightRule.R1 -> stringResource(R.string.today_insight_r1)

    InsightRule.R2 -> stringResource(R.string.today_insight_r2)

    InsightRule.R3 ->
        stringResource(R.string.today_insight_r3, Format.integer(TodayInsights.SHORT_SLEEP_HOURS))

    InsightRule.R4 -> stringResource(R.string.today_insight_r4, GuideNumbers.sleepHours())

    InsightRule.R5 ->
        stringResource(R.string.today_insight_r5, GuideNumbers.weeklyIntensityMinutes())


    InsightRule.R6 -> minutesToGoText(insight.minutesToGo ?: 0)

    InsightRule.R7 -> stringResource(R.string.today_insight_r7)

    InsightRule.R8 -> stringResource(R.string.today_insight_r8)

    InsightRule.R10 -> stringResource(R.string.today_insight_r10)
}

/** "12 intensity minutes to go …", in the plural form of [minutes]. */
@Composable
private fun minutesToGoText(minutes: Int): String =
    pluralStringResource(
        R.plurals.today_insight_r6,
        minutes,
        minutes,
        GuideNumbers.weeklyIntensityMinutes(),
    )
