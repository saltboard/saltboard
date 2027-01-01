// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.data.auth

import io.github.saltboard.data.error.GarminException
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class AuthState { Unknown, SignedOut, SignedIn }

/** Why the user was sent back to Login (shown on the Login screen). */
enum class SignOutReason { KeyRejected, }

/**
 * App-wide login state. The navigation graph observes [authState]: SignedOut shows Login.
 *
 * Auth failures are routed here once, not by each screen: the data layer (`GarminApiExecutor`)
 * calls [reportAuthFailure] for every error that needs a new login, and the session signs out
 * (deduplicated) with [SignOutReason.KeyRejected]. ViewModels never sign out on an error
 * themselves.
 *
 * @param fence ends the session on sign-out, so a request, sync or download that started before it
 *   writes nothing afterwards.
 * @param wipers every store that holds the user's data on the device (`AppContainer` lists them),
 *   but for [ownWork].
 * @param afterKeyRemoved wipes that change the screen (the app language reset recreates the
 *   activity), run after the key is gone, so the screen that reappears is already Login.
 * @param ownWork what the person made themselves: "Log out" deletes it, a change of the key sets it
 *   aside ([SessionEnd]).
 */
class SessionManager(
    private val credentials: CredentialStore,
    private val tokens: TokenManager,
    private val scope: CoroutineScope,
    private val fence: SessionFence,
    private val wipers: List<LocalDataWiper>,
    private val afterKeyRemoved: List<LocalDataWiper> = emptyList(),
    private val ownWork: OwnWork? = null,
) {
    val authState: StateFlow<AuthState> = credentials.hasApiKey
        .map { if (it) AuthState.SignedIn else AuthState.SignedOut }
        .stateIn(scope, SharingStarted.Eagerly, AuthState.Unknown)

    private val _signOutReason = MutableStateFlow<SignOutReason?>(null)
    val signOutReason: StateFlow<SignOutReason?> = _signOutReason.asStateFlow()

    /** True from the first reported auth failure until its sign-out has finished. */
    private val authSignOutRunning = AtomicBoolean(false)

    /** The sign-out started by [reportAuthFailure], if one is running ([awaitAuthSignOut]). */
    @Volatile
    private var authSignOut: Job? = null

    /** Exchanges [apiKey] for a token; stores both on success. Throws [GarminException]. */
    suspend fun signIn(apiKey: String) {
        tokens.signIn(apiKey)
        _signOutReason.value = null
    }

    /**
     * Signs out: runs every [LocalDataWiper] (each one, even when another throws), then removes the
     * key and the token (always, also when a wiper failed), all inside [SessionFence.end]. No
     * fenced write runs meanwhile, and every write that started before the key was gone is dropped,
     * so the signed-out account's data cannot reappear on the device. A user sign-out and an auth
     * sign-out never interleave (the fence serializes them).
     *
     * Non-cancellable: wiping the key navigates to Login, which cancels the calling ViewModel's
     * scope; the data must already be gone by then (privacy). Wiper failures are ignored so the key
     * is always removed; a failing key removal is thrown.
     *
     * The [ownWork] goes with "Log out", also when that waited for a sign-out that set it aside.
     */
    suspend fun signOut(end: SessionEnd = SessionEnd.LogOut) = withContext(NonCancellable) {
        if (end == SessionEnd.KeyChange) ownWork?.prepareSetAside()
        fence.end { wipe(end) }
    }

    private suspend fun wipe(end: SessionEnd) {
        try {
            wipeAll(wipers + listOfNotNull(ownWork?.endingWith(end)))
        } finally {
            try {
                tokens.signOut()
            } finally {
                wipeAll(afterKeyRemoved)
            }
        }
    }

    private fun OwnWork.endingWith(end: SessionEnd): LocalDataWiper = when (end) {
        SessionEnd.LogOut -> this
        SessionEnd.KeyChange -> LocalDataWiper { setAside() }
    }

    private suspend fun wipeAll(list: List<LocalDataWiper>) {
        for (wiper in list) {
            try {
                wiper.wipe()
            } catch (e: Exception) {
                // Best effort: one failing store must not keep the others or the key.
            }
        }
    }

    /**
     * Reports a data-layer error. One that needs a new login ([GarminException.requiresLogin])
     * signs out ([SessionEnd.KeyChange]) and tells Login why; others are ignored. Returns at once:
     * the sign-out runs in the session's scope, so it outlives the screen or worker whose
     * request failed.
     *
     * Deduplicated: parallel requests that fail together cause one sign-out. A report while no key
     * is stored is ignored (already signed out, e.g. a request still running during a sign-out), so
     * Login does not claim a rejected key after the user signed out on purpose.
     *
     * [session] is the fence's session in which the failed request began. An error of an earlier
     * one says nothing about the key that is stored now and is ignored, and so is a missing key
     * ([GarminException.NoApiKey]) once there is one.
     */
    fun reportAuthFailure(error: GarminException, session: Long) {
        if (!error.requiresLogin || session != fence.session()) return
        if (!authSignOutRunning.compareAndSet(false, true)) return
        authSignOut = scope.launch {
            try {
                val storedSince = error is GarminException.NoApiKey && credentials.apiKey() != null
                if (credentials.hasApiKey.first() && !storedSince) {
                    withContext(NonCancellable) {
                        ownWork?.prepareSetAside()
                        fence.endIf(session) {
                            _signOutReason.value = SignOutReason.KeyRejected
                            wipe(SessionEnd.KeyChange)
                        }
                    }
                }
            } finally {
                authSignOutRunning.set(false)
            }
        }
    }

    /**
     * Waits until a sign-out started by [reportAuthFailure] has finished (returns at once when
     * none runs). Background work calls it so the wipe completes before the process may stop.
     */
    suspend fun awaitAuthSignOut() {
        authSignOut?.join()
    }

    companion object {
        /**
         * The Garmin Connect page where the user creates a Personal API key. Login and Settings
         * open it in the browser; the app itself never calls it.
         */
        const val CREATE_KEY_URL = "https://connect.garmin.com/app/settings/personalApiToken"
    }
}
