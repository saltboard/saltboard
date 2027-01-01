// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.ui.theme

import androidx.compose.runtime.staticCompositionLocalOf

/**
 * The look of the app's bars. [TranslucentBars], the default (docs/translucent-bars.md), is a
 * floating tab bar and top and bottom bars that the content shows through, blurred; [Expressive] is
 * the standard bars of Material 3 Expressive, for whoever turns "Translucent bars" off in Settings.
 * Nothing but the bars differs: for everything else Material 3 Expressive is the reference design
 * in both. Read it with [LocalSaltboardLook]; the shell and the bars switch on it.
 */
enum class SaltboardLook {
    Expressive,
    TranslucentBars,
    ;

    val isTranslucentBars: Boolean get() = this == TranslucentBars
}

val LocalSaltboardLook = staticCompositionLocalOf { SaltboardLook.TranslucentBars }
