// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.saltboard.core.ui.AppLocale
import io.github.saltboard.core.ui.FormatSymbols
import io.github.saltboard.core.ui.LocalAppContainer
import io.github.saltboard.core.ui.LocalClockFormat
import io.github.saltboard.core.ui.LocalShowWeight
import io.github.saltboard.core.ui.LocalSystemIs24Hour
import io.github.saltboard.core.ui.LocalUnitSystem
import io.github.saltboard.core.ui.rememberSystemIs24Hour
import io.github.saltboard.core.ui.theme.SaltboardLook
import io.github.saltboard.core.ui.theme.SaltboardTheme
import io.github.saltboard.core.ui.vibe.LocalSurfArt
import io.github.saltboard.core.units.ClockFormat
import io.github.saltboard.feature.update.UpdateGate
import io.github.saltboard.navigation.SaltboardApp

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        val container = (application as SaltboardApplication).container
        // The formatting locale (docs/ux-i18n.md 3.1) and the unit symbols in the app's language
        // for Format (3.2). A per-app language change, and a change of the phone's language without
        // one, recreate the activity, so this runs again then. Whether a change of the phone's
        // language or region alone recreates it while a per-app language is set is not verified
        // (an owner check of #51); until the next start the region read here stays.
        AppLocale.load(container.appLanguage)
        FormatSymbols.load(resources)
        setContent {
            val dynamicColor by container.preferences.useDynamicColor.collectAsStateWithLifecycle(
                initialValue = true,
            )
            val floatingBar by container.preferences.useFloatingBar.collectAsStateWithLifecycle(
                initialValue = false,
            )
            val surfArt by container.preferences.surfArt.collectAsStateWithLifecycle(
                initialValue = true,
            )
            val showWeight by container.preferences.showWeight.collectAsStateWithLifecycle(
                initialValue = true,
            )
            // Units (docs/ux-units.md): the region default until DataStore answers, so the first
            // frame already matches what the user will see.
            val units by container.preferences.unitSystem.collectAsStateWithLifecycle(
                initialValue = container.preferences.defaultUnitSystem(),
            )
            // Time format (docs/ux-units.md 6): System until DataStore answers, the usual choice.
            val clockFormat by container.preferences.clockFormat.collectAsStateWithLifecycle(
                initialValue = ClockFormat.System,
            )
            CompositionLocalProvider(
                LocalAppContainer provides container,
                LocalClockFormat provides clockFormat,
                LocalSystemIs24Hour provides rememberSystemIs24Hour(),
                LocalSurfArt provides surfArt,
                LocalShowWeight provides showWeight,
                LocalUnitSystem provides units,
            ) {
                SaltboardTheme(
                    dynamicColor = dynamicColor,
                    look = if (floatingBar) SaltboardLook.FloatingBar else SaltboardLook.Expressive,
                ) {
                    // Force update (ADR 0011): blocks the app below the published minimum version.
                    UpdateGate(container.updates) { SaltboardApp(container) }
                }
            }
        }
    }
}
