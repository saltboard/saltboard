// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.data.prefs

import io.github.saltboard.data.model.ColorStyle

/**
 * The settings that decide how every screen looks, read together ([AppPreferences.look]): the app
 * draws nothing before it has them, so no frame shows a look the person has not chosen.
 */
data class LookSettings(
    val dynamicColor: Boolean,
    val colorStyle: ColorStyle,
    val translucentBars: Boolean,
    val smoothCorners: Boolean,
)
