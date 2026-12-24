// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.ui.theme

import androidx.compose.runtime.staticCompositionLocalOf

/**
 * The look of the app's bars. [Expressive] (Material 3 Expressive) is the default and the
 * reference design; [TranslucentBars] is the experimental option from Settings
 * (docs/translucent-bars.md): a floating tab bar and top bars that the content shows through,
 * blurred. It changes nothing but the bars. Read it with [LocalSaltboardLook]; the shell and the
 * top bars switch on it.
 */
enum class SaltboardLook {
    Expressive,
    TranslucentBars,
    ;

    val isTranslucentBars: Boolean get() = this == TranslucentBars
}

val LocalSaltboardLook = staticCompositionLocalOf { SaltboardLook.Expressive }
