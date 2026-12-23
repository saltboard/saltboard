// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.today

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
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
import io.github.saltboard.core.metric.DetailRange
import io.github.saltboard.core.ui.DateSkeleton
import io.github.saltboard.core.ui.Format
import io.github.saltboard.core.ui.LocalShowWeight
import io.github.saltboard.core.ui.SourceStatus
import io.github.saltboard.core.ui.components.DataSourceLine
import io.github.saltboard.core.ui.components.FailedCard
import io.github.saltboard.core.ui.components.FitnessCard
import io.github.saltboard.core.ui.components.fitnessChangeText
import io.github.saltboard.core.ui.components.loadingCard
import io.github.saltboard.core.ui.openGarminConnectApp
import io.github.saltboard.core.ui.theme.SaltboardSpacing
import java.time.LocalTime

/**
 * The day's cards in the fixed order of docs/ux-home.md (D1): above the fold the hero, the
 * hint/sleep slot, the vitals row and the activities; below it the insights, heart rate, Body
 * Battery & stress, Fitness, more vitals and weight. The hero and the vitals row are always drawn
 * (docs/ux-empty-states.md section 4); a whole-day hint card of [dayState] stands in for the sleep
 * card.
 */
@Composable
internal fun DayCards(
    model: TodayModel,
    state: TodayUiState,
    dayState: DayDataState,
    now: LocalTime,
    animateFill: Boolean,
    countUp: Boolean,
    listState: LazyListState,
    sourceStatus: SourceStatus?,
    onOpen: (DetailMetric) -> Unit,
    onRefresh: () -> Unit,
    onOpenActivity: (Long) -> Unit,
    onToday: () -> Unit,
    updateBanner: (@Composable () -> Unit)? = null,
) {
    val isToday = state.isToday
    val context = LocalContext.current
    val showTonight = TodayModelBuilder.showTonightLine(isToday, now)
    val missing = missingReason(dayState, isToday)
    val hint = dayState.hint
    // Without data and without a cache, the parts below the fold that failed stay hidden (one hint
    // is enough).
    val unreachable = dayState.isUnreachable
    val showWeight = LocalShowWeight.current
    val motion = MaterialTheme.motionScheme
    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize(),
        contentPadding = dayListPadding(),
        verticalArrangement = Arrangement.spacedBy(SaltboardSpacing.cardGap),
    ) {
        item(key = "source") { DataSourceLine(sourceStatus, onRefresh) }
        // Update recommended / available (ADR 0011): on today's page only, above the day's cards.
        if (isToday && updateBanner != null) {
            item(key = "update") {
                Box(
                    Modifier.animateItem(
                        fadeInSpec = motion.defaultEffectsSpec(),
                        placementSpec = motion.defaultSpatialSpec(),
                        fadeOutSpec = motion.defaultEffectsSpec(),
                    ),
                ) { updateBanner() }
            }
        }
        item(key = "hero") {
            if (model.heroLoading) {
                HeroSkeleton(Modifier.loadingCard(stringResource(R.string.today_loading_hero)))
            } else {
                HeroCard(
                    model.hero,
                    isToday = isToday,
                    animateFill = animateFill,
                    onOpen = onOpen,
                    missing = missing,
                    caloriesCaption = caloriesCaption(dayState, model.hero.calories, isToday),
                    zeroDay = hint != null,
                    stepsSyncing = isToday && state.stepsSyncing,
                    countUp = countUp,
                )
            }
        }
        when (sleepSlot(model, dayState)) {
            SleepSlot.Hint -> item(key = "hint") {
                // Leaves with a fade + size change when a refresh brings the data
                // (ux-empty-states.md 3).
                DayHintCard(
                    hint = checkNotNull(hint),
                    date = state.date,
                    rateLimitedUntilMillis =
                        (dayState as? DayDataState.RateLimitedNoCache)?.retryAtMillis,
                    onOpenGarminConnect = { openGarminConnectApp(context) },
                    onRetry = onRefresh,
                    onToday = onToday,
                    modifier = Modifier.animateItem(
                        fadeInSpec = motion.defaultEffectsSpec(),
                        placementSpec = motion.defaultSpatialSpec(),
                        fadeOutSpec = motion.defaultEffectsSpec(),
                    ),
                )
            }

            SleepSlot.MorningCard -> item(key = "sleep-not-synced") {
                SleepNotSyncedCard { openGarminConnectApp(context) }
            }

            SleepSlot.Skeleton -> item(key = "sleep") {
                SleepSkeleton(Modifier.loadingCard(stringResource(R.string.today_loading_sleep)))
            }

            SleepSlot.NoSleep -> item(key = "sleep-none") { NoSleepCard(isToday, onOpen) }

            SleepSlot.Card -> section("sleep", model.sleep, R.string.today_sleep_title, onRefresh) {
                SleepCard(it, showTonight, onOpen)
            }
        }
        item(key = "vitals") {
            if (model.vitalsLoading) {
                VitalsSkeleton(Modifier.loadingCard(stringResource(R.string.today_loading_vitals)))
            } else {
                VitalsRow(model.vitals, onOpen, missing, isToday)
            }
        }
        val latest = state.latestActivity
        when {
            dayState == DayDataState.NewUser -> item(key = "activities-none") {
                NoActivitiesYetCard()
            }

            model.activities is Section.Loading -> item(key = "activities") {
                ActivitiesSkeleton(
                    Modifier.loadingCard(stringResource(R.string.today_loading_activities)),
                )
            }

            model.activities is Section.Hidden && latest != null -> item(key = "latest-activity") {
                ActivitiesCard(
                    listOf(latest.row),
                    onOpenActivity,
                    title = stringResource(R.string.today_latest_activity),
                    subtitle = latest.date
                        ?.let { Format.date(it, DateSkeleton.DAY_TITLE) }
                        .orEmpty(),
                    showDayInRow = true,
                )
            }

            unreachable && model.activities is Section.Failed -> Unit

            else -> section(
                "activities",
                model.activities,
                R.string.today_activities_title,
                onRefresh,
            ) {
                ActivitiesCard(it, onOpenActivity, totals = model.activityTotals)
            }
        }
        if (model.insights.isNotEmpty()) {
            item(key = "insights") { InsightsCard(model.insights) }
        }
        section("hr", model.heartRate.shownOnly(unreachable), R.string.today_hr_title, onRefresh) {
            HeartRateCard(it, onOpen)
        }
        section(
            "bb-stress",
            model.bodyBatteryStress.shownOnly(unreachable),
            R.string.today_bb_stress_title,
            onRefresh,
        ) {
            BodyBatteryStressCard(it, onOpen)
        }
        section(
            "fitness",
            state.fitness.shownOnly(unreachable),
            R.string.fitness_card_title,
            onRefresh,
        ) { fitness ->
            // Today opens the fitness details at 90D (ux-fitness-metrics.md section 2.1).
            FitnessCard(
                model = fitness,
                changeText = { change, spoken ->
                    fitnessChangeText(change, DetailRange.D90, spoken)
                },
                onOpenVo2Max = { onOpen(DetailMetric.Vo2Max) },
                onOpenFitnessAge = { onOpen(DetailMetric.FitnessAge) },
            )
        }
        section(
            "more-vitals",
            model.moreVitals.shownOnly(unreachable),
            R.string.today_more_vitals_title,
            onRefresh,
        ) {
            MoreVitalsCard(it, onOpen)
        }
        section(
            "weight",
            if (showWeight) model.weight.shownOnly(unreachable) else Section.Hidden,
            R.string.today_weight_title,
            onRefresh,
        ) {
            WeightCard(it, state.today, onOpen)
        }
        item(key = "disclaimer") {
            Text(
                stringResource(R.string.today_disclaimer),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().padding(top = SaltboardSpacing.xs),
            )
        }
    }
}

/**
 * This section, or hidden when it failed while the whole day is unreachable (the hint card
 * explains).
 */
private fun <T> Section<T>.shownOnly(unreachable: Boolean): Section<T> =
    if (unreachable && this is Section.Failed) Section.Hidden else this

private fun <T> androidx.compose.foundation.lazy.LazyListScope.section(
    key: String,
    section: Section<T>,
    titleRes: Int,
    onRetry: () -> Unit,
    content: @Composable (T) -> Unit,
) {
    when (section) {
        // Below the fold a card appears in its fixed slot once loaded; above the fold the
        // callers draw the card's own skeleton instead.
        Section.Loading, Section.Hidden -> Unit

        is Section.Failed -> item(key = key) { FailedCard(stringResource(titleRes), onRetry) }

        is Section.Shown -> item(key = key) { content(section.value) }
    }
}
