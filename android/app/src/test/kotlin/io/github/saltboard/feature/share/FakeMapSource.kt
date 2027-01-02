// SPDX-FileCopyrightText: 2027 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.share

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first

/**
 * Takes the maps of the Share screen in tests: plain ones in a colour of their own per format and
 * map style ([colorOf]), when the test lets them through.
 */
internal class FakeMapSource : ShareMapSource {
    /** Every map asked for, in order. */
    val asked = mutableListOf<ShareMapKey>()

    /** The formats whose maps do not come until they are taken out of here. */
    val held = MutableStateFlow(emptySet<ShareFormat>())

    /** No map can be had. */
    var offline = false

    /** The most maps taken at the same time. */
    var mostAtOnce = 0
        private set
    private var running = 0
    private val taken = mutableListOf<Pair<ShareMapImage, ShareMapKey>>()

    /** What [image] was taken for. */
    fun keyOf(image: ShareMapImage): ShareMapKey = taken.first { it.first === image }.second

    override suspend fun take(key: ShareMapKey): ShareMapImage? {
        asked += key
        running++
        mostAtOnce = maxOf(mostAtOnce, running)
        try {
            held.first { key.format !in it }
        } finally {
            running--
        }
        if (offline) return null
        val color = colorOf(key.format, key.dark)
        return standInMapImage(key.route, key.format.cardWidthPx, key.heightPx, color)
            ?.also { taken += it to key }
    }

    companion object {
        /** Colours that the app has nowhere. */
        fun colorOf(format: ShareFormat, dark: Boolean): Int = when (format) {
            ShareFormat.Story -> if (dark) 0xFF990099 else 0xFFFF00FF
            ShareFormat.Post -> if (dark) 0xFF009999 else 0xFF00FFFF
        }.toInt()
    }
}
