// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.testing

import android.content.Context
import android.content.ContextWrapper
import java.io.File
import java.nio.file.Files

/**
 * A [Context] for JVM tests of classes that only need the app's files folder (DataStore files,
 * share images). The Android stubs return defaults (`unitTests.isReturnDefaultValues`), so only
 * what those classes read is answered: itself as the application context, [files], [cache]
 * and a package name.
 */
class TestContext(
    private val files: File = Files.createTempDirectory("saltboard-files").toFile(),
    private val cache: File = Files.createTempDirectory("saltboard-cache").toFile(),
) : ContextWrapper(null) {
    override fun getApplicationContext(): Context = this

    override fun getFilesDir(): File = files

    override fun getCacheDir(): File = cache

    override fun getPackageName(): String = "io.github.saltboard.test"

    companion object {
        /**
         * One context for the whole test JVM: a `preferencesDataStore` delegate keeps the first
         * store it creates, so every test must see the same files folder.
         */
        val shared: TestContext by lazy { TestContext() }
    }
}
