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
 * download them from Maven Central itself, past that verification.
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
    }
}
