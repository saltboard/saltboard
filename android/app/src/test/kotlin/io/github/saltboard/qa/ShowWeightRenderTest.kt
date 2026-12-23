// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.qa

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import io.github.saltboard.R
import io.github.saltboard.core.ui.AppLocale
import io.github.saltboard.core.ui.FormatSymbols
import io.github.saltboard.navigation.SaltboardRoot
import io.github.saltboard.testing.diag
import java.nio.file.Files
import java.time.LocalDateTime
import java.time.ZoneId
import java.util.Locale
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowLooper

/**
 * The fitness age detail follows the "Show weight" setting (#303), drawn as the QA job draws it
 * ([SaltboardRoot] over a [QaContainer]) on a window tall enough for the whole screen: its body fat
 * row shows by default and is gone with the setting off, while the other rows stay.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(
    sdk = [35],
    application = android.app.Application::class,
    qualifiers = "en-rUS-w411dp-h2400dp-mdpi",
)
class ShowWeightRenderTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun theBodyFatRowShowsByDefault() {
        render(appSettings = "")
        assertRow(R.string.fitness_factor_rhr, count = 1)
        assertRow(R.string.fitness_factor_body_fat, count = 1)
    }

    @Test
    fun theBodyFatRowIsGoneWithShowWeightOff() {
        render(appSettings = "show_weight=off")
        assertRow(R.string.fitness_factor_rhr, count = 1)
        assertRow(R.string.fitness_factor_body_fat, count = 0)
    }

    private fun assertRow(label: Int, count: Int) {
        compose.onAllNodes(hasText(compose.activity.getString(label)), useUnmergedTree = true)
            .assertCountEquals(count)
    }

    private fun render(appSettings: String) {
        val screen = QaScreen.parse("metric-fitness-age")
        val account =
            SyntheticAccount(QaDataSet.TypicalDay, LocalDateTime.now(), ZoneId.systemDefault())
        val container = QaContainer(
            compose.activity,
            SyntheticGarminRepository(account, QaState.Loaded),
            Locale.US,
            signedIn = true,
            dir = Files.createTempDirectory("qa-prefs").toFile(),
        )
        runBlocking {
            container.applySettings(
                QaAppSettings.parse(appSettings),
                ScreenshotRenderTest.startTab(screen),
            )
        }
        AppLocale.load(container.appLanguage)
        FormatSymbols.load(compose.activity.resources)
        compose.mainClock.autoAdvance = false
        val route = ScreenshotRenderTest.launchRoute(screen, account)
        compose.setContent { SaltboardRoot(container, route) }
        // Background work on real threads, the UI on the test's clock (ScreenshotRenderTest).
        repeat(SETTLE_STEPS) {
            Thread.sleep(STEP_MILLIS)
            ShadowLooper.idleMainLooper(STEP_MILLIS, TimeUnit.MILLISECONDS)
            compose.mainClock.advanceTimeBy(STEP_MILLIS)
            compose.waitForIdle()
        }
        compose.diag("WEIGHT $appSettings")
    }

    private companion object {
        const val SETTLE_STEPS = 60
        const val STEP_MILLIS = 50L
    }
}
