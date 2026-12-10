// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.ui

import androidx.compose.runtime.compositionLocalOf

/**
 * The app-wide "Show weight" setting (docs/ux-snapshot-tab.md §1.4): false hides every
 * weigh-in surface (Today, Week/Month, Snapshot and the Weight detail entry points they hold).
 * Provided by MainActivity from DataStore `show_weight`; on by default.
 */
val LocalShowWeight = compositionLocalOf { true }
