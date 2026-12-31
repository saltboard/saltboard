// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.data.auth

/**
 * A place on the device that holds the signed-in user's data and is emptied on sign-out
 * ([SessionManager.signOut]). `AppContainer` lists every one; a new on-disk store adds itself
 * there. "Clear saved data" and "Reset to defaults" (`data.reset.AppReset`) have lists of their
 * own.
 */
fun interface LocalDataWiper {
    /**
     * Deletes this store's data, on disk and in memory. Runs inside [SessionFence.end] or
     * [SessionFence.clear]: it must not write through the fence, or take a lock that a fenced
     * writer holds while it waits for the network.
     */
    suspend fun wipe()
}
