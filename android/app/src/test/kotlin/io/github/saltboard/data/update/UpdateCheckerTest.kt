// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.data.update

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import io.github.saltboard.testing.FakeClock
import io.github.saltboard.testing.FakeUpdateStore
import java.io.File
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/**
 * [UpdateChecker] with a fake store, network and clock (ADR 0011): what is requested when, what is
 * cached, and that every failure leaves the app unblocked.
 */
class UpdateCheckerTest {
    @get:Rule
    val folder = TemporaryFolder()

    /** Answers by URL; records every request. A missing answer is a failure (null). */
    private class FakeHttp(val answers: MutableMap<String, String?> = mutableMapOf()) : UpdateHttp {
        val requests = mutableListOf<String>()

        override suspend fun get(url: String, accept: String, maxBytes: Long): String? {
            requests += url
            return answers[url]
        }
    }

    private var now = 1_000L * UpdatePolicy.CHECK_INTERVAL_MILLIS

    private fun versions(minimum: String, recommended: String = minimum) =
        """{ "android": { "minimum": "$minimum", "recommended": "$recommended",
            "channels": { "github": "$PAGE/latest" } } }"""

    private fun releases(vararg tags: Pair<String, Boolean>) = tags.joinToString(",", "[", "]") {
        """{ "tag_name": "${it.first}", "prerelease": ${it.second}, "draft": false }"""
    }

    private fun CoroutineScope.checker(
        store: UpdateStore,
        http: UpdateHttp,
        installed: String = "0.2.0",
        channel: String = UpdateChecker.CHANNEL_GITHUB,
        devBuild: Boolean = false,
    ) = UpdateChecker(
        store,
        http,
        installed,
        channel,
        this,
        clock = FakeClock(millisAt = { now }),
        devBuild = devBuild,
    )

    private fun canary(version: String) =
        """{ "tag_name": "canary", "prerelease": true, "draft": false,
            "name": "Saltboard canary $version (abc1234)" }"""

    @Test
    fun aMinimumAboveTheAppBlocksAndIsCached() = runTest {
        val store = FakeUpdateStore()
        val http = FakeHttp(mutableMapOf(UpdateChecker.VERSIONS_URL to versions("0.3.0")))
        val checker = backgroundScope.checker(store, http)
        checker.checkIfDue()
        settle()
        assertEquals("0.3.0", checker.state.value.required?.minimum)
        assertEquals(versions("0.3.0"), store.records.value.versionsJson)
        // Offline later: the cached file still decides.
        http.answers.clear()
        now += UpdatePolicy.CHECK_INTERVAL_MILLIS
        checker.checkIfDue()
        settle()
        assertEquals("0.3.0", checker.state.value.required?.minimum)
    }

    @Test
    fun atMostOneRequestPerDay() = runTest {
        val store = FakeUpdateStore()
        val http = FakeHttp(mutableMapOf(UpdateChecker.VERSIONS_URL to versions("0.1.0")))
        val checker = backgroundScope.checker(store, http)
        checker.checkIfDue()
        now += UpdatePolicy.CHECK_INTERVAL_MILLIS - 1
        checker.checkIfDue()
        assertEquals(1, http.requests.size)
        now += 1
        checker.checkIfDue()
        assertEquals(2, http.requests.size)
    }

    @Test
    fun aFailureIsRetriedAfterAnHourAndNeverBlocks() = runTest {
        val store = FakeUpdateStore()
        val http = FakeHttp()
        val checker = backgroundScope.checker(store, http)
        checker.checkIfDue()
        settle()
        assertEquals(1, http.requests.size)
        assertNull(checker.state.value.required)
        assertTrue(checker.state.value.loaded)
        now += UpdatePolicy.RETRY_INTERVAL_MILLIS - 1
        checker.checkIfDue()
        assertEquals(1, http.requests.size)
        now += 1
        checker.checkIfDue()
        assertEquals(2, http.requests.size)
    }

    @Test
    fun aMalformedFileKeepsTheLastGoodOne() = runTest {
        val store = FakeUpdateStore(UpdateRecord(versionsJson = versions("0.1.0", "0.5.0")))
        val http = FakeHttp(mutableMapOf(UpdateChecker.VERSIONS_URL to """{ "android": 1 }"""))
        val checker = backgroundScope.checker(store, http)
        checker.checkIfDue()
        settle()
        assertEquals(versions("0.1.0", "0.5.0"), store.records.value.versionsJson)
        assertNull(store.records.value.versionsCheckedAt)
        assertEquals(UpdateNotice.Recommended::class, checker.state.value.banner!!::class)
    }

