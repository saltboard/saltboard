// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.data.update

import io.github.saltboard.core.platform.BuildChannel

/**
 * A Semantic Versioning 2.0.0 version (`MAJOR.MINOR.PATCH[-PRERELEASE][+BUILD]`), ordered by the
 * SemVer precedence rules (ADR 0011):
 *
 * - major, minor and patch compare numerically;
 * - a pre-release sorts **below** its release: `0.2.0-nightly.5 < 0.2.0`;
 * - pre-release identifiers compare left to right, numeric ones numerically (`nightly.9 <
 *   nightly.10`), others in ASCII order, a numeric one below a non-numeric one, and a shorter list
 *   below a longer one with the same start;
 * - build metadata (`+abc`) is ignored, so two versions that differ only there compare equal.
 *
 * Releases before 1.0.0 (and the betas of a later major) are betas, `X.Y.Z-beta.N` (ADR 0010).
 * Nightly, canary and dev builds sort between the last release and the next one
 * (`tools/next-version.sh --build`, `docs/glossary.md`):
 *
 * - next release a beta `X.Y.Z-beta.N`: the builds extend the beta before it,
 *   `X.Y.Z-beta.<N-1>.nightly.<YYYYMMDD>[.N]`, `….canary.<run>`, `….dev.pr<N>.<k>`, so
 *   `0.1.0-beta.1 < 0.1.0-beta.1.canary.57 < 0.1.0-beta.1.nightly.20261207 < 0.1.0-beta.2`
 *   (before the first release `0.1.0-beta.0.nightly.…`, below `0.1.0-beta.1`);
 * - next release a stable `X.Y.Z`: `X.Y.Z-nightly.<YYYYMMDD>[.N]`, `X.Y.Z-canary.<run>`,
 *   `X.Y.Z-dev.pr<N>.<k>`, so `1.0.0 < 1.1.0-canary.5 < 1.1.0-nightly.20270101 < 1.1.0`.
 *
 * Plain precedence puts `canary` below `nightly` (ASCII) for builds after the same release;
 * [GitHubReleases.isNewer] treats a switch between those channels as an update.
 */
data class SemVer(
    val major: Int,
    val minor: Int,
    val patch: Int,
    /** Dot-separated pre-release identifiers; empty for a release. */
    val preRelease: List<String> = emptyList(),
) : Comparable<SemVer> {
    /** True for a pre-release (`-beta.2`, `-nightly.20261207`, `-canary.57`, `-dev.pr12.3`). */
    val isPreRelease: Boolean get() = preRelease.isNotEmpty()

    /**
     * The build channel of a nightly, canary or dev build (its first `nightly`, `canary` or `dev`
     * identifier), null for a release (stable or beta) and any other pre-release.
     */
    val buildChannel: BuildChannel?
        get() = BuildChannel.of(toString())?.takeIf { it.isBuild }

    /**
     * The release a nightly, canary or dev build was made after: the version without its channel
     * identifiers (`0.1.0-beta.1.nightly.20261207` → `0.1.0-beta.1`, `1.1.0-canary.5` → `1.1.0`).
     * The version itself for a release.
     */
    val buildBase: SemVer
        get() {
            val channel = buildChannel ?: return this
            return copy(preRelease = preRelease.takeWhile { it != channel.id })
        }

    /** True for a beta release: `X.Y.Z-beta.N` with a number N (ADR 0010). */
    val isBeta: Boolean
        get() = preRelease.size == 2 && preRelease[0] == BuildChannel.Beta.id &&
            NUMERIC.matches(preRelease[1])

    override fun compareTo(other: SemVer): Int =
        compareValuesBy(this, other, SemVer::major, SemVer::minor, SemVer::patch)
            .takeIf { it != 0 }
            ?: comparePreRelease(preRelease, other.preRelease)

    override fun toString(): String = buildString {
        append(major).append('.').append(minor).append('.').append(patch)
        if (isPreRelease) append('-').append(preRelease.joinToString("."))
    }

    companion object {
        // Up to 9 digits per number, so every part fits an Int. A leading "v" (tags) is accepted.
        private val PATTERN = Regex(
            "^v?(0|[1-9]\\d{0,8})\\.(0|[1-9]\\d{0,8})\\.(0|[1-9]\\d{0,8})" +
                "(?:-([0-9A-Za-z-]+(?:\\.[0-9A-Za-z-]+)*))?" +
                "(?:\\+[0-9A-Za-z-]+(?:\\.[0-9A-Za-z-]+)*)?$",
        )

        private val NUMERIC = Regex("^\\d+$")

        /** [text] as a version, or null when it is not SemVer (surrounding spaces allowed). */
        fun parse(text: String?): SemVer? {
            val match = text?.trim()?.let { PATTERN.matchEntire(it) } ?: return null
            val (major, minor, patch, pre) = match.destructured
            return SemVer(
                major.toInt(),
                minor.toInt(),
                patch.toInt(),
                if (pre.isEmpty()) emptyList() else pre.split('.'),
            )
        }

        private fun comparePreRelease(a: List<String>, b: List<String>): Int = when {
            a.isEmpty() && b.isEmpty() -> 0

            // A release is above any of its pre-releases.
            a.isEmpty() -> 1

            b.isEmpty() -> -1

            else -> a.zip(b).map { (x, y) -> compareIdentifier(x, y) }.firstOrNull { it != 0 }
                ?: compareValues(a.size, b.size)
        }

        private fun compareIdentifier(a: String, b: String): Int {
            val aNumeric = NUMERIC.matches(a)
            val bNumeric = NUMERIC.matches(b)
            return when {
                aNumeric && bNumeric -> compareNumeric(a, b)
                aNumeric -> -1
                bNumeric -> 1
                else -> a.compareTo(b)
            }
        }

        /** Compares two digit strings of any length without overflow (leading zeros ignored). */
        private fun compareNumeric(a: String, b: String): Int {
            val x = a.trimStart('0')
            val y = b.trimStart('0')
            return if (x.length != y.length) compareValues(x.length, y.length) else x.compareTo(y)
        }
    }
}
