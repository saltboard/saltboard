// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.legal

import io.github.saltboard.data.fit.GarminProducts
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class OpenSourceNoticesTest {
    /**
     * `* <name> — <licence>` lines of the repository's NOTICE (unit tests run in the app module).
     */
    private fun noticeEntries(): Set<Pair<String, String>> {
        val notice = File("../../NOTICE")
        assertTrue("NOTICE not found at ${notice.absolutePath}", notice.isFile)
        return notice.readLines()
            .filter { it.startsWith("* ") }
            .map { line ->
                val parts = line.removePrefix("* ").split(" — ")
                assertEquals("malformed NOTICE line: $line", 2, parts.size)
                parts[0].trim() to parts[1].trim()
            }
            .toSet()
    }

    @Test
    fun noticeAndInAppListMatch() {
        val notice = noticeEntries()
        // NOTICE always lists the FIT SDK product names ("only in builds made with
        // -PfitProductNames=true"); the app lists them only when this build includes them.
        val fit = OpenSourceNotices.fitSdkProductNames.let { it.name to it.license.title }
        val app = OpenSourceNotices.all.map { it.name to it.license.title }.toSet() +
            (if (GarminProducts.included) emptySet() else setOf(fit))
        assertEquals(GarminProducts.included, OpenSourceNotices.all.any { it.name == fit.first })
        assertEquals("in NOTICE but not in the app", emptySet<Pair<String, String>>(), notice - app)
        assertEquals("in the app but not in NOTICE", emptySet<Pair<String, String>>(), app - notice)
    }

    @Test
    fun everyBundledLicenceTextIsUsed() {
        val used = OpenSourceNotices.all.mapNotNull { it.license.asset }.toSet()
        val bundled = File("src/main/assets/licenses").list().orEmpty().map {
            "licenses/$it"
        }.toSet()
        assertEquals("licence texts nobody lists", emptySet<String>(), bundled - used)
    }

    @Test
    fun everyBundledLicenceTextExists() {
        // Unit tests run in the app module directory.
        OssLicense.entries.mapNotNull { it.asset }.forEach { asset ->
            val file = File("src/main/assets/$asset")
            assertTrue("missing $asset", file.isFile && file.length() > 500)
        }
    }

    @Test
    fun componentsAreUniqueAndLinked() {
        val all = OpenSourceNotices.all
        assertEquals(all.size, all.map { it.name }.toSet().size)
        assertTrue(
            all.all {
                it.url.startsWith("https://") && it.license.url.startsWith("https://")
            },
        )
        // The map shows OpenStreetMap data: its ODbL attribution must be listed.
        assertTrue(all.any { it.license == OssLicense.Odbl })
    }
}
