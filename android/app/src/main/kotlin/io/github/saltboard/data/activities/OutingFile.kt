// SPDX-FileCopyrightText: 2027 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.data.activities

import io.github.saltboard.data.model.Outings
import io.github.saltboard.data.repository.SetAsideSessions
import java.util.concurrent.TimeUnit
import kotlinx.serialization.Serializable

/**
 * What [OutingStore] keeps on the disk: the joined sessions in use, and those that wait for their
 * account after a change of the key ([aside], ADR 0026). [account] and [aside] are left out when
 * there are none, and a version of the app that does not know them ignores them, so it shows
 * nothing that is set aside.
 */
@Serializable
internal data class OutingFile(
    val version: Int = FORMAT_VERSION,
    val joined: List<List<Long>> = emptyList(),
    val apart: List<List<Long>> = emptyList(),
    /** The code of the account the sessions in use belong to; null until a list has named it. */
    val account: String? = null,
    val aside: SetAside? = null,
) {
    constructor(outings: Outings, account: String?, aside: SetAside? = null) : this(
        joined = outings.joined,
        apart = outings.apart,
        account = account.takeUnless { outings.isEmpty },
        aside = aside,
    )

    /** The sessions in use. */
    val outings: Outings get() = Outings(joined, apart)

    val isEmpty: Boolean get() = outings.isEmpty && aside == null

    /** The codes say whose sessions these are, so they stay out of any text. */
    override fun toString(): String = "OutingFile(***)"

    companion object {
        /** Raised when an older app could not read the file; another version is not read. */
        const val FORMAT_VERSION = 1
    }
}

/** Joined sessions of the account with the code [account], set aside at [since] (epoch millis). */
@Serializable
internal data class SetAside(
    val account: String,
    val since: Long,
    val joined: List<List<Long>> = emptyList(),
    val apart: List<List<Long>> = emptyList(),
) {
    val outings: Outings get() = Outings(joined, apart)

    /**
     * Whether their time is over at [now]. A date more than a day ahead comes from a clock that was
     * set back: waiting for it could take years, so it counts as over. The day leaves room for
     * small corrections.
     */
    fun isOver(now: Long): Boolean = now - since !in -CLOCK_CORRECTION until LIMIT

    override fun toString(): String = "SetAside(***)"

    private companion object {
        val LIMIT = TimeUnit.DAYS.toMillis(SetAsideSessions.DAYS.toLong())
        val CLOCK_CORRECTION = TimeUnit.DAYS.toMillis(1)
    }
}
