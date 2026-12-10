// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.data.fit

import java.io.ByteArrayOutputStream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The FIT reader on hand-built synthetic files: compressed timestamps, developer fields, every
 * numeric base type with its "invalid" value, big-endian messages and broken files.
 */
class FitParserSyntheticTest {
    /** Builds a FIT file: a 12-byte header and the given records. */
    private class Fit {
        private val body = ByteArrayOutputStream()

        fun bytes(vararg values: Int) = apply { values.forEach { body.write(it and 0xFF) } }

        fun le(value: Long, width: Int) = apply {
            for (i in 0 until width) body.write(((value shr (8 * i)) and 0xFF).toInt())
        }

        fun be(value: Long, width: Int) = apply {
            for (i in width - 1 downTo 0) body.write(((value shr (8 * i)) and 0xFF).toInt())
        }

        /** A definition record: [fields] are (number, size, base type) triples. */
        fun definition(
            local: Int,
            global: Int,
            fields: List<Triple<Int, Int, Int>>,
            bigEndian: Boolean = false,
            devFields: List<Int> = emptyList(),
        ) = apply {
            bytes(
                0x40 or local or (if (devFields.isEmpty()) 0 else 0x20),
                0,
                if (bigEndian) 1 else 0,
            )
            if (bigEndian) be(global.toLong(), 2) else le(global.toLong(), 2)
            bytes(fields.size)
            fields.forEach { (n, size, type) -> bytes(n, size, type) }
            if (devFields.isNotEmpty()) {
                bytes(devFields.size)
                devFields.forEachIndexed { i, size -> bytes(i, size, 0) }
            }
        }

        fun build(signature: String = ".FIT"): ByteArray {
            val data = body.toByteArray()
            val out = ByteArrayOutputStream()
            out.write(byteArrayOf(12, 0x10, 0, 0))
            for (i in 0 until 4) out.write((data.size shr (8 * i)) and 0xFF)
            out.write(signature.toByteArray())
            out.write(data)
            return out.toByteArray()
        }
    }

    private val record = 20
    private val timestamp = 253
    private val heartRate = 3

    @Test
    fun compressedTimestampsFollowTheLastFullOne() {
        val fit = Fit()
            .definition(
                0,
                record,
                listOf(Triple(timestamp, 4, 0x86), Triple(heartRate, 1, 0x02)),
                devFields = listOf(2),
            )
            .bytes(0x00).le(1000, 4).bytes(120).bytes(0xAA, 0xBB) // developer data, skipped
            .definition(1, record, listOf(Triple(heartRate, 1, 0x02)))
            .bytes(0x80 or (1 shl 5) or 10).bytes(125) // offset 10 >= 1000 % 32: same block
            .bytes(0x80 or (1 shl 5) or 5).bytes(0xFF) // offset 5 < 10: next block; HR invalid
            .build()

        val messages = FitParser(setOf(record)).parse(fit)

        assertEquals(3, messages.size)
        assertEquals(1000L, messages[0][timestamp])
        assertEquals(120L, messages[0][heartRate])
        assertEquals(1002L, messages[1][timestamp])
        assertEquals(125L, messages[1][heartRate])
        assertEquals(1029L, messages[2][timestamp])
        assertNull(messages[2][heartRate])
    }

    @Test
    fun unwantedMessagesOnlyMoveTheClock() {
        val fit = Fit()
            .definition(0, 21, listOf(Triple(timestamp, 4, 0x86), Triple(1, 1, 0x02)))
            .bytes(0x00).le(2000, 4).bytes(7)
            .definition(1, record, listOf(Triple(heartRate, 1, 0x02)))
            .bytes(0x80 or (1 shl 5) or 20).bytes(99)
            .build()

        val messages = FitParser(setOf(record)).parse(fit)

        assertEquals(1, messages.size)
        assertEquals(2004L, messages.single()[timestamp])
    }

