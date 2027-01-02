// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.qa

import io.github.saltboard.core.ui.art.SceneSetting
import io.github.saltboard.core.ui.art.SportMotif
import io.github.saltboard.core.ui.art.scenePlaces
import io.github.saltboard.data.prefs.AppPreferences
import io.github.saltboard.data.prefs.ShareOptionsStore
import io.github.saltboard.feature.share.PreviewCase
import io.github.saltboard.feature.share.PreviewSport
import io.github.saltboard.feature.share.ShareFormat
import io.github.saltboard.feature.share.ShareMapMode
import io.github.saltboard.feature.share.ShareMapSource
import io.github.saltboard.feature.share.ShareOptions
import io.github.saltboard.feature.share.ShareOptionsPolicy
import io.github.saltboard.feature.share.ShareStyle
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.first

/** How far the map of the Share screen is. */
enum class QaShareMap(
    /** Takes its maps; null is the stand-in, which is there at once. */
    val source: ShareMapSource?,
) {
    There(null),

    /** It never comes, and a render ends before the app gives up. */
    Loading(ShareMapSource { awaitCancellation() }),

    /** It could not be loaded. */
    Failed(ShareMapSource { null }),
}

/**
 * One share image of a run: the choices of the `share_*` items of the `app_settings` input
 * (android/docs/qa-screenshots.md, "Share image"). `share-image` draws the image itself at its
 * real size, `share-screen` the Share screen with these choices made.
 *
 * @property sport the synthetic activity; null on `share-screen`, which shows the data set's.
 * @property scene the local scene setting or the chosen place; null keeps the sport's own. On
 *   `share-screen` a place, whose chip is tapped; there the season is that of the activity.
 * @property parts how many joined sessions the image has; 1 is a single activity.
 * @property showName "Show activity name".
 * @property hour the hour in the middle of the activity, for the style "Time of day"; null keeps
 *   the default of the synthetic activities.
 * @property map how far the map is, on `share-screen`; the image alone always has it.
 * @property image false on the other screens that show joined sessions: only [parts] counts there,
 *   and like any app setting it is not in the file name.
 */
