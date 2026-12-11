// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.update

import io.github.saltboard.data.update.UpdateNotice
import io.github.saltboard.data.update.UpdateState
import org.junit.Assert.assertEquals
import org.junit.Test

/** The update gate's choice (ADR 0011): nothing until loaded, the required screen, or the app. */
class UpdateGateContentTest {
    private val url = "https://github.com/saltboard/saltboard/releases/latest"
    private val required = UpdateNotice.Required(
        installed = "0.1.0",
        minimum = "0.2.0",
        url = url,
        message = null,
        notesUrl = "https://github.com/saltboard/saltboard/releases/tag/v0.2.0",
    )
    private val recommended = UpdateNotice.Recommended("0.3.0", url, message = null)

    @Test
    fun drawsNothingUntilTheStoredStateIsRead() {
        assertEquals(UpdateGateContent.Waiting, updateGateContent(UpdateState()))
        // Not even a stored "required" shows before the first read.
        assertEquals(
            UpdateGateContent.Waiting,
            updateGateContent(UpdateState(loaded = false, required = required)),
        )
    }

    @Test
    fun belowMinimumShowsOnlyTheRequiredScreen() {
        assertEquals(
            UpdateGateContent.Required(required),
            updateGateContent(
                UpdateState(loaded = true, required = required, banner = recommended),
            ),
        )
    }

    @Test
    fun otherwiseShowsTheAppWithItsBanner() {
        assertEquals(
            UpdateGateContent.App(banner = null),
            updateGateContent(UpdateState(loaded = true)),
        )
        assertEquals(
            UpdateGateContent.App(recommended),
            updateGateContent(UpdateState(loaded = true, banner = recommended)),
        )
        val available = UpdateNotice.Available("0.4.0", url)
        assertEquals(
            UpdateGateContent.App(available),
            updateGateContent(UpdateState(loaded = true, banner = available)),
        )
    }
}
