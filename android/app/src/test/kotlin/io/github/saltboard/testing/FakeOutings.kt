// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.testing

import io.github.saltboard.data.model.Outings
import io.github.saltboard.data.model.OutingsChange
import io.github.saltboard.data.model.OutingsNotice
import io.github.saltboard.data.repository.OutingRepository
import kotlinx.coroutines.flow.MutableStateFlow

/** [OutingRepository] in memory; [failure] is thrown by every edit, as by a full disk. */
class FakeOutings(start: Outings = Outings()) : OutingRepository {
    override val outings = MutableStateFlow(start)
    override val notice = MutableStateFlow<OutingsNotice?>(null)
    var failure: Exception? = null

    /** What the phone holds; setting it is an edit on another screen. */
    var stored: Outings
        get() = outings.value
        set(value) {
            outings.value = value
        }

    override suspend fun edit(change: (Outings) -> Outings): OutingsChange {
        failure?.let { throw it }
        val before = stored
        stored = change(before)
        return OutingsChange(before, stored)
    }

    override fun setNotice(notice: OutingsNotice?) {
        this.notice.value = notice
    }
}
