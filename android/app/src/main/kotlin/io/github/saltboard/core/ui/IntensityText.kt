// SPDX-FileCopyrightText: 2027 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import io.github.saltboard.R
import io.github.saltboard.data.model.IntensityMinutesV2

/** "×2", how often a vigorous minute counts, in the digits of the locale. */
fun vigorousTimes(): String = Bidi.isolate("×" + Format.integer(IntensityMinutesV2.VIGOROUS_TIMES))

/**
 * "Vigorous 34 min ×2": the vigorous [minutes] as they passed and how often they count. "Vigorous
 * 0 min" without any, as there is nothing to count twice.
 */
@Composable
fun vigorousMinutesText(minutes: Int): String {
    val number = Format.integer(minutes)
    val passed = Bidi.inSentence(besideUnit(number, stringResource(R.string.unit_min)))
    return if (minutes == 0) {
        stringResource(R.string.metric_part_vigorous_none, passed)
    } else {
        stringResource(R.string.metric_part_vigorous, passed, vigorousTimes())
    }
}

/** [vigorousMinutesText] as TalkBack reads it: "34 vigorous minutes, counted double". */
@Composable
fun spokenVigorousMinutes(minutes: Int): String {
    val number = Format.integer(minutes)
    return if (minutes == 0) {
        stringResource(R.string.metric_part_vigorous_none, spokenMinuteCount(number))
    } else {
        spokenWhole(R.plurals.unit_spoken_vigorous_minutes, number)
    }
}
