// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.data.update

import io.github.saltboard.core.platform.BuildChannel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** SemVer 2.0.0 parsing and precedence (ADR 0011): nightlies sort below their release. */
class SemVerTest {
    @Test
    fun parsesReleasesPreReleasesTagsAndBuildMetadata() {
        assertEquals(SemVer(0, 1, 0), SemVer.parse("0.1.0"))
        assertEquals(SemVer(1, 2, 3), SemVer.parse("v1.2.3"))
        assertEquals(SemVer(0, 2, 0, listOf("nightly", "5")), SemVer.parse("0.2.0-nightly.5"))
        assertEquals(SemVer(0, 2, 0, listOf("pr", "12", "3")), SemVer.parse(" 0.2.0-pr.12.3 "))
        assertEquals(SemVer(1, 0, 0), SemVer.parse("1.0.0+abc.7"))
        assertEquals("0.2.0-nightly.5", SemVer.parse("0.2.0-nightly.5+sha")?.toString())
    }

    @Test
    fun rejectsWhatIsNotSemVer() {
        listOf(
            null, "", "1", "1.2", "1.2.3.4", "01.2.3", "1.02.3", "a.b.c", "1.2.3-", "1.2.3-a..b",
            "1.2.3-ä", "-1.2.3", "1.2.x", "nightly", "1234567890.0.0", "V1.2.3",
        ).forEach { assertNull("'$it'", SemVer.parse(it)) }
    }

    @Test
    fun ordersByPrecedence() {
        // Ascending, from the SemVer spec's example plus the repo's own version names.
        val ordered = listOf(
            "0.0.9",
            "0.1.0",
            "0.2.0-alpha",
            "0.2.0-alpha.1",
            "0.2.0-alpha.beta",
            "0.2.0-beta.2",
            "0.2.0-beta.11",
            "0.2.0-canary.9",
            "0.2.0-canary.10",
            // "pr12" and "pr3" are not numeric: ASCII order (dev builds never compare anyway).
            "0.2.0-dev.pr12.1",
            "0.2.0-dev.pr3.1",
            "0.2.0-dev.pr3.2",
            "0.2.0-nightly.5",
            "0.2.0-nightly.12",
            "0.2.0-nightly.20261207",
            "0.2.0-nightly.20261207.2",
            "0.2.0-nightly.20261207.10",
            "0.2.0-nightly.20261208",
            "0.2.0-pr.3.1",
            "0.2.0",
            "0.2.1-canary.1",
            "0.2.1-nightly.1",
            "0.2.1",
            "0.10.0",
            "1.0.0",
        ).map { requireNotNull(SemVer.parse(it)) { it } }
        ordered.zipWithNext().forEach { (a, b) ->
            assertTrue("$a < $b", a < b)
            assertTrue("$b > $a", b > a)
        }
        assertEquals(ordered, ordered.shuffled(kotlin.random.Random(7)).sorted())
    }

    @Test
    fun betasAndTheBuildsBetweenThem() {
        // Ascending (ADR 0010, docs/glossary.md): builds after a beta sort between it and the next.
        val ordered = listOf(
            "0.1.0-beta.0.nightly.20261201",
            "0.1.0-beta.1",
            "0.1.0-beta.1.canary.57",
            "0.1.0-beta.1.dev.pr12.3",
            "0.1.0-beta.1.nightly.20261207",
            "0.1.0-beta.1.nightly.20261207.2",
            "0.1.0-beta.2",
            "0.1.0-beta.10",
            "0.2.0-beta.1",
            "1.0.0",
            "1.1.0-canary.5",
            "1.1.0-nightly.20270101",
            "1.1.0",
            "2.0.0-beta.1",
            "2.0.0-beta.1.nightly.20270301",
            "2.0.0",
        ).map { requireNotNull(SemVer.parse(it)) { it } }
        ordered.zipWithNext().forEach { (a, b) -> assertTrue("$a < $b", a < b) }
    }

    @Test
    fun buildChannelAndBase() {
        val nightly = SemVer.parse("0.1.0-beta.1.nightly.20261207.2")!!
        assertEquals(BuildChannel.Nightly, nightly.buildChannel)
        assertEquals(SemVer.parse("0.1.0-beta.1"), nightly.buildBase)
        assertEquals(SemVer(1, 1, 0), SemVer.parse("1.1.0-canary.5")!!.buildBase)
        assertEquals(BuildChannel.Dev, SemVer.parse("1.1.0-dev.pr3.1")!!.buildChannel)
        assertNull(SemVer.parse("0.1.0-beta.1")!!.buildChannel)
        assertNull(SemVer.parse("1.0.0")!!.buildChannel)
        assertTrue(SemVer.parse("2.0.0-beta.12")!!.isBeta)
        listOf("1.0.0", "1.0.0-beta", "1.0.0-beta.x", "1.0.0-rc.1", "1.0.0-beta.1.nightly.5")
            .forEach { assertFalse(it, SemVer.parse(it)!!.isBeta) }
    }

    @Test
    fun buildMetadataDoesNotChangeTheOrder() {
        assertEquals(0, SemVer.parse("1.0.0+a")!!.compareTo(SemVer.parse("1.0.0+b")!!))
    }

    @Test
    fun numericIdentifiersOfAnyLengthCompareNumerically() {
        assertTrue(
            SemVer.parse("1.0.0-nightly.99999999999999999999")!! >
                SemVer.parse("1.0.0-nightly.9")!!,
        )
    }
}
