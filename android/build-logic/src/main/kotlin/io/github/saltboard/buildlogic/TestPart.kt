// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.buildlogic

/** One of several parts of the unit tests, from 1 to [count]: `-PtestPart=2/4` runs the second of four. */
data class TestPart(val number: Int, val count: Int) {
    /**
     * Whether the class file at [path] (`io/github/…/LoginViewModelTest.class`) belongs to this part. Only the
     * path decides, so every class belongs to exactly one part on every machine, and a new class needs no entry
     * anywhere. A nested class goes with its outer class.
     */
    operator fun contains(path: String): Boolean {
        val name = path.removeSuffix(".class").substringBefore('$')
        if (name.endsWith("/SleepRegularityTest")) return false
        return Math.floorMod(name.hashCode(), count) == number - 1
    }

    companion object {
        /** The part that `<number>/<count>` names; anything else fails the build. */
        fun of(value: String): TestPart {
            val match = Regex("""([1-9]\d?)/([1-9]\d?)""").matchEntire(value)
            val (number, count) = match?.groupValues?.drop(1)?.map(String::toInt) ?: listOf(1, 0)
            require(number <= count) { "testPart must be like 2/4, not '$value'" }
            return TestPart(number, count)
        }
    }
}
