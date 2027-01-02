// SPDX-FileCopyrightText: 2027 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.spoken

/** What breaks a rule on purpose or until an open issue is solved; each with the reason. */
internal object SpokenExceptions {
    /** The [problems] that no exception allows. */
    fun check(
        @Suppress("UNUSED_PARAMETER") screen: String,
        @Suppress("UNUSED_PARAMETER") language: String,
        problems: List<SpokenProblem>,
    ): List<String> = problems.map { "$it" }.distinct()
}
