// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.saltboard.core.units.ClockFormat
import io.github.saltboard.core.units.UnitSystem
import io.github.saltboard.data.auth.SessionManager
import io.github.saltboard.data.prefs.AppPreferences
import io.github.saltboard.data.repository.GarminRepository
import io.github.saltboard.data.update.UpdateCheckMode
import io.github.saltboard.data.update.UpdateChecker
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class SettingsViewModel(
    private val preferences: AppPreferences,
    private val session: SessionManager,
    private val repository: GarminRepository,
    /** Settings → Updates (ADR 0011); null hides the section (tests, store builds). */
    private val updates: UpdateChecker? = null,
) : ViewModel() {
    /** True when Settings shows "Updates": only builds distributed through GitHub. */
    val updateCheckAvailable: Boolean = updates?.updateCheckAvailable == true

    /** The optional update check (update channel): Off (default), Stable, Nightly or Canary. */
    val updateCheckMode: StateFlow<UpdateCheckMode> =
        updates?.mode?.stateIn(
            viewModelScope,
            SharingStarted.WhileSubscribed(5_000),
            UpdateCheckMode.Off,
        ) ?: MutableStateFlow(UpdateCheckMode.Off)

    /** Stores [mode]; turning the check on checks right away (then at most once a day). */
    fun setUpdateCheckMode(mode: UpdateCheckMode) {
        updates?.setMode(mode)
    }

    val useDynamicColor: StateFlow<Boolean> =
        preferences.useDynamicColor.stateIn(
            viewModelScope,
            SharingStarted.WhileSubscribed(5_000),
            true,
        )

    fun setUseDynamicColor(enabled: Boolean) {
        viewModelScope.launch { preferences.setUseDynamicColor(enabled) }
    }

    val useTranslucentBars: StateFlow<Boolean> =
        preferences.useTranslucentBars.stateIn(
            viewModelScope,
            SharingStarted.WhileSubscribed(5_000),
            AppPreferences.DEFAULT_TRANSLUCENT_BARS,
        )

    fun setUseTranslucentBars(enabled: Boolean) {
        viewModelScope.launch { preferences.setUseTranslucentBars(enabled) }
    }

    /** "Smooth corners (experimental)" (#42): continuous-curvature corners everywhere. */
    val useSmoothCorners: StateFlow<Boolean> =
        preferences.useSmoothCorners.stateIn(
            viewModelScope,
            SharingStarted.WhileSubscribed(5_000),
            AppPreferences.DEFAULT_SMOOTH_CORNERS,
        )

    fun setUseSmoothCorners(enabled: Boolean) {
        viewModelScope.launch { preferences.setUseSmoothCorners(enabled) }
    }

    /** "Surf art": background scenes and playful comparisons (docs/ux-art.md §4). */
    val surfArt: StateFlow<Boolean> =
        preferences.surfArt.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), true)

    fun setSurfArt(enabled: Boolean) {
        viewModelScope.launch { preferences.setSurfArt(enabled) }
    }

    /** "Show weight": off hides every weigh-in in the app (docs/product.md §3 Settings). */
    val showWeight: StateFlow<Boolean> =
        preferences.showWeight.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), true)

    fun setShowWeight(enabled: Boolean) {
        viewModelScope.launch { preferences.setShowWeight(enabled) }
    }

    /** "Surf mode": always the tropical surf scenes (docs/ux-art.md §4). */
    val surfMode: StateFlow<Boolean> =
        preferences.surfMode.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), false)

    fun setSurfMode(enabled: Boolean) {
        viewModelScope.launch { preferences.setSurfMode(enabled) }
    }

    /** Units of every number shown (docs/ux-units.md); the region default until the user picks. */
    val unitSystem: StateFlow<UnitSystem> =
        preferences.unitSystem.stateIn(
            viewModelScope,
            SharingStarted.WhileSubscribed(5_000),
            preferences.defaultUnitSystem(),
        )

    fun setUnitSystem(units: UnitSystem) {
        viewModelScope.launch { preferences.setUnitSystem(units) }
    }

    /** "Time format" (docs/ux-units.md 6): System, 12-hour or 24-hour. */
    val clockFormat: StateFlow<ClockFormat> =
        preferences.clockFormat.stateIn(
            viewModelScope,
            SharingStarted.WhileSubscribed(5_000),
            ClockFormat.System,
        )

    fun setClockFormat(format: ClockFormat) {
        viewModelScope.launch { preferences.setClockFormat(format) }
    }

    /** Clears the response cache, then calls [onDone] (Settings shows a confirmation snackbar). */
    fun clearCache(onDone: () -> Unit = {}) {
        viewModelScope.launch {
            repository.clearCache()
            onDone()
        }
    }

    /** Wipes key, token and cache; the app then shows Login (SessionManager.authState). */
    fun signOut() {
        viewModelScope.launch { session.signOut() }
    }
}
