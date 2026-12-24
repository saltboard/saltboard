// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.navigation

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.asImageBitmap
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.saltboard.core.ui.LocalAppClock
import io.github.saltboard.core.ui.LocalClockFormat
import io.github.saltboard.core.ui.LocalShowWeight
import io.github.saltboard.core.ui.LocalSystemIs24Hour
import io.github.saltboard.core.ui.LocalUnitSystem
import io.github.saltboard.core.ui.art.LocalSurfArt
import io.github.saltboard.core.ui.components.LocalProfilePicture
import io.github.saltboard.core.ui.map.LocalMapEngine
import io.github.saltboard.core.ui.rememberSystemIs24Hour
import io.github.saltboard.core.ui.theme.CornerStyle
import io.github.saltboard.core.ui.theme.SaltboardLook
import io.github.saltboard.core.ui.theme.SaltboardTheme
import io.github.saltboard.core.units.ClockFormat
import io.github.saltboard.data.prefs.AppPreferences
import io.github.saltboard.di.AppContainer
import io.github.saltboard.di.LocalAppContainer
import io.github.saltboard.feature.update.UpdateGate

/**
 * The whole app as `MainActivity` shows it: the settings read from [AppContainer.preferences]
 * and the map engine ([AppContainer.mapEngine]) provided to every screen, the theme, the force
 * update gate (ADR 0011) and [SaltboardApp].
 * The JVM screenshot renders (android/docs/qa-screenshots.md) draw the same root, so a
 * screenshot shows what the phone shows; they pass [launchRoute] to open a pushed screen (see
 * [SaltboardApp]).
 */
@Composable
fun SaltboardRoot(container: AppContainer, launchRoute: Any? = null) {
    // The look settings: their defaults until DataStore answers, so a cold start with nothing
    // stored draws the default look from the first frame.
    val dynamicColor by container.preferences.useDynamicColor.collectAsStateWithLifecycle(
        initialValue = AppPreferences.DEFAULT_DYNAMIC_COLOR,
    )
    val translucentBars by container.preferences.useTranslucentBars.collectAsStateWithLifecycle(
        initialValue = AppPreferences.DEFAULT_TRANSLUCENT_BARS,
    )
    val smoothCorners by container.preferences.useSmoothCorners.collectAsStateWithLifecycle(
        initialValue = AppPreferences.DEFAULT_SMOOTH_CORNERS,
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
    // The own profile picture (ADR 0022): null, so the glyph, until it is there.
    val picture by container.profilePicture.picture.collectAsStateWithLifecycle()
    CompositionLocalProvider(
        LocalAppContainer provides container,
        LocalAppClock provides container.clock,
        LocalClockFormat provides clockFormat,
        LocalSystemIs24Hour provides rememberSystemIs24Hour(),
        LocalSurfArt provides surfArt,
        LocalShowWeight provides showWeight,
        LocalUnitSystem provides units,
        LocalMapEngine provides container.mapEngine,
        LocalProfilePicture provides remember(picture) { picture?.asImageBitmap() },
    ) {
        SaltboardTheme(
            dynamicColor = dynamicColor,
            look = if (translucentBars) SaltboardLook.TranslucentBars else SaltboardLook.Expressive,
            corners = if (smoothCorners) CornerStyle.Smooth else CornerStyle.Circular,
        ) {
            // Force update (ADR 0011): blocks the app below the published minimum version.
            UpdateGate(container.updates) { SaltboardApp(container, launchRoute) }
        }
    }
}
