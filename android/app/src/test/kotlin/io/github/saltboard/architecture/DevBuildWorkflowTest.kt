// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.architecture

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * A dev build shows in Settings → About the commit of the pull request it was built from. Its
 * workflow runs on `main`, so `GITHUB_SHA` is another commit there and must not reach the build.
 */
class DevBuildWorkflowTest {
    private val steps: List<String> = File("../../.github/workflows/dev-build.yml").readLines()
        .map { it.substringBefore(" #").trim() }

    @Test
    fun theBuildGetsTheCheckedOutCommit() {
        assertEquals(
            listOf("GIT_SHA: \${{ inputs.sha }}"),
            steps.filter { it.startsWith("GIT_SHA") || "GIT_SHA=" in it },
        )
        assertTrue("the commit of main", steps.none { "GITHUB_SHA" in it })
    }
}
