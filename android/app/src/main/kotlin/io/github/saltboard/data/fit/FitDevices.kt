// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.data.fit

import io.github.saltboard.data.model.FitDevice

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

    /**
     * The recording device, or null when the file names none. Needs [MESG_FILE_ID] and
     * [MESG_DEVICE_INFO].
     */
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
