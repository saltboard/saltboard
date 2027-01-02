// SPDX-FileCopyrightText: 2027 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.spoken

import org.robolectric.ParameterizedRobolectricTestRunner.Parameters

/** Part 3 of [SpokenLanguagesTest]. */
class SpokenLanguages3Test(language: String, name: String) : SpokenLanguagesTest(language, name) {
    companion object {
        @JvmStatic
        @Parameters(name = "{0} {1}")
        fun cases(): List<Array<Any>> = part(2)
    }
}
