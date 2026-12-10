// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.share

import io.github.saltboard.testing.TestContext
import java.io.File
import java.nio.file.Files
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Share images live only in `cacheDir/share/` and are wiped before each new one (3.4). */
class ShareFilesTest {
    private val cache: File = Files.createTempDirectory("saltboard-share-cache").toFile()

    @After
    fun tearDown() {
        cache.deleteRecursively()
    }

    @Test
    fun imagesLiveInTheirOwnCacheFolder() {
        assertEquals(File(cache, "share"), ShareFiles.directory(cache))
        assertEquals("image/png", ShareFiles.MIME)
    }

    @Test
    fun cleaningDeletesEveryEarlierImageOnly() {
        val dir = ShareFiles.directory(cache).apply { mkdirs() }
        File(dir, "a.png").writeText("x")
        File(dir, "b.png").writeText("y")
        val other = File(cache, "keep.json").apply { writeText("{}") }

        ShareFiles.clean(cache)

        assertTrue(dir.listFiles().orEmpty().isEmpty())
        assertTrue(other.exists())
        // Cleaning a cache without the folder is fine.
        ShareFiles.clean(File(cache, "missing"))
    }

    @Test
    fun authorityIsThePackagesShareProvider() {
        assertEquals("io.github.saltboard.test.share", ShareFiles.authority(TestContext()))
    }
}
