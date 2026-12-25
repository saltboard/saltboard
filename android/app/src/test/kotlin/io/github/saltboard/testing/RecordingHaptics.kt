// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.testing

import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType

/** Records the feedback the app plays, in place of `LocalHapticFeedback`. */
class RecordingHaptics : HapticFeedback {
    val played = mutableListOf<HapticFeedbackType>()

    override fun performHapticFeedback(hapticFeedbackType: HapticFeedbackType) {
        played += hapticFeedbackType
    }

    /** What was played since the last call. */
    fun take(): List<HapticFeedbackType> = played.toList().also { played.clear() }
}
