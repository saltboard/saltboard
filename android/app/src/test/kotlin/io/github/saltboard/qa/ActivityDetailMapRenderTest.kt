// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.qa

import androidx.activity.ComponentActivity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import io.github.saltboard.R
import io.github.saltboard.core.ui.AppLocale
import io.github.saltboard.core.ui.FormatSymbols
import io.github.saltboard.core.ui.map.MapEngine
import io.github.saltboard.core.ui.map.TRACK_MAP_STAND_IN_TAG
import io.github.saltboard.di.AppContainer
import io.github.saltboard.feature.activitydetail.SCOPE_NEXT_TAG
import io.github.saltboard.navigation.ActivityDetailRoute
import io.github.saltboard.navigation.SaltboardRoot
import io.github.saltboard.navigation.TopLevelDestination
import io.github.saltboard.testing.assertReadsOnly
import io.github.saltboard.testing.settle
import io.github.saltboard.testing.settleUntil
import io.github.saltboard.testing.showsLoading
import java.nio.file.Files
import java.time.LocalDateTime
import java.time.ZoneId
import java.util.Locale
import kotlin.math.abs
import kotlinx.coroutines.runBlocking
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
 * library does not load on the JVM, so a MapLibre call would crash the render; the map header
 * shows the stand-in instead, exactly over the map area (the window over the header that opens
 * the full-screen map), so the screen keeps the layout it has with the real map. The job's lap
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
    val compose = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun theMapHeaderShowsTheStandInOverTheMapArea() {
        open(QaDataSet.RunWithLaps)
        val map = compose.onNodeWithTag(TRACK_MAP_STAND_IN_TAG).fetchSemanticsNode().boundsInRoot
        // The transparent window over the header that opens the full-screen map: the map area.
        val openMap = compose.activity.getString(R.string.act_open_map)
        val opensMap = SemanticsMatcher("opens the full-screen map") {
            it.config.getOrNull(SemanticsActions.OnClick)?.label == openMap
        }
        val window = compose.onAllNodes(opensMap)
            .fetchSemanticsNodes()
            .map { it.boundsInRoot }
            .first { abs(it.top - map.top) <= 1f }
        assertNear(window.left, map.left)
        assertNear(window.right, map.right)
        assertNear(window.bottom, map.bottom)
        val root = compose.onRoot().fetchSemanticsNode().boundsInRoot
        assertNear(root.width, map.width)
        assertTrue("the header is ${map.height} of ${root.height}", map.height > root.height / 4)
    }

    @Test
    fun theWholeActivitysMapHasALabelAndKeepsItsAction() {
        open(QaDataSet.WalkWithIndoorLaps)
        assertMapReads("Map of the whole walk")
        QaLapSelector(compose, compose::settle).select(1)
        assertMapReads("Map of lap 9")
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
        QaLapSelector(compose, compose::settle).select(1)
        compose.onNodeWithContentDescription(
            compose.activity.getString(R.string.act_map_of_lap, 3),
        ).assertExists()
        compose.onNodeWithText(compose.activity.getString(R.string.act_lap_no_gps))
            .assertDoesNotExist()
    }

    @Test
    fun theStepperAnnouncesALapWithoutGps() {
        // The polite live region of the scope stepper says what the note under the header says.
        open(QaDataSet.WalkWithIndoorLaps)
        val noGps = compose.activity.getString(R.string.act_lap_no_gps)
        QaLapSelector(compose, compose::settle).select(2)
        val lap2 = stepperAnnouncement(2)
        assertTrue(lap2, lap2.endsWith(" $noGps"))

        QaLapSelector(compose, compose::settle).select(1)
        val lap3 = stepperAnnouncement(3)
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
        val container = QaContainer(
            compose.activity,
            SyntheticGarminRepository(
                SyntheticAccount(QaDataSet.TypicalDay, LocalDateTime.now(), ZoneId.systemDefault()),
                QaState.Loaded,
            ),
            Locale.US,
            signedIn = true,
            dir = Files.createTempDirectory("qa-prefs").toFile(),
        )
        assertEquals(MapEngine.StandIn, container.mapEngine)
    }

    /** Draws the detail of [dataSet]'s newest activity as the QA job does, and lets it load. */
    private fun open(dataSet: QaDataSet) {
        val account = SyntheticAccount(dataSet, LocalDateTime.now(), ZoneId.systemDefault())
        val container = QaContainer(
            compose.activity,
            SyntheticGarminRepository(account, QaState.Loaded),
            Locale.US,
            signedIn = true,
            dir = Files.createTempDirectory("qa-prefs").toFile(),
        )
        runBlocking {
            container.applySettings(
                QaAppSettings.parse(""),
                TopLevelDestination.Activities.name,
            )
        }
        AppLocale.load(container.appLanguage)
        FormatSymbols.load(compose.activity.resources)
        val route = ActivityDetailRoute(account.activities.first().id)
        compose.mainClock.autoAdvance = false
        compose.setContent { SaltboardRoot(container, route) }
        // The map and the laps come from the FIT file, read and parsed on real threads.
        compose.settleUntil(SETTLE_STEPS, "${dataSet.key}: the map and the laps") {
            hasTag(TRACK_MAP_STAND_IN_TAG) && hasTag(SCOPE_NEXT_TAG) && !compose.showsLoading()
        }
    }

    private fun hasTag(tag: String): Boolean =
        compose.onAllNodesWithTag(tag).fetchSemanticsNodes().isNotEmpty()

    /** The scope stepper's live-region announcement of lap [lap] of the walk's 4. */
    private fun stepperAnnouncement(lap: Int): String {
        val entry = compose.activity.getString(
            R.string.act_scope_entry_of,
            compose.activity.getString(R.string.act_noun_lap_title),
            lap,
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
    }
}
