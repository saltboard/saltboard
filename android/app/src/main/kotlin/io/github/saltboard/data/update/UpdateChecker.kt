// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.data.update

import io.github.saltboard.core.time.AppClock
import io.github.saltboard.core.time.SystemAppClock
import java.io.IOException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Force update and optional update check (ADR 0011).
 *
 * - **Force update** (always on): on app start, at most once per 24 h, reads `app-versions.json`
 *   from the public repo; the last good file is stored, so the decision also holds offline.
 * - **Update check** (Settings → Updates, Off by default; only on the `github` channel): on app
 *   start, at most once per 24 h, asks the GitHub Releases API for the newest release of the chosen
 *   update channel (Stable / Nightly / Canary, ADR 0012).
 * - **Dev builds** ([devBuild], the "Saltboard Dev" app built for a pull request) do neither:
 *   no request at all, never blocked, no Updates setting (ADR 0012).
 *
 * Every failure (network, HTTP status, malformed JSON, wrong schema) is ignored: the stored state
 * stays and the app works normally. Nothing here ever throws to the caller.
 *
 * @param installedVersion `BuildConfig.VERSION_NAME`.
 * @param channel the distribution channel (`BuildConfig.UPDATE_CHANNEL`).
 * @param devBuild `BuildConfig.DEV_BUILD`.
 * @param clock the app clock (now, in epoch milliseconds).
 */
