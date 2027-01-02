// SPDX-FileCopyrightText: 2027 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.spoken

import io.github.saltboard.qa.QaScreen
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * Every screen of the QA job has a transcript or a reason for none, so a new route cannot be
 * forgotten (`QaJobInStepTest` asks for its screen in the job), and no transcript is left over.
 */
class SpokenCasesTest {
    @Test
    fun everyScreenOfTheJobHasATranscript() {
        val written = SpokenCases.ALL.map { it.screen }.toSet()
        val screens = QaScreen.ALL.map { it.key }.toSet()
        assertEquals(
            "Screens without a transcript: add a SpokenCase, or the reason to SpokenCases.WITHOUT",
            emptySet<String>(),
            screens - written - SpokenCases.WITHOUT.keys,
        )
        assertEquals("no such screen", emptySet<String>(), SpokenCases.WITHOUT.keys - screens)
        assertEquals("has one", emptySet<String>(), SpokenCases.WITHOUT.keys intersect written)
    }

    @Test
    fun everyFileBelongsToATranscript() {
        val names = SpokenCases.ALL.map { it.name }
        assertEquals("one name each", names.distinct(), names)
        val files = SpokenTranscriptsTest.FOLDER.list().orEmpty().toSet()
        assertEquals(names.map { "$it.txt" }.toSet(), files)
    }
}
