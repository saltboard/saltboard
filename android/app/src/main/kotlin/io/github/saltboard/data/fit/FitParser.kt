// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.data.fit

/**
 * Minimal reader for Garmin FIT files (FIT protocol 1.0/2.0): file header, definition and data
 * messages, compressed-timestamp headers and developer fields (skipped). It decodes the first value
 * of each numeric field and every string field of the messages in [wanted] and nothing else; arrays
 * are skipped.
 *
 * Values are RAW (no scale/offset applied) and absent when the field holds the FIT "invalid" value.
 * Field 253 (timestamp) is also filled in for compressed-timestamp messages.
 *
 * Reference: FIT protocol (developer.garmin.com/fit/protocol). Pure Kotlin, unit-tested on a real
 * file.
 */
class FitParser(
    private val wanted: Set<Int>,
    /**
     * Array fields decoded in full, by global message number (e.g. `time_in_zone`
     * `time_in_hr_zone` and `hr_zone_high_boundary`); every other array keeps only its first
     * element in [Message.fields].
     */
    private val arrays: Map<Int, Set<Int>> = emptyMap(),
) {

    /**
     * A decoded data message: global message number, raw numeric field values by field number and
     * the string fields (UTF-8, cut at the first NUL; empty strings are absent), e.g.
     * `workout_step.wkt_step_name`.
     */
    data class Message(
        val global: Int,
        val fields: Map<Int, Long>,
        val strings: Map<Int, String> = emptyMap(),
        /** Whole array fields asked for in [FitParser.arrays]; an invalid element is null. */
        val arrays: Map<Int, List<Long?>> = emptyMap(),
    ) {
        operator fun get(field: Int): Long? = fields[field]

        /** The array field [field] (only those asked for in [FitParser.arrays]), or empty. */
        fun array(field: Int): List<Long?> = arrays[field].orEmpty()

        /** The string field [field], or null when absent or empty. */
        fun string(field: Int): String? = strings[field]
    }

    class FitFormatException(message: String) : Exception(message)

    private class FieldDef(val number: Int, val size: Int, val baseType: Int)

    private class Definition(
        val global: Int,
        val bigEndian: Boolean,
        val fields: List<FieldDef>,
        val devDataSize: Int,
    )

    fun parse(bytes: ByteArray): List<Message> {
        if (bytes.size < 12) throw FitFormatException("File too short")
        val headerSize = bytes[0].toInt() and 0xFF
        if (headerSize < 12 ||
            headerSize > bytes.size
        ) {
            throw FitFormatException("Bad header size $headerSize")
        }
        val dataSize = readUInt(bytes, 4, 4, bigEndian = false)
        if (bytes[8] != '.'.code.toByte() || bytes[9] != 'F'.code.toByte() ||
            bytes[10] != 'I'.code.toByte() || bytes[11] != 'T'.code.toByte()
        ) {
            throw FitFormatException("Missing .FIT signature")
        }
        val end = (headerSize.toLong() + dataSize).coerceAtMost(bytes.size.toLong()).toInt()

        val definitions = arrayOfNulls<Definition>(16)
        val out = mutableListOf<Message>()
        var lastTimestamp = -1L
        var pos = headerSize
        while (pos < end) {
            val header = bytes[pos].toInt() and 0xFF
            pos++
            if (header and 0x80 != 0) {
                // Compressed timestamp header: local type in bits 5-6, 5-bit time offset.
                val local = (header shr 5) and 0x03
                val offset = (header and 0x1F).toLong()
                val def =
                    definitions[local]
                        ?: throw FitFormatException("No definition for local $local at $pos")
                if (lastTimestamp >= 0) {
                    var ts = (lastTimestamp and 0x1FL.inv()) + offset
                    if (offset < (lastTimestamp and 0x1F)) ts += 0x20
                    lastTimestamp = ts
                }
                val (message, next) = readData(bytes, pos, end, def)
                pos = next
                val ts = message[TIMESTAMP]
                if (ts != null) lastTimestamp = ts
                if (def.global in wanted) {
                    out += if (ts == null && lastTimestamp >= 0) {
                        message.copy(fields = message.fields + (TIMESTAMP to lastTimestamp))
                    } else {
                        message
                    }
                }
            } else if (header and 0x40 != 0) {
                val local = header and 0x0F
                val hasDevFields = header and 0x20 != 0
                if (pos + 5 > end) throw FitFormatException("Truncated definition at $pos")
                val bigEndian = bytes[pos + 1].toInt() == 1
                val global = readUInt(bytes, pos + 2, 2, bigEndian).toInt()
                val count = bytes[pos + 4].toInt() and 0xFF
                pos += 5
                if (pos + count * 3 >
                    end
                ) {
                    throw FitFormatException("Truncated field definitions at $pos")
                }
                val fields = (0 until count).map { i ->
                    val p = pos + i * 3
                    FieldDef(
                        bytes[p].toInt() and 0xFF,
                        bytes[p + 1].toInt() and 0xFF,
                        bytes[p + 2].toInt() and 0xFF,
                    )
                }
                pos += count * 3
                var devSize = 0
                if (hasDevFields) {
                    if (pos >=
                        end
                    ) {
                        throw FitFormatException("Truncated developer definitions at $pos")
                    }
                    val devCount = bytes[pos].toInt() and 0xFF
                    pos++
                    if (pos + devCount * 3 >
                        end
                    ) {
                        throw FitFormatException("Truncated developer definitions at $pos")
                    }
                    for (i in 0 until devCount) devSize += bytes[pos + i * 3 + 1].toInt() and 0xFF
                    pos += devCount * 3
                }
                definitions[local] = Definition(global, bigEndian, fields, devSize)
            } else {
                val local = header and 0x0F
                val def =
                    definitions[local]
                        ?: throw FitFormatException("No definition for local $local at $pos")
                val (message, next) = readData(bytes, pos, end, def)
                pos = next
                message[TIMESTAMP]?.let { lastTimestamp = it }
                if (def.global in wanted) out += message
            }
        }
        return out
    }

    private fun readData(
        bytes: ByteArray,
        start: Int,
        end: Int,
        def: Definition,
    ): Pair<Message, Int> {
        var pos = start
        val values = HashMap<Int, Long>()
        val strings = HashMap<Int, String>(0)
        val arrayValues = HashMap<Int, List<Long?>>(0)
        val keep = def.global in wanted
        val arrayFields = arrays[def.global].orEmpty()
        for (field in def.fields) {
            if (pos + field.size > end) throw FitFormatException("Truncated data message at $pos")
            if (keep && field.number in arrayFields) {
                val elements = decodeArray(bytes, pos, field, def.bigEndian)
                if (elements.isNotEmpty()) {
                    arrayValues[field.number] = elements
                    elements.first()?.let { values[field.number] = it }
                }
            } else if (keep && field.baseType and 0x1F == STRING_TYPE) {
                decodeString(bytes, pos, field.size)?.let { strings[field.number] = it }
            } else if (keep || field.number == TIMESTAMP) {
                decode(bytes, pos, field, def.bigEndian)?.let { values[field.number] = it }
            }
            pos += field.size
        }
        if (pos + def.devDataSize >
            end
        ) {
            throw FitFormatException("Truncated developer data at $pos")
        }
        pos += def.devDataSize
        return Message(def.global, values, strings, arrayValues) to pos
    }

    /** Every element of a numeric array field (an invalid element is null); empty for strings. */
    private fun decodeArray(
        bytes: ByteArray,
        pos: Int,
        field: FieldDef,
        bigEndian: Boolean,
    ): List<Long?> {
        val width = widthOf(field.baseType and 0x1F) ?: return emptyList()
        if (field.size < width) return emptyList()
        return (0 until field.size / width).map { i ->
            decode(bytes, pos + i * width, FieldDef(field.number, width, field.baseType), bigEndian)
        }
    }

    /** Byte width of a numeric FIT base type, or null for strings and unknown types. */
    private fun widthOf(type: Int): Int? = when (type) {
        0x00, 0x01, 0x02, 0x0A, 0x0D -> 1
        0x03, 0x04, 0x0B -> 2
        0x05, 0x06, 0x0C, 0x08 -> 4
        0x0E, 0x0F, 0x10, 0x09 -> 8
        else -> null
    }

    /** A NUL-terminated (or field-filling) UTF-8 string; null when empty. */
    private fun decodeString(bytes: ByteArray, pos: Int, size: Int): String? {
        var length = 0
        while (length < size && bytes[pos + length] != 0.toByte()) length++
        if (length == 0) return null
        return String(bytes, pos, length, Charsets.UTF_8).trim().ifEmpty { null }
    }

    /** First element of a numeric field, or null if invalid/unsupported. */
    private fun decode(bytes: ByteArray, pos: Int, field: FieldDef, bigEndian: Boolean): Long? {
        val type = field.baseType and 0x1F
        val width = widthOf(type) ?: return null // string (0x07) and unknown types
        // floats/bytes not needed
        if (field.size < width || type == 0x08 || type == 0x09 || type == 0x0D) return null
        val raw = readUInt(bytes, pos, width, bigEndian)
        return when (type) {
            0x00, 0x02 -> raw.takeIf { it != 0xFFL }
            0x0A -> raw.takeIf { it != 0L }
            0x01 -> raw.takeIf { it != 0x7FL }?.let { it.toByte().toLong() }
            0x04 -> raw.takeIf { it != 0xFFFFL }
            0x0B -> raw.takeIf { it != 0L }
            0x03 -> raw.takeIf { it != 0x7FFFL }?.let { it.toShort().toLong() }
            0x06 -> raw.takeIf { it != 0xFFFFFFFFL }
            0x0C -> raw.takeIf { it != 0L }
            0x05 -> raw.takeIf { it != 0x7FFFFFFFL }?.let { it.toInt().toLong() }
            0x0E -> raw.takeIf { it != Long.MAX_VALUE }
            0x0F -> raw.takeIf { it != -1L }
            0x10 -> raw.takeIf { it != 0L }
            else -> null
        }
    }

    companion object {
        const val TIMESTAMP = 253

        /** FIT base type `string` (0x07). */
        private const val STRING_TYPE = 0x07

        /**
         * Unsigned little/big-endian integer of [width] bytes (width 8 wraps into the sign bit).
         */
        internal fun readUInt(bytes: ByteArray, pos: Int, width: Int, bigEndian: Boolean): Long {
            var value = 0L
            for (i in 0 until width) {
                val b = (bytes[pos + i].toLong() and 0xFF)
                value = if (bigEndian) (value shl 8) or b else value or (b shl (8 * i))
            }
            return value
        }
    }
}
