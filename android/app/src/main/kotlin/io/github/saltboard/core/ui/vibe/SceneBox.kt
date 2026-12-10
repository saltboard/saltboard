// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.ui.vibe

/**
 * A rectangle in a sport scene's viewport units (600 × 216): [left]..[right] across, [top]..[bottom]
 * down. Used for the scene's subject group ([sportSubject]).
 */
data class SceneBox(val left: Float, val top: Float, val right: Float, val bottom: Float) {
    val width: Float get() = right - left
    val height: Float get() = bottom - top
    val centerX: Float get() = (left + right) / 2f
    val centerY: Float get() = (top + bottom) / 2f
}

/**
 * The subject group of [motif]'s scene: the figure together with what belongs to it (the boat,
 * rope and wake crest of the boat-towed sports, the kite and its lines, the sail, the wing and
 * foil, the swimmer's splash, the bike), generated with the scene (design/sport-art/gen_kt.py).
 * The share image places, scales and centres the scene by this group
 * (`feature/share/ShareModel.kt`, `shareScenePlacement`), so the figure is never hidden by the
 * text panel or the attribution pill and the group sits in the middle of the image.
 */
fun sportSubject(motif: SportMotif): SceneBox = sportSubjectBox(motif)
