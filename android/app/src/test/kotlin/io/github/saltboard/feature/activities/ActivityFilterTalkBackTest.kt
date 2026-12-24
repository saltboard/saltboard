// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.activities

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotDisplayed
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.dp
import io.github.saltboard.core.metric.ActivityGroup
import io.github.saltboard.core.ui.AppLocale
import io.github.saltboard.core.ui.theme.SaltboardTheme
import io.github.saltboard.testing.FakeAppLanguage
import io.github.saltboard.testing.assertReadsOnly
import io.github.saltboard.testing.talkBackText
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * The filter chips of the Activities list and the options in their sheets are read once (#285):
 * what the filter is set to or how many activities an option has, never the visible label again.
 */
@RunWith(RobolectricTestRunner::class)
@Config(
    sdk = [35],
    qualifiers = "en-rGB-w411dp-h914dp-mdpi",
    application = android.app.Application::class,
)
class ActivityFilterTalkBackTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val facets = ActivityFacets(
        sports = listOf(
            SportOption(ActivityGroup.Walk, 19_620.0),
            SportOption(ActivityGroup.Run, seconds = null),
        ),
        allSeconds = 48_060.0,
        past = listOf(GroupOption(ActivityGroup.Bike, 3)),
        groups = emptyList(),
        types = listOf(TypeOption("walking", 14)),
        moreTypes = emptyList(),
        years = listOf(YearOption(2019, 23)),
        months = emptyMap(),
        summary = null,
        complete = true,
    )

    @Before
    fun setUp() {
        AppLocale.load(FakeAppLanguage(system = listOf("en-GB")))
    }

    @After
    fun tearDown() {
        AppLocale.unload()
    }

    private val taps = mutableListOf<String>()

    private fun chips(filter: ActivityFilter, facets: ActivityFacets? = this.facets) = show {
        ActivityFilterBar(
            filter,
            facets,
            FilterActions(
                open = { taps += "$it" },
                showSport = { taps += "sport $it" },
                clearAll = { taps += "clear" },
            ),
        )
    }

    @Test
    fun theChipsReadTheirSportItsTimeAndTheirSettingOnce() {
        val chips = chips(ActivityFilter(period = ActivityPeriod.Year(2019)))
        val expected = listOf(
            "Period filter: 2019",
            "All, 13 hours 21 minutes",
            "Walk and hike, 5 hours 27 minutes",
            "Run",
            "More sports",
        )
        expected.zip(chips).forEach { (spoken, chip) -> chip.assertReadsOnly(spoken) }
        chips.forEach { it.config[SemanticsActions.OnClick].action!!() }
        assertEquals(
            listOf("Period", "sport null", "sport Walk", "sport Run", "Sports", "clear"),
            taps,
        )
    }

    /** "Clear" stands at the far end of the row: after a tap on it "All" is the choice. */
    @Test
    fun theChipOfTheChoiceIsInSight() {
        var filter by mutableStateOf(ActivityFilter(group = ActivityGroup.Bike, range = null))
        compose.setContent {
            SaltboardTheme(darkTheme = false, dynamicColor = false) {
                Box(Modifier.width(240.dp)) {
                    ActivityFilterBar(filter, facets, FilterActions({}, {}, {}))
                }
            }
        }
        fun chip(spoken: String) =
            compose.onNode(hasContentDescription(spoken), useUnmergedTree = true)
        chip("Type filter: Bike").assertIsDisplayed()
        chip("All, 13 hours 21 minutes").assertIsNotDisplayed()

        filter = ActivityFilter()
        chip("All, 13 hours 21 minutes").assertIsDisplayed()
    }

    /** What no other chip names stands on "More sports": a type, a sport that is over. */
    @Test
    fun theChoiceOfTheSheetStaysVisible() {
        val chips = chips(ActivityFilter(groups = setOf(ActivityGroup.Bike, ActivityGroup.Walk)))
        val selected = chips.filter { it.config.getOrNull(SemanticsProperties.Selected) == true }
        assertEquals(
            listOf("Walk and hike, 5 hours 27 minutes", "Type filter: Bike"),
            selected.map { it.talkBackText() },
        )
    }

    @Test
    fun aChoiceIsNamedBeforeTheIndexIsRead() {
        val chips = chips(ActivityFilter(group = ActivityGroup.Swim, range = null), facets = null)
        chips[1].assertReadsOnly("All")
        chips[2].assertReadsOnly("Type filter: Swim")
    }

    /** Sports of earlier times come first in the sheet: they have no chip on the screen. */
    @Test
    fun theSheetOffersTheSportsThatAreOver() {
        val options = show {
            SportsFilterSheet(ActivityFilter(), facets, {}, {}, onClear = {}, onDismiss = {})
        }
        options.first { "Bike" in it.talkBackText() }.assertReadsOnly("Bike, 3 activities")
    }

    @Test
    fun aTypeOptionReadsItsCountOnce() {
        val options = show {
            SportsFilterSheet(ActivityFilter(), facets, {}, {}, onClear = {}, onDismiss = {})
        }
        options.single { "14" in it.talkBackText() }.assertReadsOnly("Walk, 14 activities")
    }

    @Test
    fun aYearReadsItsCountOnce() {
        val options = show {
            PeriodFilterSheet(ActivityFilter(), facets, onPick = {}, onCustom = {}, onDismiss = {})
        }
        options.single { "2019" in it.talkBackText() }.assertReadsOnly("2019, 23 activities")
    }

    /** Shows [content] and returns its tap targets in order. */
    private fun show(content: @Composable () -> Unit): List<SemanticsNode> {
        compose.setContent { SaltboardTheme(darkTheme = false, dynamicColor = false) { content() } }
        return compose.onAllNodes(hasClickAction(), useUnmergedTree = true).fetchSemanticsNodes()
    }
}
