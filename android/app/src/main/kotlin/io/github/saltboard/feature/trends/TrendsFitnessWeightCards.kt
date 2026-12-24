// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.trends

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import io.github.saltboard.R
import io.github.saltboard.core.metric.DetailMetric
import io.github.saltboard.core.metric.FitnessCardModel
import io.github.saltboard.core.stats.Direction
import io.github.saltboard.core.ui.Format
import io.github.saltboard.core.ui.LocalUnitSystem
import io.github.saltboard.core.ui.components.FitnessCard
import io.github.saltboard.core.ui.components.LastWeighInLine
import io.github.saltboard.core.ui.components.fitnessChangeAmount
import io.github.saltboard.core.ui.components.lastWeighInText
import io.github.saltboard.core.ui.signedDecimal
import java.time.LocalDate

/**
 * The shared Fitness card (ux-fitness-metrics.md section 2.1): the VO2max change
 * is "this period vs the previous one"; each tile opens its detail.
 */
@Composable
internal fun TrendsFitnessCard(model: FitnessCardModel) {
    val open = LocalOpenMetric.current
    FitnessCard(
        model = model,
        changeText = { change, spoken ->
            if (change.direction == Direction.Same) {
                stringResource(R.string.fitness_change_same_short)
            } else {
                stringResource(
                    R.string.fitness_change_this_period,
                    fitnessChangeAmount(change, spoken),
                )
            }
        },
        onOpenVo2Max = open?.let { { it(DetailMetric.Vo2Max) } },
        onOpenFitnessAge = open?.let { { it(DetailMetric.FitnessAge) } },
    )
}

/**
 * The Weight card (docs/product.md, Trends): the period's latest weigh-in with its change and
 * average, or for a period without weigh-ins the latest one before it ([EarlierWeighInCard]).
 */
@Composable
internal fun WeightCard(summary: TrendsSummary) {
    val weight = summary.weight
    if (weight == null) {
        summary.earlierWeighIn?.let { EarlierWeighInCard(it, summary.today) }
        return
    }
    val units = LocalUnitSystem.current
    val unit = units.weightUnit.symbol
    TrendCard(
        title = stringResource(R.string.trends_weight_title),
        trailing = pluralText(R.plurals.trends_weigh_ins, weight.count, weight.count),
        metric = DetailMetric.Weight,
    ) {
        HeroValue(
            Format.weightMeasure(weight.latestKg, units).number,
            unit = unit,
            label = stringResource(R.string.trends_latest),
        )
        // Weight is neutral (health.md): arrow and number only, never a judgment color. The
        // change is a difference of weights, so it converts with the same factor.
        ChangeLine(weight.change, Reference.PeriodStart, onDate = weight.referenceDate) {
            signedDecimal(units.weight(it), " $unit")
        }
        if (weight.count >
            1
        ) {
            StatLine(
                stringResource(R.string.trends_period_average),
                Format.weight(weight.meanKg, units),
            )
        }
        weight.latestBodyFat?.let {
            StatLine(stringResource(R.string.trends_body_fat), "${Format.decimal(it)}%")
        }
    }
}

/**
 * The Weight card of a period without weigh-ins (#143), like Me's weight row: the latest
 * weigh-in before it, muted, with "Last weigh-in ‹date›" (the history icon when it is out of
 * date, so the state is never colour alone) and its body fat. No change and no average: the
 * weigh-in is not the period's.
 */
@Composable
private fun EarlierWeighInCard(weighIn: EarlierWeighIn, today: LocalDate) {
    val units = LocalUnitSystem.current
    TrendCard(title = stringResource(R.string.trends_weight_title), metric = DetailMetric.Weight) {
        HeroValue(
            Format.weightMeasure(weighIn.kg, units).number,
            unit = units.weightUnit.symbol,
            label = null,
            muted = true,
        )
        val spokenDate = lastWeighInText(weighIn.date, today, long = true)
        LastWeighInLine(
            lastWeighInText(weighIn.date, today),
            weighIn.outOfDate,
            MaterialTheme.typography.labelMedium,
            Modifier.semantics { contentDescription = spokenDate },
        )
        weighIn.bodyFat?.let {
            StatLine(stringResource(R.string.trends_body_fat), "${Format.decimal(it)}%")
        }
    }
}
