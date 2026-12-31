// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.today

import androidx.activity.ComponentActivity
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import io.github.saltboard.core.ui.LocalAppClock
import io.github.saltboard.core.ui.UiState
import io.github.saltboard.core.ui.art.BeachScene
import io.github.saltboard.core.ui.art.LocalSurfArt
import io.github.saltboard.core.ui.art.StepsBeachScenes
import io.github.saltboard.core.ui.theme.SaltboardTheme
import io.github.saltboard.data.error.GarminException
import io.github.saltboard.testing.FakeClock
import io.github.saltboard.testing.beachScenes
import io.github.saltboard.testing.count
import io.github.saltboard.testing.pixels
import java.io.IOException
import java.time.LocalDate
import java.time.LocalTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * The beach on the steps card of a day's page: its light is the given one on today and on a past
 * day alike, its footprints are those of the day, and it is only a picture. `BeachOnEveryDayTest`
 * checks where the light comes from.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(
    sdk = [35],
    qualifiers = "w411dp-h914dp-xhdpi",
    application = android.app.Application::class,
)
class TodayBeachTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private data class Case(
        val scene: BeachScene,
        val daysAgo: Long = 1,
        val steps: StepsModel = TodaySamples.steps,
        val surfArt: Boolean = true,
    )

    private val day = LocalDate.of(2026, 12, 3)
    private var case by mutableStateOf(Case(BeachScene.Day))

    @Test
    fun everyDayHasTheGivenLight() {
        compose.setContent { Page() }
        BeachScene.entries.forEach { scene ->
            listOf(0L, 1L, 400L).forEach { daysAgo ->
                show(Case(scene, daysAgo))
                assertEquals("$case", listOf(scene), compose.pixels().beachScenes())
            }
        }
    }

    @Test
    fun theFootprintsAreThoseOfTheDayInEveryLight() {
        compose.setContent { Page() }
        BeachScene.entries.forEach { scene ->
            fun walked(count: Int, goal: Int): Int {
                show(Case(scene, steps = StepsModel(count, goal, null)))
                return compose.pixels().count(StepsBeachScenes.getValue(scene).light.footprint)
            }
            val none = walked(0, 8_000)
            val half = walked(4_000, 8_000)
            val all = walked(8_000, 8_000)
            assertTrue("$scene: $none, $half, $all", none < half && half < all)
            assertEquals("$scene: half of a higher goal", half, walked(8_000, 16_000))
        }
    }

    @Test
    fun withoutSurfArtNoDayHasAPicture() = assertNoPicture(surfArt = false)

    @Test
    @Config(qualifiers = "w320dp-h914dp-xhdpi")
    fun aNarrowWindowHasNoPictureOnAnyDay() = assertNoPicture(surfArt = true)

    /**
     * TalkBack reads the same words in every light and without the picture. The window is tall, so
     * that all cards are there whatever the height of the first.
     */
    @Test
    @Config(qualifiers = "w411dp-h2400dp-xhdpi")
    fun thePictureIsHiddenFromTalkBack() {
        compose.setContent { Page() }
        show(Case(BeachScene.Day, surfArt = false))
        val words = spoken()
        assertTrue("$words", words.isNotEmpty())
        BeachScene.entries.forEach { scene ->
            show(Case(scene))
            assertEquals("$scene", words, spoken())
        }
    }

    private fun assertNoPicture(surfArt: Boolean) {
        compose.setContent { Page() }
        listOf(0L, 1L).forEach { daysAgo ->
            show(Case(BeachScene.Night, daysAgo, surfArt = surfArt))
            assertEquals("$case", emptyList<BeachScene>(), compose.pixels().beachScenes())
        }
    }

    private fun show(next: Case) {
        case = next
        compose.waitForIdle()
    }

    /** The words of every node, in order. */
    private fun spoken(): List<String> = compose
        .onAllNodes(SemanticsMatcher("any") { true }, useUnmergedTree = true)
        .fetchSemanticsNodes()
        .flatMap { node ->
            node.config.getOrNull(SemanticsProperties.ContentDescription).orEmpty() +
                node.config.getOrNull(SemanticsProperties.Text).orEmpty().map { it.text }
        }

    @Composable
    private fun Page() {
        val now = LocalTime.of(15, 42)
        val today = day.plusDays(case.daysAgo)
        val error = GarminException.Network(IOException("synthetic"))
        val model = TodayModelBuilder.unknown(day, error)
            .copy(steps = case.steps, summaryError = null, hasWellness = true)
        val state = TodayUiState(date = day, today = today, content = UiState(data = model))
        CompositionLocalProvider(
            LocalAppClock provides FakeClock(today),
            LocalSurfArt provides case.surfArt,
        ) {
            SaltboardTheme(darkTheme = false, dynamicColor = false) {
                DayCards(
                    model,
                    state,
                    state.dayState(now),
                    now,
                    case.scene,
                    HeroMotion(),
                    rememberLazyListState(),
                    ACTIONS,
                )
            }
        }
    }

    private companion object {
        val ACTIONS = DayActions(
            open = {},
            activity = ActivityActions(open = {}, share = {}, openDay = {}),
            refresh = {},
            today = {},
            arrange = {},
        )
    }
}
