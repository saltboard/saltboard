// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.data.repository

import io.github.saltboard.data.model.Outings

/** The sessions the user joined ([Outings]), kept on the phone until sign-out. */
interface OutingRepository {
    suspend fun outings(): Outings

    /** Stores what [change] makes of the joined sessions and returns them as they were before. */
    suspend fun edit(change: (Outings) -> Outings): Outings
}
