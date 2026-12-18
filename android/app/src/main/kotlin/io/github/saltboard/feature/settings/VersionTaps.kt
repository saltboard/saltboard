// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.settings

/** What a tap on the version in Settings → About did (#224). */
enum class VersionTap {
    /** Counted; nothing to show yet. */
    Counted,

    /** The last of the [VersionTaps.NEEDED] taps: the developer options are now on. */
    TurnedOn,

    /** The developer options were already on. */
    AlreadyOn,
}

/**
 * Counts taps on the version, as Android does for its own developer options: the
 * [NEEDED]th tap turns the hidden developer options on. The count lives as long as the Settings
 * screen.
 */
class VersionTaps {
    private var count = 0

    /** Counts one tap; [alreadyOn] when the developer options are on. */
    fun tap(alreadyOn: Boolean): VersionTap {
        if (alreadyOn) {
            count = 0
            return VersionTap.AlreadyOn
        }
        count++
        if (count < NEEDED) return VersionTap.Counted
        count = 0
        return VersionTap.TurnedOn
    }

    companion object {
        /** Taps that turn the developer options on. */
        const val NEEDED = 7
    }
}
