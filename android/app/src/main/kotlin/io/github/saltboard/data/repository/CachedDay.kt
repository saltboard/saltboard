// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.data.repository

import io.github.saltboard.core.time.DateRange
import io.github.saltboard.data.model.ActivityListItem
import java.time.LocalDate

/** Pages of the activity list searched for a day: the newest 500 activities. */
private const val MAX_PAGES = 5

/**
 * The activities that started on [day], from what is on the phone and never from Garmin: the day's
 * own list (Today), else the pages the activity index reads. Empty when neither has the day, so
 * what depends on it (the offer to join sessions) is left out instead of costing a request.
 */
suspend fun GarminRepository.cachedActivitiesOn(day: LocalDate): List<ActivityListItem> {
    cachedOnly { activitiesIn(DateRange.day(day)) }?.let { return it }
    val found = mutableListOf<ActivityListItem>()
    var start = 0
    repeat(MAX_PAGES) {
        val size = GarminLimits.ACTIVITY_SWEEP_PAGE
        val page = cachedOnly { activities(start, size) } ?: return found
        found += page.filter {
            it.activityId > 0 && it.startLocalDateTime?.toLocalDate() == day
        }
        val oldest = page.lastOrNull()?.startLocalDateTime?.toLocalDate()
        val passed = oldest == null || oldest.isBefore(day)
        if (passed || GarminLimits.isLastActivityPage(page.size, size)) return found
        start += page.size
    }
    return found
}
