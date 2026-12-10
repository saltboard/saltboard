// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.data.fit

import kotlinx.serialization.Serializable

/**
 * The device that recorded a FIT file: `file_id.manufacturer` / `file_id.product`, or the creator's
 * `device_info` (device_index 0) when `file_id` lacks them. The Personal API JSON names only the maker
 * (`metadataDTO.manufacturer = GARMIN`), so the model for the "Data from Garmin [device model]" attribution
 * (Garmin API Brand Guidelines) comes from here.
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
     * without the FIT SDK product names ([GarminProducts]): the attribution then reads plain "Garmin".
     */
    fun modelName(names: GarminProductNames = GarminProducts): String? =
        if (manufacturer in GARMIN_PRODUCT_MANUFACTURERS) product?.let(names::name) else null

    companion object {
        /** FIT manufacturers whose `product` is a `garmin_product`: garmin, dynastream_oem, dynastream. */
        val GARMIN_PRODUCT_MANUFACTURERS = setOf(1, 13, 15)
    }
}

object FitDevices {
    const val MESG_FILE_ID = 0
    const val MESG_DEVICE_INFO = 23

    // file_id fields
    private const val FILE_ID_MANUFACTURER = 1
    private const val FILE_ID_PRODUCT = 2

    // device_info fields
    private const val DEVICE_INDEX = 0
    private const val DEVICE_INFO_MANUFACTURER = 2
    private const val DEVICE_INFO_PRODUCT = 4
    private const val DEVICE_INDEX_CREATOR = 0L

    /** The recording device, or null when the file names none. Needs [MESG_FILE_ID] and [MESG_DEVICE_INFO]. */
    fun fromMessages(messages: List<FitParser.Message>): FitDevice? {
        val fileId = messages.firstOrNull { it.global == MESG_FILE_ID }
        val creator = messages.firstOrNull {
            it.global == MESG_DEVICE_INFO &&
                it[DEVICE_INDEX] == DEVICE_INDEX_CREATOR
        }
        val manufacturer =
            fileId?.get(FILE_ID_MANUFACTURER) ?: creator?.get(DEVICE_INFO_MANUFACTURER)
        val product = fileId?.get(FILE_ID_PRODUCT) ?: creator?.get(DEVICE_INFO_PRODUCT)
        if (manufacturer == null && product == null) return null
        return FitDevice(manufacturer?.toInt(), product?.toInt())
    }
}
