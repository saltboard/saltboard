// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.ui

import androidx.compose.runtime.staticCompositionLocalOf
import io.github.saltboard.core.time.AppClock
import io.github.saltboard.core.time.SystemAppClock

/**
 * The app's [AppClock] for composables (today's date, now and the time zone), provided by
 * `SaltboardRoot` from `AppContainer.clock`; previews and tests without the root get the system
 * clock.
 */
val LocalAppClock = staticCompositionLocalOf<AppClock> { SystemAppClock }
