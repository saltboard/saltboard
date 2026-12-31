// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.ui.map

import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import io.github.saltboard.core.ui.components.saltboardIconButtonShapes
import io.github.saltboard.core.ui.theme.SaltboardSpacing

/**
 * A round button in a corner of the full-screen map, where [modifier] aligns it: clear of the
 * system bars and the camera cutout, so all of them stand in one line and look alike. [content] is
 * its icon.
 */
@Composable
fun MapButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    FilledTonalIconButton(
        onClick = onClick,
        shapes = saltboardIconButtonShapes(),
        modifier = modifier
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .padding(SaltboardSpacing.xs),
        content = content,
    )
}
