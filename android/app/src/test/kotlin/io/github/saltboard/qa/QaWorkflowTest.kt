// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.qa

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.robolectric.annotation.Config

/**
 * The choices of `.github/workflows/qa-screenshots.yml` match what the render test knows: every
 * screen, data set and state offered exists, every one that exists is offered, and the defaults
 * parse. A new metric, data set or state therefore fails here until the workflow lists it. Every
 * input Gradle passes to the render (`qaScreenshotInputs` of app/build.gradle.kts) is a settings
 * key of the callable `.github/workflows/qa-render.yml` and is filled in by the dispatch workflow,
 * so a new input cannot be dropped on the way.
 */
class QaWorkflowTest {
    /** The workflow file, from the module folder (Gradle's working folder for tests). */
    private val workflow: List<String> = File(
        "../../.github/workflows/qa-screenshots.yml",
    ).readLines()

    /** The callable render workflow. */
    private val render: List<String> = File("../../.github/workflows/qa-render.yml").readLines()

    /**
     * `qaScreenshotInputs` of app/build.gradle.kts, in lower case: the inputs Gradle passes on.
     * Read the way `qa-render.yml` reads it from the commit it renders (a line starting with
     * `val qaScreenshotInputs`, up to the first `)`), so a declaration that the workflow would not
     * find fails here first.
     */
    private val gradleInputs: List<String> = File("build.gradle.kts").readText().let { script ->
        val list = checkNotNull(INPUTS_DECLARATION.find(script)) {
            "a line starting with `val qaScreenshotInputs` in app/build.gradle.kts"
        }.value
        QUOTED.findAll(list).map { it.groupValues[1].lowercase() }.toList()
    }

    /** The values of a choice input's `options:` list, and its `default:`. */
    private fun choice(input: String): Pair<List<String>, String> {
        val start = workflow.indexOf("      $input:")
        assertTrue("input $input in the workflow", start >= 0)
        val block = workflow.drop(start + 1).takeWhile { it.startsWith("        ") }
        val options = block.mapNotNull { OPTION.matchEntire(it)?.groupValues?.get(1) }
        val default = block.firstNotNullOf { DEFAULT.matchEntire(it)?.groupValues?.get(1) }
        return options.map(::unquote) to unquote(default)
    }

    private fun unquote(value: String) = value.trim().removeSurrounding("\"")

    @Test
    fun screensMatch() {
        val (options, default) = choice("screen")
        assertEquals(QaScreen.ALL.map { it.key }, options)
        QaScreen.parse(default)
    }

    @Test
    fun dataSetsMatch() {
        val (options, default) = choice("data_set")
        assertEquals(QaDataSet.entries.map { it.key }, options)
        QaDataSet.parse(default)
    }

    @Test
    fun statesMatch() {
        val (options, default) = choice("state")
        assertEquals(QaState.entries.map { it.key }, options)
        QaState.parse(default)
    }

    @Test
    fun everyGradleInputIsASettingsKeyOfTheCallableRender() {
        assertEquals(ScreenshotRenderTest.INPUTS, gradleInputs)
        val keys = render.firstNotNullOf { SETTINGS_KEYS.matchEntire(it)?.groupValues?.get(1) }
        assertEquals(gradleInputs, keys.split(' '))
    }

    @Test
    fun theDispatchWorkflowFillsEverySettingsKey() {
        val settings = workflow.dropWhile { !it.trimStart().startsWith("settings:") }
            .drop(1)
            .takeWhile { it.startsWith("        ") }
            .joinToString(" ")
        val keys = SETTING.findAll(settings).map { it.groupValues[1] to it.groupValues[2].toInt() }
        val arguments = ARGUMENT.findAll(settings).map { it.groupValues[1] }.toList()
        assertEquals(gradleInputs, keys.map { it.first }.toList())
        keys.forEach { (key, index) -> assertEquals(key, key, arguments.getOrNull(index)) }
        assertEquals(gradleInputs.size, arguments.size)
    }

    @Test
    fun defaultsParse() {
        val system = choice("system").second
        val request = QaRequest.parse(
            mapOf(
                "system" to system,
                "languages" to choice("languages").second,
            ),
        )
        assertEquals(listOf(QaWindow(411, 914)), request.system.screens)
    }

    /** Gradle resolves the framework jar of one SDK level for a render: the one it runs on. */
    @Test
    fun theRenderRunsOnTheSdkGradleResolves() {
        val sdk = SDK.find(File("build.gradle.kts").readText())?.groupValues?.get(1)?.toInt()
        val config = ScreenshotRenderTest::class.java.getAnnotation(Config::class.java)
        assertEquals(listOf(sdk), config?.sdk?.toList())
    }

    /**
     * The images show the badge of the released app, not DEV; only this job, never a Gradle
     * property, sets it.
     */
    @Test
    fun theRenderHasTheVersionOfTheReleasedApp() {
        assertTrue(render.any { it.trim() == "VERSION_NAME=\"\$(cat ../version.txt)\"" })
    }

    /**
     * Images leave a render only as its artifact: neither render workflow can write (#184). What
     * publishes them, such as `readme-screenshots.yml`, has a job of its own for it.
     */
    @Test
    fun theRenderWorkflowsCannotWriteToTheRepository() {
        listOf("qa-screenshots.yml", "qa-render.yml").forEach { name ->
            val lines = File("../../.github/workflows/$name").readLines()
            assertTrue(name, lines.contains("permissions:") && lines.contains("  contents: read"))
            val writes = lines.filter { WRITE.containsMatchIn(it.substringBefore('#')) }
            assertEquals(name, emptyList<String>(), writes)
        }
    }

    private companion object {
        /** A write permission, or `write-all`. */
        val WRITE = Regex(":\\s*[\"']?write\\b")

        val OPTION = Regex("^ {10}- (.+)$")
        val DEFAULT = Regex("^ {8}default: (.+)$")
        val QUOTED = Regex("\"([A-Z_]+)\"")
        val INPUTS_DECLARATION = Regex("^val qaScreenshotInputs\\b[^)]*", RegexOption.MULTILINE)
        val SDK = Regex("^val qaScreenshotsSdk = (\\d+)$", RegexOption.MULTILINE)
        val SETTINGS_KEYS = Regex("^  SETTINGS_KEYS: (.+)$")

        /** `"key":{n}` of the settings format string; argument `n` is `toJSON(inputs.key …)`. */
        val SETTING = Regex("\"([a-z_]+)\":\\{(\\d+)}")
        val ARGUMENT = Regex("""toJSON\(inputs\.([a-z_]+)\b""")
    }
}