    @Test
    fun theUpdateCheckIsOffByDefault() = runTest {
        val http = FakeHttp()
        backgroundScope.checker(FakeUpdateStore(), http).checkIfDue()
        assertEquals(listOf(UpdateChecker.VERSIONS_URL), http.requests)
    }

    @Test
    fun stableAsksForTheLatestReleaseAndNightlyForTheList() = runTest {
        val store = FakeUpdateStore()
        val http = FakeHttp(
            mutableMapOf(
                UpdateChecker.LATEST_RELEASE_URL to releases("v0.3.0" to false),
                UpdateChecker.RELEASES_URL to releases(
                    "nightly/0.4.0-nightly.3" to true,
                    "v0.3.0" to false,
                ),
            ),
        )
        val checker = backgroundScope.checker(store, http)
        checker.setMode(UpdateCheckMode.Stable)
        settle()
        val stable = checker.state.value.banner
        assertEquals(UpdateNotice.Available("0.3.0", "$PAGE/tag/v0.3.0"), stable)
        // Switching the mode checks again at once, even within 24 h.
        checker.setMode(UpdateCheckMode.Nightly)
        settle()
        val nightly = checker.state.value.banner as UpdateNotice.Available
        assertEquals("0.4.0-nightly.3", nightly.version)
        assertEquals(
            listOf(UpdateChecker.LATEST_RELEASE_URL, UpdateChecker.RELEASES_URL),
            http.requests.filter { it != UpdateChecker.VERSIONS_URL },
        )
        // Dismissed: hidden until a newer version comes.
        checker.dismiss(checker.state.value.banner!!)
        settle()
        assertNull(checker.state.value.banner)
    }

    @Test
    fun canaryAsksForTheCanaryAndTheLatestRelease() = runTest {
        val store = FakeUpdateStore()
        val http = FakeHttp(
            mutableMapOf(
                UpdateChecker.CANARY_RELEASE_URL to canary("0.3.0-canary.57"),
                UpdateChecker.LATEST_RELEASE_URL to releases("v0.2.0" to false),
            ),
        )
        val checker = backgroundScope.checker(store, http, installed = "0.3.0-canary.50")
        checker.setMode(UpdateCheckMode.Canary)
        settle()
        assertEquals(
            UpdateNotice.Available("0.3.0-canary.57", "$PAGE/tag/canary"),
            checker.state.value.banner,
        )
        assertEquals(
            listOf(UpdateChecker.CANARY_RELEASE_URL, UpdateChecker.LATEST_RELEASE_URL),
            http.requests.filter { it != UpdateChecker.VERSIONS_URL },
        )
    }

    @Test
    fun canaryWorksBeforeTheFirstRelease() = runTest {
        // No stable release yet: /releases/latest answers 404 (null here).
        val store = FakeUpdateStore()
        val http = FakeHttp(
            mutableMapOf(UpdateChecker.CANARY_RELEASE_URL to canary("0.1.0-canary.3")),
        )
        val checker = backgroundScope.checker(store, http, installed = "0.1.0-nightly.20261207")
        checker.setMode(UpdateCheckMode.Canary)
        settle()
        // A nightly user who switches to Canary is offered the canary of the same next version.
        val banner = checker.state.value.banner as UpdateNotice.Available
        assertEquals("0.1.0-canary.3", banner.version)
    }

    @Test
    fun devBuildsNeverAskAndAreNeverBlocked() = runTest {
        // Even with a stored minimum above the app and the update check on.
        val record = UpdateRecord(versionsJson = versions("9.0.0"))
        val store = FakeUpdateStore(record).apply { modes.value = UpdateCheckMode.Canary }
        val http = FakeHttp()
        val checker =
            backgroundScope.checker(store, http, installed = "0.2.0-dev.pr12.3", devBuild = true)
        checker.onForeground()
        checker.setMode(UpdateCheckMode.Nightly)
        checker.checkIfDue()
        settle()
        assertEquals(emptyList<String>(), http.requests)
        assertEquals(false, checker.updateCheckAvailable)
        assertEquals(UpdateState(loaded = true), checker.state.value)
    }

