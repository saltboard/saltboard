// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.testing

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.rules.ExternalResource

/**
 * Makes [dispatcher] the main dispatcher, on which a ViewModel works, for each test: a standard
 * one where the test moves the time, an unconfined one where work runs at once. The main
 * dispatcher is put back after the test's own `@After`, so that is the place to end what still
 * works on it (a scope, [finish] for a ViewModel).
 */
@OptIn(ExperimentalCoroutinesApi::class)
class MainDispatcherRule(private val dispatcher: TestDispatcher) : ExternalResource() {
    override fun before() = Dispatchers.setMain(dispatcher)

    override fun after() = Dispatchers.resetMain()
}
