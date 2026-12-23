// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.today

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyItemScope
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import io.github.saltboard.R
import io.github.saltboard.core.metric.DetailMetric
import io.github.saltboard.core.ui.LocalShowWeight
import io.github.saltboard.core.ui.components.DataSourceLine
import io.github.saltboard.core.ui.components.FailedCard
import io.github.saltboard.core.ui.components.loadingCard
import io.github.saltboard.core.ui.openGarminConnectApp
import io.github.saltboard.core.ui.theme.SaltboardSpacing
import java.time.LocalTime

/** What the cards of a day open and do. */
internal class DayActions(
    val open: (DetailMetric) -> Unit,
    val activity: ActivityActions,
    val refresh: () -> Unit,
    val today: () -> Unit,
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
 * The day's cards in the fixed order of docs/ux-home.md section 4: the steps, the hint or the day's
 * activity, Body Battery and intensity, calories, sleep, the vitals, the heart rate, Body Battery
 * change and stress, and the quiet rows. The cards up to the vitals are always drawn
 * (docs/ux-empty-states.md section 4); a whole-day hint card of [dayState] stands in for the
 * sleep card.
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
    val showWeight = LocalShowWeight.current
    val sourceStatus = daySourceStatus(state, dayState)
    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize(),
        contentPadding = dayListPadding(),
        verticalArrangement = Arrangement.spacedBy(DAY_CARD_GAP),
    ) {
        item(key = "source") { DataSourceLine(sourceStatus, actions.refresh) }
        // Update recommended / available (ADR 0011): on today's page only, above the day's cards.
        if (day.isToday && updateBanner != null) {
            item(key = "update") { Box(Modifier.moving(this)) { updateBanner() } }
        }
        steps(day)
        hint(day)
        activity(day)
        item(key = "body-battery-intensity") {
            EnergyAndIntensityRow(
                model.bodyBattery,
                model.intensity,
                PairDay(day.isToday, now),
                day.missing,
                actions.open,
                Modifier.moving(this),
                model.loading,
            )
        }
        calories(day)
        sleep(day)
        item(key = "vitals") {
            Box(Modifier.moving(this)) {
                if (DayTile.Vitals in model.loading) {
                    val label = stringResource(R.string.today_loading_vitals)
                    VitalsSkeleton(Modifier.loadingCard(label))
                } else {
                    val insight = model.insights.vitals
                    VitalsRow(model.vitals, actions.open, day.missing, day.isToday, insight)
                }
            }
        }
        section(
            "hr",
            day.shown(model.heartRate),
            R.string.today_hr_title,
            actions.refresh,
            loading = { HeartRateSkeleton(day.isToday, it) },
        ) { hr, modifier -> HeartRateCard(hr, day.isToday, actions.open, modifier) }
        section(
            "bb-stress",
            day.shown(model.bodyBatteryStress),
            R.string.today_bb_stress_title,
            actions.refresh,
            loading = { ChangeAndStressSkeleton(day.isToday, it) },
        ) { both, modifier -> ChangeAndStressRow(both, day.isToday, actions.open, modifier) }
        quietRows(day, showWeight)
        item(key = "disclaimer") {
            Text(
                stringResource(R.string.today_disclaimer),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.moving(this).fillMaxWidth().padding(top = SaltboardSpacing.xs),
            )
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
        )
    }
}

/** The one hint card of the day, right under the steps, where it explains the screen. */
private fun LazyListScope.hint(day: DayView) {
    val hint = day.dayState.hint ?: return
    item(key = "hint") {
        val context = LocalContext.current
        DayHintCard(
            hint = hint,
            date = day.state.date,
            rateLimitedUntilMillis =
                (day.dayState as? DayDataState.RateLimitedNoCache)?.retryAtMillis,
            onOpenGarminConnect = { openGarminConnectApp(context) },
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

        else -> section(
            "activities",
            activities,
            R.string.today_activities_title,
            day.actions.refresh,
            loading = { ActivitySkeleton(it) },
        ) { rows, modifier ->
            val insight = day.model.insights.activity
            ActivityCard(rows, day.actions.activity, modifier, insight = insight)
        }
    }
}

private fun LazyListScope.calories(day: DayView) = item(key = "calories") {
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

        SleepSlot.MorningCard -> item(key = "sleep") {
            val context = LocalContext.current
            Box(Modifier.moving(this)) { SleepNotSyncedCard { openGarminConnectApp(context) } }
        }

        SleepSlot.Skeleton -> item(key = "sleep") { SleepSkeleton(Modifier.moving(this)) }

        SleepSlot.NoSleep -> item(key = "sleep") {
            Box(Modifier.moving(this)) { NoSleepCard(day.isToday, day.actions.open) }
        }

        SleepSlot.Card -> section(
            "sleep",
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
 * Blood oxygen, weight, VO2max and fitness age. They have no skeleton: nothing but each other and
 * the disclaimer stands under them, and a device may have none of them.
 */
private fun LazyListScope.quietRows(day: DayView, showWeight: Boolean) {
    val open = day.actions.open
    val refresh = day.actions.refresh
    val spo2 = day.shown(day.model.spo2)
    section("spo2", spo2, R.string.metric_title_spo2, refresh) { value, modifier ->
        Box(modifier) { Spo2Row(value, open) }
    }
    if (showWeight) {
        val weight = day.shown(day.model.weight)
        section("weight", weight, R.string.today_weight_title, refresh) { value, modifier ->
            Box(modifier) { WeightRow(value, day.state.today, open) }
        }
    }
    val fitness = day.shown(day.state.fitness)
    section("fitness", fitness, R.string.fitness_card_title, refresh) { value, modifier ->
        FitnessRows(value, open, modifier)
    }
}

/**
 * One card of the list at [key]: its skeleton while it loads ([loading]; null: nothing), "Couldn't
 * load" with Retry when its own request failed, nothing without data. It takes its place with a fade
 * and the cards under it move, so nothing jumps.
 */
private fun <T> LazyListScope.section(
    key: String,
    section: Section<T>,
    titleRes: Int,
    onRetry: () -> Unit,
    loading: (@Composable (Modifier) -> Unit)? = null,
    content: @Composable (T, Modifier) -> Unit,
) {
    when (section) {
        Section.Hidden -> Unit

        Section.Loading -> if (loading != null) item(key = key) { loading(Modifier.moving(this)) }

        is Section.Failed -> item(key = key) {
            Box(Modifier.moving(this)) { FailedCard(stringResource(titleRes), onRetry) }
        }

        is Section.Shown -> item(key = key) { content(section.value, Modifier.moving(this)) }
    }
}

/** How a card of the list of [scope] comes, goes and moves when one above it changes. */
@Composable
private fun Modifier.moving(scope: LazyItemScope): Modifier {
    val motion = MaterialTheme.motionScheme
    return with(scope) {
        animateItem(
            fadeInSpec = motion.defaultEffectsSpec(),
            placementSpec = motion.defaultSpatialSpec(),
            fadeOutSpec = motion.defaultEffectsSpec(),
        )
    }
}

/** Between two cards, and between the tiles of a row: one rhythm for the whole page. */
internal val DAY_CARD_GAP = SaltboardSpacing.xs
