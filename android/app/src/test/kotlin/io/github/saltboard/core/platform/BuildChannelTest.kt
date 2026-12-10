// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.platform

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** The badge's channel from the version name (docs/glossary.md, ADR 0010 and ADR 0012). */
class BuildChannelTest {
    @Test
    fun channelFromThePreReleaseIdentifier() {
        val table = mapOf(
            // Releases.
            "1.0.0" to null,
            "2.3.4" to null,
            "v1.0.0" to null,
            "1.0.0+abc1234" to null,
            "0.1.0-beta.1" to BuildChannel.Beta,
            "0.2.0-beta.1" to BuildChannel.Beta,
            "2.0.0-beta.1" to BuildChannel.Beta,
            "v2.0.0-beta.12" to BuildChannel.Beta,
            // Builds between releases, named after the next release.
            "0.1.0-beta.1.nightly.20261207" to BuildChannel.Nightly,
            "0.1.0-beta.0.nightly.20261207.2" to BuildChannel.Nightly,
            "1.1.0-nightly.20261207" to BuildChannel.Nightly,
            "0.1.0-beta.1.canary.57" to BuildChannel.Canary,
            "1.1.0-canary.57" to BuildChannel.Canary,
            "0.1.0-beta.1.dev.pr12.3" to BuildChannel.Dev,
            "1.1.0-dev.pr12.3" to BuildChannel.Dev,
            "0.1.0-beta.1.dev.local" to BuildChannel.Dev,
            // Any other pre-release is a beta.
            "1.0.0-rc.1" to BuildChannel.Beta,
            "1.0.0-nightlyish" to BuildChannel.Beta,
            // Not SemVer: a broken local build, never shown as a release.
            "" to BuildChannel.Dev,
            "   " to BuildChannel.Dev,
            "1.0" to BuildChannel.Dev,
            "1.0.0-" to BuildChannel.Dev,
            "beta" to BuildChannel.Dev,
            "01.0.0" to BuildChannel.Dev,
            null to BuildChannel.Dev,
        )
        table.forEach { (name, channel) -> assertEquals("'$name'", channel, BuildChannel.of(name)) }
    }

    @Test
    fun devBuildsAreDevWhateverTheirName() {
        assertEquals(BuildChannel.Dev, BuildChannel.ofApp("1.0.0", devBuild = true))
        assertEquals(BuildChannel.Dev, BuildChannel.ofApp("0.1.0-beta.2", devBuild = true))
        assertEquals(null, BuildChannel.ofApp("1.0.0", devBuild = false))
        assertEquals(BuildChannel.Beta, BuildChannel.ofApp("0.1.0-beta.2", devBuild = false))
    }

    @Test
    fun identifiersAreStable() {
        assertEquals(
            listOf("dev", "canary", "nightly", "beta"),
            BuildChannel.entries.map { it.id },
        )
        assertTrue(BuildChannel.Nightly.isBuild)
        assertFalse(BuildChannel.Beta.isBuild)
    }
}
