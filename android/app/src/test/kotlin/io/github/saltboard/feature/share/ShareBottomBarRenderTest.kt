// SPDX-FileCopyrightText: 2027 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.share

import android.graphics.Bitmap
import android.view.View
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.input.InputModeManager
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.core.graphics.Insets
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import io.github.saltboard.R
import io.github.saltboard.core.ui.session.SESSION_PAGE_WIDTH
import io.github.saltboard.core.ui.theme.SaltboardLook
import io.github.saltboard.core.ui.theme.SaltboardTheme
import io.github.saltboard.core.ui.translucent.LocalTranslucentBackdrop
import io.github.saltboard.core.ui.translucent.LocalTranslucentQuality
import io.github.saltboard.core.ui.translucent.TranslucentBackdrop
import io.github.saltboard.core.ui.translucent.TranslucentQuality
import io.github.saltboard.testing.wholeBounds
import io.github.saltboard.testing.settle
import io.github.saltboard.testing.shows
import kotlinx.coroutines.launch
import androidx.compose.ui.unit.dp
import androidx.compose.ui.graphics.layer.drawLayer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * The Share screen and the bar under "Save image" and "Share…" in both looks: with translucent
 * bars only the options run on behind it, and the preview, the end of the options and the image
 * that is handed over are the same as with the standard bars.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(
    sdk = [35],
    qualifiers = "w411dp-h891dp-mdpi",
    application = android.app.Application::class,
)
class ShareBottomBarRenderTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val content = previewModel(
        PreviewCase(
            PreviewSport.Wakesurf,
            ShareFormat.Story,
            ShareMapMode.None,
            ShareStyle.Sunset,
        ),
    ).content

    private var look by mutableStateOf(SaltboardLook.Expressive)
    private var state by mutableStateOf(
        // MapLibre draws no map on the JVM.
        ShareUiState(content, ShareOptions(mapMode = ShareMapMode.None)),
    )
    private val images = mutableListOf<Bitmap>()
    private var summary = ""
    private var outline = 0
    private var label = 0
    private lateinit var view: View
    private lateinit var inputMode: InputModeManager

    private fun show() {
        compose.setContent {
            view = LocalView.current
            inputMode = LocalInputModeManager.current
            SaltboardTheme(darkTheme = false, dynamicColor = false, look = look) {
                outline = MaterialTheme.colorScheme.outline.toArgb()
                label = MaterialTheme.colorScheme.onSurfaceVariant.toArgb()
                summary = shareSummary(content, showName = false)
                CompositionLocalProvider(
                    LocalTranslucentBackdrop provides remember { TranslucentBackdrop() },
                    LocalTranslucentQuality provides TranslucentQuality.Blur,
                ) {
                    ShareScreenContent(
                        state = state,
                        actions = ShareActions(
                            onExport = { image, _ -> images += image },
                            onExportHandled = { state = state.copy(export = ShareExport.Idle) },
                        ),
                        onClose = {},
                    )
                }
            }
        }
        compose.waitForIdle()
    }

    @Test
    fun theLayoutIsThatOfTheStandardBar() = checkLayout()

    @Test
    @Config(fontScale = 2f)
    fun theLayoutIsThatOfTheStandardBarWithLargeText() = checkLayout()

    @Test
    @Config(qualifiers = "+ar")
    fun theLayoutIsThatOfTheStandardBarInArabic() {
        checkLayout()
        assertTrue("mirrored", button(R.string.share_save).left > button(R.string.share_share).left)
    }

    @Test
    @Config(qualifiers = "w800dp-h360dp-land-mdpi")
    fun theLayoutIsThatOfTheStandardBarInLandscape() = checkLayout()

    @Test
    @Config(qualifiers = "w1280dp-h800dp-mdpi")
    fun theButtonsAreAsWideAsAPageOnAWideWindow() {
        checkLayout()
        val save = button(R.string.share_save)
        val share = button(R.string.share_share)
        assertEquals(SESSION_PAGE_WIDTH.value, share.right - save.left, SLACK)
        assertEquals("in the middle", window().center.x, (save.left + share.right) / 2, SLACK)
    }

    /**
     * The standard bar says where the free part of the page ends, which decides the preview's
     * height. With the translucent one the preview and the end of the options are in the same
     * place, at the start and scrolled to the end, which pins the small preview; only the list
     * goes on to the end of the window.
     */
    private fun checkLayout() {
        show()
        val page = list()
        val preview = preview()
        val buttons = buttons()
        val heights = sharePreviewHeights(
            page.bottom - preview.top,
            compose.activity.resources.configuration.fontScale,
        )
        assertEquals("the preview", heights.expanded, preview.height, SLACK)
        assertTrue("$buttons under $page", buttons.first.top >= page.bottom)

        look = SaltboardLook.TranslucentBars
        compose.waitForIdle()
        assertEquals("the preview", preview, preview())
        assertEquals("the buttons", buttons, buttons())
        assertEquals("the start of the options", page.top, list().top, 0f)
        assertEquals("the end of the list", window().bottom, list().bottom, SLACK)

        for (shown in SaltboardLook.entries.reversed()) {
            look = shown
            compose.waitForIdle()
            scrollToEnd()
            assertEquals("$shown: the preview", heights.collapsed, preview().height, SLACK)
            assertEquals("$shown: the last line", page.bottom - MARGIN, lastLine(), SLACK)
        }
    }

    private fun buttons() = button(R.string.share_save) to button(R.string.share_share)

    @Test
    fun theFocusStaysClearOfTheBar() {
        show()
        val barTop = list().bottom
        look = SaltboardLook.TranslucentBars
        compose.runOnIdle { inputMode.requestInputMode(InputMode.Keyboard) }
        val name = hasText(string(R.string.share_show_name))
        compose.onNode(name).performSemanticsAction(SemanticsActions.RequestFocus)
        compose.waitForIdle()
        val bottom = compose.onNode(name).fetchSemanticsNode().wholeBounds.bottom
        assertTrue("$bottom, bar at $barTop", bottom <= barTop + SLACK)
    }

    /** Once: the page is above the bar, which has the inset already. */
    @Test
    fun theNavigationBarIsCountedOnceAndMessagesStandAboveTheButtons() {
        show()
        for (shown in SaltboardLook.entries) {
            look = shown
            coverBottom(0)
            val before = button(R.string.share_save)
            coverBottom(NAVIGATION_BAR)
            val save = button(R.string.share_save)
            assertEquals("$shown", before.bottom - NAVIGATION_BAR, save.bottom, SLACK)
            state = state.copy(export = ShareExport.Saved)
            compose.waitForIdle()
            val message = compose.onNode(hasText(string(R.string.share_saved)))
                .fetchSemanticsNode().wholeBounds
            assertTrue("$shown: $message over $save", message.bottom <= save.top - MARGIN + SLACK)
            compose.mainClock.advanceTimeBy(SNACKBAR_AND_A_HALF_MILLIS)
        }
    }

    private fun coverBottom(px: Int) {
        val insets = WindowInsetsCompat.Builder()
            .setInsets(WindowInsetsCompat.Type.navigationBars(), Insets.of(0, 0, 0, px))
            .build()
        compose.runOnIdle { ViewCompat.dispatchApplyWindowInsets(view, insets) }
        compose.waitForIdle()
    }

    /** TranslucentMaterialTest says that both read over every content. */
    @Test
    @Config(qualifiers = "+xhdpi")
    fun saveImageHasAStrongLabelAndOutlineOnTheBand() {
        look = SaltboardLook.TranslucentBars
        show()
        val save = button(R.string.share_save)
        val image = compose.onRoot().captureToImage().asAndroidBitmap()
        val column = (save.top.toInt() until save.center.y.toInt() - LABEL_PX)
            .count { image.getPixel(save.center.x.toInt(), it) == outline }
        assertEquals("rows of the outline", 2, column)
        val inside = (save.left.toInt() until save.right.toInt()).sumOf { x ->
            (save.top.toInt() until save.bottom.toInt()).count { image.getPixel(x, it) == label }
        }
        assertTrue("$inside px of the label", inside > LABEL_PX)
    }

    @Test
    fun probeLayer() {
        lateinit var layer: androidx.compose.ui.graphics.layer.GraphicsLayer
        lateinit var scope: kotlinx.coroutines.CoroutineScope
        compose.setContent {
            layer = androidx.compose.ui.graphics.rememberGraphicsLayer()
            scope = androidx.compose.runtime.rememberCoroutineScope()
            androidx.compose.foundation.Canvas(androidx.compose.ui.Modifier.size(50.dp)) {
                layer.record { drawRect(androidx.compose.ui.graphics.Color.Red) }
                drawLayer(layer)
            }
        }
        compose.waitForIdle()
        var out: Result<Any>? = null
        scope.launch { out = runCatching { layer.toImageBitmap().asAndroidBitmap().copy(Bitmap.Config.ARGB_8888, false) } }
        compose.settle(20)
        throw AssertionError("probe: $out", out?.exceptionOrNull())
    }

    @Test
    fun theImageHandedOverIsTheSame() {
        show()
        for (shown in SaltboardLook.entries) {
            look = shown
            compose.waitForIdle()
            compose.onNode(hasText(string(R.string.share_save))).performClick()
            compose.settle(20)
            println("probe images ${images.size} failed ${compose.shows(string(R.string.share_failed))}")
        }
        assertEquals("failed ${compose.shows(string(R.string.share_failed))}", SaltboardLook.entries.size, images.size)
        val (standard, translucent) = images
        assertEquals(ShareFormat.Story.widthPx to ShareFormat.Story.heightPx, standard.size())
        assertTrue("not one colour", standard.pixels().distinct().size > COLOURS)
        assertTrue(standard.pixels().contentEquals(translucent.pixels()))
    }

    private fun Bitmap.size() = width to height

    private fun Bitmap.pixels() =
        IntArray(width * height).also { getPixels(it, 0, width, 0, 0, width, height) }

    private fun string(id: Int): String = compose.activity.getString(id)

    private fun window(): Rect = compose.onRoot().fetchSemanticsNode().boundsInRoot

    private fun list(): Rect = compose.onNode(LIST).fetchSemanticsNode().wholeBounds

    private fun button(id: Int): Rect =
        compose.onNode(hasText(string(id))).fetchSemanticsNode().wholeBounds

    private fun preview(): Rect =
        compose.onAllNodes(hasContentDescription(summary), useUnmergedTree = true)
            .fetchSemanticsNodes().map { it.wholeBounds }.maxBy { it.height }

    private fun scrollToEnd() {
        compose.onNode(LIST).performSemanticsAction(SemanticsActions.ScrollBy) {
            val _ = it(0f, FAR)
        }
        compose.waitForIdle()
    }

    /** Where the last text of the options ends. */
    private fun lastLine(): Float = compose
        .onAllNodes(
            SemanticsMatcher.keyIsDefined(SemanticsProperties.Text) and hasAnyAncestor(LIST),
            useUnmergedTree = true,
        )
        .fetchSemanticsNodes().maxOf { it.wholeBounds.bottom }

    private companion object {
        val LIST = SemanticsMatcher.keyIsDefined(SemanticsProperties.VerticalScrollAxisRange)
        const val MARGIN = 16f
        const val SLACK = 1f
        const val FAR = 10_000f
        const val COLOURS = 20

        /** More than half of the label's height, and far fewer pixels than its letters have. */
        const val LABEL_PX = 20

        /** 48 dp, three buttons. */
        const val NAVIGATION_BAR = 48

        /** A short snackbar stays for 4 s. */
        const val SNACKBAR_AND_A_HALF_MILLIS = 6_000L
    }
}
