// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.testing

import io.github.saltboard.data.update.UpdateCheckMode
import io.github.saltboard.data.update.UpdateRecord
import io.github.saltboard.data.update.UpdateStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow

/**
 * [UpdateStore] in memory: starts with [record] and update checks Off; tests read and set
 * [records] and [modes] directly.
 */
class FakeUpdateStore(record: UpdateRecord = UpdateRecord()) : UpdateStore {
    val records = MutableStateFlow(record)
    val modes = MutableStateFlow(UpdateCheckMode.Off)
    override val record: Flow<UpdateRecord> = records
    override val mode: Flow<UpdateCheckMode> = modes

    override suspend fun update(transform: (UpdateRecord) -> UpdateRecord) {
        records.value = transform(records.value)
    }

    override suspend fun setMode(mode: UpdateCheckMode) {
        modes.value = mode
    }

    override suspend fun reset() {
        modes.value = UpdateCheckMode.Off
        records.value = records.value.let {
            UpdateRecord(it.versionsJson, it.versionsCheckedAt, it.versionsAttemptAt)
        }
    }
}
