// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.qa

import androidx.activity.ComponentActivity
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.createFontFamilyResolver
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.sp
import io.github.saltboard.R
import io.github.saltboard.core.ui.map.LocalMapEngine
import io.github.saltboard.core.ui.map.MAP_CREDIT_TAG
import io.github.saltboard.core.ui.map.MapCredit
import io.github.saltboard.core.ui.map.MapEngine
import io.github.saltboard.core.ui.theme.SaltboardTheme
import io.github.saltboard.core.ui.theme.typographyFor
import io.github.saltboard.feature.share.imageMapCredit
import io.github.saltboard.feature.share.shareCreditStyle
import io.github.saltboard.feature.share.shareMapCredit
import io.github.saltboard.navigation.ActivityDetailRoute
import io.github.saltboard.navigation.SaltboardRoot
import io.github.saltboard.navigation.TopLevelDestination
import io.github.saltboard.testing.LocaleRule
import io.github.saltboard.testing.settle
import io.github.saltboard.testing.settleUntil
import java.io.File
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * The credit in the QA job's renders ([QaMaps]): no render names the sources of the real map, whose
 * data it does not hold, and the text there takes about the space of the real one.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(
    sdk = [35],
    application = android.app.Application::class,
    qualifiers = "en-rUS-w411dp-h914dp-xxhdpi",
)
class QaMapCreditTest {
    @get:Rule
    val locales = LocaleRule()

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    /** The credits on the screen. */
    private fun credits(): List<String> = compose.onAllNodesWithTag(MAP_CREDIT_TAG)
        .fetchSemanticsNodes()
        .map { it.config.getOrNull(SemanticsProperties.Text).orEmpty().joinToString() }

    /** The plain surface: the map card, then also the full-screen map. */
    @Test
    fun everyMapOfARenderHasTheFictionalCredit() {
        val app = SyntheticApp(compose.activity, QaDataSet.WakesurfSession)
        app.applySettings(QaStart(TopLevelDestination.Activities))
        val route = ActivityDetailRoute(app.account.activities.first().id)
        // The test alone moves the clock, as the job does.
        compose.mainClock.autoAdvance = false
        compose.setContent { QaMaps { SaltboardRoot(app.container, route) } }
        compose.settleUntil(SETTLE_STEPS, "the map") { credits().isNotEmpty() }
        assertEquals(listOf(FICTIONAL_CREDIT.onMap), credits())
        val openMap = compose.activity.getString(R.string.act_open_map)
        QaFullScreenMap(compose, openMap, compose::settle).openTurned()
        assertEquals(List(2) { FICTIONAL_CREDIT.onMap }, credits())
    }

    /** Every composition of the render test goes through [QaMaps], so no screen can miss the credit. */
    @Test
    fun theJobDrawsNothingOutsideOfQaMaps() {
        val folder = File("src/test/kotlin/io/github/saltboard/qa")
        val source = folder.resolve("ScreenshotRenderTest.kt").readText()
        val drawn = source.split("compose.setContent {").drop(1)
        assertEquals(2, drawn.size)
        drawn.forEach { assertTrue(it.substringBefore("settle(").contains("QaMaps")) }
    }

    @Test
    fun theShareImageOfARenderHasTheFictionalCredit() {
        var inRender = ""
        var inApp = ""
        compose.setContent {
            QaMaps { inRender = imageMapCredit() }
            inApp = imageMapCredit()
        }
        compose.waitForIdle()
        assertEquals(FICTIONAL_CREDIT.onImage, inRender)
        assertEquals(FICTIONAL_CREDIT.onMap, inRender.replace("\n", " "))
        assertEquals(realOnImage(), inApp)
    }

    /** The real map keeps its credit whatever is provided. */
    @Test
    fun theRealMapHasTheRealCreditEvenThere() {
        compose.setContent {
            QaMaps {
                CompositionLocalProvider(LocalMapEngine provides MapEngine.MapLibre) {
                    SaltboardTheme(dynamicColor = false) { MapCredit(interactive = false) }
                }
            }
        }
        assertEquals(listOf(text(R.string.share_map_credit)), credits())
    }

    private fun text(id: Int) = compose.activity.getString(id)

    private fun realOnImage() =
        shareMapCredit(text(R.string.share_map_credit), text(R.string.share_map_licence))

    @Test
    fun theFictionalCreditTakesAboutTheSpaceOfTheRealOne() {
        val measurer = TextMeasurer(
            createFontFamilyResolver(compose.activity),
            Density(1f, 1f),
            LayoutDirection.Ltr,
        )
        fun measure(text: String, style: TextStyle) = measurer.measure(text, style)
        // As the map writes it, at a size where the rounding of the letters does not count.
        val style = typographyFor(Locale.ENGLISH).labelSmall
            .copy(letterSpacing = 0.sp, fontSize = 200.sp, lineHeight = 240.sp)
        val real = measure(text(R.string.share_map_credit), style).size.width
        val fictional = measure(FICTIONAL_CREDIT.onMap, style).size.width
        assertEquals(1f, fictional / real.toFloat(), 0.15f)

        val lines = measure(realOnImage(), shareCreditStyle).lineCount
        assertEquals(lines, measure(FICTIONAL_CREDIT.onImage, shareCreditStyle).lineCount)
    }

    private companion object {
        const val SETTLE_STEPS = 60
    }
}
