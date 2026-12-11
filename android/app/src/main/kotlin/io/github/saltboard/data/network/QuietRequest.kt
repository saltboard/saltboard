// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.data.network

import kotlin.coroutines.AbstractCoroutineContextElement
import kotlin.coroutines.CoroutineContext

/**
 * Marks the calls made inside it as quiet reads (android/docs/architecture.md section 10.2): a
 * screen's own background search that fills one line, such as the VO2max detail's last change.
 * The cache is served first as for any request. A request that goes to Garmin counts in the
 * executor's foreground counter, so prefetch yields to it, but like prefetch it never retries a
 * 429 nor waits out a cooldown (it fails at once; a 429 starts the shared cooldown) and leaves the
 * sync status alone. It has no prefetch budget.
 */
class QuietRequest : AbstractCoroutineContextElement(Key) {
    companion object Key : CoroutineContext.Key<QuietRequest>
}
