// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.today

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import io.github.saltboard.R
import io.github.saltboard.core.metric.DetailMetric
import io.github.saltboard.core.ui.Section
import io.github.saltboard.core.ui.art.BeachScene
import io.github.saltboard.core.ui.art.rememberBeachScene
import io.github.saltboard.core.ui.components.CARD_LIST_GAP
import io.github.saltboard.core.ui.components.DataSourceLine
import io.github.saltboard.core.ui.components.DisclaimerLine
import io.github.saltboard.core.ui.components.cardListPadding
import io.github.saltboard.core.ui.components.cardSection
import io.github.saltboard.core.ui.components.loadingCard
import io.github.saltboard.core.ui.components.moving
import io.github.saltboard.core.ui.components.saltboardButtonShapes
import io.github.saltboard.core.ui.haptics.linkOut
import io.github.saltboard.core.ui.openGarminConnectApp
import io.github.saltboard.data.model.TodayArrangement
import io.github.saltboard.data.model.TodayCard
import java.time.LocalTime

/** What the cards of a day open and do. */
internal class DayActions(
    val open: (DetailMetric) -> Unit,
    val activity: ActivityActions,
    val refresh: () -> Unit,
    val today: () -> Unit,
    /** Opens "Arrange Today". */
    val arrange: () -> Unit,
)

/** The shown day as its cards read it, decided once per composition of the page. */
private class DayView(
    val model: TodayModel,
    val state: TodayUiState,
    val dayState: DayDataState,
    val now: LocalTime,
    val motion: HeroMotion,
    val actions: DayActions,
) {
    val isToday: Boolean get() = state.isToday
    val missing: MissingReason = missingReason(dayState, state.isToday)

    /**
     * Without data and without a cache the cards that failed stay hidden: the one hint card says why
     * and has the one Retry.
     */
    fun <T> shown(section: Section<T>): Section<T> =
        if (dayState.isUnreachable && section is Section.Failed) Section.Hidden else section
}

/**
 * The day's cards: the steps, the hint and the day's activity, which always stay on top, then the
 * other cards as the person arranged them (docs/ux-home.md sections 4 and 4.1), the button to
 * arrange them and the disclaimer. Body Battery, intensity, calories and the vitals are drawn
 * without data too (docs/ux-empty-states.md section 4); a whole-day hint card of [dayState] stands
 * in for the sleep card.
 */
@Composable
internal fun DayCards(
    model: TodayModel,
    state: TodayUiState,
    dayState: DayDataState,
    now: LocalTime,
    motion: HeroMotion,
    listState: LazyListState,
    actions: DayActions,
    updateBanner: (@Composable () -> Unit)? = null,
) {
    val day = DayView(model, state, dayState, now, motion, actions)
    val sourceStatus = daySourceStatus(state, dayState)
    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize(),
        contentPadding = cardListPadding(),
        verticalArrangement = Arrangement.spacedBy(CARD_LIST_GAP),
    ) {
        item(key = "source") { DataSourceLine(sourceStatus, actions.refresh) }
        // Update recommended / available (ADR 0011): on today's page only, above the day's cards.
        if (day.isToday && updateBanner != null) {
            item(key = "update") { Box(Modifier.moving(this)) { updateBanner() } }
        }
        steps(day)
        hint(day)
        activity(day)
        state.arrangement?.rows.orEmpty().forEach { row -> cards(day, row) }
        item(key = "arrange") { ArrangeButton(actions.arrange, Modifier.moving(this)) }
        item(key = "disclaimer") {
            DisclaimerLine(Modifier.moving(this))
        }
    }
}

private fun LazyListScope.steps(day: DayView) = item(key = "hero") {
    if (DayTile.Steps in day.model.loading) {
        StepsSkeleton()
    } else {
        StepsCard(
            day.model.steps,
            day.actions.open,
            missing = day.missing,
            zeroDay = day.dayState.hint != null,
            syncing = day.isToday && day.state.stepsSyncing,
            motion = day.motion,
            // A day that is over looks the same whenever it is opened.
            beach = if (day.isToday) rememberBeachScene() else BeachScene.Day,
        )
    }
}

/** The one hint card of the day, right under the steps, where it explains the screen. */
private fun LazyListScope.hint(day: DayView) {
    val hint = day.dayState.hint ?: return
    item(key = "hint") {
        DayHintCard(
            hint = hint,
            date = day.state.date,
            rateLimitedUntilMillis =
                (day.dayState as? DayDataState.RateLimitedNoCache)?.retryAtMillis,
            onOpenGarminConnect = linkOut { openGarminConnectApp(it) },
            onRetry = day.actions.refresh,
            onToday = day.actions.today,
            // It leaves with a fade when a refresh brings the data (ux-empty-states.md section 3).
            modifier = Modifier.moving(this),
        )
    }
}

/**
 * The day's activity; today without one the latest of an earlier day, and a new user's card. A past
 * day without activities has no card.
 */
private fun LazyListScope.activity(day: DayView) {
    val latest = day.state.latestActivity
    val activities = day.shown(day.model.activities)
    when {
        day.dayState == DayDataState.NewUser -> item(key = "activities") {
            Box(Modifier.moving(this)) { NoActivitiesYetCard() }
        }

        activities is Section.Hidden && latest != null -> item(key = "activities") {
            ActivityCard(
                listOf(latest.row),
                day.actions.activity,
                Modifier.moving(this),
                latest = true,
            )
        }

        else -> cardSection(
            "activities",
            activities,
            R.string.nav_activities,
            day.actions.refresh,
            loading = { ActivitySkeleton(it) },
        ) { rows, modifier ->
            val insight = day.model.insights.activity
            ActivityCard(rows, day.actions.activity, modifier, insight = insight)
        }
    }
}

