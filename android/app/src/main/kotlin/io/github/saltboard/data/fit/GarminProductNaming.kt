// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.data.fit

/**
 * Turns a FIT `garmin_product` code name (`FENIX8_SOLAR_LARGE`, `FR965`, `VIVOACTIVE3M_W`) into the
 * model name Garmin uses ("fenix 8 Solar", "Forerunner 965", "vivoactive 3 Music").
 *
 * Only naming rules live here, written for Saltboard: brand prefixes, words to drop (regions, case
 * sizes, variants) and spelling fixes. The code names themselves come from Garmin's FIT SDK at
 * build time and only in builds that opt in ([GarminProducts],
 * `docs/adr/0003-fit-product-names-at-build-time.md`). Watches, bike computers and dive/golf
 * wearables are named; everything else (sensors, handhelds, unknown brands) returns null, and the
 * attribution falls back to plain "Garmin".
 */
object GarminProductNaming {
    /**
     * A brand matched by the start of the code name (underscores ignored, any case).
     *
     * @property name the brand as Garmin writes it; null = known, but never shown (e.g. a remote).
     * @property exact true when [name] is the whole model name and the rest of the code is ignored.
     */
    private data class Brand(val prefix: String, val name: String?, val exact: Boolean = false)

    /** Longest and most specific prefixes first: the first match wins. */
    private val BRANDS = listOf(
        Brand("edgeexplore", "Edge Explore"),
        Brand("edgetouring", "Edge Touring"),
        Brand("edgemtb", "Edge MTB"),
        Brand("edgeremote", null),
        Brand("epixgen2pro", "epix Pro (Gen 2)", exact = true),
        Brand("epixgen2", "epix (Gen 2)", exact = true),
        Brand("venusq", "Venu Sq"),
        Brand("vivoactive", "vivoactive"),
        Brand("vivosmart", "vivosmart"),
        Brand("vivomove", "vivomove"),
        Brand("vivosport", "vivosport"),
        Brand("d2airvenu", "D2 Air"),
        Brand("d2air", "D2 Air"),
        Brand("d2", "D2"),
        Brand("fr", "Forerunner"),
        Brand("fenix", "fenix"),
        Brand("epix", "epix"),
        Brand("venu", "Venu"),
        Brand("instinct", "Instinct"),
        Brand("enduro", "Enduro"),
        Brand("edge", "Edge"),
        Brand("descent", "Descent"),
        Brand("tactix", "tactix"),
        Brand("quatix", "quatix"),
        Brand("marq", "MARQ"),
        Brand("approach", "Approach"),
        Brand("lily", "Lily"),
        Brand("swim", "Swim"),
        Brand("bounce", "Bounce"),
    )

    /** Words that do not belong in a model name: sale regions, case sizes, hardware revisions. */
    private val DROP = setOf(
        "asia", "apac", "japan", "jpn", "china", "chn", "taiwan", "twn", "korea", "kor", "sea",
        "emea", "russia", "thai", "hebrew", "ww", "daimler", "single", "byte", "product", "id",
        "bontrager", "nfc", "large", "small", "v2", "no", "wifi", "oled", "w", "l",
    )

    /** Words Garmin writes in capitals. */
    private val UPPER = mapOf(
        "hr" to "HR",
        "lte" to "LTE",
        "gps" to "GPS",
        "amoled" to "AMOLED",
        "xt" to "XT",
        "mtb" to "MTB",
    )

    /** Brands whose `<number>m` means "Music" (Forerunner 245M = Forerunner 245 Music). */
    private val MUSIC_SUFFIX_BRANDS = setOf("fr", "vivoactive")

    private val TOKEN = Regex("""\d+[a-z]*|[a-z]+""")
    private val NUMBER = Regex("""(\d+)([a-z]*)""")
    private val CASE_SIZE = Regex("""\d+mm""")
    private val YEAR = Regex("""20\d\d""")

    /** The model name for [code]; null when the code is not a named wearable or bike computer. */
    fun displayName(code: String): String? {
        val low = code.trim().lowercase()
        if (low.isEmpty()) return null
        val flat = low.replace("_", "")
        val brand = BRANDS.firstOrNull { flat.startsWith(it.prefix) } ?: return null
        val name = brand.name ?: return null
        if (brand.exact) return name
        val words = mutableListOf<String>()
        for (part in afterPrefix(low, brand.prefix.length).split('_')) {
            if (part.isEmpty() || part in DROP) continue
            // A model year in the code (a new edition of an older name): unsure, so no name.
            if (YEAR.matches(part)) return null
            for (token in TOKEN.findAll(part).map { it.value }) {
                if (token in DROP || CASE_SIZE.matches(token)) continue
                words += word(token, brand.prefix, first = words.isEmpty())
            }
        }
        return polish("$name ${words.joinToString(" ")}".trim())
    }

    /** One word of the model name; [first] is true for the word right after the brand. */
    private fun word(token: String, prefix: String, first: Boolean): String {
        val number = NUMBER.matchEntire(token)
            ?: return UPPER[token] ?: token.replaceFirstChar { it.uppercaseChar() }
        val (digits, suffix) = number.destructured
        return when {
            suffix == "music" -> "$digits Music"

            suffix == "m" && prefix in MUSIC_SUFFIX_BRANDS -> "$digits Music"

            // Regional editions of the first model number (235L, 3T) carry the base model's name.
            first && (suffix == "l" || suffix == "t") -> digits

            else -> digits + suffix.uppercase()
        }
    }

    /** The rest of [code] after its first [length] letters and digits (underscores not counted). */
    private fun afterPrefix(code: String, length: Int): String {
        var counted = 0
        for ((i, ch) in code.withIndex()) {
            if (counted == length) return code.substring(i)
            if (ch != '_') counted++
        }
        return ""
    }

    /** Joins "Mk 3" / "S 70" / "945 X" the way Garmin writes them ("Mk3", "S70", "945X"). */
    private fun polish(label: String): String = label
        .replace(Regex("""\b(Mk|[A-Z]) (\d+)""")) { "${it.groupValues[1]}${it.groupValues[2]}" }
        .replace(Regex("""(\d) ([SX])\b""")) { "${it.groupValues[1]}${it.groupValues[2]}" }
        .replace("Mk3I", "Mk3i")
}
