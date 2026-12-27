// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.qa

import androidx.activity.ComponentActivity
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import io.github.saltboard.navigation.SaltboardRoot
import io.github.saltboard.testing.LocaleRule
import io.github.saltboard.testing.settleUntil
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * One night whose seconds are not zero, on every screen that names it: the time asleep and its
 * stages are the same to the eye and to TalkBack (#381). The whole app is drawn as the QA job draws
 * it, for a made-up person whose night of 8:27:55 has 1:31:25 deep, 4:39:21 light and 2:17:09 REM.
 */
@RunWith(RobolectricTestRunner::class)
@Config(
    sdk = [35],
    application = android.app.Application::class,
    qualifiers = "en-rUS-w411dp-h2400dp-mdpi",
)
class SameSleepEverywhereTest {
    @get:Rule
    val locales = LocaleRule()

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun today() = assertSays("today", NIGHT + STAGES)

    @Test
    fun theSleepDetail() = assertSays("metric-sleep", NIGHT + STAGES)

    @Test
    fun allMetrics() = assertSays("all-metrics", NIGHT)

    /** The average of the week's nights, 8:19:43.5. */
    @Test
    fun trends() = assertSays("week", mapOf("8h 20m" to "8 hours 20 minutes"))

    /** The [screen] says each of [times], seen and spoken. */
    private fun assertSays(screen: String, times: Map<String, String>) {
        val app = SyntheticApp(compose.activity, seed = PERSON)
        assertEquals(30_475, app.account.sleepSeconds(app.account.today))
        val shown = QaScreen.parse(screen)
        app.applySettings(ScreenshotRenderTest.start(shown))
        val route = ScreenshotRenderTest.launchRoute(shown, app.account)
        compose.mainClock.autoAdvance = false
        compose.setContent { SaltboardRoot(app.container, route) }
        val (seen, spoken) = times.entries.first()
        compose.settleUntil(SETTLE_STEPS, "$seen and $spoken on $screen") {
            said().run { any { seen in it } && any { spoken in it } }
        }
        times.forEach { (eye, ear) ->
            assertTrue("$eye on $screen: ${said()}", said().any { eye in it })
            assertTrue("$ear on $screen: ${said()}", said().any { ear in it })
        }
    }

    /** Every text and content description, with plain spaces. */
    private fun said(): List<String> = compose
        .onAllNodes(SemanticsMatcher("any") { true }, useUnmergedTree = true)
        .fetchSemanticsNodes()
        .flatMap { node ->
            node.config.getOrNull(SemanticsProperties.Text).orEmpty().map { it.text } +
                node.config.getOrNull(SemanticsProperties.ContentDescription).orEmpty()
        }
        .map { it.replace('\u00A0', ' ') }

    private companion object {
        /** A [SyntheticProfile] whose nights have odd seconds. */
        const val PERSON = 36L
        const val SETTLE_STEPS = 40
        val NIGHT = mapOf("8h 28m" to "8 hours 28 minutes")
        val STAGES = mapOf(
            "1h 32m" to "1 hour 32 minutes",
            "4h 39m" to "4 hours 39 minutes",
            "2h 17m" to "2 hours 17 minutes",
        )
    }
}
