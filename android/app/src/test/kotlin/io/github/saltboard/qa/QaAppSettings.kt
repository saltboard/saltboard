// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.qa

import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import io.github.saltboard.core.units.ClockFormat
import io.github.saltboard.core.units.UnitSystem
import io.github.saltboard.data.model.AppTheme
import io.github.saltboard.data.model.ColorStyle
import io.github.saltboard.data.model.TodayArrangement
import io.github.saltboard.data.model.TodayCard
import io.github.saltboard.data.prefs.AppPreferences
import io.github.saltboard.feature.trends.TrendsPeriod
import io.github.saltboard.navigation.TopLevelDestination
import java.lang.reflect.Modifier
import java.lang.reflect.ParameterizedType

/**
 * The preference keys of [AppPreferences], read from the class itself: every `Preferences.Key`
 * it declares, with the value type from the key's generic type. A new setting is known here the
 * moment it is added to [AppPreferences], experimental ones included, with no list to update.
 */
object PreferenceSchema {
    /** The value type of a preference; only the types [AppPreferences] uses. */
    enum class Type { Boolean, String, Int, Long, Float, Double }

    /** A preference: its key in the store and its value type. */
    data class Entry(val key: Preferences.Key<*>, val type: Type) {
        val name: String get() = key.name
    }

    private val TYPES: Map<java.lang.reflect.Type, Type> = mapOf(
        Boolean::class.javaObjectType to Type.Boolean,
        String::class.java to Type.String,
        Int::class.javaObjectType to Type.Int,
        Long::class.javaObjectType to Type.Long,
        Float::class.javaObjectType to Type.Float,
        Double::class.javaObjectType to Type.Double,
    )

    /** Every preference of [AppPreferences] by its key name. */
    val entries: Map<String, Entry> by lazy {
        AppPreferences::class.java.declaredFields
            .filter {
                Modifier.isStatic(it.modifiers) &&
                    Preferences.Key::class.java.isAssignableFrom(it.type)
            }
            .map { field ->
                field.isAccessible = true
                val key = field.get(null) as Preferences.Key<*>
                val argument = (field.genericType as ParameterizedType).actualTypeArguments.single()
                val type = TYPES[argument]
                    ?: error("AppPreferences.${field.name}: unsupported type $argument")
                Entry(key, type)
            }
            .associateBy { it.name }
    }
}

/**
 * The `app_settings` input: `key=value` pairs separated by commas or spaces, such as
 * `use_translucent_bars=off, units=imperial, clock_format=24h`. Every key is a real [AppPreferences]
 * key ([PreferenceSchema]); booleans take on/off/true/false, numbers a number, strings any text,
 * and the settings with a fixed set of values ([KNOWN_VALUES], [CARD_LISTS]) only those. Anything
 * else fails with a message that lists the keys. The share choices (`share_style=night`) are taken
 * out before ([QaShare.split]).
 */
class QaAppSettings private constructor(val values: Map<PreferenceSchema.Entry, Any>) {
    /** Writes the settings into a store's preferences (the rest keep the app's defaults). */
    @Suppress("UNCHECKED_CAST")
    fun applyTo(preferences: MutablePreferences) {
        values.forEach { (entry, value) -> preferences[entry.key as Preferences.Key<Any>] = value }
    }

    /** The value set for [name], if any. */
    operator fun get(name: String): Any? = values.entries.firstOrNull { it.key.name == name }?.value

    /** The themes (true = dark) the app is in where the phone has [ofPhone]: "Theme" wins. */
    fun darkThemes(ofPhone: List<Boolean>): List<Boolean> = when (this[THEME]) {
        AppTheme.Light.key -> listOf(false)
        AppTheme.Dark.key -> listOf(true)
        else -> ofPhone
    }

