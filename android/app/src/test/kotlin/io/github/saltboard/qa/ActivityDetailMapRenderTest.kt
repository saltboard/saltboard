// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.qa

import androidx.activity.ComponentActivity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performSemanticsAction
import io.github.saltboard.R
import io.github.saltboard.core.ui.map.MapEngine
import io.github.saltboard.core.ui.map.TRACK_MAP_STAND_IN_TAG
import io.github.saltboard.core.ui.session.PAGE_PART_TAG
import io.github.saltboard.di.AppContainer
import io.github.saltboard.feature.activitydetail.SCOPE_CHIPS_TAG
import io.github.saltboard.navigation.ActivityDetailRoute
import io.github.saltboard.navigation.SaltboardRoot
import io.github.saltboard.navigation.TopLevelDestination
import io.github.saltboard.testing.LocaleRule
import io.github.saltboard.testing.assertReadsOnly
import io.github.saltboard.testing.settle
import io.github.saltboard.testing.settleUntil
import io.github.saltboard.testing.showsLoading
import kotlin.math.abs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Activity detail of an activity with a GPS track (the synthetic run's FIT file), drawn as the QA
 * job draws it (#234): the whole app ([SaltboardRoot]) over a [QaContainer]. MapLibre's native
 * library does not load on the JVM, so a MapLibre call would crash the render; the map card shows
 * the stand-in instead, exactly over the area that opens the full-screen map, so the screen keeps
 * the layout it has with the real map. The job's lap
 * screens select a lap with [QaLapSelector]; a lap without GPS labels the map for TalkBack (#274).
 */
@RunWith(RobolectricTestRunner::class)
@Config(
    sdk = [35],
    application = android.app.Application::class,
    qualifiers = "en-rUS-w411dp-h914dp-xxhdpi",
)
class ActivityDetailMapRenderTest {
    @get:Rule
    val locales = LocaleRule()

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun theMapCardShowsTheStandInOverTheMapArea() {
        open(QaDataSet.RunWithLaps)
        val map = compose.onNodeWithTag(TRACK_MAP_STAND_IN_TAG).fetchSemanticsNode().boundsInRoot
        // The whole map opens it in full screen.
        val openMap = compose.activity.getString(R.string.act_open_map)
        val target = compose.onNode(
            SemanticsMatcher("opens the full-screen map") {
                it.config.getOrNull(SemanticsActions.OnClick)?.label == openMap
            },
        ).fetchSemanticsNode().boundsInRoot
        assertNear(target.left, map.left)
        assertNear(target.top, map.top)
        assertNear(target.right, map.right)
        assertNear(target.bottom, map.bottom)
        assertTrue("the map is ${map.height} px tall", map.height > 200 * compose.density.density)
    }

    /** As the QA job shows it: turned, with a compass that turns it back and then goes. */
    @Test
    fun theTurnedFullScreenMapHasACompassBesideItsCloseButton() {
        open(QaDataSet.RunWithLaps)
        val openMap = compose.activity.getString(R.string.act_open_map)
        QaFullScreenMap(compose, openMap, compose::settle).openTurned()
        val north = compose.activity.getString(R.string.act_map_to_north)
        val compass = compose.onNodeWithContentDescription(north)
        val close = compose.onNodeWithContentDescription(
            compose.activity.getString(R.string.act_close_map),
        ).fetchSemanticsNode().touchBoundsInRoot
        val bounds = compass.fetchSemanticsNode().touchBoundsInRoot
        assertNear(close.top, bounds.top)
        assertNear(close.bottom, bounds.bottom)

        compass.performSemanticsAction(SemanticsActions.OnClick)
        compose.settle(SETTLE_STEPS)
        compose.onNodeWithContentDescription(north).assertDoesNotExist()
    }

    /** The chips stay under the top bar while the page scrolls, and say what is shown. */
    @Test
    fun theChipsStayInSight() {
        open(QaDataSet.RunWithLaps)
        QaLapSelector(compose, compose::settle).select(3)
        QaScroller(compose, compose::settle).scrollTo(QaScroll.End)
        val window = compose.onRoot().fetchSemanticsNode().boundsInRoot
        val chips = compose.onNodeWithTag(SCOPE_CHIPS_TAG).fetchSemanticsNode().boundsInRoot
        assertTrue("$chips in $window", chips.height > 0f && chips.bottom < window.height / 4)
        compose.onNodeWithTag("${SCOPE_CHIPS_TAG}3").assertIsSelected()
        // A second tap clears the choice.
        QaLapSelector(compose, compose::settle).select(3)
        compose.onNodeWithTag("${SCOPE_CHIPS_TAG}3").assertIsNotSelected()
    }

    @Test
    fun aPartIsClearOfTheTranslucentTopBar() = assertPartIsClear("use_translucent_bars=on")

    @Test
    fun aPartIsClearOfTheStandardTopBar() = assertPartIsClear("use_translucent_bars=off")

    @Test
    @Config(fontScale = 2f)
    fun aPartIsClearOfTheTranslucentTopBarThatLeaves() =
        assertPartIsClear("use_translucent_bars=on")

    @Test
    @Config(fontScale = 2f)
    fun aPartIsClearOfTheStandardTopBarThatLeaves() =
        assertPartIsClear("use_translucent_bars=off")

    /** A part that a render scrolls to stands right under the chips, which stay in sight. */
    private fun assertPartIsClear(settings: String) {
        open(QaDataSet.RoadRide, settings)
        QaScroller(compose, compose::settle).scrollTo(QaScroll.parse("charts"))
        val chips = compose.onNodeWithTag(SCOPE_CHIPS_TAG).fetchSemanticsNode().boundsInRoot
        val charts = compose.onNodeWithTag("${PAGE_PART_TAG}charts", useUnmergedTree = true)
            .fetchSemanticsNode().positionInRoot.y
        val gap = (charts - chips.bottom) / compose.density.density
        assertTrue("$gap dp under the chips", gap in -1f..MOST_GAP_DP)
    }

    /** Every part of the page can be scrolled to, for the renders. */
    @Test
    fun thePartsOfThePageHaveKeys() {
        open(QaDataSet.RoadRide)
        val scroller = QaScroller(compose, compose::settle)
        listOf("map", "charts", "zones", "laps", "more", "numbers").forEach {
            scroller.scrollTo(QaScroll.parse(it))
        }
        val error = runCatching { scroller.scrollTo(QaScroll.parse("break")) }.exceptionOrNull()
        assertTrue("$error", error is QaInputException)
    }

    @Test
    fun theWholeActivitysMapHasALabelAndKeepsItsAction() {
        open(QaDataSet.WalkWithIndoorLaps)
        assertMapReads("Map of the whole walk")
        QaLapSelector(compose, compose::settle).select(1)
        assertMapReads("Map of lap 1")
    }

    /** The map area reads [label] once and still opens the full-screen map. */
    private fun assertMapReads(label: String) {
        val map = compose.onNodeWithContentDescription(label, useUnmergedTree = true)
            .fetchSemanticsNode()
        map.assertReadsOnly(label)
        val openMap = compose.activity.getString(R.string.act_open_map)
        assertEquals(openMap, map.config[SemanticsActions.OnClick].label)
    }

    @Test
    fun aLapWithoutGpsSaysTheMapShowsNoRouteForIt() {
        // The walk that went indoors (#274), with its lap selected as the QA job selects it.
        open(QaDataSet.WalkWithIndoorLaps)
        QaLapSelector(compose, compose::settle).select(2)
        compose.onNodeWithContentDescription(
            compose.activity.getString(R.string.act_map_no_route_lap, 2),
        ).assertExists()
        compose.onNodeWithText(compose.activity.getString(R.string.act_lap_no_gps)).assertExists()
        compose.onNodeWithTag(TRACK_MAP_STAND_IN_TAG).assertExists()

        // Lap 3 has three drifting fixes: its map is the lap's, without the notice.
        QaLapSelector(compose, compose::settle).select(3)
        compose.onNodeWithContentDescription(
            compose.activity.getString(R.string.act_map_of_lap, 3),
        ).assertExists()
        compose.onNodeWithText(compose.activity.getString(R.string.act_lap_no_gps))
            .assertDoesNotExist()
    }

    @Test
    fun theStrongCardAnnouncesALapWithoutGps() {
        // The polite live region of the strong card says what the note under the map says.
        open(QaDataSet.WalkWithIndoorLaps)
        val noGps = compose.activity.getString(R.string.act_lap_no_gps)
        QaLapSelector(compose, compose::settle).select(2)
        val lap2 = announcement(2)
        assertTrue(lap2, " $noGps" in lap2)

        QaLapSelector(compose, compose::settle).select(3)
        val lap3 = announcement(3)
        assertTrue(lap3, lap3.startsWith("Lap 3 of 4. Stats show this selection only"))
        assertFalse(lap3, noGps in lap3)
    }

    @Test
    fun aLapPastTheLastFailsTheRun() {
        open(QaDataSet.WalkWithIndoorLaps)
        val error = runCatching { QaLapSelector(compose, compose::settle).select(5) }
            .exceptionOrNull()
        assertTrue("$error", error is QaInputException)
    }

    @Test
    fun onlyTheRendersDrawTheStandIn() {
        assertEquals(MapEngine.MapLibre, AppContainer(compose.activity).mapEngine)
        assertEquals(MapEngine.StandIn, SyntheticApp(compose.activity).container.mapEngine)
    }

    /** Draws the detail of [dataSet]'s newest activity as the QA job does, and lets it load. */
    private fun open(dataSet: QaDataSet, settings: String = "") {
        val app = SyntheticApp(compose.activity, dataSet)
        app.applySettings(QaStart(TopLevelDestination.Activities), settings)
        val route = ActivityDetailRoute(app.account.activities.first().id)
        compose.mainClock.autoAdvance = false
        compose.setContent { SaltboardRoot(app.container, route) }
        // The map and the laps come from the FIT file, read and parsed on real threads.
        compose.settleUntil(SETTLE_STEPS, "${dataSet.key}: the map and the laps") {
            hasTag(TRACK_MAP_STAND_IN_TAG) && hasTag(SCOPE_CHIPS_TAG) && !compose.showsLoading()
        }
    }

    private fun hasTag(tag: String): Boolean =
        compose.onAllNodesWithTag(tag).fetchSemanticsNodes().isNotEmpty()

    /** What the strong card's live region says of lap [lap] of the walk's 4. */
    private fun announcement(lap: Int): String {
        val entry = compose.activity.getString(
            R.string.act_scope_entry_of,
            compose.activity.getString(R.string.act_lap_number, lap),
            4,
        )
        return compose.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.LiveRegion))
            .fetchSemanticsNodes()
            .mapNotNull {
                it.config.getOrNull(SemanticsProperties.ContentDescription)?.joinToString()
            }
            .single { it.startsWith(entry) }
    }

    /** Equal to a pixel: both sides are rounded to whole pixels on their own. */
    private fun assertNear(expected: Float, actual: Float) {
        assertTrue("expected $expected px, was $actual px", abs(expected - actual) <= 1f)
    }

    private companion object {
        const val SETTLE_STEPS = 60

        /** The first line of the page stands so far under the top bar, or less. */
        const val MOST_GAP_DP = 8f
    }
}
