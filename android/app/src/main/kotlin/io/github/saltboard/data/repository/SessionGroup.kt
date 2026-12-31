// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.data.repository

import io.github.saltboard.core.coroutines.suspendRunCatching
import io.github.saltboard.core.metric.offerOf
import io.github.saltboard.core.metric.outingOf
import io.github.saltboard.core.metric.sameSportThatDay
import io.github.saltboard.core.time.DateRange
import io.github.saltboard.data.error.GarminException
import io.github.saltboard.data.model.ActivityListItem
import io.github.saltboard.data.model.Outings
import io.github.saltboard.data.model.OutingsChange
import java.time.LocalDate
import java.time.LocalDateTime
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * The activity [openedId] with the sessions it is joined with, for the Share screen and the joined
 * view: every session loads on its own ([loadSession]), and the joins follow [outings], so a change
 * on another screen shows here too. Used on the main thread; [onChange] is called after each
 * change. [scope] is the ViewModel's.
 *
 * @param partial shows a session as soon as its summary is there ([SessionLoad.Ready.pending]),
 *   and keeps what is shown of one while its missing file or details are asked for again.
 */
class SessionGroup(
    private val openedId: Long,
    private val repository: GarminRepository,
    private val extras: ActivityExtrasRepository,
    private val outings: OutingRepository,
    private val scope: CoroutineScope,
    private val partial: Boolean = false,
    private val onChange: () -> Unit,
) {
    private val loads = mutableMapOf<Long, SessionLoad>()

    /** When each loaded session was fetched from Garmin (epoch millis). */
    private val fetchedAt = mutableMapOf<Long, Long>()

    /** The activities of that day, for the offer and "Add session"; empty until they are known. */
    private var sameDay: List<ActivityListItem> = emptyList()

    /** Activities Garmin answered with 404; a day's list from the cache can still have them. */
    private val gone = mutableSetOf<Long>()

    /** Parts that load while a fresh list of the day no longer has them: asked for again then. */
    private val unlisted = mutableSetOf<Long>()

    /** The joins as last stored, or as the user made them when they could not be stored. */
    private var stored = Outings()

    /** The joins without the activities Garmin no longer has. */
    val joins: Outings get() = gone.fold(stored) { joins, id -> joins.without(id) }

    /** The activity whose outing is shown: [openedId], or another part when Garmin deleted it. */
    private var anchor = openedId

    /** The sessions shown: one alone, or everything it is joined with. */
    val ids: List<Long> get() = joins.partsOf(anchor).ifEmpty { listOf(anchor) }

    /** The outing is over because Garmin deleted its other parts; [ids] has the one left. */
    var lastOneLeft = false
        private set

    /** The last change made here, while "Undo" can still take back that and nothing else. */
    val change: OutingsChange? get() = lastChange?.takeIf { joins.undo(it) != null }
    private var lastChange: OutingsChange? = null

    operator fun get(id: Long): SessionLoad? = loads[id]

    /** The [ids] in the order they were recorded; one without a known start stands last. */
    fun sessions(): List<JoinedSession> {
        val listed = sameDay.associateBy { it.activityId }
        return ids.map { JoinedSession(loads[it] ?: SessionLoad.Loading, listed[it], it) }
            .sortedWith(compareBy<JoinedSession, LocalDateTime?>(nullsLast()) { it.span?.start })
    }

    /** The sessions "Join" puts together, with those joined already; empty without an offer. */
    fun offer(): List<Long> {
        val outing = outingOf(anchor, joinable(), joins)
        return if (outing.isEmpty()) emptyList() else offerOf((ids + outing).distinct(), joins)
    }

    /** The other sessions of the sport that day, whatever the break. */
    fun addable(): List<ActivityListItem> = sameSportThatDay(anchor, joinable())
        .filter { it.activityId !in ids }
        .sortedBy { it.startTimeLocal }

    private fun joinable() = sameDay.filter { it.activityId !in gone }

    /** Reads the joins, then follows them. */
    suspend fun start() {
        stored = outings.outings.first()
        scope.launch {
            outings.outings.collect { joins ->
                if (joins == stored) return@collect
                stored = joins
                loadNew()
                onChange()
            }
        }
    }

    /** The day of the opened activity, from the phone alone; null when it does not know it. */
    suspend fun cachedDay(): LocalDate? =
        repository.cachedActivity(openedId)?.startLocalDateTime?.toLocalDate()

    /**
     * The day's activities from the phone, so an offer is there at once and moves nothing later.
     */
    suspend fun peekDay(day: LocalDate) {
        sameDay = repository.cachedActivitiesOn(day)
        onChange()
    }

    /**
     * The day's activities by the usual cache rules. A part that a fresh list no longer has was
     * probably deleted; only Garmin's 404 for the activity itself takes it out of the outing. An
     * activity that is not joined has no outing to correct, so it is not asked for again.
     */
    suspend fun loadDay(day: LocalDate) = coroutineScope {
        val listed = loadPart { repository.activitiesIn(DateRange.day(day)) }.valueOrNull
            ?: return@coroutineScope
        sameDay = listed
        onChange()
        if (ids.size < 2) return@coroutineScope
        val inList = listed.map { it.activityId }
        val (there, loading) = ids.filter { it !in inList }
            .partition { (loads[it] as? SessionLoad.Ready)?.pending == false }
        unlisted += loading
        there.forEach { launch { load(it, refresh = true) } }
    }

    /** Loads the session [id]; a [refresh] that brings nothing keeps the session shown. */
    suspend fun load(id: Long, refresh: Boolean = false): SessionLoad {
        val shown = (loads[id] as? SessionLoad.Ready)?.takeIf { partial }
        if (!refresh) loads[id] = shown?.copy(pending = true) ?: SessionLoad.Loading
        onChange()
        val fetched = repository.withDataAge {
            loadSession(id, repository, extras, refresh) { arrived ->
                if (partial && !refresh && shown == null) {
                    loads[id] = arrived
                    onChange()
                }
            }
        }
        val load = fetched.value
        when {
            load == SessionLoad.Gone -> forget(id)
            load is SessionLoad.Ready || !refresh -> loads[id] = load
        }
        if (load is SessionLoad.Ready) fetched.fetchedAtMillis?.let { fetchedAt[id] = it }
        onChange()
        val again = load is SessionLoad.Ready && !refresh && unlisted.remove(id)
        return if (again) load(id, refresh = true) else load
    }

    /** Loads every session of the group that is not there yet. */
    fun loadNew() = ids.filter { loads[it] == null }.forEach { scope.launch { load(it) } }

    /** Loads the parts that are missing again. */
    fun retryMissing() = ids.filter { loads[it].isMissing }.forEach { scope.launch { load(it) } }

    /**
     * Asks Garmin for every session again; the shown ones stay until the answer is there, and when
     * there is none. Returns why the first of those that did not come failed; null when all came.
     */
    suspend fun refresh(): GarminException? = coroutineScope {
        ids.map { async { load(it, refresh = loads[it] is SessionLoad.Ready) } }
            .awaitAll()
            .firstNotNullOfOrNull { (it as? SessionLoad.Missing)?.error }
    }

    /**
     * When the oldest of the sessions, recorded on [day], was fetched, once that is longer ago than
     * the cache policy allows; null while they are fresh, or final.
     */
    fun staleSince(day: LocalDate): Long? =
        ids.mapNotNull { fetchedAt[it] }.minOrNull()?.takeIf { repository.isStale(it, day) }

    /** Garmin no longer has the activity [id]: it leaves its outing for good, also for "Undo". */
    private suspend fun forget(id: Long) {
        val shown = id in ids
        val others = ids - id
        gone += id
        if (id == anchor) others.firstOrNull()?.let { anchor = it }
        lastOneLeft = shown && others.size == 1
        // With one session left the outing is over, and with it the change that made it.
        lastChange = lastChange?.without(id)?.takeUnless { shown && ids.size < 2 }
        suspendRunCatching { outings.edit { it.without(id) } }
    }

    private var editing: Job? = null

    /**
     * Applies [what] to the joins and shows what it leads to. When it cannot be stored (disk full),
     * the screen still changes, only the join is not remembered. A tap while an edit runs is
     * ignored, so "Undo" always goes back to before the first of two quick taps.
     */
    fun edit(what: (Outings) -> Outings) {
        if (editing?.isActive == true) return
        editing = scope.launch { apply(what) { done -> done.takeIf { it.before != it.after } } }
    }

    /** Takes the last [edit] back. */
    fun undo() {
        val last = change ?: return
        if (editing?.isActive == true) return
        editing = scope.launch { apply({ it.undo(last) ?: it }) { null } }
    }

    /** Stores [what] and keeps what [undoable] makes of it as the last change. */
    private suspend fun apply(
        what: (Outings) -> Outings,
        undoable: (OutingsChange) -> OutingsChange?,
    ) {
        val done = suspendRunCatching { outings.edit(what) }
            .getOrElse { OutingsChange(joins, what(joins)) }
        stored = done.after
        lastChange = undoable(done)
        loadNew()
        retryMissing()
        onChange()
    }

    private val SessionLoad?.isMissing: Boolean
        get() = this is SessionLoad.Missing || (this is SessionLoad.Ready && !complete && !pending)
}