    companion object {
        private const val THEME = "theme"

        /**
         * String settings whose stored value must be one of a set, from the enums that read them,
         * so a typo fails instead of silently showing the default.
         */
        val KNOWN_VALUES: Map<String, List<String>> = mapOf(
            "units" to UnitSystem.entries.map { it.key },
            "clock_format" to ClockFormat.entries.map { it.key },
            THEME to AppTheme.entries.map { it.key },
            "color_style" to ColorStyle.entries.map { it.key },
            "last_tab" to TopLevelDestination.entries.map { it.name },
            "trends_length" to TrendsPeriod.entries.map { it.name },
        )

        /**
         * The settings of "Arrange Today": cards by their ids, joined with dots as the app stores
         * them (`today_order=sleep.vitals.calories`), or [ALL_CARDS].
         */
        val CARD_LISTS: Set<String> = setOf("today_order", "today_hidden")

        /** Every card, in the default order. */
        const val ALL_CARDS = "all"

        private val CARD_IDS = TodayCard.entries.map { it.id }

        private val BOOLEANS = mapOf("on" to true, "true" to true, "off" to false, "false" to false)

        fun parse(text: String): QaAppSettings {
            val values = text.split(',', ' ', '\n', '\t').map {
                it.trim()
            }.filter { it.isNotEmpty() }
                .associate { pair -> entryAndValue(pair) }
            return QaAppSettings(values)
        }

        private fun entryAndValue(pair: String): Pair<PreferenceSchema.Entry, Any> {
            val name = pair.substringBefore('=', missingDelimiterValue = "").trim()
            val raw = pair.substringAfter('=', missingDelimiterValue = "").trim()
            if (name.isEmpty() || raw.isEmpty()) {
                throw QaInputException("App setting '$pair' is not key=value. ${keyList()}")
            }
            val entry = PreferenceSchema.entries[name]
                ?: throw QaInputException("Unknown app setting '$name'.${hint(name)} ${keyList()}")
            return entry to value(entry, raw)
        }

        private fun value(entry: PreferenceSchema.Entry, raw: String): Any {
            val value: Any? = when (entry.type) {
                PreferenceSchema.Type.Boolean -> BOOLEANS[raw.lowercase()]

                PreferenceSchema.Type.String -> if (entry.name in CARD_LISTS) {
                    cards(raw)
                } else {
                    raw.takeIf { KNOWN_VALUES[entry.name]?.contains(it) ?: true }
                }

                PreferenceSchema.Type.Int -> raw.toIntOrNull()

                PreferenceSchema.Type.Long -> raw.toLongOrNull()

                PreferenceSchema.Type.Float -> raw.toFloatOrNull()

                PreferenceSchema.Type.Double -> raw.toDoubleOrNull()
            }
            return value ?: throw QaInputException(
                "App setting ${entry.name}=$raw: expected ${expected(entry)}.",
            )
        }

        /** The cards [raw] names, as they are stored; null with an unknown or a repeated one. */
        private fun cards(raw: String): String? {
            val ids = raw.split(TodayArrangement.SEPARATOR)
            return when {
                raw == ALL_CARDS -> CARD_IDS.joinToString(TodayArrangement.SEPARATOR)
                ids.all { it in CARD_IDS } && ids.distinct() == ids -> raw
                else -> null
            }
        }

        private fun expected(entry: PreferenceSchema.Entry): String = when {
            entry.name in CARD_LISTS ->
                "$ALL_CARDS, or cards joined with dots, each once: ${CARD_IDS.joinToString()}"

            entry.type == PreferenceSchema.Type.Boolean -> "on or off"

            else -> KNOWN_VALUES[entry.name]?.joinToString(" or ")
                ?: "a ${entry.type.name.lowercase()}"
        }

        /** The real key that contains [name] or is contained in it (`translucent_bars`). */
        private fun hint(name: String): String {
            val close = PreferenceSchema.entries.keys.firstOrNull { it in name || name in it }
            return close?.let { " Did you mean '$it'?" }.orEmpty()
        }

        private fun keyList(): String = "App settings: " + PreferenceSchema.entries.values
            .sortedBy { it.name }
            .joinToString { "${it.name} (${it.type.name.lowercase()})" } +
            ". On share-image and share-screen also: ${QaShare.KEYS.joinToString()}. " +
            "In the invented town: ${QaPlace.KEY}."
    }
}
