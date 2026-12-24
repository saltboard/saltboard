// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.data.cache

import io.github.saltboard.data.auth.SessionFence
import java.io.File
import java.security.MessageDigest
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** A cached raw response body. [body] null means "Garmin had no data" (204, empty, `null`). */
data class CachedResponse(val body: String?, val storedAtMillis: Long)

/**
 * Caches raw response bodies by a logical key (e.g. `sleep/day/2026-12-01`).
 * Raw JSON is cached (not models) so model changes never need a cache migration.
 */
interface ResponseCache {
    suspend fun get(key: String): CachedResponse?
    suspend fun put(key: String, body: String?, nowMillis: Long)

    /**
     * Drops the entries of [keys] (missing keys are ignored); used to prune leftovers
     * ([CachePruning]).
     */
    suspend fun remove(keys: Collection<String>)
    suspend fun clear()
}

/**
 * Small LRU in memory, bounded by the total size of the bodies ([maxChars], UTF-16 chars, so about
 * twice that in bytes of heap) and by [maxEntries]. Activity details are several hundred KB each,
 * so a count limit alone could hold tens of MB. A body larger than [maxEntryChars] is not kept in
 * memory at all (the disk level still has it): a year of daily summaries is about 1 MB, read once,
 * and four of them would push out everything Today and Trends need.
 */
class MemoryResponseCache(
    private val maxChars: Long = DEFAULT_MAX_CHARS,
    private val maxEntries: Int = 200,
    private val maxEntryChars: Long = minOf(maxChars, MAX_ENTRY_CHARS),
) : ResponseCache {
    private val map = LinkedHashMap<String, CachedResponse>(16, 0.75f, true)
    private var chars = 0L

    /** Total size of the bodies held now, in chars (a no-data entry counts as 1). */
    val sizeChars: Long get() = synchronized(map) { chars }

    override suspend fun get(key: String): CachedResponse? = synchronized(map) { map[key] }
    override suspend fun put(key: String, body: String?, nowMillis: Long) {
        synchronized(map) {
            map.remove(key)?.let { chars -= sizeOf(it) }
            val entry = CachedResponse(body, nowMillis)
            if (sizeOf(entry) > maxEntryChars) return
            map[key] = entry
            chars += sizeOf(entry)
            // Least recently used first (access order).
            val eldest = map.entries.iterator()
            while ((chars > maxChars || map.size > maxEntries) && eldest.hasNext()) {
                chars -= sizeOf(eldest.next().value)
                eldest.remove()
            }
        }
    }

    override suspend fun remove(keys: Collection<String>) {
        synchronized(map) { keys.forEach { key -> map.remove(key)?.let { chars -= sizeOf(it) } } }
    }

    override suspend fun clear() = synchronized(map) {
        map.clear()
        chars = 0L
    }

    private fun sizeOf(entry: CachedResponse): Long = (entry.body?.length ?: 1).toLong()

    companion object {
        /** 4 M chars: about 8 MB of heap for the bodies. */
        const val DEFAULT_MAX_CHARS = 4L * 1024 * 1024

        /** An eighth of it: larger than nearly every answer but a whole year. */
        const val MAX_ENTRY_CHARS = DEFAULT_MAX_CHARS / 8
    }
}

/**
 * One file per key in [dir] (app-private storage), named by the key's SHA-256 ([fileName]).
 * Survives restarts; wiped on logout; kept within a size budget by [trim]. A file's modification
 * time is the time the response was stored (the cache policy reads it), never the time it was last
 * read.
 */
class DiskResponseCache(
    private val dir: File,
    /** File reads and writes; tests pass a test dispatcher. */
    private val io: CoroutineDispatcher = Dispatchers.IO,
) : ResponseCache {
    private fun fileFor(key: String): File = File(dir, fileName(key))

    override suspend fun get(key: String): CachedResponse? = withContext(io) {
        val file = fileFor(key)
        if (!file.exists()) return@withContext null
        val text = runCatching { file.readText() }.getOrNull() ?: return@withContext null
        CachedResponse(text.takeIf { it != NO_DATA }, file.lastModified())
    }

    override suspend fun put(key: String, body: String?, nowMillis: Long) = withContext(io) {
        dir.mkdirs()
        val file = fileFor(key)
        // A temp file of its own per write: two writers never share one.
        val tmp = File.createTempFile(file.name, ".tmp", dir)
        tmp.writeText(body ?: NO_DATA)
        tmp.setLastModified(nowMillis)
        if (!tmp.renameTo(file)) {
            file.delete()
            tmp.renameTo(file)
        }
        Unit
    }

    override suspend fun remove(keys: Collection<String>) = withContext(io) {
        keys.forEach { fileFor(it).delete() }
    }

    /**
     * Applies [CachePruning.trimPlan] to the response files in [dir] (not its subfolders or other
     * files): deletes abandoned temp files and, above [maxBytes], the oldest responses down to
     * [targetBytes]. Returns the number of files deleted.
     */
    suspend fun trim(maxBytes: Long, targetBytes: Long, nowMillis: Long): Int = withContext(io) {
        CachePruning.trimDirectory(dir, maxBytes, targetBytes, nowMillis, ::isResponseFile)
    }

    override suspend fun clear() = withContext(io) {
        dir.deleteRecursively()
        Unit
    }

    companion object {
        private const val NO_DATA = "\u0000no-data"
        private val RESPONSE_FILE = Regex("[0-9a-f]{64}\\.json")

        /** The file name of [key]: its SHA-256 in hex plus `.json`. */
        fun fileName(key: String): String {
            val hash = MessageDigest.getInstance("SHA-256").digest(key.toByteArray())
            return hash.joinToString("") { "%02x".format(it) } + ".json"
        }

        /**
         * True for a response file written by this cache (not the activity index or a subfolder).
         */
        fun isResponseFile(name: String): Boolean = RESPONSE_FILE.matches(name)
    }
}

