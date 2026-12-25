// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.ui.components

import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The pure rules of [ConnectedChoiceRow]: whole words and scrolling the selected choice in. */
class ChoiceLabelFitTest {
    @Test
    fun aBreakBetweenWordsKeepsTheLabelWhole() {
        assertTrue(ChoiceLabelFit.breaksBetweenWords("Body fat", listOf(5), Locale.ENGLISH))
        assertTrue(ChoiceLabelFit.breaksBetweenWords("Masse grasse", listOf(6), Locale.FRENCH))
        assertTrue(ChoiceLabelFit.breaksBetweenWords("Poids", emptyList(), Locale.FRENCH))
    }

    @Test
    fun aBreakInsideAWordSplitsIt() {
        // The QA renders' "Körperfet|t", "Körperwa|sser", "Poid|s", "Mass|e".
        assertFalse(ChoiceLabelFit.breaksBetweenWords("Körperfett", listOf(9), Locale.GERMAN))
        assertFalse(ChoiceLabelFit.breaksBetweenWords("Körperwasser", listOf(8), Locale.GERMAN))
        assertFalse(ChoiceLabelFit.breaksBetweenWords("Poids", listOf(4), Locale.FRENCH))
        assertFalse(ChoiceLabelFit.breaksBetweenWords("Masse grasse", listOf(4), Locale.FRENCH))
    }

    /** Korean has spaces between its words; a line may end only there, where the platform can. */
    @Test
    fun aKoreanWordStaysWhole() {
        fun whole(text: String, start: Int, koreanWords: Boolean = true) =
            ChoiceLabelFit.breaksBetweenWords(text, listOf(start), Locale.KOREAN, koreanWords)
        assertTrue(whole("평소보다 높음", 5))
        assertFalse(whole("평소보다 높음", 3))
        assertFalse("a number and its counter", whole("최근 28일", 5))
        assertFalse("a name and its particle", whole("Garmin에서", 6))
        assertTrue("where words cannot be kept", whole("평소보다 높음", 3, koreanWords = false))
    }

    @Test
    fun aBreakAfterAHyphenIsAllowed() {
        assertTrue(ChoiceLabelFit.breaksBetweenWords("Nacht-Ladung", listOf(6), Locale.GERMAN))
    }

    /** "in 90 days" in Arabic: the direction mark before the number belongs to the space. */
    @Test
    fun aBreakBeforeADirectionMarkIsAllowed() {
        val text = "خلال \u200F٩٠ يومًا"
        assertTrue(ChoiceLabelFit.breaksBetweenWords(text, listOf(5), Locale.forLanguageTag("ar")))
    }

    /** Where a viewport of 300 px scrolled to [scroll] goes to show a button. */
    private fun target(start: Int, width: Int, scroll: Int): Int? =
        ChoiceLabelFit.scrollTarget(start, width, scroll, viewport = 300)

    @Test
    fun aShownButtonDoesNotScroll() {
        assertNull(target(start = 100, width = 80, scroll = 50))
    }

    @Test
    fun aButtonPastTheEndScrollsToItsEnd() {
        assertEquals(380, target(start = 500, width = 180, scroll = 0))
    }

    @Test
    fun aButtonBeforeTheStartScrollsToItsStart() {
        assertEquals(40, target(start = 40, width = 100, scroll = 200))
    }

    @Test
    fun aButtonWiderThanTheViewportShowsItsStart() {
        assertEquals(500, target(start = 500, width = 400, scroll = 0))
        assertNull(target(start = 500, width = 400, scroll = 500))
    }
}
