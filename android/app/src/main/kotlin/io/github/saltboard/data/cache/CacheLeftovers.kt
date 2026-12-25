// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.data.cache

/**
 * Cache keys of one kind of range that no request of today uses. A range up to today has another
 * end, and so another key, every day.
 *
 * @property gone nothing reads them any more.
 * @property earlierCuts the range as the last days asked for it. The newest one is shown until
 *   today's is there (`GarminRepository.newestCached`), so they go only then.
 * @property todaysCut the keys of today's requests that replace [earlierCuts].
 */
data class CacheLeftovers(
    val gone: List<String>,
    val earlierCuts: List<String> = emptyList(),
    val todaysCut: List<String> = emptyList(),
)
