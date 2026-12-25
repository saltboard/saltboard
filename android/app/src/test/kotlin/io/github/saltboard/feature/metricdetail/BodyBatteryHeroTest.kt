// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.metricdetail

import androidx.activity.ComponentActivity
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import io.github.saltboard.core.metric.BodyBatteryLevel
import io.github.saltboard.core.metric.DetailMetric
import io.github.saltboard.core.metric.DetailRange
import io.github.saltboard.core.ui.AppLocale
import io.github.saltboard.core.ui.LocalAppClock
import io.github.saltboard.core.ui.LocalSystemIs24Hour
import io.github.saltboard.core.ui.theme.SaltboardTheme
import io.github.saltboard.testing.FakeAppLanguage
import io.github.saltboard.testing.FakeClock
import io.github.saltboard.testing.assertReadsOnly
import io.github.saltboard.testing.shows
import io.github.saltboard.testing.talkBackText
import java.time.LocalDate
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * The hero of the Body Battery detail (docs/ux-metric-detail.md "Body Battery"): a running day has
 * the level Today shows, a day that is over its highest one, compared with the usual. Synthetic
 * values.
 */
@RunWith(RobolectricTestRunner::class)
@Config(
    sdk = [35],
    qualifiers = "en-rGB-w411dp-h2400dp-mdpi",
    application = android.app.Application::class,
)
class BodyBatteryHeroTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val today = LocalDate.parse("2026-12-05")
    private val quarterToFour = (15.75 * 3_600_000).toLong()
    private val clock = FakeClock(
        today,
        today.toEpochDay() * 24 * 3_600_000L + quarterToFour,
    )

    /** Every day between 31 and 80, today up to 88. */
    private val history = HistoryData(
        primary = (1L..30L).associate { today.minusDays(it) to 80.0 } + (today to 88.0),
        secondary = (0L..30L).associate { today.minusDays(it) to 31.0 },
        latest = (0L..30L).associate { today.minusDays(it) to 40.0 },
    )

    private fun state(date: LocalDate = today, now: BatteryNow? = null) = MetricDetailUiState(
        metric = DetailMetric.BodyBattery,
        date = date,
        today = today,
        range = DetailRange.D30,
        history = history,
        historyLoading = false,
        batteryNow = now,
    )

    private fun now(atHours: Double?, date: LocalDate = today) =
        BatteryNow(date, BodyBatteryLevel(55, atHours), high = 90, low = 30)

    @Before
    fun setUp() {
        AppLocale.load(FakeAppLanguage(system = listOf("en-GB")))
    }

    @After
    fun tearDown() {
        AppLocale.unload()
    }

    @Test
    fun aRunningDayHasTheLevelOfTodayAndNotItsHighest() {
        val cached = state(now = now(15.5)).batteryHero()
        assertEquals(BatteryHero(55, 15.5, high = 90, low = 30, isRunning = true), cached)
        // Without Today's summary on the phone the history has a level, but no time of it.
        val fromHistory = BatteryHero(40, atHours = null, high = 88, low = 31, isRunning = true)
        assertEquals(fromHistory, state().batteryHero())
        // The level of the day before is not one of today.
        val old = state(now = now(23.0, today.minusDays(1))).batteryHero()
        assertEquals(fromHistory, old)
    }

    @Test
    fun aDayThatIsOverHasItsHighest() {
        val past = state(today.minusDays(1), now(15.5)).batteryHero()
        assertEquals(BatteryHero(80, atHours = null, high = 80, low = 31, isRunning = false), past)
        // The page of today beside it has the level of today.
        val beside = state(today.minusDays(1), now(15.5)).page(today).batteryHero()
        assertEquals(55, beside.value)
    }

    @Test
    fun aRunningDayReadsItsValueTimeAndRangeAndComparesNothing() {
        show(state(now = now(15.5)))
        val hero = hero("Body Battery")
        hero.assertReadsOnly("Body Battery, 55, now, highest 90, lowest 30")
        assertPolite(hero)
        assertTrue(compose.shows("high 90 · low 30"))
        assertFalse(compose.shows("usual", substring = true))
    }

    @Test
    fun anOlderLevelNamesItsTimeAndAnUndatedOneNone() {
        show(state(now = now(12.5)))
        hero("Body Battery").assertReadsOnly("Body Battery, 55, at 12:30, highest 90, lowest 30")
    }

    @Test
    fun aLevelOfUnknownAgeIsNotCalledNow() {
        show(state())
        hero("Body Battery").assertReadsOnly("Body Battery, 40, highest 88, lowest 31")
    }

    /** The mean of the highest values is what a highest value is compared with. */
    @Test
    fun aDayThatIsOverComparesHighestWithHighest() {
        val past = state(today.minusDays(1)).copy(
            history = history.copy(primary = history.primary + (today.minusDays(1) to 92.0)),
        )
        show(past)
        val spoken = hero("Body Battery").talkBackText()
        assertEquals(
            "Body Battery, 92, highest 92, lowest 31, +12 · higher than your usual (80)",
            spoken,
        )
        assertTrue(compose.shows("high 92 · low 31"))
    }

    private fun show(state: MetricDetailUiState) = compose.setContent {
        SaltboardTheme(darkTheme = false, dynamicColor = false) {
            CompositionLocalProvider(
                LocalAppClock provides clock,
                LocalSystemIs24Hour provides true,
            ) { HeroRow(state) {} }
        }
    }

    private fun hero(part: String): SemanticsNode = compose.onNode(
        hasContentDescription(part, substring = true),
        useUnmergedTree = true,
    ).fetchSemanticsNode()

    private fun assertPolite(node: SemanticsNode) = assertEquals(
        LiveRegionMode.Polite,
        node.config.getOrNull(SemanticsProperties.LiveRegion),
    )
}
