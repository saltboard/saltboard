// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.qa

import io.github.saltboard.core.metric.Vo2Blocks
import io.github.saltboard.core.ui.AppLocale
import java.time.DateTimeException
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * The phone settings of the `system` input: whitespace- or `;`-separated `key=value` items whose
 * values may be comma lists, such as `font_scale=1.0,2.0 screen=360x800 theme=light,dark`.
 * Lists multiply into one screenshot per combination ([QaRequest.cases]).
 *
 * @property fontScales the system font size, 0.85 to 2.0 (2.0 = 200 %).
 * @property screens window sizes in dp.
 * @property density the screen density bucket (`xxhdpi`: 3 px per dp).
 * @property darkThemes the phone's, false = light, true = dark; the app setting `theme` wins over
 *   it ([QaAppSettings.darkThemes]).
 * @property batterySaver Battery Saver on (the translucent bars look then drops its blur).
 * @property reduceTransparency the "Reduce transparency" accessibility setting (the same).
 * @property contrast the system's contrast ([CONTRASTS]): from medium on the app has borders on
 *   cards and stronger quiet text and grid lines.
 * @property time the time of day the screens show; null = the usual one of [QaClock].
 * @property date the day the screens show ([QaClock.ofRender]); null = the day of the run.
 */
data class QaSystemSettings(
    val fontScales: List<Float> = listOf(1f),
    val screens: List<QaWindow> = listOf(QaWindow(411, 914)),
    val density: String = "xxhdpi",
    val darkThemes: List<Boolean> = listOf(false),
    val batterySaver: Boolean = false,
    val reduceTransparency: Boolean = false,
    val contrast: Float = 0f,
    val time: LocalTime? = null,
    val date: LocalDate? = null,
) {
    companion object {
        val DENSITIES = mapOf(
            "mdpi" to 1f,
            "hdpi" to 1.5f,
            "xhdpi" to 2f,
            "xxhdpi" to 3f,
            "xxxhdpi" to 4f,
        )

        /** Android 14's steps of "Contrast" and what `UiModeManager` gives for them. */
        val CONTRASTS = mapOf("standard" to 0f, "medium" to 0.5f, "high" to 1f)
        private const val MIN_FONT = 0.85f
        private const val MAX_FONT = 2f
        private val SWITCH = mapOf("on" to true, "off" to false)
        private val THEMES = mapOf("light" to false, "dark" to true)
        private const val KEYS =
            "font_scale, screen (WIDTHxHEIGHT in dp), density, theme, battery_saver, " +
                "reduce_transparency, contrast, time (HHMM), date (YYYY-MM-DD)"

        /** Four digits: the inputs of Publish evidence take no colon in a value. */
        private val TIME = Regex("([01][0-9]|2[0-3])[0-5][0-9]")
        private val TIME_FORMAT = DateTimeFormatter.ofPattern("HHmm", Locale.ROOT)

        /**
         * The first `date`: from this day on, the longest history of a data set
         * ([QaDataSet.Vo2MaxSixYears], from March five calendar years back) lies within the years
         * that the app reads ([Vo2Blocks.OLDEST]).
         */
        val EARLIEST_DATE: LocalDate = LocalDate.of(2017, 1, 1)

        /** Reads the `system` input; a `date` after [today], the day of the run in UTC, fails. */
        fun parse(
            text: String,
            today: LocalDate = LocalDate.now(ZoneOffset.UTC),
        ): QaSystemSettings {
            var settings = QaSystemSettings()
            text.split(';', ' ', '\n', '\t').map { it.trim() }.filter { it.isNotEmpty() }.forEach {
                val key = it.substringBefore('=', "").trim()
                val values = it.substringAfter('=', "").split(',').map(String::trim)
                    .filter(String::isNotEmpty)
                if (key.isEmpty() || values.isEmpty()) {
                    throw QaInputException("System setting '$it' is not key=value. Keys: $KEYS")
                }
                settings = if (key == "date") {
                    settings.copy(date = date(values, today))
                } else {
                    settings.withSetting(key, values)
                }
            }
            return settings
        }

        private fun QaSystemSettings.withSetting(key: String, values: List<String>) = when (key) {
            "font_scale" -> copy(fontScales = values.map(::fontScale))

            "screen" -> copy(screens = values.map(QaWindow::parse))

            "density" -> copy(
                density =
                    values.single().takeIf { it in DENSITIES } ?: bad(key, values),
            )

            "theme" -> copy(darkThemes = values.map { THEMES[it] ?: bad(key, values) })

            "battery_saver" -> copy(batterySaver = switch(key, values))

            "reduce_transparency" -> copy(reduceTransparency = switch(key, values))

            "contrast" -> copy(contrast = CONTRASTS[values.single()] ?: bad(key, values))

            "time" -> copy(time = time(values))

            else -> throw QaInputException("Unknown system setting '$key'. Keys: $KEYS")
        }

        private fun fontScale(value: String): Float =
            value.toFloatOrNull()?.takeIf { it in MIN_FONT..MAX_FONT }
                ?: throw QaInputException("font_scale=$value: expected $MIN_FONT to $MAX_FONT.")

        private fun switch(key: String, values: List<String>): Boolean =
            SWITCH[values.single()] ?: bad(key, values)

        private fun time(values: List<String>): LocalTime =
            values.singleOrNull()?.takeIf(TIME::matches)?.let { LocalTime.parse(it, TIME_FORMAT) }
                ?: bad("time", values)

        private fun date(values: List<String>, today: LocalDate): LocalDate = try {
            values.singleOrNull()?.let(LocalDate::parse)?.takeIf { it in EARLIEST_DATE..today }
        } catch (_: DateTimeException) {
            null
        } ?: throw QaInputException(
            "date=${values.joinToString(",")}: expected YYYY-MM-DD, $EARLIEST_DATE to $today, " +
                "the day of the run in UTC (one value).",
        )

        private fun bad(key: String, values: List<String>): Nothing {
            val allowed = when (key) {
                "density" -> DENSITIES.keys.joinToString()
                "theme" -> "light, dark"
                "contrast" -> CONTRASTS.keys.joinToString() + " (one value)"
                "time" -> "HHMM, 0000 to 2359 (one value)"
                else -> "on or off (one value)"
            }
            throw QaInputException("$key=${values.joinToString(",")}: expected $allowed.")
        }
    }
}

