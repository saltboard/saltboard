// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.navigation

import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.saltboard.core.ui.components.LocalProfilePicture
import io.github.saltboard.core.ui.components.PersonTabPicture

/**
 * The icon of [destination] in every tab bar and rail, filled when [selected]; on Me the own
 * profile picture where there is one, with a ring in [pictureRing] unless that is null. Decorative:
 * the tab's label is its name.
 */
@Composable
internal fun TabIcon(
    destination: TopLevelDestination,
    selected: Boolean,
    size: Dp = TAB_ICON_SIZE,
    pictureRing: Color? = null,
) {
    val picture = LocalProfilePicture.current
    if (destination == TopLevelDestination.Me && picture != null) {
        PersonTabPicture(picture, size, pictureRing)
    } else {
        Icon(
            if (selected) destination.selectedIcon else destination.icon,
            contentDescription = null,
            modifier = Modifier.size(size),
        )
    }
}

/** The size of an icon in the M3E navigation bar and rail. */
private val TAB_ICON_SIZE = 24.dp
