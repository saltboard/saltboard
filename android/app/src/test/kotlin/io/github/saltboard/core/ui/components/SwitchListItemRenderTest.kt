// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.ui.components

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import io.github.saltboard.R
import io.github.saltboard.core.ui.art.SurferFilledIcon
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
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.junit.runner.RunWith
import org.robolectric.ParameterizedRobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Every row with a switch, in Settings, in the developer options and on the Share screen, in every
 * shipped language on phones from 360 dp and at up to 200 % font: titles and hints are whole,
 * inside their row and broken only between words, also beside the switch. In a window of 320 dp
 * "Entwickleroptionen" is wider than the whole row at 200 %.
 */
@RunWith(ParameterizedRobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = android.app.Application::class)
class SwitchListItemRenderTest(private val language: String) {
    private val compose = createAndroidComposeRule<ComponentActivity>()

    @get:Rule
    val rules: RuleChain = RuleChain.outerRule(ShippedLanguageRule(language)).around(compose)

    @Test
    fun noWordIsBroken() = assertWhole(SETTINGS.size) {
        SegmentedGroup {
            SETTINGS.forEachIndexed { i, (title, hint) ->
                row { SwitchListItem(title, hint, i % 2 == 0, {}, it) }
            }
        }
    }

    /** "Surf mode" has an icon, which leaves its long words less room. */
    @Test
    fun noWordOfTheShareScreenIsBroken() = assertWhole(SHARE_ROWS) {
        val desert = stringResource(R.string.scene_setting_desert)
        val texts = listOf(
            R.string.share_show_brand to stringResource(R.string.share_show_brand_hint),
            R.string.surf_mode to stringResource(R.string.share_surf_mode_hint_on),
            R.string.surf_mode to stringResource(R.string.share_surf_mode_hint_off, desert),
            R.string.share_hide_ends to stringResource(R.string.share_hide_ends_hint, "200"),
            R.string.share_show_name to stringResource(R.string.share_show_name_hint, "Run"),
            R.string.share_show_place to stringResource(R.string.share_show_place_hint, "Bay"),
        )
        texts.forEachIndexed { i, (title, hint) ->
            val icon = SurferFilledIcon.takeIf { title == R.string.surf_mode }
            SwitchListItem(stringResource(title), hint, i % 2 == 0, {}, icon)
        }
    }

    /** Shows [content], [count] rows, in all [SIZES]: every text is whole and in its row. */
    private fun assertWhole(count: Int, content: @Composable () -> Unit) {
        compose.showInWindows(SIZES) { Column { content() } }
        assertNoProblems(SIZES.flatMap { size -> problems(size, count).map { "$size: $it" } })
    }

    private fun problems(size: WindowSize, count: Int): List<String> {
        val texts = nodes(HAS_LAYOUT and size.holds())
        val rows = nodes(SWITCH and size.holds())
        assertEquals("$language $size", count, rows.size)
        assertEquals("$language $size", 2 * count, texts.size)
        val outside = texts.filterIndexed { i, text -> !text.isInside(rows[i / 2]) }
        return texts.flatMap { it.textProblems(language) } +
            outside.map { "${it.config[SemanticsProperties.Text]} is outside its row" }
    }

    private fun nodes(matcher: SemanticsMatcher): List<SemanticsNode> =
        compose.onAllNodes(matcher, useUnmergedTree = true).fetchSemanticsNodes()
            .sortedBy { it.positionInRoot.y }

    /**
     * The switch stands beside the text while there is room, and the title keeps its line. Either
     * way the row is one stop for TalkBack, high enough to tap.
     */
    @Test
    fun theSwitchLeavesTheSideOnlyForLargeText() = assertSwitchLeavesTheSide {
        SegmentedGroup {
            row {
                SwitchListItem(R.string.surf_mode, R.string.settings_surf_mode_hint, true, {}, it)
            }
        }
    }

    @Test
    fun theSwitchOfTheShareScreenDoesTheSame() = assertSwitchLeavesTheSide {
        SwitchListItem(
            stringResource(R.string.surf_mode),
            stringResource(R.string.share_surf_mode_hint_on),
            true,
            {},
            SurferFilledIcon,
        )
    }

    private fun assertSwitchLeavesTheSide(row: @Composable () -> Unit) {
        val sizes = listOf(WindowSize(360, 1f), WindowSize(360, 2f))
        compose.showInWindows(sizes, row)
        val (beside, below) = sizes.map { size ->
            val row = nodes(SWITCH and size.holds()).single()
            val hint = nodes(HAS_LAYOUT and size.holds()).last()
            val stop = compose.onAllNodes(SWITCH and size.holds()).fetchSemanticsNodes().single()
            assertEquals("read with the switch", 2, stop.config[SemanticsProperties.Text].size)
            assertTrue("$size: ${stop.size}", stop.size.height >= TOUCH_TARGET_DP)
            // What is left of the row after the hint, and under it.
            val start = hint.positionInRoot.x - row.positionInRoot.x
            val end = row.size.width - start - hint.size.width
            (if (language == "ar") start else end) to
                (row.positionInRoot.y + row.size.height - hint.positionInRoot.y - hint.size.height)
        }
        assertTrue("a switch beside the hint: $beside", beside.first > SWITCH_WIDTH_DP)
        assertFalse("a switch beside the hint: $below", below.first > SWITCH_WIDTH_DP)
        assertTrue("a switch under the hint: $below", below.second > SWITCH_HEIGHT_DP)
    }

    companion object {
        private val SWITCH = SemanticsMatcher.keyIsDefined(SemanticsProperties.ToggleableState)
        private val SIZES = WindowSize.PHONES.filter { it.widthDp >= 360 }
        private const val SHARE_ROWS = 6
        private const val SWITCH_WIDTH_DP = 52
        private const val SWITCH_HEIGHT_DP = 32
        private const val TOUCH_TARGET_DP = 48

        /** Title and hint of each setting that is a switch. */
        private val SETTINGS = listOf(
            R.string.settings_profile_picture to R.string.settings_profile_picture_hint,
            R.string.settings_dynamic_color to R.string.settings_dynamic_color_hint,
            R.string.settings_translucent_bars to R.string.settings_translucent_bars_hint,
            R.string.settings_smooth_corners to R.string.settings_smooth_corners_hint,
            R.string.settings_surf_art to R.string.settings_surf_art_hint,
            R.string.surf_mode to R.string.settings_surf_mode_hint,
            R.string.settings_show_weight to R.string.settings_show_weight_hint,
            R.string.dev_options_switch to R.string.dev_options_switch_hint,
            R.string.dev_log_extended to R.string.dev_log_extended_hint,
        )

        @JvmStatic
        @ParameterizedRobolectricTestRunner.Parameters(name = "{0}")
        fun languages(): List<Array<Any>> = shippedLanguages()
    }
}
