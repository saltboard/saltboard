// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.qa

import java.io.File
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/**
 * The four parts of [ScreenshotRenderTest] together render every case of a run once, however few
 * there are, and report a bad input once.
 */
class ScreenshotPartsTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val parts: List<() -> List<Array<Any>>> = listOf(
        ScreenshotRenderTestPart1::cases,
        ScreenshotRenderTestPart2::cases,
        ScreenshotRenderTestPart3::cases,
        ScreenshotRenderTestPart4::cases,
    )

    @Before
    fun setOut() {
        System.setProperty(OUT, folder.root.path)
    }

    @After
    fun clear() {
        listOf(OUT, LANGUAGES, SETS).forEach(System::clearProperty)
    }

    @Test
    fun everyCaseIsInOnePart() {
        System.setProperty(LANGUAGES, "en, pl, ar")
        System.setProperty(SETS, """[{}, {"screen":"week"}, {"screen":"month"}]""")
        val expected = QaSets.parse(
            mapOf(
                "languages" to System.getProperty(LANGUAGES),
                "sets" to System.getProperty(SETS),
            ),
        ).flatMap { it.cases() }.mapIndexed { i, case -> i to case.fileName }
        val cases = parts.map { it() }
        assertEquals(expected, cases.flatten().map { it[0] to it[1] }.sortedBy { it.first as Int })
        assertEquals(listOf(3, 2, 2, 2), cases.map { it.size })
    }

    @Test
    fun oneImageLeavesTheOtherPartsEmpty() {
        System.setProperty(LANGUAGES, "en")
        assertEquals(listOf(1, 0, 0, 0), parts.map { it().size })
    }

    @Test
    fun aBadInputIsReportedOnce() {
        System.setProperty(LANGUAGES, "xx")
        val error = assertThrows(QaInputException::class.java) { parts.first()() }
        assertEquals(error.message, File(folder.root, "error.txt").readText())
        assertTrue(parts.drop(1).all { it().isEmpty() })
    }

    @Test
    fun gradleRunsAsManyProcessesAsThereAreParts() {
        assertEquals(ScreenshotRenderTest.PARTS, parts.size)
        val forks = FORKS.find(File("build.gradle.kts").readText())?.groupValues?.get(1)?.toInt()
        assertEquals(ScreenshotRenderTest.PARTS, forks)
    }

    private companion object {
        const val OUT = "qaScreenshots.out"
        const val LANGUAGES = "qaScreenshots.languages"
        const val SETS = "qaScreenshots.sets"
        val FORKS = Regex("^val qaScreenshotsForks = (\\d+)$", RegexOption.MULTILINE)
    }
}
