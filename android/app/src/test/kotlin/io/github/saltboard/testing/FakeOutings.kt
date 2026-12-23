// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.testing

import io.github.saltboard.data.model.Outings
import io.github.saltboard.data.repository.OutingRepository

/** [OutingRepository] in memory; [failure] is thrown by every edit, as by a full disk. */
class FakeOutings(var stored: Outings = Outings()) : OutingRepository {
    var failure: Exception? = null

    override suspend fun outings(): Outings = stored

    override suspend fun edit(change: (Outings) -> Outings): Outings {
        failure?.let { throw it }
        return stored.also { stored = change(it) }
    }
}
