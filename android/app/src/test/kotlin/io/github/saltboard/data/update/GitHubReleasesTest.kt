// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.data.update

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Release selection per channel (ADR 0011), on synthetic GitHub Releases API answers. */
class GitHubReleasesTest {
    private fun release(
        tag: String,
        prerelease: Boolean,
        draft: Boolean = false,
        url: String = "$PAGE/tag/$tag",
        name: String = "Saltboard $tag",
    ) = """{ "tag_name": "$tag", "prerelease": $prerelease, "draft": $draft,
        "html_url": "$url", "name": "$name", "body": "Notes" }"""

    private fun canary(version: String, sha: String = "abc1234") =
        release("canary", prerelease = true, name = "Saltboard canary $version ($sha)")

    /**
     * Newest first, as the API answers: nightlies of 0.3.0 (two on 2026-12-07) above the latest
     * release 0.2.0.
     */
    private val list = listOf(
        release("nightly-latest", prerelease = true),
        release("nightly/0.3.0-nightly.20261207.2", prerelease = true),
        release("nightly/0.3.0-nightly.20261207", prerelease = true),
        release("nightly/0.3.0-nightly.20261206", prerelease = true),
        release("v0.4.0", prerelease = false, draft = true),
        release("v0.2.0", prerelease = false),
        release("nightly/0.2.0-nightly.20261130", prerelease = true),
        release("v0.1.0", prerelease = false),
        // Not a nightly version, a canary without its version in the title, a dev build tag.
        release("nightly/0.3.0-canary.9", prerelease = true),
        release("canary", prerelease = true, name = "Saltboard canary"),
        release("dev/0.3.0-dev.pr12.1", prerelease = true),
        release("experiment", prerelease = false),
        release("v0.9.0-rc.1", prerelease = false),
        """{ "tag_name": 5 }""",
        "17",
    ).joinToString(",", "[", "]")

    private fun newest(mode: UpdateCheckMode, installed: String) =
        GitHubReleases.newest(GitHubReleases.parse(list)!!, mode, SemVer.parse(installed)!!)

    @Test
    fun parsesOnlyReleasesThatFollowTheTagScheme() {
        assertEquals(
            listOf(
                "nightly/0.3.0-nightly.20261207.2",
                "nightly/0.3.0-nightly.20261207",
                "nightly/0.3.0-nightly.20261206",
                "v0.2.0",
                "nightly/0.2.0-nightly.20261130",
                "v0.1.0",
            ),
            GitHubReleases.parse(list)!!.map { it.tag },
        )
    }

    @Test
    fun stablePicksTheNewestRelease() {
        assertEquals("v0.2.0", newest(UpdateCheckMode.Stable, "0.1.0")?.tag)
        // A nightly user on Stable is offered the release once it is out.
        assertEquals("v0.2.0", newest(UpdateCheckMode.Stable, "0.2.0-nightly.20261130")?.tag)
        assertNull(newest(UpdateCheckMode.Stable, "0.2.0"))
        assertNull(newest(UpdateCheckMode.Stable, "0.3.0-nightly.20261207.2"))
    }

    @Test
    fun nightlyOffersTheNewestNightlyOrStableRelease() {
        val newestNightly = "nightly/0.3.0-nightly.20261207.2"
        assertEquals(newestNightly, newest(UpdateCheckMode.Nightly, "0.2.0")?.tag)
        // The second nightly of a day (".2") is above the first.
        assertEquals(newestNightly, newest(UpdateCheckMode.Nightly, "0.3.0-nightly.20261207")?.tag)
        assertEquals(newestNightly, newest(UpdateCheckMode.Nightly, "0.3.0-nightly.20261206")?.tag)
        assertNull(newest(UpdateCheckMode.Nightly, "0.3.0-nightly.20261207.2"))
        assertNull(newest(UpdateCheckMode.Nightly, "0.3.0"))
        // A canary user who switches to Nightly gets the nightly ("nightly" > "canary").
        assertEquals(newestNightly, newest(UpdateCheckMode.Nightly, "0.3.0-canary.80")?.tag)
        // Nightly never offers the canary.
        val withCanary = GitHubReleases.parse("[${canary("0.4.0-canary.3")}]")!!
        assertNull(GitHubReleases.newest(withCanary, UpdateCheckMode.Nightly, SemVer(0, 2, 0)))
    }

