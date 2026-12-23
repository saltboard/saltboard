// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0
package io.github.saltboard

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.content.FileProvider

/** Temporary: an exported component that privacy/components.txt does not list. */
class UnlistedReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) = Unit
}

/** Temporary: a provider that privacy/components.txt does not list. */
class UnlistedProvider : FileProvider()
