// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.data.repository

import io.github.saltboard.data.error.GarminException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.channels.consumeEach
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.job
import kotlinx.coroutines.launch

/**
 * The parts [S] of each page [P] in memory (a day, a period), and the two ways they get there:
 * [load] from Garmin and [peek] from the cache. It is the one copy that everything merges into, so
 * no arrival overwrites another's newer part. It knows nothing of what a screen shows meanwhile:
 * that stays in the ViewModel (android/docs/patterns.md "Parts").
 *
 * Not thread-safe: a ViewModel uses it on the main dispatcher.
 *
 * @param empty a page of which nothing has arrived.
 * @param requests what a page asks for now.
 * @param rebuild builds the model of a page from its parts and shows it.
 */
class PartLoader<P, S : PageParts<S, K>, K>(
    private val repository: GarminRepository,
    private val empty: (P) -> S,
    private val requests: () -> List<PartRequest<S, K, *>>,
    private val rebuild: suspend (P) -> Unit,
) {
    private val parts = HashMap<P, S>()

    /** The pages in memory. */
    val pages: List<P> get() = parts.keys.toList()

    /** The parts of [page] on hand; none yet when it is not in memory. */
    operator fun get(page: P): S = parts[page] ?: empty(page)

    operator fun set(page: P, changed: S) {
        parts[page] = changed
    }

    /** Drops [page] from memory. */
    fun forget(page: P) {
        parts.remove(page)
    }

    /**
     * Loads every part of [page] on its own (architecture.md section 3 "Per-card loading"): each
     * arrival is merged at once (a failure keeps a value on hand), told to [onArrived] and the page
     * rebuilt, so a slow or failing request holds only its own card. Arrivals during a rebuild
     * share the next one, and the last one is on screen when this returns.
     *
     * Returns the failures by part, in the order they arrived. A lost login cancels the calling
     * coroutine instead: the session shows Login.
     */
    suspend fun load(
        page: P,
        refresh: Boolean,
        onArrived: (K) -> Unit = {},
    ): Map<K, GarminException> {
        val caller = currentCoroutineContext().job
        val arrivals = Channel<Unit>(Channel.CONFLATED)
        val failures = LinkedHashMap<K, GarminException>()
        coroutineScope {
            val builder = launch { arrivals.consumeEach { rebuild(page) } }
            coroutineScope {
                for (request in requests()) {
                    launch {
                        val arrival = request.arrive(repository, get(page), refresh)
                        val error = arrival.error
                        // The executor already told SessionManager: it signs out, Login shows.
                        if (error?.requiresLogin == true) {
                            caller.cancel()
                            return@launch
                        }
                        // Every arrival resumes on the caller's main dispatcher, one at a time.
                        if (error != null) failures[request.key] = error
                        set(page, arrival.into(get(page)))
                        arrivals.send(Unit)
                        onArrived(request.key)
                    }
                }
            }
            arrivals.close()
            builder.join()
        }
        return failures
    }

    /**
     * Fills the parts of [page] that are not in memory from the cache (prefetched or seen before),
     * each read on its own, so a part missing there leaves only its own card loading
     * (architecture.md section 10.2 rule 9). A part on hand is never replaced, and Garmin is never
     * asked. Returns whether anything was filled; the caller then rebuilds the page.
     */
    suspend fun peek(page: P): Boolean {
        val before = get(page)
        val cached = coroutineScope {
            requests().map { async { it.peek(repository, before) } }.awaitAll().filterNotNull()
        }
        val current = get(page)
        val filled = cached.fold(current) { parts, arrival -> arrival.intoGap(parts) }
        if (filled === current) return false
        set(page, filled)
        return true
    }
}
