// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.ui.art

import androidx.compose.ui.geometry.Offset

/** The points of the rings of a generated sport scene layer in viewport units. */
internal fun ArtLayer.rings(): List<List<Offset>> = outlineRings(d)
