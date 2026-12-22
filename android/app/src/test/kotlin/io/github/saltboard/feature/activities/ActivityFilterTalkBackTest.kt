// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.activities

import androidx.activity.ComponentActivity
import androidx.compose.runtime.Composable
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import io.github.saltboard.core.ui.AppLocale
import io.github.saltboard.core.ui.theme.SaltboardTheme
import io.github.saltboard.testing.FakeAppLanguage
import io.github.saltboard.testing.assertReadsOnly
import io.github.saltboard.testing.talkBackText
import org.junit.After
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
        groups = emptyList(),
        types = listOf(TypeOption("walking", 14)),
        moreTypes = emptyList(),
        years = listOf(YearOption(2019, 23)),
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

    @Test
    fun theFilterChipsReadTheirSettingOnce() {
        val filter = ActivityFilter(period = ActivityPeriod.Year(2019))
        val chips = show { ActivityFilterBar(filter, facets, onOpen = {}, onClearAll = {}) }
        chips[0].assertReadsOnly("Type filter: none")
        chips[1].assertReadsOnly("Period filter: 2019")
    }

    @Test
    fun aTypeOptionReadsItsCountOnce() {
        val options = show {
            TypeFilterSheet(ActivityFilter(), facets, {}, {}, onClear = {}, onDismiss = {})
        }
        options.single { "14" in it.talkBackText() }.assertReadsOnly("Walking, 14 activities")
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
