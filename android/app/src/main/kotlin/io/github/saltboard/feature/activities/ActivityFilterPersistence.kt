// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.activities

import io.github.saltboard.core.ui.theme.ActivityGroup
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * What of the Activities tab's filter survives a relaunch (docs/ux-period-navigation.md 6), and its
 * stored form.
 *
 * Types and groups are kept: they are a standing preference ("I look at my surf sessions"). Of the
 * periods only the relative ones are kept (this week, this month, last 30 days, this year): they
 * resolve against today, so they roll over with the calendar and never hide new activities. A fixed
 * year or a custom range is kept for the app session only ([ActivityFilterMemory]); stored, a past
 * range would silently hide every new activity after the next launch.
 */
internal object ActivityFilterPersistence {
    private val json = Json { ignoreUnknownKeys = true }

    /** The part of [filter] that is stored: [filter] without a fixed period. */
    fun persistable(filter: ActivityFilter): ActivityFilter =
        filter.copy(period = filter.period?.takeIf { periodKey(it) != null })

    /** The stored text for [filter]; null when nothing is kept (the stored one is removed). */
    fun encode(filter: ActivityFilter): String? {
        val kept = persistable(filter)
        if (kept.isEmpty) return null
        return json.encodeToString(
            StoredFilter.serializer(),
            StoredFilter(
                groups = kept.groups.map { it.name }.sorted(),
                types = kept.types.sorted(),
                period = kept.period?.let(::periodKey),
            ),
        )
    }

    /**
     * The filter stored as [text]; an empty filter when there is none or it cannot be read. Groups
     * and periods this build does not know are dropped, so an older or newer build never fails on
     * it.
     */
    fun decode(text: String?): ActivityFilter {
        if (text.isNullOrBlank()) return ActivityFilter()
        val stored =
            runCatching { json.decodeFromString(StoredFilter.serializer(), text) }.getOrNull()
                ?: return ActivityFilter()
        return ActivityFilter(
            groups = stored.groups.mapNotNull(::groupOf).toSet(),
            types = stored.types.filter { it.isNotBlank() }.toSet(),
            period = stored.period?.let(::periodOf),
        )
    }

    private fun groupOf(name: String): ActivityGroup? =
        ActivityGroup.entries.firstOrNull { it.name == name }

    private fun periodKey(period: ActivityPeriod): String? = when (period) {
        ActivityPeriod.ThisWeek -> KEY_THIS_WEEK
        ActivityPeriod.ThisMonth -> KEY_THIS_MONTH
        ActivityPeriod.Last30Days -> KEY_LAST_30_DAYS
        ActivityPeriod.ThisYear -> KEY_THIS_YEAR
        is ActivityPeriod.Year, is ActivityPeriod.Custom -> null
    }

    private fun periodOf(key: String): ActivityPeriod? = when (key) {
        KEY_THIS_WEEK -> ActivityPeriod.ThisWeek
        KEY_THIS_MONTH -> ActivityPeriod.ThisMonth
        KEY_LAST_30_DAYS -> ActivityPeriod.Last30Days
        KEY_THIS_YEAR -> ActivityPeriod.ThisYear
        else -> null
    }

    private const val KEY_THIS_WEEK = "this_week"
    private const val KEY_THIS_MONTH = "this_month"
    private const val KEY_LAST_30_DAYS = "last_30_days"
    private const val KEY_THIS_YEAR = "this_year"

    /** Stored form, version 1: group names, Garmin type keys and a relative period key. */
    @Serializable
    private data class StoredFilter(
        val v: Int = 1,
        val groups: List<String> = emptyList(),
        val types: List<String> = emptyList(),
        val period: String? = null,
    )
}
