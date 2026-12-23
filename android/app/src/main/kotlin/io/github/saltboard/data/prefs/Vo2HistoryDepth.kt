// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.data.prefs

import io.github.saltboard.data.auth.LocalDataWiper
import io.github.saltboard.data.auth.SessionFence
import java.time.LocalDate
import kotlinx.coroutines.flow.first

/**
 * How far back the VO2max history was read on request ("Show earlier",
 * docs/ux-fitness-metrics.md section 3): only a day, never a value. The responses themselves are in
 * the response cache; this says how deep to look for them when the detail opens again. Sign-out
 * forgets it ([wipe]).
 */
interface Vo2HistoryDepth : LocalDataWiper {
    /** The oldest day read, or null when nothing beyond the usual history was read. */
    suspend fun oldestRead(): LocalDate?

    /** The session a read belongs to; taken when the read starts, for [remember]. */
    fun session(): Long

    /**
     * Remembers that the history was read back to [day]; never moves forward. Dropped when the
     * [session] the read started in has ended.
     */
    suspend fun remember(day: LocalDate, session: Long)
}

/** [Vo2HistoryDepth] in [preferences], behind the session [fence]. */
class StoredVo2HistoryDepth(
    private val preferences: AppPreferences,
    private val fence: SessionFence,
) : Vo2HistoryDepth {
    override suspend fun oldestRead(): LocalDate? = preferences.vo2HistoryFrom.first()

    override fun session(): Long = fence.generation()

    override suspend fun remember(day: LocalDate, session: Long) {
        fence.write(session) { preferences.extendVo2History(day) }
    }

    override suspend fun wipe() = preferences.clearVo2History()
}