/** A window [width] × [height] dp. */
data class QaWindow(val width: Int, val height: Int) {
    override fun toString(): String = "${width}x$height"

    companion object {
        private val SIZE = 240..2400

        fun parse(text: String): QaWindow {
            val parts = text.lowercase().removeSuffix("dp").split('x')
            val width = parts.getOrNull(0)?.toIntOrNull()
            val height = parts.getOrNull(1)?.toIntOrNull()
            if (parts.size != 2 || width !in SIZE || height !in SIZE) {
                throw QaInputException("screen=$text: expected WIDTHxHEIGHT in dp, each in $SIZE.")
            }
            return QaWindow(width!!, height!!)
        }
    }
}

/**
 * One screenshot: the screen, data set and state of the run in one [language] (an
 * [AppLocale.SHIPPED] tag or a pseudo-locale), [fontScale], [window], theme and [scroll] position.
 * [dark] is the theme the app is in: on a phone the system changes the configuration to the chosen
 * "Theme", here the render starts with it.
 * [share] holds the share choices of `share-image` and `share-screen`; the [window] of a
 * `share-image` is the image's own size in px.
 */
data class QaCase(
    val request: QaRequest,
    val language: String,
    val fontScale: Float,
    val window: QaWindow,
    val dark: Boolean,
    val scroll: QaScroll = QaScroll.Top,
    val share: QaShare? = null,
) {
    /**
     * `today_typical-day_loaded_ar_fs200_360x800_dark.png`: every choice, in input order; in a
     * run of several sets the set comes first (`set2_today_…`, [QaRequest.set]); a position
     * other than the top adds `_at-<position>` (`…_dark_at-weight.png`), share choices add
     * `_at-<choices>` (`…_1080x1920_light_at-run-night-story-map.png`).
     */
    val fileName: String
        get() {
            val at = listOfNotNull(share?.takeIf { it.image }?.name, scroll.name).joinToString("-")
            val parts = listOfNotNull(
                request.set?.let { "set$it" },
                request.screen.key,
                request.dataSet.key,
                request.state.key,
                language,
                "fs" + Math.round(fontScale * PERCENT),
                window.toString(),
                if (dark) "dark" else "light",
            ) + listOfNotNull("at-$at".takeIf { at.isNotEmpty() })
            return parts.joinToString("_") + ".png"
        }

    override fun toString(): String = fileName

    private companion object {
        const val PERCENT = 100
    }
}

/**
 * One set of settings of a "QA screenshots" run, validated: [parse] throws a [QaInputException]
 * naming the bad input and the allowed values. [QaSets] reads the sets of a run.
 *
 * @property set the number of the set in a run of several (from 1), null in a run of one. It
 * keeps the file names of the sets apart: settings such as `app_settings` are not in a name.
 * @property inTown the activity is in the invented town ([QaPlace]).
 */
