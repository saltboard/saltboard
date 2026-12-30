// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.metricdetail

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import io.github.saltboard.R
import io.github.saltboard.core.metric.DetailMetric
import io.github.saltboard.core.metric.DetailRange
import io.github.saltboard.core.ui.DateSkeleton
import io.github.saltboard.core.ui.Format
import io.github.saltboard.core.ui.theme.SaltboardTheme
import java.time.LocalDate
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/**
 * The VO2max detail hero on Robolectric (docs/ux-fitness-metrics.md sections 3 and 6): it shows
 * the last integer change and the estimate's age with short dates, TalkBack reads them with long
 * dates, and the info button appears only while the estimate is stale. Synthetic data only.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = android.app.Application::class)
class FitnessHeroTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val today = LocalDate.parse("2026-12-05")

    private fun string(id: Int, vararg args: Any): String =
        RuntimeEnvironment.getApplication().getString(id, *args)

    private fun short(date: String) = Format.date(LocalDate.parse(date), DateSkeleton.DAY_MONTH)

    private fun long(date: String) = Format.date(LocalDate.parse(date), DateSkeleton.DAY_MONTH_LONG)

    /** Running estimates: Garmin's integer per date, with a precise value just above it. */
    private fun show(vararg estimates: Pair<String, Int>) {
        val history = HistoryData(
            primary = estimates.associate { LocalDate.parse(it.first) to it.second + 0.2 },
            display = estimates.associate { LocalDate.parse(it.first) to it.second.toDouble() },
        )
        val state = MetricDetailUiState(
            metric = DetailMetric.Vo2Max,
            date = today,
            today = today,
            range = DetailRange.D90,
            history = history,
            historyLoading = false,
        )
        compose.setContent {
            SaltboardTheme(darkTheme = false, dynamicColor = false) { FitnessHero(state) }
        }
    }

    @Test
    fun heroShowsAndReadsTheLastChange() {
        show("2026-08-01" to 41, "2026-11-12" to 42, "2026-11-26" to 42)
        compose.onNodeWithText(
            string(R.string.fitness_vo2_changed, "41", "42", short("2026-11-12")),
            useUnmergedTree = true,
        ).assertExists()
        compose.onNode(
            hasContentDescription(
                string(R.string.fitness_vo2_changed, "41", "42", long("2026-11-12")),
                substring = true,
            ),
        ).assertExists()
        compose.onNodeWithContentDescription(string(R.string.fitness_vo2_stale_why))
            .assertDoesNotExist()
    }

    @Test
    fun staleHeroSaysSinceWhenAndOffersTheInfoSheet() {
        // 26 Sep is 70 days before 5 Dec: more than 60.
        show("2026-07-01" to 42, "2026-09-26" to 42)
        compose.onNodeWithText(
            string(R.string.fitness_vo2_stale, short("2026-09-26")),
            useUnmergedTree = true,
        ).assertExists()
        val spoken = listOf(
            string(R.string.fitness_vo2_no_change_since, long("2026-07-01")),
            string(R.string.fitness_vo2_stale, long("2026-09-26")),
        ).joinToString(", ")
        compose.onNode(hasContentDescription(spoken, substring = true)).assertExists()
        compose.onNodeWithContentDescription(string(R.string.fitness_vo2_stale_why))
            .assertExists()
    }

    @Test
    fun anEstimateOlderThanTwelveMonthsNamesItsDateOnce() {
        show("2025-10-01" to 42)
        compose.onNodeWithText(
            string(R.string.fitness_vo2_stale, short("2025-10-01")),
            useUnmergedTree = true,
        ).assertExists()
        compose.onNodeWithText(
            string(R.string.fitness_vo2_no_change_since, short("2025-10-01")),
            useUnmergedTree = true,
        ).assertDoesNotExist()
    }
}
