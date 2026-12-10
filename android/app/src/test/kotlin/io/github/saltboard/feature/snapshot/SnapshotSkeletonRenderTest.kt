// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.snapshot

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import io.github.saltboard.core.time.SnapshotWindow
import io.github.saltboard.core.ui.theme.SaltboardTheme
import java.time.LocalDate
import java.time.LocalTime
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Each Snapshot card's skeleton has the height of the card it stands for (docs/ux-empty-states.md
 * §2, no layout jump when the card arrives): the real cards are rendered with synthetic models in
 * the layout the skeletons draw (Fitness: VO2max with its last change and estimate beside the
 * fitness age; Sleep: a full window; Recovery: resting HR with a direction beside HRV with its
 * status; Weight: out of date with body fat and the hint) and measured against their skeletons.
 * Each loading card is one TalkBack node.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(
    sdk = [35],
    qualifiers = "w600dp-h2400dp-mdpi",
    application = android.app.Application::class,
)
class SnapshotSkeletonRenderTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val today = LocalDate.parse("2026-03-15")
    private val chart = ChartSeries(
        (0L..11L).map { ChartPoint(today.withDayOfMonth(1).minusMonths(11 - it), 50.0 + it) },
        band = 48.0..52.0,
    )

    private fun model(
        fitness: CardLoad<FitnessRow> = CardLoad.Loading,
        sleep: CardLoad<SleepCard> = CardLoad.Loading,
        recovery: CardLoad<RecoveryRow> = CardLoad.Loading,
        weight: WeightCard? = null,
    ) = SnapshotModel(
        window = SnapshotWindow.MONTHS,
        fitness = fitness,
        sleep = sleep,
        recovery = recovery,
        weight = weight,
        hotSeason = false,
        chartSpan = ChartSpan.MONTHS_12,
    )

    private val fitness = FitnessRow(
        vo2 = Vo2MaxTile(
            latest = 48,
            latestDate = today.minusDays(3),
            fromRun = true,
            step = Vo2Step(47, 48, today.minusDays(20)),
            unchangedSince = null,
            stale = false,
            direction = null,
            directionSince = today.minusDays(90),
            chart = chart,
        ),
        vo2Never = false,
        fitnessAge = FitnessAgeTile(
            age = 35,
            startAge = 36,
            startDate = today.minusDays(90),
            actualAge = 41,
        ),
    )

    private val sleep = SleepCard(
        validity = Validity(28, 20, ValidityState.OK),
        meanSeconds = 7 * 3600.0,
        direction = Direction(DirectionKind.UP, 25 * 60.0),
        nights = 28,
        longNights = 17,
        scoreMean = 80.0,
        scoreDirection = Direction(DirectionKind.SAME, 1.0),
        timing = SleepTiming(LocalTime.of(23, 10), LocalTime.of(6, 40), 20),
        hotSeasonNote = false,
        chart = chart,
    )

    private val recovery = RecoveryRow(
        restingHr = RestingHrTile(
            validity = Validity(28, 20, ValidityState.OK),
            meanBpm = 52.0,
            direction = Direction(DirectionKind.UP, 4.0, today.minusDays(9)),
            hotSeasonNote = false,
            chart = chart,
        ),
        hrv = HrvTile(
            weeklyAvg = 50,
            status = "BALANCED",
            statusSince = today.minusDays(40),
            statusDays = 25,
            windowDays = 30,
            chart = chart,
        ),
    )

    private val weight = WeightCard(
        latest = WeighIn(today.minusDays(40), 80.4),
        bodyFatPercent = 25.1,
        state = WeightState.OutOfDate,
        points = emptyList(),
    )

    @Test
    fun theFitnessSkeletonHasTheCardsHeight() = assertSameHeight(
        real = { SnapshotFitnessCard(model(fitness = CardLoad.Ready(fitness)), today, null) },
        skeleton = { SnapshotFitnessCard(model(), today, null) },
        loading = "Loading fitness",
    )

    @Test
    fun theSleepSkeletonHasTheCardsHeight() = assertSameHeight(
        real = { SnapshotSleepCard(model(sleep = CardLoad.Ready(sleep)), today, null) },
        skeleton = { SnapshotSleepCard(model(), today, null) },
        loading = "Loading sleep",
    )

    @Test
    fun theRecoverySkeletonHasTheCardsHeight() = assertSameHeight(
        real = {
            SnapshotRecoveryCard(model(recovery = CardLoad.Ready(recovery)), today, null) {}
        },
        skeleton = { SnapshotRecoveryCard(model(), today, null) {} },
        loading = "Loading recovery",
    )

    @Test
    fun theWeightSkeletonHasTheOutOfDateCardsHeight() = assertSameHeight(
        real = { SnapshotWeightCard(model(weight = weight), today, null) {} },
        skeleton = {
            val loading = WeightCard(null, null, WeightState.Loading, emptyList())
            SnapshotWeightCard(model(weight = loading), today, null) {}
        },
        loading = "Loading weight",
    )

    /** Renders [real] above [skeleton] at the window's width and compares their heights. */
    private fun assertSameHeight(
        real: @Composable () -> Unit,
        skeleton: @Composable () -> Unit,
        loading: String,
    ) {
        compose.setContent {
            SaltboardTheme(darkTheme = false, dynamicColor = false) {
                Column(Modifier.fillMaxWidth()) {
                    Box(Modifier.fillMaxWidth().testTag(REAL)) { real() }
                    Box(Modifier.fillMaxWidth().testTag(SKELETON)) { skeleton() }
                }
            }
        }
        compose.waitForIdle()
        val realHeight = height(REAL)
        val skeletonHeight = height(SKELETON)
        assertEquals(loading, realHeight, skeletonHeight, 1f)
        compose.onNodeWithContentDescription(loading).assertExists()
    }

    private fun height(tag: String): Float =
        compose.onNodeWithTag(tag, useUnmergedTree = true).fetchSemanticsNode().boundsInRoot.height

    private companion object {
        const val REAL = "real"
        const val SKELETON = "skeleton"
    }
}
