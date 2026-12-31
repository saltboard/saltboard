// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.data.request

import kotlin.coroutines.AbstractCoroutineContextElement
import kotlin.coroutines.CoroutineContext

/**
 * Marks the calls made inside it as prefetch (android/docs/architecture.md section 10): the
 * executor then never retries a 429 or waits out a cooldown (it fails at once and starts the shared
 * cooldown), leaves the sync status alone (prefetch is invisible) and does not count the request as
 * a foreground one.
 */
class PrefetchRequest : AbstractCoroutineContextElement(Key) {
    companion object Key : CoroutineContext.Key<PrefetchRequest>
}
