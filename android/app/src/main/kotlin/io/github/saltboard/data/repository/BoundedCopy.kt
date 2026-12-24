// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.data.repository

import java.io.InputStream
import java.io.OutputStream

/**
 * Copies [input] to [output] if it is at most [limit] bytes long. False as soon as [input] turns
 * out longer: at most [limit] bytes reach [output] and the rest is never read.
 */
internal fun copyAtMost(input: InputStream, output: OutputStream, limit: Long): Boolean {
    val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
    var copied = 0L
    while (true) {
        val read = input.read(buffer)
        if (read < 0) return true
        if (copied + read > limit) return false
        output.write(buffer, 0, read)
        copied += read
    }
}
