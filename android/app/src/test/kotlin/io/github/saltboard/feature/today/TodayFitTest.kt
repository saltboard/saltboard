// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.today

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import io.github.saltboard.core.ui.AppLocale
import io.github.saltboard.core.ui.CompactLayout
import io.github.saltboard.testing.HAS_LAYOUT
import io.github.saltboard.testing.ShippedLanguageRule
import io.github.saltboard.testing.WindowSize
import io.github.saltboard.testing.assertNoProblems
import io.github.saltboard.testing.holds
import io.github.saltboard.testing.isInside
import io.github.saltboard.testing.showInWindows
import io.github.saltboard.testing.textLayout
import io.github.saltboard.testing.textProblems
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.rules.RuleChain

/**
 * Shows cards of Today in windows of 320, 360 and 411 dp at 100, 130 and 200 % font and checks that
 * every text of them is whole, in the real fonts: the base of the tests per half of the screen,
 * which run in the shipped languages.
 */
abstract class TodayFitTest(private val language: String) {
    private val compose = createAndroidComposeRule<ComponentActivity>()

    @get:Rule
    val rules: RuleChain = RuleChain.outerRule(ShippedLanguageRule(language)).around(compose)

    /**
     * Shows [cards] (name to card) in every size: no text is cut, breaks inside a word or leaves its
     * card. [skeletons] stand for cards of the same name and must have their height.
     */
    internal fun assertWhole(
        cards: Map<String, @Composable () -> Unit>,
        skeletons: Map<String, @Composable () -> Unit> = emptyMap(),
    ) {
        compose.showInWindows(WindowSize.PHONES) {
            cards.forEach { (name, card) -> Box(Modifier.testTag(name)) { card() } }
            skeletons.forEach { (name, card) -> Box(Modifier.testTag("$name loading")) { card() } }
        }
        val problems = WindowSize.PHONES.flatMap { size ->
            cards.keys.flatMap { name -> textProblems(size, name) } +
                skeletons.keys.mapNotNull { name ->
                    val loaded = node(size, name).size.height
                    val loading = node(size, "$name loading").size.height
                    "$language $size $name: $loaded high, $loading while it loads"
                        .takeIf { loaded != loading }
                }
        }
        assertNoProblems(problems)
    }

    /**
     * The two tiles of [pairs], shown by [assertWhole], share one row wherever the window is wide
     * enough for its text: nothing in them asks for more than half of the screen.
     */
    internal fun assertSideBySide(vararg pairs: String) {
        val apart = WindowSize.PHONES
            .filter { !CompactLayout.tileForm(it.widthDp.toFloat(), it.fontScale).ownRow }
            .flatMap { size -> pairs.map { size to it } }
            .filter { (size, name) ->
                compose.onAllNodes(
                    size.holds() and hasAnyAncestor(hasTestTag(name)) and hasClickAction(),
                    useUnmergedTree = true,
                ).fetchSemanticsNodes().map { it.positionInRoot.y }.distinct().size != 1
            }
        assertNoProblems(apart.map { (size, name) -> "$language $size $name: not in one row" })
    }

    private fun textProblems(size: WindowSize, name: String): List<String> {
        val where = "$language $size $name"
        val card = node(size, name)
        val texts = compose.onAllNodes(
            size.holds() and hasAnyAncestor(hasTestTag(name)) and HAS_LAYOUT,
            useUnmergedTree = true,
        ).fetchSemanticsNodes()
        assertTrue("$where has text", texts.isNotEmpty())
        return texts.flatMap {
            val leaves = "\"${it.textLayout().layoutInput.text}\" leaves the card"
            it.textProblems(language) + listOfNotNull(leaves.takeUnless { _ -> it.isInside(card) })
        }.map { "$where: $it" }
    }

    private fun node(size: WindowSize, tag: String) =
        compose.onAllNodes(size.holds() and hasTestTag(tag), useUnmergedTree = true)
            .fetchSemanticsNodes().single()

    companion object {
        internal fun shippedLanguages(): List<Array<Any>> =
            AppLocale.SHIPPED.map { arrayOf<Any>(it) }
    }
}
