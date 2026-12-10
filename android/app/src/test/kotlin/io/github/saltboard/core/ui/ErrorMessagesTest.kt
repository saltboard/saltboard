// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.ui

import io.github.saltboard.R
import io.github.saltboard.data.network.GarminException
import java.io.IOException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Every error has a message; the full-screen offline text never promises saved data. */
class ErrorMessagesTest {
    private val cause = IOException("synthetic")

    @Test
    fun eachErrorKindHasItsMessage() {
        assertEquals(R.string.error_offline, GarminException.Network(cause).messageRes())
        assertEquals(R.string.error_rate_limited, GarminException.RateLimited(60).messageRes())
        assertEquals(R.string.error_key_rejected, GarminException.InvalidApiKey(401).messageRes())
        assertEquals(R.string.error_key_rejected, GarminException.Unauthorized().messageRes())
        assertEquals(R.string.error_key_rejected, GarminException.NoApiKey().messageRes())
        assertEquals(R.string.error_not_available, GarminException.NotFound("/x").messageRes())
        assertEquals(
            R.string.error_unexpected_response,
            GarminException.Parse("/x", cause).messageRes(),
        )
        assertEquals(R.string.error_refresh_failed, GarminException.Http(500, "/x").messageRes())
        assertEquals(R.string.error_refresh_failed, GarminException.Unexpected(cause).messageRes())
    }

    @Test
    fun fullScreenOfflineSaysThereIsNoData() {
        assertEquals(
            R.string.error_offline_no_data,
            GarminException.Network(cause).fullScreenMessageRes(),
        )
        assertEquals(
            R.string.error_rate_limited,
            GarminException.RateLimited(null).fullScreenMessageRes(),
        )
    }

    @Test
    fun emptyMeansNothingLoadingAndNoError() {
        assertTrue(UiState<Int>().isEmpty)
        assertFalse(UiState(data = 1).isEmpty)
        assertFalse(UiState<Int>(isLoading = true).isEmpty)
        assertFalse(UiState<Int>(error = GarminException.Network(cause)).isEmpty)
    }
}
