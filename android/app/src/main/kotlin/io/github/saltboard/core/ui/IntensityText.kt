// SPDX-FileCopyrightText: 2027 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import io.github.saltboard.R
import io.github.saltboard.data.model.IntensityMinutesV2

/** "×2", how often a vigorous minute counts, in the digits of the locale. */
fun vigorousTimes(): String = Bidi.isolate("×" + Format.integer(IntensityMinutesV2.VIGOROUS_TIMES))

/** "Vigorous 34 min ×2": the vigorous [minutes] as they passed and how often they count. */
@Composable
fun vigorousMinutesText(minutes: Int): String = stringResource(
    R.string.metric_part_vigorous,
    Bidi.inSentence(besideUnit(Format.integer(minutes), stringResource(R.string.unit_min))),
    vigorousTimes(),
)
