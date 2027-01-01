// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.data.repository

import io.github.saltboard.core.coroutines.suspendRunCatching
import io.github.saltboard.core.time.DateRange
import io.github.saltboard.data.auth.AccountNumber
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
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonDecoder
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

/**
 * One answer of Garmin's activity search: its [items], and apart from them what it says about the
 * account: its profile picture ([picture]) and its number ([owner]). Neither is part of a model
 * that screens, shared images and stores use.
 */
internal class ActivityPage(
    val items: List<ActivityListItem>,
    val picture: OwnPicture?,
    /** Null unless every row names the same one: nobody could tell whose list it is. */
    val owner: AccountNumber?,
)

/** Gets what an activity list says about the own picture, and when Garmin sent the list. */
internal typealias OwnPictureReport = (OwnPicture, Long) -> Unit

/** Gets the account of an activity list, before anybody gets the list. */
typealias AccountReport = suspend (AccountNumber) -> Unit

/** Reads an [ActivityPage] from the list Garmin sends. */
internal object ActivityPageSerializer : DeserializationStrategy<ActivityPage> {
    private val items = ListSerializer(ActivityListItem.serializer())

    /** A list, so an answer wrapped in an object is unwrapped like any other (`decodeGarmin`). */
    override val descriptor: SerialDescriptor = items.descriptor

    override fun deserialize(decoder: Decoder): ActivityPage {
        val json = decoder as JsonDecoder
        val list = json.decodeJsonElement()
        val rows = json.json.decodeFromJsonElement(items, list)
        return ActivityPage(rows, OwnPicture.of(list), ownerOf(list))
    }

    private fun ownerOf(list: JsonElement): AccountNumber? {
        val owners = (list as? JsonArray).orEmpty().map { row ->
            val owner = (row as? JsonObject)?.get("ownerId") as? JsonPrimitive
            owner?.contentOrNull?.toLongOrNull()
        }
        return owners.distinct().singleOrNull()?.takeIf { it > 0 }?.let(::AccountNumber)
    }
}

/**
 * Runs [load], the first page of a list, and passes on what it says about the account: the own
 * picture, with the time Garmin sent it, and the account itself. [pictures] and [accounts] are
 * called before [load], so that whoever listens knows in which session the list was asked for. The
 * account's report ends before this returns, and its failure is not one of the list. Only the
 * account's own list gets here: an activity's own answer names a person too, but whoever recorded
 * it.
 */
internal suspend fun reportingAccount(
    pictures: () -> OwnPictureReport,
    accounts: () -> AccountReport,
    load: suspend () -> ActivityPage?,
): ActivityPage? {
    val report = pictures()
    val reportAccount = accounts()
    val age = DataAgeCollector(outer = currentCoroutineContext()[DataAgeCollector])
    val page = withContext(age) { load() }
    val fetchedAt = age.oldestFetchMillis
    if (page?.picture != null && fetchedAt != null) report(page.picture, fetchedAt)
    if (page?.owner != null) {
        val _ = suspendRunCatching { reportAccount(page.owner) }
    }
    return page
}

/**
 * Reads a recent activity list that is saved on the phone, never asking Garmin: what it says about
 * the account reaches `ProfilePictureStore` and `OutingStore` with it. The days of the last week
 * come first, as their lists are at most a week old; the open lists can be from long ago. Ends with
 * the first list that has activities and after which [enough] is true.
 */
internal suspend fun GarminRepository.rereadSavedActivities(
    today: LocalDate,
    enough: suspend () -> Boolean = { true },
) {
    val limits = listOf(1, GarminLimits.ACTIVITY_PAGE, GarminLimits.ACTIVITY_SWEEP_PAGE)
    val lists: List<suspend () -> List<ActivityListItem>> =
        (0L until DAYS_REREAD).map { back ->
            suspend { activitiesIn(DateRange.day(today.minusDays(back))) }
        } + limits.map { limit -> suspend { activities(start = 0, limit = limit) } }
    for (list in lists) {
        if (!cachedOnly(list).isNullOrEmpty() && enough()) return
    }
}

/** How many days [rereadSavedActivities] looks back: those Today and Trends read on every start. */
private const val DAYS_REREAD = 7L
