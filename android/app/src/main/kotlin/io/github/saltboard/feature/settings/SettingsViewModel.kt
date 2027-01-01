// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.saltboard.core.units.ClockFormat
import io.github.saltboard.core.units.UnitSystem
import io.github.saltboard.data.auth.SessionEnd
import io.github.saltboard.data.auth.SessionManager
import io.github.saltboard.data.devlog.DeveloperOptions
import io.github.saltboard.data.model.AppTheme
import io.github.saltboard.data.model.ColorStyle
import io.github.saltboard.data.prefs.AppPreferences
import io.github.saltboard.data.repository.KeyChangeEffect
import io.github.saltboard.data.repository.ProfilePicture
import io.github.saltboard.data.repository.SetAsideSessions
import io.github.saltboard.data.reset.AppReset
import io.github.saltboard.data.reset.ResetMessagePlace
import io.github.saltboard.data.reset.ResetOutcome
import io.github.saltboard.data.update.UpdateCheckMode
import io.github.saltboard.data.update.UpdateChecker
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/**
 * Everything the Settings screen shows that can change: the stored settings and the update check.
 * Before the settings are read it holds their defaults. "Surf art" is not here: the screen reads
 * it from `LocalSurfArt`, like every other screen.
 */
data class SettingsUiState(
    /** "Theme": like the phone, light or dark (ADR 0025). */
    val theme: AppTheme = AppPreferences.DEFAULT_THEME,
    /** "Colors": how strong the colours of cards and charts are. */
    val colorStyle: ColorStyle = AppPreferences.DEFAULT_COLOR_STYLE,
    val useDynamicColor: Boolean = AppPreferences.DEFAULT_DYNAMIC_COLOR,
    val useTranslucentBars: Boolean = AppPreferences.DEFAULT_TRANSLUCENT_BARS,
    /** "Smooth corners (experimental)" (#42): continuous curvature on rounded rectangles. */
    val useSmoothCorners: Boolean = AppPreferences.DEFAULT_SMOOTH_CORNERS,
    /** "Surf mode": always the tropical surf scenes (docs/ux-art.md §4). */
    val surfMode: Boolean = false,
    /** "Show weight": off hides every weigh-in in the app (docs/product.md §3 Settings). */
    val showWeight: Boolean = true,
    /** Units of every number shown (docs/ux-units.md); the region default until the user picks. */
    val unitSystem: UnitSystem = UnitSystem.Metric,
    /** "Time format" (docs/ux-units.md 6): System, 12-hour or 24-hour. */
    val clockFormat: ClockFormat = ClockFormat.System,
    /** The optional update check (update channel): Off (default), Stable, Nightly or Canary. */
    val updateCheckMode: UpdateCheckMode = UpdateCheckMode.Off,
    /** The hidden developer options are on (#224): Settings shows their row. */
    val developerOptions: Boolean = false,
    /** "Show my Garmin profile picture" (ADR 0022). */
    val showProfilePicture: Boolean = false,
)

