// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import io.github.saltboard.core.coroutines.suspendRunCatching
import io.github.saltboard.core.ui.AppLocale
import io.github.saltboard.core.ui.FormatSymbols
import io.github.saltboard.navigation.SaltboardRoot
import io.github.saltboard.navigation.SavedByBuild
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(SavedByBuild.ownOrNull(savedInstanceState))
        val container = (application as SaltboardApplication).container
        // The formatting locale (docs/ux-i18n.md 3.1) and the unit symbols in the app's language
        // for Format (3.2). A per-app language change, and a change of the phone's language without
        // one, recreate the activity, so this runs again then. Whether a change of the phone's
        // language or region alone recreates it while a per-app language is set is not verified
        // (an owner check of #51); until the next start the region read here stays.
        AppLocale.load(container.appLanguage)
        FormatSymbols.load(resources)
        setContent { SaltboardRoot(container) }
    }

    /** The app is opened, cold or from the background: what waited too long goes (ADR 0026). */
    override fun onStart() {
        super.onStart()
        val container = (application as SaltboardApplication).container
        container.appScope.launch { val _ = suspendRunCatching { container.outings.removeOver() } }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        SavedByBuild.mark(outState)
    }
}
