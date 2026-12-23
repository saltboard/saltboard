// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.ui.components

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.text.TextLayoutResult
import io.github.saltboard.R
import io.github.saltboard.core.ui.AppLocale
import io.github.saltboard.core.ui.Format
import io.github.saltboard.core.ui.SourceStatus
import io.github.saltboard.core.ui.theme.SaltboardSpacing
import io.github.saltboard.feature.metricdetail.ChoiceLabelFit
import io.github.saltboard.qa.QaRequest
import io.github.saltboard.testing.InWindow
import io.github.saltboard.testing.ShippedLanguageRule
import io.github.saltboard.testing.WindowSize
import io.github.saltboard.testing.talkBackText
import io.github.saltboard.testing.wholeBounds
import java.time.LocalDateTime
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
 * The attribution line with everything it can say, in every shipped language at 320, 360 and 411 dp
 * and 100, 130 and 200 % font: "Data from Garmin" and the status are always whole, no word breaks
 * inside, nothing overlaps, and TalkBack reads each part once, in one stop that refreshes.
 */
@RunWith(ParameterizedRobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = android.app.Application::class)
class DataSourceLineRenderTest(private val language: String) {
    private val compose = createAndroidComposeRule<ComponentActivity>()

    @get:Rule
    val rules: RuleChain = RuleChain.outerRule(ShippedLanguageRule(language)).around(compose)

    private fun string(id: Int, vararg args: Any) = compose.activity.getString(id, *args)

    private fun statuses(): Map<String, SourceStatus?> {
        val moment = LocalDateTime.parse("2026-09-28T22:40:00")
        val time = Format.timeOfDay(moment.toLocalTime(), is24Hour = false)
        val day = Format.dayMonthTime(moment, is24Hour = false)
        fun asOf(text: String) =
            SourceStatus(string(R.string.freshness_as_of, text), offline = false)
        fun saved(text: String) =
            SourceStatus(string(R.string.freshness_offline, text), offline = true)
        return mapOf(
            "current" to null,
            "asOfTime" to asOf(time),
            "asOfDay" to asOf(day),
            "offlineTime" to saved(time),
            "offlineDay" to saved(day),
            "offline" to SourceStatus(string(R.string.error_offline), offline = true),
        )
    }

    @Test
    fun everyPartIsWholeAndReadOnce() {
        val statuses = statuses()
        compose.setContent {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                WindowSize.PHONES.forEach { size ->
                    InWindow(size) {
                        statuses.forEach { (name, status) ->
                            Box(
                                Modifier.testTag(name)
                                    .padding(horizontal = SaltboardSpacing.gutter),
                            ) { DataSourceLine(status, onRefresh = {}) }
                        }
                    }
                }
            }
        }
        compose.waitForIdle()
        WindowSize.PHONES.forEach { size ->
            statuses.forEach { (name, status) -> checkLine(size, name, status) }
        }
    }

    private fun checkLine(size: WindowSize, name: String, status: SourceStatus?) {
        val where = "$language $size $name"
        val inLine =
            hasAnyAncestor(hasTestTag(name) and hasAnyAncestor(hasTestTag(size.toString())))
        val source = string(R.string.source_garmin)

        val stops = compose.onAllNodes(inLine and CLICKABLE, useUnmergedTree = true)
            .fetchSemanticsNodes()
        val spoken = stops.single().talkBackText()
        listOfNotNull(source, status?.text).forEach {
            assertEquals("$where reads \"$spoken\"", 1, spoken.split(it).size - 1)
        }
        assertFalse("$where reads the dot", spoken.split(", ").any { it == "·" })
        assertEquals(
            string(R.string.freshness_refresh),
            stops.single().config[SemanticsActions.OnClick].label,
        )

        val texts = compose.onAllNodes(inLine and HAS_LAYOUT, useUnmergedTree = true)
            // The dot is not laid out when the status stands under the source.
            .fetchSemanticsNodes().filter { it.text() != "·" }
        val shown = texts.map { it.text() }
        assertTrue("$where shows $shown", source in shown)
        if (status != null) assertTrue("$where shows $shown", status.text in shown)
        val line = stops.single().wholeBounds
        texts.forEach { text ->
            val box = text.wholeBounds
            assertTrue("$where: $box in $line", box.left >= line.left - 1f)
            assertTrue("$where: $box in $line", box.right <= line.right + 1f)
            assertTrue("$where: $box in $line", box.bottom <= line.bottom + 1f)
            checkWhole(where, text)
        }
        texts.forEachIndexed { i, a ->
            texts.drop(i + 1).forEach { b ->
                assertFalse("$where: $shown overlap", a.wholeBounds.overlaps(b.wholeBounds))
            }
        }
    }

    private fun SemanticsNode.text(): String? =
        config.getOrNull(SemanticsProperties.Text)?.single()?.text

    private fun checkWhole(where: String, node: SemanticsNode) {
        val layouts = mutableListOf<TextLayoutResult>()
        node.config[SemanticsActions.GetTextLayoutResult].action?.invoke(layouts)
        val layout = layouts.single()
        val text = layout.layoutInput.text.text
        assertFalse("$where: $text drops lines", layout.multiParagraph.didExceedMaxLines)
        assertTrue(
            "$where: $text is ${layout.multiParagraph.height} high in ${node.size}",
            layout.multiParagraph.height <= node.size.height + 1f,
        )
        val starts = (1 until layout.lineCount).map { layout.getLineStart(it) }
        assertTrue(
            "$where: $text breaks inside a word at $starts",
            ChoiceLabelFit.breaksBetweenWords(text, starts, QaRequest.systemLocale(language)),
        )
    }

    companion object {
        private val CLICKABLE = SemanticsMatcher.keyIsDefined(SemanticsActions.OnClick)
        private val HAS_LAYOUT =
            SemanticsMatcher.keyIsDefined(SemanticsActions.GetTextLayoutResult)

        @JvmStatic
        @ParameterizedRobolectricTestRunner.Parameters(name = "{0}")
        fun languages(): List<Array<Any>> = AppLocale.SHIPPED.map { arrayOf<Any>(it) }
    }
}
