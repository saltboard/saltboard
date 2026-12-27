// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.data.cache

import java.io.File

/**
 * Replaces [file] with what [write] puts into [temp], in one step, so a reader finds the old
 * content or the new one, never half of it. Blocking (call on IO); makes the folder when it is
 * missing. Throws what [write] throws, and [file] then stays as it is.
 *
 * Not for `OutingStore` and `ProfilePictureStore`: where the rename fails, [file] is deleted before
 * the second try and can be lost, and nobody can send the joined sessions again.
 */
internal fun replaceFile(
    file: File,
    temp: File = File(file.parentFile, file.name + ".tmp"),
    write: (File) -> Unit,
) {
    file.parentFile?.mkdirs()
    write(temp)
    if (!temp.renameTo(file)) {
        file.delete()
        temp.renameTo(file)
    }
}
