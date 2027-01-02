// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.qa

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import io.github.saltboard.core.ui.map.LocalStandInBasemap
import io.github.saltboard.core.ui.map.LocalStandInCredit
import io.github.saltboard.core.ui.map.StandInCredit
import io.github.saltboard.core.ui.map.TownMap
import io.github.saltboard.feature.share.LocalShareMapSource

/**
 * The credit of every render of the QA job: its maps, the plain surface included, hold no data of
 * the real map's sources, so naming them would be wrong. Not translated, as the real one. Each line
 * is about as wide as that of the real one, so that a render shows what the credit would cover.
 */
val FICTIONAL_CREDIT = StandInCredit(
    onMap = "Fictional map by Saltboard, without any real map data",
    onImage = "Fictional map by Saltboard, without any real map data\nPlace and route are made up",
)

/**
 * Everything the QA job draws goes in here: its [FICTIONAL_CREDIT], the town under the maps with
 * [inTown], and how far the map of the Share screen is ([shareMap]).
 */
@Composable
fun QaMaps(
    inTown: Boolean = false,
    shareMap: QaShareMap = QaShareMap.There,
    content: @Composable () -> Unit,
) {
    CompositionLocalProvider(
        LocalStandInCredit provides FICTIONAL_CREDIT,
        LocalStandInBasemap provides TownMap.takeIf { inTown },
        LocalShareMapSource provides shareMap.source,
        content = content,
    )
}
