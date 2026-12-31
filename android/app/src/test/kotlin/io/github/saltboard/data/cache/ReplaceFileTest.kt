// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.data.cache

import java.io.File
import java.io.IOException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class ReplaceFileTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val file by lazy { File(folder.root, "store/index.json") }

    private fun names() = file.parentFile?.list().orEmpty().toList()

    @Test
    fun theFileIsReplacedWholeAndItsFolderMade() {
        replaceFile(file) { it.writeText("a long first text") }
        replaceFile(file) {
            it.writeText("second")
            assertEquals("a long first text", file.readText())
        }
        assertEquals("second", file.readText())
        assertEquals(listOf("index.json"), names())
    }

    @Test
    fun aFailedWriteLeavesTheOldFile() {
        replaceFile(file) { it.writeText("old") }
        assertThrows(IOException::class.java) {
            replaceFile(file) {
                it.writeText("ne")
                throw IOException("disk full")
            }
        }
        assertEquals("old", file.readText())
    }

    /**
     * An empty folder in the file's place refuses the rename, as some file systems do for a file.
     */
    @Test
    fun whereTheRenameFailsTheOldFileGoesFirst() {
        file.mkdirs()
        replaceFile(file) { it.writeText("new") }
        assertEquals("new", file.readText())
        assertEquals(listOf("index.json"), names())
    }
}
