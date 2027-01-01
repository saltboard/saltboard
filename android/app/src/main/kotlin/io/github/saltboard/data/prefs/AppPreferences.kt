// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.data.prefs

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import io.github.saltboard.core.units.ClockFormat
import io.github.saltboard.core.units.UnitSystem
import io.github.saltboard.data.model.AppTheme
import io.github.saltboard.data.model.ColorStyle
import io.github.saltboard.data.model.TodayArrangement
import java.time.LocalDate
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

private val Context.appPrefsDataStore: DataStore<Preferences> by appDataStore(
    name = "saltboard_prefs",
)

/** Non-secret user preferences. Add new settings here (one key + one flow + one setter). */
class AppPreferences internal constructor(
    private val store: DataStore<Preferences>,
    /**
     * The phone's region (ISO country code) for the default units: the system locales' region,
     * never the process default's, which a per-app language replaces (docs/ux-units.md 2).
     */
    private val region: () -> String?,
) {
    constructor(
        context: Context,
        region: () -> String?,
    ) : this(context.applicationContext.appPrefsDataStore, region)

    /**
     * Units for every number shown (docs/ux-units.md): the user's choice from Login or Settings,
     * else the default for the phone's region ([UnitSystem.defaultFor]). Follows region changes
     * until the user picks one.
     */
    val unitSystem: Flow<UnitSystem> = store.data.map {
        UnitSystem.fromKey(it[KEY_UNITS]) ?: defaultUnitSystem()
    }

    /** What [unitSystem] is before the user has chosen. */
    fun defaultUnitSystem(): UnitSystem = UnitSystem.defaultFor(region())

    suspend fun setUnitSystem(units: UnitSystem) {
        store.edit { it[KEY_UNITS] = units.key }
    }

    /**
     * "Time format" (docs/ux-units.md 6): System (the default, the phone's 12/24-hour setting),
     * 12-hour or 24-hour, from Login or Settings.
     */
    val clockFormat: Flow<ClockFormat> = store.data.map {
        ClockFormat.fromKey(it[KEY_CLOCK_FORMAT]) ?: ClockFormat.System
    }

    suspend fun setClockFormat(format: ClockFormat) {
        store.edit { it[KEY_CLOCK_FORMAT] = format.key }
    }

    /**
     * "Theme" (ADR 0025): like the phone ([DEFAULT_THEME]), light or dark. The one truth about the
     * choice; `SaltboardApplication` passes it to the system, which changes the whole app.
     */
    val theme: Flow<AppTheme> =
        store.data.map { AppTheme.fromKey(it[KEY_THEME]) ?: DEFAULT_THEME }

    suspend fun setTheme(theme: AppTheme) {
        store.edit { it[KEY_THEME] = theme.key }
    }

    /**
     * "Colors": how strong the colours of cards and charts are (android/docs/design.md §2.1).
     * [DEFAULT_COLOR_STYLE] until the person chooses; a stored choice is kept.
     */
    val colorStyle: Flow<ColorStyle> =
        store.data.map { ColorStyle.fromKey(it[KEY_COLOR_STYLE]) ?: DEFAULT_COLOR_STYLE }

    suspend fun setColorStyle(style: ColorStyle) {
        store.edit { it[KEY_COLOR_STYLE] = style.key }
    }

    /**
     * "Use wallpaper colors" (dynamic color) for the page, bars and buttons. Off by default
     * ([DEFAULT_DYNAMIC_COLOR]); a stored choice is kept.
     */
    val useDynamicColor: Flow<Boolean> =
        store.data.map { it[KEY_DYNAMIC_COLOR] ?: DEFAULT_DYNAMIC_COLOR }

    suspend fun setUseDynamicColor(enabled: Boolean) {
        store.edit { it[KEY_DYNAMIC_COLOR] = enabled }
    }

    /**
     * Experimental "Translucent bars" look (docs/translucent-bars.md). On by default
     * ([DEFAULT_TRANSLUCENT_BARS]); only a stored choice counts, on or off, and it is kept.
     */
    val useTranslucentBars: Flow<Boolean> =
        store.data.map { it[KEY_TRANSLUCENT_BARS] ?: DEFAULT_TRANSLUCENT_BARS }

    suspend fun setUseTranslucentBars(enabled: Boolean) {
        store.edit { it[KEY_TRANSLUCENT_BARS] = enabled }
    }

    /**
     * Experimental "Smooth corners" (#42, android/docs/design.md §2.3): the corners of rounded
     * rectangles are drawn with continuous curvature instead of a circular arc; fully rounded
     * elements keep round ends. On by default ([DEFAULT_SMOOTH_CORNERS]); a stored choice, off
     * included, is kept.
     */
    val useSmoothCorners: Flow<Boolean> =
        store.data.map { it[KEY_SMOOTH_CORNERS] ?: DEFAULT_SMOOTH_CORNERS }

    suspend fun setUseSmoothCorners(enabled: Boolean) {
        store.edit { it[KEY_SMOOTH_CORNERS] = enabled }
    }

    /** Every setting of the look of all screens, first emitted when all of them are read. */
    val look: Flow<LookSettings> =
        combine(useDynamicColor, colorStyle, useTranslucentBars, useSmoothCorners, ::LookSettings)
            .distinctUntilChanged()

    /**
     * "Surf art" (docs/ux-art.md §4): background scenes and the playful comparisons of
     * docs/ux-activity-extras.md 1.3 (the numbers stay when it is off). On by default.
     */
    val surfArt: Flow<Boolean> = store.data.map { it[KEY_SURF_ART] ?: true }

    suspend fun setSurfArt(enabled: Boolean) {
        store.edit { it[KEY_SURF_ART] = enabled }
    }

    /**
     * "Surf mode" (docs/ux-art.md §4): always the tropical surf scenes, wherever the
     * activity was. Off by default: the scene follows the activity's start point. Set from
     * Settings or from the Share screen, and remembered for later shares.
     */
    val surfMode: Flow<Boolean> = store.data.map { it[KEY_SURF_MODE] ?: false }

    suspend fun setSurfMode(enabled: Boolean) {
        store.edit { it[KEY_SURF_MODE] = enabled }
    }

    /**
     * "Show Saltboard" on shared images (docs/ux-activity-extras.md 3.2): the app icon and name in
     * the attribution pill. On by default; the Garmin attribution stays either way.
     */
    val shareShowBrand: Flow<Boolean> = store.data.map { it[KEY_SHARE_SHOW_BRAND] ?: true }

    suspend fun setShareShowBrand(enabled: Boolean) {
        store.edit { it[KEY_SHARE_SHOW_BRAND] = enabled }
    }

    /**
     * "Show weight" (docs/product.md §3 Settings): off hides every weigh-in in the app (Me,
     * Trends, the Weight detail entry points, shared images). On by default.
     */
    val showWeight: Flow<Boolean> = store.data.map { it[KEY_SHOW_WEIGHT] ?: true }

    suspend fun setShowWeight(enabled: Boolean) {
        store.edit { it[KEY_SHOW_WEIGHT] = enabled }
    }

    /**
     * "Show my Garmin profile picture" (ADR 0022). Off by default: on lets the app load that one
     * picture from whatever server Garmin names. Changed only through
     * `data.repository.ProfilePicture`, which deletes the picture when it is turned off; sign-out
     * turns it off.
     */
    val showProfilePicture: Flow<Boolean> =
        store.data.map { it[KEY_SHOW_PROFILE_PICTURE] ?: false }.distinctUntilChanged()

    suspend fun setShowProfilePicture(enabled: Boolean) {
        store.edit { it[KEY_SHOW_PROFILE_PICTURE] = enabled }
    }

    /**
     * "Arrange Today" (docs/ux-home.md section 4.1): the order of its cards and the hidden ones.
     * The default until the person changes something; what is still as in the default is not
     * stored.
     */
    val todayArrangement: Flow<TodayArrangement> =
        store.data.map { it.todayArrangement() }.distinctUntilChanged()

    /** Stores what [change] makes of the stored arrangement, one change after the other. */
    suspend fun editTodayArrangement(change: (TodayArrangement) -> TodayArrangement) {
        store.edit {
            val changed = change(it.todayArrangement())
            it.setOrRemove(KEY_TODAY_ORDER, changed.storedOrder)
            it.setOrRemove(KEY_TODAY_HIDDEN, changed.storedHidden)
        }
    }

    private fun Preferences.todayArrangement() =
        TodayArrangement.read(this[KEY_TODAY_ORDER], this[KEY_TODAY_HIDDEN])

    /**
     * "Developer options" (#224, docs/developer-options.md): hidden until the version in Settings
     * is tapped 7 times; while on, the in-memory network log runs. Off by default.
     */
    val developerOptions: Flow<Boolean> = store.data.map { it[KEY_DEVELOPER_OPTIONS] ?: false }

    suspend fun setDeveloperOptions(enabled: Boolean) {
        store.edit { it[KEY_DEVELOPER_OPTIONS] = enabled }
    }

    /**
     * The tab shown last (a `TopLevelDestination` name), opened again on the next cold start
     * (docs/ux-period-navigation.md 6). Null until a tab has been shown; an unknown name means
     * Today.
     */
    val lastTab: Flow<String?> = store.data.map { it[KEY_LAST_TAB] }

    suspend fun setLastTab(name: String) {
        store.edit { it[KEY_LAST_TAB] = name }
    }

    /**
     * The length Trends showed last (a `TrendsPeriod` name), shown again on the next cold start
     * (docs/ux-period-navigation.md 6). Null until Trends has been shown.
     */
    val trendsLength: Flow<String?> = store.data.map { it[KEY_TRENDS_LENGTH] }

    suspend fun setTrendsLength(name: String) {
        store.edit { it[KEY_TRENDS_LENGTH] = name }
    }

    /**
     * The Activities tab's filter in its stored form (docs/ux-period-navigation.md 6): types and
     * relative periods only, encoded by the Activities feature. Null when no filter is set.
     */
    val activitiesFilter: Flow<String?> = store.data.map { it[KEY_ACTIVITIES_FILTER] }

    /** Stores [encoded], or removes the stored filter when it is null. */
    suspend fun setActivitiesFilter(encoded: String?) {
        store.edit { it.setOrRemove(KEY_ACTIVITIES_FILTER, encoded) }
    }

    private fun MutablePreferences.setOrRemove(key: Preferences.Key<String>, value: String?) {
        if (value == null) remove(key) else this[key] = value
    }

    /**
     * Forgets the last tab, the length of Trends and the Activities filter on sign-out: the filter
     * names the user's own activity types, and the next account starts on Today with no filter.
     */
    suspend fun clearNavigationState() {
        store.edit {
            it.remove(KEY_LAST_TAB)
            it.remove(KEY_TRENDS_LENGTH)
            it.remove(KEY_ACTIVITIES_FILTER)
        }
    }

    /**
     * The oldest day of the VO2max history read on request ([Vo2HistoryDepth]), as an ISO date.
     * Null when none was, or when the stored text is no date.
     */
    val vo2HistoryFrom: Flow<LocalDate?> = store.data.map { it.vo2HistoryFrom() }

    /** Stores [day] when it is older than the stored one. */
    suspend fun extendVo2History(day: LocalDate) {
        store.edit {
            val stored = it.vo2HistoryFrom()
            if (stored == null || day.isBefore(stored)) it[KEY_VO2_HISTORY_FROM] = "$day"
        }
    }

    suspend fun clearVo2History() {
        store.edit { it.remove(KEY_VO2_HISTORY_FROM) }
    }

    /**
     * "Reset to defaults": forgets every choice in one write, so all screens change at once. A new
     * key is reset with the rest; one that has to stay is an exception made here.
     */
    suspend fun reset() {
        store.edit { it.clear() }
    }

    private fun Preferences.vo2HistoryFrom(): LocalDate? =
        this[KEY_VO2_HISTORY_FROM]?.let { runCatching { LocalDate.parse(it) }.getOrNull() }

    internal companion object {
        /**
         * Defaults of the look settings (#236), shared with the values Settings has before
         * DataStore answers.
         */
        val DEFAULT_THEME = AppTheme.System
        val DEFAULT_COLOR_STYLE = ColorStyle.Calm
        const val DEFAULT_DYNAMIC_COLOR = false
        const val DEFAULT_TRANSLUCENT_BARS = true
        const val DEFAULT_SMOOTH_CORNERS = true

        val KEY_THEME = stringPreferencesKey("theme")
        val KEY_COLOR_STYLE = stringPreferencesKey("color_style")
        val KEY_DYNAMIC_COLOR = booleanPreferencesKey("use_dynamic_color")
        val KEY_TRANSLUCENT_BARS = booleanPreferencesKey("use_translucent_bars")
        val KEY_SMOOTH_CORNERS = booleanPreferencesKey("use_smooth_corners")
        val KEY_SURF_ART = booleanPreferencesKey("surf_art")
        val KEY_SURF_MODE = booleanPreferencesKey("surf_mode")
        val KEY_SHARE_SHOW_BRAND = booleanPreferencesKey("share_show_brand")
        val KEY_UNITS = stringPreferencesKey("units")
        val KEY_CLOCK_FORMAT = stringPreferencesKey("clock_format")
        val KEY_LAST_TAB = stringPreferencesKey("last_tab")
        val KEY_TRENDS_LENGTH = stringPreferencesKey("trends_length")
        val KEY_ACTIVITIES_FILTER = stringPreferencesKey("activities_filter")
        val KEY_VO2_HISTORY_FROM = stringPreferencesKey("vo2_history_from")
        val KEY_SHOW_WEIGHT = booleanPreferencesKey("show_weight")
        val KEY_SHOW_PROFILE_PICTURE = booleanPreferencesKey("show_profile_picture")
        val KEY_TODAY_ORDER = stringPreferencesKey("today_order")
        val KEY_TODAY_HIDDEN = stringPreferencesKey("today_hidden")
        val KEY_DEVELOPER_OPTIONS = booleanPreferencesKey("developer_options")
    }
}
