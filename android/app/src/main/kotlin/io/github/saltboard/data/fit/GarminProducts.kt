// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.data.fit

/** Looks up a Garmin model name by FIT `garmin_product` id; null = unknown model. */
fun interface GarminProductNames {
    /** The model name for [product] ("fenix 8 Solar"), or null when unknown. */
    fun name(product: Int): String?
}

/**
 * Garmin model names by FIT `garmin_product` id (`file_id.product` / `device_info.product` of a
 * Garmin file), for the "Data from Garmin [device model]" attribution. The Personal API names no
 * device model, so this is the only source of model names.
 *
 * No product table is committed: Garmin's FIT SDK licence does not allow distributing SDK content
 * under Apache-2.0 (NOTICE). The Gradle task
 * `generateGarminProductCodes` reads the product ids and code names from the FIT SDK
 * (`com.garmin:fit`) at build time, only with `-PfitProductNames=true`, into [GarminProductCodes].
 * Such builds are for a maintainer's own device only and are never released, uploaded as artifacts
 * or shared: the FIT licence (§2(c)) forbids making SDK content available to anyone else. No
 * workflow sets the flag; every other build gets an empty table and every attribution reads plain
 * "Garmin".
 */
object GarminProducts : GarminProductNames {
    /** True when this build includes the FIT SDK product names (the licences screen lists them). */
    val included: Boolean get() = GarminProductCodes.INCLUDED

    private val names: Map<Int, String> by lazy {
        GarminProductTable.parse(GarminProductCodes.TABLE)
    }

    override fun name(product: Int): String? = names[product]
}

/** Reads the generated product table: one `<id>=<CODE_NAME>` line per product. */
object GarminProductTable {
    /**
     * Model names by product id for every line of [table] that [GarminProductNaming] can name.
     * Blank, malformed and unnamed lines are skipped; for a repeated id the first line wins.
     */
    fun parse(table: String): Map<Int, String> {
        val names = LinkedHashMap<Int, String>()
        for (line in table.lineSequence()) {
            val id = line.substringBefore('=', "").trim().toIntOrNull() ?: continue
            if (id in names) continue
            val name = GarminProductNaming.displayName(line.substringAfter('=')) ?: continue
            names[id] = name
        }
        return names
    }
}
