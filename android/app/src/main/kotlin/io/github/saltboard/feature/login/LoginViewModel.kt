// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.login

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.saltboard.core.units.ClockFormat
import io.github.saltboard.core.units.UnitSystem
import io.github.saltboard.data.auth.SessionManager
import io.github.saltboard.data.auth.SignOutReason
import io.github.saltboard.data.error.GarminException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * Login screen state. [key] lives only here (never in saved state) and is cleared after sign-in.
 *
 * @property clipboardCleared true after a sign-in that removed the pasted key from the clipboard
 *   (the screen says so).
 */
data class LoginUiState(
    val key: String = "",
    val isSigningIn: Boolean = false,
    val error: LoginError? = null,
    val signedIn: Boolean = false,
    val clipboardCleared: Boolean = false,
) {
    /** Never prints the key (security audit: no secrets in `toString()`). */
    override fun toString(): String =
        "LoginUiState(key=${if (key.isEmpty()) "" else "<redacted>"}, isSigningIn=$isSigningIn, " +
            "error=$error, signedIn=$signedIn, clipboardCleared=$clipboardCleared)"
}

enum class LoginError { Empty, Rejected, Offline, RateLimited, Other, SessionExpired }

/**
 * Signs in with a Personal API key. [clipboard] is used for the Paste button and, after a
 * successful sign-in, to clear the clipboard when it still holds the key. The units and time format
 * chosen on Login are stored as soon as they are tapped (docs/ux-units.md 3, 6), through
 * [saveUnitSystem] and [saveClockFormat].
 */
class LoginViewModel(
    private val session: SessionManager,
    private val clipboard: KeyClipboard,
    private val saveUnitSystem: suspend (UnitSystem) -> Unit = {},
    private val saveClockFormat: suspend (ClockFormat) -> Unit = {},
) : ViewModel() {
    private val _state = MutableStateFlow(
        LoginUiState(
            error = if (session.signOutReason.value ==
                SignOutReason.KeyRejected
            ) {
                LoginError.SessionExpired
            } else {
                null
            },
        ),
    )
    val state: StateFlow<LoginUiState> = _state.asStateFlow()

    fun onKeyChange(value: String) = _state.update { it.copy(key = value, error = null) }

    /** "Units": saved at once, so the first screen after sign-in already uses it. */
    fun setUnitSystem(units: UnitSystem) {
        viewModelScope.launch { saveUnitSystem(units) }
    }

    /** "Time": saved at once. */
    fun setClockFormat(format: ClockFormat) {
        viewModelScope.launch { saveClockFormat(format) }
    }

    /**
     * The Paste button: puts the clipboard text into the field (nothing happens when the clipboard
     * is empty).
     */
    fun pasteFromClipboard() {
        clipboard.readText()?.let(::onKeyChange)
    }

    /**
     * Validates the key by exchanging it for a token; on success it is stored and
     * [LoginUiState.signedIn] becomes true.
     */
    fun signIn() {
        val key = _state.value.key.trim()
        if (key.isEmpty()) {
            _state.update { it.copy(error = LoginError.Empty) }
            return
        }
        if (_state.value.isSigningIn) return
        _state.update { it.copy(isSigningIn = true, error = null) }
        viewModelScope.launch {
            try {
                session.signIn(key)
                val cleared = runCatching { clipboard.clearIfHolds(key) }.getOrDefault(false)
                _state.update {
                    it.copy(
                        isSigningIn = false,
                        signedIn = true,
                        key = "",
                        clipboardCleared = cleared,
                    )
                }
            } catch (e: GarminException) {
                val error = when (e) {
                    is GarminException.InvalidApiKey -> LoginError.Rejected
                    is GarminException.Network -> LoginError.Offline
                    is GarminException.RateLimited -> LoginError.RateLimited
                    else -> LoginError.Other
                }
                _state.update { it.copy(isSigningIn = false, error = error) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.update { it.copy(isSigningIn = false, error = LoginError.Other) }
            }
        }
    }
}
