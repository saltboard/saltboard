// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.security

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Robolectric takes its Android framework jars only from the directory the Gradle build fills
 * (`robolectricJars` in `app/build.gradle.kts`, #209), whose jars dependency verification checks
 * against `gradle/verification-metadata.xml`. Without `robolectric.dependency.dir` it would
 * download them from Maven Central itself, past that verification. Each SDK level has its own
 * Gradle configuration: one configuration would keep only the highest version of the module.
 */
class RobolectricJarsTest {
    @Test
    fun robolectricReadsItsJarsFromTheVerifiedDirectory() {
        val path = System.getProperty("robolectric.dependency.dir")
        assertNotNull("robolectric.dependency.dir is not set", path)
        // A robolectric-deps.properties property would take precedence over the directory.
        assertNull(System.getProperty("robolectric-deps.properties"))
        val dir = File(path.orEmpty())
        assertTrue("$dir is not a directory", dir.isDirectory)
        val names = dir.list().orEmpty().sorted()
        assertTrue("no Android framework jars in $dir", names.isNotEmpty())
        assertEquals(
            "only android-all-instrumented jars",
            emptyList<String>(),
            names.filterNot { it.startsWith("android-all-instrumented-") && it.endsWith(".jar") },
        )
        // Every SDK level the tests run on has its jar.
        val missing = sdkLevelsInTests().filterNot { level ->
            val android = ANDROID_VERSIONS[level]
            android != null && names.any { it.startsWith("android-all-instrumented-$android-") }
        }
        assertEquals("SDK levels without a jar in libs.versions.toml", emptyList<Int>(), missing)
    }

    /** The SDK levels of every `@Config(sdk = [...])` in the test sources. */
    private fun sdkLevelsInTests(): Set<Int> {
        val root = listOf(File("src/test/kotlin"), File("app/src/test/kotlin"))
            .first { it.isDirectory }
        return root.walk().filter { it.extension == "kt" }
            .flatMap { SDK_LIST.findAll(it.readText()) }
            .flatMap { match -> match.groupValues[1].split(',').map { it.trim().toInt() } }
            .toSet()
            .also { assertTrue("no @Config(sdk = ...) found under $root", it.isNotEmpty()) }
    }

    private companion object {
        val SDK_LIST = Regex("""sdk = \[([0-9, ]+)]""")

        /** API level -> the Android version that starts Robolectric's jar version. */
        val ANDROID_VERSIONS = mapOf(31 to "12", 33 to "13", 35 to "15")
    }
}
