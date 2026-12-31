// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.ui.map

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.github.saltboard.R
import io.github.saltboard.core.ui.haptics.opening
import io.github.saltboard.core.ui.theme.SaltboardCorners
import io.github.saltboard.core.ui.theme.SaltboardSpacing
import io.github.saltboard.core.ui.theme.SaltboardTheme
import io.github.saltboard.core.ui.theme.cardBorder

/** Height of the map on a page: the track is readable and the numbers above it stay in sight. */
private val MAP_HEIGHT = 260.dp

/**
 * The place of a [TrackMap] among the cards of a page, always of one size: the [map], or while
 * there is none a quiet surface with [placeholder], an icon for a map that did not load. The map
 * takes no gestures, so the page scrolls over it.
 *
 * @param label what TalkBack reads for the map, or for its loading.
 * @param onOpen opens the map in full screen; a sign in the corner says so. Null for a map that has
 *   none.
 */
@Composable
fun TrackMapCard(
    label: String?,
    modifier: Modifier = Modifier,
    onOpen: (() -> Unit)? = null,
    placeholder: ImageVector? = null,
    map: (@Composable (Modifier) -> Unit)?,
) {
    val described = if (label == null) {
        Modifier
    } else {
        Modifier.semantics { contentDescription = label }
    }
    Box(
        modifier
            .fillMaxWidth()
            .height(MAP_HEIGHT)
            .clip(MaterialTheme.shapes.large)
            .cardBorder(SaltboardTheme.cardBorder, MaterialTheme.shapes.large),
    ) {
        if (map != null) {
            map(Modifier.matchParentSize())
        } else {
            Box(
                Modifier
                    .matchParentSize()
                    .background(MaterialTheme.colorScheme.surfaceContainerHigh),
                contentAlignment = Alignment.Center,
            ) {
                placeholder?.let {
                    Icon(
                        it,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(32.dp),
                    )
                }
            }
        }
        if (onOpen == null) {
            Box(Modifier.matchParentSize().then(described))
        } else {
            // One target and one TalkBack stop: the sign in the corner belongs to the whole map.
            Box(
                Modifier
                    .matchParentSize()
                    .clickable(
                        onClickLabel = stringResource(R.string.act_open_map),
                        role = Role.Button,
                        onClick = opening(onOpen),
                    )
                    .then(described),
            ) { FullScreenSign(Modifier.align(Alignment.TopEnd)) }
        }
    }
}

@Composable
private fun FullScreenSign(modifier: Modifier) {
    Box(
        modifier
            .padding(SaltboardSpacing.s)
            .size(40.dp)
            .clip(SaltboardCorners.Full)
            .background(MaterialTheme.colorScheme.secondaryContainer),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            Icons.Filled.Fullscreen,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSecondaryContainer,
        )
    }
}
