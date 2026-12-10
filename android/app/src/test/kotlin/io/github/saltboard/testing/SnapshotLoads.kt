// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.testing

import io.github.saltboard.core.time.SnapshotWindow
import io.github.saltboard.data.repository.SnapshotRepository

/**
 * The Fitness, Sleep and Recovery cards' own loads of [window], one after the other: the Snapshot
 * first paint without the Weight card (request budgets, warming the cache).
 */
suspend fun SnapshotRepository.loadCards(window: SnapshotWindow) {
    fitness(window)
    sleep(window)
    recovery(window)
}
