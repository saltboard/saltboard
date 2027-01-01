// SPDX-FileCopyrightText: 2027 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.data.auth

/** How a session ends ([SessionManager.signOut]). */
enum class SessionEnd {
    /** "Log out": everything goes. */
    LogOut,

    /**
     * Garmin rejected the key, or the person replaces it: everything goes but the [OwnWork], which
     * waits for the same account.
     */
    KeyChange,
}

/**
 * What the person made in the app and Garmin cannot send again. [wipe] deletes it ("Log out");
 * after a change of the key it is only set aside (ADR 0026).
 */
interface OwnWork : LocalDataWiper {
    /**
     * Runs before [setAside] and outside the fence, so it may read saved answers, which
     * [SessionFence.end] would block. Never asks Garmin.
     */
    suspend fun prepareSetAside()

    /**
     * Puts the work away where no screen shows it, or deletes it when that fails or nobody could
     * tell later whose it is. Runs inside [SessionFence.end], like [wipe].
     */
    suspend fun setAside()
}
