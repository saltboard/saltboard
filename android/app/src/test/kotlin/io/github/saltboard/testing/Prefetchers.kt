// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.testing

import io.github.saltboard.data.prefetch.PrefetchConditions
import io.github.saltboard.data.prefetch.PrefetchGate
import io.github.saltboard.data.prefetch.PrefetchRules
import io.github.saltboard.data.prefetch.PrefetchState
import io.github.saltboard.data.prefetch.PrefetchTarget
import io.github.saltboard.data.prefetch.Prefetcher
import java.time.LocalDate
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.currentTime

/**
 * What the prefetcher asks before each request: [busy] foreground requests are in flight, any of
 * which keeps it waiting (its queue then shows what was planned), and whether Garmin's rate limit
 * is [coolingDown].
 */
class FakePrefetchGate(busy: Int = 0, var coolingDown: Boolean = false) : PrefetchGate {
    override val foregroundInFlight = MutableStateFlow(busy)

    override fun isCoolingDown() = coolingDown
}

/**
 * The real [Prefetcher] over [target] in the test's virtual time, with the app's [rules] and, unless
 * [state] says otherwise, on Wi-Fi. It works in `backgroundScope`, so [settle] lets it run.
 */
@OptIn(ExperimentalCoroutinesApi::class)
fun TestScope.testPrefetcher(
    target: PrefetchTarget,
    today: LocalDate,
    gate: PrefetchGate = FakePrefetchGate(),
    rules: PrefetchRules = PrefetchRules.App,
    state: () -> PrefetchState = { PrefetchState(allowed = true, metered = false) },
) = Prefetcher(
    target = target,
    gate = gate,
    conditions = PrefetchConditions { state() },
    scope = backgroundScope,
    dispatcher = StandardTestDispatcher(testScheduler),
    clock = FakeClock({ today }, { currentTime }),
    rules = rules,
)

/**
 * Lets the prefetcher run for ten minutes of virtual time. `advanceUntilIdle` does not:
 * work in `backgroundScope` never counts as pending.
 */
@OptIn(ExperimentalCoroutinesApi::class)
fun TestScope.settle() {
    testScheduler.advanceTimeBy(10 * 60_000L)
    testScheduler.runCurrent()
}
