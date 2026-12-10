// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.data.cache

import java.io.File

/**
 * The bounded cache size policy (android/docs/architecture.md section 3, "Cache pruning"), as pure
 * functions over file listings so it can be unit-tested without Android:
 *
 * - **Abandoned temp files** (`*.tmp`, left by a write or download that was killed half-way) older
 *   than [TEMP_MAX_AGE_MILLIS] are always deleted. Younger ones may still be in use.
 * - **Size budget**: when the evictable files of a folder take more than `maxBytes`, the oldest
 *   ones (by modification time, which is the time they were stored) are deleted until the folder is
 *   at or under `targetBytes`. The gap between the two avoids trimming a few files on every start.
 *   Evicting a settled day only costs one request if that day is opened again; nothing is lost that
 *   Garmin does not still have.
 * - Files the caller does not mark evictable (the activity index, subfolders) are never touched.
 */
object CachePruning {
    /**
     * A temp file younger than this may belong to a write still running; older ones are abandoned.
     */
    const val TEMP_MAX_AGE_MILLIS = 60 * 60_000L

    /** Raw Garmin responses (`filesDir/garmin-cache`): trimmed above 64 MiB ... */
    const val RESPONSES_MAX_BYTES = 64L * 1024 * 1024

    /** ... down to 48 MiB. */
    const val RESPONSES_TARGET_BYTES = 48L * 1024 * 1024

    /**
     * Parsed FIT extras (`garmin-cache/fit-runs`, a few kB to a few hundred kB each): trimmed above
     * 16 MiB ...
     */
    const val FIT_EXTRAS_MAX_BYTES = 16L * 1024 * 1024

    /** ... down to 12 MiB. */
    const val FIT_EXTRAS_TARGET_BYTES = 12L * 1024 * 1024

    /** One file of a cache folder, as listed from disk. */
    data class FileEntry(val name: String, val sizeBytes: Long, val modifiedMillis: Long)

    /** True for a temp file of a write or download in progress (or abandoned). */
    fun isTemp(name: String): Boolean = name.endsWith(".tmp")

    /**
     * Names of the files to delete from a folder listing [files] at [nowMillis]: abandoned temp
     * files, then, when the [isEvictable] files exceed [maxBytes], the oldest of them until the
     * rest fit in [targetBytes] (ties broken by name, so the plan is stable).
     */
    fun trimPlan(
        files: List<FileEntry>,
        maxBytes: Long,
        targetBytes: Long,
        nowMillis: Long,
        isEvictable: (String) -> Boolean,
    ): List<String> {
        require(targetBytes in 0..maxBytes) { "targetBytes must be within 0..maxBytes" }
        val abandoned = files.filter {
            isTemp(it.name) && nowMillis - it.modifiedMillis > TEMP_MAX_AGE_MILLIS
        }
        val evictable = files.filter { !isTemp(it.name) && isEvictable(it.name) }
        var total = evictable.sumOf { it.sizeBytes }
        val evicted = mutableListOf<String>()
        if (total > maxBytes) {
            for (file in evictable.sortedWith(compareBy({ it.modifiedMillis }, { it.name }))) {
                if (total <= targetBytes) break
                evicted += file.name
                total -= file.sizeBytes
            }
        }
        return abandoned.map { it.name } + evicted
    }

    /**
     * Lists the plain files of [dir] and deletes what [trimPlan] picks. Blocking (call on IO); a
     * missing folder is fine. Returns the number of files deleted.
     */
    fun trimDirectory(
        dir: File,
        maxBytes: Long,
        targetBytes: Long,
        nowMillis: Long,
        isEvictable: (String) -> Boolean,
    ): Int {
        val files = dir.listFiles()?.filter { it.isFile }.orEmpty()
            .map { FileEntry(it.name, it.length(), it.lastModified()) }
        return trimPlan(files, maxBytes, targetBytes, nowMillis, isEvictable)
            .count { File(dir, it).delete() }
    }
}
