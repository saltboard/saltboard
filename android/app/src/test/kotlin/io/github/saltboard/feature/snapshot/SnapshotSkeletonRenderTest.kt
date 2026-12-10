// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.snapshot

import androidx.activity.ComponentActivity
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.platform.WindowInfo
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import io.github.saltboard.core.time.SnapshotWindow
import io.github.saltboard.core.ui.theme.SaltboardTheme
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Each Snapshot card's skeleton has the height of the card it stands for (docs/ux-snapshot-tab.md
 * §1.5, no layout jump when the card arrives): the real card drawn with the typical
 * [SnapshotSamples] values is measured against its skeleton on a 360 dp phone at 100 % and 200 %
 * font (where lines wrap and half tiles stack) and at 600 dp. Each loading card is one TalkBack
 * node; while every card loads, one screen node replaces them.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(
    sdk = [35],
    qualifiers = "w600dp-h3000dp-mdpi",
    application = android.app.Application::class,
)
class SnapshotSkeletonRenderTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val today = LocalDate.parse("2026-03-15")
    private val window = SnapshotWindow.MONTHS

    private fun model(
        fitness: CardLoad<FitnessRow> = CardLoad.Loading,
        sleep: CardLoad<SleepCard> = CardLoad.Loading,
        recovery: CardLoad<RecoveryRow> = CardLoad.Loading,
        weight: WeightCard? = null,
    ) = SnapshotModel(
        window = window,
        fitness = fitness,
        sleep = sleep,
        recovery = recovery,
        weight = weight,
        hotSeason = false,
        chartSpan = ChartSpan.MONTHS_12,
    )

    /** One card: the model with its sample values and its TalkBack label while loading. */
    private class Case(val card: SnapshotCardKind, val loading: String, val shown: SnapshotModel)

    private val cases = listOf(
        Case(
            SnapshotCardKind.FITNESS,
            "Loading fitness",
            model(fitness = CardLoad.Ready(SnapshotSamples.fitness(window, today))),
        ),
        Case(
            SnapshotCardKind.SLEEP,
            "Loading sleep",
            model(sleep = CardLoad.Ready(SnapshotSamples.sleep(window, today))),
        ),
        Case(
            SnapshotCardKind.RECOVERY,
            "Loading recovery",
            model(recovery = CardLoad.Ready(SnapshotSamples.recovery(window, today))),
        ),
        Case(
            SnapshotCardKind.WEIGHT,
            "Loading weight",
            model(weight = SnapshotSamples.weight(today)),
        ),
    )

    /** Every card loading (the Weight card too). */
    private val loading = SnapshotSamples.loading(window, showWeight = true)

    @Test
    fun skeletonsHaveTheCardsHeightOnAPhone() = assertSameHeights(widthDp = 360, fontScale = 1f)

    @Test
    fun skeletonsHaveTheCardsHeightAt200PercentFont() =
        assertSameHeights(widthDp = 360, fontScale = 2f)

    @Test
    fun skeletonsHaveTheCardsHeightOnAWideScreen() =
        assertSameHeights(widthDp = 600, fontScale = 1f)

    @Test
    fun everyCardLoadingIsOneScreenNode() {
        render(widthDp = 360, fontScale = 1f) { SnapshotLoading(window, true, today) }
        compose.onNodeWithContentDescription("Loading snapshot").assertExists()
        compose.onNodeWithContentDescription("Loading sleep").assertDoesNotExist()
    }

    @OptIn(ExperimentalTestApi::class)
    @Test
    fun aSkeletonIsNeverAFocusStopAndTakesEveryTouch() {
        val before = FocusRequester()
        var afterFocused = false
        var consumed = false
        render(widthDp = 360, fontScale = 1f) {
            Column {
                Box(Modifier.size(48.dp).focusRequester(before).focusable())
                // The Recovery card (info button) and the Weight card (hint button), loading.
                Box(
                    Modifier.testTag(SKELETON).pointerInput(Unit) {
                        awaitPointerEventScope {
                            while (true) {
                                val event = awaitPointerEvent(PointerEventPass.Main)
                                if (event.changes.any { it.isConsumed }) consumed = true
                            }
                        }
                    },
                ) {
                    SnapshotCardSlot(SnapshotCardKind.RECOVERY, loading, today, null, onRetry = {})
                }
                SnapshotCardSlot(SnapshotCardKind.WEIGHT, loading, today, null, onRetry = {})
                Box(
                    Modifier.size(48.dp).onFocusChanged { afterFocused = it.isFocused }.focusable(),
                )
            }
        }
        compose.runOnIdle { before.requestFocus() }
        // Tab from the box before the skeletons goes straight to the box after them.
        compose.onRoot().performKeyInput { pressKey(Key.Tab) }
        compose.waitForIdle()
        assertTrue("the focus stopped inside a skeleton", afterFocused)
        // A tap on the skeleton never reaches its (invisible) card: the skeleton consumes it.
        compose.onNodeWithTag(SKELETON).performTouchInput { click(center) }
        compose.waitForIdle()
        assertTrue("a touch reached the skeleton's card", consumed)
    }

    /** Every card in [cases] against its skeleton in a window [widthDp] wide at [fontScale]. */
    private fun assertSameHeights(widthDp: Int, fontScale: Float) {
        var case by mutableStateOf(cases.first())
        render(widthDp, fontScale) {
            Column(Modifier.fillMaxWidth()) {
                Box(Modifier.fillMaxWidth().testTag(REAL)) {
                    SnapshotCardSlot(case.card, case.shown, today, null, onRetry = {})
                }
                Box(Modifier.fillMaxWidth().testTag(SKELETON)) {
                    SnapshotCardSlot(case.card, loading, today, null, onRetry = {})
                }
            }
        }
        cases.forEach { next ->
            compose.runOnIdle { case = next }
            compose.waitForIdle()
            val real = height(REAL)
            val skeleton = height(SKELETON)
            val what = "${next.loading}, $widthDp dp, ${fontScale}x: $real vs skeleton $skeleton"
            assertTrue(what, real > 0f)
            assertEquals(what, real, skeleton, 1f)
            compose.onNodeWithContentDescription(next.loading).assertExists()
        }
    }

    /** [content] in a window [widthDp] wide (mdpi: 1 px = 1 dp) at [fontScale]. */
    private fun render(widthDp: Int, fontScale: Float, content: @Composable () -> Unit) {
        compose.setContent {
            CompositionLocalProvider(
                LocalWindowInfo provides FixedWindow(IntSize(widthDp, HEIGHT_DP)),
                LocalDensity provides Density(1f, fontScale),
            ) {
                SaltboardTheme(darkTheme = false, dynamicColor = false) {
                    Box(Modifier.width(widthDp.dp)) { content() }
                }
            }
        }
        compose.waitForIdle()
    }

    private fun height(tag: String): Float =
        compose.onNodeWithTag(tag, useUnmergedTree = true).fetchSemanticsNode().boundsInRoot.height

    /** A window of a fixed size: the width [io.github.saltboard.core.ui.windowWidthDp] reads. */
    private class FixedWindow(private val size: IntSize) : WindowInfo {
        override val isWindowFocused: Boolean = true
        override val containerSize: IntSize get() = size
    }

    private companion object {
        const val REAL = "real"
        const val SKELETON = "skeleton"
        const val HEIGHT_DP = 3000
    }
}