class SettingsViewModel(
    private val preferences: AppPreferences,
    private val session: SessionManager,
    private val reset: AppReset,
    /** Settings → Updates (ADR 0011); null hides the section (tests, store builds). */
    private val updates: UpdateChecker? = null,
    /** The hidden developer options (#224); null: the version taps do nothing (tests). */
    private val developerOptions: DeveloperOptions? = null,
    /** The own Garmin profile picture; null: its switch does nothing (tests). */
    private val profilePicture: ProfilePicture? = null,
    /** The joined sessions, which outlive a change of the key; null: none are joined (tests). */
    joined: SetAsideSessions? = null,
) : ViewModel() {
    private val versionTaps = VersionTaps()

    /** True when Settings shows "Updates": only builds distributed through GitHub. */
    val updateCheckAvailable: Boolean = updates?.updateCheckAvailable == true

    /** The settings, combined from their flows into one state. */
    val state: StateFlow<SettingsUiState> = combine(
        combine(
            preferences.look,
            preferences.surfMode,
            preferences.theme,
        ) { look, surfMode, theme ->
            SettingsUiState(
                theme = theme,
                colorStyle = look.colorStyle,
                useDynamicColor = look.dynamicColor,
                useTranslucentBars = look.translucentBars,
                useSmoothCorners = look.smoothCorners,
                surfMode = surfMode,
            )
        },
        preferences.showWeight,
        preferences.unitSystem,
        preferences.clockFormat,
        updates?.mode ?: flowOf(UpdateCheckMode.Off),
    ) { look, showWeight, unitSystem, clockFormat, updateCheckMode ->
        look.copy(
            showWeight = showWeight,
            unitSystem = unitSystem,
            clockFormat = clockFormat,
            updateCheckMode = updateCheckMode,
        )
    }.combine(developerOptions?.enabled ?: flowOf(false)) { settings, developer ->
        settings.copy(developerOptions = developer)
    }.combine(preferences.showProfilePicture) { settings, picture ->
        settings.copy(showProfilePicture = picture)
    }.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5_000),
        SettingsUiState(unitSystem = preferences.defaultUnitSystem()),
    )

    /** What "Replace key" does to the joined sessions; its question says so. */
    val onKeyChange: StateFlow<KeyChangeEffect> =
        (joined?.onKeyChange ?: flowOf(KeyChangeEffect.NoneJoined)).stateIn(
            viewModelScope,
            SharingStarted.WhileSubscribed(5_000),
            KeyChangeEffect.NoneJoined,
        )

    /**
     * Counts a tap on the version; the 7th turns the developer options on (#224). Settings shows
     * a short message for [VersionTap.TurnedOn] and [VersionTap.AlreadyOn].
     */
    fun tapVersion(): VersionTap {
        val options = developerOptions ?: return VersionTap.Counted
        val tap = versionTaps.tap(alreadyOn = options.enabled.value)
        if (tap == VersionTap.TurnedOn) viewModelScope.launch { options.setEnabled(true) }
        return tap
    }

    /** Stores [mode]; turning the check on checks right away (then at most once a day). */
    fun setUpdateCheckMode(mode: UpdateCheckMode) {
        updates?.setMode(mode)
    }

    /** Only stores [theme]: the app follows the stored value (`SaltboardApplication`). */
    fun setTheme(theme: AppTheme) {
        viewModelScope.launch { preferences.setTheme(theme) }
    }

    fun setColorStyle(style: ColorStyle) {
        viewModelScope.launch { preferences.setColorStyle(style) }
    }

    fun setUseDynamicColor(enabled: Boolean) {
        viewModelScope.launch { preferences.setUseDynamicColor(enabled) }
    }

    fun setUseTranslucentBars(enabled: Boolean) {
        viewModelScope.launch { preferences.setUseTranslucentBars(enabled) }
    }

    fun setUseSmoothCorners(enabled: Boolean) {
        viewModelScope.launch { preferences.setUseSmoothCorners(enabled) }
    }

    fun setSurfArt(enabled: Boolean) {
        viewModelScope.launch { preferences.setSurfArt(enabled) }
    }

    fun setShowWeight(enabled: Boolean) {
        viewModelScope.launch { preferences.setShowWeight(enabled) }
    }

    /** Off also deletes the picture and ends a running load. */
    fun setShowProfilePicture(enabled: Boolean) {
        viewModelScope.launch { profilePicture?.setShown(enabled) }
    }

    fun setSurfMode(enabled: Boolean) {
        viewModelScope.launch { preferences.setSurfMode(enabled) }
    }

    fun setUnitSystem(units: UnitSystem) {
        viewModelScope.launch { preferences.setUnitSystem(units) }
    }

    fun setClockFormat(format: ClockFormat) {
        viewModelScope.launch { preferences.setClockFormat(format) }
    }

    /**
     * "Clear saved data" ([AppReset.clearSavedData]); [onDone] gets whether all of it is gone
     * (Settings shows a snackbar).
     */
    fun clearCache(onDone: (Boolean) -> Unit = {}) {
        viewModelScope.launch { onDone(reset.clearSavedData()) }
    }

    /** How the last "Reset to defaults" ended, until its message was shown. */
    val resetOutcome: StateFlow<ResetOutcome?> = reset.outcome

    /** "Reset to defaults": runs on when Settings closes; [resetOutcome] says how it ended. */
    fun resetToDefaults() = reset.resetToDefaults()

    /** Whether Settings, not Today, shows the message about [outcome]. */
    fun mayShowResetMessage(outcome: ResetOutcome): Boolean =
        reset.mayShow(outcome, ResetMessagePlace.Settings)

    /** The message about [outcome] was shown. */
    fun resetMessageShown(outcome: ResetOutcome) = reset.messageShown(outcome)

    /** "Log out": wipes everything; the app then shows Login (SessionManager.authState). */
    fun signOut() {
        viewModelScope.launch { session.signOut() }
    }

    /** "Replace key": the same, but joined sessions wait for the same account ([onKeyChange]). */
    fun replaceKey() {
        viewModelScope.launch { session.signOut(SessionEnd.KeyChange) }
    }
}
