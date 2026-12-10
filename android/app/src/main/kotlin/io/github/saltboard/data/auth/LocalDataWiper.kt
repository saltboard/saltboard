// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.data.auth

/**
 * A place on the device that holds the signed-in user's data and is emptied on sign-out
 * ([SessionManager.signOut]). `AppContainer` lists every one; a new on-disk store adds itself there.
 */
fun interface LocalDataWiper {
    /**
     * Deletes this store's data, on disk and in memory. Runs inside [SessionFence.end]: it must not
     * take a lock that a fenced writer holds while it waits for the network.
     */
    suspend fun wipe()
}