    @Test
    fun canaryReadsItsVersionFromTheTitle() {
        val parsed = GitHubReleases.parse(canary("0.3.0-canary.57", sha = "0123abc"))!!.single()
        assertEquals("canary", parsed.tag)
        assertEquals(ReleaseChannel.Canary, parsed.channel)
        assertEquals(SemVer.parse("0.3.0-canary.57"), parsed.version)
        assertEquals("$PAGE/tag/canary", parsed.url)
        // A title without a canary version is not a canary.
        val badTitles = listOf(
            "Saltboard canary 0.3.0-nightly.1 (abc1234)",
            "Saltboard canary 0.3.0",
            "x",
        )
        badTitles.forEach {
            assertEquals(
                it,
                emptyList<GitHubRelease>(),
                GitHubReleases.parse(release("canary", prerelease = true, name = it)),
            )
        }
        // Only as a pre-release.
        val notPre = release(
            "canary",
            prerelease = false,
            name = "Saltboard canary 0.3.0-canary.5 (abc1234)",
        )
        assertEquals(emptyList<GitHubRelease>(), GitHubReleases.parse(notPre))
    }

    @Test
    fun canaryOffersTheCanaryOrANewerStableRelease() {
        fun pick(installed: String, vararg items: String) = GitHubReleases.newest(
            GitHubReleases.parse(items.joinToString(",", "[", "]"))!!,
            UpdateCheckMode.Canary,
            SemVer.parse(installed)!!,
        )?.version?.toString()
        val stable = release("v0.2.0", prerelease = false)
        assertEquals("0.3.0-canary.60", pick("0.2.0", canary("0.3.0-canary.60"), stable))
        assertEquals("0.3.0-canary.60", pick("0.3.0-canary.59", canary("0.3.0-canary.60"), stable))
        assertNull(pick("0.3.0-canary.60", canary("0.3.0-canary.60"), stable))
        // The canary built while the release was tagged is still named 0.2.0: the release wins.
        assertEquals("0.2.0", pick("0.2.0-canary.40", canary("0.2.0-canary.41"), stable))
        // A nightly user who switches to Canary gets the canary of the same next version.
        assertEquals("0.3.0-canary.60", pick("0.3.0-nightly.20261207", canary("0.3.0-canary.60")))
        // ...but not an older one.
        assertNull(pick("0.3.0-nightly.20261207", canary("0.2.0-canary.10")))
        // Canary never offers nightlies.
        assertNull(pick("0.2.0", release("nightly/0.3.0-nightly.20261207", prerelease = true)))
    }

    @Test
    fun isNewerFollowsSemVerAndChannelSwitches() {
        fun newer(candidate: String, installed: String) =
            GitHubReleases.isNewer(SemVer.parse(candidate)!!, SemVer.parse(installed)!!)
        assertTrue(newer("0.2.0", "0.1.0"))
        assertTrue(newer("0.2.0", "0.2.0-canary.9"))
        assertTrue(newer("0.2.0-nightly.20261207.2", "0.2.0-nightly.20261207"))
        assertTrue(newer("0.2.0-nightly.20261208", "0.2.0-nightly.20261207.3"))
        assertTrue(newer("0.2.0-canary.10", "0.2.0-canary.9"))
        assertTrue(newer("0.2.0-canary.1", "0.2.0-nightly.20261207"))
        assertTrue(newer("0.2.0-nightly.20261207", "0.2.0-canary.99"))
        assertFalse(newer("0.2.0-canary.9", "0.2.0-canary.9"))
        assertFalse(newer("0.2.0-canary.9", "0.2.0-canary.10"))
        assertFalse(newer("0.2.0-canary.9", "0.2.0"))
        assertFalse(newer("0.1.9-canary.9", "0.2.0-nightly.20261207"))
        assertFalse(newer("0.1.0", "0.1.0"))
    }