/** One [row] of [TodayArrangement.rows]. */
private fun LazyListScope.cards(day: DayView, row: List<TodayCard>) {
    when (row.first()) {
        TodayCard.BodyBattery, TodayCard.Intensity -> halves(day, row)
        TodayCard.Calories -> calories(day)
        TodayCard.Sleep -> sleep(day)
        TodayCard.Vitals -> vitals(day)
        TodayCard.HeartRate -> heartRate(day)
        TodayCard.ChangeAndStress -> changeAndStress(day)
        TodayCard.Spo2 -> spo2(day)
        TodayCard.NewVo2Max -> newVo2(day)
    }
}

/** The key names both halves in their order: "body-battery-intensity". */
private fun LazyListScope.halves(day: DayView, cards: List<TodayCard>) =
    item(key = cards.joinToString("-") { it.id }) {
        EnergyAndIntensityRow(
            day.model.bodyBattery,
            day.model.intensity,
            PairDay(day.isToday, day.now),
            day.missing,
            day.actions.open,
            Modifier.moving(this),
            day.model.loading,
            cards,
        )
    }

private fun LazyListScope.vitals(day: DayView) = item(key = TodayCard.Vitals.id) {
    val model = day.model
    Box(Modifier.moving(this)) {
        if (DayTile.Vitals in model.loading) {
            VitalsSkeleton(Modifier.loadingCard(stringResource(R.string.today_loading_vitals)))
        } else {
            val insight = model.insights.vitals
            VitalsRow(model.vitals, day.actions.open, day.missing, day.isToday, insight)
        }
    }
}

private fun LazyListScope.heartRate(day: DayView) = cardSection(
    TodayCard.HeartRate.id,
    day.shown(day.model.heartRate),
    R.string.today_hr_title,
    day.actions.refresh,
    loading = { HeartRateSkeleton(day.isToday, it) },
) { hr, modifier -> HeartRateCard(hr, day.isToday, day.actions.open, modifier) }

private fun LazyListScope.changeAndStress(day: DayView) = cardSection(
    TodayCard.ChangeAndStress.id,
    day.shown(day.model.bodyBatteryStress),
    R.string.today_bb_stress_title,
    day.actions.refresh,
    loading = { ChangeAndStressSkeleton(day.isToday, it) },
) { both, modifier -> ChangeAndStressRow(both, day.isToday, day.actions.open, modifier) }

private fun LazyListScope.calories(day: DayView) = item(key = TodayCard.Calories.id) {
    if (DayTile.Calories in day.model.loading) {
        CaloriesSkeleton(Modifier.moving(this))
    } else {
        val calories = day.model.calories
        CaloriesCard(
            calories,
            day.actions.open,
            Modifier.moving(this),
            isToday = day.isToday,
            caption = caloriesCaption(day.dayState, calories, day.isToday),
            missing = day.missing,
        )
    }
}

private fun LazyListScope.sleep(day: DayView) {
    when (sleepSlot(day.model, day.dayState)) {
        // The hint card under the steps says it.
        SleepSlot.Hint -> Unit

        SleepSlot.MorningCard -> item(key = TodayCard.Sleep.id) {
            Box(Modifier.moving(this)) {
                SleepNotSyncedCard(onOpenGarminConnect = linkOut { openGarminConnectApp(it) })
            }
        }

        SleepSlot.Skeleton -> item(key = TodayCard.Sleep.id) {
            SleepSkeleton(Modifier.moving(this))
        }

        SleepSlot.NoSleep -> item(key = TodayCard.Sleep.id) {
            Box(Modifier.moving(this)) { NoSleepCard(day.isToday, day.actions.open) }
        }

        SleepSlot.Card -> cardSection(
            TodayCard.Sleep.id,
            day.model.sleep,
            R.string.today_sleep_title,
            day.actions.refresh,
        ) { night, modifier ->
            SleepCard(
                night,
                day.actions.open,
                modifier,
                isToday = day.isToday,
                showTonight = TodayModelBuilder.showTonightLine(day.isToday, day.now),
                insight = day.model.insights.sleep,
            )
        }
    }
}

/**
 * Blood oxygen. It has no skeleton: a device may not measure it, and it arrives with the summary that
 * most cards around it wait for.
 */
private fun LazyListScope.spo2(day: DayView) = cardSection(
    TodayCard.Spo2.id,
    day.shown(day.model.spo2),
    R.string.metric_title_spo2,
    day.actions.refresh,
) { value, modifier -> Box(modifier) { Spo2Row(value, day.actions.open) } }

/** A new VO2max estimate, on its day. It has no skeleton: most days have none. */
private fun LazyListScope.newVo2(day: DayView) {
    val estimate = day.model.newVo2 ?: return
    item(key = TodayCard.NewVo2Max.id) {
        Box(Modifier.moving(this)) { NewVo2Row(estimate, day.actions.open) }
    }
}

/** The way to "Arrange Today", at the end of the cards on every day. */
@Composable
private fun ArrangeButton(onClick: () -> Unit, modifier: Modifier) {
    Box(modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        TextButton(onClick = onClick, shapes = saltboardButtonShapes()) {
            Text(stringResource(R.string.arrange_title), textAlign = TextAlign.Center)
        }
    }
}
