// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.update

import io.github.saltboard.data.update.UpdateNotice
import io.github.saltboard.data.update.UpdateState

/** What [UpdateGate] draws (ADR 0011), chosen by [updateGateContent]. */
sealed interface UpdateGateContent {
    /** The stored state is not read yet: nothing is drawn, so the app never flashes first. */
    data object Waiting : UpdateGateContent

    /** The installed version is below `minimum`: only the "Update required" screen. */
    data class Required(val notice: UpdateNotice.Required) : UpdateGateContent

    /** The app, with Today's update card when [banner] is not null. */
    data class App(val banner: UpdateNotice?) : UpdateGateContent
}

/** The [UpdateGateContent] for [state]: waiting until loaded, then the required screen first. */
fun updateGateContent(state: UpdateState): UpdateGateContent {
    val required = state.required
    return when {
        !state.loaded -> UpdateGateContent.Waiting
        required != null -> UpdateGateContent.Required(required)
        else -> UpdateGateContent.App(state.banner)
    }
}
