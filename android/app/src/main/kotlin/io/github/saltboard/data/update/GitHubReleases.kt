// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.data.update

import io.github.saltboard.core.platform.BuildChannel
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull

/**
 * The optional update check's setting, the **update channel** (Settings → Updates, ADR 0011 and
 * ADR 0012). [Off] by default: the app then never asks GitHub for releases. Every channel also
 * offers a newer stable release. Before 1.0.0 every release is a beta (`vX.Y.Z-beta.N`) published
 * as a normal release marked *Latest* (ADR 0010), so "stable" here means "the newest release".
 *
 * @property key the stored value; never change it.
 */
enum class UpdateCheckMode(val key: String) {
    Off("off"),

    /** Releases `vX.Y.Z` (and the betas before 1.0.0) that are not GitHub pre-releases. */
    Stable("stable"),

    /**
     * Stable releases, the newest `nightly/<version>` pre-release (once a night) and betas of a
     * later major that GitHub marks as pre-releases.
     */
    Nightly("stable_nightly"),

    /** Stable releases and the moving `canary` pre-release (every change on `main`). */
    Canary("canary"),
    ;

    /** The kinds of release this setting offers. */
    val channels: Set<ReleaseChannel>
        get() = when (this) {
            Off -> emptySet()
            Stable -> setOf(ReleaseChannel.Stable)
            Nightly -> setOf(ReleaseChannel.Stable, ReleaseChannel.Beta, ReleaseChannel.Nightly)
            Canary -> setOf(ReleaseChannel.Stable, ReleaseChannel.Canary)
        }

    companion object {
        /** The mode stored as [key]; [Off] for null or an unknown value. */
        fun fromKey(key: String?): UpdateCheckMode = entries.firstOrNull { it.key == key } ?: Off
    }
}

/** Which build channel a GitHub release belongs to (ADR 0012). Dev builds are never releases. */
enum class ReleaseChannel {
    /**
     * `vX.Y.Z`, or a beta `vX.Y.Z-beta.N` before 1.0.0, not a GitHub pre-release (the release
     * marked *Latest*, ADR 0010).
     */
    Stable,

    /**
     * A beta `vX.Y.Z-beta.N` that GitHub marks as a pre-release: the betas of a later major after
     * 1.0.0 (`v2.0.0-beta.1`). Offered on the Nightly channel only.
     */
    Beta,

    /**
     * `nightly/<version>` with a nightly version (`0.1.0-beta.1.nightly.YYYYMMDD[.N]` or
     * `X.Y.Z-nightly.YYYYMMDD[.N]`), a pre-release kept as history.
     */
    Nightly,

    /**
     * The one moving pre-release `canary`, titled `Saltboard canary <version> (sha7)` with a canary
     * version (`0.1.0-beta.1.canary.N` or `X.Y.Z-canary.N`).
     */
    Canary,
}

/** A release on GitHub that the update check may offer. */
data class GitHubRelease(
    val tag: String,
    val version: SemVer,
    /** The release page, always on `https://github.com/saltboard/saltboard/releases/`. */
    val url: String,
    val isPreRelease: Boolean,
    val channel: ReleaseChannel,
)

/**
 * Reads the GitHub Releases API answer (`/releases/latest` and `/releases/tags/canary`: one object;
 * `/releases`: an array) and picks the newest release for an [UpdateCheckMode]. Drafts, the moving
 * `nightly-latest` pointer and anything that does not follow the repo's scheme (`vX.Y.Z`,
 * `vX.Y.Z-beta.N`, `nightly/<nightly version>`, the `canary` release with its version in the
 * title) are skipped.
 */
object GitHubReleases {
    /** Release pages of the public repo; a release's `html_url` must start with it. */
    const val RELEASES_PAGE = "https://github.com/saltboard/saltboard/releases"

    /** Longest API answer accepted, in bytes (ten releases with their notes are far below it). */
    const val MAX_BYTES = 1024L * 1024

    private const val NIGHTLY_PREFIX = "nightly/"

    private const val CANARY_TAG = "canary"

    /** The canary release's title, set by `canary.yml`: `Saltboard canary <version> (<sha7>)`. */
    private val CANARY_TITLE = Regex("^Saltboard canary (\\S+) \\([0-9a-f]{7,40}\\)$")

