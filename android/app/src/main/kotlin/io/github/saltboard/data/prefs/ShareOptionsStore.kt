// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.data.prefs

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import io.github.saltboard.data.auth.LocalDataWiper
import io.github.saltboard.data.auth.SessionFence
import kotlinx.coroutines.flow.first

private val Context.shareOptionsDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "share_options",
)

/**
 * The Share screen's choices (format, style, map mode, privacy switches) remembered per sport
 * (docs/ux-activity-extras.md 3.1). Stores an opaque text per [sport] key; no activity data, no place.
 * One instance per process (`AppContainer.shareOptions`). Sign-out forgets every choice ([wipe]): the
 * keys name the user's sports. A save that started before the sign-out writes nothing afterwards
 * ([fence]).
 */
class ShareOptionsStore(context: Context, private val fence: SessionFence) : LocalDataWiper {
    private val store = context.applicationContext.shareOptionsDataStore

    /** The saved text for [sport], or null when nothing was saved yet. */
    suspend fun load(sport: String): String? = store.data.first()[key(sport)]

    /**
     * Remembers [encoded] for [sport]. Dropped when the session ends before the write gets its turn
     * (a save queued behind the sign-out wipe).
     */
    suspend fun save(sport: String, encoded: String) {
        val session = fence.generation()
        fence.write(session) { store.edit { it[key(sport)] = encoded } }
    }

    /** Sign-out: forgets every sport's choices. */
    override suspend fun wipe() {
        store.edit { it.clear() }
    }

    private fun key(sport: String) = stringPreferencesKey("share_$sport")
}
