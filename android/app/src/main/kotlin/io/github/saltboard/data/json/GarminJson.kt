// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.data.json

import kotlin.math.roundToLong
import kotlinx.serialization.DeserializationStrategy
import kotlinx.serialization.KSerializer
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.descriptors.PrimitiveKind
import kotlinx.serialization.descriptors.PrimitiveSerialDescriptor
import kotlinx.serialization.descriptors.SerialDescriptor
import kotlinx.serialization.descriptors.StructureKind
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonDecoder
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.longOrNull

/**
 * The single [Json] instance for Garmin payloads: unknown keys are ignored, nulls and missing
 * fields fall back to defaults, so every model field must be nullable or have a default.
 */
val GarminJson: Json = Json {
    ignoreUnknownKeys = true
    isLenient = true
    coerceInputValues = true
    explicitNulls = false
    allowSpecialFloatingPointValues = true
}

/**
 * Decodes a Garmin response body.
 *
 * - blank, `null` -> null (no data)
 * - when a list is expected but the server wrapped it in an object (`{"data": [...]}`, as
 *   `/usersummary-service/v2/dailysummaries` does), the first array inside the object is used.
 */
fun <T> Json.decodeGarmin(deserializer: DeserializationStrategy<T>, body: String?): T? {
    if (body.isNullOrBlank()) return null
    val element = parseToJsonElement(body)
    if (element is JsonNull) return null
    val unwrapped = if (deserializer.descriptor.kind == StructureKind.LIST &&
        element is JsonObject
    ) {
        (element["data"] as? JsonArray) ?: element.values.firstOrNull { it is JsonArray }
            ?: JsonArray(emptyList())
    } else {
        element
    }
    return decodeFromJsonElement(deserializer, unwrapped)
}

/**
 * Reads a number that Garmin sometimes sends as `10075`, sometimes as `10075.0` (or a numeric
 * string).
 */
private fun JsonPrimitive.lenientLong(): Long {
    longOrNull?.let { return it }
    doubleOrNull?.let { return it.roundToLong() }
    throw SerializationException("Expected a number but found '$content'")
}

object LenientIntSerializer : KSerializer<Int> {
    override val descriptor: SerialDescriptor =
        PrimitiveSerialDescriptor("saltboard.LenientInt", PrimitiveKind.INT)
    override fun deserialize(decoder: Decoder): Int {
        val json = decoder as? JsonDecoder ?: return decoder.decodeInt()
        val element = json.decodeJsonElement() as? JsonPrimitive
            ?: throw SerializationException("Expected a number")
        return element.lenientLong().toInt()
    }

    override fun serialize(encoder: Encoder, value: Int) = encoder.encodeInt(value)
}

object LenientLongSerializer : KSerializer<Long> {
    override val descriptor: SerialDescriptor =
        PrimitiveSerialDescriptor("saltboard.LenientLong", PrimitiveKind.LONG)
    override fun deserialize(decoder: Decoder): Long {
        val json = decoder as? JsonDecoder ?: return decoder.decodeLong()
        val element = json.decodeJsonElement() as? JsonPrimitive
            ?: throw SerializationException("Expected a number")
        return element.lenientLong()
    }

    override fun serialize(encoder: Encoder, value: Long) = encoder.encodeLong(value)
}

/** Int that also accepts `12.0`. Use for every integer field of a Garmin model. */
typealias GInt =
    @Serializable(with = LenientIntSerializer::class)
    Int

/** Long that also accepts `1.7960688E12`. Use for ids and epoch-millisecond timestamps. */
typealias GLong =
    @Serializable(with = LenientLongSerializer::class)
    Long

/** Value of a numeric JSON element, or null (`null`, strings, objects). */
fun JsonElement?.doubleOrNull(): Double? = (this as? JsonPrimitive)?.takeIf {
    !it.isString
}?.doubleOrNull
