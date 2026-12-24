// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.today

import androidx.activity.ComponentActivity
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import io.github.saltboard.core.metric.ActivityGroup
import io.github.saltboard.core.ui.AppLocale
import io.github.saltboard.core.ui.LocalAppClock
import io.github.saltboard.core.ui.LocalShowWeight
import io.github.saltboard.core.ui.UiState
import io.github.saltboard.core.ui.theme.SaltboardTheme
import io.github.saltboard.data.error.GarminException
import io.github.saltboard.testing.FakeAppLanguage
import io.github.saltboard.testing.FakeClock
import java.io.IOException
import java.time.LocalDate
import java.time.LocalTime
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Which cards a day shows, in which order (docs/ux-home.md section 4, docs/ux-empty-states.md section
 * 4), by the first words TalkBack reads of each. Synthetic values.
 */
@RunWith(RobolectricTestRunner::class)
@Config(
    sdk = [35],
    qualifiers = "en-rGB-w411dp-h4000dp-mdpi",
    application = android.app.Application::class,
)
class TodayOrderTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val today = LocalDate.of(2026, 12, 3)
    private val surf = TodaySamples.activity("wakesurfing", ActivityGroup.WaterSports)
    private val vitals = VitalsModel(52, null, null, null, TodaySamples.stress)
    private val full = TodayModel(
        date = today,
        steps = TodaySamples.steps,
        bodyBattery = TodaySamples.bodyBattery,
        intensity = TodaySamples.intensity,
        calories = CaloriesModel(1_337, 211, 1_126),
        sleep = Section.Shown(TodaySamples.night),
        vitals = vitals,
        heartRate = Section.Shown(TodaySamples.heartRate),
        activities = Section.Shown(listOf(surf, surf.copy(id = 2))),
        weight = Section.Shown(WeightModel(78.3, null, today)),
        bodyBatteryStress = Section.Shown(
            BodyBatteryStressModel(TodaySamples.bodyBattery, TodaySamples.stress),
        ),
        spo2 = Section.Shown(Spo2Model(96, 91)),
        hasWellness = true,
        contextHasWellness = true,
    )
    private val always = listOf("Body Battery", "Intensity", "Calories so far")
    private val tiles = listOf("Resting HR", "HRV", "Stress")

    @Before
    fun setUp() {
        AppLocale.load(FakeAppLanguage(system = listOf("en-GB")))
    }

    @After
    fun tearDown() = AppLocale.unload()

    @Test
    fun aFullDay() = assertCards(
        listOf("Steps", "Wakesurf", "Share", "Body Battery", "Intensity", "Calories so far") +
            listOf("Sleep") + tiles + listOf("Heart rate", "Body Battery", "Stress") +
            listOf("Blood oxygen (SpO2)", "Weight", "VO2max", "Fitness age"),
        state(full),
    )

    /** A device without a sensor: its cards are gone, the tiles say why there is no value. */
    @Test
    fun aDeviceThatMeasuresLess() = assertCards(
        listOf("Steps") + always + listOf("Sleep") + tiles + listOf("Heart rate"),
        state(
            full.copy(
                bodyBattery = BodyBatteryModel(),
                activities = Section.Hidden,
                bodyBatteryStress = Section.Hidden,
                spo2 = Section.Hidden,
                weight = Section.Hidden,
            ),
        ).copy(fitness = Section.Hidden),
    )

    @Test
    fun aPastDayNamesItsDay() = assertCards(
        listOf("Steps", "Wakesurf", "Share", "Body Battery", "Intensity", "Calories", "Sleep") +
            tiles + listOf("Heart rate", "Body Battery", "Stress") +
            listOf("Blood oxygen (SpO2)", "Weight", "VO2max", "Fitness age"),
        state(full, today = today.plusDays(9)),
    )

    /** One hint under the steps instead of the sleep card, and nothing that only failed. */
    @Test
    fun offlineWithNothingSaved() {
        val error = GarminException.Network(IOException("synthetic"))
        val unknown = TodayModelBuilder.unknown(today, error)
            .copy(heartRate = Section.Failed(error), activities = Section.Failed(error))
        val state = state(unknown).copy(fitness = Section.Failed(error))
        assertCards(
            listOf(
                "Steps",
                "You're offline Today's numbers load when you're back online",
            ) + always +
                tiles,
            state,
        )
    }

    /** A 411 x 914 dp phone has about 690 dp between its bars: the sleep's hours are still in it. */
    @Test
    fun theFirstViewReachesTheSleep() {
        show(state(full.copy(activities = Section.Shown(listOf(surf)))))
        val sleep = compose.onAllNodes(SemanticsMatcher("sleep") { "Sleep" == it.firstWords() })
            .fetchSemanticsNodes().single()
        assertTrue("${sleep.positionInRoot}", sleep.positionInRoot.y < 610)
    }

    @Test
    fun weightIsGoneWithShowWeightOff() {
        show(state(full), showWeight = false)
        assertEquals(emptyList<String>(), cards().filter { it == "Weight" })
    }

    private fun state(model: TodayModel, today: LocalDate = this.today) = TodayUiState(
        date = model.date,
        today = today,
        content = UiState(data = model),
        fitness = Section.Shown(TodaySamples.fitness),
    )

    private fun assertCards(expected: List<String>, state: TodayUiState) {
        show(state)
        assertEquals(expected, cards().filter { it in KNOWN })
    }

    private fun show(state: TodayUiState, showWeight: Boolean = true) {
        val now = LocalTime.of(15, 42)
        compose.setContent {
            CompositionLocalProvider(
                LocalShowWeight provides showWeight,
                LocalAppClock provides FakeClock(state.today),
            ) {
                SaltboardTheme(darkTheme = false, dynamicColor = false) {
                    DayCards(
                        checkNotNull(state.content.data),
                        state,
                        state.dayState(now),
                        now,
                        HeroMotion(),
                        rememberLazyListState(),
                        DayActions(
                            open = {},
                            activity = ActivityActions(open = {}, share = {}, openDay = {}),
                            refresh = {},
                            today = {},
                        ),
                    )
                }
            }
        }
        compose.waitForIdle()
    }

    /** The first words of every node, from the top to the bottom and from the start to the end. */
    private fun cards(): List<String> = compose.onAllNodes(SemanticsMatcher("any node") { true })
        .fetchSemanticsNodes()
        .sortedWith(compareBy({ it.positionInRoot.y }, { it.positionInRoot.x }))
        .mapNotNull { it.firstWords() }

    private fun SemanticsNode.firstWords(): String? {
        val text = config.getOrNull(SemanticsProperties.ContentDescription)?.firstOrNull()
            ?: config.getOrNull(SemanticsProperties.Text)?.firstOrNull()?.text
        return text?.split(", ", ". ")?.first()
    }

    private companion object {
        /** The cards this test looks for; other texts of the page are left out. */
        val KNOWN = setOf(
            "Steps",
            "You're offline Today's numbers load when you're back online",
            "Wakesurf",
            "Share",
            "Body Battery",
            "Intensity",
            "Calories so far",
            "Calories",
            "Sleep",
            "Resting HR",
            "HRV",
            "Stress",
            "Heart rate",
            "Blood oxygen (SpO2)",
            "Weight",
            "VO2max",
            "Fitness age",
        )
    }
}
