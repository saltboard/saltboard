// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.ui

/**
 * [number] with its [unit] in the order of the language: "52 bpm", "100분" ([unitGap]), "මිනි 100"
 * ([unitStandsFirst]); the number alone without a unit.
 */
fun besideUnit(number: String, unit: String): String = when {
    unit.isEmpty() -> number
    unitStandsFirst(unit) -> "$unit $number"
    else -> number + unitGap(unit) + unit
}

/**
 * What stands between a number and its [unit]: a space ("52 bpm"), but nothing before a Korean
 * counter ("100분", as in "1시간 19분"; docs/ux-i18n.md 4).
 */
fun unitGap(unit: String): String = if (KOREAN_COUNTERS.any(unit::startsWith)) "" else " "

/**
 * Whether [unit] stands before its number: a Sinhala word does ("පැය 7", "රැලි 17"), as every
 * counted noun there; a symbol such as "km" stays behind it (docs/ux-i18n.md 4).
 */
fun unitStandsFirst(unit: String): Boolean = unit in SINHALA_UNITS

/** The counters among the units: minutes, hours, years of age and waves ("개의 파도"). */
private val KOREAN_COUNTERS = listOf("분", "시간", "세", "개")

/** The words among the units: hours, minutes, years of age and waves. */
private val SINHALA_UNITS = setOf("පැය", "මිනි", "වසර", "රැලි")
