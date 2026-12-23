// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.today

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import io.github.saltboard.core.ui.AppLocale
import io.github.saltboard.testing.HAS_LAYOUT
import io.github.saltboard.testing.WindowSize
import io.github.saltboard.testing.assertTextIsWhole
import io.github.saltboard.testing.isInside
import io.github.saltboard.testing.phoneLanguage
import io.github.saltboard.testing.showInWindows
import io.github.saltboard.testing.unloadLanguage
import org.junit.After
import org.junit.Assert.assertEquals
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
    val rules: RuleChain = RuleChain.outerRule(phoneLanguage(language)).around(compose)

    @After
    fun tearDown() = unloadLanguage()

    /**
     * Shows [cards] (name to card) in every size: no text is cut, breaks inside a word or leaves its
     * card. [skeletons] stand for cards of the same name and must have their height.
     */
    internal fun assertWhole(
        cards: Map<String, @Composable () -> Unit>,
        skeletons: Map<String, @Composable () -> Unit> = emptyMap(),
    ) {
        compose.showInWindows(language, SIZES) {
            cards.forEach { (name, card) -> Box(Modifier.testTag(name)) { card() } }
            skeletons.forEach { (name, card) -> Box(Modifier.testTag("$name loading")) { card() } }
        }
        SIZES.forEach { size ->
            cards.keys.forEach { name ->
                val where = "$language $size $name"
                val card = node(size, name)
                val texts = compose.onAllNodes(
                    size.holds() and hasAnyAncestor(hasTestTag(name)) and HAS_LAYOUT,
                    useUnmergedTree = true,
                ).fetchSemanticsNodes()
                assertTrue("$where has text", texts.isNotEmpty())
                texts.forEach {
                    it.assertTextIsWhole(where, language)
                    assertTrue("$where: ${it.config} leaves the card", it.isInside(card))
                }
            }
            skeletons.keys.forEach { name ->
                val loaded = node(size, name).size.height
                assertEquals(
                    "$language $size $name",
                    loaded,
                    node(size, "$name loading").size.height,
                )
            }
        }
    }

    private fun node(size: WindowSize, tag: String) =
        compose.onAllNodes(size.holds() and hasTestTag(tag), useUnmergedTree = true)
            .fetchSemanticsNodes().single()

    companion object {
        private val SIZES = listOf(320, 360, 411).flatMap { width ->
            listOf(1f, 1.3f, 2f).map { WindowSize(width, it) }
        }

        internal fun shippedLanguages(): List<Array<Any>> =
            AppLocale.SHIPPED.map { arrayOf<Any>(it) }
    }
}
