// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.testing

import io.github.saltboard.data.devlog.LogClipboard

/** A [LogClipboard] that records what was copied and how often the own copy was cleared. */
class FakeLogClipboard : LogClipboard {
    val copies = mutableListOf<String>()
    var clears = 0
        private set

    override fun copy(text: String) {
        copies += text
    }

    override fun clearOwnCopy() {
        clears++
    }
}
