// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.data.update

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Force update and update-check rules (ADR 0011): block, banner, nothing, and the 24 h limit. */
class UpdatePolicyTest {
    private val github = "https://github.com/saltboard/saltboard/releases/latest"

    private fun policy(minimum: String, recommended: String = minimum, message: String? = null) =
        VersionPolicy(
            minimum = SemVer.parse(minimum)!!,
            recommended = SemVer.parse(recommended)!!,
            message = message,
            channels = mapOf("github" to github),
        )

    private fun force(installed: String, policy: VersionPolicy?, dismissed: String? = null) =
        UpdatePolicy.forceUpdate(SemVer.parse(installed), policy, "github", dismissed)

    @Test
    fun belowMinimumIsRequired() {
        val notice = force("0.1.0", policy("0.2.0", message = "Sync fix"))
        assertEquals(
            UpdateNotice.Required(
                installed = "0.1.0",
                minimum = "0.2.0",
                url = github,
                message = "Sync fix",
                notesUrl = "https://github.com/saltboard/saltboard/releases/tag/v0.2.0",
            ),
            notice,
        )
    }

    @Test
    fun aNightlyOfTheMinimumIsBelowIt() {
        // Pre-releases of X compare below X (SemVer): raise minimum only to a released version.
        assertTrue(force("0.2.0-nightly.7", policy("0.2.0")) is UpdateNotice.Required)
        // A nightly of the next version is above it.
        assertNull(force("0.2.1-nightly.1", policy("0.2.0")))
    }

    @Test
    fun belowRecommendedIsABannerUntilDismissed() {
        assertEquals(
            UpdateNotice.Recommended("0.3.0", github, null),
            force("0.2.0", policy("0.1.0", "0.3.0")),
        )
        assertNull(force("0.2.0", policy("0.1.0", "0.3.0"), dismissed = "0.3.0"))
        // A newer recommendation shows again.
        assertTrue(force("0.2.0", policy("0.1.0", "0.4.0"), dismissed = "0.3.0") != null)
    }

    @Test
    fun upToDateOrNoPolicyMeansNothing() {
        assertNull(force("0.3.0", policy("0.1.0", "0.3.0")))
        assertNull(force("1.0.0", policy("0.1.0")))
        assertNull(force("0.0.1", null))
        assertNull(UpdatePolicy.forceUpdate(null, policy("9.0.0"), "github", null))
    }

    @Test
    fun aChannelWithoutUrlIsNotBlocked() {
        assertNull(UpdatePolicy.forceUpdate(SemVer(0, 1, 0), policy("0.2.0"), "fdroid", null))
    }

    @Test
    fun checksRunOnceADayAndRetryHourlyAfterAFailure() {
        val day = UpdatePolicy.CHECK_INTERVAL_MILLIS
        val hour = UpdatePolicy.RETRY_INTERVAL_MILLIS
        val now = 100 * day
        assertTrue(UpdatePolicy.isDue(null, null, now))
        assertFalse(UpdatePolicy.isDue(now - day + 1, now - day + 1, now))
        assertTrue(UpdatePolicy.isDue(now - day, now - day, now))
        // Last success old, last attempt (a failure) recent: wait an hour.
        assertFalse(UpdatePolicy.isDue(now - 3 * day, now - hour + 1, now))
        assertTrue(UpdatePolicy.isDue(now - 3 * day, now - hour, now))
        assertTrue(UpdatePolicy.isDue(null, now - hour, now))
        // Clock set back: due, so a wrong clock cannot stop the check.
        assertTrue(UpdatePolicy.isDue(now + day, now + day, now))
    }

    @Test
    fun availableNeedsTheSameModeANewerVersionAndNoDismissal() {
        val record = UpdateRecord(
            releasesMode = UpdateCheckMode.Stable.key,
            availableVersion = "0.3.0",
            availableUrl = "$PAGE/tag/v0.3.0",
        )
        val installed = SemVer(0, 2, 0)
        assertEquals(
            UpdateNotice.Available("0.3.0", "$PAGE/tag/v0.3.0"),
            UpdatePolicy.available(record, UpdateCheckMode.Stable, installed),
        )
        assertNull(UpdatePolicy.available(record, UpdateCheckMode.Off, installed))
        assertNull(UpdatePolicy.available(record, UpdateCheckMode.Nightly, installed))
        assertNull(UpdatePolicy.available(record, UpdateCheckMode.Stable, SemVer(0, 3, 0)))
        val dismissed = record.copy(dismissedAvailable = "0.3.0")
        assertNull(UpdatePolicy.available(dismissed, UpdateCheckMode.Stable, installed))
        val noUrl = record.copy(availableUrl = null)
        assertNull(UpdatePolicy.available(noUrl, UpdateCheckMode.Stable, installed))
    }

    @Test
    fun stateFromTheStoredFile() {
        val json = """{ "android": { "minimum": "0.2.0", "recommended": "0.3.0",
            "channels": { "github": "$github" } } }"""
        val record = UpdateRecord(versionsJson = json)
        val blocked = UpdatePolicy.state(record, UpdateCheckMode.Off, "0.1.0", "github", true)
        assertTrue(blocked.loaded)
        assertEquals("0.2.0", blocked.required?.minimum)
        assertNull(blocked.banner)
        val banner = UpdatePolicy.state(record, UpdateCheckMode.Off, "0.2.5", "github", true)
        assertNull(banner.required)
        assertTrue(banner.banner is UpdateNotice.Recommended)
        // A broken stored file or an unparsable app version never blocks.
        val brokenRecord = UpdateRecord(versionsJson = "{")
        val broken = UpdatePolicy.state(brokenRecord, UpdateCheckMode.Off, "0.1.0", "github", true)
        assertEquals(UpdateState(loaded = true), broken)
        val local = UpdatePolicy.state(record, UpdateCheckMode.Off, "dev", "github", true)
        assertEquals(UpdateState(loaded = true), local)
    }

    @Test
    fun recommendedWinsOverAvailableAndStoreBuildsSkipTheCheck() {
        val json = """{ "android": { "minimum": "0.1.0", "recommended": "0.3.0",
            "channels": { "github": "$github" } } }"""
        val record = UpdateRecord(
            versionsJson = json,
            releasesMode = UpdateCheckMode.Stable.key,
            availableVersion = "0.4.0",
            availableUrl = "$PAGE/tag/v0.4.0",
        )
        val both = UpdatePolicy.state(record, UpdateCheckMode.Stable, "0.2.0", "github", true)
        assertTrue(both.banner is UpdateNotice.Recommended)
        val dismissed = record.copy(dismissedRecommended = "0.3.0")
        val next = UpdatePolicy.state(dismissed, UpdateCheckMode.Stable, "0.2.0", "github", true)
        assertTrue(next.banner is UpdateNotice.Available)
        val store = UpdatePolicy.state(dismissed, UpdateCheckMode.Stable, "0.2.0", "play", false)
        assertNull(store.banner)
    }

    private companion object {
        const val PAGE = "https://github.com/saltboard/saltboard/releases"
    }
}