    @Test
    fun betasBefore1_0AreTheLatestRelease() {
        // ADR 0010: before 1.0.0 every release is a beta published as a normal release.
        val items = listOf(
            release("nightly/0.1.0-beta.2.nightly.20261209", prerelease = true),
            release("v0.1.0-beta.2", prerelease = false),
            release("nightly/0.1.0-beta.1.nightly.20261208", prerelease = true),
            release("v0.1.0-beta.1", prerelease = false),
            release("nightly/0.1.0-beta.0.nightly.20261201", prerelease = true),
            // Not the release scheme: skipped.
            release("v0.1.0-beta", prerelease = false),
            release("v0.1.0-rc.1", prerelease = false),
            release("v0.1.0-beta.1.nightly.5", prerelease = false),
        ).joinToString(",", "[", "]")
        val parsed = GitHubReleases.parse(items)!!
        assertEquals(
            listOf(
                ReleaseChannel.Nightly,
                ReleaseChannel.Stable,
                ReleaseChannel.Nightly,
                ReleaseChannel.Stable,
                ReleaseChannel.Nightly,
            ),
            parsed.map { it.channel },
        )
        fun pick(mode: UpdateCheckMode, installed: String) =
            GitHubReleases.newest(parsed, mode, SemVer.parse(installed)!!)?.tag
        assertEquals("v0.1.0-beta.2", pick(UpdateCheckMode.Stable, "0.1.0-beta.1"))
        // A nightly made after beta.1 is offered beta.2, but never beta.1 again.
        assertEquals("v0.1.0-beta.2", pick(UpdateCheckMode.Stable, "0.1.0-beta.1.nightly.20261208"))
        assertNull(pick(UpdateCheckMode.Stable, "0.1.0-beta.2.nightly.20261209"))
        assertEquals(
            "nightly/0.1.0-beta.2.nightly.20261209",
            pick(UpdateCheckMode.Nightly, "0.1.0-beta.1.nightly.20261208"),
        )
        // A nightly from before the first release is below it.
        assertEquals(
            "nightly/0.1.0-beta.2.nightly.20261209",
            pick(UpdateCheckMode.Nightly, "0.1.0-beta.0.nightly.20261201"),
        )
    }

    @Test
    fun betasOfALaterMajorAreOnlyOnTheNightlyChannel() {
        // After 1.0.0, a 2.0 cycle's betas are GitHub pre-releases, never Latest.
        val items = listOf(
            release("v2.0.0-beta.1", prerelease = true),
            release("v1.4.0", prerelease = false),
        ).joinToString(",", "[", "]")
        val parsed = GitHubReleases.parse(items)!!
        assertEquals(listOf(ReleaseChannel.Beta, ReleaseChannel.Stable), parsed.map { it.channel })
        fun pick(mode: UpdateCheckMode, installed: String) =
            GitHubReleases.newest(parsed, mode, SemVer.parse(installed)!!)?.tag
        assertEquals("v1.4.0", pick(UpdateCheckMode.Stable, "1.3.0"))
        assertNull(pick(UpdateCheckMode.Stable, "1.4.0"))
        assertNull(pick(UpdateCheckMode.Canary, "1.4.0"))
        assertEquals("v2.0.0-beta.1", pick(UpdateCheckMode.Nightly, "1.4.0"))
        // A nightly made once the maintainer set release-as 2.0.0-beta.1 (tools/next-version.sh).
        assertEquals(
            "v2.0.0-beta.1",
            pick(UpdateCheckMode.Nightly, "2.0.0-beta.0.nightly.20270301"),
        )
    }

