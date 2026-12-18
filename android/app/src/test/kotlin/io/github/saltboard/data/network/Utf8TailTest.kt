// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.data.network

import org.junit.Assert.assertArrayEquals
import org.junit.Test

/** [dropIncompleteUtf8Tail]: only a UTF-8 character cut off at the end is dropped. */
class Utf8TailTest {
    private fun bytes(text: String) = text.toByteArray(Charsets.UTF_8)

    @Test
    fun completeTextIsKept() {
        for (text in listOf("", "abc", "aą", "a€", "a😀")) {
            assertArrayEquals(text, bytes(text), dropIncompleteUtf8Tail(bytes(text)))
        }
    }

    @Test
    fun aCutCharacterIsDropped() {
        for (text in listOf("ą", "€", "😀")) {
            val whole = bytes("ab$text")
            for (cut in 1 until bytes(text).size) {
                val cutOff = whole.copyOf(whole.size - cut)
                assertArrayEquals("$text minus $cut", bytes("ab"), dropIncompleteUtf8Tail(cutOff))
            }
        }
    }

    @Test
    fun malformedEndingsAreLeftAlone() {
        val continuation = 0x80.toByte()
        val strayContinuations =
            byteArrayOf(0x61, continuation, continuation, continuation, continuation)
        assertArrayEquals(strayContinuations, dropIncompleteUtf8Tail(strayContinuations))
    }
}
