// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.ui.art

import androidx.compose.ui.geometry.Offset

/**
 * The settings that [motif] has a scene for: those that the app works out and the places of the
 * sport.
 */
internal fun sceneSettings(motif: SportMotif): List<SceneSetting> =
    SceneSetting.entries.filter { it.place == null || it in scenePlaces(motif) }

/** The points of the rings of a generated sport scene layer in viewport units. */
internal fun ArtLayer.rings(): List<List<Offset>> = outlineRings(d)

/** The box around all points of this layer. */
internal fun ArtLayer.bounds(): SceneBox {
    val points = rings().flatten()
    return SceneBox(
        points.minOf { it.x },
        points.minOf { it.y },
        points.maxOf { it.x },
        points.maxOf { it.y },
    )
}