    @Test
    fun channelSwitchesAfterABeta() {
        fun newer(candidate: String, installed: String) =
            GitHubReleases.isNewer(SemVer.parse(candidate)!!, SemVer.parse(installed)!!)
        assertTrue(newer("0.1.0-beta.1.canary.60", "0.1.0-beta.1.nightly.20261207"))
        assertTrue(newer("0.1.0-beta.1.nightly.20261207", "0.1.0-beta.1.canary.60"))
        assertTrue(newer("0.1.0-beta.2", "0.1.0-beta.1.nightly.20261207"))
        assertTrue(newer("0.1.0-beta.1.canary.1", "0.1.0-beta.1"))
        assertTrue(newer("0.1.0-beta.1", "0.1.0-beta.0.nightly.20261201"))
        // A release is never offered by the channel-switch rule.
        assertFalse(newer("0.1.0-beta.1", "0.1.0-beta.1.nightly.20261207"))
        assertFalse(newer("0.1.0-beta.1", "0.1.0-beta.1.canary.3"))
        // Builds after different releases compare by SemVer only.
        assertFalse(newer("0.1.0-beta.1.canary.99", "0.1.0-beta.2.nightly.20261210"))
        assertTrue(newer("0.1.0-beta.2.canary.1", "0.1.0-beta.1.nightly.20261210"))
    }

    @Test
    fun offNeverOffersAnything() {
        assertNull(newest(UpdateCheckMode.Off, "0.0.1"))
    }

    @Test
    fun theLatestEndpointAnswersOneObject() {
        val latest = GitHubReleases.parse(release("v0.2.0", prerelease = false))!!
        assertEquals(listOf(SemVer(0, 2, 0)), latest.map { it.version })
    }

    @Test
    fun urlsOutsideTheReleasePagesAreReplaced() {
        val parsed = GitHubReleases.parse(
            release("v0.2.0", prerelease = false, url = "https://example.com/x"),
        )!!
        assertEquals("$PAGE/tag/v0.2.0", parsed.single().url)
    }

    @Test
    fun malformedAnswersGiveNull() {
        listOf("", "nope", "\"text\"", "42", "{").forEach {
            assertNull(it, GitHubReleases.parse(it))
        }
        assertEquals(emptyList<GitHubRelease>(), GitHubReleases.parse("[]"))
        // An API error object is not a release.
        val error = GitHubReleases.parse("""{ "message": "Not Found" }""")
        assertEquals(emptyList<GitHubRelease>(), error)
    }

    @Test
    fun modeKeysAreStable() {
        assertEquals(UpdateCheckMode.Off, UpdateCheckMode.fromKey(null))
        assertEquals(UpdateCheckMode.Off, UpdateCheckMode.fromKey("weekly"))
        assertEquals(UpdateCheckMode.Nightly, UpdateCheckMode.fromKey("stable_nightly"))
        assertEquals(UpdateCheckMode.Canary, UpdateCheckMode.fromKey("canary"))
        assertEquals(
            listOf("off", "stable", "stable_nightly", "canary"),
            UpdateCheckMode.entries.map { it.key },
        )
    }

    @Test
    fun everyChannelAlsoOffersStableReleases() {
        assertEquals(emptySet<ReleaseChannel>(), UpdateCheckMode.Off.channels)
        UpdateCheckMode.entries.filter { it != UpdateCheckMode.Off }.forEach {
            assertTrue(it.name, ReleaseChannel.Stable in it.channels)
        }
        assertEquals(
            setOf(ReleaseChannel.Stable, ReleaseChannel.Canary),
            UpdateCheckMode.Canary.channels,
        )
        assertEquals(
            setOf(ReleaseChannel.Stable, ReleaseChannel.Beta, ReleaseChannel.Nightly),
            UpdateCheckMode.Nightly.channels,
        )
    }

    private companion object {
        const val PAGE = "https://github.com/saltboard/saltboard/releases"
    }
}
