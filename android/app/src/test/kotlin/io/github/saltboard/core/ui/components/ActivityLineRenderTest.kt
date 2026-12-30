// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.ui.components

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.unit.dp
import io.github.saltboard.R
import io.github.saltboard.core.ui.Format
import io.github.saltboard.core.ui.RowMetric
import io.github.saltboard.core.units.UnitSystem
import io.github.saltboard.testing.HAS_LAYOUT
import io.github.saltboard.testing.ShippedLanguageRule
import io.github.saltboard.testing.WindowSize
import io.github.saltboard.testing.assertNoProblems
import io.github.saltboard.testing.showInWindows
import io.github.saltboard.testing.textLayout
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The layout of [ActivityLine] in the real fonts. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = android.app.Application::class)
class ActivityLineRenderTest {
    private val compose = createAndroidComposeRule<ComponentActivity>()

    @get:Rule
    val rules: RuleChain = RuleChain.outerRule(ShippedLanguageRule("de")).around(compose)

    /** At 200 % font on a phone no text stands beside another, so each has the whole card. */
    @Test
    fun withVeryLargeTextEveryItemHasALineOfItsOwn() {
        val speed = Format.speedMeasure(2.6, UnitSystem.Metric)
        compose.showInWindows(listOf(WindowSize(320, 2f), WindowSize(360, 2f))) {
            ActivityLine(
                title = "Road ride",
                facts = listOf("Mi., 23. Dez., 07:30", "1h 19min, 12,3 km"),
                key = RowMetric.Value(speed, R.string.act_stat_avg_speed),
                quiet = Color.Gray,
            ) {
                Box(Modifier.size(48.dp))
            }
        }
        val texts = compose.onAllNodes(HAS_LAYOUT, useUnmergedTree = true)
            .fetchSemanticsNodes().sortedBy { it.positionInRoot.y }
        assertTrue("title, facts and value in both windows", texts.size >= 10)
        val beside = texts.zipWithNext().filter { (above, below) ->
            below.positionInRoot.y < above.positionInRoot.y + above.size.height
        }
        assertNoProblems(
            beside.map { (one, other) ->
                "${one.textLayout().layoutInput.text} beside ${other.textLayout().layoutInput.text}"
            },
        )
    }
}
