// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.coroutines

import kotlinx.coroutines.CoroutineDispatcher

/**
 * The dispatchers the app's classes switch to. `AppContainer` creates the one instance and passes
 * [io] or [compute] to every class that changes threads, so tests can hand the same classes a
 * test dispatcher (virtual time, no real threads).
 *
 * @param io blocking disk and network work.
 * @param compute CPU work: JSON decoding, FIT parsing, aggregation.
 */
class AppDispatchers(val io: CoroutineDispatcher, val compute: CoroutineDispatcher)