    @Test
    fun everyNumericBaseTypeAndItsInvalidValue() {
        val fields = listOf(
            Triple(1, 1, 0x01), // sint8
            Triple(2, 2, 0x84), // uint16
            Triple(3, 2, 0x83), // sint16
            Triple(4, 4, 0x8C), // uint32z
            Triple(5, 4, 0x85), // sint32
            Triple(6, 8, 0x8F), // uint64
            Triple(7, 8, 0x8E), // sint64
            Triple(8, 8, 0x90), // uint64z
            Triple(9, 1, 0x0A), // uint8z
            Triple(10, 2, 0x8B), // uint16z
            Triple(11, 4, 0x88), // float32: not decoded
            Triple(12, 1, 0x0D), // byte: not decoded
            Triple(13, 1, 0x00), // enum
            Triple(14, 4, 0x86), // uint32
        )
        val valid = Fit()
            .definition(0, 30, fields)
            .bytes(0x00)
            .bytes(0xFE) // -2
            .le(500, 2)
            .le(0xFFF6, 2) // -10
            .le(7, 4)
            .le(0xFFFFFFFE, 4) // -2
            .le(123456789L, 8)
            .le(-5L, 8)
            .le(9L, 8)
            .bytes(3)
            .le(4, 2)
            .le(0x3F800000, 4)
            .bytes(1)
            .bytes(2)
            .le(77, 4)
            .build()
        val m = FitParser(setOf(30)).parse(valid).single()
        assertEquals(-2L, m[1])
        assertEquals(500L, m[2])
        assertEquals(-10L, m[3])
        assertEquals(7L, m[4])
        assertEquals(-2L, m[5])
        assertEquals(123456789L, m[6])
        assertEquals(-5L, m[7])
        assertEquals(9L, m[8])
        assertEquals(3L, m[9])
        assertEquals(4L, m[10])
        assertNull(m[11])
        assertNull(m[12])
        assertEquals(2L, m[13])
        assertEquals(77L, m[14])

        val invalid = Fit()
            .definition(0, 30, fields)
            .bytes(0x00)
            .bytes(0x7F)
            .le(0xFFFF, 2)
            .le(0x7FFF, 2)
            .le(0, 4)
            .le(0x7FFFFFFF, 4)
            .le(-1L, 8)
            .le(Long.MAX_VALUE, 8)
            .le(0, 8)
            .bytes(0)
            .le(0, 2)
            .le(0, 4)
            .bytes(0)
            .bytes(0xFF)
            .le(0xFFFFFFFFL, 4)
            .build()
        val none = FitParser(setOf(30)).parse(invalid).single()
        assertTrue("every value is FIT's invalid value", none.fields.isEmpty())
    }

    @Test
    fun bigEndianMessages() {
        val fit = Fit()
            .definition(
                0,
                record,
                listOf(Triple(timestamp, 4, 0x86), Triple(heartRate, 2, 0x84)),
                bigEndian = true,
            )
            .bytes(0x00).be(70_000, 4).be(300, 2)
            .build()
        val m = FitParser(setOf(record)).parse(fit).single()
        assertEquals(70_000L, m[timestamp])
        assertEquals(300L, m[heartRate])
    }

    @Test
    fun brokenFilesAreRejected() {
        val parser = FitParser(setOf(record))
        assertThrows(FitParser.FitFormatException::class.java) { parser.parse(ByteArray(8)) }
        assertThrows(FitParser.FitFormatException::class.java) {
            parser.parse(Fit().bytes(0).build(signature = ".BAD"))
        }
        // A data message before its definition.
        assertThrows(FitParser.FitFormatException::class.java) {
            parser.parse(Fit().bytes(0x03, 1).build())
        }
        // A compressed-timestamp message before its definition.
        assertThrows(FitParser.FitFormatException::class.java) {
            parser.parse(Fit().bytes(0xA5, 1).build())
        }
        // A definition cut short.
        assertThrows(FitParser.FitFormatException::class.java) {
            parser.parse(Fit().bytes(0x40, 0, 0).build())
        }
        // Developer definitions cut short.
        assertThrows(FitParser.FitFormatException::class.java) {
            parser.parse(Fit().bytes(0x60, 0, 0, 20, 0, 0).build())
        }
        assertThrows(FitParser.FitFormatException::class.java) {
            parser.parse(Fit().bytes(0x60, 0, 0, 20, 0, 0, 2, 0, 1).build())
        }
        // A data message longer than the file.
        assertThrows(FitParser.FitFormatException::class.java) {
            parser.parse(
                Fit().definition(
                    0,
                    record,
                    listOf(Triple(timestamp, 4, 0x86)),
                ).bytes(0x00, 1).build(),
            )
        }
    }
}