/**
 * Memory first, then disk; writes go to both. A disk hit is copied to memory through [fence], so a
 * read that overlaps a sign-out does not leave the old account's response in memory.
 */
class TwoLevelResponseCache(
    private val memory: ResponseCache,
    private val disk: ResponseCache,
    private val fence: SessionFence,
) : ResponseCache {
    override suspend fun get(key: String): CachedResponse? {
        memory.get(key)?.let { return it }
        val session = fence.generation()
        val entry = disk.get(key) ?: return null
        fence.write(session) { memory.put(key, entry.body, entry.storedAtMillis) }
        return entry
    }

    override suspend fun put(key: String, body: String?, nowMillis: Long) {
        memory.put(key, body, nowMillis)
        disk.put(key, body, nowMillis)
    }

    override suspend fun remove(keys: Collection<String>) {
        memory.remove(keys)
        disk.remove(keys)
    }

    override suspend fun clear() {
        memory.clear()
        disk.clear()
    }
}

/** How fresh a cached response has to be to be served without a request. */
sealed interface Freshness {
    /**
     * Data of the days up to [lastDate] (a day, or a range ending on [lastDate]): live while the newest
     * day can still change, final (cached for good) once that day has settled.
     */
    data class Days(val lastDate: LocalDate) : Freshness

    /** Data not tied to a day (profile, activity details, the open-ended activity list). */
    data class MaxAge(val millis: Long) : Freshness
}

/**
 * Staleness by data age, which drives the smart auto-refresh:
 * - **today** (and ranges ending today or later) is live: stale after [TODAY_MAX_AGE_MILLIS] (5 min);
 * - **yesterday** keeps changing until noon (sleep, HRV and Body Battery are finalised late):
 *   stale after [YESTERDAY_MAX_AGE_MILLIS] (30 min) until [SETTLE_TIME] local time;
 * - **older days** never change: a response stored after its newest day settled is final and never
 *   refetched (only pull-to-refresh, `refresh = true`, bypasses the cache). A response stored before the
 *   day settled is fetched once more after it settled, so the final version is the one kept.
 */
object CachePolicy {
    const val TODAY_MAX_AGE_MILLIS = 5 * 60_000L
    const val YESTERDAY_MAX_AGE_MILLIS = 30 * 60_000L

    /** A day is final at this local time on the next day. */
    val SETTLE_TIME: LocalTime = LocalTime.NOON

    /** Activities do not change after upload (except renames): one week. */
    const val ACTIVITY_MAX_AGE_MILLIS = 7 * 24 * 60 * 60_000L

    /** Profile-type data (settings, HR zones): one day. */
    const val PROFILE_MAX_AGE_MILLIS = 24 * 60 * 60_000L

    /** The open-ended activity list (newest first) gains new activities like today does. */
    const val LIST_MAX_AGE_MILLIS = TODAY_MAX_AGE_MILLIS

    /** When the data of [date] becomes final: noon of the next day, local time. */
    fun settledAt(date: LocalDate): LocalDateTime = date.plusDays(1).atTime(SETTLE_TIME)

    fun isSettled(date: LocalDate, now: LocalDateTime): Boolean = !now.isBefore(settledAt(date))

    /** Max age of data whose newest day [lastDate] has not settled yet (today, or yesterday before noon). */
    fun liveMaxAgeMillis(lastDate: LocalDate, now: LocalDateTime): Long =
        if (lastDate.isBefore(now.toLocalDate())) YESTERDAY_MAX_AGE_MILLIS else TODAY_MAX_AGE_MILLIS

    /** True when a response stored at [storedAtMillis] can never change any more (cache it for good). */
    fun isFinal(storedAtMillis: Long, freshness: Freshness, zone: ZoneId): Boolean =
        freshness is Freshness.Days &&
            isSettled(freshness.lastDate, localTime(storedAtMillis, zone))

    /** True when data stored at [storedAtMillis] can be shown without asking Garmin again. */
    fun isFresh(
        storedAtMillis: Long,
        freshness: Freshness,
        nowMillis: Long,
        zone: ZoneId,
    ): Boolean = when (freshness) {
        is Freshness.MaxAge -> nowMillis - storedAtMillis <= freshness.millis

        is Freshness.Days -> {
            val now = localTime(nowMillis, zone)
            when {
                isFinal(storedAtMillis, freshness, zone) -> true

                // Settled since it was stored: fetch the final version once.
                isSettled(freshness.lastDate, now) -> false

                else -> nowMillis - storedAtMillis <= liveMaxAgeMillis(freshness.lastDate, now)
            }
        }
    }

    fun isFresh(
        entry: CachedResponse,
        freshness: Freshness,
        nowMillis: Long,
        zone: ZoneId,
    ): Boolean = isFresh(entry.storedAtMillis, freshness, nowMillis, zone)

    private fun localTime(millis: Long, zone: ZoneId): LocalDateTime =
        LocalDateTime.ofInstant(Instant.ofEpochMilli(millis), zone)
}
