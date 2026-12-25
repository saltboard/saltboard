// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.joined

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import io.github.saltboard.R
import io.github.saltboard.core.ui.Format
import io.github.saltboard.core.ui.activityTypeLabel
import io.github.saltboard.core.ui.session.HeroScope
import io.github.saltboard.core.ui.session.HeroValue
import io.github.saltboard.core.ui.session.SessionHero
import io.github.saltboard.core.ui.session.SessionMetricKind
import io.github.saltboard.core.ui.session.metricUnit
import io.github.saltboard.core.ui.session.partName
import io.github.saltboard.core.ui.spokenParts

/**
 * The numbers of the whole, or of the part at [selected], on the strong card of the sport
 * ([SessionHero]), a maximum of the whole with the part it comes from.
 */
@Composable
internal fun JoinedHero(ui: JoinedUi, selected: Int?, modifier: Modifier = Modifier) {
    val scope = selected?.let { partName(it) } ?: stringResource(R.string.joined_whole)
    SessionHero(
        typeKey = ui.typeKey,
        scope = HeroScope(activityTypeLabel(ui.typeKey), scope, spoken = scope),
        values = ui.values(selected).mapIndexed { i, value ->
            // Every maximum keeps the line that names its part, also while a part is shown.
            val named = ui.whole.getOrNull(i)?.part != null
            HeroValue(
                label = stringResource(joinedLabel(value.metric.kind, ui.hasWaves))
                    .takeUnless { value.metric.kind == SessionMetricKind.Waves },
                number = value.metric.number,
                unit = metricUnit(value.metric),
                spoken = spoken(value, ui.hasWaves),
                note = value.part?.let { inPart(it) } ?: "".takeIf { named },
            )
        },
        modifier = modifier,
        joined = true,
    )
}

@Composable
private fun inPart(index: Int): String =
    stringResource(R.string.joined_in_part, Format.integer(index + 1))

/** "Fastest wave, 22.4 kilometers per hour, in part 2"; "17 waves" needs no label before it. */
@Composable
private fun spoken(value: JoinedValue, waves: Boolean): String = spokenParts(
    stringResource(joinedLabel(value.metric.kind, waves))
        .takeUnless { value.known && value.metric.kind == SessionMetricKind.Waves },
    spokenValue(value),
    value.part?.let { inPart(it) },
)