    /** The releases in [text], or null when it is not a JSON object or array. */
    fun parse(text: String): List<GitHubRelease>? {
        val root = runCatching { Json.parseToJsonElement(text) }.getOrNull()
        val items: List<JsonElement> = when (root) {
            is JsonArray -> root
            is JsonObject -> listOf(root)
            else -> return null
        }
        return items.mapNotNull { (it as? JsonObject)?.let(::release) }
    }

    /**
     * The newest release in [releases] that [mode] accepts and that is newer than [installed]
     * ([isNewer]), or null when there is none ([UpdateCheckMode.Off] always gives null).
     */
    fun newest(
        releases: List<GitHubRelease>,
        mode: UpdateCheckMode,
        installed: SemVer,
    ): GitHubRelease? = releases
        .filter { it.channel in mode.channels && isNewer(it.version, installed) }
        .maxByOrNull { it.version }

    /**
     * True when [candidate] should be offered to a build of version [installed]: it is newer by
     * SemVer, or both are builds made after the same release ([SemVer.buildBase]) on different
     * channels (nightly, canary, dev). The second rule lets a nightly user who switches to Canary
     * get the canary although `canary` sorts below `nightly` in ASCII (ADR 0012); the other way
     * round, SemVer already offers the nightly. A release (stable or beta) is offered only when it
     * is newer by SemVer, so `0.1.0-beta.2` is offered to `0.1.0-beta.1.nightly.20261207` and
     * `0.1.0-beta.1` is not.
     */
    fun isNewer(candidate: SemVer, installed: SemVer): Boolean {
        val candidateChannel = candidate.buildChannel
        val installedChannel = installed.buildChannel
        val switch = candidateChannel != null && installedChannel != null &&
            candidateChannel != installedChannel &&
            candidate.buildBase == installed.buildBase
        return candidate > installed || switch
    }

    private fun release(item: JsonObject): GitHubRelease? {
        val tag = item.string("tag_name") ?: return null
        val draft = item.boolean("draft") ?: true
        val preRelease = item.boolean("prerelease")
        if (draft || preRelease == null) return null
        val (channel, version) = versionOf(tag, preRelease, item.string("name")) ?: return null
        val page = item.string("html_url")
            ?.takeIf { it.startsWith("$RELEASES_PAGE/") }
            ?: "$RELEASES_PAGE/tag/$tag"
        return GitHubRelease(tag, version, page, preRelease, channel)
    }

    /**
     * The channel and version of a release: `vX.Y.Z` or `vX.Y.Z-beta.N` for a stable release (not a
     * GitHub pre-release), `vX.Y.Z-beta.N` marked pre-release for a [ReleaseChannel.Beta],
     * `nightly/<nightly version>` for a nightly, and the `canary` tag with a canary version in its
     * [title] for the canary (both pre-releases on GitHub and in the version).
     */
    private fun versionOf(
        tag: String,
        preRelease: Boolean,
        title: String?,
    ): Pair<ReleaseChannel, SemVer>? = when {
        !preRelease && tag.startsWith("v") ->
            SemVer.parse(tag)
                ?.takeIf { !it.isPreRelease || it.isBeta }
                ?.let { ReleaseChannel.Stable to it }

        preRelease && tag.startsWith("v") ->
            SemVer.parse(tag)
                ?.takeIf { it.isBeta }
                ?.let { ReleaseChannel.Beta to it }

        preRelease && tag.startsWith(NIGHTLY_PREFIX) ->
            SemVer.parse(tag.removePrefix(NIGHTLY_PREFIX).removePrefix("v"))
                ?.takeIf { it.buildChannel == BuildChannel.Nightly }
                ?.let { ReleaseChannel.Nightly to it }

        preRelease && tag == CANARY_TAG ->
            title?.trim()?.let { CANARY_TITLE.matchEntire(it) }
                ?.let { SemVer.parse(it.groupValues[1]) }
                ?.takeIf { it.buildChannel == BuildChannel.Canary }
                ?.let { ReleaseChannel.Canary to it }

        else -> null
    }

    private fun JsonObject.string(key: String): String? =
        (this[key] as? JsonPrimitive)?.takeIf { it.isString }?.content

    private fun JsonObject.boolean(key: String): Boolean? =
        (this[key] as? JsonPrimitive)?.takeUnless { it.isString }?.booleanOrNull
}
