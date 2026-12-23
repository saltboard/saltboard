// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.qa

import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/**
 * The `sets` input (android/docs/qa-screenshots.md, "Several sets in one run"): a JSON list of
 * objects of strings, each the settings in which one set differs from the run's other inputs, such
 * as `[{"languages":"en, ar"},{"screen":"week"}]`. So one run, which prepares the build once,
 * renders what would take several runs.
 */
object QaSets {
    const val INPUT = "sets"

    /** At most this many sets: a set's number is one digit, so file names sort by set. */
    const val MAX_SETS = 9

    /**
     * One request per set, numbered from 1. Without `sets`, or with a single one, the request has
     * no number and its files keep the names of a run without sets.
     */
    fun parse(inputs: Map<String, String>): List<QaRequest> {
        val sets = read(inputs[INPUT].orEmpty())
        val requests = sets.mapIndexed { index, set ->
            val number = (index + 1).takeIf { sets.size > 1 }
            try {
                QaRequest.parse(inputs - INPUT + set).copy(set = number)
            } catch (e: QaInputException) {
                throw if (number == null) e else QaInputException("Set $number: ${e.message}", e)
            }
        }
        QaRequest.checkCount(requests.sumOf { it.cases().size })
        return requests
    }

    private fun read(text: String): List<Map<String, String>> {
        if (text.isBlank()) return listOf(emptyMap())
        val sets = try {
            Json.parseToJsonElement(text) as? JsonArray
        } catch (_: SerializationException) {
            null
        }
        if (sets == null || sets.size !in 1..MAX_SETS) fail("not such a list")
        return sets.mapIndexed { index, set ->
            val settings = set as? JsonObject ?: fail("set ${index + 1} is not an object")
            val unknown = settings.keys - KEYS
            if (unknown.isNotEmpty()) {
                fail("set ${index + 1} has the unknown key ${unknown.joinToString()}")
            }
            settings.mapValues { (key, value) ->
                (value as? JsonPrimitive)?.takeIf { it.isString }?.content
                    ?: fail("$key of set ${index + 1} is not a string")
            }
        }
    }

    private fun fail(problem: String): Nothing = throw QaInputException(
        "sets: $problem. Expected a JSON list of 1 to $MAX_SETS objects of strings, e.g. " +
            """[{"languages":"en, ar"},{"screen":"week"}]. Keys: ${KEYS.joinToString()}.""",
    )

    /** What a set may name: every other input. */
    private val KEYS: Set<String> get() = ScreenshotRenderTest.INPUTS.toSet() - INPUT
}
