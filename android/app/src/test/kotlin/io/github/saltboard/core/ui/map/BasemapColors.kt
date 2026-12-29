// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.ui.map

/**
 * The opaque fills and the road colours of OpenFreeMap's `liberty` and `dark` styles ([MapStyles];
 * `styles/<name>/style.json` in github.com/hyperknot/openfreemap-styles).
 */
internal object BasemapColors {
    val LIGHT = mapOf(
        "land" to 0xF8F4F0,
        "park, over land" to 0xE2ECD4,
        "building" to 0xDCDAD6,
        "minor road" to 0xFFFFFF,
        "main road" to 0xFFEEAA,
        "motorway" to 0xFFCC88,
    )

    /** Apart from [LIGHT]: a muted line keeps 3:1 only over its casing there. */
    const val LIGHT_WATER = 0x9EBDFF

    val DARK = mapOf(
        "land" to 0x0C0C0C,
        "park" to 0x202020,
        "building" to 0x0A0A0A,
        "water" to 0x1B1B1D,
        "minor road" to 0x181818,
        "main road" to 0x2A2A2A,
    )
}