    @Test
    fun aFailedReleaseCheckKeepsTheOldResult() = runTest {
        val record = UpdateRecord(
            releasesMode = UpdateCheckMode.Stable.key,
            releasesCheckedAt = now - UpdatePolicy.CHECK_INTERVAL_MILLIS,
            availableVersion = "0.3.0",
            availableUrl = "$PAGE/tag/v0.3.0",
        )
        val store = FakeUpdateStore(record).apply { modes.value = UpdateCheckMode.Stable }
        val http = FakeHttp(mutableMapOf(UpdateChecker.LATEST_RELEASE_URL to "<html>"))
        val checker = backgroundScope.checker(store, http)
        checker.checkIfDue()
        settle()
        assertEquals("0.3.0", store.records.value.availableVersion)
        assertTrue(checker.state.value.banner is UpdateNotice.Available)
    }

    /** A reset puts the choice and what it found back, but never lifts a required update. */
    @Test
    fun aResetKeepsTheRequiredUpdateOnly() = runTest {
        val record = UpdateRecord(
            versionsJson = versions("0.3.0"),
            versionsCheckedAt = now,
            versionsAttemptAt = now,
            dismissedRecommended = "0.3.0",
            releasesMode = UpdateCheckMode.Stable.key,
            availableVersion = "0.4.0",
            availableUrl = "$PAGE/tag/v0.4.0",
            dismissedAvailable = "0.4.0",
        )
        val store = FakeUpdateStore(record).apply { modes.value = UpdateCheckMode.Stable }
        val checker = backgroundScope.checker(store, FakeHttp())
        checker.reset()
        settle()
        assertEquals(UpdateCheckMode.Off, store.modes.value)
        assertEquals(UpdateRecord(versions("0.3.0"), now, now), store.records.value)
        assertEquals("0.3.0", checker.state.value.required?.minimum)
    }

    @Test
    fun aCheckThatOutlivesAResetStoresNothing() = runTest {
        val record = UpdateRecord(versionsCheckedAt = now, versionsAttemptAt = now)
        val store = FakeUpdateStore(record).apply { modes.value = UpdateCheckMode.Stable }
        val answer = CompletableDeferred<String>()
        val http = object : UpdateHttp {
            override suspend fun get(url: String, accept: String, maxBytes: Long) = answer.await()
        }
        val checker = backgroundScope.checker(store, http)
        val check = launch { checker.checkIfDue() }
        settle()
        checker.reset()
        answer.complete("""{ "tag_name": "v0.4.0", "prerelease": false, "draft": false }""")
        check.join()
        assertEquals(record, store.records.value)
    }

    @Test
    fun storeBuildsNeverAskForReleases() = runTest {
        val store = FakeUpdateStore().apply { modes.value = UpdateCheckMode.Nightly }
        val http = FakeHttp()
        val checker = backgroundScope.checker(store, http, channel = "play")
        checker.checkIfDue()
        assertEquals(false, checker.updateCheckAvailable)
        assertEquals(listOf(UpdateChecker.VERSIONS_URL), http.requests)
    }

    @Test
    fun theDataStoreKeepsEveryField() {
        val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())
        val store = DataStoreUpdateStore(
            PreferenceDataStoreFactory.create(scope = scope) {
                File(folder.root, "saltboard_updates.preferences_pb")
            },
        )
        val full = UpdateRecord(
            versionsJson = versions("0.1.0"),
            versionsCheckedAt = 1,
            versionsAttemptAt = 2,
            dismissedRecommended = "0.2.0",
            releasesMode = "stable",
            releasesCheckedAt = 3,
            releasesAttemptAt = 4,
            availableVersion = "0.3.0",
            availableUrl = "$PAGE/tag/v0.3.0",
            dismissedAvailable = "0.3.0",
        )
        runBlocking {
            assertEquals(UpdateCheckMode.Off, store.mode.first())
            store.update { full }
            store.setMode(UpdateCheckMode.Nightly)
            assertEquals(full, store.record.first())
            assertEquals(UpdateCheckMode.Nightly, store.mode.first())
            store.update { UpdateRecord() }
            assertEquals(UpdateRecord(), store.record.first())
        }
        scope.cancel()
    }

    private companion object {
        const val PAGE = "https://github.com/saltboard/saltboard/releases"
    }
}

/**
 * Runs everything that is due, including the work the code under test started in `backgroundScope`
 * (`advanceUntilIdle` alone leaves background tasks waiting).
 */
@OptIn(ExperimentalCoroutinesApi::class)
private fun TestScope.settle() {
    advanceUntilIdle()
    runCurrent()
}
