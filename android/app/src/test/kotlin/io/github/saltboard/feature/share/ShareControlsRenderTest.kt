// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.share

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import io.github.saltboard.R
import io.github.saltboard.core.metric.Vo2Sport
import io.github.saltboard.core.ui.art.ScenePlace
import io.github.saltboard.core.ui.theme.SaltboardSpacing
import io.github.saltboard.feature.metricdetail.SportToggle
import io.github.saltboard.testing.HAS_LAYOUT
import io.github.saltboard.testing.ShippedLanguageRule
import io.github.saltboard.testing.WindowSize
import io.github.saltboard.testing.assertNoProblems
import io.github.saltboard.testing.holds
import io.github.saltboard.testing.isInside
import io.github.saltboard.testing.shippedLanguages
import io.github.saltboard.testing.showInWindows
import io.github.saltboard.testing.textProblems
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.junit.runner.RunWith
import org.robolectric.ParameterizedRobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * The buttons of the Share screen, and the sports of VO2max, which are the same connected buttons
 * inside a card, in every shipped language on phones from 320 dp and at up to 200 % font: every
 * label is whole, broken only between words and never with a hyphen, and lies inside its button.
 */
@RunWith(ParameterizedRobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = android.app.Application::class)
class ShareControlsRenderTest(private val language: String) {
    private val compose = createAndroidComposeRule<ComponentActivity>()

    @get:Rule
    val rules: RuleChain = RuleChain.outerRule(ShippedLanguageRule(language)).around(compose)

    @Test
    fun noChoiceIsCut() = assertWhole(ShareFormat.entries.size + ShareMapMode.entries.size) {
        val formats = listOf(
            stringResource(R.string.share_format_story, "9:16"),
            stringResource(R.string.share_format_post, "4:5"),
        )
        FormatChoice(formats, ShareFormat.Story) {}
        MapChoice(ShareMapMode.Map) {}
    }

    @Test
    fun noPlaceIsCut() = assertWhole(ScenePlace.entries.size + 1) {
        PlaceChoice(ScenePlace.entries, ScenePlace.Park) {}
    }

    @Test
    fun noSportIsCut() = assertWhole(Vo2Sport.entries.size) {
        Column(Modifier.padding(SaltboardSpacing.cardPadding)) {
            SportToggle(Vo2Sport.Running) {}
        }
    }

    @Test
    fun noExportButtonIsCut() {
        assertWhole(count = 2) { ExportButtons(enabled = true, onSave = {}, onShare = {}) }
        val (save, share) = buttons(WindowSize(widthDp = 411, fontScale = 1f))
        // A label of two lines makes its button higher than the one beside it.
        val bottom = save.positionInRoot.y + save.size.height
        assertTrue("side by side", share.positionInRoot.y < bottom)
        assertTrue("${share.size} is the wider one", share.size.width > save.size.width)
        if (language == "de" || language == "pt-BR") {
            val (first, second) = buttons(WindowSize(widthDp = 360, fontScale = 2f))
            assertEquals("one width", first.size.width, second.size.width)
            val end = first.positionInRoot.y + first.size.height
            assertTrue("one under the other", second.positionInRoot.y >= end)
        }
    }

    private fun assertWhole(count: Int, content: @Composable () -> Unit) {
        compose.showInWindows(WindowSize.PHONES) { Column { content() } }
        assertNoProblems(WindowSize.PHONES.flatMap { size -> problems(size, count) })
    }

    private fun problems(size: WindowSize, count: Int): List<String> {
        val labels = compose.onAllNodes(HAS_LAYOUT and size.holds(), useUnmergedTree = true)
            .fetchSemanticsNodes()
        val buttons = buttons(size)
        assertEquals("$language $size", count, buttons.size)
        assertEquals("$language $size", count, labels.size)
        val outside = buttons.zip(labels).filterNot { (button, label) -> label.isInside(button) }
        return (
            labels.flatMap { it.textProblems(language) } +
                outside.map { "button ${it.first.id}: its label is outside" }
            ).map { "$size: $it" }
    }

    private fun buttons(size: WindowSize) =
        compose.onAllNodes(hasClickAction() and size.holds()).fetchSemanticsNodes()

    companion object {
        @JvmStatic
        @ParameterizedRobolectricTestRunner.Parameters(name = "{0}")
        fun languages(): List<Array<Any>> = shippedLanguages()
    }
}
