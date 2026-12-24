// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.navigation

import android.os.Bundle
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Only the build that saved a state restores it; any other starts cold. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = android.app.Application::class)
class SavedByBuildTest {
    @Test
    fun aBuildRestoresItsOwnState() {
        val state = Bundle().also { SavedByBuild.mark(it, build = 7) }
        assertSame(state, SavedByBuild.ownOrNull(state, build = 7))
    }

    @Test
    fun theStateOfAnotherBuildIsAColdStart() {
        val state = Bundle().also { SavedByBuild.mark(it, build = 7) }
        assertNull(SavedByBuild.ownOrNull(state, build = 8))
        assertNull("a build that leaves no mark", SavedByBuild.ownOrNull(Bundle(), build = 8))
        assertNull(SavedByBuild.ownOrNull(null, build = 8))
    }
}