data class QaRequest(
    val screen: QaScreen,
    val dataSet: QaDataSet,
    val state: QaState,
    val appSettings: QaAppSettings,
    val languages: List<String>,
    val system: QaSystemSettings,
    val seed: Long = 0,
    val values: QaValues = QaValues.NONE,
    val scrolls: List<QaScroll> = listOf(QaScroll.Top),
    val shares: List<QaShare?> = listOf(null),
    val set: Int? = null,
    val inTown: Boolean = false,
) {
    /** Names the set at the start of a message; empty in a run of one. */
    val label: String get() = set?.let { "Set $it: " }.orEmpty()

    /** One case per language × font scale × window × theme × share choice × scroll position. */
    fun cases(): List<QaCase> = shares.flatMap { casesOf(it) }

    private fun casesOf(share: QaShare?): List<QaCase> = languages.flatMap { language ->
        system.fontScales.flatMap { font ->
            windows(share).flatMap { window ->
                appSettings.darkThemes(system.darkThemes).flatMap { dark ->
                    scrolls.map { scroll ->
                        QaCase(this, language, font, window, dark, scroll, share)
                    }
                }
            }
        }
    }

    /** The windows of the `system` input; a share image alone has its own size. */
    private fun windows(share: QaShare?): List<QaWindow> =
        if (share != null && screen.kind == QaScreen.Kind.ShareImage) {
            listOf(share.size)
        } else {
            system.screens
        }

    companion object {
        /** Debug builds' pseudo-locales (docs/ux-i18n.md 6): long accented text, right to left. */
        val PSEUDO_LOCALES = listOf("en-XA", "ar-XB")

        /**
         * At most this many screenshots per run: a few seconds of rendering each, so a full run
         * stays inside the render job's 60-minute timeout.
         */
        const val MAX_CASES = 200

        /**
         * Reads the inputs by name (`screen`, `data_set`, `state`, `app_settings`, `languages`,
         * `system`, `seed`, `values`, `scroll_to`); a missing or blank one takes the workflow's
         * default.
         */
        fun parse(inputs: Map<String, String>): QaRequest {
            fun input(name: String, default: String) =
                inputs[name]?.trim()?.takeIf { it.isNotEmpty() } ?: default
            val screen = QaScreen.parse(input("screen", "today"))
            val (inTown, settings) = QaPlace.split(input("app_settings", ""))
            val (shareChoices, appSettings) = QaShare.split(settings)
            val request = QaRequest(
                screen = screen,
                dataSet = QaDataSet.parse(input("data_set", QaDataSet.TypicalDay.key)),
                state = QaState.parse(input("state", QaState.Loaded.key)),
                appSettings = QaAppSettings.parse(appSettings),
                languages = languages(input("languages", "all")),
                system = QaSystemSettings.parse(input("system", "")),
                seed = QaSeed.parse(input("seed", "")),
                values = QaValues.parse(input("values", "")),
                scrolls = QaScroll.parseList(input("scroll_to", "")),
                shares = QaShare.variants(screen, shareChoices),
                inTown = inTown,
            )
            QaShare.checkInputs(request)
            QaPlace.check(request)
            checkState(request)
            checkCovered(request)
            checkCount(request.cases().size)
            return request
        }

        private fun checkState(request: QaRequest) {
            val screens = QaState.AFTER_MIDNIGHT_SCREENS
            if (request.state == QaState.AfterMidnight && request.screen.kind !in screens) {
                throw QaInputException(
                    "state=${request.state.key} takes the screens " +
                        "${screens.joinToString { it.key }}, not ${request.screen.key}.",
                )
            }
            if (request.state == QaState.AfterMidnight && request.system.time != null) {
                throw QaInputException("state=${request.state.key} has a time of its own.")
            }
        }

        /**
         * An open question of the settings and the full-screen map cover the page: nothing scrolls.
         */
        private fun checkCovered(request: QaRequest) {
            val covered = QaSettingsQuestion.SCREENS.keys + QaScreen.Kind.ActivityMap
            val scrolls = request.scrolls != listOf(QaScroll.Top)
            if (request.screen.kind in covered && scrolls) {
                throw QaInputException("screen=${request.screen.key} takes no scroll_to.")
            }
        }

        /** Fails when a run asks for more than [MAX_CASES] screenshots. */
        fun checkCount(count: Int) {
            if (count > MAX_CASES) {
                throw QaInputException(
                    "$count screenshots asked for; at most $MAX_CASES per run. Choose fewer " +
                        "languages, font scales, screens, themes, share choices, " +
                        "scroll positions or sets.",
                )
            }
        }

        private fun languages(text: String): List<String> {
            if (text.lowercase() == "all") return AppLocale.SHIPPED
            val allowed = AppLocale.SHIPPED + PSEUDO_LOCALES
            return text.split(',', ' ').map(String::trim).filter(String::isNotEmpty).map { tag ->
                allowed.firstOrNull { it.equals(tag, ignoreCase = true) }
                    ?: throw QaInputException(
                        "Unknown language '$tag'. Languages: all, ${allowed.joinToString()}",
                    )
            }.distinct()
        }

        /** The usual region of a language whose tag has none, so formats and units match. */
        private val PHONE_TAGS = mapOf(
            "en" to "en-US",
            "pl" to "pl-PL",
            "ar" to "ar-EG",
            "ru" to "ru-RU",
            "de" to "de-DE",
            "es" to "es-ES",
            "fr" to "fr-FR",
            "zh-Hans" to "zh-Hans-CN",
            "zh-Hant" to "zh-Hant-TW",
            "ja" to "ja-JP",
            "ko" to "ko-KR",
            "si" to "si-LK",
            "ta" to "ta-IN",
            "in" to "id-ID",
            "it" to "it-IT",
            "nl" to "nl-NL",
        )

        /** The phone's locale for a language: its usual region, so formats and units match. */
        fun systemLocale(language: String): Locale =
            Locale.forLanguageTag(PHONE_TAGS[language] ?: language)
    }
}
