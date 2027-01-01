// SPDX-FileCopyrightText: 2027 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.activities

import androidx.activity.ComponentActivity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.isHeading
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performSemanticsAction
import io.github.saltboard.navigation.*
import io.github.saltboard.qa.*
import io.github.saltboard.testing.*
import java.time.*
import org.junit.*
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = android.app.Application::class, qualifiers = "en-rUS-w411dp-h914dp-mdpi")
class ProbeOffsetsTest {
    @get:Rule val locales = LocaleRule()
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()
    private val list = SemanticsMatcher.keyIsDefined(SemanticsProperties.VerticalScrollAxisRange)

    private fun app(ds: QaDataSet, settings: String): SyntheticApp {
        val d = LocalDate.of(2026, 12, 29)
        val app = SyntheticApp(compose.activity, ds, clock = FakeClock(d, d.atTime(15, 42).toInstant(ZoneOffset.UTC).toEpochMilli(), ZoneId.of("UTC")))
        app.applySettings(QaStart(TopLevelDestination.Activities), settings)
        compose.mainClock.autoAdvance = false
        return app
    }

    private fun months(): String {
        val out = StringBuilder()
        var total = 0f
        fun look() = compose.onAllNodes(isHeading(), useUnmergedTree = true).fetchSemanticsNodes().filter { it.layoutInfo.isPlaced }
            .forEach { out.append("$total ${it.config.getOrNull(SemanticsProperties.ContentDescription)} ${it.wholeBounds.top}..${it.wholeBounds.bottom}\n") }
        out.append(compose.onNode(list).fetchSemanticsNode().wholeBounds).append('\n')
        look()
        repeat(20) {
            compose.onNode(list).performSemanticsAction(SemanticsActions.ScrollBy) { val _ = it(0f, 100f) }
            compose.settle(30)
            total += 100f
            look()
        }
        return out.toString()
    }

    private fun list(): String {
        val app = app(QaDataSet.TypicalDay, "units=metric")
        compose.setContent { SaltboardRoot(app.container, null) }
        compose.settle(80)
        return months()
    }

    @Test fun listOne() { throw AssertionError(list()) }

    @Test @Config(fontScale = 2f) fun listTwo() { throw AssertionError(list()) }

    private fun parts(screen: String, ds: QaDataSet, settings: String): String {
        val app = app(ds, settings)
        val route = ScreenshotRenderTest.launchRoute(QaScreen.parse(screen), app.account)
        compose.setContent { SaltboardRoot(app.container, route) }
        compose.settle(120)
        return listOf("numbers", "chips", "map", "charts", "laps", "parts").joinToString("\n") { k ->
            val n = compose.onAllNodes(SemanticsMatcher.expectValue(SemanticsProperties.TestTag, "part:$k"), useUnmergedTree = true).fetchSemanticsNodes().firstOrNull()
            "$k ${n?.wholeBounds}"
        }
    }

    @Test fun detail() { throw AssertionError(parts("activity-detail", QaDataSet.RunWithLaps, "")) }

    @Test fun joined() { throw AssertionError(parts("joined-session", QaDataSet.TwoWakesurfSessions, "share_parts=2")) }
}
