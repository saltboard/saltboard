// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.platform

/**
 * The build channel a version name belongs to, read from its SemVer pre-release part
 * (`docs/glossary.md`, ADR 0010 and ADR 0012). The app shows it as a badge in the top bars; a
 * stable release (`1.0.0`) has no channel and no badge.
 *
 * @property id the pre-release identifier that marks the channel (`0.1.0-beta.2`,
 *   `0.1.0-beta.1.nightly.20261207`, `1.1.0-canary.57`, `1.1.0-dev.pr12.3`).
 */
enum class BuildChannel(val id: String) {
    /** A pull-request or local build (`-dev.…`), or a version name that is not SemVer. */
    Dev("dev"),

    /** A build of every push to `main` (`-canary.<run>`). */
    Canary("canary"),

    /** A build of the night (`-nightly.<YYYYMMDD>[.N]`). */
    Nightly("nightly"),

    /** A release before its stable version (`-beta.N`, every release before 1.0.0). */
    Beta("beta"),
    ;

    /** True for the channels of builds made between releases: dev, canary and nightly. */
    val isBuild: Boolean get() = this != Beta

    companion object {
        // MAJOR.MINOR.PATCH[-PRERELEASE][+BUILD], a leading "v" (tags) accepted.
        private val VERSION = Regex(
            "^v?(0|[1-9]\\d*)\\.(0|[1-9]\\d*)\\.(0|[1-9]\\d*)" +
                "(?:-([0-9A-Za-z-]+(?:\\.[0-9A-Za-z-]+)*))?" +
                "(?:\\+[0-9A-Za-z-]+(?:\\.[0-9A-Za-z-]+)*)?$",
        )

        private val BUILDS = listOf(Dev, Canary, Nightly)

        /**
         * The channel of [versionName], or null for a stable release (no pre-release part).
         *
         * - A dev, canary or nightly identifier anywhere in the pre-release part wins, so a nightly
         *   made after a beta (`0.1.0-beta.1.nightly.20261207`) is a nightly.
         * - Any other pre-release (`beta.N`, but also an unknown one such as `rc.1`) is a beta.
         * - A blank or non-SemVer name (a broken local build) is [Dev]: never hide that it is not
         *   a release.
         */
        fun of(versionName: String?): BuildChannel? {
            val match = versionName?.trim()?.let { VERSION.matchEntire(it) } ?: return Dev
            val preRelease = match.groupValues[4]
            if (preRelease.isEmpty()) return null
            val identifiers = preRelease.split('.')
            return identifiers.firstNotNullOfOrNull { id -> BUILDS.firstOrNull { it.id == id } }
                ?: Beta
        }

        /**
         * The channel shown for this app: [Dev] for a dev build ([devBuild], `BuildConfig.DEV_BUILD`)
         * whatever its name, else [of] the [versionName].
         */
        fun ofApp(versionName: String?, devBuild: Boolean): BuildChannel? =
            if (devBuild) Dev else of(versionName)
    }
}