data class QaShare(
    val sport: PreviewSport?,
    val style: ShareStyle,
    val format: ShareFormat,
    val background: ShareMapMode,
    val scene: SceneSetting?,
    val parts: Int = 1,
    val showName: Boolean = false,
    val image: Boolean = true,
    val hour: Int? = null,
    val map: QaShareMap = QaShareMap.There,
) {
    /** The file name's `at-<name>` part: `run-match-theme-story-map`, `run-…-map-winter`. */
    val name: String
        get() = listOfNotNull(
            sport?.let { word(it) },
            "$parts-parts".takeIf { parts > 1 },
            "named".takeIf { showName },
            word(style),
            hour?.let { "${it}h" },
            word(format),
            word(background),
            map.takeIf { it != QaShareMap.There }?.let { word(it) },
            scene?.let { word(it) },
        ).joinToString("-")

    /** The size of the image, in px. */
    val size: QaWindow get() = QaWindow(format.widthPx, format.heightPx)

    /**
     * The preview case that the image of [case] is drawn from, with the app settings that change
     * it. No watch model: screenshots show what a public build shows (ADR 0003).
     */
    suspend fun previewCase(preferences: AppPreferences, case: QaCase): PreviewCase = PreviewCase(
        sport = checkNotNull(sport),
        format = format,
        mapMode = background,
        style = style,
        surfMode = preferences.surfMode.first(),
        darkTheme = case.dark,
        scene = scene,
        surfArt = preferences.surfArt.first(),
        showBrand = preferences.shareShowBrand.first(),
        deviceModel = null,
        parts = parts,
        showName = showName,
        hour = hour ?: PreviewCase.DEFAULT_HOUR,
        inTown = case.request.inTown,
        date = case.request.system.date ?: PreviewCase.DEFAULT_DATE,
    )

    companion object {
        private const val SPORT = "share_sport"
        private const val STYLE = "share_style"
        private const val HOUR = "share_hour"
        private const val FORMAT = "share_format"
        private const val BACKGROUND = "share_background"
        private const val SCENE = "share_scene"
        private const val PARTS = "share_parts"
        private const val NAME = "share_name"
        private const val MAP = "share_map"

        /** The `app_settings` keys of the share choices; none is a key of [AppPreferences]. */
        val KEYS = listOf(SPORT, STYLE, HOUR, FORMAT, BACKGROUND, SCENE, PARTS, NAME, MAP)

        /** The app settings that change the image itself. */
        private val IMAGE_SETTINGS =
            setOf("surf_mode", "surf_art", "share_show_brand", "use_smooth_corners")

        /**
         * The screens other than Share that show the data set's sessions joined; Login and the
         * question of "Replace key" say that they wait for their account.
         */
        private val JOINING = setOf(
            QaScreen.Kind.Today,
            QaScreen.Kind.Activities,
            QaScreen.Kind.JoinedSession,
            QaScreen.Kind.Login,
            QaScreen.Kind.SettingsReplaceKey,
        )

        /** Up to five parts: the fifth starts a second row under the strip. */
        private val PART_COUNTS = 1..5

        /** The places that the Share screen has a chip for. */
        private val CHIPS = listOf(SceneSetting.City, SceneSetting.Forest, SceneSetting.Park)

        private const val ALL = "all"
        private const val DEFAULT_SCENE = "default"

        /**
         * `MatchTheme` → `match-theme`; a sport by its preview key, `open_water` → `open-water`.
         */
        private fun word(choice: Enum<*>): String = if (choice is PreviewSport) {
            choice.key.replace(
                '_',
                '-',
            )
        } else {
            QaScreen.kebab(choice.name)
        }

        /** Splits `app_settings` into the share choices and the text of the app's own settings. */
        fun split(appSettings: String): Pair<Map<String, String>, String> {
            val (share, own) = appSettings.split(',', ' ', '\n', '\t')
                .map(String::trim)
                .filter(String::isNotEmpty)
                .partition { it.substringBefore('=') in KEYS }
            val repeated = share.groupingBy { it.substringBefore('=') }.eachCount()
                .filterValues { it > 1 }.keys
            if (repeated.isNotEmpty()) {
                throw QaInputException(
                    "${repeated.joinToString()} is given twice; join its values with dots, " +
                        "e.g. $STYLE=sunset.night.",
                )
            }
            return share.associate { it.substringBefore('=') to it.substringAfter('=', "") } to
                own.joinToString(",")
        }

        /**
         * The images [screen] asks for with [choices]: every combination of the listed values.
         * One null on a screen without share choices, and on `share-screen` when none is given
         * (the app's own defaults).
         */
        fun variants(screen: QaScreen, choices: Map<String, String>): List<QaShare?> {
            val allowed = when (screen.kind) {
                QaScreen.Kind.ShareImage -> KEYS - MAP
                QaScreen.Kind.ShareScreen -> KEYS - setOf(SPORT, HOUR)
                in JOINING -> listOf(PARTS)
                else -> emptyList()
            }
            val unused = choices.keys - allowed.toSet()
            if (unused.isNotEmpty()) {
                throw QaInputException(
                    "The screen ${screen.key} does not take ${unused.joinToString()}. " +
                        "share-image takes ${(KEYS - MAP).joinToString()}; share-screen takes " +
                        "$MAP and the same but $SPORT and $HOUR; " +
                        "${JOINING.joinToString { it.key }} take $PARTS.",
                )
            }
            if (screen.kind in JOINING) return joined(choices)
            val image = screen.kind == QaScreen.Kind.ShareImage
            if (!image && choices.isEmpty()) return listOf(null)
            val defaults = ShareOptions()
            val sports = if (image) {
                values(choices, SPORT, PreviewSport.entries, PreviewSport.Run)
            } else {
                listOf(null)
            }
            val styles = values(choices, STYLE, ShareStyle.entries, defaults.style)
            val formats = values(choices, FORMAT, ShareFormat.entries, defaults.format)
            val backgrounds = values(choices, BACKGROUND, ShareMapMode.entries, defaults.mapMode)
            val hours = hours(choices)
            val maps = maps(choices, backgrounds)
            val sessions = parts(choices).flatMap { parts ->
                names(choices).map { parts to it }
            }
            return sports.flatMap { sport ->
                styles.flatMap { style ->
                    formats.flatMap { format ->
                        backgrounds.flatMap { background ->
                            scenes(choices, sport).flatMap { scene ->
                                sessions.flatMap { (parts, name) ->
                                    hours.map { hour ->
                                        QaShare(
                                            sport,
                                            style,
                                            format,
                                            background,
                                            scene,
                                            parts,
                                            name,
                                            hour = hour,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }.flatMap { share -> maps.map { share.copy(map = it) } }
        }

        /** How far the map is; there is one only on [backgrounds] of maps. */
        private fun maps(
            choices: Map<String, String>,
            backgrounds: List<ShareMapMode>,
        ): List<QaShareMap> {
            val maps = values(choices, MAP, QaShareMap.entries, QaShareMap.There)
            if (maps != listOf(QaShareMap.There) && backgrounds != listOf(ShareMapMode.Map)) {
                throw QaInputException("$MAP changes only $BACKGROUND=map; leave one out.")
            }
            return maps
        }

        /** The number of joined sessions; null for sessions that are not joined. */
        private fun joined(choices: Map<String, String>): List<QaShare?> {
            val defaults = ShareOptions()
            val parts = parts(choices).singleOrNull() ?: throw QaInputException(
                "$PARTS takes one number on this screen, as the file name does not show it; " +
                    "give each number a set of its own (${QaSets.INPUT}).",
            )
            val share = QaShare(
                sport = null,
                style = defaults.style,
                format = defaults.format,
                background = defaults.mapMode,
                scene = null,
                parts = parts,
                image = false,
            )
            return listOf(share.takeIf { parts > 1 })
        }

        /** The choices listed for [key], [default] without any; `all` stands for [entries]. */
        private fun <T : Enum<T>> values(
            choices: Map<String, String>,
            key: String,
            entries: List<T>,
            default: T,
        ): List<T> {
            val names = choices[key]?.split('.') ?: return listOf(default)
            if (names == listOf(ALL)) return entries
            return names.map { name ->
                entries.firstOrNull { word(it) == name } ?: throw unknown(key, name, entries)
            }.distinct()
        }

        /**
         * The scene settings listed; `default` (null) keeps the sport's own, `all` is each one that
         * [sport] has. Without a sport, on `share-screen`, they are the places to choose from.
         */
        private fun scenes(
            choices: Map<String, String>,
            sport: PreviewSport?,
        ): List<SceneSetting?> {
            val names = choices[SCENE]?.split('.') ?: return listOf(null)
            val entries = if (sport == null) CHIPS else SceneSetting.entries
            val motif = sport?.let { SportMotif.fromTypeKey(it.typeKey) }
            fun has(setting: SceneSetting) = sport == null || setting.place == null ||
                (motif != null && setting in scenePlaces(motif))
            if (names == listOf(ALL)) return entries.filter(::has)
            return names.map { name ->
                if (name == DEFAULT_SCENE) return@map null
                val setting = entries.firstOrNull { word(it) == name }
                    ?: throw unknown(SCENE, name, entries, DEFAULT_SCENE)
                if (!has(setting)) {
                    throw QaInputException(
                        "$SCENE=$name: ${sport?.key} has no such place, " +
                            "so the app does not offer it.",
                    )
                }
                setting
            }.distinct()
        }

        private fun parts(choices: Map<String, String>): List<Int> =
            choices[PARTS]?.split('.')?.map { count ->
                count.toIntOrNull()?.takeIf { it in PART_COUNTS } ?: throw QaInputException(
                    "$PARTS=$count: expected ${PART_COUNTS.joinToString()}, or several joined " +
                        "with dots.",
                )
            }?.distinct() ?: listOf(1)

        private fun hours(choices: Map<String, String>): List<Int?> =
            choices[HOUR]?.split('.')?.map { hour ->
                hour.toIntOrNull()?.takeIf { it in 0..23 } ?: throw QaInputException(
                    "$HOUR=$hour: expected 0 to 23, or several joined with dots.",
                )
            }?.distinct() ?: listOf(null)

        /** Whether "Show activity name" is on, for each listed `on` or `off`. */
        private fun names(choices: Map<String, String>): List<Boolean> =
            choices[NAME]?.split('.')?.map { value ->
                when (value) {
                    "on" -> true
                    "off" -> false
                    else -> throw QaInputException("$NAME=$value: expected on, off or on.off.")
                }
            }?.distinct() ?: listOf(false)

        private fun unknown(
            key: String,
            name: String,
            entries: List<Enum<*>>,
            vararg more: String,
        ): QaInputException {
            val allowed = listOf(ALL) + more + entries.map(::word)
            return QaInputException(
                "$key=$name: expected ${allowed.joinToString()}, or several joined with dots.",
            )
        }

        /**
         * Fails when [request] renders `share-image` with an input that changes nothing in it, so
         * no image claims a choice it does not show: the image has its own synthetic activity
         * and size, whatever the data set, the state or the phone.
         */
        fun checkInputs(request: QaRequest) {
            checkParts(request)
            if (request.screen.kind != QaScreen.Kind.ShareImage) return
            val phone = request.system.copy(darkThemes = QaSystemSettings().darkThemes, date = null)
            val unused = listOfNotNull(
                "data_set".takeIf { request.dataSet != QaDataSet.TypicalDay },
                "state".takeIf { request.state != QaState.Loaded },
                "seed".takeIf { request.seed != 0L },
                "values".takeIf { request.values != QaValues.NONE },
                "scroll_to".takeIf { request.scrolls != listOf(QaScroll.Top) },
                "system (all but theme and date)".takeIf { phone != QaSystemSettings() },
            ) + (request.appSettings.values.keys.map { it.name } - IMAGE_SETTINGS)
            if (unused.isNotEmpty()) {
                throw QaInputException(
                    "share-image draws its own synthetic activity at the image's own size, so " +
                        "these inputs keep their defaults: ${unused.joinToString()}. App " +
                        "settings that change the image: ${IMAGE_SETTINGS.joinToString()}.",
                )
            }
            checkChoices(request)
        }

        /** Fails when a screen should show more sessions joined than the data set has. */
        private fun checkParts(request: QaRequest) {
            val kind = request.screen.kind
            if (kind != QaScreen.Kind.ShareScreen && kind !in JOINING) return
            val sessions = newestSessions(request.dataSet)
            val parts = request.shares.maxOf { it?.parts ?: 1 }
            if (parts > sessions) {
                throw QaInputException(
                    "$PARTS=$parts: the newest day of ${request.dataSet.key} has $sessions; " +
                        "take two-wakesurf-sessions or three-wakesurf-sessions.",
                )
            }
            if (kind == QaScreen.Kind.JoinedSession && (null in request.shares)) {
                throw QaInputException(
                    "${kind.key} shows joined sessions: choose $PARTS=2 with " +
                        "two-wakesurf-sessions, or $PARTS=2 or 3 with three-wakesurf-sessions.",
                )
            }
        }

        /** Fails when one choice of [request] hides another that a file name would still claim. */
        private fun checkChoices(request: QaRequest) {
            val shares = request.shares.filterNotNull()
            val sceneChosen = shares.any { it.scene != null }
            val surfMode = request.appSettings["surf_mode"] == true
            val noArt = request.appSettings["surf_art"] == false
            val dark = true in request.system.darkThemes
            val problem = when {
                shares.any { it.hour != null && it.style != ShareStyle.TimeOfDay } ->
                    "$HOUR changes only $STYLE=time-of-day; leave it out with the other styles."

                dark && shares.any { it.style != ShareStyle.MatchTheme } ->
                    "theme=dark changes only $STYLE=match-theme; render the other styles " +
                        "with theme=light."

                sceneChosen && surfMode ->
                    "surf_mode=on changes only the scene of the automatic place, and that to the " +
                        "tropical one, whatever $SCENE says; leave one out."

                noArt && (sceneChosen || surfMode) ->
                    "surf_art=off draws no scene, so $SCENE and surf_mode change nothing; " +
                        "leave them out."

                else -> return
            }
            throw QaInputException(problem)
        }
    }
}

/**
 * The Share screen's remembered choices in a render: those of [share] for every sport, with the
 * sport's own "Hide start and end"; nothing remembered without them.
 */
class QaShareOptionsStore(private val share: QaShare?) : ShareOptionsStore {
    override suspend fun load(sport: String): String? = share?.let {
        ShareOptions(
            format = it.format,
            style = it.style,
            mapMode = it.background,
            hideEnds = ShareOptionsPolicy.defaultHideEnds(sport),
            showName = it.showName,
        ).encode()
    }

    override suspend fun save(sport: String, encoded: String) = Unit

    override suspend fun wipe() = Unit
}
