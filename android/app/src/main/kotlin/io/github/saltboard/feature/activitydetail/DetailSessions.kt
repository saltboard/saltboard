// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.activitydetail

import io.github.saltboard.core.metric.breakOf
import io.github.saltboard.core.metric.offerOf
import io.github.saltboard.core.metric.outingOf
import io.github.saltboard.core.metric.sameSportThatDay
import io.github.saltboard.data.model.ActivityListItem
import io.github.saltboard.data.model.Outings

/** The sessions of the activity's day that it can be joined with (ux-activity-extras.md 3.6). */
data class DetailSessions(
    /** What "Join" makes one, the activity included; empty without an offer. */
    val offer: List<Long> = emptyList(),
    val breakSeconds: Double? = null,
    /** The other sessions of the sport that day, whatever the break, for "Join with…". */
    val addable: List<ActivityListItem> = emptyList(),
    /** What the activity is joined with already, itself included. */
    val joined: List<Long> = emptyList(),
)

/** The [DetailSessions] of the activity [id] among the activities of its day, [sameDay]. */
fun detailSessions(id: Long, sameDay: List<ActivityListItem>, joins: Outings): DetailSessions {
    val sessions = sameSportThatDay(id, sameDay)
    val joined = joins.partsOf(id)
    val offer = offerOf(outingOf(id, sessions, joins), joins)
    return DetailSessions(
        offer = offer,
        breakSeconds = breakOf(offer, sessions),
        addable = sessions.filter { it.activityId != id && it.activityId !in joined }
            .sortedBy { it.startTimeLocal },
        joined = joined,
    )
}

/** What the screen does with [sessions]. */
class DetailJoining(
    val sessions: DetailSessions = DetailSessions(),
    val onJoin: () -> Unit = {},
    val onKeepApart: () -> Unit = {},
    val onJoinWith: (Long) -> Unit = {},
)
