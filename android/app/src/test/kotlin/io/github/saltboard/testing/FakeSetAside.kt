// SPDX-FileCopyrightText: 2027 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.testing

import io.github.saltboard.data.repository.KeyChangeEffect
import io.github.saltboard.data.repository.SetAsideSessions
import java.io.IOException
import kotlinx.coroutines.flow.MutableStateFlow

/** [SetAsideSessions] in memory; [failing] is a phone that cannot delete them. */
class FakeSetAside(waits: Boolean = false, private val failing: Boolean = false) :
    SetAsideSessions {
    override val isSetAside = MutableStateFlow(waits)
    override val onKeyChange = MutableStateFlow(KeyChangeEffect.NoneJoined)

    override suspend fun removeSetAside() {
        if (failing) throw IOException("synthetic")
        isSetAside.value = false
    }
}
