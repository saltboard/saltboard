// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.ui

import java.util.Locale

/** A line of its own starts with a capital letter, also where day and month names have none. */
fun startCased(text: String, locale: Locale = Format.locale()): String =
    text.replaceFirstChar { if (it.isLowerCase()) it.titlecase(locale) else it.toString() }
