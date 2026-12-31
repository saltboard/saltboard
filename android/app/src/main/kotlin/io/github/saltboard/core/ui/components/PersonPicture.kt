// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.ui.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.saltboard.core.ui.art.MeFilledIcon
import io.github.saltboard.core.ui.theme.SaltboardCorners
import io.github.saltboard.core.ui.theme.SaltboardTheme
import io.github.saltboard.core.ui.theme.Topic

/**
 * The own Garmin profile picture ("Show my Garmin profile picture", off by default, ADR 0022),
 * provided by `SaltboardRoot`; null while there is none. Read only by [PersonPicture] and
 * [PersonTabPicture]: it never gets into a shared image.
 */
val LocalProfilePicture = compositionLocalOf<ImageBitmap?> { null }

/** The size of the person's picture, in the top bar of Me and beside the account in Settings. */
val PICTURE_SIZE = 40.dp

/**
 * The person: the own profile picture, or the glyph on the colour of the sea. Both have the same
 * place and size, so nothing moves when the picture arrives. Decorative: the text beside it says
 * what it stands for.
 */
@Composable
fun PersonPicture(modifier: Modifier = Modifier) {
    val water = SaltboardTheme.topics.of(Topic.Water).block
    val picture = LocalProfilePicture.current
    Box(
        modifier.size(PICTURE_SIZE).clip(SaltboardCorners.Circle).background(water.container),
        contentAlignment = Alignment.Center,
    ) {
        if (picture == null) {
            Icon(
                MeFilledIcon,
                contentDescription = null,
                tint = water.content,
                modifier = Modifier.size(24.dp),
            )
        } else {
            RoundPicture(picture, Modifier.fillMaxSize())
        }
    }
}

/**
 * The own profile [picture] as the icon of the Me tab, [size] like every other icon. The pill and
 * the label say whether the tab is selected, as for every other tab. A [ring], where there is one,
 * lifts the picture off a strong pill; it lies inside [size], so nothing moves when it comes or
 * goes.
 */
@Composable
fun PersonTabPicture(picture: ImageBitmap, size: Dp, ring: Color?) {
    val edge =
        if (ring == null) Modifier else Modifier.border(RING, ring, SaltboardCorners.Circle)
    RoundPicture(picture, Modifier.size(size).then(edge))
}

@Composable
private fun RoundPicture(picture: ImageBitmap, modifier: Modifier) = Image(
    bitmap = picture,
    contentDescription = null,
    modifier = modifier.clip(SaltboardCorners.Circle),
    contentScale = ContentScale.Crop,
    filterQuality = FilterQuality.Medium,
)

private val RING = 2.dp
