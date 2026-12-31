// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.qa

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import io.github.saltboard.core.ui.session.PAGE_PART_TAG
import io.github.saltboard.navigation.ActivityDetailRoute
import io.github.saltboard.navigation.SaltboardRoot
import io.github.saltboard.navigation.TopLevelDestination
import io.github.saltboard.testing.LocaleRule
import io.github.saltboard.testing.settle
import io.github.saltboard.testing.settleUntil
import io.github.saltboard.testing.showsLoading
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.ParameterizedRobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Each kind of activity has the parts that its renders scroll to (android/docs/qa-screenshots.md).
 */
@RunWith(ParameterizedRobolectricTestRunner::class)
@Config(
    sdk = [35],
    application = android.app.Application::class,
    qualifiers = "en-rUS-w411dp-h914dp-mdpi",
)
class DetailPartsRenderTest(private val dataSet: QaDataSet, private val parts: List<String>) {
    @get:Rule
    val locales = LocaleRule()

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun thePartsCanBeScrolledTo() {
        val app = SyntheticApp(compose.activity, dataSet)
        app.applySettings(QaStart(TopLevelDestination.Activities))
        val route = ActivityDetailRoute(app.account.activities.first().id)
        compose.mainClock.autoAdvance = false
        compose.setContent { SaltboardRoot(app.container, route) }
        compose.settleUntil(SETTLE_STEPS, "${dataSet.key}: ${parts.first()}") {
            compose.onAllNodesWithTag(PAGE_PART_TAG + parts.first()).fetchSemanticsNodes()
                .isNotEmpty() && !compose.showsLoading()
        }
        val scroller = QaScroller(compose, compose::settle)
        parts.forEach { scroller.scrollTo(QaScroll.parse(it)) }
    }

    companion object {
        private const val SETTLE_STEPS = 40

        @JvmStatic
        @ParameterizedRobolectricTestRunner.Parameters(name = "{0}")
        fun dataSets(): List<Array<Any>> = listOf(
            arrayOf(QaDataSet.PoolSwim, listOf("laps", "more", "numbers")),
            arrayOf(QaDataSet.OpenWaterSwim, listOf("laps", "map", "charts")),
            arrayOf(QaDataSet.HikeWithSplits, listOf("laps", "charts", "more")),
            arrayOf(QaDataSet.StrengthWorkout, listOf("more")),
            arrayOf(QaDataSet.WakesurfSession, listOf("laps", "map", "charts", "more")),
            arrayOf(QaDataSet.LongActivity, listOf("charts", "more")),
        )
    }
}
