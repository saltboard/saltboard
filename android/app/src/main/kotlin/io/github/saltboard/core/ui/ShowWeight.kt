// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.ui

import androidx.compose.runtime.compositionLocalOf

/**
 * The app-wide "Show weight" setting (docs/product.md §3 Settings): false hides every weigh-in
 * surface (Today, Week/Month and the Weight detail entry points they hold) and the body fat and
 * BMI rows of the fitness age detail.
 * Provided by MainActivity from DataStore `show_weight`; on by default.
 */
val LocalShowWeight = compositionLocalOf { true }
