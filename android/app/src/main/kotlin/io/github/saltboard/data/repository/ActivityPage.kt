// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.data.repository

import io.github.saltboard.core.time.DateRange
import io.github.saltboard.data.model.ActivityListItem
import io.github.saltboard.data.picture.OwnPicture
import io.github.saltboard.data.request.DataAgeCollector
import java.time.LocalDate
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.withContext
import kotlinx.serialization.DeserializationStrategy
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.descriptors.SerialDescriptor
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.json.JsonDecoder

/**
 * One answer of Garmin's activity search: its [items], and apart from them what it says about the
 * own profile picture ([picture]), so its address is no part of a model that screens, shared images
 * and stores use.
 */
internal class ActivityPage(val items: List<ActivityListItem>, val picture: OwnPicture?)

/** Gets what an activity list says about the own picture, and when Garmin sent the list. */
internal typealias OwnPictureReport = (OwnPicture, Long) -> Unit

/** Reads an [ActivityPage] from the list Garmin sends. */
internal object ActivityPageSerializer : DeserializationStrategy<ActivityPage> {
    private val items = ListSerializer(ActivityListItem.serializer())

    /** A list, so an answer wrapped in an object is unwrapped like any other (`decodeGarmin`). */
    override val descriptor: SerialDescriptor = items.descriptor

    override fun deserialize(decoder: Decoder): ActivityPage {
        val json = decoder as JsonDecoder
        val list = json.decodeJsonElement()
        return ActivityPage(json.json.decodeFromJsonElement(items, list), OwnPicture.of(list))
    }
}

/**
 * Runs [load], the first page of a list, and passes what it says about the own picture on with the
 * time Garmin sent it. [reports] is called before [load], so that whoever listens knows in which
 * session the list was asked for. Only the account's own list gets here: an activity's own answer
 * names a picture too, but of whoever recorded it.
 */
internal suspend fun reportingPicture(
    reports: () -> OwnPictureReport,
    load: suspend () -> ActivityPage?,
): ActivityPage? {
    val report = reports()
    val age = DataAgeCollector(outer = currentCoroutineContext()[DataAgeCollector])
    val page = withContext(age) { load() }
    val fetchedAt = age.oldestFetchMillis
    if (page?.picture != null && fetchedAt != null) report(page.picture, fetchedAt)
    return page
}

/**
 * Reads a recent activity list that is saved on the phone, never asking Garmin: what it says about
 * the own picture reaches `ProfilePictureStore` with it. The days of the last week come first, as
 * their lists are at most a week old; the open lists can be from long ago.
 */
internal suspend fun GarminRepository.rereadSavedActivities(today: LocalDate) {
    val limits = listOf(1, GarminLimits.ACTIVITY_PAGE, GarminLimits.ACTIVITY_SWEEP_PAGE)
    val lists: List<suspend () -> List<ActivityListItem>> =
        (0L until DAYS_REREAD).map { back ->
            suspend { activitiesIn(DateRange.day(today.minusDays(back))) }
        } + limits.map { limit -> suspend { activities(start = 0, limit = limit) } }
    for (list in lists) {
        if (!cachedOnly(list).isNullOrEmpty()) return
    }
}

/** How many days [rereadSavedActivities] looks back: those Today and Trends read on every start. */
private const val DAYS_REREAD = 7L
