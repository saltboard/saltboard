// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.data.model

import kotlinx.serialization.Serializable

/**
 * The device that recorded a FIT file: `file_id.manufacturer` / `file_id.product`, or the creator's
 * `device_info` (device_index 0) when `file_id` lacks them. The Personal API JSON names only the
 * maker (`metadataDTO.manufacturer = GARMIN`), so the model for the "Data from Garmin
 * [device model]" attribution (Garmin API Brand Guidelines) comes from here.
 */
@Serializable
data class FitDevice(
    /** FIT `manufacturer` enum (1 = Garmin). */
    val manufacturer: Int? = null,
    /** FIT product id; a `garmin_product` value when [manufacturer] is Garmin. */
    val product: Int? = null,
) {
    /**
     * Model name such as "fenix 8" from [names]; null for other makers, unknown products and builds
     * without the FIT SDK product names (`GarminProducts`): the attribution then reads plain
     * "Garmin".
     */
    fun modelName(names: GarminProductNames): String? =
        if (manufacturer in GARMIN_PRODUCT_MANUFACTURERS) product?.let(names::name) else null

    companion object {
        /**
         * FIT manufacturers whose `product` is a `garmin_product`: garmin, dynastream_oem,
         * dynastream.
         */
        val GARMIN_PRODUCT_MANUFACTURERS = setOf(1, 13, 15)
    }
}

/** Looks up a Garmin model name by FIT `garmin_product` id; null = unknown model. */
fun interface GarminProductNames {
    /** The model name for [product] ("fenix 8 Solar"), or null when unknown. */
    fun name(product: Int): String?
}
