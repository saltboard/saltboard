// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.share

import androidx.activity.ComponentActivity
import androidx.annotation.StringRes
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import io.github.saltboard.R
import io.github.saltboard.core.ui.art.SceneLight
import io.github.saltboard.core.ui.art.SceneSetting
import io.github.saltboard.core.ui.art.sportCore
import io.github.saltboard.core.ui.art.sportSceneParts
import io.github.saltboard.core.ui.theme.SaltboardTheme
import io.github.saltboard.data.model.OutingsEdit
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * The real [ShareCard] and Share screen with joined sessions (docs/ux-activity-extras.md 3.5): the
 * taller panel keeps the pill above the story's bottom zone and the scene whole, and the screen's
 * offer, Undo and missing part work.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(
    sdk = [35],
    qualifiers = "w1080dp-h1920dp-mdpi",
    application = android.app.Application::class,
)
class ShareJoinedCardRenderTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private fun previewCase(format: ShareFormat, map: ShareMapMode, parts: Int) = PreviewCase(
        PreviewSport.Wakesurf,
        format,
        map,
        ShareStyle.Sunset,
        parts = parts,
    )

    private fun checkEveryLayout() {
        val cases = ShareFormat.entries.flatMap { format ->
            listOf(ShareMapMode.Map, ShareMapMode.None).flatMap { map ->
                listOf(1, 2, 3, 5, 9).map { previewCase(format, map, it) }
            }
        }
        var shown by mutableStateOf(cases.first())
        var mapHeight = 0
        compose.setContent {
            PreviewShareCard(shown, Modifier.testTag(CARD), onMapHeight = { mapHeight = it })
        }
        cases.forEach { case ->
            compose.runOnIdle { shown = case }
            compose.waitForIdle()
            if (case.mapMode != ShareMapMode.None && case.parts <= SHARE_PARTS_PER_ROW) {
                // High enough for the tracks and their numbers above the map's credit.
                assertTrue("${case.label}: map $mapHeight", mapHeight >= 280)
            }
            checkLayout(case, bounds(CARD), bounds(SHARE_PANEL_TAG), bounds(SHARE_PILL_TAG))
        }
    }

    private fun bounds(tag: String): Rect =
        compose.onNodeWithTag(tag).fetchSemanticsNode().boundsInRoot

    private fun checkLayout(case: PreviewCase, card: Rect, panel: Rect, pill: Rect) {
        val f = case.format
        val what = "${case.label} with ${case.parts} parts, panel $panel, pill $pill"
        // The attribution is whole (a column that is too long would squeeze it to nothing).
        assertTrue(what, pill.height >= PILL_ICON_PX + 2 * PILL_VERTICAL_PX)
        assertTrue(what, pill.bottom - card.top <= f.heightPx - f.safeBottomPx)
        val mapShown = case.mapMode != ShareMapMode.None
        val scene = checkNotNull(previewModel(case).scene)
        val covers = compose.measuredCovers(CARD)
        val core = sportCore(scene, SceneSetting.Tropical)
        val parts = sportSceneParts(scene, SceneSetting.Tropical, SceneLight.LowSun)
        val rect = shareScenePlacement(f, mapShown, core, parts, covers)
            .toImage(core.reach, f.widthPx.toFloat())
        val spaces = shareCoreSpaces(f, mapShown, covers)
        assertTrue("$what: core $rect in $spaces", spaces.any { it.grown(0.5f).holds(rect) })
        // The scene stays recognisable beside the tallest panel; a third row of parts leaves less room.
        val least = if (case.parts > 2 * SHARE_PARTS_PER_ROW) 70f else 80f
        val person = checkNotNull(core.person).height * (rect.width / core.reach.width)
        assertTrue("$what: figure $person px", person >= least)
    }

    @Test
    fun theCardFitsBothFormats() = checkEveryLayout()

    /** Taller letters and longer words than in English. */
    @Test
    @Config(qualifiers = "+ar")
    fun theCardFitsInArabic() = checkEveryLayout()

    @Test
    @Config(qualifiers = "+ru")
    fun theCardFitsInRussian() = checkEveryLayout()

    @Test
    @Config(qualifiers = "+ja")
    fun theCardFitsInJapanese() = checkEveryLayout()

    /** The label stands beside its icon in half the panel. */
    @Test
    @Config(qualifiers = "+ru")
    fun theLongestWaveIsNamedInFullInRussian() {
        val model = previewModel(previewCase(ShareFormat.Story, ShareMapMode.Map, parts = 2))
        compose.setContent { ShareCard(model) }
        val label = compose.activity.getString(R.string.share_metric_longest_wave)
        val layouts = mutableListOf<TextLayoutResult>()
        compose.onNodeWithText(label, useUnmergedTree = true).fetchSemanticsNode()
            .config[SemanticsActions.GetTextLayoutResult].action?.invoke(layouts)
        assertFalse(label, layouts.single().isLineEllipsized(0))
    }

    @Test
    @Config(qualifiers = "+ru")
    fun theFastestWaveIsNamedInFullInRussian() =
        assertThirdLabelIsWhole(R.string.joined_fastest_wave)

    @Test
    @Config(qualifiers = "+fr")
    fun theFastestWaveIsNamedInFullInFrench() =
        assertThirdLabelIsWhole(R.string.joined_fastest_wave)

    /** The label [id] in a third of the panel, the narrowest place of a label. */
    private fun assertThirdLabelIsWhole(@StringRes id: Int) {
        val model = previewModel(previewCase(ShareFormat.Story, ShareMapMode.Map, parts = 1))
        compose.setContent { ShareCard(model) }
        val label = compose.activity.getString(id)
        val layouts = mutableListOf<TextLayoutResult>()
        compose.onNodeWithText(label, useUnmergedTree = true).fetchSemanticsNode()
            .config[SemanticsActions.GetTextLayoutResult].action?.invoke(layouts)
        assertFalse(label, layouts.single().hasVisualOverflow)
        assertEquals(label, 1, layouts.single().lineCount)
    }

    /** The words of the riding time are long in Japanese, German and French. */
    @Test
    @Config(qualifiers = "+ja")
    fun theRidingTimeIsNamedInFullInJapanese() =
        assertThirdLabelIsWhole(R.string.share_metric_riding_time)

    @Test
    @Config(qualifiers = "+de")
    fun theRidingTimeIsNamedInFullInGerman() =
        assertThirdLabelIsWhole(R.string.share_metric_riding_time)

    @Test
    @Config(qualifiers = "+fr")
    fun theRidingTimeIsNamedInFullInFrench() =
        assertThirdLabelIsWhole(R.string.share_metric_riding_time)

    @Test
    @Config(qualifiers = "+in")
    fun theRidingTimeIsNamedInFullInIndonesian() =
        assertThirdLabelIsWhole(R.string.share_metric_riding_time)

    private val taps = mutableListOf<String>()

    private var fontScale by mutableFloatStateOf(1f)

    private fun showScreen(state: ShareUiState) = compose.setContent {
        val density = Density(LocalDensity.current.density, fontScale)
        CompositionLocalProvider(LocalDensity provides density) {
            SaltboardTheme(dynamicColor = false) {
                ShareScreenContent(
                    state = state,
                    onClose = {},
                    onOptions = {},
                    onSwapMetric = {},
                    onSurfMode = {},
                    onShowBrand = {},
                    onExport = { _, _ -> },
                    onExportHandled = {},
                    sessionActions = ShareSessionActions(
                        onJoin = { taps += "join" },
                        onUndo = { taps += "undo" },
                        onRetry = { taps += "retry" },
                    ),
                )
            }
        }
    }

    private val single = previewModel(
        previewCase(ShareFormat.Story, ShareMapMode.None, parts = 1),
    ).content
    private val joined = previewModel(
        previewCase(ShareFormat.Story, ShareMapMode.None, parts = 2),
    ).content

    @Test
    fun theOfferStandsAboveThePreview() {
        showScreen(ShareUiState(single, NO_MAP, sessions = ShareSessions(offer = 2)))
        compose.onNodeWithText("Join 2 sessions").performClick()
        assertEquals(listOf("join"), taps)
        compose.onNodeWithText("Save image").assertIsEnabled()
    }

    /** In landscape the offer scrolls with the options, and the last option can be reached. */
    @Test
    @Config(qualifiers = "w800dp-h360dp-land-mdpi")
    fun theOfferLeavesRoomForTheOptionsInLandscape() {
        showScreen(ShareUiState(single, NO_MAP, sessions = ShareSessions(offer = 2)))
        compose.onNodeWithText("Show activity name").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Join 2 sessions").performScrollTo().performClick()
        assertEquals(listOf("join"), taps)
    }

    /** Beside its button a sentence would have one word per line at 200 % font. */
    @Test
    @Config(qualifiers = "w360dp-h800dp-mdpi")
    fun aLargeFontPutsTheButtonUnderItsSentence() {
        showScreen(ShareUiState(single, NO_MAP, sessions = ShareSessions(offer = 2)))
        fun sentence() =
            compose.onNodeWithText("Same sport again within an hour").getUnclippedBoundsInRoot()
        fun button() = compose.onNodeWithText("Join 2 sessions").getUnclippedBoundsInRoot()
        assertTrue(button().left >= sentence().right)
        compose.runOnIdle { fontScale = 2f }
        compose.waitForIdle()
        assertTrue(button().top >= sentence().bottom)
    }

    @Test
    fun aJoinCanBeUndone() {
        val sessions = ShareSessions(joined = true, changed = OutingsEdit.Joined)
        showScreen(ShareUiState(joined, NO_MAP, sessions = sessions))
        compose.onNodeWithText("2 sessions joined").assertExists()
        compose.onNodeWithText("Undo").performClick()
        assertEquals(listOf("undo"), taps)
        compose.onNodeWithText("Separate sessions").assertExists()
    }

    @Test
    fun aMissingPartIsNamedAndStopsTheExport() {
        val sessions = ShareSessions(joined = true, waiting = true, missingPart = 1)
        showScreen(ShareUiState(joined, NO_MAP, sessions = sessions))
        compose.onNodeWithText("Part 1 couldn't be loaded", substring = true).assertExists()
        compose.onNodeWithText("Retry").performClick()
        assertEquals(listOf("retry"), taps)
        compose.onNodeWithText("Save image").assertIsNotEnabled()
        compose.onNodeWithText("Share…").assertIsNotEnabled()
    }

    /** The name often holds the place, so nothing shows it unless the switch is on. */
    @Test
    fun theNameIsOnTheImageOnlyOnRequest() {
        var model by mutableStateOf(
            previewModel(previewCase(ShareFormat.Story, ShareMapMode.None, parts = 1)),
        )
        compose.setContent { ShareCard(model) }
        val name = checkNotNull(single.name).uppercase()
        compose.onNodeWithText(name, substring = true).assertDoesNotExist()
        compose.onNodeWithText("WAKESURF", substring = true).assertExists()
        compose.runOnIdle {
            model = previewModel(
                previewCase(ShareFormat.Story, ShareMapMode.None, parts = 1).copy(showName = true),
            )
        }
        compose.onNodeWithText(name, substring = true).assertExists()
    }

    private companion object {
        const val CARD = "share-card"

        /** MapLibre draws no map on the JVM. */
        val NO_MAP = ShareOptions(mapMode = ShareMapMode.None)
    }
}