class UpdateChecker(
    private val store: UpdateStore,
    private val http: UpdateHttp,
    private val installedVersion: String,
    private val channel: String,
    private val scope: CoroutineScope,
    private val clock: AppClock = SystemAppClock,
    private val devBuild: Boolean = false,
) {
    /**
     * The optional update check exists only where the app is not updated by a store, and never in
     * a dev build.
     */
    val updateCheckAvailable: Boolean = channel == CHANNEL_GITHUB && !devBuild

    private val mutex = Mutex()

    /**
     * Held for what a release check stores and for [reset], never while the network is waited for.
     */
    private val storing = Mutex()

    /** The setting (update channel) Off / Stable / Nightly / Canary. */
    val mode: Flow<UpdateCheckMode> = store.mode

    /** What the UI shows; [UpdateState.loaded] turns true after the first read of the store. */
    val state: StateFlow<UpdateState> = if (devBuild) {
        // A dev build is never blocked and never shows an update card.
        MutableStateFlow(UpdateState(loaded = true)).asStateFlow()
    } else {
        combine(store.record, store.mode) { record, mode ->
            UpdatePolicy.state(record, mode, installedVersion, channel, updateCheckAvailable)
        }.stateIn(scope, SharingStarted.Eagerly, UpdateState())
    }

    /** Runs the checks that are due, in the background (app start, back in the foreground). */
    fun onForeground() {
        scope.launch { checkIfDue() }
    }

    /** Changes the update-check setting; turning it on checks at once. */
    fun setMode(mode: UpdateCheckMode) {
        launchIgnoringStorageErrors {
            store.setMode(mode)
            checkIfDue()
        }
    }

    /**
     * "Reset to defaults" ([UpdateStore.reset]). A check that is still running stores nothing
     * afterwards ([storeReleases]). Returns when all is stored, or throws when it cannot be.
     */
    suspend fun reset() = storing.withLock { store.reset() }

    /** Hides [notice] until a newer version is recommended or available. */
    fun dismiss(notice: UpdateNotice) {
        launchIgnoringStorageErrors {
            store.update {
                when (notice) {
                    is UpdateNotice.Recommended -> it.copy(dismissedRecommended = notice.version)

                    is UpdateNotice.Available -> it.copy(dismissedAvailable = notice.version)

                    // The blocking screen cannot be dismissed.
                    is UpdateNotice.Required -> it
                }
            }
        }
    }

    /** Runs [block] in [scope]; a DataStore error is dropped instead of crashing the app. */
    private fun launchIgnoringStorageErrors(block: suspend () -> Unit) {
        scope.launch {
            try {
                block()
            } catch (ignored: IOException) {
                // The setting or dismissal is not saved; nothing else depends on it.
            }
        }
    }

    /** Both checks when due; one run at a time. Never throws. A dev build never checks. */
    suspend fun checkIfDue() {
        if (devBuild) return
        mutex.withLock {
            // The network never throws (UpdateHttp); only a DataStore write can fail.
            try {
                checkVersions()
            } catch (ignored: IOException) {
                // Next start tries again; the stored state stays.
            }
            try {
                checkReleases()
            } catch (ignored: IOException) {
                // As above.
            }
        }
    }

    private suspend fun checkVersions() {
        val now = clock.nowMillis()
        val record = store.record.first()
        if (!UpdatePolicy.isDue(record.versionsCheckedAt, record.versionsAttemptAt, now)) return
        store.update { it.copy(versionsAttemptAt = now) }
        val body = http.get(VERSIONS_URL, ACCEPT_JSON, AppVersionsParser.MAX_BYTES)
        if (body != null && AppVersionsParser.parse(body) != null) {
            store.update { it.copy(versionsJson = body, versionsCheckedAt = now) }
        }
    }

    private suspend fun checkReleases() {
        val mode = store.mode.first()
        val installed = SemVer.parse(installedVersion)
        if (!updateCheckAvailable || mode == UpdateCheckMode.Off || installed == null) return
        val now = clock.nowMillis()
        val record = store.record.first()
        val sameMode = record.releasesMode == mode.key
        val due = UpdatePolicy.isDue(record.releasesCheckedAt, record.releasesAttemptAt, now)
        if (sameMode && !due) return
        storeReleases(mode) { it.copy(releasesAttemptAt = now) }
        val releases = fetchReleases(mode) ?: return
        val newest = GitHubReleases.newest(releases, mode, installed)
        storeReleases(mode) {
            it.copy(
                releasesMode = mode.key,
                releasesCheckedAt = now,
                availableVersion = newest?.version?.toString(),
                availableUrl = newest?.url,
            )
        }
    }

    /** Stores what a check for [mode] found, unless the setting has changed meanwhile. */
    private suspend fun storeReleases(
        mode: UpdateCheckMode,
        change: (UpdateRecord) -> UpdateRecord,
    ) = storing.withLock {
        if (store.mode.first() == mode) store.update(change)
    }

    /**
     * The releases [mode] needs, or null when a required request failed (the stored result stays):
     * - Stable: `/releases/latest`, the newest non-pre-release even after many nightlies;
     * - Nightly: the ten newest releases. They always include the newest nightly, and any stable
     *   release older than them is below every nightly in the list (nightlies are named after the
     *   next release), so it is never the answer;
     * - Canary: the moving `canary` release, plus `/releases/latest` for a newer stable release.
     *   Before the first release `/latest` answers 404: then only the canary counts.
     */
    private suspend fun fetchReleases(mode: UpdateCheckMode): List<GitHubRelease>? {
        suspend fun get(url: String): List<GitHubRelease>? =
            http.get(url, ACCEPT_GITHUB, GitHubReleases.MAX_BYTES)?.let(GitHubReleases::parse)
        return when (mode) {
            UpdateCheckMode.Off -> null

            UpdateCheckMode.Stable -> get(LATEST_RELEASE_URL)

            UpdateCheckMode.Nightly -> get(RELEASES_URL)

            UpdateCheckMode.Canary -> get(CANARY_RELEASE_URL)?.let { canary ->
                canary + get(LATEST_RELEASE_URL).orEmpty()
            }
        }
    }

    companion object {
        /** The default distribution channel: APKs from GitHub Releases. */
        const val CHANNEL_GITHUB = "github"

        /** The force-update file on the public repo's default branch (ADR 0011). */
        const val VERSIONS_URL =
            "https://raw.githubusercontent.com/saltboard/saltboard/main/app-versions.json"

        /** Newest stable release (GitHub skips drafts and pre-releases for `latest`). */
        const val LATEST_RELEASE_URL =
            "https://api.github.com/repos/saltboard/saltboard/releases/latest"

        /** The ten newest releases, stable and nightly. */
        const val RELEASES_URL =
            "https://api.github.com/repos/saltboard/saltboard/releases?per_page=10"

        /** The moving canary pre-release (rebuilt on every push to `main`). */
        const val CANARY_RELEASE_URL =
            "https://api.github.com/repos/saltboard/saltboard/releases/tags/canary"

        private const val ACCEPT_JSON = "application/json"
        private const val ACCEPT_GITHUB = "application/vnd.github+json"
    }
}
