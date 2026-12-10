// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.data.json

import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.builtins.ListSerializer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

/** Garmin's loose numbers and list wrappers (synthetic bodies). */
class GarminJsonLenientTest {
    @Serializable
    private data class Counts(val steps: GInt? = null, val id: GLong? = null)

    @Test
    fun integersMayArriveAsDecimalsOrStrings() {
        val c = GarminJson.decodeGarmin(Counts.serializer(), """{"steps": 10075.6, "id": "42"}""")!!
        assertEquals(10076, c.steps)
        assertEquals(42L, c.id)
    }

    @Test
    fun anythingElseIsAParseError() {
        assertThrows(SerializationException::class.java) {
            GarminJson.decodeGarmin(Counts.serializer(), """{"steps": "many"}""")
        }
        assertThrows(SerializationException::class.java) {
            GarminJson.decodeGarmin(Counts.serializer(), """{"steps": {"value": 1}}""")
        }
        assertThrows(SerializationException::class.java) {
            GarminJson.decodeGarmin(Counts.serializer(), """{"id": [1]}""")
        }
    }

    @Test
    fun valuesAreWrittenBackAsPlainNumbers() {
        val text = GarminJson.encodeToString(Counts.serializer(), Counts(steps = 5, id = 7L))
        assertEquals("""{"steps":5,"id":7}""", text)
    }

    @Test
    fun aListWrappedInAnObjectUsesItsFirstArray() {
        val list = ListSerializer(Counts.serializer())
        val other = GarminJson.decodeGarmin(list, """{"total": 1, "items": [{"steps": 3}]}""")!!
        assertEquals(listOf(Counts(steps = 3)), other)
        assertTrue(GarminJson.decodeGarmin(list, """{"total": 0}""")!!.isEmpty())
    }
}
