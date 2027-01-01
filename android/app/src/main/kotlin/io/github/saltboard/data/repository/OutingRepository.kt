// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.data.repository

import io.github.saltboard.data.model.Outings
import io.github.saltboard.data.model.OutingsChange
import io.github.saltboard.data.model.OutingsNotice
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow

/** The sessions the user joined or keeps apart ([Outings]), on the phone until "Log out". */
interface OutingRepository {
    /**
     * The joined sessions as stored now and after every edit. The list, Today, the activity
     * detail, the joined view and the Share screen follow it, so all of them change together.
     */
    val outings: Flow<Outings>

    /** Stores what [change] makes of the joined sessions and returns what it did. */
    suspend fun edit(change: (Outings) -> Outings): OutingsChange

    /**
     * The message about the last edit, shown by the screen that comes next: joining opens the
     * joined view, and separating leaves it. In memory only.
     */
    val notice: StateFlow<OutingsNotice?>

    /** Hands [notice] to the next screen; null once it has been shown. */
    fun setNotice(notice: OutingsNotice?)
}

/**
 * Joined sessions that wait for their account after a change of the key (ADR 0026). No screen shows
 * them; Login says that they are there and can remove them.
 */
interface SetAsideSessions {
    val isSetAside: Flow<Boolean>

    /** Deletes them for good. Throws when that fails. */
    suspend fun removeSetAside()

    /** What a change of the key does to the sessions that are joined now. Never asks Garmin. */
    val onKeyChange: Flow<KeyChangeEffect>

    companion object {
        /** How long they wait. */
        const val DAYS = 30
    }
}

/** What happens to the joined sessions when the key changes (ADR 0026). */
enum class KeyChangeEffect {
    /** Nothing is joined. */
    NoneJoined,

    /** They wait for the same account. */
    Wait,

    /** They are deleted, as nobody could tell later whose they are. */
    Deleted,
}
