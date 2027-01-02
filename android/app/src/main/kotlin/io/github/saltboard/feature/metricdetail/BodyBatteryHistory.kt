// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.metricdetail

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import io.github.saltboard.R
import io.github.saltboard.core.metric.CaloriesView
import io.github.saltboard.core.metric.CompositionMetric
import io.github.saltboard.core.metric.DetailMetric
import io.github.saltboard.core.metric.DetailRange
import io.github.saltboard.core.metric.HistoryChart
import io.github.saltboard.core.ui.components.ConnectedChoiceRow
import java.time.LocalDate

/*
 * The Body Battery History card (docs/ux-metric-detail.md "Body Battery", #48): the daily high and
 * low as range bars, or the overnight charge per wake-up day as bars, chosen with a connected
 * button group. The charge comes from the daily summaries the card already loads (the `SLEEP`
 * events of `dailysummaries`), so the switch costs no request.
 */

/** What the Body Battery History chart shows. */
enum class BodyBatteryView {
    /** The day's highest and lowest value as a range bar (Garmin's daily summary). */
    DailyRange,

    /** The charge of the night that ends on the day, in points. */
    OvernightCharge,
}

/**
 * The choices of the History switches and of the calories, held by the screen so every day of the
 * pager shows the same series, and how to change them. Not kept on leaving the screen.
 */
internal class HistoryChoices(
    val composition: CompositionMetric,
    val onComposition: (CompositionMetric) -> Unit,
    val bodyBattery: BodyBatteryView,
    val onBodyBattery: (BodyBatteryView) -> Unit,
    val calories: CaloriesView,
    val onCalories: (CaloriesView) -> Unit,
)

/**
 * The Body Battery History card: [HistoryCard] with the Daily range · Overnight charge switch
 * when the loaded days carry an overnight charge ([MetricDetailMath.bodyBatteryViews]); [view] is
 * the switch's choice, [onView] changes it.
 */
@Composable
internal fun BodyBatteryHistoryCard(
    state: MetricDetailUiState,
    view: BodyBatteryView,
    onView: (BodyBatteryView) -> Unit,
    onRange: (DetailRange) -> Unit,
    onShowDay: (LocalDate) -> Unit,
) {
    val views = MetricDetailMath.bodyBatteryViews(state.history)
    val shown = if (view in views) view else BodyBatteryView.DailyRange
    val charge = shown == BodyBatteryView.OvernightCharge
    val shownState = if (charge) {
        state.copy(history = HistoryData(primary = state.history.charge))
    } else {
        state
    }
    val points = MetricDetailMath.series(
        DetailMetric.BodyBattery,
        shownState.history,
        state.date,
        state.range,
    )
    HistoryCard(
        state = shownState,
        points = points,
        hasValues = points.any { it.value != null },
        onRange = onRange,
        onShowDay = onShowDay,
        switch = {
            if (views.isNotEmpty()) {
                ConnectedChoiceRow(views, shown, { bodyBatteryViewLabel(it) }, onView)
            }
        },
        chart = if (charge) HistoryChart.Bars else HistoryChart.RangeBars,
        name = if (charge) stringResource(R.string.metric_bb_charge_series) else null,
    )
}

@Composable
private fun bodyBatteryViewLabel(view: BodyBatteryView): String = stringResource(
    when (view) {
        BodyBatteryView.DailyRange -> R.string.metric_bb_view_range
        BodyBatteryView.OvernightCharge -> R.string.metric_bb_view_charge
    },
)
