// SPDX-FileCopyrightText: 2027 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.spoken

import org.robolectric.ParameterizedRobolectricTestRunner.Parameters

/** Part 2 of [SpokenTranscriptsTest]. */
class SpokenTranscripts2Test(name: String) : SpokenTranscriptsTest(name) {
    companion object {
        @JvmStatic
        @Parameters(name = "{0}")
        fun cases(): List<Array<Any>> = part(1)
    }
}
