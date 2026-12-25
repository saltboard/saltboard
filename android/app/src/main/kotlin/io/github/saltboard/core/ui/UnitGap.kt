// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.ui

/**
 * What stands between a number and its [unit]: a space ("52 bpm"), but nothing before a Korean
 * counter ("100분", as in "1시간 19분"; docs/ux-i18n.md 4).
 */
fun unitGap(unit: String): String = if (KOREAN_COUNTERS.any(unit::startsWith)) "" else " "

/** The counters among the units: minutes, hours, years of age and waves ("개의 파도"). */
private val KOREAN_COUNTERS = listOf("분", "시간", "세", "개")
