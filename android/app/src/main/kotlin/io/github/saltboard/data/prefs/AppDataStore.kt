// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.data.prefs

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.preferencesDataStore
import kotlin.properties.ReadOnlyProperty

/**
 * The DataStore file [name], as every store of the app creates it. A file that cannot be read any
 * more, for example after a power loss during a write, is replaced by [whenDamaged]: without that,
 * every read of it fails and the app could not start until its data is cleared. Nothing of the
 * damaged file is kept or logged.
 */
internal fun appDataStore(
    name: String,
    whenDamaged: Preferences = emptyPreferences(),
): ReadOnlyProperty<Context, DataStore<Preferences>> = preferencesDataStore(
    name = name,
    corruptionHandler = ReplaceFileCorruptionHandler { whenDamaged },
)
